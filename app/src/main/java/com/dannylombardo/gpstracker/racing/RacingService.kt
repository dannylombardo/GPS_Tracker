package com.dannylombardo.gpstracker.racing

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.dannylombardo.gpstracker.GpsTrackerApp
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.tracking.TrackingPrefs
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Runs a racing session: the satellite receiver at the fastest rate it offers, the
 * accelerometer at 100 Hz, and the timing (runs, roll-ons or laps). It's a foreground
 * service so timing carries on with the screen off. Only runs while you have a session
 * on; normal drive tracking is untouched.
 */
class RacingService : LifecycleService() {
    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private lateinit var dao: RacingDao
    private var tones: ToneGenerator? = null

    private var mode = RacingMode.Drag
    private var drag: DragSession? = null
    private var roll: RollOnSession? = null
    private var lapTimer: LapTimer? = null
    private var track: RaceTrack? = null
    private var lapSessionId: Long? = null
    private var rollout = false

    private var dragRuns = 0
    private var lastDrag: RunResult? = null
    private var rollRuns = 0
    private var lastRoll: RunResult? = null
    private var lapFlash: Pair<Int, Boolean>? = null

    private var lastFix: Fix? = null
    private var prevSpeed: Double? = null
    private val fixTimes = ArrayDeque<Double>()
    private var satsUsed = 0
    private var satsSeen = 0

