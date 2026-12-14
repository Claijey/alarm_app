package com.aaalarm.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.aaalarm.data.AlarmRepository
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.PRIMARY_ALARM_ID
import com.aaalarm.model.SoundProfile
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Foreground service owning Dawn Simulation, Anti-Snooze Ringing Alarm (with 20s scan audio ducking),
 * and the 5-minute Wake-Up Check (with automatic 30-second alarm re-trigger watchdog).
 */
@AndroidEntryPoint
class AlarmForegroundService : Service() {

    @Inject
    lateinit var alarmRepository: AlarmRepository

    @Inject
    lateinit var alarmScheduler: AlarmScheduler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var audioPlayer: ProgressiveAlarmPlayer
    private lateinit var progressiveVibrator: ProgressiveVibrator

    private var activeSchedule: AlarmSchedule? = null
    private var wakeUpCheckTimeoutJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        AlarmNotificationHelper.ensureChannels(this)
        audioPlayer = ProgressiveAlarmPlayer(this)
        progressiveVibrator = ProgressiveVibrator(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            AlarmConstants.ACTION_START_DAWN -> handleStartDawn(intent)
            AlarmConstants.ACTION_TRIGGER_ALARM -> handleTriggerAlarm(intent)
            AlarmConstants.ACTION_DUCK_AUDIO -> handleDuckAudio()
            AlarmConstants.ACTION_SNOOZE -> handleSnooze(intent)
            AlarmConstants.ACTION_DISMISS -> handleDismiss(intent)
            AlarmConstants.ACTION_WAKE_UP_CHECK -> handleWakeUpCheck(intent)
            AlarmConstants.ACTION_CONFIRM_AWAKE -> handleConfirmAwake(intent)
        }
        return START_NOT_STICKY
    }

    private fun handleStartDawn(intent: Intent) {
        AlarmWakeLock.acquire(this)
        cancelWakeUpCheckWatchdog()

        val alarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, PRIMARY_ALARM_ID)
        val wakeMinutes = intent.getIntExtra(AlarmConstants.EXTRA_WAKE_MINUTES, 7 * 60)
        val now = System.currentTimeMillis()
        val dawnStart = intent.getLongExtra(AlarmConstants.EXTRA_DAWN_START_MILLIS, now)
        val alarmTrigger = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_TRIGGER_MILLIS, now + 15 * 60_000L)
        val profile = SoundProfile.fromName(
            intent.getStringExtra(AlarmConstants.EXTRA_SOUND_PROFILE) ?: SoundProfile.WARM_DAWN.name,
        )

        val initialSession = ActiveAlarmSession(
            alarmId = alarmId,
            phase = ActiveAlarmPhase.DAWN,
            wakeMinutes = wakeMinutes,
            dawnStartMillis = dawnStart,
            alarmTriggerMillis = alarmTrigger,
            soundProfile = profile,
        )
        AlarmSessionState.update(initialSession)
        promoteToForeground(initialSession)
        launchSessionActivity(initialSession)

        // Hydrate full mission configuration from Room
        serviceScope.launch {
            val persisted = withContext(Dispatchers.IO) { alarmRepository.getAlarmById(alarmId) }
            activeSchedule = persisted
            val current = AlarmSessionState.session.value
            if (current != null && current.phase == ActiveAlarmPhase.DAWN) {
                val hydrated = current.withScheduleMetadata(persisted)
                AlarmSessionState.update(hydrated)
                promoteToForeground(hydrated)
            }
        }
    }

    private fun handleTriggerAlarm(intent: Intent) {
        AlarmWakeLock.acquire(this)
        cancelWakeUpCheckWatchdog()

        val alarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, PRIMARY_ALARM_ID)
        val wakeMinutes = intent.getIntExtra(AlarmConstants.EXTRA_WAKE_MINUTES, 7 * 60)
        val now = System.currentTimeMillis()
        val dawnStart = intent.getLongExtra(AlarmConstants.EXTRA_DAWN_START_MILLIS, now)
        val alarmTrigger = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_TRIGGER_MILLIS, now)
        val profile = SoundProfile.fromName(
            intent.getStringExtra(AlarmConstants.EXTRA_SOUND_PROFILE) ?: SoundProfile.WARM_DAWN.name,
        )
        val fallbackUri = intent.getStringExtra(AlarmConstants.EXTRA_CUSTOM_SOUND_URI)
        val fallbackVib = intent.getBooleanExtra(AlarmConstants.EXTRA_PROGRESSIVE_VIBRATION, true)

        val immediateSession = ActiveAlarmSession(
            alarmId = alarmId,
            phase = ActiveAlarmPhase.RINGING,
            wakeMinutes = wakeMinutes,
            dawnStartMillis = dawnStart,
            alarmTriggerMillis = alarmTrigger,
            soundProfile = profile,
        )
        AlarmSessionState.update(immediateSession)
        promoteToForeground(immediateSession)

        serviceScope.launch {
            val persisted = withContext(Dispatchers.IO) { alarmRepository.getAlarmById(alarmId) }
            activeSchedule = persisted
            val hydratedSession = immediateSession.withScheduleMetadata(persisted)
            AlarmSessionState.update(hydratedSession)
            promoteToForeground(hydratedSession)
            launchSessionActivity(hydratedSession)

            startRingingAudioAndVibration(
                profile = persisted.soundProfile,
                customUri = persisted.customSoundUri ?: fallbackUri,
                enableVibration = persisted.progressiveVibration && fallbackVib,
            )
        }
    }

    private fun handleDuckAudio() {
        val current = AlarmSessionState.session.value ?: return
        if (current.phase != ActiveAlarmPhase.RINGING) return

        val duckUntil = audioPlayer.duckTemporarily(AlarmConstants.SCAN_DUCK_DURATION_MS)
        progressiveVibrator.pauseTemporarily(AlarmConstants.SCAN_DUCK_DURATION_MS)
        AlarmSessionState.updateAudioDuckUntil(duckUntil)
    }

    private fun handleWakeUpCheck(intent: Intent) {
        AlarmWakeLock.acquire(this)
        cancelWakeUpCheckWatchdog()

        val alarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, PRIMARY_ALARM_ID)
        val wakeMinutes = intent.getIntExtra(AlarmConstants.EXTRA_WAKE_MINUTES, 7 * 60)
        val now = System.currentTimeMillis()
        val deadline = now + AlarmConstants.WAKE_UP_CHECK_WINDOW_MS
        val profile = SoundProfile.fromName(
            intent.getStringExtra(AlarmConstants.EXTRA_SOUND_PROFILE) ?: SoundProfile.WARM_DAWN.name,
        )

        val checkSession = ActiveAlarmSession(
            alarmId = alarmId,
            phase = ActiveAlarmPhase.WAKE_UP_CHECK,
            wakeMinutes = wakeMinutes,
            dawnStartMillis = now,
            alarmTriggerMillis = now,
            soundProfile = profile,
            wakeUpCheckDeadlineMillis = deadline,
        )
        AlarmSessionState.update(checkSession)
        promoteToForeground(checkSession)
        launchSessionActivity(checkSession)

        // Gentle soft wake-up check chime so user notices the 30-second prompt
        audioPlayer.start(
            scope = serviceScope,
            profile = SoundProfile.ANALOG_PULSE,
            customSoundUri = null,
            rampDurationMs = AlarmConstants.WAKE_UP_CHECK_WINDOW_MS,
            initialGainFraction = 0.20f,
            onProgress = {},
        )
        progressiveVibrator.start(
            scope = serviceScope,
            rampDurationMs = AlarmConstants.WAKE_UP_CHECK_WINDOW_MS,
        )

        // Authoritative 30-second server-side watchdog: if user didn't confirm "Ayaktayım", restart full alarm!
        wakeUpCheckTimeoutJob = serviceScope.launch {
            delay(AlarmConstants.WAKE_UP_CHECK_WINDOW_MS)
            val live = AlarmSessionState.session.value
            if (live != null && live.phase == ActiveAlarmPhase.WAKE_UP_CHECK) {
                restartFullAlarmAfterMissedCheck(alarmId)
            }
        }
    }

    private suspend fun restartFullAlarmAfterMissedCheck(alarmId: Long) {
        audioPlayer.stop()
        progressiveVibrator.stop()
        val persisted = withContext(Dispatchers.IO) { alarmRepository.getAlarmById(alarmId) }
        activeSchedule = persisted
        val now = System.currentTimeMillis()
        val ringingSession = ActiveAlarmSession(
            alarmId = alarmId,
            phase = ActiveAlarmPhase.RINGING,
            wakeMinutes = persisted.wakeMinutes,
            dawnStartMillis = now,
            alarmTriggerMillis = now,
            soundProfile = persisted.soundProfile,
        ).withScheduleMetadata(persisted)

        AlarmSessionState.update(ringingSession)
        promoteToForeground(ringingSession)
        launchSessionActivity(ringingSession)

        startRingingAudioAndVibration(
            profile = persisted.soundProfile,
            customUri = persisted.customSoundUri,
            enableVibration = persisted.progressiveVibration,
        )
    }

    private fun handleConfirmAwake(intent: Intent) {
        val current = AlarmSessionState.session.value
        val alarmId = intent.getLongExtra(
            AlarmConstants.EXTRA_ALARM_ID,
            current?.alarmId ?: PRIMARY_ALARM_ID,
        )
        cancelWakeUpCheckWatchdog()
        alarmScheduler.cancelWakeUpCheck(alarmId)
        stopPlaybackAndCleanup()
        stopSelf()
    }

    private fun handleSnooze(intent: Intent) {
        val current = AlarmSessionState.session.value
        val alarmId = intent.getLongExtra(
            AlarmConstants.EXTRA_ALARM_ID,
            current?.alarmId ?: PRIMARY_ALARM_ID,
        )
        val wakeMinutes = intent.getIntExtra(
            AlarmConstants.EXTRA_WAKE_MINUTES,
            current?.wakeMinutes ?: 7 * 60,
        )
        val profile = current?.soundProfile ?: SoundProfile.fromName(
            intent.getStringExtra(AlarmConstants.EXTRA_SOUND_PROFILE) ?: SoundProfile.WARM_DAWN.name,
        )
        val schedule = activeSchedule

        cancelWakeUpCheckWatchdog()
        stopPlaybackAndCleanup()
        alarmScheduler.scheduleSnooze(
            alarmId = alarmId,
            wakeMinutes = wakeMinutes,
            soundProfile = profile,
            customSoundUri = schedule?.customSoundUri,
            progressiveVibration = schedule?.progressiveVibration ?: true,
        )
        stopSelf()
    }

    private fun handleDismiss(intent: Intent) {
        val current = AlarmSessionState.session.value
        val alarmId = intent.getLongExtra(
            AlarmConstants.EXTRA_ALARM_ID,
            current?.alarmId ?: PRIMARY_ALARM_ID,
        )
        val skipWakeUpCheck = intent.getBooleanExtra(AlarmConstants.EXTRA_SKIP_WAKE_UP_CHECK, false)
        val wasRinging = current?.phase == ActiveAlarmPhase.RINGING

        cancelWakeUpCheckWatchdog()
        stopPlaybackAndCleanup()
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                alarmRepository.onAlarmDismissed(
                    alarmId = alarmId,
                    scheduleWakeUpCheckIfEnabled = wasRinging && !skipWakeUpCheck,
                )
            }
            stopSelf()
        }
    }

    private fun startRingingAudioAndVibration(
        profile: SoundProfile,
        customUri: String?,
        enableVibration: Boolean,
    ) {
        audioPlayer.start(
            scope = serviceScope,
            profile = profile,
            customSoundUri = customUri,
            rampDurationMs = AlarmConstants.AUDIO_RAMP_DURATION_MS,
            onProgress = { progress ->
                AlarmSessionState.updateVolumeProgress(progress)
            },
        )
        if (enableVibration) {
            progressiveVibrator.start(
                scope = serviceScope,
                rampDurationMs = AlarmConstants.AUDIO_RAMP_DURATION_MS,
            )
        }
    }

    private fun promoteToForeground(session: ActiveAlarmSession) {
        val notification = AlarmNotificationHelper.buildActiveAlarmNotification(this, session)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            AlarmConstants.NOTIFICATION_ID_ALARM,
            notification,
            serviceType,
        )
    }

    private fun launchSessionActivity(session: ActiveAlarmSession) {
        val activityIntent = AlarmNotificationHelper.buildFullScreenIntent(this, session)
        runCatching { startActivity(activityIntent) }
    }

    private fun cancelWakeUpCheckWatchdog() {
        wakeUpCheckTimeoutJob?.cancel()
        wakeUpCheckTimeoutJob = null
    }

    private fun stopPlaybackAndCleanup() {
        audioPlayer.stop()
        progressiveVibrator.stop()
        AlarmSessionState.update(null)
        AlarmWakeLock.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        cancelWakeUpCheckWatchdog()
        audioPlayer.stop()
        progressiveVibrator.stop()
        AlarmSessionState.update(null)
        AlarmWakeLock.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ActiveAlarmSession.withScheduleMetadata(schedule: AlarmSchedule): ActiveAlarmSession =
        copy(
            soundProfile = schedule.soundProfile,
            missionType = schedule.missionType,
            targetStepCount = schedule.targetStepCount,
            targetShakeCount = schedule.targetShakeCount,
            registeredBarcodeValue = schedule.registeredBarcodeValue,
            registeredBarcodeFormat = schedule.registeredBarcodeFormat,
            allowSnooze = schedule.allowSnooze,
            wakeUpCheckEnabled = schedule.wakeUpCheckEnabled,
        )
}
