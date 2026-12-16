package com.aaalarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.annotation.RawRes
import com.aaalarm.R
import com.aaalarm.model.PreWakeNatureSound
import com.aaalarm.model.SoundProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * Pure MediaPlayer-based acoustic alarm & subconscious pre-wake nature audio engine.
 *
 * - Zero synthetic/code-generated waveforms (no AudioTrack/PCM/ToneGenerator).
 * - Uses genuine royalty-free recordings bundled in res/raw/ or a user-picked local audio URI.
 * - Pre-Wake Nature Layer: loops birdsong or gentle stream via MediaPlayer, ramping imperceptibly
 *   from 0.02f -> 0.28f over 15–20 minutes (synchronized with Dawn Simulation).
 * - Crossfade Transition: when main alarm time arrives, smoothly fades out the pre-wake nature
 *   track over 4.5s while the selected acoustic melodic alarm climbs from 0% -> 100% over 75s.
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

    // Channel 1: 15–20 minute subconscious pre-wake nature loop
    private var preWakePlayer: MediaPlayer? = null
    private var preWakeRampJob: Job? = null
    private var preWakeFadeOutJob: Job? = null
    @Volatile
    private var currentPreWakeVolume: Float = AlarmConstants.PRE_WAKE_START_VOLUME

    // Channel 2: 60–90 second progressive melodic main alarm loop
    private var mainPlayer: MediaPlayer? = null
    private var mainRampJob: Job? = null
    @Volatile
    private var duckUntilMillis: Long = 0L

    /**
     * Starts the 15–20 minute subconscious pre-wake nature sound loop.
     * Climbs very gradually from 0.02f (inaudible) to 0.28f (gentle background ambience).
     */
    fun startPreWakeNature(
        scope: CoroutineScope,
        natureSound: PreWakeNatureSound,
        rampDurationMs: Long,
    ) {
        stopPreWakeNatureImmediate()
        requestAlarmAudioFocus()

        val player = createRawMediaPlayer(
            rawResId = natureSound.rawResId,
            initialVolume = AlarmConstants.PRE_WAKE_START_VOLUME,
        ) ?: return

        preWakePlayer = player
        currentPreWakeVolume = AlarmConstants.PRE_WAKE_START_VOLUME
        val safeDurationMs = rampDurationMs.coerceAtLeast(10_000L)

        preWakeRampJob = scope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            val minVol = AlarmConstants.PRE_WAKE_START_VOLUME
            val maxVol = AlarmConstants.PRE_WAKE_TARGET_VOLUME
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val progress = (elapsed.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
                val vol = (minVol + (maxVol - minVol) * progress.pow(1.4f)).coerceIn(minVol, maxVol)
                currentPreWakeVolume = vol
                runCatching { preWakePlayer?.setVolume(vol, vol) }
                if (progress >= 1f) break
                delay(500L)
            }
        }
    }

    /**
     * Smoothly fades out the pre-wake nature track while the main melodic alarm enters.
     */
    fun fadeOutPreWakeNature(
        scope: CoroutineScope,
        fadeDurationMs: Long = AlarmConstants.PRE_WAKE_FADE_OUT_MS,
    ) {
        preWakeRampJob?.cancel()
        preWakeRampJob = null

        val playerToFade = preWakePlayer ?: return
        preWakePlayer = null

        val startVol = currentPreWakeVolume.coerceIn(0.01f, AlarmConstants.PRE_WAKE_TARGET_VOLUME)
        preWakeFadeOutJob?.cancel()
        preWakeFadeOutJob = scope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val fraction = (1f - (elapsed.toFloat() / fadeDurationMs.toFloat())).coerceIn(0f, 1f)
                val vol = startVol * fraction
                runCatching { playerToFade.setVolume(vol, vol) }
                if (fraction <= 0f) break
                delay(100L)
            }
            releasePlayerSafely(playerToFade)
        }
    }

    /**
     * Starts the main acoustic melodic alarm (or user-selected local audio URI)
     * and smoothly crossfades out any active pre-wake nature audio.
     */
    fun startMainAlarm(
        scope: CoroutineScope,
        profile: SoundProfile,
        customSoundUri: String?,
        rampDurationMs: Long = AlarmConstants.AUDIO_RAMP_DURATION_MS,
        initialGainFraction: Float = 0.01f,
        onProgress: (Float) -> Unit,
    ) {
        // Crossfade out any running pre-wake nature sound instead of cutting abruptly
        fadeOutPreWakeNature(scope)
        stopMainAlarmOnly()

        duckUntilMillis = 0L
        requestAlarmAudioFocus()

        val player = if (profile == SoundProfile.CUSTOM_LOCAL && !customSoundUri.isNullOrBlank()) {
            createUriMediaPlayer(Uri.parse(customSoundUri), initialGainFraction)
                ?: createRawMediaPlayer(R.raw.alarm_morning_piano, initialGainFraction)
        } else {
            val resId = profile.rawResId ?: R.raw.alarm_morning_piano
            createRawMediaPlayer(resId, initialGainFraction)
        } ?: return

        mainPlayer = player

        mainRampJob = scope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            var lastAppliedGain = initialGainFraction
            while (isActive) {
                val now = System.currentTimeMillis()
                val elapsed = now - startTime
                val linear = (elapsed.toFloat() / rampDurationMs.toFloat()).coerceIn(0f, 1f)
                val targetRampGain = linear.pow(1.8f).coerceIn(0.01f, 1f)

                val isDucked = now < duckUntilMillis
                val desiredGain = if (isDucked) {
                    0.05f // Whisper-quiet during 20s barcode scan window
                } else if (lastAppliedGain < targetRampGain - 0.08f) {
                    (lastAppliedGain + 0.08f).coerceAtMost(targetRampGain)
                } else {
                    targetRampGain
                }

                lastAppliedGain = desiredGain
                runCatching { mainPlayer?.setVolume(desiredGain, desiredGain) }
                onProgress(if (isDucked) 0.05f else linear)
                delay(150L)
            }
        }
    }

    /**
     * Temporarily ducks main alarm volume for [durationMs] (20s during barcode scanning).
     */
    fun duckTemporarily(durationMs: Long = AlarmConstants.SCAN_DUCK_DURATION_MS): Long {
        val until = System.currentTimeMillis() + durationMs
        duckUntilMillis = until
        runCatching { mainPlayer?.setVolume(0.05f, 0.05f) }
        return until
    }

    fun stopAll() {
        stopPreWakeNatureImmediate()
        stopMainAlarmOnly()
        abandonAlarmAudioFocus()
    }

    private fun stopPreWakeNatureImmediate() {
        preWakeRampJob?.cancel()
        preWakeRampJob = null
        preWakeFadeOutJob?.cancel()
        preWakeFadeOutJob = null
        releasePlayerSafely(preWakePlayer)
        preWakePlayer = null
    }

    private fun stopMainAlarmOnly() {
        mainRampJob?.cancel()
        mainRampJob = null
        duckUntilMillis = 0L
        releasePlayerSafely(mainPlayer)
        mainPlayer = null
    }

    private fun createRawMediaPlayer(@RawRes rawResId: Int, initialVolume: Float): MediaPlayer? {
        return runCatching {
            val afd = context.resources.openRawResourceFd(rawResId)
            val player = MediaPlayer()
            try {
                player.setAudioAttributes(alarmAttributes)
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                player.isLooping = true
                player.prepare()
                player.setVolume(initialVolume, initialVolume)
                player.start()
                player
            } catch (t: Throwable) {
                releasePlayerSafely(player)
                throw t
            } finally {
                runCatching { afd.close() }
            }
        }.getOrNull()
    }

    private fun createUriMediaPlayer(uri: Uri, initialVolume: Float): MediaPlayer? {
        return runCatching {
            MediaPlayer().apply {
                setAudioAttributes(alarmAttributes)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                setVolume(initialVolume, initialVolume)
                start()
            }
        }.getOrNull()
    }

    private fun releasePlayerSafely(player: MediaPlayer?) {
        if (player == null) return
        runCatching {
            if (player.isPlaying) {
                player.stop()
            }
        }
        runCatching { player.release() }
    }

    private fun requestAlarmAudioFocus() {
        if (focusRequest != null) return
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
