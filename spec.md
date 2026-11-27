# Kinetix — Product & Technical Specification

**Package:** `com.kinetix.app`
**Target Device:** Google Pixel 10a (64-bit ARMv9, 16 KB page-size alignment, OLED)
**Target OS:** Android 17 (API 37) • **Min SDK:** Android 14 (API 34)

---

## 1. Overview

Kinetix is a single-language **Kotlin + Jetpack Compose** offline-first, rootless **Event-Condition-Action (ECA)** automation engine for Android 17. Users build Tasker-style **Profiles & Tasks** (*When → If → Then*) in an OLED-dark Material 3 UI, while all rule persistence, background event listening, and privileged execution run autonomously in an isolated `:engine` process.

---

## 2. Core Capabilities

### 2.1 Jetpack Compose UI (`:ui` Process)
- **Top Bar:** Live `KINETIX` header with a tappable `:engine` status pill (`● :engine 9.9 MB` / `○ :engine OFF`).
- **Profiles & Tasks (`WorkflowsScreen`):** Lists automation profiles with enable/disable switches, `WHEN` / `IF` / `THEN` summary pills, **Run ▶** (direct task execution), **Bubble** (Android 17 floating macro), **Edit**, and **Delete**.
- **Rule Builder (`RuleBuilderScreen`):** Structured, no-JSON form fields tailored to each node type (app package presets, battery `%` sliders, time window hours, Wi-Fi toggles, Shizuku command presets), bottom-sheet type pickers, condition logic gates (`AND_GATE`, `OR_GATE`, `NOT_GATE`), and multi-step Task actions (`Step 1`, `Step 2`, `+ Add Task Step`).
- **Engine Status (`EngineStatusScreen`):** Displays `:engine` vs `:ui` PIDs, live `:engine` heap gauge against the `< 50 MB` budget, Shizuku binder/permission status, and `ApplicationExitInfo` (`REASON_LOW_MEMORY`) history.
- **Execution Logs (`LogsScreen`):** Live feed of `MANUAL_RUN`, `EXECUTED`, `BUBBLE_MACRO`, and `WORKMANAGER_OK` entries.

### 2.2 Offline-First Persistence (Room WAL)
- **Tables:** `workflows`, `triggers`, `conditions`, `actions`, `workflow_edges`, `execution_logs`.
- **Multi-Process Sync:** Standard SQLite Room configured with `JournalMode.WRITE_AHEAD_LOGGING` and `enableMultiInstanceInvalidation()` so `:ui` and `:engine` share state safely.

### 2.3 Native ECA Engine (`:engine` Process)
- **Foreground Service (`EcaForegroundService`):** Runs in `android:process=":engine"` with `foregroundServiceType="specialUse"` and `onTimeout(startId, fgsType)` compliance.
- **Dynamic Monitors:** Registers `SystemEventReceiver` only for active trigger types (`BATTERY_LEVEL`, `NETWORK_CHANGE`) and uses `UsageStatsManager` + `ShizukuExecutor` for `APP_LAUNCH` detection (no `AccessibilityService`).
- **Action Routing (`ActionDispatcher`):** Immediate actions run on `Dispatchers.IO`; deferred/HTTP actions (`isDeferred = true` or `DEFERRED_HTTP`) are enqueued to `WorkManager` (`DeferredActionWorker`).

### 2.4 Rootless Privileged Execution & Android 17 Features
- **Shizuku (`ShizukuExecutor`):** Executes ADB-level shell commands via `dev.rikka.shizuku:api:13.1.5`.
- **Termux (`TermuxLauncher`):** Dispatches scripts to `com.termux.app.RunCommandService` via `com.termux.RUN_COMMAND`.
- **Floating Macro Bubbles (`BubbleHelper` + `BubbleMacroActivity`):** Uses `Notification.BubbleMetadata` and dynamic `ShortcutInfo` to fire `MANUAL_BUBBLE` workflows and close immediately.
- **MemoryLimiter (`MemoryLimiterMonitor`):** Tracks `:engine` heap (`~9.9 MB` observed on Pixel 10a) and `ApplicationExitInfo` for `REASON_LOW_MEMORY`.
