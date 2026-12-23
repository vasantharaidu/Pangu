package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.UserProfile
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Checks a user's Premium plan expiry window and posts a deduplicated local notification
 * once per milestone (<=7 days left, <=1 day left, or expired).
 */
object PremiumExpiryNotifier {
    private const val CHANNEL_ID = "pangu_plan_alerts"
    private const val NOTIFICATION_ID = 41_100
    private const val PREFS_NAME = "pangu_plan_expiry_alerts"
    private const val KEY_LAST_MILESTONE = "last_notified_milestone"

    fun checkAndNotify(context: Context, profile: UserProfile?) {
        if (profile == null) return
        val daysLeft = profile.daysUntilPlanExpiry() ?: return
        val expiryMs = profile.planExpiresAt?.toDate()?.time ?: return

        val milestone = when {
            daysLeft <= 0 -> "EXPIRED:$expiryMs"
            daysLeft <= 1 -> "DAY1:$expiryMs"
            daysLeft <= 7 -> "DAY7:$expiryMs"
            else -> return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_MILESTONE, null) == milestone) return

        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(profile.planExpiresAt.toDate())
        val (title, body) = when {
            daysLeft <= 0 -> "Pangu Pro access expired" to
                "Your Premium plan ended on $dateStr. Request renewal anytime from Profile → Plan."
            daysLeft == 1 -> "Pangu Pro expires tomorrow" to
                "Your Premium access ends on $dateStr. Request renewal to keep all theme packs active."
            else -> "Pangu Pro expires in $daysLeft days" to
                "Valid until $dateStr. Renew early from Profile → Plan to stay uninterrupted."
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_MILESTONE, milestone).apply()
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Pangu Plan & Expiry Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies you before your Pangu Premium access expires."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
