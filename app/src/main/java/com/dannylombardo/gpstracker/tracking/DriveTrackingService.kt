package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.dannylombardo.gpstracker.GpsTrackerApp
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.RoutePoint
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.data.toFix
import com.dannylombardo.gpstracker.garage.GarageIntents
import com.dannylombardo.gpstracker.garage.GarageReminders
import com.dannylombardo.gpstracker.ui.MainActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Records one drive at a time. It only runs (and GPS is only on) between a
 * "might be in a vehicle" event and the end of that drive.
 *
 * A possible drive (motion sensors or car Bluetooth) first has to be confirmed by GPS
 * showing car-like movement, see [DriveConfirmation]. Until then nothing is saved; if
 * it isn't confirmed within the trigger's time limit, or we're seen leaving the vehicle,
 * GPS goes straight back off. Drives started by hand skip the check.
 *
 * A drive ends when:
 * - Android reports we left the vehicle, or the car's Bluetooth drops, we haven't got back
 *   in within [EXIT_GRACE_MS] (so a long red light or a drive-through doesn't split a trip),
 *   and GPS agrees the car stopped (see [DriveExit]). A passenger's phone taking over the
 *   car's Bluetooth mid-drive therefore doesn't end it, or
 * - the car hasn't moved for [STATIONARY_TIMEOUT_MS], in case the exit event never comes, or
 * - the drive is ended by hand.
 *
 * Either way the saved drive ends where the car last moved (see [IdleTail]), so time
 * spent parked or walking away before the drive was closed doesn't count.
 *
 * Once a drive ends, its stops are checked against OpenStreetMap's gas stations so
 * a fill-up can be logged.
 */
class DriveTrackingService : LifecycleService() {

    private lateinit var repository: TripRepository
    private lateinit var locationClient: FusedLocationProviderClient

    private var tripId: Long? = null
    private var tracker: TripDistanceTracker? = null
    private var startJob: Job? = null
    private var probe: DriveConfirmation? = null
    private var probeStartedAt = 0L
    private var probeDeadline = 0L
    private var probeJob: Job? = null
    private var restartTrigger = DriveTrigger.ACTIVITY
    /** The car whose Bluetooth connected for this drive, if it's linked to one. */
    private var triggerCarId: Long? = null
    private var exitJob: Job? = null
    /** The "left the car" signal being checked, if any. */
    private var exitWatch: ExitWatch? = null
    /** The car's Bluetooth dropped during this drive and hasn't come back. */
    private var carBluetoothLost = false
    /** The car's Bluetooth dropped while GPS was still checking for a drive: walking away ends the check. */
    private var probeWatchingSteps = false
    private lateinit var stepWatch: StepWatch
    private var watchdogJob: Job? = null
    private var ending = false
    private var restartAfterEnding = false
    private var notifiedDistanceTenths = -1L
    private var notifiedSpeedKmh = -1
    private var notifiedAt = 0L
    private var tripStartTime = 0L
    private var recentSpeeds: List<Pair<Long, Float>> = emptyList()
    private var locationActive = false

    // Serialises database writes so a trip is never finished or deleted while a point is being added.
    private val writeLock = Mutex()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach(::onLocation)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = TripRepository.get(this)
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        stepWatch = StepWatch(this)
        // Speed GPS up while the live dash is open, and back down when it closes.
        lifecycleScope.launch {
            DriveState.dashViewers.map { it > 0 }.distinctUntilChanged().collect {
                if (locationActive && !ending) startLocationUpdates()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!enterForeground() && tripId == null && probe == null && startJob == null) {
            // Only give up if nothing is being recorded: a drive in progress keeps going.
            stopSelf()
            return START_NOT_STICKY
        }
        DriveState.isServiceRunning = true

        // A null intent means Android restarted us after killing the process mid-drive.
        when (intent?.action) {
            // Resumes the interrupted drive if there was one, otherwise checks with GPS as usual.
            null -> onVehicleEntered(DriveTrigger.ACTIVITY)
            ACTION_START -> {
                if (intent.hasExtra(EXTRA_CAR_ID)) onCarIdentified(intent.getLongExtra(EXTRA_CAR_ID, -1))
                onVehicleEntered(DriveTrigger.fromName(intent.getStringExtra(EXTRA_TRIGGER)))
            }
            ACTION_VEHICLE_EXIT -> onVehicleExit(intent.getBooleanExtra(EXTRA_FROM_BLUETOOTH, false))
            ACTION_STOP -> if (probe != null && tripId == null && startJob == null) falseStart() else requestEnd()
        }
        return START_STICKY
    }

    /** A picked car's Bluetooth connected: this drive is in that car. */
    private fun onCarIdentified(carId: Long) {
        triggerCarId = carId
        val id = tripId
        if (id != null && !ending) {
            lifecycleScope.launch {
                writeLock.withLock {
                    val car = CarRepository.get(this@DriveTrackingService).carIdFor(carId)
                    if (car == carId) repository.setCar(id, carId)
                }
            }
        }
    }

    /**
     * We may have left the car: the car's Bluetooth dropped, or the motion sensors think so.
     * Neither is proof on its own, so the signal is followed with GPS and the step counter
     * (see [ExitWatch]): walking ends the drive right away, the car carrying on means the
     * signal was false, and otherwise the drive ends after a short wait.
     */
    private fun onVehicleExit(fromBluetooth: Boolean) {
        if (ending) return
        if (!fromBluetooth && TrackingPrefs.isCarBluetoothConnected(this)) {
            // Still connected to the car, so we're still in it: the sensors often say
            // "left the vehicle" while stopped in traffic or at a long light.
            Log.i(TAG, "Ignored motion-sensor exit: car Bluetooth still connected")
            return
        }
        val starting = startJob
        if (starting != null) {
            // A drive is being set up: decide once we know whether it's a drive or still a check.
            lifecycleScope.launch {
                starting.join()
                onVehicleExit(fromBluetooth)
            }
            return
        }
        val now = System.currentTimeMillis()
        if (probe != null && tripId == null) {
            if (!fromBluetooth) {
                // Left the "vehicle" before GPS saw any driving: a false start.
                falseStart()
            } else {
                // The car's Bluetooth dropped before any driving. It isn't proof (a passenger's
                // phone may have taken over), so GPS gets a few more minutes, unless we walk off.
                probeDeadline = minOf(probeDeadline, now + BT_DROP_PROBE_MS)
                probeWatchingSteps = true
                stepWatch.start()
                stepWatch.reset()
            }
            return
        }
        if (tripId == null) return
        if (fromBluetooth) carBluetoothLost = true
        val current = exitWatch
        // A Bluetooth drop is the better signal (it knows when the drive ended), so it replaces
        // a motion-sensor one; otherwise the first signal keeps being followed.
        if (current != null && !current.carryOn && (current.fromBluetooth || !fromBluetooth)) return
        watchExit(ExitWatch(now, fromBluetooth, if (fromBluetooth) BT_EXIT_GRACE_MS else EXIT_GRACE_MS))
    }

    private fun watchExit(watch: ExitWatch) {
        exitWatch = watch
        stepWatch.start()
        stepWatch.reset()
        if (exitJob?.isActive == true) return
        exitJob = lifecycleScope.launch {
            while (isActive) {
                delay(EXIT_CHECK_INTERVAL_MS)
                if (ending) break
                val current = exitWatch ?: break
                val now = System.currentTimeMillis()
                when (val verdict = current.decide(now, tracker?.lastDrivingMillis, stepWatch.steps)) {
                    ExitVerdict.Wait -> Unit
                    is ExitVerdict.End -> {
                        clearExitWatch()
                        requestEnd(endAt = verdict.endAtMillis)
                        break
                    }
                    ExitVerdict.StillDriving -> {
                        Log.i(TAG, "Ignored exit signal (bluetooth=${current.fromBluetooth}): still driving")
                        if (carBluetoothLost) {
                            // The car's Bluetooth is gone (a passenger's phone took it) but we're
                            // still driving: from here on, getting out and walking ends the drive.
                            exitWatch = ExitWatch(now, fromBluetooth = true, graceMillis = BT_EXIT_GRACE_MS, carryOn = true)
                            stepWatch.reset()
                        } else {
                            clearExitWatch()
                            break
                        }
                    }
                }
            }
        }
    }

    private fun clearExitWatch() {
        exitWatch = null
        if (!probeWatchingSteps) stepWatch.stop()
    }

    private fun onVehicleEntered(trigger: DriveTrigger) {
        if (trigger == DriveTrigger.BLUETOOTH) carBluetoothLost = false
        if (probeWatchingSteps && trigger == DriveTrigger.BLUETOOTH) {
            probeWatchingSteps = false
            stepWatch.stop()
        }
        if (carBluetoothLost && exitWatch != null) {
            // Back "in a vehicle" by the sensors, but the car's Bluetooth is still gone:
            // keep watching for walking away.
            exitWatch = exitWatch?.copy(carryOn = true)
        } else {
            exitJob?.cancel()
            exitJob = null
            clearExitWatch()
        }
        when {
            ending -> {
                restartAfterEnding = true
                restartTrigger = trigger
            }
            tripId != null || startJob != null -> Unit
            probe != null -> {
                if (trigger == DriveTrigger.MANUAL) {
                    confirmDrive()
                } else {
                    probeDeadline = maxOf(probeDeadline, System.currentTimeMillis() + trigger.confirmWithinMillis)
                }
            }
            else -> startJob = lifecycleScope.launch { startDetection(trigger) }
        }
    }

    /**
     * Turns GPS on. A drive started by hand, or one Android interrupted mid-way, is
     * recorded straight away; anything else waits for GPS to confirm we're driving.
     */
    private suspend fun startDetection(trigger: DriveTrigger) {
        val now = System.currentTimeMillis()
        val resuming = trigger == DriveTrigger.MANUAL ||
            writeLock.withLock { findResumableTrip(now) } != null
        if (resuming) {
            beginTrip(now)
            startJob = null
            if (!startLocationUpdates()) {
                requestEnd()
                return
            }
            startWatchdog()
            updateNotification(force = true)
            return
        }

        probe = DriveConfirmation()
        probeStartedAt = now
        probeDeadline = now + trigger.confirmWithinMillis
        startJob = null
        updateNotification(force = true)
        if (!startLocationUpdates()) {
            requestEnd()
            return
        }
        probeJob = lifecycleScope.launch {
            while (isActive) {
                delay(PROBE_CHECK_INTERVAL_MS)
                if (probe == null || tripId != null || startJob != null) continue
                val now = System.currentTimeMillis()
                if (probeWatchingSteps && (stepWatch.steps ?: 0) >= ExitWatch.WALK_STEPS) {
                    // The car's Bluetooth dropped and we walked off: no drive.
                    falseStart()
                    break
                }
                if (now >= probeDeadline) {
                    if (!probeWatchingSteps && TrackingPrefs.isCarBluetoothConnected(this@DriveTrackingService) &&
                        now - probeStartedAt < BT_MAX_PROBE_MS
                    ) {
                        // Still connected to the car (warming it up, clearing snow): keep waiting to set off.
                        probeDeadline = now + PROBE_CHECK_INTERVAL_MS
                        continue
                    }
                    falseStart()
                    break
                }
            }
        }
    }

    /** GPS never saw us driving: forget it, without saving anything, and turn GPS off. */
    private fun falseStart() {
        TrackingPrefs.setFalseStartAt(this, System.currentTimeMillis())
        requestEnd()
    }

    /** GPS confirmed the drive: save it, including the stretch driven while we were checking. */
    private fun confirmDrive() {
        val confirmation = probe ?: return
        if (startJob != null || tripId != null) return
        probeJob?.cancel()
        probeJob = null
        startJob = lifecycleScope.launch {
            beginTrip(confirmation.startTimeMillis(probeStartedAt))
            // Fixes that arrive while the trip is being created are still collected by
            // the confirmation, so take them all in one go before switching over.
            val fixes = confirmation.routeFixes()
            probe = null
            startJob = null
            fixes.forEach(::recordFix)
            startWatchdog()
            updateNotification(force = true)
        }
    }

    private suspend fun beginTrip(startTime: Long) {
        val now = System.currentTimeMillis()
        val newTracker = TripDistanceTracker(startTimeMillis = startTime)
        val id = writeLock.withLock {
            val resumable = findResumableTrip(now)
            repository.closeAbandonedTrips(exceptTripId = resumable?.id, minDistanceMeters = MIN_TRIP_METERS)
            if (resumable != null) {
                newTracker.restore(
                    resumable.distanceMeters,
                    repository.lastPoint(resumable.id)?.toFix(),
                    resumable.topSpeedMetersPerSecond ?: 0.0,
                )
                resumable.id
            } else {
                repository.startTrip(startTime, CarRepository.get(this@DriveTrackingService).carIdFor(triggerCarId))
            }
        }
        tracker = newTracker
        tripId = id
        TrackingPrefs.setHeartbeat(this, id, now)
        tripStartTime = repository.trip(id)?.startTime ?: startTime
        recentSpeeds = emptyList()
        DriveState.setActiveTrip(id)
        publishLive(null, null)
    }

    private suspend fun findResumableTrip(now: Long) =
        repository.findResumableTrip(now, RESUME_WINDOW_MS) { TrackingPrefs.heartbeatFor(this, it) }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = lifecycleScope.launch {
            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                val now = System.currentTimeMillis()
                TrackingPrefs.setHeartbeat(this@DriveTrackingService, tripId, now)
                // Connected to the car, a long wait (drive-through, traffic jam) is still the drive.
                val timeout = if (TrackingPrefs.isCarBluetoothConnected(this@DriveTrackingService)) {
                    STATIONARY_TIMEOUT_CAR_BT_MS
                } else {
                    STATIONARY_TIMEOUT_MS
                }
                if (tracker?.isStationary(now, timeout) == true) {
                    requestEnd()
                    break
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates(): Boolean {
        if (!Permissions.hasLocation(this)) return false
        val dashOpen = DriveState.dashViewers.value > 0
        val request = if (dashOpen) {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, DASH_LOCATION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(DASH_LOCATION_INTERVAL_MS / 2)
                .setMinUpdateDistanceMeters(0f)
                .build()
        } else {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(LOCATION_MIN_INTERVAL_MS)
                .setMinUpdateDistanceMeters(LOCATION_MIN_DISTANCE_M)
                .build()
        }
        return try {
            // Asking again with the same callback replaces the earlier request.
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            locationActive = true
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing", e)
            false
        }
    }

    private fun onLocation(location: Location) {
        if (ending) return
        val fix = Fix(
            latitude = location.latitude,
            longitude = location.longitude,
            timeMillis = location.time,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
        )
        val confirmation = probe
        if (confirmation != null) {
            if (confirmation.add(fix)) confirmDrive()
            return
        }
        recordFix(fix)
    }

    private fun recordFix(fix: Fix) {
        val id = tripId ?: return
        val currentTracker = tracker ?: return
        val counted = currentTracker.add(fix)
        // The live dash wants every usable reading, including the short hops the
        // distance counter skips (slow traffic, pulling up to a stop), so its speed
        // never sticks at an old value.
        if (fix.accuracyMeters == null || fix.accuracyMeters <= LIVE_MAX_ACCURACY_M) {
            recentSpeeds = LiveDrive.trimmed(
                recentSpeeds + listOfNotNull(fix.speedMetersPerSecond?.let { fix.timeMillis to it }),
                fix.timeMillis,
            )
            publishLive(fix.speedMetersPerSecond?.toDouble(), fix.timeMillis)
            updateNotification(force = false)
        }
        if (!counted) return

        val distance = currentTracker.distanceMeters
        val topSpeed = currentTracker.topSpeedMetersPerSecond
        val point = RoutePoint(
            tripId = id,
            time = fix.timeMillis,
            latitude = fix.latitude,
            longitude = fix.longitude,
            accuracyMeters = fix.accuracyMeters,
            speedMetersPerSecond = fix.speedMetersPerSecond,
        )
        lifecycleScope.launch {
            writeLock.withLock {
                try {
                    repository.addPoint(point, distance, topSpeed)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not save route point", e)
                }
            }
        }
    }

    /** Shares the drive's numbers with the live screen. */
    private fun publishLive(speed: Double?, fixTime: Long?) {
        val id = tripId ?: return
        val t = tracker ?: return
        DriveState.setLive(
            LiveDrive(
                tripId = id,
                startTime = tripStartTime,
                distanceMeters = t.distanceMeters,
                speedMetersPerSecond = speed,
                topSpeedMetersPerSecond = t.topSpeedMetersPerSecond,
                lastFixTime = fixTime,
                recentSpeeds = recentSpeeds,
            ),
        )
    }

    private fun requestEnd(endAt: Long? = null) {
        lifecycleScope.launch { endTrip(endAt) }
    }

    /** [endAt] is a known end time (a confirmed Bluetooth drop); otherwise it's where the car last moved. */
    private suspend fun endTrip(endAt: Long? = null) {
        if (ending) return
        ending = true
        startJob?.join()
        locationClient.removeLocationUpdates(locationCallback)
        locationActive = false
        probeJob?.cancel()
        probeJob = null
        probe = null
        exitJob?.cancel()
        exitJob = null
        exitWatch = null
        carBluetoothLost = false
        probeWatchingSteps = false
        stepWatch.stop()
        watchdogJob?.cancel()
        watchdogJob = null

        val id = tripId
        val distance = tracker?.distanceMeters ?: 0.0
        val topSpeed = tracker?.topSpeedMetersPerSecond?.takeIf { it > 0 }
        if (id != null) {
            // The drive ends where the car last moved, not minutes later when we noticed.
            val (kept, route) = writeLock.withLock {
                repository.finishRecordedTrip(id, distance, topSpeed, MIN_TRIP_METERS, System.currentTimeMillis(), endAt)
            }
            if (kept) DriverCheck.ask(this, id, distance)
            DriveState.setLive(null)
            // Even a drive too short to keep may have been a hop to the gas station.
            checkForGasStation(if (kept) id else null, route)
            if (kept) {
                // Score the drive, update the widget, and check for maintenance, fuel and budget nudges.
                val carId = writeLock.withLock { repository.trip(id)?.carId }
                withTimeoutOrNull(GARAGE_TIMEOUT_MS) {
                    runCatching { GarageReminders.afterDrive(this@DriveTrackingService, carId) }
                        .onFailure { Log.w(TAG, "Garage check failed", it) }
                }
            }
        }
        tripId = null
        tracker = null
        TrackingPrefs.setHeartbeat(this, null, 0)
        // Keep the car if its Bluetooth just started the next drive.
        if (!restartAfterEnding) triggerCarId = null
        notifiedDistanceTenths = -1L
        notifiedSpeedKmh = -1
        recentSpeeds = emptyList()
        DriveState.setActiveTrip(null)
        DriveState.setLive(null)
        ending = false

        if (restartAfterEnding) {
            restartAfterEnding = false
            val trigger = restartTrigger
            startJob = lifecycleScope.launch { startDetection(trigger) }
            return
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        DriveState.isServiceRunning = false
        stopSelf()
    }

    /**
     * Asks OpenStreetMap whether any stop on the drive was at a gas station, and if so
     * offers to log the fill-up. One small request per drive, made while we're still
     * in the foreground; a failed or slow lookup just means no prompt.
     */
    private suspend fun checkForGasStation(tripId: Long?, route: List<Fix>) {
        if (!TrackingPrefs.isStationSpottingEnabled(this)) return
        val stops = StopFinder.find(route)
        if (stops.isEmpty()) return
        val stations = withTimeoutOrNull(STATION_LOOKUP_TIMEOUT_MS) {
            withContext(Dispatchers.IO) { GasStations.fetchNear(stops) }
        } ?: return
        val visit = GasStations.match(stops, stations) ?: return
        FuelPrompt.show(this, tripId ?: -1, visit)
    }

    override fun onDestroy() {
        locationClient.removeLocationUpdates(locationCallback)
        stepWatch.stop()
        locationActive = false
        DriveState.isServiceRunning = false
        DriveState.setActiveTrip(null)
        DriveState.setLive(null)
        super.onDestroy()
    }

    private fun enterForeground(): Boolean =
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(tracker?.distanceMeters),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            true
        } catch (e: Exception) {
            // Typically missing "Allow all the time" location access, which Android
            // requires before it lets a background event start location tracking.
            Log.w(TAG, "Could not start foreground tracking", e)
            false
        }

    @SuppressLint("MissingPermission")
    private fun updateNotification(force: Boolean) {
        val distance = tracker?.distanceMeters
        val tenths = distance?.let { (it / 100).toLong() } ?: -1L
        val speedKmh = DriveState.live.value?.speedMetersPerSecond?.let { (it * 3.6).toInt() } ?: -1
        val now = System.currentTimeMillis()
        val speedChanged = kotlin.math.abs(speedKmh - notifiedSpeedKmh) >= 3 && now - notifiedAt >= 3_000
        if (!force && tenths == notifiedDistanceTenths && !speedChanged) return
        notifiedDistanceTenths = tenths
        notifiedSpeedKmh = speedKmh
        notifiedAt = now
        if (Permissions.hasNotifications(this)) {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(distance))
        }
    }

    /** [distanceMeters] is null while GPS is still checking whether we're driving. */
    private fun buildNotification(distanceMeters: Double?): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            if (distanceMeters == null) Intent(this, MainActivity::class.java) else GarageIntents.openLive(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val endDrive = PendingIntent.getForegroundService(
            this,
            1,
            Intent(this, DriveTrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, GpsTrackerApp.CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_car)
            .apply {
                if (distanceMeters == null) {
                    setContentTitle("Checking for a drive")
                    setContentText("GPS turns off again if you're not driving")
                    addAction(0, "Not driving", endDrive)
                } else {
                    val live = DriveState.live.value
                    val speed = live?.speedMetersPerSecond?.let { (it * 3.6).toInt() }
                    val top = live?.topSpeedMetersPerSecond?.takeIf { it > 0 }?.let { (it * 3.6).toInt() }
                    val avg = live?.averageSpeedMetersPerSecond?.let { (it * 3.6).toInt() }
                    setContentTitle(if (speed != null) "Recording drive · $speed km/h" else "Recording drive")
                    val km = String.format(Locale.getDefault(), "%.1f km", distanceMeters / 1000)
                    setContentText(listOfNotNull(km, avg?.let { "avg $it km/h" }, top?.let { "top $it km/h" }).joinToString(" · "))
                    setSubText("Tap for the live dash")
                    if (tripStartTime > 0) {
                        setWhen(tripStartTime)
                        setShowWhen(true)
                        setUsesChronometer(true)
                    }
                    addAction(0, "End drive", endDrive)
                }
            }
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "DriveTrackingService"
        private const val NOTIFICATION_ID = 1

        private const val ACTION_START = "com.dannylombardo.gpstracker.action.START_DRIVE"
        private const val ACTION_VEHICLE_EXIT = "com.dannylombardo.gpstracker.action.VEHICLE_EXIT"
        private const val ACTION_STOP = "com.dannylombardo.gpstracker.action.STOP_DRIVE"
        private const val EXTRA_TRIGGER = "trigger"
        private const val EXTRA_FROM_BLUETOOTH = "from_bluetooth"
        private const val EXTRA_CAR_ID = "car_id"

        private const val LOCATION_INTERVAL_MS = 5_000L
        private const val LOCATION_MIN_INTERVAL_MS = 2_000L
        private const val LOCATION_MIN_DISTANCE_M = 10f
        private const val DASH_LOCATION_INTERVAL_MS = 1_000L
        private const val LIVE_MAX_ACCURACY_M = 50f

        const val MIN_TRIP_METERS = 500.0
        private const val EXIT_GRACE_MS = 3 * 60_000L
        private const val BT_EXIT_GRACE_MS = 2 * 60_000L
        private const val EXIT_CHECK_INTERVAL_MS = 5_000L
        private const val BT_DROP_PROBE_MS = 3 * 60_000L
        private const val BT_MAX_PROBE_MS = 30 * 60_000L
        private const val STATIONARY_TIMEOUT_MS = 10 * 60_000L
        private const val STATIONARY_TIMEOUT_CAR_BT_MS = 20 * 60_000L
        const val RESUME_WINDOW_MS = 10 * 60_000L
        private const val WATCHDOG_INTERVAL_MS = 30_000L
        private const val PROBE_CHECK_INTERVAL_MS = 15_000L
        private const val STATION_LOOKUP_TIMEOUT_MS = 40_000L
        private const val GARAGE_TIMEOUT_MS = 30_000L

        fun vehicleEntered(context: Context, trigger: DriveTrigger, carId: Long? = null) =
            send(context, ACTION_START, trigger, extras = { carId?.let { putExtra(EXTRA_CAR_ID, it) } })

        fun vehicleExited(context: Context, fromBluetooth: Boolean = false) =
            send(context, ACTION_VEHICLE_EXIT, extras = { putExtra(EXTRA_FROM_BLUETOOTH, fromBluetooth) })

        /** Picks an interrupted drive back up (checks with GPS as usual if there isn't one). */
        fun resume(context: Context) = send(context, ACTION_START, DriveTrigger.ACTIVITY)

        fun startManually(context: Context) = send(context, ACTION_START, DriveTrigger.MANUAL)

        fun stopManually(context: Context) = send(context, ACTION_STOP)

        private fun send(
            context: Context,
            action: String,
            trigger: DriveTrigger? = null,
            extras: Intent.() -> Unit = {},
        ) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, DriveTrackingService::class.java)
                        .setAction(action)
                        .apply { trigger?.let { putExtra(EXTRA_TRIGGER, it.name) } }
                        .apply(extras),
                )
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Android refused to start drive tracking", e)
            }
        }
    }
}
