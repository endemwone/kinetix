package com.kinetix.app.telemetry

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Debug

/**
 * Android 17 MemoryLimiter compliance monitor.
 * Tracks JVM + native heap in the current process (especially `:engine` against the 50 MB budget)
 * and inspects historical [ApplicationExitInfo] for `REASON_LOW_MEMORY` kills.
 */
object MemoryLimiterMonitor {

    data class MemoryHealth(
        val jvmUsedMb: Double,
        val nativeAllocatedMb: Double,
        val totalFootprintMb: Double,
        val within50MbBudget: Boolean,
        val lowMemoryExitCount: Int,
        val lastExitReason: String?
    )

    fun currentHeapMb(): Double {
        val runtime = Runtime.getRuntime()
        val jvmUsedBytes = runtime.totalMemory() - runtime.freeMemory()
        val nativeBytes = Debug.getNativeHeapAllocatedSize()
        return (jvmUsedBytes + nativeBytes) / (1024.0 * 1024.0)
    }

    fun inspectHealth(context: Context): MemoryHealth {
        val runtime = Runtime.getRuntime()
        val jvmUsedBytes = runtime.totalMemory() - runtime.freeMemory()
        val nativeBytes = Debug.getNativeHeapAllocatedSize()
        val jvmMb = jvmUsedBytes / (1024.0 * 1024.0)
        val nativeMb = nativeBytes / (1024.0 * 1024.0)
        val totalMb = jvmMb + nativeMb

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 15)
        val lowMemCount = exits.count { it.reason == ApplicationExitInfo.REASON_LOW_MEMORY }
        val lastReason = exits.firstOrNull()?.let { info ->
            "${info.processName}: ${reasonName(info.reason)} (pss=${info.pss / 1024}MB)"
        }

        return MemoryHealth(
            jvmUsedMb = jvmMb,
            nativeAllocatedMb = nativeMb,
            totalFootprintMb = totalMb,
            within50MbBudget = totalMb < 50.0,
            lowMemoryExitCount = lowMemCount,
            lastExitReason = lastReason
        )
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "REASON_LOW_MEMORY"
        ApplicationExitInfo.REASON_ANR -> "REASON_ANR"
        ApplicationExitInfo.REASON_CRASH -> "REASON_CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "REASON_CRASH_NATIVE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "REASON_EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "REASON_USER_REQUESTED"
        else -> "REASON_$reason"
    }
}
