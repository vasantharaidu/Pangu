package com.example.update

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
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager job checking GitHub Releases every 15 minutes (Android's minimum
 * JobScheduler interval, with a 5-minute flex window) and posting an actionable notification
 * when a newer version of Pangu is ready to install.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (PanguGitHubUpdateController.isInstalledFromGooglePlay(applicationContext)) {
            return Result.success()
        }

        val release = fetchLatestGitHubRelease() ?: return Result.success()
        if (PanguVersionComparator.compare(release.version, BuildConfig.VERSION_NAME) <= 0) {
            return Result.success()
        }

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        if (alreadyNotified == release.version) {
            return Result.success()
        }

        postUpdateNotification(release)
        prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, release.version).apply()
        return Result.success()
    }

    private fun fetchLatestGitHubRelease(): ReleaseMeta? {
        val latestConn = openGitHubGet(RELEASES_API)
        if (latestConn != null) {
            try {
                if (latestConn.responseCode == HttpURLConnection.HTTP_OK) {
                    val json = JSONObject(latestConn.inputStream.bufferedReader().use { it.readText() })
                    parseReleaseMeta(json)?.let { return it }
                }
            } catch (err: Exception) {
                Log.w(TAG, "Latest release check failed: ${err.message}")
            } finally {
                latestConn.disconnect()
            }
        }

        val listConn = openGitHubGet(RELEASES_LIST_API) ?: return null
        return try {
            if (listConn.responseCode != HttpURLConnection.HTTP_OK) return null
            val array = JSONArray(listConn.inputStream.bufferedReader().use { it.readText() })
            var newest: ReleaseMeta? = null
            for (i in 0 until array.length()) {
                val candidate = array.optJSONObject(i) ?: continue
                val parsed = parseReleaseMeta(candidate) ?: continue
                if (newest == null || PanguVersionComparator.compare(parsed.version, newest.version) > 0) {
                    newest = parsed
                }
            }
            newest
        } catch (err: Exception) {
            Log.w(TAG, "Background release list check failed: ${err.message}")
            null
        } finally {
            listConn.disconnect()
        }
    }

    private fun openGitHubGet(url: String): HttpURLConnection? = runCatching {
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Pangu-Android")
        }
    }.getOrNull()

    private fun parseReleaseMeta(json: JSONObject): ReleaseMeta? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val version = json.optString("tag_name").removePrefix("v").trim()
        if (version.isBlank()) return null
        val assets = json.optJSONArray("assets") ?: return null
        var apkSize: Long? = null
        var hasApk = false
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            if (asset.optString("name") == "Pangu.apk") {
                val url = asset.optString("browser_download_url")
                if (url.startsWith("https://github.com/vasantharaidu/Pangu/releases/download/") &&
                    url.endsWith("/Pangu.apk")
                ) {
                    hasApk = true
                    apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                }
                break
            }
        }
        if (!hasApk) return null
        val releasedDate = json.optString("published_at").take(10).ifBlank { null }
        val summary = json.optString("body")
            .lines()
            .map { it.trim().removePrefix("- ").removePrefix("* ").trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") }
            ?.take(120)
        return ReleaseMeta(version, releasedDate, apkSize, summary)
    }

    private fun postUpdateNotification(release: ReleaseMeta) {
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

        val sizeSuffix = release.apkSizeBytes?.let { " • ${formatMb(it)}" }.orEmpty()
        val text = release.summary
            ?: "v${release.version} is ready to install over v${BuildConfig.VERSION_NAME}$sizeSuffix."

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pangu v${release.version} update ready$sizeSuffix")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Update now", pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    private data class ReleaseMeta(
        val version: String,
        val releasedDate: String?,
        val apkSizeBytes: Long?,
        val summary: String?
    )

    companion object {
        private const val TAG = "PanguUpdateWorker"
        const val CHANNEL_ID = "pangu_app_updates"
        const val NOTIFICATION_ID = 40_079
        const val UNIQUE_WORK_NAME = "pangu_periodic_update_check"
        const val EXTRA_OPEN_UPDATE_SCREEN = "extra_open_update_screen"
        private const val PREFS_NAME = "pangu_github_updates"
        private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
        private const val RELEASES_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases/latest"
        private const val RELEASES_LIST_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases?per_page=10"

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
                        description = "Alerts you as soon as a newer version of Pangu is available to install."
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
