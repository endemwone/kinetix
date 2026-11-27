package com.kinetix.app.engine

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kinetix.app.data.db.ActionEntity
import com.kinetix.app.data.db.ActionType
import com.kinetix.app.data.db.ExecutionLogEntity
import com.kinetix.app.data.db.KinetixDatabase
import com.kinetix.app.privileged.ShizukuExecutor
import com.kinetix.app.privileged.TermuxLauncher
import com.kinetix.app.ui.BubbleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Routes instantaneous actions to the Foreground Service coroutine scope,
 * and deferred / network actions to WorkManager (Phase 2.3).
 */
object ActionDispatcher {
    private const val TAG = "KinetixDispatcher"

    suspend fun dispatch(context: Context, workflowId: String, action: ActionEntity) {
        if (action.isDeferred || action.type == ActionType.DEFERRED_HTTP) {
            enqueueWorkManager(context, workflowId, action)
            return
        }
        executeImmediate(context, workflowId, action)
    }

    suspend fun executeImmediate(context: Context, workflowId: String, action: ActionEntity) {
        val config = parseJson(action.configJson)
        val resultMsg: String = when (action.type) {
            ActionType.SHIZUKU_SHELL -> {
                val cmd = config.optString("command", "echo kinetix")
                val res = ShizukuExecutor.runShellCommand(cmd)
                "Shizuku[${res.exitCode}]: ${res.stdout.ifEmpty { res.stderr }}"
            }
            ActionType.TOGGLE_WIFI -> {
                val enabled = config.optBoolean("enabled", true)
                val cmd = if (enabled) "svc wifi enable" else "svc wifi disable"
                val res = ShizukuExecutor.runShellCommand(cmd)
                "WiFi($enabled)[${res.exitCode}]: ${res.stderr.ifEmpty { "ok" }}"
            }
            ActionType.TERMUX_SCRIPT -> {
                val path = config.optString("scriptPath", "/data/data/com.termux/files/home/kinetix.sh")
                val ok = TermuxLauncher.runScript(context, path)
                "Termux($path): dispatched=$ok"
            }
            ActionType.SHOW_BUBBLE -> {
                val title = config.optString("title", action.label)
                val cmd = config.optString("command", "")
                BubbleHelper.showMacroBubble(context, workflowId, title, cmd)
                "Bubble shown: $title"
            }
            ActionType.POST_NOTIFICATION -> {
                val title = config.optString("title", action.label)
                val body = config.optString("body", "Workflow $workflowId triggered")
                BubbleHelper.postAlertNotification(context, title, body)
                "Notification posted: $title"
            }
            ActionType.DEFERRED_HTTP -> {
                enqueueWorkManager(context, workflowId, action)
                "Enqueued DEFERRED_HTTP to WorkManager"
            }
        }

        Log.d(TAG, resultMsg)
        KinetixDatabase.getInstance(context).executionLogDao().insertLog(
            ExecutionLogEntity(
                workflowId = workflowId,
                status = "EXECUTED",
                message = resultMsg,
                timestampEpochMs = System.currentTimeMillis()
            )
        )
    }

    private fun enqueueWorkManager(context: Context, workflowId: String, action: ActionEntity) {
        val input = Data.Builder()
            .putString(DeferredActionWorker.KEY_WORKFLOW_ID, workflowId)
            .putString(DeferredActionWorker.KEY_ACTION_TYPE, action.type.name)
            .putString(DeferredActionWorker.KEY_CONFIG_JSON, action.configJson)
            .putString(DeferredActionWorker.KEY_LABEL, action.label)
            .build()

        val request = OneTimeWorkRequestBuilder<DeferredActionWorker>()
            .setInputData(input)
            .build()

        WorkManager.getInstance(context).enqueue(request)
    }

    private fun parseJson(raw: String): JSONObject = try {
        if (raw.isBlank()) JSONObject() else JSONObject(raw)
    } catch (_: Exception) {
        JSONObject()
    }
}

class DeferredActionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val workflowId = inputData.getString(KEY_WORKFLOW_ID) ?: return@withContext Result.failure()
        val typeName = inputData.getString(KEY_ACTION_TYPE) ?: return@withContext Result.failure()
        val configJson = inputData.getString(KEY_CONFIG_JSON) ?: "{}"
        val label = inputData.getString(KEY_LABEL) ?: "Deferred Action"

        return@withContext try {
            val type = ActionType.valueOf(typeName)
            if (type == ActionType.DEFERRED_HTTP) {
                val urlStr = JSONObject(configJson).optString("url", "")
                if (urlStr.isNotBlank()) {
                    val conn = URL(urlStr).openConnection() as HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    val code = conn.responseCode
                    conn.disconnect()
                    KinetixDatabase.getInstance(applicationContext).executionLogDao().insertLog(
                        ExecutionLogEntity(
                            workflowId = workflowId,
                            status = "WORKMANAGER_OK",
                            message = "HTTP $code -> $urlStr",
                            timestampEpochMs = System.currentTimeMillis()
                        )
                    )
                }
            } else {
                val entity = ActionEntity(
                    id = "wm_${System.currentTimeMillis()}",
                    workflowId = workflowId,
                    type = type,
                    label = label,
                    configJson = configJson,
                    isDeferred = false,
                    posX = 0f,
                    posY = 0f
                )
                ActionDispatcher.executeImmediate(applicationContext, workflowId, entity)
            }
            Result.success()
        } catch (t: Throwable) {
            KinetixDatabase.getInstance(applicationContext).executionLogDao().insertLog(
                ExecutionLogEntity(
                    workflowId = workflowId,
                    status = "WORKMANAGER_RETRY",
                    message = t.message ?: "Worker error",
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
            Result.retry()
        }
    }

    companion object {
        const val KEY_WORKFLOW_ID = "workflow_id"
        const val KEY_ACTION_TYPE = "action_type"
        const val KEY_CONFIG_JSON = "config_json"
        const val KEY_LABEL = "label"
    }
}
