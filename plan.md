# `plan.md` — Kinetix Native Jetpack Compose Rewrite

## 1. Objective & Stack

Rebuild `com.kinetix.app` as a single-language Kotlin + Jetpack Compose application targeting Android 17 (API 37) on the Google Pixel 10a (`minSdk = 34`, 16 KB page-size alignment enabled). Remove React Native, Metro, Hermes, and cross-language bridge modules.

* **UI:** Jetpack Compose + Material 3 (`androidx.compose.material3`, `androidx.navigation:navigation-compose`)
* **Database:** Room (standard SQLite; drop SQLCipher unless storing secrets) + Kotlin Coroutines / `Flow`
* **Async / Background:** Coroutines (`Dispatchers.IO`), `WorkManager`, Foreground Service (`specialUse`)
* **Privileged Execution:** Shizuku API (`dev.rikka.shizuku:api` & `provider`) + Termux `RUN_COMMAND` intent broadcaster
* **Android 17 Features:** `Notification.BubbleMetadata` + `ShortcutInfo` for floating macros, `ApplicationExitInfo` (`REASON_LOW_MEMORY`) for `MemoryLimiter` telemetry

## 2. Process & Memory Architecture (Fixing the `< 50 MB` Budget)

Run the background automation daemon in a dedicated process so UI rendering never bloats background memory:

* **Default Process (`:ui` / main process):** Hosts `MainActivity` (Jetpack Compose) and `BubbleMacroActivity`. Tears down its Compose/UI heap when closed.
* **Engine Process (`android:process=":engine"`):** Hosts `EcaForegroundService`, `SystemEventReceiver`, `EcaGraphEvaluator`, `ActionDispatcher`, `ShizukuExecutor`, and `TermuxLauncher`.
* **Cross-Process Communication:** Use an AIDL binder (`IEcaEngineService.aidl`) + Room `Flow` / multi-instance invalidation so the UI can read engine status, heap telemetry, and logs without loading the engine into UI memory.
* **Memory Guardrail:** Track `Debug.getNativeHeapAllocatedSize()` and `Runtime.getRuntime()` inside `MemoryLimiterMonitor` and log warnings before crossing 50 MB in `:engine`.

## 3. Phase-by-Phase Execution Plan

1. **Strip React Native & Configure Gradle:** Clean slate before writing Compose code (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 34`, `buildFeatures { compose = true; aidl = true }`, NDK `27.1.12297006`, `jniLibs.useLegacyPackaging = false`).
2. **Implement Room Persistence & DAG Evaluator:** Room entities/DAOs + pure-Kotlin `EcaGraphEvaluator` with JUnit tests covering `AND_GATE`, `OR_GATE`, `NOT_GATE`, and cycle/disconnected-node handling.
3. **Build EcaForegroundService & Shizuku/Termux Executors:** Isolate `:engine`, implement `onTimeout()`, dynamic `SystemEventReceiver`, Shizuku-backed foreground package monitor (no `AccessibilityService`), `TermuxLauncher`, and `DeferredActionWorker`.
4. **Wire App Bubbles & Telemetry:** `BubbleHelper` + `BubbleMacroActivity` (`MANUAL_BUBBLE` trigger) and `MemoryLimiterMonitor`.
5. **Build Jetpack Compose Screens:** Workflows List, Rule Builder (*When → If → Then*), Engine Status, and Execution Logs.
