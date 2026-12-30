package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Unified Android notification helper for Pangu group chat messages, added expenses,
 * and removed expenses. Shares channels and deep links between live Firestore streams
 * and background FCM pushes, with bounded deduplication to avoid duplicate alerts.
 */
object PanguActivityNotifier {
    const val CHANNEL_CHAT = "pangu_chat_messages"
    const val CHANNEL_EXPENSES = "pangu_expense_alerts"
    const val CHANNEL_GROUP_UPDATES = "pangu_group_updates"

    private const val PREFS_NAME = "pangu_activity_notifications"
    private const val KEY_SEEN_KEYS = "seen_event_keys"
    private const val MAX_SEEN_KEYS = 250

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (manager.getNotificationChannel(CHANNEL_CHAT) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_CHAT,
                    "Group Chat Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a member sends a message in a group chat."
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_EXPENSES) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_EXPENSES,
                    "Expense Added & Removed",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when expenses are added or removed in your groups."
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_GROUP_UPDATES) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_GROUP_UPDATES,
                    "Pangu Group Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "General updates across your shared groups."
                }
            )
        }
    }

    fun channelForEventType(type: String?): String = when (type?.uppercase()) {
        "TEXT", "CHAT", "CHAT_MESSAGE" -> CHANNEL_CHAT
        "EXPENSE_CREATED", "EXPENSE_ADDED", "EXPENSE_DELETED", "EXPENSE_REMOVED",
        "EXPENSE_CHANGE_REQUESTED", "EXPENSE_CHANGE_APPROVED", "EXPENSE_CHANGE_REJECTED" -> CHANNEL_EXPENSES
        else -> CHANNEL_GROUP_UPDATES
    }

    fun notifyChatMessage(
        context: Context,
        groupId: String,
        groupName: String,
        senderName: String,
        body: String,
        messageId: String
    ) {
        val cleanGroup = groupName.ifBlank { "Pangu group" }
        val cleanSender = senderName.ifBlank { "Member" }
        val cleanBody = body.trim().ifBlank { "Sent a message" }
        val title = "$cleanSender • $cleanGroup"
        post(
            context = context,
            channelId = CHANNEL_CHAT,
            dedupeKey = "chat:$groupId:$messageId",
            title = title,
            body = cleanBody,
            groupId = groupId,
            priority = NotificationCompat.PRIORITY_HIGH,
            category = NotificationCompat.CATEGORY_MESSAGE
        )
    }

    fun notifyExpenseAdded(
        context: Context,
        groupId: String,
        groupName: String,
        actorName: String,
        label: String,
        eventId: String
    ) {
        val cleanGroup = groupName.ifBlank { "Pangu group" }
        val cleanActor = actorName.ifBlank { "A member" }
        val cleanLabel = label.ifBlank { "New expense" }
        post(
            context = context,
            channelId = CHANNEL_EXPENSES,
            dedupeKey = "exp_add:$groupId:$eventId",
            title = "Expense added • $cleanGroup",
            body = "$cleanActor added: $cleanLabel",
            groupId = groupId,
            priority = NotificationCompat.PRIORITY_DEFAULT,
            category = NotificationCompat.CATEGORY_STATUS
        )
    }

    fun notifyExpenseRemoved(
        context: Context,
        groupId: String,
        groupName: String,
        actorName: String,
        label: String,
        eventId: String
    ) {
        val cleanGroup = groupName.ifBlank { "Pangu group" }
        val cleanActor = actorName.ifBlank { "A member" }
        val cleanLabel = label.ifBlank { "Expense" }
        post(
            context = context,
            channelId = CHANNEL_EXPENSES,
            dedupeKey = "exp_del:$groupId:$eventId",
            title = "Expense removed • $cleanGroup",
            body = "$cleanActor removed: $cleanLabel",
            groupId = groupId,
            priority = NotificationCompat.PRIORITY_DEFAULT,
            category = NotificationCompat.CATEGORY_STATUS
        )
    }

    fun notifyExpenseChangeRequested(
        context: Context,
        groupId: String,
        groupName: String,
        actorName: String,
        label: String,
        eventId: String
    ) {
        val cleanGroup = groupName.ifBlank { "Pangu group" }
        val cleanActor = actorName.ifBlank { "A member" }
        val cleanLabel = label.ifBlank { "Expense change" }
        post(
            context = context,
            channelId = CHANNEL_EXPENSES,
            dedupeKey = "exp_chg_req:$groupId:$eventId",
            title = "Confirmation needed • $cleanGroup",
            body = "$cleanActor requested confirmation for: $cleanLabel",
            groupId = groupId,
            priority = NotificationCompat.PRIORITY_HIGH,
            category = NotificationCompat.CATEGORY_STATUS
        )
    }

    fun notifyExpenseChangeReviewed(
        context: Context,
        groupId: String,
        groupName: String,
        actorName: String,
        label: String,
        approved: Boolean,
        eventId: String
    ) {
        val cleanGroup = groupName.ifBlank { "Pangu group" }
        val cleanActor = actorName.ifBlank { "A member" }
        val cleanLabel = label.ifBlank { "Expense change" }
        val verb = if (approved) "confirmed" else "rejected"
        post(
            context = context,
            channelId = CHANNEL_EXPENSES,
            dedupeKey = "exp_chg_rev:$groupId:$eventId:$verb",
            title = if (approved) "Change confirmed • $cleanGroup" else "Change rejected • $cleanGroup",
            body = "$cleanActor $verb: $cleanLabel",
            groupId = groupId,
            priority = NotificationCompat.PRIORITY_DEFAULT,
            category = NotificationCompat.CATEGORY_STATUS
        )
    }

    fun notifyFromPush(
        context: Context,
        eventType: String?,
        title: String,
        body: String,
        groupId: String?,
        eventId: String?
    ) {
        val channelId = channelForEventType(eventType)
        val priority = if (channelId == CHANNEL_CHAT || eventType?.uppercase() == "EXPENSE_CHANGE_REQUESTED") {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }
        val category = if (channelId == CHANNEL_CHAT) {
            NotificationCompat.CATEGORY_MESSAGE
        } else {
            NotificationCompat.CATEGORY_STATUS
        }
        val dedupe = if (!eventId.isNullOrBlank() && !groupId.isNullOrBlank()) {
            when (eventType?.uppercase()) {
                "TEXT", "CHAT", "CHAT_MESSAGE" -> "chat:$groupId:$eventId"
                "EXPENSE_CREATED", "EXPENSE_ADDED" -> "exp_add:$groupId:$eventId"
                "EXPENSE_DELETED", "EXPENSE_REMOVED" -> "exp_del:$groupId:$eventId"
                "EXPENSE_CHANGE_REQUESTED" -> "exp_chg_req:$groupId:$eventId"
                "EXPENSE_CHANGE_APPROVED" -> "exp_chg_rev:$groupId:$eventId:confirmed"
                "EXPENSE_CHANGE_REJECTED" -> "exp_chg_rev:$groupId:$eventId:rejected"
                else -> "push:$groupId:$eventId"
            }
        } else {
            null
        }
        post(
            context = context,
            channelId = channelId,
            dedupeKey = dedupe,
            title = title,
            body = body,
            groupId = groupId,
            priority = priority,
            category = category
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        dedupeKey: String?,
        title: String,
        body: String,
        groupId: String?,
        priority: Int,
        category: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannels(context)

        if (dedupeKey != null && !markSeenIfNew(context, dedupeKey)) {
            return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!groupId.isNullOrBlank()) {
                data = Uri.parse("pangu://join?groupId=${Uri.encode(groupId)}")
            }
        }
        val requestCode = dedupeKey?.hashCode() ?: groupId?.hashCode() ?: 0
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val smallIcon = runCatching {
            context.packageManager.getApplicationInfo(context.packageName, 0).icon
        }.getOrDefault(R.mipmap.ic_launcher)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setCategory(category)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val notificationId = dedupeKey?.hashCode() ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    @Synchronized
    private fun markSeenIfNew(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SEEN_KEYS, "") ?: ""
        val list = if (raw.isBlank()) mutableListOf() else raw.split('\n').filter { it.isNotBlank() }.toMutableList()
        if (key in list) return false
        list.add(key)
        val trimmed = if (list.size > MAX_SEEN_KEYS) list.takeLast(MAX_SEEN_KEYS) else list
        prefs.edit().putString(KEY_SEEN_KEYS, trimmed.joinToString("\n")).apply()
        return true
    }
}
