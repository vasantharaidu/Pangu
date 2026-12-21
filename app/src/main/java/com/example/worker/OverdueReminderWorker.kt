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
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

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
                if (group.parsedMemberBalances().values.sum() != 0L) continue
                val membershipSnapshot = repository.observeMemberships(group.id).first()
                val members = membershipSnapshot.members
                val balances = membershipSnapshot.balancesPaise
                val membersById = members.associateBy { it.memberId }
                val currentMemberId = members.firstOrNull { it.active && it.uid == user.uid }?.memberId
                // Debt endpoints use stable group member IDs, not Firebase auth UIDs.
                // If this account is not linked to an active roster member, do not send
                // a reminder for another member's debt.
                if (currentMemberId.isNullOrBlank()) continue
                val debts = SettlementEngine.simplifyDebts(balances)
                val openings = group.parsedOpeningBalances(group.activeCycleId)

                val debtsToPay = debts.filter { it.fromMemberId == currentMemberId }
                val debtsToReceive = debts.filter { it.toMemberId == currentMemberId }
                if (debtsToPay.isEmpty() && debtsToReceive.isEmpty()) continue

                val payablePaise = debtsToPay.sumOf { it.amountPaise }
                val receivablePaise = debtsToReceive.sumOf { it.amountPaise }
                val reminderLines = buildList {
                    debtsToPay.forEach { debt ->
                        val receiver = membersById[debt.toMemberId] ?: return@forEach
                        add("You need to pay ${PaiseFormatter.formatInr(debt.amountPaise)} to ${receiver.name}.")
                    }
                    debtsToReceive.forEach { debt ->
                        val debtor = membersById[debt.fromMemberId] ?: return@forEach
                        add("You are due to receive ${PaiseFormatter.formatInr(debt.amountPaise)} from ${debtor.name}.")
                    }
                }
                if (reminderLines.isEmpty()) continue

                // WorkManager is device-local: personalize this notification for the
                // signed-in member instead of notifying the creditor with a generic
                // "debtor owes you" message as though it were a payment reminder.
                val summary = buildString {
                    if (payablePaise > 0L) append("Pay ${PaiseFormatter.formatInr(payablePaise)}")
                    if (payablePaise > 0L && receivablePaise > 0L) append(" • ")
                    if (receivablePaise > 0L) append("Receive ${PaiseFormatter.formatInr(receivablePaise)}")
                }
                val reminderText = "Settlement summary • ${group.name} • ${group.activeCycleId}\n" +
                    reminderLines.joinToString("\n")

                // Only a creditor can use the WhatsApp shortcut to nudge a debtor.
                // A debtor's own reminder never suggests messaging the person they owe.
                val receivableDebt = debtsToReceive.firstOrNull()
                val debtor = receivableDebt?.let { membersById[it.fromMemberId] }
                val receiver = receivableDebt?.let { membersById[it.toMemberId] }
                val whatsappText = if (receivableDebt != null && debtor != null && receiver != null) {
                    val debtorOpening = openings[debtor.memberId] ?: 0L
                    val debtorClosing = balances[debtor.memberId] ?: -receivableDebt.amountPaise
                    PanguIntentHelper.buildWhatsAppReminderText(
                        groupName = group.name,
                        cycleId = group.activeCycleId,
                        debtorName = debtor.name,
                        receiverName = receiver.name,
                        carriedForwardPaise = debtorOpening,
                        currentMonthDeltaPaise = debtorClosing - debtorOpening,
                        netPayablePaise = receivableDebt.amountPaise,
                        receiverUpiId = receiver.upiId
                    )
                } else null

                postOverdueNotification(
                    notificationId = (group.id.hashCode() and 0x7FFFFFFF),
                    groupName = group.name,
                    summary = summary,
                    reminderText = reminderText,
                    whatsappPhone = debtor?.phone?.takeIf { whatsappText != null && it.isNotBlank() },
                    whatsappMessage = whatsappText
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
        summary: String,
        reminderText: String,
        whatsappPhone: String?,
        whatsappMessage: String?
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

        val whatsAppPendingIntent = if (!whatsappPhone.isNullOrBlank() && !whatsappMessage.isNullOrBlank()) {
            val whatsAppActionIntent = Intent(applicationContext, ReminderWhatsAppActionReceiver::class.java).apply {
                putExtra(ReminderWhatsAppActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(ReminderWhatsAppActionReceiver.EXTRA_PHONE, whatsappPhone)
                putExtra(ReminderWhatsAppActionReceiver.EXTRA_MESSAGE, whatsappMessage)
            }
            PendingIntent.getBroadcast(
                applicationContext,
                notificationId + 1000,
                whatsAppActionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pangu • $groupName")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminderText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .apply {
                if (whatsAppPendingIntent != null) {
                    addAction(0, "Remind on WhatsApp", whatsAppPendingIntent)
                }
            }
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
