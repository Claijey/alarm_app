package com.aaalarm.ui.missions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

/**
 * Hardware step mission tracker:
 * - Prefers Sensor.TYPE_STEP_COUNTER when available and ACTIVITY_RECOGNITION is granted.
 * - Falls back seamlessly to Sensor.TYPE_ACCELEROMETER with gravity-filtered peak detection
 *   so stepping works reliably on every Android device.
 */
class StepMissionTracker(
    private val context: Context,
    private val onStepUpdate: (completedSteps: Int, sensorLabel: String) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private var activeSensor: Sensor? = null
    private var usingStepCounter: Boolean = false
    private var stepCounterBaseline: Float? = null
    private var completedSteps: Int = 0

    // Gravity-isolated accelerometer step detection state
    private var filteredGravity = SensorManager.GRAVITY_EARTH
    private var lastAccelStepTimeMs = 0L

    fun start(): String {
        stop()
        completedSteps = 0
        stepCounterBaseline = null
        filteredGravity = SensorManager.GRAVITY_EARTH
        lastAccelStepTimeMs = 0L

        val canUseHardwareStepCounter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val stepSensor = if (canUseHardwareStepCounter) {
            sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        } else {
            null
        }

        return if (stepSensor != null) {
            usingStepCounter = true
            activeSensor = stepSensor
            sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI)
            "ADIM SENSÖRÜ"
        } else {
            usingStepCounter = false
            val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            activeSensor = accel
            if (accel != null) {
                sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
            }
            "İVMEÖLÇER"
        }
    }

    fun stop() {
        runCatching { sensorManager.unregisterListener(this) }
        activeSensor = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        if (usingStepCounter && event.sensor.type == Sensor.TYPE_STEP_COUNTER) {
            val totalSinceBoot = event.values.firstOrNull() ?: return
            if (stepCounterBaseline == null) {
                stepCounterBaseline = totalSinceBoot
                return
            }
            val delta = (totalSinceBoot - (stepCounterBaseline ?: totalSinceBoot)).toInt().coerceAtLeast(0)
            if (delta != completedSteps) {
                completedSteps = delta
                onStepUpdate(completedSteps, "ADIM SENSÖRÜ")
            }
        } else if (!usingStepCounter && event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            val magnitude = sqrt(x * x + y * y + z * z)

            // Low-pass filter isolates gravity; high-pass delta captures rhythmic walking impact
            filteredGravity = 0.85f * filteredGravity + 0.15f * magnitude
            val linearDelta = magnitude - filteredGravity
            val now = System.currentTimeMillis()

            if (linearDelta > 2.15f && (now - lastAccelStepTimeMs) > 340L) {
                lastAccelStepTimeMs = now
                completedSteps += 1
                onStepUpdate(completedSteps, "İVMEÖLÇER")
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
