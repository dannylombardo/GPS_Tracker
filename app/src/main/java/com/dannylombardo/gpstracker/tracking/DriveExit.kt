package com.dannylombardo.gpstracker.tracking

/**
 * Decides whether a "left the car" signal really ended the drive, by checking it against GPS.
 *
 * Neither signal is trustworthy on its own:
 * - the car's Bluetooth drops whenever another phone takes it over (a passenger connecting
 *   theirs), even though the car keeps driving, and
 * - the motion sensors now and then think we got out on a bumpy road.
 *
 * So once the grace period after the signal is over, the drive only ends if GPS hasn't seen
 * the car going at driving speed since the signal came in (with [slackMillis] for the car
 * rolling into its spot as Bluetooth drops). If the car kept driving, the signal was false and
 * is ignored: the drive carries on until we really leave the car or it stays parked.
 * When a Bluetooth drop is confirmed, the drive ends at the moment Bluetooth dropped.
 */
object DriveExit {
    /** Driving speed seen this soon after the signal still counts as pulling into the spot. */
    const val DEFAULT_SLACK_MS = 30_000L

    fun shouldEnd(
        signalAtMillis: Long,
        lastDrivingMillis: Long,
        slackMillis: Long = DEFAULT_SLACK_MS,
    ): Boolean = lastDrivingMillis <= signalAtMillis + slackMillis
}

/** What to do about a "left the car" signal right now. */
sealed interface ExitVerdict {
    /** Not sure yet: look again shortly. */
    data object Wait : ExitVerdict

    /** The drive is over. [endAtMillis] is when it ended, or null to let [IdleTail] work it out. */
    data class End(val endAtMillis: Long?) : ExitVerdict

    /** GPS shows the car still driving after the signal: it was false (e.g. a passenger's phone took the Bluetooth). */
    data object StillDriving : ExitVerdict
}

/**
 * Follows one "left the car" signal until it's clear whether the drive is over.
 *
 * - Walking (the step counter counting [WALK_STEPS] steps since the signal while GPS shows no
 *   driving for [WALK_QUIET_MS]) ends the drive at once.
 * - GPS seeing driving speed after the signal means the signal was false.
 * - Otherwise the drive ends once [graceMillis] has passed with no driving, so a car that parked
 *   and was left still ends even if the phone has no step counter.
 *
 * [carryOn] is set once a car Bluetooth drop turned out false while the car kept driving. The
 * Bluetooth is still gone, so from then on only walking (or the other end rules) ends the drive,
 * not the timer: a long red light mustn't end it.
 */
data class ExitWatch(
    val signalAtMillis: Long,
    val fromBluetooth: Boolean,
    val graceMillis: Long,
    val carryOn: Boolean = false,
) {
    fun decide(nowMillis: Long, lastDrivingMillis: Long?, stepsSinceSignal: Int?): ExitVerdict {
        val lastDriving = lastDrivingMillis ?: Long.MIN_VALUE
        val drivingSince = lastDrivingMillis != null &&
            !DriveExit.shouldEnd(signalAtMillis, lastDrivingMillis)
        val walking = stepsSinceSignal != null && stepsSinceSignal >= WALK_STEPS &&
            (lastDrivingMillis == null || nowMillis - lastDriving >= WALK_QUIET_MS)
        // A Bluetooth drop that's confirmed marks exactly when the drive ended.
        fun endAt() = if (fromBluetooth && !carryOn) maxOf(signalAtMillis, lastDrivingMillis ?: 0L) else null
        return when {
            walking -> ExitVerdict.End(if (drivingSince) null else endAt())
            drivingSince -> ExitVerdict.StillDriving
            carryOn -> ExitVerdict.Wait
            nowMillis - signalAtMillis >= graceMillis -> ExitVerdict.End(endAt())
            else -> ExitVerdict.Wait
        }
    }

    companion object {
        /** Steps after the signal that mean we're walking, not bumping along in the car. */
        const val WALK_STEPS = 12

        /** GPS must have shown no driving for this long before steps count as walking away. */
        const val WALK_QUIET_MS = 20_000L
    }
}
