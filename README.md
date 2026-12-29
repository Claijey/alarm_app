# AAALarm

![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-16181D?style=flat-square&labelColor=0D0E11&color=F5A65B)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-16181D?style=flat-square&labelColor=0D0E11&color=6B7FA3)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-16181D?style=flat-square&labelColor=0D0E11&color=F5A65B)
![Tests](https://img.shields.io/badge/Unit%20Tests-30%2F30%20Passing-16181D?style=flat-square&labelColor=0D0E11&color=6B7FA3)

**AAALarm** is a circadian-first Android alarm clock, dawn simulator, anti-snooze mission engine, and passive sleep coach crafted with a calm, tactile warm-dark bedside instrument aesthetic inspired by Braun, Oura, Apple Sleep, and Rise Science.

> **[Download Latest APK (Releases)](https://github.com/Claijey/alarm_app/releases/latest)**

---

## Key Features

### 1. Tactile Circadian UI & Design System
- **24-Hour Interactive Circular Sleep Arc (`CircularSleepArc`):** Custom Jetpack Compose Canvas dial with draggable **Moon** (bedtime), **Sun** (wake), and arc body handles, radial **90-minute sleep cycle notches**, and tactile `HapticFeedbackType.TextHandleMove` snaps every 5 minutes (+ 1-minute fine steppers).
- **Ambient Circadian Backdrop (`AmbientGlowBackdrop`):** Top atmospheric glow on the Home screen shifting subtly from calm deep night blue at night to warm amber near dawn.
- **Anti-AI-Slop Warm Dark Mode:** Zero purple/neon gradients, zero UI emojis (custom `1.5dp` stroke vector icon set), zero nested cards, zero heavy shadows (`0.dp` elevation), bundled **Plus Jakarta Sans** with OpenType `tnum` (tabular numerals) for jitter-free clocks.

| Role | Token | Hex |
| --- | --- | --- |
| Background | Deep Warm Obsidian | `#0D0E11` |
| Card Surface | Flat Instrument Surface (`1dp` `#23262E` border) | `#16181D` |
| Primary Text | Warm Off-White | `#F4F1EA` |
| Dawn / Active Accent | Warm Amber -> Deep Amber | `#F5A65B` / `#E87A3E` |
| Night / Sleep Accent | Calm Night Blue | `#6B7FA3` |

### 2. Doze-Proof Alarm & Sunrise Dawn Engine
- **Exact Scheduling (`AlarmManager.setAlarmClock`):** Exempt from Doze Mode and App Standby; paired with partial `WakeLock` handoff (`AlarmReceiver`), `mediaPlayback` `AlarmForegroundService`, full-screen lockscreen intent, and `BootReceiver` rescheduling after reboots or timezone changes.
- **Full-Screen Sunrise Dawn Simulation (`DawnAlarmActivity`):** Toggleable on/off with flexible lead durations (`1 dk test`, `5 / 10 / 15 / 20 / 30 min`). Uses independent `AlarmManager.setAlarmClock()`, `PRIORITY_MAX` + `setFullScreenIntent(..., true)`, `setShowWhenLocked(true)`, `setTurnScreenOn(true)`, `FLAG_KEEP_SCREEN_ON`, and a short physical `SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP` to wake turned-off locked displays automatically, ramping `#1F0D00 -> #FF8C2B -> #FFF7E6` and window brightness `0.01f -> 1.0f` before restoring system brightness on exit.
- **Real Acoustic Alarm & 15–20 Min Pre-Wake Nature Layer (`res/raw/`):** Zero synthetic waveforms — uses genuine royalty-free 44.1 kHz Ogg Vorbis recordings (`alarm_morning_piano.ogg`, `alarm_warm_kalimba.ogg`, `alarm_dawn_harp.ogg`) plus local audio picker (`OpenDocument`), ramping `0% -> 100%` over **75 seconds** with synchronized vibration. Optional **Pre-Wake Nature Sound** (`prewake_forest_birds.ogg` or `prewake_gentle_stream.ogg`) loops 15 or 20 minutes early, climbing softly from `0.02f` to `0.28f` and smoothly crossfading out as the main melodic alarm enters.
- **Permission & Battery Wizard:** Live-audited setup flow for Exact Alarms, Notifications, Full-Screen Lockscreen Intents, Battery Optimization bypass, and Xiaomi / HyperOS / MIUI background & lockscreen permissions.

### 3. Anti-Snooze Missions
- **QR / Barcode Mission (`BarcodeScannerView`):** Built with **CameraX** + offline **ML Kit Barcode Scanning** (`EAN-13`, `EAN-8`, `UPC`, `CODE-128`, `QR`, etc.) + dark-bathroom flashlight toggle. Register a reference barcode during setup; the ringing alarm cannot be dismissed until the exact code is scanned. Includes a **20-second audio duck** during scanning that automatically ramps back up if not completed in time.
- **Step Mission (`StepMissionTracker`):** Real-time remaining step gauge (default **15 steps**) powered by hardware `Sensor.TYPE_STEP_COUNTER` with automatic gravity-filtered `Sensor.TYPE_ACCELEROMETER` fallback.
- **Shake Mission (`ShakeMissionTracker`):** Real-time remaining shake gauge (15 / **20** / 30 / 45 shakes) powered by accelerometer G-force peak detection with debounce and per-shake haptic pulse.
- **Classic Snooze Disabled by Default:** Optional toggle tucked in the secondary settings bottom sheet.
- **30-Second Continuous Hold Emergency Exit (`EmergencyHoldButton`):** Safety escape hatch if a registered barcode is lost—lifting the finger early resets progress.
- **5-Minute Wake-Up Check (`WakeUpCheckActivity`):** Fires 5 minutes after dismissal with a 30-second `"Ayaktayım"` confirmation window; an authoritative service-side watchdog restarts the full alarm if unconfirmed.

### 4. Battery-Friendly Passive Sleep Analysis & Coach
- **Zero Continuous Sensors or Microphone:**
  - **Primary:** Google Play Services **Sleep API** (`SleepSegmentEvent` via `SleepApiManager` & `SleepSegmentReceiver`).
  - **Fallback:** Ultra-light OS broadcast heuristic (`PassiveSleepReceiver`) pairing the last `21:00–04:00` screen lock/charging event with morning alarm dismissal or first `04:30–12:00` unlock.
- **`SleepCoachUseCase` Engine:**
  - Midnight-safe 7-day averages (bedtime, wake time, duration) and **Circadian Consistency Score (0–100)**.
  - 90-minute cycle ideal bedtime (+15 min fall-asleep latency) with **gradual coaching shift**: if average bedtime is **>45 minutes** later than ideal, pulls bedtime earlier by **15–30 minutes every 3 days** without overshooting ideal.
  - **WorkManager Wind-Down Reminder (`WindDownWorker`):** Sends a calm *"Ekranı bırak ve hazırlan"* notification 45 minutes prior to the coached bedtime.
- **Morning Quick Rating (1–5):** One-tap *"Nasıl uyandın?"* feedback persisted in Room `sleep_sessions`.

---

## Architecture & Tech Stack

- **UI:** Jetpack Compose, Material 3, Custom Compose Canvas (`CircularSleepArc`, `SleepTimelineChart`)
- **Architecture:** MVVM (`ViewModel` + `StateFlow`), Clean Domain UseCase (`SleepCoachUseCase`)
- **DI & Persistence:** Hilt `2.52`, Room `2.6.1` (v7, `AlarmEntity`, `SleepSessionEntity`, `LightScheduleEntity`), KSP
- **Background & Vision:** `AlarmManager.setAlarmClock()`, `ForegroundService`, `WorkManager`, CameraX `1.4.0`, ML Kit Barcode Scanning `17.3.0`, Google Play Services Sleep API

```text
app/src/main/java/com/aaalarm/
├── alarm/          # AlarmScheduler, AlarmForegroundService, ProgressiveAlarmPlayer, Receivers
├── data/           # AlarmRepository, SleepRepository, OnboardingPreferences
│   └── local/      # AAALarmDatabase (v7 + MIGRATION_6_7), Alarm/SleepSession/LightSchedule entities & DAOs
├── di/             # Hilt AppModule
├── domain/         # SleepCoachUseCase (15 JUnit tests)
├── light/          # YeelightLanClient (SSDP + /24 scan + TCP 55443 retry), YeelightSeedRepository, LightSchedule*
├── model/          # Domain models & sleep-cycle utilities
├── sleep/          # SleepApiManager, SleepSegmentReceiver, PassiveSleepReceiver, WindDownWorker
└── ui/
    ├── components/ # CircularSleepArc, SleepTimelineChart, AmbientGlowBackdrop, AppIcons
    ├── dawn/       # DawnAlarmActivity, WakeUpCheckActivity
    ├── missions/   # BarcodeScannerView, StepMissionTracker, EmergencyHoldButton
    ├── permissions/# PermissionHelper, PermissionWizardScreen
    ├── screens/    # home/, alarm/, lights/, analytics/
    └── theme/      # Theme.kt (circadian warm dark palette & tnum typography)
```

---

## Build & Test

**Requirements:** JDK 17, Android SDK 35 (Min SDK 26 / Android 8.0+).

```bash
# Run unit tests (SleepCoachUseCaseTest)
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

Generated APK: `app/build/outputs/apk/debug/app-debug.apk`
