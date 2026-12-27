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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PanguFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        runCatching { PanguFcmTokenRegistrar.saveToken(applicationContext, token) }
            .onFailure { Log.w("PanguMessagingService", "Unable to store refreshed FCM token: ${it.message}") }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val type = data["type"]
        val title = message.notification?.title ?: data["title"] ?: "Pangu group update"
        val body = message.notification?.body ?: data["body"] ?: "A group ledger was updated."
        val eventId = data["messageId"] ?: data["expenseId"] ?: data["eventId"]
        PanguActivityNotifier.notifyFromPush(
            context = this,
            eventType = type,
            title = title,
            body = body,
            groupId = data["groupId"],
            eventId = eventId
        )
    }
}
