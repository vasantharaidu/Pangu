package com.example.update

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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Releases updater for APK-installed builds. Android still requires the user to approve
 * installation; this controller checks, downloads Pangu.apk with progress, and opens the system
 * package installer directly from inside the app.
 */
class PanguGitHubUpdateController(private val activity: ComponentActivity) {
    private val preferences = activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val downloadManager = activity.getSystemService(DownloadManager::class.java)

    private val _uiState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    val uiState: StateFlow<PlayUpdateUiState> = _uiState.asStateFlow()

    private var cachedRelease: Release? = null
    private var pendingInstallUri: Uri? = null
    private var progressJob: Job? = null

    private var activeDownloadId: Long
        get() = preferences.getLong(KEY_DOWNLOAD_ID, -1L)
        set(value) { preferences.edit().putLong(KEY_DOWNLOAD_ID, value).apply() }

    private var lastAutoCheckMs: Long
        get() = preferences.getLong(KEY_LAST_CHECK_MS, 0L)
        set(value) { preferences.edit().putLong(KEY_LAST_CHECK_MS, value).apply() }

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

    fun checkForUpdate(userInitiated: Boolean = false) {
        if (isInstalledFromGooglePlay(activity)) {
            if (userInitiated) {
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    "Updates for this build are managed by Google Play."
                )
            }
            return
        }
        if (resumeExistingDownload(userInitiated)) return

        if (userInitiated) {
            _uiState.value = PlayUpdateUiState.Checking
        }
        lastAutoCheckMs = System.currentTimeMillis()

        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { fetchLatestReleaseResult() }
            val release = result.release
            if (release == null) {
                if (userInitiated) {
                    _uiState.value = PlayUpdateUiState.InfoMessage(
                        result.message ?: "Unable to check GitHub Releases right now. Check your connection and try again."
                    )
                }
                return@launch
            }

