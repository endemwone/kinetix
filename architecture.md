# Kinetix — System Architecture

## 1. Two-Process Architecture (`:ui` vs `:engine`)

Kinetix isolates its background automation daemon from Jetpack Compose UI rendering to stay well under Android 17's `< 50 MB` background memory budget:

```
┌─────────────────────────────────────────────────────────────────┐
│                Default Process (:ui / Main)                     │
│  MainActivity (Jetpack Compose) • KinetixViewModel              │
│  WorkflowsScreen • RuleBuilderScreen • EngineStatus • Logs      │
│  BubbleMacroActivity (transparent trampoline)                   │
└───────────────┬───────────────────────────────┬─────────────────┘
                │ IEcaEngineService (AIDL)      │ Room (WAL)
┌───────────────▼───────────────────────────────▼─────────────────┐
│                Isolated Engine Process (:engine)                │
│  EcaForegroundService (specialUse) • EcaGraphEvaluator (DAG)    │
│  SystemEventReceiver • UsageStats + Shizuku App Monitor         │
│  ActionDispatcher ──┬──► Immediate (Coroutines / Shizuku/Termux)│
│                     └──► Deferred (WorkManager)                 │
└─────────────────────────────────────────────────────────────────┘
```

---

## 2. Layer Breakdown

### 2.1 UI Layer (`com.kinetix.app.ui`)
- **`MainActivity.kt`**: Edge-to-edge `ComponentActivity` with `statusBarsPadding()` top bar, `NavigationBar`, `SnackbarHost`, and runtime `POST_NOTIFICATIONS` permission request.
- **`KinetixViewModel.kt`**: Binds to `:engine` via `IEcaEngineService` AIDL, observes Room `Flow`s, seeds default profiles, and refreshes logs/telemetry.
- **`ui/screens/`**: `WorkflowsScreen.kt`, `RuleBuilderScreen.kt`, `EngineStatusScreen.kt`, `LogsScreen.kt`.

### 2.2 Cross-Process Communication (`aidl/` & `data/db/`)
- **`IEcaEngineService.aidl`**: Exposes `isEngineRunning()`, `syncReceivers()`, `dispatchEvent()`, `runWorkflowNow()`, `getEngineHeapMb()`, and `getEnginePid()`.
- **`KinetixDatabase.kt`**: Standard Room SQLite with `JournalMode.WRITE_AHEAD_LOGGING` and `enableMultiInstanceInvalidation()`.

### 2.3 ECA Engine & Privileged Execution (`engine/`, `privileged/`, `telemetry/`)
- **`EcaGraphEvaluator.kt`**: Pure-Kotlin BFS DAG evaluator supporting `AND_GATE`, `OR_GATE`, `NOT_GATE`, cycle protection, and disconnected-node isolation.
- **`EcaForegroundService.kt`**: `START_STICKY` FGS (`specialUse`, `android:process=":engine"`) with `onTimeout()`, dynamic `SystemEventReceiver` registration, and `UsageStatsManager` + `ShizukuExecutor` foreground app polling.
- **`ActionDispatcher.kt` & `DeferredActionWorker.kt`**: Routes immediate actions to `ShizukuExecutor`, `TermuxLauncher`, or `BubbleHelper`, and deferred/HTTP actions to `WorkManager`.
- **`MemoryLimiterMonitor.kt`**: Tracks JVM + native heap in `:engine` (`~9.9 MB` on Pixel 10a) and queries `ActivityManager.getHistoricalProcessExitReasons()` for `REASON_LOW_MEMORY`.

---

## 3. Build & Packaging Guarantees (Pixel 10a / Android 17)
- **16 KB Page Alignment:** `packaging.jniLibs.useLegacyPackaging = false` in `android/app/build.gradle` with NDK `27.1.12297006`.
- **SDK Targets:** `compileSdk = 37`, `targetSdk = 37`, `minSdk = 34`, `buildFeatures { compose = true; aidl = true }`.
