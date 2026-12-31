package com.example.update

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager job checking GitHub Releases every 15 minutes (Android's minimum
 * JobScheduler interval, with a 5-minute flex window), silently pre-downloading newer signed
 * Pangu.apk builds, validating the archive, and posting a 1-tap Install notification once ready.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (PanguGitHubUpdateController.isInstalledFromGooglePlay(applicationContext)) {
            return Result.success()
        }

        // Remove already-installed or corrupted APKs before checking.
        PanguUpdateDownloader.cleanupStaleApks(applicationContext)

        val release = PanguUpdateDownloader.fetchLatestReleaseResult().release ?: return Result.success()
        if (PanguVersionComparator.compare(release.version, BuildConfig.VERSION_NAME) <= 0) {
            return Result.success()
        }

        // Silently download & validate in the background so installation is instant when tapped.
        val ready = PanguUpdateDownloader.downloadApkSilently(applicationContext, release)
            ?: return Result.success()

        val prefs = applicationContext.getSharedPreferences(PanguUpdateDownloader.PREFERENCES, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getString(PanguUpdateDownloader.KEY_LAST_NOTIFIED_VERSION, null)
        if (alreadyNotified == ready.version) {
            return Result.success()
        }

        postUpdateReadyNotification(release, ready.file.length())
        prefs.edit().putString(PanguUpdateDownloader.KEY_LAST_NOTIFIED_VERSION, ready.version).apply()
        return Result.success()
    }

    private fun postUpdateReadyNotification(
        release: PanguUpdateDownloader.ReleaseInfo,
        downloadedBytes: Long
    ) {
        ensureNotificationChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_SCREEN, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sizeSuffix = downloadedBytes.takeIf { it > 0L }?.let { " • ${formatMb(it)}" }.orEmpty()
        val text = release.notes
            ?.let { "Downloaded & ready: $it" }
            ?: "v${release.version} downloaded silently in the background. Tap to install over v${BuildConfig.VERSION_NAME}$sizeSuffix."

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pangu v${release.version} ready to install$sizeSuffix")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Install now", pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "pangu_app_updates"
        const val NOTIFICATION_ID = 40_079
        const val UNIQUE_WORK_NAME = "pangu_periodic_update_check"
        const val EXTRA_OPEN_UPDATE_SCREEN = "extra_open_update_screen"

        fun formatMb(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return String.format(java.util.Locale.US, "%.1f MB", mb)
        }

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Pangu App Updates",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alerts you when a newer version of Pangu has downloaded silently and is ready to install."
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun schedulePeriodic(context: Context) {
            if (PanguGitHubUpdateController.isInstalledFromGooglePlay(context)) return
            ensureNotificationChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                15, TimeUnit.MINUTES,
                5, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
