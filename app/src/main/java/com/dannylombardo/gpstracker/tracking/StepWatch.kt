package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Counts steps with the phone's step counter, to tell walking away from the car apart from
 * sitting in it. Low power (the counting happens in the sensor hub) and only on while a
 * "left the car" signal is being checked. Needs the physical activity permission, which
 * automatic tracking already asks for. [steps] is null when the phone can't count steps.
 */
class StepWatch(context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val counter: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val detector: Sensor? = if (counter == null) sensors?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) else null
    private val allowed = Permissions.hasActivityRecognition(context)

    private var running = false
    private var baseline: Float? = null
    private var counted = 0

    val isAvailable: Boolean get() = allowed && (counter != null || detector != null)

    /** Steps since [start] (or the last [reset]), or null without a step counter. */
    val steps: Int? get() = if (running) counted else null

    fun start() {
        if (running || !isAvailable) return
        val sensor = counter ?: detector ?: return
        baseline = null
        counted = 0
        running = try {
            sensors?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, REPORT_LATENCY_US) == true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Starts counting from zero again. */
    fun reset() {
        baseline = null
        counted = 0
    }

    fun stop() {
        if (!running) return
        sensors?.unregisterListener(this)
        running = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                // The counter is a running total since boot, so count from the first reading.
                val total = event.values.firstOrNull() ?: return
                val start = baseline ?: total.also { baseline = it }
                counted = (total - start).toInt().coerceAtLeast(0)
            }
            Sensor.TYPE_STEP_DETECTOR -> counted += 1
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val REPORT_LATENCY_US = 3_000_000
    }
}
