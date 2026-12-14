package com.aaalarm.alarm

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Progressive rhythmic vibration synchronized with the 75-second melodic audio ramp,
 * pausing cleanly during temporary 20s barcode scan ducking.
 */
class ProgressiveVibrator(context: Context) {

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private var vibeJob: Job? = null

    @Volatile
    private var pausedUntilMillis: Long = 0L

    fun start(
        scope: CoroutineScope,
        rampDurationMs: Long = AlarmConstants.AUDIO_RAMP_DURATION_MS,
    ) {
        stop()
        if (!vibrator.hasVibrator()) return

        vibeJob = scope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            val hasAmp = vibrator.hasAmplitudeControl()
            delay(4_000L)

            while (isActive) {
                val now = System.currentTimeMillis()
                if (now < pausedUntilMillis) {
                    delay(500L)
                    continue
                }

                val elapsed = now - startTime
                val progress = (elapsed.toFloat() / rampDurationMs.toFloat()).coerceIn(0f, 1f)
                val amplitude = if (hasAmp) {
                    (32 + (223 * progress)).toInt().coerceIn(32, 255)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }

                val pulseMs = (160L + (240L * progress)).toLong()
                val pauseMs = (2_200L - (1_100L * progress)).toLong()

                val effect = VibrationEffect.createWaveform(
                    longArrayOf(0L, pulseMs, 180L, (pulseMs * 0.7f).toLong()),
                    intArrayOf(0, amplitude, 0, (amplitude * 0.75f).toInt().coerceAtLeast(20)),
                    -1,
                )
                runCatching { vibrator.vibrate(effect) }
                delay(pulseMs + 180L + (pulseMs * 0.7f).toLong() + pauseMs)
            }
        }
    }

    fun pauseTemporarily(durationMs: Long = AlarmConstants.SCAN_DUCK_DURATION_MS) {
        pausedUntilMillis = System.currentTimeMillis() + durationMs
        runCatching { vibrator.cancel() }
    }

    fun stop() {
        vibeJob?.cancel()
        vibeJob = null
        pausedUntilMillis = 0L
        runCatching { vibrator.cancel() }
    }
}
