package com.kinetix.app.privileged

import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Dispatches bash/python script execution requests to Termux's RunCommandService
 * via explicit Intent broadcasting (Phase 3.2).
 */
object TermuxLauncher {
    private const val TAG = "KinetixTermux"
    private const val TERMUX_PACKAGE = "com.termux"
    private const val TERMUX_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"

    private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"

    fun runScript(
        context: Context,
        scriptPath: String,
        arguments: Array<String> = emptyArray(),
        runInBackground: Boolean = true
    ): Boolean {
        return try {
            val intent = Intent(ACTION_RUN_COMMAND).apply {
                setClassName(TERMUX_PACKAGE, TERMUX_SERVICE)
                putExtra(EXTRA_COMMAND_PATH, scriptPath)
                if (arguments.isNotEmpty()) {
                    putExtra(EXTRA_ARGUMENTS, arguments)
                }
                putExtra(EXTRA_BACKGROUND, runInBackground)
            }
            context.startService(intent)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to dispatch Termux command: $scriptPath", t)
            false
        }
    }
}
