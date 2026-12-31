package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared GitHub Releases fetcher, silent background APK downloader, and archive validator.
 * Uses app cache + FileProvider so background downloads run silently with zero extra permissions
 * and zero DownloadManager notification noise.
 */
object PanguUpdateDownloader {
    private const val TAG = "PanguUpdateDownloader"
    const val PREFERENCES = "pangu_github_updates"
    const val KEY_READY_APK_PATH = "ready_apk_path"
    const val KEY_READY_VERSION = "ready_apk_version"
    const val KEY_PENDING_INSTALL_URI = "pending_install_uri"
    const val KEY_LAST_CHECK_MS = "last_auto_check_ms"
    const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    const val KEY_DOWNLOAD_ID = "download_id"

    private const val UPDATES_DIR = "pangu_updates"
    private const val RELEASES_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases/latest"
    private const val RELEASES_LIST_API = "https://api.github.com/repos/vasantharaidu/Pangu/releases?per_page=10"
    private const val RELEASE_DOWNLOAD_PREFIX = "https://github.com/vasantharaidu/Pangu/releases/download/"
    private const val APK_ASSET_NAME = "Pangu.apk"
    private const val MAX_REDIRECTS = 6
    private const val BUFFER_BYTES = 16 * 1024

    private val downloadInProgress = AtomicBoolean(false)

    data class ReleaseInfo(
        val version: String,
        val apkUrl: String,
        val notes: String? = null,
        val releasedDate: String? = null,
        val apkSizeBytes: Long? = null,
        val bullets: List<String> = emptyList()
    )

    data class FetchResult(val release: ReleaseInfo?, val message: String?)

    data class ReadyApk(
        val version: String,
        val file: File
    )

    fun isDownloading(): Boolean = downloadInProgress.get()

