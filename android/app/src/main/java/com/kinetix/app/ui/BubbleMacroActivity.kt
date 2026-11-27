package com.kinetix.app.ui

import android.app.Activity
import android.os.Bundle
import com.kinetix.app.data.db.ExecutionLogEntity
import com.kinetix.app.data.db.KinetixDatabase
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.engine.EcaForegroundService
import com.kinetix.app.privileged.ShizukuExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Transparent trampoline Activity launched by an Android 17 Floating Bubble.
 * Triggers the bound `MANUAL_BUBBLE` workflow or direct Shizuku macro and finishes immediately.
 */
class BubbleMacroActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val workflowId = intent.getStringExtra(EXTRA_WORKFLOW_ID) ?: "bubble_macro"
        val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()

        // Fire bound MANUAL_BUBBLE workflow in :engine
        EcaForegroundService.startWithEvent(applicationContext, TriggerType.MANUAL_BUBBLE, workflowId)

        if (command.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                val res = ShizukuExecutor.runShellCommand(command)
                KinetixDatabase.getInstance(applicationContext).executionLogDao().insertLog(
                    ExecutionLogEntity(
                        workflowId = workflowId,
                        status = "BUBBLE_MACRO",
                        message = "Bubble[$command] exit=${res.exitCode}",
                        timestampEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }

        finish()
    }

    companion object {
        const val EXTRA_WORKFLOW_ID = "extra_workflow_id"
        const val EXTRA_COMMAND = "extra_command"
    }
}
