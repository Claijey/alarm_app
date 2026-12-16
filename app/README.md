# `:app` Modülü

AAALarm Android uygulamasının Jetpack Compose + MVVM + Room + Hilt + Alarm/Şafak + Anti-Snooze + Pasif Uyku Koçu modülü (Faz 1–4).

## Paket Yapısı

- `com.aaalarm.AAALarmApplication` — `@HiltAndroidApp` giriş noktası, bildirim kanalları, pasif ekran/şarj dinleyici ve Sleep API kaydı.
- `com.aaalarm.MainActivity` — `@AndroidEntryPoint` edge-to-edge ana aktivite.
- `com.aaalarm.di` — `AppModule` (Room v5, `AlarmDao`, `SleepSessionDao`, `AlarmManager`).
- `com.aaalarm.data` & `com.aaalarm.data.local` — `AlarmEntity`, `AlarmDao`, `SleepSessionEntity`, `SleepSessionDao`, `AAALarmDatabase`, `AlarmRepository`, `SleepRepository`, `OnboardingPreferences`.
- `com.aaalarm.domain` — `SleepCoachUseCase` (7 günlük özet, 0–100 tutarlılık skoru, 90 dk döngü hesabı, >45 dk kademeli 15–30 dk kaydırma, 45 dk hazırlık bildirimi hesabı).
- `com.aaalarm.sleep` — `SleepApiManager`, `SleepSegmentReceiver`, `PassiveSleepReceiver`, `PassiveSleepStateStore`, `WindDownWorker`, `WindDownScheduler`.
- `com.aaalarm.alarm` — `AlarmScheduler`, `AlarmReceiver`, `BootReceiver`, `AlarmForegroundService`, `ProgressiveAlarmPlayer` (gerçek `res/raw/*.ogg` `MediaPlayer` + 15/20 dk `0.02f->0.28f` ön-uyandırma doğa sesi + crossfade), `ProgressiveVibrator`, `AlarmNotificationHelper`, `AlarmWakeLock`.
- `com.aaalarm.ui.dawn` — `DawnAlarmActivity`, `WakeUpCheckActivity`.
- `com.aaalarm.ui.missions` — `BarcodeScannerView`, `StepMissionTracker`, `ShakeMissionTracker`, `EmergencyHoldButton`.
- `com.aaalarm.ui.permissions` — `PermissionHelper`, `PermissionWizardScreen`.
- `com.aaalarm.ui.theme` — `Theme.kt`.
- `com.aaalarm.ui.components` — `CircularSleepArc`, `SleepTimelineChart`, `AmbientGlowBackdrop`, `BedsideCard`, `BedsideSwitch`, `AppIcons`.
- `com.aaalarm.ui.screens.{home,alarm,analytics}` — Ekranlar ve `@HiltViewModel` sınıfları.
- `src/test/java/com/aaalarm/domain/SleepCoachUseCaseTest.kt` — `SleepCoachUseCase` birim testleri.
