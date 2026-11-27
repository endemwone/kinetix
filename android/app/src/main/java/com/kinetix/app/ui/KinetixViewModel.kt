package com.kinetix.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Process
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.app.IEcaEngineService
import com.kinetix.app.data.db.ActionEntity
import com.kinetix.app.data.db.ActionType
import com.kinetix.app.data.db.ConditionEntity
import com.kinetix.app.data.db.ConditionType
import com.kinetix.app.data.db.ExecutionLogEntity
import com.kinetix.app.data.db.KinetixDatabase
import com.kinetix.app.data.db.NodeKind
import com.kinetix.app.data.db.TriggerEntity
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.data.db.WorkflowEdgeEntity
import com.kinetix.app.data.db.WorkflowEntity
import com.kinetix.app.data.db.WorkflowWithGraph
import com.kinetix.app.engine.EcaForegroundService
import com.kinetix.app.privileged.ShizukuExecutor
import com.kinetix.app.telemetry.MemoryLimiterMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EngineUiState(
    val isEngineRunning: Boolean = false,
    val enginePid: Int = -1,
    val uiPid: Int = Process.myPid(),
    val engineHeapMb: Double = 0.0,
    val uiHeapMb: Double = 0.0,
    val shizukuAlive: Boolean = false,
    val shizukuPermitted: Boolean = false,
    val lowMemoryExitCount: Int = 0,
    val lastExitReason: String = "None"
)

data class ActionDraft(
    val type: ActionType,
    val configJson: String,
    val isDeferred: Boolean = false
)

class KinetixViewModel(application: Application) : AndroidViewModel(application) {

    private val db = KinetixDatabase.getInstance(application)
    private var engineBinder: IEcaEngineService? = null
    private var isBound = false

    val workflows: StateFlow<List<WorkflowWithGraph>> = db.workflowDao()
        .observeAllWorkflowGraphs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _logs = MutableStateFlow<List<ExecutionLogEntity>>(emptyList())
    val logs: StateFlow<List<ExecutionLogEntity>> = _logs.asStateFlow()

