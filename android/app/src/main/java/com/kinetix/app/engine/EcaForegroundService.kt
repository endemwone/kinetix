package com.kinetix.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.util.Log
import androidx.core.app.NotificationCompat
import com.kinetix.app.IEcaEngineService
import com.kinetix.app.data.db.KinetixDatabase
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.privileged.ShizukuExecutor
import com.kinetix.app.telemetry.MemoryLimiterMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Core ECA Execution Orchestrator running in the isolated `:engine` process.
 *
 * ANDROID 14+ (API 34) & ANDROID 17 (API 37) LIFECYCLE REQUIREMENTS:
 * 1. Exact Foreground Service Type: Declares `specialUse` in AndroidManifest.xml and passes
 *    `ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE` to `startForeground()`.
 * 2. Isolated `:engine` Process: Running in `android:process=":engine"` ensures Jetpack Compose
 *    UI allocations in the main `:ui` process never bloat the background daemon's <50 MB budget.
 * 3. Android 17 Timeout & MemoryLimiter Compliance:
 *    - `onTimeout(startId, fgsType)` releases resources and calls `stopSelf()` promptly.
 *    - Dynamically registers/unregisters [SystemEventReceiver] and the foreground package
 *      monitor only when corresponding [TriggerType]s are active in Room.
 */
class EcaForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var eventReceiver: SystemEventReceiver? = null
    private var appMonitorJob: Job? = null
    private var lastForegroundPkg: String? = null

    private val aidlBinder = object : IEcaEngineService.Stub() {
        override fun isEngineRunning(): Boolean = isRunning

        override fun syncReceivers() {
            serviceScope.launch { this@EcaForegroundService.syncDynamicMonitors() }
        }

        override fun dispatchEvent(triggerType: String, workflowId: String) {
            val type = runCatching { TriggerType.valueOf(triggerType) }.getOrNull() ?: return
            val payload = if (workflowId.isNotBlank()) mapOf("workflowId" to workflowId) else emptyMap()
            serviceScope.launch { evaluateAndDispatch(TriggerEvent(type, payload)) }
        }

        override fun runWorkflowNow(workflowId: String) {
            serviceScope.launch { executeWorkflowDirectly(workflowId) }
        }

        override fun getEngineHeapMb(): Double {
            return MemoryLimiterMonitor.currentHeapMb()
        }

        override fun getEnginePid(): Int = Process.myPid()
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureNotificationChannel()
        val notification = buildNotification("ECA Engine Active (PID ${Process.myPid()})")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            syncDynamicMonitors()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC_RECEIVERS -> {
                serviceScope.launch { syncDynamicMonitors() }
            }
            ACTION_RUN_WORKFLOW_NOW -> {
                val wfId = intent.getStringExtra(EXTRA_WORKFLOW_ID)
                if (wfId != null) {
                    serviceScope.launch { executeWorkflowDirectly(wfId) }
                }
            }
            ACTION_DISPATCH_EVENT -> {
                val typeName = intent.getStringExtra(EXTRA_TRIGGER_TYPE)
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
                val battery = intent.getStringExtra(EXTRA_BATTERY_PCT)
                val wfId = intent.getStringExtra(EXTRA_WORKFLOW_ID)
                if (typeName != null) {
                    val payload = buildMap {
                        if (pkg != null) put("packageName", pkg)
                        if (battery != null) put("batteryPct", battery)
                        if (wfId != null) put("workflowId", wfId)
                    }
                    val event = TriggerEvent(TriggerType.valueOf(typeName), payload)
                    serviceScope.launch { evaluateAndDispatch(event) }
                }
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Android FGS timeout reached for startId=$startId, fgsType=$fgsType. Stopping.")
        stopSelf(startId)
    }

    override fun onDestroy() {
        isRunning = false
        appMonitorJob?.cancel()
        unregisterDynamicReceiver()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = aidlBinder

    private suspend fun syncDynamicMonitors() {
        val activeTypes = KinetixDatabase.getInstance(applicationContext)
            .triggerDao()
            .getActiveTriggerTypes()
            .toSet()

        unregisterDynamicReceiver()

        val filter = IntentFilter()
        var hasDynamicFilter = false
        if (TriggerType.BATTERY_LEVEL in activeTypes) {
            filter.addAction(Intent.ACTION_BATTERY_CHANGED)
            hasDynamicFilter = true
        }
        if (TriggerType.NETWORK_CHANGE in activeTypes) {
            @Suppress("DEPRECATION")
            filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            hasDynamicFilter = true
        }

        if (hasDynamicFilter) {
            val receiver = SystemEventReceiver()
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
            eventReceiver = receiver
            Log.d(TAG, "Registered dynamic receivers in :engine for $activeTypes")
        }

        if (TriggerType.APP_LAUNCH in activeTypes) {
            startForegroundAppMonitor()
        } else {
            appMonitorJob?.cancel()
            appMonitorJob = null
        }

        val heapMb = MemoryLimiterMonitor.currentHeapMb()
        if (heapMb > 42.0) {
            Log.w(TAG, "Approaching 50 MB :engine memory budget: %.2f MB".format(heapMb))
        }
    }

    /**
     * Replaces AccessibilityService with a lightweight UsageStats + Shizuku foreground
     * package monitor. Only runs when APP_LAUNCH triggers are active and screen is on.
     */
    private fun startForegroundAppMonitor() {
        if (appMonitorJob?.isActive == true) return
        appMonitorJob = serviceScope.launch(Dispatchers.IO) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            while (isActive) {
                if (pm.isInteractive) {
                    val fgPkg = queryForegroundPackage()
                    if (fgPkg != null && fgPkg != lastForegroundPkg && fgPkg != packageName) {
                        lastForegroundPkg = fgPkg
                        evaluateAndDispatch(
                            TriggerEvent(TriggerType.APP_LAUNCH, mapOf("packageName" to fgPkg))
                        )
                    }
                }
                delay(1500L)
            }
        }
    }

    private suspend fun queryForegroundPackage(): String? {
        // 1. Prefer UsageStatsManager if PACKAGE_USAGE_STATS is granted
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        if (usm != null) {
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 3000L, now)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    latestPkg = event.packageName
                }
            }
            if (latestPkg != null) return latestPkg
        }

        // 2. Fallback to Shizuku shell query when authorized
        if (ShizukuExecutor.hasPermission()) {
            val res = ShizukuExecutor.runShellCommand(
                "dumpsys activity activities | grep -m1 topResumedActivity"
            )
            if (res.exitCode == 0 && res.stdout.isNotBlank()) {
                val match = Regex("""([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)/""").find(res.stdout)
                return match?.groupValues?.getOrNull(1)
            }
        }
        return null
    }

    private fun unregisterDynamicReceiver() {
        eventReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
            eventReceiver = null
        }
    }

    private suspend fun executeWorkflowDirectly(workflowId: String) {
        val db = KinetixDatabase.getInstance(applicationContext)
        val graph = db.workflowDao().getWorkflowGraph(workflowId) ?: return
        db.executionLogDao().insertLog(
            com.kinetix.app.data.db.ExecutionLogEntity(
                workflowId = workflowId,
                status = "MANUAL_RUN",
                message = "Running ${graph.actions.size} task step(s) for '${graph.workflow.name}'",
                timestampEpochMs = System.currentTimeMillis()
            )
        )
        for (action in graph.actions) {
            ActionDispatcher.dispatch(applicationContext, workflowId, action)
        }
    }

    private suspend fun evaluateAndDispatch(event: TriggerEvent) {
        val db = KinetixDatabase.getInstance(applicationContext)
        val targetWfId = event.payload["workflowId"]
        val graphs = db.workflowDao().getEnabledWorkflowGraphs()
            .filter { targetWfId == null || it.workflow.id == targetWfId }
        val snapshot = captureSystemSnapshot()

        for (graph in graphs) {
            val actions = EcaGraphEvaluator.evaluate(graph, event, snapshot)
            for (action in actions) {
                ActionDispatcher.dispatch(applicationContext, graph.workflow.id, action)
            }
        }
    }

    private fun captureSystemSnapshot(): SystemSnapshot {
        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batteryPct = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val isWifi = cm.activeNetwork != null
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return SystemSnapshot(
            batteryPct = batteryPct,
            isWifiConnected = isWifi,
            isScreenOn = pm.isInteractive,
            hourOfDay = hour,
            foregroundPackage = lastForegroundPkg
        )
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kinetix ECA Engine",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Kinetix automation rules active in :engine"
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Kinetix Automation")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "KinetixEngine"
        private const val CHANNEL_ID = "kinetix_eca_engine"
        private const val NOTIFICATION_ID = 4001

        const val ACTION_SYNC_RECEIVERS = "com.kinetix.app.SYNC_RECEIVERS"
        const val ACTION_DISPATCH_EVENT = "com.kinetix.app.DISPATCH_EVENT"
        const val ACTION_RUN_WORKFLOW_NOW = "com.kinetix.app.RUN_WORKFLOW_NOW"
        const val EXTRA_TRIGGER_TYPE = "trigger_type"
        const val EXTRA_PACKAGE_NAME = "package_name"
        const val EXTRA_BATTERY_PCT = "battery_pct"
        const val EXTRA_WORKFLOW_ID = "workflow_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun startEngine(context: Context) {
            val intent = Intent(context, EcaForegroundService::class.java).apply {
                action = ACTION_SYNC_RECEIVERS
            }
            context.startForegroundService(intent)
        }

        fun stopEngine(context: Context) {
            context.stopService(Intent(context, EcaForegroundService::class.java))
        }

        fun runWorkflowNow(context: Context, workflowId: String) {
            val intent = Intent(context, EcaForegroundService::class.java).apply {
                action = ACTION_RUN_WORKFLOW_NOW
                putExtra(EXTRA_WORKFLOW_ID, workflowId)
            }
            context.startForegroundService(intent)
        }

        fun startWithEvent(
            context: Context,
            triggerType: TriggerType,
            workflowId: String? = null
        ) {
            val intent = Intent(context, EcaForegroundService::class.java).apply {
                action = ACTION_DISPATCH_EVENT
                putExtra(EXTRA_TRIGGER_TYPE, triggerType.name)
                if (workflowId != null) putExtra(EXTRA_WORKFLOW_ID, workflowId)
            }
            context.startForegroundService(intent)
        }

        fun dispatchEventIfRunning(
            context: Context,
            triggerType: TriggerType,
            payload: Map<String, String> = emptyMap()
        ) {
            if (!isRunning) return
            val intent = Intent(context, EcaForegroundService::class.java).apply {
                action = ACTION_DISPATCH_EVENT
                putExtra(EXTRA_TRIGGER_TYPE, triggerType.name)
                payload["packageName"]?.let { putExtra(EXTRA_PACKAGE_NAME, it) }
                payload["batteryPct"]?.let { putExtra(EXTRA_BATTERY_PCT, it) }
                payload["workflowId"]?.let { putExtra(EXTRA_WORKFLOW_ID, it) }
            }
            context.startService(intent)
        }
    }
}
