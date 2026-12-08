package com.dannylombardo.gpstracker.tracking

import kotlin.math.exp

/**
 * Turns GPS speed readings, which arrive every second or few, into a speed that glides
 * frame by frame for the live dash. Between readings it carries on at the rate the
 * last two readings were changing (for a short while only, so a late reading can't
 * run away with it), and eases the shown value towards that guess rather than jumping.
 * Pure Kotlin, so it's unit-tested; times are the phone's clock, in milliseconds.
 */
class SpeedSmoother(
    private val easeMillis: Double = 350.0,
    private val maxCarryMillis: Long = 1_500,
    private val maxAccel: Double = 8.0,
) {
    private var lastSpeed: Double? = null
    private var lastAt = 0L
    private var accel = 0.0
    private var shown: Double? = null
    private var steppedAt = 0L

    /** A new GPS reading of [speed] m/s, received at [atMillis]; null when GPS has no speed. */
    fun onReading(speed: Double?, atMillis: Long) {
        val previous = lastSpeed
        if (speed == null) {
            lastSpeed = null
            accel = 0.0
            return
        }
        val gap = atMillis - lastAt
        accel = if (previous != null && gap in 1..6_000) {
            ((speed - previous) / (gap / 1000.0)).coerceIn(-maxAccel, maxAccel)
        } else {
            0.0
        }
        lastSpeed = speed
        lastAt = atMillis
        if (shown == null) {
            shown = speed
            steppedAt = atMillis
        }
    }

    /** Where the speed is likely to be at [nowMillis], from the last reading and its trend. */
    fun predicted(nowMillis: Long): Double? {
        val speed = lastSpeed ?: return null
        val carry = (nowMillis - lastAt).coerceIn(0, maxCarryMillis) / 1000.0
        return (speed + accel * carry).coerceAtLeast(0.0)
    }

    /** The speed to draw at [nowMillis] (m/s), or null when there's nothing to show. */
    fun step(nowMillis: Long): Double? {
        val target = predicted(nowMillis)
        val current = shown
        if (target == null) {
            shown = null
            return null
        }
        val dt = (nowMillis - steppedAt).coerceIn(0, 1_000)
        steppedAt = nowMillis
        val next = if (current == null) target else current + (target - current) * (1 - exp(-dt / easeMillis))
        shown = next
        return next
    }
}
