package com.kinetix.app.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import androidx.core.app.NotificationCompat

/**
 * Helper for surfacing Android 17 Floating Macro Bubbles via Notification.BubbleMetadata
 * and posting standard automation alert notifications.
 */
object BubbleHelper {
    private const val BUBBLE_CHANNEL_ID = "kinetix_macro_bubbles"
    private const val ALERT_CHANNEL_ID = "kinetix_alerts"

    fun showMacroBubble(context: Context, workflowId: String, title: String, command: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                BUBBLE_CHANNEL_ID,
                "Kinetix Macro Bubbles",
                NotificationManager.IMPORTANCE_HIGH
            )
        )

        val shortcutId = "kinetix_bubble_$workflowId"
        val intent = Intent(context, BubbleMacroActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(BubbleMacroActivity.EXTRA_WORKFLOW_ID, workflowId)
            putExtra(BubbleMacroActivity.EXTRA_COMMAND, command)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            workflowId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val icon = Icon.createWithResource(context, android.R.drawable.ic_menu_send)
        val person = Person.Builder().setName(title).setIcon(icon).build()

        val shortcut = ShortcutInfo.Builder(context, shortcutId)
            .setShortLabel(title.take(25).ifBlank { "Macro" })
            .setLongLived(true)
            .setPerson(person)
            .setIntent(intent)
            .build()
        context.getSystemService(ShortcutManager::class.java)?.pushDynamicShortcut(shortcut)

        val bubbleMetadata = Notification.BubbleMetadata.Builder(pendingIntent, icon)
            .setDesiredHeight(240)
            .setAutoExpandBubble(false)
            .setSuppressNotification(false)
            .build()

        val notification = Notification.Builder(context, BUBBLE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle(title)
            .setContentText("Tap floating bubble to execute macro")
            .setShortcutId(shortcutId)
            .addPerson(person)
            .setBubbleMetadata(bubbleMetadata)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()

        nm.notify(workflowId.hashCode(), notification)
    }

    fun postAlertNotification(context: Context, title: String, body: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                "Kinetix Rule Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val notif = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notif)
    }
}
