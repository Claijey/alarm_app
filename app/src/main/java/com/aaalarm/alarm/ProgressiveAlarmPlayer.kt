package com.aaalarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import com.aaalarm.model.SoundProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Progressive melodic alarm audio engine.
 * - Synthesizes 3 warm, acoustic-inspired melodic loops (44.1kHz PCM) or plays a picked local audio URI.
 * - Routes strictly to AudioAttributes.USAGE_ALARM.
 * - Smoothly ramps output gain from 0% to 100% over 75 seconds (60-90s specification).
 * - Supports 20-second temporary audio ducking while the user scans their QR/Barcode;
 *   automatically ramps volume back up if the code is not scanned in time.
 */
class ProgressiveAlarmPlayer(
    private val context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val alarmAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private var focusRequest: AudioFocusRequest? = null
    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var rampJob: Job? = null

    @Volatile
    private var duckUntilMillis: Long = 0L

    fun start(
        scope: CoroutineScope,
        profile: SoundProfile,
        customSoundUri: String?,
        rampDurationMs: Long = AlarmConstants.AUDIO_RAMP_DURATION_MS,
        initialGainFraction: Float = 0.01f,
        onProgress: (Float) -> Unit,
    ) {
        stop()
        duckUntilMillis = 0L
        requestAlarmAudioFocus()

        val startedCustom = if (profile == SoundProfile.CUSTOM_LOCAL && !customSoundUri.isNullOrBlank()) {
            startCustomMediaPlayer(Uri.parse(customSoundUri), initialGainFraction)
        } else {
            false
        }

        if (!startedCustom) {
            val fallbackProfile = if (profile == SoundProfile.CUSTOM_LOCAL) {
                SoundProfile.WARM_DAWN
            } else {
                profile
            }
            startSynthesizedLoop(fallbackProfile, initialGainFraction)
        }

        rampJob = scope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            var lastAppliedGain = initialGainFraction
            while (isActive) {
                val now = System.currentTimeMillis()
                val elapsed = now - startTime
                val linear = (elapsed.toFloat() / rampDurationMs.toFloat()).coerceIn(0f, 1f)
                val targetRampGain = linear.pow(1.8f).coerceIn(0.01f, 1f)

                val isDucked = now < duckUntilMillis
                val desiredGain = if (isDucked) {
                    0.05f // Whisper-quiet while scanning barcode
                } else {
                    // Smooth recovery if returning from ducking
                    if (lastAppliedGain < targetRampGain - 0.08f) {
                        (lastAppliedGain + 0.08f).coerceAtMost(targetRampGain)
                    } else {
                        targetRampGain
                    }
                }

                lastAppliedGain = desiredGain
                applyGain(desiredGain)
                onProgress(if (isDucked) 0.05f else linear)
                delay(150L)
            }
        }
    }

    /**
     * Temporarily ducks alarm volume for [durationMs] (20s during barcode scanning).
     * Volume automatically ramps back up once the window expires.
     */
    fun duckTemporarily(durationMs: Long = AlarmConstants.SCAN_DUCK_DURATION_MS): Long {
        val until = System.currentTimeMillis() + durationMs
        duckUntilMillis = until
        applyGain(0.05f)
        return until
    }

    fun stop() {
        rampJob?.cancel()
        rampJob = null
        duckUntilMillis = 0L

        runCatching {
            audioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
        audioTrack = null

        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        }
        mediaPlayer = null

        abandonAlarmAudioFocus()
    }

    private fun applyGain(gain: Float) {
        runCatching { audioTrack?.setVolume(gain) }
        runCatching { mediaPlayer?.setVolume(gain, gain) }
    }

    private fun startCustomMediaPlayer(uri: Uri, initialGain: Float): Boolean {
        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAttributes)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                setVolume(initialGain, initialGain)
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    private fun startSynthesizedLoop(profile: SoundProfile, initialGain: Float) {
        val sampleRate = 44_100
        val pcmSamples = synthesizeMelodicLoop(profile, sampleRate)
        val bufferBytes = pcmSamples.size * 2

        val track = AudioTrack.Builder()
            .setAudioAttributes(alarmAttributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track.write(pcmSamples, 0, pcmSamples.size)
        track.setLoopPoints(0, pcmSamples.size, -1)
        track.setVolume(initialGain)
        track.play()
        audioTrack = track
    }

    private fun synthesizeMelodicLoop(profile: SoundProfile, sampleRate: Int): ShortArray {
        val durationSec = 6.0
        val totalSamples = (sampleRate * durationSec).toInt()
        val mix = DoubleArray(totalSamples)

        when (profile) {
            SoundProfile.WARM_DAWN -> {
                val notes = listOf(
                    0.00 to 293.66, // D4
                    0.75 to 369.99, // F#4
                    1.50 to 440.00, // A4
                    2.25 to 554.37, // C#5
                    3.00 to 659.25, // E5
                    4.00 to 440.00, // A4
                    4.90 to 369.99, // F#4
                )
                for ((startSec, freq) in notes) {
                    addWarmBellNote(mix, sampleRate, startSec, 1.65, freq, 0.34)
                }
            }

            SoundProfile.FOREST_CHORD -> {
                val chordFreqs = listOf(261.63, 329.63, 392.00, 587.33)
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val breath = 0.55 + 0.45 * sin(2.0 * PI * (t / 3.0) - PI / 2.0)
                    var sample = 0.0
                    for ((idx, freq) in chordFreqs.withIndex()) {
                        val phase = 2.0 * PI * freq * t
                        sample += (sin(phase) * 0.75 + sin(phase * 2.0) * 0.12) * (1.0 / (idx + 1.8))
                    }
                    mix[i] += sample * breath * 0.32
                }
                val droplets = listOf(0.5 to 523.25, 2.0 to 659.25, 3.5 to 587.33, 5.0 to 392.00)
                for ((startSec, freq) in droplets) {
                    addWarmBellNote(mix, sampleRate, startSec, 1.2, freq, 0.22)
                }
            }

            SoundProfile.ANALOG_PULSE, SoundProfile.CUSTOM_LOCAL -> {
                val pulses = listOf(
                    0.00 to 440.00,
                    0.35 to 659.25,
                    1.50 to 440.00,
                    1.85 to 587.33,
                    3.00 to 440.00,
                    3.35 to 659.25,
                    4.50 to 523.25,
                    4.85 to 659.25,
                )
                for ((startSec, freq) in pulses) {
                    addWarmBellNote(mix, sampleRate, startSec, 0.85, freq, 0.36)
                }
            }
        }

        val fadeSamples = (sampleRate * 0.025).toInt()
        for (i in 0 until fadeSamples) {
            val factor = i.toDouble() / fadeSamples
            mix[i] *= factor
            mix[totalSamples - 1 - i] *= factor
        }

        return ShortArray(totalSamples) { i ->
            val clamped = mix[i].coerceIn(-0.95, 0.95)
            (clamped * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun addWarmBellNote(
        buffer: DoubleArray,
        sampleRate: Int,
        startSec: Double,
        noteDurationSec: Double,
        fundamentalHz: Double,
        amplitude: Double,
    ) {
        val startSample = (startSec * sampleRate).toInt()
        val lengthSamples = (noteDurationSec * sampleRate).toInt()
        val attackSec = 0.035

        for (i in 0 until lengthSamples) {
            val idx = (startSample + i) % buffer.size
            val t = i.toDouble() / sampleRate
            val attack = if (t < attackSec) (t / attackSec) else 1.0
            val decay = exp(-2.4 * t)
            val env = attack * decay

            val fundamental = sin(2.0 * PI * fundamentalHz * t)
            val secondHarmonic = sin(2.0 * PI * fundamentalHz * 2.0 * t) * 0.20 * exp(-4.5 * t)
            val thirdHarmonic = sin(2.0 * PI * fundamentalHz * 3.0 * t) * 0.06 * exp(-7.0 * t)

            buffer[idx] += (fundamental + secondHarmonic + thirdHarmonic) * env * amplitude
        }
    }

    private fun requestAlarmAudioFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(alarmAttributes)
            .setWillPauseWhenDucked(false)
            .build()
        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonAlarmAudioFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }
}