    private val _engineState = MutableStateFlow(EngineUiState())
    val engineState: StateFlow<EngineUiState> = _engineState.asStateFlow()

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            engineBinder = IEcaEngineService.Stub.asInterface(service)
            isBound = true
            refreshEngineStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            engineBinder = null
            isBound = false
            refreshEngineStatus()
        }
    }

    init {
        seedDefaultsIfEmpty()
        bindToEngineIfPossible()
        refreshEngineStatus()
        refreshLogs()
        viewModelScope.launch {
            db.executionLogDao().observeRecentLogs(100).collect { _logs.value = it }
        }
    }

    fun refreshLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            _logs.value = db.executionLogDao().getRecentLogs(100)
        }
    }

    private fun bindToEngineIfPossible() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, EcaForegroundService::class.java)
        ctx.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    fun refreshEngineStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val uiHealth = MemoryLimiterMonitor.inspectHealth(ctx)
            val running = runCatching { engineBinder?.isEngineRunning == true }.getOrDefault(false)
            val engPid = runCatching { if (running) engineBinder?.enginePid ?: -1 else -1 }.getOrDefault(-1)
            val engHeap = runCatching { if (running) engineBinder?.engineHeapMb ?: 0.0 else 0.0 }.getOrDefault(0.0)

            _engineState.value = EngineUiState(
                isEngineRunning = running,
                enginePid = engPid,
                uiPid = Process.myPid(),
                engineHeapMb = engHeap,
                uiHeapMb = uiHealth.totalFootprintMb,
                shizukuAlive = ShizukuExecutor.isBinderAlive(),
                shizukuPermitted = ShizukuExecutor.hasPermission(),
                lowMemoryExitCount = uiHealth.lowMemoryExitCount,
                lastExitReason = uiHealth.lastExitReason ?: "None"
            )
        }
    }

    fun startEngine() {
        val ctx = getApplication<Application>()
        EcaForegroundService.startEngine(ctx)
        bindToEngineIfPossible()
        refreshEngineStatus()
    }

    fun stopEngine() {
        val ctx = getApplication<Application>()
        if (isBound) {
            runCatching { ctx.unbindService(serviceConnection) }
            isBound = false
            engineBinder = null
        }
        EcaForegroundService.stopEngine(ctx)
        refreshEngineStatus()
    }

    fun requestShizukuPermission() {
        ShizukuExecutor.requestPermissionIfNeeded()
        refreshEngineStatus()
    }

    fun toggleWorkflow(workflowId: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            db.workflowDao().setWorkflowEnabled(workflowId, enabled, System.currentTimeMillis())
            runCatching { engineBinder?.syncReceivers() }
        }
    }

    fun deleteWorkflow(workflowId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.workflowDao().deleteWorkflow(workflowId)
            runCatching { engineBinder?.syncReceivers() }
        }
    }

    fun saveRule(
        existingId: String?,
        name: String,
        description: String,
        triggerType: TriggerType,
        triggerConfig: String,
        conditionType: ConditionType?,
        conditionConfig: String,
        actionDrafts: List<ActionDraft>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val wfId = existingId ?: "wf_$now"
            val wf = WorkflowEntity(wfId, name, description, true, now, now)
            val trigId = "t_$wfId"

            val trigger = TriggerEntity(trigId, wfId, triggerType, triggerType.name, triggerConfig, 0f, 0f)
            val actions = actionDrafts.mapIndexed { idx, draft ->
                ActionEntity("a_${wfId}_$idx", wfId, draft.type, draft.type.name, draft.configJson, draft.isDeferred, 0f, 0f)
            }

            val conditions = mutableListOf<ConditionEntity>()
            val edges = mutableListOf<WorkflowEdgeEntity>()

            if (conditionType != null) {
                val condId = "c_$wfId"
                conditions.add(ConditionEntity(condId, wfId, conditionType, conditionType.name, conditionConfig, 0f, 0f))
                edges.add(WorkflowEdgeEntity("e_tc_$wfId", wfId, trigId, NodeKind.TRIGGER, condId, NodeKind.CONDITION))
                actions.forEachIndexed { idx, act ->
                    edges.add(WorkflowEdgeEntity("e_ca_${wfId}_$idx", wfId, condId, NodeKind.CONDITION, act.id, NodeKind.ACTION))
                }
            } else {
                actions.forEachIndexed { idx, act ->
                    edges.add(WorkflowEdgeEntity("e_ta_${wfId}_$idx", wfId, trigId, NodeKind.TRIGGER, act.id, NodeKind.ACTION))
                }
            }

            db.saveFullWorkflow(wf, listOf(trigger), conditions, actions, edges)
            runCatching { engineBinder?.syncReceivers() }
        }
    }

    fun runWorkflowNow(workflowId: String) {
        val ctx = getApplication<Application>()
        if (engineBinder != null) {
            runCatching { engineBinder?.runWorkflowNow(workflowId) }
        } else {
            EcaForegroundService.runWorkflowNow(ctx, workflowId)
        }
    }

    fun launchMacroBubble(workflow: WorkflowWithGraph) {
        val ctx = getApplication<Application>()
        val firstCmd = workflow.actions.firstOrNull()?.let {
            Regex(""""command"\s*:\s*"([^"]*)"""").find(it.configJson)?.groupValues?.getOrNull(1)
        }.orEmpty()
        BubbleHelper.showMacroBubble(ctx, workflow.workflow.id, workflow.workflow.name, firstCmd)
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            db.executionLogDao().clearAllLogs()
        }
    }

    private fun seedDefaultsIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            if (db.workflowDao().getAllWorkflowGraphs().isNotEmpty()) return@launch
            val now = System.currentTimeMillis()
            val wf1 = WorkflowEntity(
                id = "wf_wordle_guard",
                name = "Wordle Battery Guard",
                description = "Force-stops Wordle via Shizuku when battery < 30%",
                isEnabled = true,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
            db.saveFullWorkflow(
                workflow = wf1,
                triggers = listOf(
                    TriggerEntity("t_wordle", wf1.id, TriggerType.APP_LAUNCH, "Launch Wordle", """{"packageName":"com.nytimes.games.wordle"}""", 0f, 0f)
                ),
                conditions = listOf(
                    ConditionEntity("c_bat", wf1.id, ConditionType.BATTERY_BELOW, "Battery < 30%", """{"threshold":30}""", 0f, 0f)
                ),
                actions = listOf(
                    ActionEntity("a_stop", wf1.id, ActionType.SHIZUKU_SHELL, "Force Stop Wordle", """{"command":"am force-stop com.nytimes.games.wordle"}""", false, 0f, 0f)
                ),
                edges = listOf(
                    WorkflowEdgeEntity("e1", wf1.id, "t_wordle", NodeKind.TRIGGER, "c_bat", NodeKind.CONDITION),
                    WorkflowEdgeEntity("e2", wf1.id, "c_bat", NodeKind.CONDITION, "a_stop", NodeKind.ACTION)
                )
            )

            val wf2 = WorkflowEntity(
                id = "wf_quick_bubble",
                name = "Quick Bubble Alert",
                description = "Tap floating Android 17 bubble to post confirmation alert",
                isEnabled = true,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
            db.saveFullWorkflow(
                workflow = wf2,
                triggers = listOf(
                    TriggerEntity("t_bubble", wf2.id, TriggerType.MANUAL_BUBBLE, "Bubble Tap", "{}", 0f, 0f)
                ),
                conditions = emptyList(),
                actions = listOf(
                    ActionEntity("a_notif", wf2.id, ActionType.POST_NOTIFICATION, "Post Alert", """{"title":"Kinetix Macro","body":"Bubble macro executed!"}""", false, 0f, 0f)
                ),
                edges = listOf(
                    WorkflowEdgeEntity("e3", wf2.id, "t_bubble", NodeKind.TRIGGER, "a_notif", NodeKind.ACTION)
                )
            )
        }
    }

    override fun onCleared() {
        if (isBound) {
            runCatching { getApplication<Application>().unbindService(serviceConnection) }
            isBound = false
        }
        super.onCleared()
    }
}
