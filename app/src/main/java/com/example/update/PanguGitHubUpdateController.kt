package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * GitHub Releases updater for APK-installed builds.
 * Checks for newer releases, silently downloads & validates Pangu.apk in the background
 * (zero extra permissions, zero DownloadManager notification clutter), cleans up stale APKs
 * after manual or in-app upgrades, and opens the Android system installer in 1 tap.
 * (Android OS always requires user approval to install sideloaded APKs.)
 */
class PanguGitHubUpdateController(private val activity: ComponentActivity) {
    private val preferences = activity.getSharedPreferences(PanguUpdateDownloader.PREFERENCES, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    val uiState: StateFlow<PlayUpdateUiState> = _uiState.asStateFlow()

    private var cachedRelease: PanguUpdateDownloader.ReleaseInfo? = null
    private var downloadJob: Job? = null
    private var awaitingPermissionForFile: File? = null

    private var lastAutoCheckMs: Long
        get() = preferences.getLong(PanguUpdateDownloader.KEY_LAST_CHECK_MS, 0L)
        set(value) { preferences.edit().putLong(PanguUpdateDownloader.KEY_LAST_CHECK_MS, value).apply() }

    fun checkForUpdate(userInitiated: Boolean = false) {
        if (isInstalledFromGooglePlay(activity)) {
            if (userInitiated) {
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    "Updates for this build are managed by Google Play."
                )
            }
            return
        }

        // Immediately discard any cached APK from an older or already-installed build.
        PanguUpdateDownloader.cleanupStaleApks(activity)

        // If a newer APK is already silently downloaded and validated, show ready state immediately.
        val alreadyReady = PanguUpdateDownloader.getReadyApk(activity)
        if (alreadyReady != null) {
            _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            if (userInitiated) {
                Toast.makeText(
                    activity,
                    "Pangu v${alreadyReady.version} is already downloaded and ready to install.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        if (downloadJob?.isActive == true || PanguUpdateDownloader.isDownloading()) {
            if (userInitiated) {
                Toast.makeText(activity, "Downloading Pangu update in background…", Toast.LENGTH_SHORT).show()
            }
            return
        }

        if (userInitiated) {
            _uiState.value = PlayUpdateUiState.Checking
        }
        lastAutoCheckMs = System.currentTimeMillis()

        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { PanguUpdateDownloader.fetchLatestReleaseResult() }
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
                // Automatically start silent background download so it is ready without extra taps.
                startSilentDownload(release, openInstallerWhenDone = false)
            } else {
                cachedRelease = null
                PanguUpdateDownloader.cleanupStaleApks(activity)
                if (userInitiated) {
                    _uiState.value = PlayUpdateUiState.UpToDate
                } else if (_uiState.value !is PlayUpdateUiState.Idle) {
                    _uiState.value = PlayUpdateUiState.Idle
                }
            }
        }
    }

    fun startAvailableUpdate() {
        val ready = PanguUpdateDownloader.getReadyApk(activity)
        if (ready != null) {
            installFile(ready.file)
            return
        }
        val release = cachedRelease
        if (release == null) {
            checkForUpdate(userInitiated = true)
            return
        }
        Toast.makeText(activity, "Downloading Pangu v${release.version}…", Toast.LENGTH_SHORT).show()
        startSilentDownload(release, openInstallerWhenDone = true)
    }

    fun completeDownloadedUpdate() {
        val ready = PanguUpdateDownloader.getReadyApk(activity)
        if (ready == null) {
            _uiState.value = PlayUpdateUiState.Idle
            checkForUpdate(userInitiated = true)
            return
        }
        installFile(ready.file)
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
        // Clear any stale APK if the user upgraded manually outside the app.
        PanguUpdateDownloader.cleanupStaleApks(activity)

        val pendingFile = awaitingPermissionForFile
        if (pendingFile != null) {
            if (canInstallPackages() && pendingFile.exists()) {
                awaitingPermissionForFile = null
                installFile(pendingFile)
                return
            } else if (!pendingFile.exists()) {
                awaitingPermissionForFile = null
            }
        }

        val ready = PanguUpdateDownloader.getReadyApk(activity)
        if (ready != null) {
            _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            return
        }

        if (_uiState.value is PlayUpdateUiState.DownloadedReadyToInstall) {
            _uiState.value = PlayUpdateUiState.Idle
        }

        if (downloadJob?.isActive != true &&
            !PanguUpdateDownloader.isDownloading() &&
            System.currentTimeMillis() - lastAutoCheckMs >= AUTO_CHECK_INTERVAL_MS
        ) {
            checkForUpdate(userInitiated = false)
        }
    }

    fun release() {
        downloadJob?.cancel()
        downloadJob = null
    }

    private fun startSilentDownload(
        release: PanguUpdateDownloader.ReleaseInfo,
        openInstallerWhenDone: Boolean
    ) {
        if (downloadJob?.isActive == true) return
        downloadJob = activity.lifecycleScope.launch {
            _uiState.value = PlayUpdateUiState.Downloading(0L, release.apkSizeBytes ?: 0L)
            val ready = PanguUpdateDownloader.downloadApkSilently(
                context = activity,
                release = release,
                onProgress = { downloaded, total ->
                    _uiState.value = PlayUpdateUiState.Downloading(
                        bytesDownloaded = downloaded,
                        totalBytesToDownload = total
                    )
                }
            )
            if (ready == null) {
                // Keep UpdateAvailable visible so user can retry if silent download dropped offline.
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
                if (openInstallerWhenDone) {
                    Toast.makeText(activity, "Unable to download Pangu update right now.", Toast.LENGTH_LONG).show()
                }
                return@launch
            }

            _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            if (openInstallerWhenDone) {
                installFile(ready.file)
            }
        }
    }

    private fun installFile(apkFile: File) {
        if (!canInstallPackages()) {
            awaitingPermissionForFile = apkFile
            _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            Toast.makeText(
                activity,
                "Allow Pangu to install updates once, then tap Install.",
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
            return
        }

        runCatching {
            val contentUri = PanguUpdateDownloader.contentUriForApk(activity, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(installIntent)
        }.onFailure {
            _uiState.value = PlayUpdateUiState.InfoMessage("Android could not open the Pangu installer.")
            Toast.makeText(activity, "Android could not open the Pangu installer", Toast.LENGTH_LONG).show()
        }
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            activity.packageManager.canRequestPackageInstalls()

    companion object {
        private const val AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L
        private const val RELEASES_PAGE_URL = "https://github.com/vasantharaidu/Pangu/releases/latest"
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
