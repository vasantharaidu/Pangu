package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.PanguPreferencesRepository
import com.example.data.PanguRepository
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.SettlementEngine
import com.example.util.PanguIntentHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.auth.auth
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Periodic WorkManager worker that inspects overdue unpaid group balances (respecting user
 * notification preferences & quiet hours) and posts an actionable local notification with
 * a 1-tap "Remind on WhatsApp" action.
 */
class OverdueReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val forceTestRun = inputData.getBoolean(KEY_FORCE_RUN, false)
        val prefs = PanguPreferencesRepository(applicationContext).currentPreferences()

        if (!forceTestRun && !prefs.remindersEnabled) {
            return Result.success()
        }

        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!forceTestRun && prefs.isWithinQuietHours(currentHour)) {
            Log.d(TAG, "Skipping reminder check during quiet hours ($currentHour:00)")
            return Result.success()
        }

        if (FirebaseApp.getApps(applicationContext).isEmpty()) {
            Log.w(TAG, "Skipping reminder check: FirebaseApp not initialized.")
            return Result.success()
        }
        val user = Firebase.auth.currentUser ?: return Result.success()
        val repository = PanguRepository(applicationContext)

        return try {
            val groups = repository.getGroupsOnce(user.uid)
            var posted = 0
            for (group in groups) {
                val balances = group.parsedMemberBalances()
                if (balances.values.sum() != 0L) continue
                val members = group.parsedMembers()
                val membersById = members.associateBy { it.memberId }
                val currentMemberId = members.firstOrNull { it.active && it.uid == user.uid }?.memberId
                // Debt endpoints use stable group member IDs, not Firebase auth UIDs.
                // If this account is not linked to an active roster member, do not send
                // a reminder for another member's debt.
                if (currentMemberId.isNullOrBlank()) continue
                val debts = SettlementEngine.simplifyDebts(balances)
                val openings = group.parsedOpeningBalances(group.activeCycleId)

                val targetDebt = debts.firstOrNull { it.toMemberId == currentMemberId }
                    ?: continue

                val debtor = membersById[targetDebt.fromMemberId] ?: continue
                val receiver = membersById[targetDebt.toMemberId] ?: continue
                val debtorOpening = openings[debtor.memberId] ?: 0L
                val debtorClosing = balances[debtor.memberId] ?: -targetDebt.amountPaise
                val monthDelta = debtorClosing - debtorOpening

                val reminderText = PanguIntentHelper.buildWhatsAppReminderText(
                    groupName = group.name,
                    cycleId = group.activeCycleId,
                    debtorName = debtor.name,
                    receiverName = receiver.name,
                    carriedForwardPaise = debtorOpening,
                    currentMonthDeltaPaise = monthDelta,
                    netPayablePaise = abs(targetDebt.amountPaise),
                    receiverUpiId = receiver.upiId
                )

                postOverdueNotification(
                    notificationId = (group.id.hashCode() and 0x7FFFFFFF),
                    groupName = group.name,
                    debtorName = debtor.name,
                    debtorPhone = debtor.phone,
                    amountPaise = targetDebt.amountPaise,
                    reminderText = reminderText
                )
                posted++
                if (posted >= 3) break
            }
            Result.success()
        } catch (e: FirebaseFirestoreException) {
            Log.e(TAG, "Overdue reminder Firestore failure: code=${e.code}, message=${e.message}", e)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
            ) {
                // These are not transient network failures. Finish this run with
                // diagnostic output so the periodic request remains eligible for its
                // next scheduled execution instead of entering an immediate retry loop.
                Result.success(workDataOf(
                    "failure_type" to e.code.name,
                    "failure_message" to (e.message ?: "Firestore access denied").take(300)
                ))
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Overdue reminder check failed: ${e.javaClass.simpleName}: ${e.message}", e)
            Result.retry()
        }
    }

    private fun postOverdueNotification(
        notificationId: Int,
        groupName: String,
        debtorName: String,
        debtorPhone: String,
        amountPaise: Long,
        reminderText: String
    ) {
        ensureNotificationChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; skipping local notification.")
            return
        }

        val openAppIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val whatsAppActionIntent = Intent(applicationContext, ReminderWhatsAppActionReceiver::class.java).apply {
            putExtra(ReminderWhatsAppActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(ReminderWhatsAppActionReceiver.EXTRA_PHONE, debtorPhone)
            putExtra(ReminderWhatsAppActionReceiver.EXTRA_MESSAGE, reminderText)
        }
        val whatsAppPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            notificationId + 1000,
            whatsAppActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedAmount = PaiseFormatter.formatInr(amountPaise)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pangu • $groupName")
            .setContentText("$debtorName has an unpaid balance of $formattedAmount")
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminderText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                "Remind on WhatsApp",
                whatsAppPendingIntent
            )
            .build()

        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
    }

    companion object {
        const val TAG = "OverdueReminderWorker"
        const val CHANNEL_ID = "pangu_overdue_reminders"
        const val UNIQUE_WORK_NAME = "pangu_periodic_overdue_reminders"
        const val WORK_TAG_REMINDERS = "pangu_reminders"
        const val KEY_FORCE_RUN = "force_run"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val existing = manager.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Pangu Payment Reminders",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Periodic reminders for overdue unpaid group balances with 1-tap WhatsApp nudge."
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun schedulePeriodic(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<OverdueReminderWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .addTag(WORK_TAG_REMINDERS)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun triggerImmediateCheck(context: Context) {
            val request = OneTimeWorkRequestBuilder<OverdueReminderWorker>()
                .setInputData(workDataOf(KEY_FORCE_RUN to true))
                .addTag(WORK_TAG_REMINDERS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }
    }
}
