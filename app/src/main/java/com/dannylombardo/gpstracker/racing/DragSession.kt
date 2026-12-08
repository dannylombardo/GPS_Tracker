package com.dannylombardo.gpstracker.racing

/**
 * Watches the satellites and the accelerometer during a performance session and cuts
 * them into runs, like a Dragy: stop, it says Ready, launch, it times everything it can,
 * and when you stop or ease off the run is finished and it re-arms for the next one.
 */
class DragSession(private val rollout: Boolean) {
    enum class Phase { WaitingForGps, Stop, Ready, Running }

    /** What [onFix] says happened. */
    sealed interface Event {
        data object Launched : Event
        data class Finished(val result: RunResult) : Event
        /** A run that never got going (crept forward, stopped again). */
        data object Discarded : Event
    }

    var phase: Phase = Phase.WaitingForGps
        private set

    /** The live result of the run in progress, refreshed on every fix. */
    var live: RunResult? = null
        private set

    /** Launch time of the run in progress, on the fix clock. */
    var launchT: Double? = null
        private set

    private val fixes = ArrayDeque<Fix>()
    private val accel = ArrayDeque<Accel>()
    private var runStartIndex = 0
    private var peakSpeed = 0.0
    private var peakT = 0.0
    private var stillSince: Double? = null
    private var creepSince: Double? = null

    fun onAccel(sample: Accel) {
        accel.addLast(sample)
        if (phase != Phase.Running) trim(sample.t)
    }

    fun onFix(fix: Fix): Event? {
        val last = fixes.lastOrNull()
        if (last != null && fix.t <= last.t) return null
        fixes.addLast(fix)
        val good = fix.accuracy == null || fix.accuracy <= MAX_ACCURACY

        when (phase) {
            Phase.WaitingForGps, Phase.Stop, Phase.Ready -> {
                trim(fix.t)
                if (!good) {
                    phase = Phase.WaitingForGps
                    stillSince = null
                    return null
                }
                if (fix.speed < RunAnalysis.STILL) {
                    creepSince = null
                    if (stillSince == null) stillSince = fix.t
                    if (fix.t - stillSince!! >= READY_AFTER || (phase == Phase.Ready)) phase = Phase.Ready
                    else if (phase == Phase.WaitingForGps) phase = Phase.Stop
                    return null
                }
                if (phase == Phase.Ready && fix.speed < RunAnalysis.MOVING) {
                    // Rolling a touch: stay ready unless it goes on (creeping up to the line).
                    if (creepSince == null) creepSince = fix.t
                    if (fix.t - creepSince!! > MAX_CREEP) {
                        phase = Phase.Stop
                        stillSince = null
                        creepSince = null
                    }
                    return null
                }
                stillSince = null
                creepSince = null
                if (phase == Phase.Ready && fix.speed >= RunAnalysis.MOVING) {
                    phase = Phase.Running
                    runStartIndex = 0
                    peakSpeed = fix.speed
                    peakT = fix.t
                    launchT = RunAnalysis.launchTime(fixes.toList(), accel.toList())
                    refresh()
                    return Event.Launched
                }
                if (fix.speed >= RunAnalysis.STILL) phase = Phase.Stop
                return null
            }
            Phase.Running -> {
                if (fix.speed > peakSpeed) {
                    peakSpeed = fix.speed
                    peakT = fix.t
                }
                refresh()
                val elapsed = fix.t - (launchT ?: fix.t)
                val stopped = fix.speed < RunAnalysis.STILL
                val easedOff = fix.t - peakT > EASED_OFF_AFTER && fix.speed < peakSpeed - 2.0 && fix.speed > 4.0
                if (stopped || easedOff || elapsed > MAX_RUN) {
                    return finish(stopped)
                }
                return null
            }
        }
    }

    /** Ends the run in progress now (e.g. the session is being stopped). */
    fun finishNow(): Event? = if (phase == Phase.Running) finish(false) else null

    private fun finish(stopped: Boolean): Event {
        val result = RunAnalysis.analyze(fixes.toList(), accel.toList(), rollout)
        live = null
        launchT = null
        phase = if (stopped) Phase.Ready else Phase.Stop
        stillSince = if (stopped) fixes.last().t else null
        val keep = fixes.takeLast(3)
        fixes.clear()
        fixes.addAll(keep)
        val lastT = keep.lastOrNull()?.t ?: 0.0
        while (accel.isNotEmpty() && accel.first().t < lastT - KEEP_BEFORE) accel.removeFirst()
        return if (result == null || peakSpeed < MIN_PEAK || result.metrics.isEmpty()) Event.Discarded else Event.Finished(result)
    }

    private fun refresh() {
        live = RunAnalysis.analyze(fixes.toList(), accel.toList(), rollout)
    }

    /** While waiting, keep only the last few seconds: enough to see the launch. */
    private fun trim(now: Double) {
        while (fixes.size > 2 && fixes.first().t < now - KEEP_BEFORE) fixes.removeFirst()
        while (accel.isNotEmpty() && accel.first().t < now - KEEP_BEFORE) accel.removeFirst()
    }

    companion object {
        const val MAX_ACCURACY = 25.0
        const val READY_AFTER = 0.9
        const val MAX_CREEP = 2.0
        const val EASED_OFF_AFTER = 6.0
        const val MAX_RUN = 150.0
        const val KEEP_BEFORE = 6.0
        /** A run has to reach about 20 km/h to be kept. */
        const val MIN_PEAK = 5.5
    }
}

/**
 * Times roll-ons (e.g. 80-120 km/h) on the move: whenever speed climbs through the
 * range, the time is taken from the last few seconds of readings.
 */
class RollOnSession(val def: MetricDef) {
    private val fixes = ArrayDeque<Fix>()
    private val accel = ArrayDeque<Accel>()
    private var armed = false

    /** True once the car has been below the start speed, so the next climb counts. */
    val isArmed get() = armed

    fun onAccel(sample: Accel) {
        accel.addLast(sample)
        while (accel.isNotEmpty() && accel.first().t < sample.t - KEEP) accel.removeFirst()
    }

    fun onFix(fix: Fix): RunResult? {
        val last = fixes.lastOrNull()
        if (last != null && fix.t <= last.t) return null
        fixes.addLast(fix)
        while (fixes.size > 2 && fixes.first().t < fix.t - KEEP) fixes.removeFirst()
        if (fix.speed < def.from) {
            armed = true
            return null
        }
        if (!armed || last == null || fix.speed < def.to || last.speed >= def.to) return null
        armed = false
        val list = fixes.toList()
        val curve = SpeedCurve.build(list, accel.toList(), list.first().t, fix.t)
        val metric = RunAnalysis.rangeTime(curve, def) ?: return null
        val endT = curve.firstUp(def.to) ?: return null
        val startT = endT - metric.seconds
        return RunAnalysis.summarize(curve, startT, startT, false, listOf(metric), list.filter { it.t >= startT }, accel.toList())
    }

    companion object {
        private const val KEEP = 45.0
    }
}