    fun fetchLatestReleaseResult(): FetchResult {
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

        // Fallback: if /releases/latest lacks Pangu.apk, scan recent stable releases for newest Pangu.apk.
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
            var newestPangu: ReleaseInfo? = null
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

    fun getReadyApk(context: Context): ReadyApk? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val path = prefs.getString(KEY_READY_APK_PATH, null) ?: return null
        val savedVersion = prefs.getString(KEY_READY_VERSION, null)
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) {
            clearReadyApkPrefs(context)
            return null
        }
        val inspectedVersion = validateNewerApk(context, file)
        if (inspectedVersion == null) {
            runCatching { file.delete() }
            clearReadyApkPrefs(context)
            return null
        }
        val resolvedVersion = savedVersion?.takeIf {
            PanguVersionComparator.compare(it, BuildConfig.VERSION_NAME) > 0
        } ?: inspectedVersion
        return ReadyApk(version = resolvedVersion, file = file)
    }

    fun cleanupStaleApks(context: Context) {
        val dir = updatesDir(context)
        val validReady = getReadyApk(context)?.file?.canonicalPath
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val isActivePart = file.name.endsWith(".part") && downloadInProgress.get()
            if (isActivePart) return@forEach
            val matchesValid = validReady != null && runCatching { file.canonicalPath }.getOrNull() == validReady
            if (!matchesValid) {
                runCatching { file.delete() }
            }
        }
        // Clear legacy DownloadManager pending URI if the installed app is already up to date.
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_PENDING_INSTALL_URI) && validReady == null) {
            prefs.edit().remove(KEY_PENDING_INSTALL_URI).apply()
        }
    }

    suspend fun downloadApkSilently(
        context: Context,
        release: ReleaseInfo,
        onProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): ReadyApk? = withContext(Dispatchers.IO) {
        // Already downloaded and validated for this version or newer?
        val existing = getReadyApk(context)
        if (existing != null && PanguVersionComparator.compare(existing.version, release.version) >= 0) {
            return@withContext existing
        }
        if (!release.apkUrl.startsWith(RELEASE_DOWNLOAD_PREFIX) || !release.apkUrl.endsWith("/$APK_ASSET_NAME")) {
            return@withContext null
        }
        if (!downloadInProgress.compareAndSet(false, true)) {
            return@withContext null
        }

        val dir = updatesDir(context).apply { mkdirs() }
        val safeVer = release.version.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val partFile = File(dir, "Pangu-update-$safeVer.apk.part")
        val finalFile = File(dir, "Pangu-update-$safeVer.apk")
        var connection: HttpURLConnection? = null
        try {
            if (partFile.exists()) partFile.delete()
            connection = openHttpsFollowingRedirects(release.apkUrl) ?: return@withContext null
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
                ?: release.apkSizeBytes?.takeIf { it > 0L }
                ?: -1L

            var downloaded = 0L
            var lastReportMs = 0L
            onProgress?.invoke(0L, totalBytes.coerceAtLeast(0L))
            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 250L) {
                            lastReportMs = now
                            onProgress?.invoke(downloaded, totalBytes.coerceAtLeast(0L))
                        }
                    }
                    output.flush()
                }
            }
            onProgress?.invoke(downloaded, totalBytes.coerceAtLeast(downloaded))

            if (downloaded <= 0L) {
                partFile.delete()
                return@withContext null
            }
            if (connection.contentLengthLong > 0L && downloaded < connection.contentLengthLong) {
                Log.w(TAG, "Incomplete APK download: $downloaded / ${connection.contentLengthLong}")
                partFile.delete()
                return@withContext null
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val validatedVersion = validateNewerApk(context, finalFile)
            if (validatedVersion == null) {
                Log.w(TAG, "Downloaded APK failed package/version validation")
                finalFile.delete()
                return@withContext null
            }

            // Delete older cached APKs and record ready file.
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.canonicalPath != finalFile.canonicalPath) {
                    runCatching { file.delete() }
                }
            }
            val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_READY_APK_PATH, finalFile.absolutePath)
                .putString(KEY_READY_VERSION, release.version)
                .remove(KEY_PENDING_INSTALL_URI)
                .remove(KEY_DOWNLOAD_ID)
                .apply()
            ReadyApk(version = release.version, file = finalFile)
        } catch (err: Exception) {
            Log.w(TAG, "Silent APK download failed: ${err.message}")
            runCatching { partFile.delete() }
            null
        } finally {
            connection?.disconnect()
            downloadInProgress.set(false)
        }
    }

    fun contentUriForApk(context: Context, apkFile: File): Uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

    fun clearReadyApkPrefs(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_READY_APK_PATH)
            .remove(KEY_READY_VERSION)
            .remove(KEY_PENDING_INSTALL_URI)
            .apply()
    }

    private fun updatesDir(context: Context): File = File(context.cacheDir, UPDATES_DIR)

    private fun validateNewerApk(context: Context, file: File): String? {
        return runCatching {
            val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            } ?: return@runCatching null

            if (info.packageName != context.packageName) return@runCatching null
            val apkCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            val apkVersionName = info.versionName.orEmpty().trim()
            val newerByCode = apkCode > BuildConfig.VERSION_CODE.toLong()
            val newerByName = apkVersionName.isNotBlank() &&
                PanguVersionComparator.compare(apkVersionName, BuildConfig.VERSION_NAME) > 0
            if (!newerByCode && !newerByName) return@runCatching null
            apkVersionName.ifBlank { BuildConfig.VERSION_NAME }
        }.getOrNull()
    }

    private fun openHttpsFollowingRedirects(initialUrl: String): HttpURLConnection? {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!currentUrl.startsWith("https://")) return null
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Pangu-Android")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (location.isBlank()) return null
                currentUrl = if (location.startsWith("http")) location else URL(URL(currentUrl), location).toString()
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return null
            }
            return conn
        }
        return null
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

    private fun parsePanguRelease(release: JSONObject): ReleaseInfo? {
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
        return ReleaseInfo(version, safeUrl, rawNotes, releasedDate, apkSizeBytes, bullets)
    }

    private fun missingApkMessage(latestTag: String?): String =
        if (!latestTag.isNullOrBlank()) {
            "Latest release ($latestTag) is missing $APK_ASSET_NAME. Run 'Publish Pangu APK Release' in GitHub Actions."
        } else {
            "Latest release is missing $APK_ASSET_NAME."
        }
}
