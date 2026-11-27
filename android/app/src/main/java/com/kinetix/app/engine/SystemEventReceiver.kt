package com.kinetix.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.BatteryManager
import com.kinetix.app.data.db.TriggerType

/**
 * Handles system broadcasts (Battery, Boot, Network/Connectivity, Screen) and forwards
 * normalized TriggerEvents into [EcaForegroundService].
 * Dynamically registered/unregistered by [EcaForegroundService] to keep heap < 50MB.
 */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                EcaForegroundService.startWithEvent(context, TriggerType.BOOT_COMPLETED)
            }
            Intent.ACTION_BATTERY_CHANGED -> {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = (level * 100) / scale
                EcaForegroundService.dispatchEventIfRunning(
                    context,
                    TriggerType.BATTERY_LEVEL,
                    mapOf("batteryPct" to pct.toString())
                )
            }
            @Suppress("DEPRECATION")
            ConnectivityManager.CONNECTIVITY_ACTION -> {
                EcaForegroundService.dispatchEventIfRunning(context, TriggerType.NETWORK_CHANGE)
            }
        }
    }
}
