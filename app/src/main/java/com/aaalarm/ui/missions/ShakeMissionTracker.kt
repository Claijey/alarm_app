package com.aaalarm.ui.missions

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Hardware accelerometer shake mission tracker.
 * Computes G-force magnitude and counts deliberate vigorous shakes above [SHAKE_THRESHOLD_G]
 * with a crisp [SHAKE_DEBOUNCE_MS] refractory window so gentle handling does not false-trigger.
 */
class ShakeMissionTracker(
    context: Context,
    private val onShakeDetected: (completedShakes: Int, peakGForce: Float) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var accelerometer: Sensor? = null

    private var completedShakes: Int = 0
    private var lastShakeTimeMs: Long = 0L

    fun start(): Boolean {
        stop()
        completedShakes = 0
        lastShakeTimeMs = 0L

        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        accelerometer = accel
        if (accel != null) {
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
            return true
        }
        return false
    }

    fun stop() {
        runCatching { sensorManager.unregisterListener(this) }
        accelerometer = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        val now = System.currentTimeMillis()
        if (gForce >= SHAKE_THRESHOLD_G && (now - lastShakeTimeMs) >= SHAKE_DEBOUNCE_MS) {
            lastShakeTimeMs = now
            completedShakes += 1
            onShakeDetected(completedShakes, gForce)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val SHAKE_THRESHOLD_G = 2.25f
        private const val SHAKE_DEBOUNCE_MS = 260L
    }
}