            if (PanguVersionComparator.compare(release.version, BuildConfig.VERSION_NAME) > 0) {
                cachedRelease = release
                _uiState.value = PlayUpdateUiState.UpdateAvailable(
                    availableVersionCode = release.version.substringAfterLast('.').toIntOrNull()
                        ?: BuildConfig.VERSION_CODE + 1,
                    isImmediateRecommended = false,
                    versionLabel = release.version,
                    releaseNotes = release.notes,
                    releasedDate = release.releasedDate,
                    apkSizeBytes = release.apkSizeBytes,
                    releaseBullets = release.bullets
                )
            } else {
                cachedRelease = null
                if (userInitiated) {
                    _uiState.value = PlayUpdateUiState.UpToDate
                }
            }
        }
    }

    fun startAvailableUpdate() {
        val release = cachedRelease
        if (release == null) {
            checkForUpdate(userInitiated = true)
            return
        }
        downloadUpdate(release)
    }

    fun completeDownloadedUpdate() {
        val uri = pendingInstallUri
            ?: preferences.getString(KEY_PENDING_INSTALL_URI, null)?.let(Uri::parse)
        if (uri == null) {
            checkForUpdate(userInitiated = true)
            return
        }
        if (canInstallPackages()) {
            preferences.edit().remove(KEY_PENDING_INSTALL_URI).apply()
            pendingInstallUri = null
            launchInstaller(uri)
        } else {
            requestInstallPermission(uri)
        }
    }

    fun openReleasesPage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(context, "Could not open GitHub Releases page", Toast.LENGTH_LONG).show()
            }
    }

    fun onResume() {
        val pendingUri = preferences.getString(KEY_PENDING_INSTALL_URI, null)
        if (pendingUri != null) {
            val parsed = Uri.parse(pendingUri)
            pendingInstallUri = parsed
            if (canInstallPackages()) {
                preferences.edit().remove(KEY_PENDING_INSTALL_URI).apply()
                pendingInstallUri = null
                launchInstaller(parsed)
            } else {
                _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            }
            return
        }
        if (activeDownloadId < 0L && System.currentTimeMillis() - lastAutoCheckMs >= AUTO_CHECK_INTERVAL_MS) {
            checkForUpdate(userInitiated = false)
        }
    }

    fun release() {
        progressJob?.cancel()
        progressJob = null
        runCatching { activity.unregisterReceiver(downloadReceiver) }
    }

    private fun fetchLatestReleaseResult(): FetchResult {
        val latestConnection = openGitHubGet(RELEASES_API)
            ?: return FetchResult(null, "Unable to reach GitHub right now. Check your internet connection.")
        var latestTagHint: String? = null
        try {
            val code = latestConnection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val releaseJson = JSONObject(latestConnection.inputStream.bufferedReader().use { it.readText() })
                latestTagHint = releaseJson.optString("tag_name").trim().ifBlank { null }
                val parsed = parsePanguRelease(releaseJson)
                if (parsed != null) return FetchResult(parsed, null)
            } else if (code != HttpURLConnection.HTTP_NOT_FOUND) {
                return FetchResult(null, "Update check returned HTTP $code. Try again in a moment.")
            }
        } catch (_: Exception) {
            return FetchResult(null, "Could not read update details from GitHub. Try again shortly.")
        } finally {
            latestConnection.disconnect()
        }

        // Fallback: if /releases/latest is missing Pangu.apk (for example, another workflow published
        // a release without Pangu.apk), scan recent stable releases for the newest Pangu.apk build.
        val listConnection = openGitHubGet(RELEASES_LIST_API)
            ?: return FetchResult(null, missingApkMessage(latestTagHint))
        return try {
            val code = listConnection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return FetchResult(
                    null,
                    "No published release yet. Run 'Publish Pangu APK Release' in GitHub Actions once to enable direct in-app updates."
                )
            }
            if (code != HttpURLConnection.HTTP_OK) {
                return FetchResult(null, missingApkMessage(latestTagHint))
            }
            val array = JSONArray(listConnection.inputStream.bufferedReader().use { it.readText() })
            var newestPangu: Release? = null
            for (index in 0 until array.length()) {
                val candidate = array.optJSONObject(index) ?: continue
                val parsed = parsePanguRelease(candidate) ?: continue
                if (newestPangu == null || PanguVersionComparator.compare(parsed.version, newestPangu.version) > 0) {
                    newestPangu = parsed
                }
            }
            if (newestPangu != null) {
                FetchResult(newestPangu, null)
            } else {
                FetchResult(null, missingApkMessage(latestTagHint))
            }
        } catch (_: Exception) {
            FetchResult(null, missingApkMessage(latestTagHint))
        } finally {
            listConnection.disconnect()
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

    private fun parsePanguRelease(release: JSONObject): Release? {
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        val version = release.optString("tag_name").removePrefix("v").trim()
        if (version.isBlank()) return null
        val assets = release.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        var apkSizeBytes: Long? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            if (asset.optString("name") == APK_ASSET_NAME) {
                apkUrl = asset.optString("browser_download_url")
                apkSizeBytes = asset.optLong("size", 0L).takeIf { it > 0L }
                break
            }
        }
        val safeUrl = apkUrl?.takeIf {
            it.startsWith(RELEASE_DOWNLOAD_PREFIX) && it.endsWith("/$APK_ASSET_NAME")
        } ?: return null
        val releasedDate = release.optString("published_at").take(10).ifBlank { null }
        val bullets = release.optString("body")
            .lines()
            .map { it.trim().removePrefix("- ").removePrefix("* ").trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .take(8)
        val rawNotes = bullets.take(2).joinToString(" • ").take(140).ifBlank { null }
        return Release(version, safeUrl, rawNotes, releasedDate, apkSizeBytes, bullets)
    }

    private fun missingApkMessage(latestTag: String?): String =
        if (!latestTag.isNullOrBlank()) {
            "Latest release ($latestTag) is missing $APK_ASSET_NAME. Run 'Publish Pangu APK Release' in GitHub Actions."
        } else {
            "Latest release is missing $APK_ASSET_NAME."
        }

    private fun downloadUpdate(release: Release) {
        if (downloadManager == null) {
            _uiState.value = PlayUpdateUiState.InfoMessage("Android Download Manager is unavailable on this device.")
            return
        }
        runCatching {
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("Pangu ${release.version}")
                .setDescription("Downloading Pangu v${release.version}")
                .setMimeType(APK_MIME_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    activity,
                    Environment.DIRECTORY_DOWNLOADS,
                    "Pangu-update-${release.version}.apk"
                )
            val id = downloadManager.enqueue(request)
            activeDownloadId = id
            _uiState.value = PlayUpdateUiState.Downloading(0L, 0L)
            startProgressPolling(id)
            Toast.makeText(activity, "Downloading Pangu v${release.version}…", Toast.LENGTH_SHORT).show()
        }.onFailure {
            _uiState.value = PlayUpdateUiState.InfoMessage("Unable to start in-app update download.")
            Toast.makeText(activity, "Unable to start Pangu update download", Toast.LENGTH_LONG).show()
        }
    }

    private fun startProgressPolling(downloadId: Long) {
        progressJob?.cancel()
        progressJob = activity.lifecycleScope.launch {
            while (isActive && activeDownloadId == downloadId) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val statusTuple = runCatching {
                    downloadManager?.query(query)?.use { cursor ->
                        if (!cursor.moveToFirst()) return@use null
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val bytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        Triple(status, bytes, total)
                    }
                }.getOrNull() ?: break

                when (statusTuple.first) {
                    DownloadManager.STATUS_PENDING,
                    DownloadManager.STATUS_RUNNING,
                    DownloadManager.STATUS_PAUSED -> {
                        _uiState.value = PlayUpdateUiState.Downloading(
                            bytesDownloaded = statusTuple.second.coerceAtLeast(0L),
                            totalBytesToDownload = statusTuple.third.coerceAtLeast(0L)
                        )
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        handleDownloadCompletion(downloadId)
                        break
                    }
                    DownloadManager.STATUS_FAILED -> {
                        handleDownloadCompletion(downloadId)
                        break
                    }
                }
                delay(400L)
            }
        }
    }

    private fun resumeExistingDownload(userInitiated: Boolean): Boolean {
        val downloadId = activeDownloadId
        if (downloadId < 0L) return false
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = runCatching { downloadManager?.query(query) }.getOrNull() ?: return false
        cursor.use {
            if (!it.moveToFirst()) {
                activeDownloadId = -1L
                return false
            }
            return when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                DownloadManager.STATUS_PAUSED -> {
                    val bytes = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    _uiState.value = PlayUpdateUiState.Downloading(bytes.coerceAtLeast(0L), total.coerceAtLeast(0L))
                    startProgressPolling(downloadId)
                    if (userInitiated) {
                        Toast.makeText(activity, "Update download is already in progress.", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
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
        progressJob?.cancel()
        progressJob = null
        val dm = downloadManager ?: return
        val query = DownloadManager.Query().setFilterById(downloadId)
        dm.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                activeDownloadId = -1L
                _uiState.value = PlayUpdateUiState.InfoMessage("Update download failed (code $reason). Try again.")
                Toast.makeText(activity, "Pangu update download failed ($reason)", Toast.LENGTH_LONG).show()
                return
            }
        }
        val apkUri = dm.getUriForDownloadedFile(downloadId)
        if (apkUri == null) {
            activeDownloadId = -1L
            _uiState.value = PlayUpdateUiState.InfoMessage("Downloaded file could not be opened. Try again.")
            return
        }
        preferences.edit()
            .putString(KEY_PENDING_INSTALL_URI, apkUri.toString())
            .apply()
        pendingInstallUri = apkUri
        activeDownloadId = -1L
        _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
        if (canInstallPackages()) {
            preferences.edit().remove(KEY_PENDING_INSTALL_URI).apply()
            pendingInstallUri = null
            launchInstaller(apkUri)
        } else {
            requestInstallPermission(apkUri)
        }
    }

    private fun requestInstallPermission(apkUri: Uri) {
        pendingInstallUri = apkUri
        _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
        Toast.makeText(
            activity,
            "Allow Pangu to install updates once, then tap Install Update.",
            Toast.LENGTH_LONG
        ).show()
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${activity.packageName}")
        )
        runCatching { activity.startActivity(settingsIntent) }
            .onFailure {
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    "Enable 'Install unknown apps' for Pangu in Android Settings to finish updating."
                )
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
                _uiState.value = PlayUpdateUiState.InfoMessage("Android could not open the Pangu installer.")
                Toast.makeText(activity, "Android could not open the Pangu installer", Toast.LENGTH_LONG).show()
            }
    }

    private data class Release(
        val version: String,
        val apkUrl: String,
        val notes: String? = null,
        val releasedDate: String? = null,
        val apkSizeBytes: Long? = null,
        val bullets: List<String> = emptyList()
    )
    private data class FetchResult(val release: Release?, val message: String?)

    companion object {
        private const val PREFERENCES = "pangu_github_updates"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val KEY_PENDING_INSTALL_URI = "pending_install_uri"
        private const val KEY_LAST_CHECK_MS = "last_auto_check_ms"
        private const val AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L
        private const val RELEASES_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases/latest"
        private const val RELEASES_LIST_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases?per_page=10"
        private const val RELEASES_PAGE_URL = "https://github.com/vasantharaidu/Pangu/releases/latest"
        private const val RELEASE_DOWNLOAD_PREFIX = "https://github.com/vasantharaidu/Pangu/releases/download/"
        private const val APK_ASSET_NAME = "Pangu.apk"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val GOOGLE_PLAY_INSTALLER = "com.android.vending"

        fun isInstalledFromGooglePlay(context: Context): Boolean {
            return runCatching {
                val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getInstallerPackageName(context.packageName)
                }
                installer == GOOGLE_PLAY_INSTALLER
            }.getOrDefault(false)
        }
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
