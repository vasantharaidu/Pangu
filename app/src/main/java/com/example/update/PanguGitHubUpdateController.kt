package com.example.update

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Releases updater for APK-installed builds. Android still requires the user to approve
 * installation; this controller only checks, downloads, and opens the system package installer.
 */
class PanguGitHubUpdateController(private val activity: ComponentActivity) {
    private val preferences = activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val downloadManager = activity.getSystemService(DownloadManager::class.java)
    private var activeDownloadId: Long
        get() = preferences.getLong(KEY_DOWNLOAD_ID, -1L)
        set(value) { preferences.edit().putLong(KEY_DOWNLOAD_ID, value).apply() }

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (completedId != activeDownloadId) return
            handleDownloadCompletion(completedId)
        }
    }

    init {
        ContextCompat.registerReceiver(
            activity,
            downloadReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    fun checkForUpdate() {
        if (isInstalledFromGooglePlay()) return
        if (resumeExistingDownload()) return

        activity.lifecycleScope.launch {
            val release = withContext(Dispatchers.IO) {
                runCatching { fetchLatestRelease() }.getOrNull()
            } ?: return@launch

            if (PanguVersionComparator.compare(release.version, BuildConfig.VERSION_NAME) > 0) {
                showUpdatePrompt(release)
            }
        }
    }

    fun onResume() {
        val pendingUri = preferences.getString(KEY_PENDING_INSTALL_URI, null) ?: return
        if (canInstallPackages()) {
            preferences.edit().remove(KEY_PENDING_INSTALL_URI).apply()
            launchInstaller(Uri.parse(pendingUri))
        }
    }

    fun release() {
        runCatching { activity.unregisterReceiver(downloadReceiver) }
    }

    private fun isInstalledFromGooglePlay(): Boolean {
        return runCatching {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.packageManager.getInstallSourceInfo(activity.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                activity.packageManager.getInstallerPackageName(activity.packageName)
            }
            installer == GOOGLE_PLAY_INSTALLER
        }.getOrDefault(false)
    }

    private fun fetchLatestRelease(): Release? {
        val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Pangu-Android")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            val release = JSONObject(json)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null

            val version = release.optString("tag_name").removePrefix("v").trim()
            if (version.isBlank()) return null
            val assets = release.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name") == APK_ASSET_NAME) {
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
            val safeUrl = apkUrl?.takeIf {
                it.startsWith(RELEASE_DOWNLOAD_PREFIX) && it.endsWith("/$APK_ASSET_NAME")
            } ?: return null
            Release(version, safeUrl)
        } finally {
            connection.disconnect()
        }
    }

    private fun showUpdatePrompt(release: Release) {
        if (activity.isFinishing || activity.isDestroyed) return
        AlertDialog.Builder(activity)
            .setTitle("Pangu update available")
            .setMessage("Version ${release.version} is available. You are using ${BuildConfig.VERSION_NAME}. Download and install it now?")
            .setNegativeButton("Later", null)
            .setPositiveButton("Download & Install") { _, _ -> downloadUpdate(release) }
            .show()
    }

    private fun downloadUpdate(release: Release) {
        runCatching {
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("Pangu ${release.version}")
                .setDescription("Downloading the latest Pangu update")
                .setMimeType(APK_MIME_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    activity,
                    Environment.DIRECTORY_DOWNLOADS,
                    "Pangu-update-${release.version}.apk"
                )
            activeDownloadId = downloadManager.enqueue(request)
            Toast.makeText(activity, "Pangu update download started", Toast.LENGTH_LONG).show()
        }.onFailure {
            Toast.makeText(activity, "Unable to start Pangu update download", Toast.LENGTH_LONG).show()
        }
    }

    private fun resumeExistingDownload(): Boolean {
        val downloadId = activeDownloadId
        if (downloadId < 0L) return false
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = runCatching { downloadManager.query(query) }.getOrNull() ?: return false
        cursor.use {
            if (!it.moveToFirst()) {
                activeDownloadId = -1L
                return false
            }
            return when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                DownloadManager.STATUS_PAUSED -> true
                DownloadManager.STATUS_SUCCESSFUL -> {
                    handleDownloadCompletion(downloadId)
                    true
                }
                else -> {
                    activeDownloadId = -1L
                    false
                }
            }
        }
    }

    private fun handleDownloadCompletion(downloadId: Long) {
        val query = DownloadManager.Query().setFilterById(downloadId)
        downloadManager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                Toast.makeText(activity, "Pangu update download failed ($reason)", Toast.LENGTH_LONG).show()
                activeDownloadId = -1L
                return
            }
        }
        val apkUri = downloadManager.getUriForDownloadedFile(downloadId) ?: return
        preferences.edit()
            .putString(KEY_PENDING_INSTALL_URI, apkUri.toString())
            .apply()
        activeDownloadId = -1L
        if (canInstallPackages()) {
            preferences.edit().remove(KEY_PENDING_INSTALL_URI).apply()
            launchInstaller(apkUri)
        } else {
            Toast.makeText(
                activity,
                "Allow Pangu to install updates, then Android will show the install confirmation.",
                Toast.LENGTH_LONG
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activity.packageName}")
            )
            activity.startActivity(settingsIntent)
        }
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            activity.packageManager.canRequestPackageInstalls()

    private fun launchInstaller(apkUri: Uri) {
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { activity.startActivity(installIntent) }
            .onFailure {
                Toast.makeText(activity, "Android could not open the Pangu installer", Toast.LENGTH_LONG).show()
            }
    }

    private data class Release(val version: String, val apkUrl: String)

    private companion object {
        const val PREFERENCES = "pangu_github_updates"
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_PENDING_INSTALL_URI = "pending_install_uri"
        const val RELEASES_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases/latest"
        const val RELEASE_DOWNLOAD_PREFIX = "https://github.com/vasantharaidu/Pangu/releases/download/"
        const val APK_ASSET_NAME = "Pangu.apk"
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        const val GOOGLE_PLAY_INSTALLER = "com.android.vending"
    }
}

object PanguVersionComparator {
    fun compare(first: String, second: String): Int {
        val left = first.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val right = second.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}
