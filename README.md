<p align="center">
  <img src="android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="Kinetix Icon" />
</p>

<h1 align="center">Kinetix</h1>

<p align="center">
  <strong>Offline-first, rootless Event-Condition-Action (ECA) automation engine for Android 17</strong><br/>
  Built in native Kotlin &amp; Jetpack Compose for Google Pixel 10a (API 37)
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-17%20(API%2037)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 17" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/16%20KB%20Page%20Aligned-Verified-00C853?style=flat-square" alt="16 KB Page Aligned" />
  <img src="https://img.shields.io/badge/:engine%20Heap-~10%20MB%20%2F%2050%20MB-80CBC4?style=flat-square" alt="Memory Budget" />
</p>

---

## Screenshots (Google Pixel 10a • Android 17)

<table>
  <tr>
    <td align="center"><strong>Profiles &amp; Tasks</strong></td>
    <td align="center"><strong>Rule Builder</strong></td>
    <td align="center"><strong>Engine Telemetry</strong></td>
    <td align="center"><strong>Execution Logs</strong></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/profiles.png" width="200" alt="Profiles & Tasks" /></td>
    <td><img src="docs/screenshots/builder.png" width="200" alt="Rule Builder" /></td>
    <td><img src="docs/screenshots/engine.png" width="200" alt="Engine Telemetry" /></td>
    <td><img src="docs/screenshots/logs.png" width="200" alt="Execution Logs" /></td>
  </tr>
</table>

---

## Key Features

- **Visual Profile & Task Builder:** Tasker-style *When → If → Then* workflow builder with structured form fields, battery `%` sliders, app package presets, condition logic gates (`AND`, `OR`, `NOT`), and multi-step Task actions.
- **Isolated `:engine` Process (`< 50 MB` Budget):** Runs `EcaForegroundService` (`specialUse`) in a dedicated `android:process=":engine"` process (~10 MB heap on Pixel 10a), communicating with the Jetpack Compose `:ui` process over `IEcaEngineService` AIDL and Room WAL.
- **Rootless Privileged Execution:**
  - **Shizuku API (`13.1.5`):** Runs ADB-level shell commands (`am force-stop`, `svc wifi`, `settings put`) without root.
  - **Termux Integration:** Dispatches bash/python scripts via `com.termux.RUN_COMMAND` intents.
- **Zero `AccessibilityService` Overhead:** Uses `UsageStatsManager` + `ShizukuExecutor` for foreground app launch detection and dynamically registers `SystemEventReceiver` only for active trigger types.
- **Android 17 Integrations:**
  - **Floating Macro Bubbles:** `Notification.BubbleMetadata` + dynamic `ShortcutInfo` launching `BubbleMacroActivity` to fire `MANUAL_BUBBLE` workflows.
  - **MemoryLimiter Telemetry:** Tracks `:engine` heap against the 50 MB limit and inspects `ApplicationExitInfo` (`REASON_LOW_MEMORY`).

---

## Architecture

```
Default Process (:ui)                   Isolated Process (:engine)
─────────────────────                   ──────────────────────────
MainActivity (Compose)   ── AIDL ──►    EcaForegroundService (specialUse)
RuleBuilderScreen                       EcaGraphEvaluator (Pure-Kotlin DAG)
WorkflowsScreen          ◄─ Room ──►    SystemEventReceiver (Dynamic)
EngineStatusScreen          (WAL)       ActionDispatcher ─► Shizuku / Termux / WorkManager
LogsScreen
```

See [spec.md](spec.md) and [architecture.md](architecture.md) for full technical details.

---

## Build & Deploy

```powershell
# Run unit tests & build debug APK
cd android
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon

# Install & launch on Pixel 10a
adb install -r -d -g app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.kinetix.app/.ui.MainActivity
```
