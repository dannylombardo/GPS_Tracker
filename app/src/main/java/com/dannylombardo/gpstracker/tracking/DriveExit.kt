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
