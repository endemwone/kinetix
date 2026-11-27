package com.kinetix.app.privileged

import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Rootless privileged command executor backed by the Shizuku Binder API.
 * Allows running ADB-level shell commands (e.g. `settings put`, `input tap`, `am force-stop`)
 * on Pixel 10a (Android 17) without rooting the device.
 */
object ShizukuExecutor {
    private const val TAG = "KinetixShizuku"
    const val REQUEST_CODE_SHIZUKU = 1007

    data class CommandResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String
    )

    fun isBinderAlive(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        isBinderAlive() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermissionIfNeeded() {
        if (isBinderAlive() && !hasPermission()) {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
        }
    }

    suspend fun runShellCommand(command: String): CommandResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Shizuku binder unavailable or permission not granted"
            )
        }

        try {
            // Shizuku.newProcess is used here via reflection to stay compatible across API 13.x releases.
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }

            val process = newProcessMethod.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as Process

            val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val exitCode = process.waitFor()
            CommandResult(exitCode, stdout.trim(), stderr.trim())
        } catch (t: Throwable) {
            Log.e(TAG, "Shizuku command failed: $command", t)
            CommandResult(-1, "", t.message ?: "Unknown Shizuku error")
        }
    }
}