    // Accelerometer processing.
    private var gravity: FloatArray? = null
    private var gravitySensorValue: FloatArray? = null
    private var smoothed = 0.0
    private var lastAccelT = 0.0
    private var sensorOffset: Double? = null
    private var currentG = 0.0
    private var stillSamples = 0
    private var lastAccelPublish = 0.0
    private var peakG = 0.0
    private var started = false

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LocationManager::class.java)
        sensorManager = getSystemService(SensorManager::class.java)
        dao = RacingDatabase.get(this).dao()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> start(intent)
            ACTION_STOP -> {
                stopSession()
                return START_NOT_STICKY
            }
            ACTION_SET_LINE -> setLine(split = false)
            ACTION_ADD_SPLIT -> setLine(split = true)
            else -> if (!started) stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun start(intent: Intent) {
        if (!Permissions.hasLocation(this)) {
            stopSelf()
            return
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't go foreground", e)
            stopSelf()
            return
        }
        // A new start replaces whatever session was on.
        finishCurrent()
        mode = RacingMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: RacingMode.Drag.name)
        rollout = RacingPrefs.rollout(this)
        dragRuns = 0
        rollRuns = 0
        lastDrag = null
        lastRoll = null
        lapFlash = null
        peakG = 0.0
        when (mode) {
            RacingMode.Drag -> drag = DragSession(rollout)
            RacingMode.RollOn -> roll = RollOnSession(Metrics.def(RacingPrefs.rollOn(this)) ?: Metrics.rollOn.first())
            RacingMode.Laps -> {
                val trackId = intent.getLongExtra(EXTRA_TRACK, -1)
                if (trackId >= 0) lifecycleScope.launch { dao.track(trackId)?.let { useTrack(it) } }
            }
        }
        if (!started) {
            started = true
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, locationListener, Looper.getMainLooper())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.registerGnssStatusCallback(ContextCompat.getMainExecutor(this), gnssCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager.registerListener(sensorListener, it, 10_000)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
            }
            if (RacingPrefs.sounds(this)) {
                tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()
            }
        }
        publish()
    }

    private fun useTrack(t: RaceTrack, startAt: Fix? = null) {
        track = t
        val timer = LapTimer(
            Gate(t.lat, t.lon, t.bearing, t.halfWidth),
            RacingCodec.gates(t.splits),
            reference = RacingCodec.path(t.bestLapPath).takeIf { it.size > 1 },
            referenceTime = t.bestLapTime,
        )
        startAt?.let(timer::startLapAt)
        lapTimer = timer
        lifecycleScope.launch {
            lapSessionId = dao.insertSession(LapSession(trackId = t.id, startedAt = System.currentTimeMillis(), carId = TrackingPrefs.activeCarId(this@RacingService)))
        }
        publish()
    }

    /** Drops the start/finish line (or a split) where the car is now. */
    private fun setLine(split: Boolean) {
        val fix = lastFix ?: return
        if ((fix.accuracy ?: 0.0) > DragSession.MAX_ACCURACY) return
        // Direction only counts when actually moving; otherwise the first crossing sets it.
        val bearing = fix.bearing?.takeIf { fix.speed > 3 }
        val gate = Gate(fix.lat, fix.lon, bearing)
        if (split) {
            val t = track ?: return
            val timer = lapTimer ?: return
            timer.addSplit(gate)
            lifecycleScope.launch {
                val updated = t.copy(splits = RacingCodec.gates(timer.splits))
                dao.updateTrack(updated)
                track = updated
            }
            beep(ToneGenerator.TONE_PROP_ACK)
            publish()
            return
        }
        val current = track
        if (current != null) {
            // Moving the line: the old best lap no longer lines up with it.
            val moved = current.copy(lat = gate.lat, lon = gate.lon, bearing = gate.bearing, bestLapTime = null, bestLapPath = null)
            lifecycleScope.launch { dao.updateTrack(moved) }
            lapSessionId?.let { id -> lifecycleScope.launch { dao.endSession(id, System.currentTimeMillis()) } }
            useTrack(moved, startAt = fix.takeIf { bearing != null })
            beep(ToneGenerator.TONE_PROP_ACK)
            return
        }
        lifecycleScope.launch {
            val count = dao.tracks().size
            val t = RaceTrack(name = "Track ${count + 1}", lat = gate.lat, lon = gate.lon, bearing = gate.bearing, createdAt = System.currentTimeMillis())
            val id = dao.insertTrack(t)
            useTrack(t.copy(id = id), startAt = fix.takeIf { bearing != null })
        }
        beep(ToneGenerator.TONE_PROP_ACK)
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = onFix(location.toFix())
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private fun Location.toFix() = Fix(
        t = elapsedRealtimeNanos / 1e9,
        lat = latitude,
        lon = longitude,
        speed = if (hasSpeed()) speed.toDouble() else 0.0,
        speedAccuracy = if (hasSpeedAccuracy()) speedAccuracyMetersPerSecond.toDouble() else null,
        accuracy = if (hasAccuracy()) accuracy.toDouble() else null,
        altitude = if (hasAltitude()) altitude else null,
        bearing = if (hasBearing()) bearing.toDouble() else null,
    )

    private fun onFix(fix: Fix) {
        prevSpeed = lastFix?.speed
        lastFix = fix
        fixTimes.addLast(fix.t)
        while (fixTimes.size > 12) fixTimes.removeFirst()
        when (mode) {
            RacingMode.Drag -> when (val e = drag?.onFix(fix)) {
                DragSession.Event.Launched -> {
                    peakG = 0.0
                    beep(ToneGenerator.TONE_PROP_BEEP)
                }
                is DragSession.Event.Finished -> {
                    dragRuns++
                    lastDrag = e.result
                    save("drag", e.result)
                    beep(ToneGenerator.TONE_PROP_BEEP2)
                }
                else -> Unit
            }
            RacingMode.RollOn -> roll?.onFix(fix)?.let { result ->
                rollRuns++
                lastRoll = result
                save(roll!!.def.id, result)
                beep(ToneGenerator.TONE_PROP_BEEP2)
            }
            RacingMode.Laps -> lapTimer?.onFix(fix)?.forEach { e ->
                when (e) {
                    is LapTimer.Event.LapDone -> {
                        lapFlash = e.lap.number to e.best
                        saveLap(e.lap, e.best)
                        beep(if (e.best) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP)
                    }
                    LapTimer.Event.LapStarted -> beep(ToneGenerator.TONE_PROP_BEEP)
                    is LapTimer.Event.Sector -> Unit
                }
            }
        }
        publish()
    }

    private fun save(modeId: String, r: RunResult) {
        val run = RaceRun(
            startedAt = System.currentTimeMillis() - ((SystemClock.elapsedRealtimeNanos() / 1e9 - r.launchT) * 1000).toLong(),
            carId = TrackingPrefs.activeCarId(this),
            mode = modeId,
            rollout = r.rollout,
            metrics = RacingCodec.metrics(r.metrics),
            trace = RacingCodec.trace(r.trace),
            peakSpeed = r.peakSpeed,
            peakG = r.peakG,
            gradePercent = r.gradePercent,
            gpsHz = r.gpsHz,
            speedAccuracy = r.speedAccuracy,
            accuracy = r.accuracy,
            satellites = satsUsed.takeIf { it > 0 },
            accelUsed = r.accelUsed,
            distance = r.distance,
            duration = r.duration,
        )
        lifecycleScope.launch { dao.insertRun(run) }
    }

    private fun saveLap(lap: Lap, best: Boolean) {
        val t = track ?: return
        lifecycleScope.launch {
            val session = lapSessionId ?: return@launch
            dao.insertLap(
                LapRecord(
                    sessionId = session,
                    trackId = t.id,
                    number = lap.number,
                    time = lap.time,
                    sectors = RacingCodec.numbers(lap.sectors),
                    topSpeed = lap.topSpeed,
                    minSpeed = if (lap.minSpeed == Double.MAX_VALUE) 0.0 else lap.minSpeed,
                    finishedAt = System.currentTimeMillis(),
                ),
            )
            val stored = dao.track(t.id) ?: return@launch
            if (best && (stored.bestLapTime == null || lap.time < stored.bestLapTime)) {
                val updated = stored.copy(bestLapTime = lap.time, bestLapPath = RacingCodec.path(thin(lap.path)))
                dao.updateTrack(updated)
                track = updated
            }
        }
    }

    /** Keeps a lap path to about one point every 0.2 s so it stays small in the database. */
    private fun thin(path: List<PathPoint>): List<PathPoint> {
        val out = mutableListOf<PathPoint>()
        for (p in path) if (out.isEmpty() || p.t - out.last().t >= 0.2 || p === path.last()) out += p
        return out
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) used++
            satsUsed = used
            satsSeen = status.satelliteCount
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_GRAVITY) {
                gravitySensorValue = event.values.clone()
                return
            }
            // Sensor clocks are elapsed-realtime on nearly every phone; line them up if not.
            val raw = event.timestamp / 1e9
            val offset = sensorOffset ?: (SystemClock.elapsedRealtimeNanos() / 1e9 - raw).let { if (abs(it) < 1.0) 0.0 else it }.also { sensorOffset = it }
            val t = raw + offset
            onAccel(t, event.values)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Takes gravity out and keeps the horizontal part, which on a straight run is the car's
     * pull or braking whichever way the phone sits. Gravity is learnt while standing still,
     * when nothing else is pushing on the phone.
     */
    private fun onAccel(t: Double, v: FloatArray) {
        val fix = lastFix
        val still = fix != null && fix.speed < 0.5
        val own = gravity ?: v.clone().also { gravity = it }
        if (still) {
            for (i in 0..2) own[i] += 0.05f * (v[i] - own[i])
            stillSamples++
        }
        // Until we've stood still for a second, lean on Android's own gravity estimate.
        val grav = if (stillSamples >= 100) own else gravitySensorValue ?: own
        val norm = sqrt((grav[0] * grav[0] + grav[1] * grav[1] + grav[2] * grav[2]).toDouble())
        if (norm < 1) return
        val ux = grav[0] / norm
        val uy = grav[1] / norm
        val uz = grav[2] / norm
        val lx = v[0] - grav[0]
        val ly = v[1] - grav[1]
        val lz = v[2] - grav[2]
        val along = lx * ux + ly * uy + lz * uz
        val hx = lx - along * ux
        val hy = ly - along * uy
        val hz = lz - along * uz
        val mag = sqrt(hx * hx + hy * hy + hz * hz)
        val dt = if (lastAccelT == 0.0) 0.01 else (t - lastAccelT).coerceIn(0.0, 0.1)
        lastAccelT = t
        smoothed += (dt / (0.05 + dt)) * (mag - smoothed)
        val sample = Accel(t, smoothed)
        drag?.onAccel(sample)
        roll?.onAccel(sample)
        // Sign from whether the satellites say we're speeding up or slowing down.
        val trend = (fix?.speed ?: 0.0) - (prevSpeed ?: fix?.speed ?: 0.0)
        currentG = (if (trend < -0.1) -smoothed else smoothed) / G
        if (drag?.phase == DragSession.Phase.Running || mode == RacingMode.RollOn) peakG = max(peakG, currentG)
        // The g readout refreshes ten times a second between fixes.
        if (t - lastAccelPublish > 0.1) {
            lastAccelPublish = t
            publish()
        }
    }

    private var lastPublish = 0L

    private fun publish() {
        val fix = lastFix
        val now = SystemClock.elapsedRealtime()
        val hz = if (fixTimes.size >= 3) (fixTimes.size - 1) / (fixTimes.last() - fixTimes.first()).coerceAtLeast(0.01) else 0.0
        val fresh = fix != null && SystemClock.elapsedRealtimeNanos() / 1e9 - fix.t < 3
        val gps = GpsStatus(
            hasFix = fresh,
            hz = hz,
            accuracy = fix?.accuracy,
            speedAccuracy = fix?.speedAccuracy,
            satellitesUsed = satsUsed,
            satellitesSeen = satsSeen,
        )
        val d = drag
        val timer = lapTimer
        RacingLive.set(
            RacingState(
                mode = mode,
                gps = gps,
                speed = fix?.speed,
                g = currentG,
                peakG = peakG,
                drag = d?.let { DragLive(it.phase, it.launchT, it.live, lastDrag, dragRuns) },
                roll = roll?.let { RollLive(it.def, it.isArmed, lastRoll, rollRuns) },
                lap = if (mode == RacingMode.Laps) {
                    LapLive(
                        trackId = track?.id,
                        trackName = track?.name,
                        lineSet = timer != null,
                        splits = timer?.splits?.size ?: 0,
                        lapStartT = timer?.lapStartT,
                        laps = timer?.laps?.toList().orEmpty(),
                        bestTime = timer?.bestTime,
                        delta = timer?.delta,
                        currentSectors = timer?.currentSectors?.toList().orEmpty(),
                        bestSectors = timer?.bestSectors?.toList().orEmpty(),
                        flash = lapFlash,
                    )
                } else {
                    null
                },
            ),
        )
        if (now - lastPublish > 5_000) {
            lastPublish = now
            runCatching {
                getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
            }
        }
    }

    private fun beep(tone: Int) {
        runCatching { tones?.startTone(tone, 150) }
    }

    private fun finishCurrent() {
        drag?.finishNow()?.let { if (it is DragSession.Event.Finished) save("drag", it.result) }
        drag = null
        roll = null
        lapTimer = null
        track = null
        lapSessionId?.let { id -> lifecycleScope.launch { dao.endSession(id, System.currentTimeMillis()) } }
        lapSessionId = null
    }

    private fun stopSession() {
        finishCurrent()
        RacingLive.set(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (started) {
            locationManager.removeUpdates(locationListener)
            locationManager.unregisterGnssStatusCallback(gnssCallback)
            sensorManager.unregisterListener(sensorListener)
        }
        tones?.release()
        RacingLive.set(null)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            40,
            Intent(this, MainActivity::class.java).putExtra(EXTRA_OPEN_RACING, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(this, 41, Intent(this, RacingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val text = when (mode) {
            RacingMode.Drag -> "Performance timing · ${dragRuns} run${if (dragRuns == 1) "" else "s"}"
            RacingMode.RollOn -> "Roll-on timing · ${rollRuns} run${if (rollRuns == 1) "" else "s"}"
            RacingMode.Laps -> "Lap timing · ${lapTimer?.laps?.size ?: 0} laps"
        }
        return NotificationCompat.Builder(this, GpsTrackerApp.CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle("Racing session on")
            .setContentText(text)
            .setSubText("High-rate GPS")
            .setContentIntent(open)
            .addAction(0, "End session", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "RacingService"
        private const val NOTIFICATION_ID = 40
        private const val ACTION_START = "com.dannylombardo.gpstracker.racing.START"
        private const val ACTION_STOP = "com.dannylombardo.gpstracker.racing.STOP"
        private const val ACTION_SET_LINE = "com.dannylombardo.gpstracker.racing.SET_LINE"
        private const val ACTION_ADD_SPLIT = "com.dannylombardo.gpstracker.racing.ADD_SPLIT"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_TRACK = "track"
        const val EXTRA_OPEN_RACING = "openRacing"

        fun start(context: Context, mode: RacingMode, trackId: Long? = null) {
            val intent = Intent(context, RacingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_MODE, mode.name)
                .putExtra(EXTRA_TRACK, trackId ?: -1L)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) = send(context, ACTION_STOP)
        fun setStartLine(context: Context) = send(context, ACTION_SET_LINE)
        fun addSplit(context: Context) = send(context, ACTION_ADD_SPLIT)

        private fun send(context: Context, action: String) {
            if (RacingLive.state.value == null) return
            context.startService(Intent(context, RacingService::class.java).setAction(action))
        }
    }
}
