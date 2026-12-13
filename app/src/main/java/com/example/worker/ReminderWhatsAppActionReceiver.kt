package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.util.PanguIntentHelper

/**
 * Handles the 1-tap "Remind on WhatsApp" notification action button.
 */
class ReminderWhatsAppActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notificationId >= 0) {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
        val phone = intent.getStringExtra(EXTRA_PHONE)
        val message = intent.getStringExtra(EXTRA_MESSAGE) ?: return
        PanguIntentHelper.launchWhatsAppReminder(
            context = context,
            rawPhone = phone,
            messageText = message,
            newTask = true
        )
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_PHONE = "extra_phone"
        const val EXTRA_MESSAGE = "extra_message"
    }
}
