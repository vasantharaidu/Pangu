package com.example.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallException
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallErrorCode
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface PlayUpdateUiState {
    data object Idle : PlayUpdateUiState
    data object Checking : PlayUpdateUiState
    data object UpToDate : PlayUpdateUiState
    data class GitHubUpdateAvailable(
        val availableVersionName: String,
        val releaseUrl: String
    ) : PlayUpdateUiState
    data object GitHubUpToDate : PlayUpdateUiState
    data class UpdateAvailable(
        val availableVersionCode: Int,
        val isImmediateRecommended: Boolean
    ) : PlayUpdateUiState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytesToDownload: Long
    ) : PlayUpdateUiState
    data object DownloadedReadyToInstall : PlayUpdateUiState
    data class InfoMessage(val message: String) : PlayUpdateUiState
}

/**
 * Manages official Google Play In-App Updates (Flexible + Immediate) for Pangu.
 * Fully compliant with Google Play Developer Program policies (no external APK sideloading).
 */
class PanguPlayUpdateController(
    context: Context,
    private val updateResultLauncher: ActivityResultLauncher<IntentSenderRequest>
) {
    private val appContext = context.applicationContext
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(appContext)
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    val uiState: StateFlow<PlayUpdateUiState> = _uiState.asStateFlow()

    private var cachedUpdateInfo: AppUpdateInfo? = null
    private var listenerRegistered = false

    private val installStateListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                _uiState.value = PlayUpdateUiState.Downloading(
                    bytesDownloaded = state.bytesDownloaded(),
                    totalBytesToDownload = state.totalBytesToDownload()
                )
            }
            InstallStatus.DOWNLOADED -> {
                _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            }
            InstallStatus.INSTALLED -> {
                _uiState.value = PlayUpdateUiState.UpToDate
                unregisterListener()
            }
            InstallStatus.FAILED -> {
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    "Play Store update download failed (code ${state.installErrorCode()}). Try again later."
                )
            }
            InstallStatus.CANCELED -> {
                _uiState.value = PlayUpdateUiState.InfoMessage("Update cancelled. You can update anytime from Profile.")
            }
            else -> Unit
        }
    }

    /**
     * Checks Google Play for available updates.
     * @param userInitiated When true, immediately launches the update flow if available and shows status feedback.
     */
    fun checkForUpdate(userInitiated: Boolean = false) {
        if (userInitiated) {
            _uiState.value = PlayUpdateUiState.Checking
        }

        // Play Core only serves apps installed through Google Play. APK installs
        // (GitHub, AI Studio, or direct sideload) must use the official GitHub release feed.
        val installer = runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getInstallerPackageName(appContext.packageName)
        }.getOrNull()
        if (installer != "com.android.vending") {
            checkGitHubRelease()
            return
        }

        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                cachedUpdateInfo = info

                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
                    return@addOnSuccessListener
                }

                when (info.updateAvailability()) {
                    UpdateAvailability.UPDATE_AVAILABLE -> {
                        val priority = info.updatePriority()
                        val stalenessDays = info.clientVersionStalenessDays() ?: 0
                        val preferImmediate = (priority >= IMMEDIATE_PRIORITY_THRESHOLD ||
                            stalenessDays >= IMMEDIATE_STALENESS_DAYS) &&
                            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)

                        _uiState.value = PlayUpdateUiState.UpdateAvailable(
                            availableVersionCode = info.availableVersionCode(),
                            isImmediateRecommended = preferImmediate
                        )

                        if (userInitiated || preferImmediate) {
                            launchUpdateFlow(info, preferImmediate)
                        }
                    }
                    UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        // Resume an in-progress immediate update automatically
                        if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            launchUpdateFlow(info, immediate = true)
                        }
                    }
                    else -> {
                        if (userInitiated) {
                            _uiState.value = PlayUpdateUiState.UpToDate
                        }
                    }
                }
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Play in-app update check unavailable: ${error.message}")
                when ((error as? InstallException)?.errorCode) {
                    InstallErrorCode.ERROR_APP_NOT_OWNED,
                    InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND -> checkGitHubRelease()
                    else -> if (userInitiated) {
                        _uiState.value = PlayUpdateUiState.InfoMessage(
                            "Google Play update check is unavailable. Check your connection and try again."
                        )
                    }
                }
            }
    }

    /**
     * Resumes stalled immediate updates or notifies when a flexible update finished downloading in background.
     */
    fun onResume() {
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            cachedUpdateInfo = info
            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            } else if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            ) {
                launchUpdateFlow(info, immediate = true)
            }
        }
    }

    fun startAvailableUpdate() {
        val info = cachedUpdateInfo
        if (info == null) {
            checkForUpdate(userInitiated = true)
            return
        }
        val state = _uiState.value
        val preferImmediate = (state as? PlayUpdateUiState.UpdateAvailable)?.isImmediateRecommended == true
        launchUpdateFlow(info, immediate = preferImmediate)
    }

    fun completeDownloadedUpdate() {
        appUpdateManager.completeUpdate()
    }

    fun onUpdateFlowResult(resultCode: Int) {
        if (resultCode != android.app.Activity.RESULT_OK) {
            _uiState.value = PlayUpdateUiState.InfoMessage(
                "Update postponed. You can update anytime from Profile."
            )
        }
    }

    fun openGitHubRelease(context: Context, releaseUrl: String = GITHUB_RELEASES_URL) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { _uiState.value = PlayUpdateUiState.InfoMessage("Could not open the Pangu release page.") }
    }

    private fun checkGitHubRelease() {
        _uiState.value = PlayUpdateUiState.Checking
        updateScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val connection = (URL(GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "Pangu-Android")
                    }
                    try {
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                            throw IllegalStateException("GitHub release lookup returned HTTP ${connection.responseCode}")
                        }
                        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        val tag = release.optString("tag_name").removePrefix("v").removePrefix("V")
                        val releaseUrl = release.optString("html_url", GITHUB_RELEASES_URL)
                        val assets = release.optJSONArray("assets")
                        val hasApk = assets != null && (0 until assets.length()).any {
                            assets.optJSONObject(it)?.optString("name")?.let { name ->
                                name.endsWith(".apk", ignoreCase = true) ||
                                    (name.endsWith(".zip", ignoreCase = true) && name.contains("apk", ignoreCase = true))
                            } == true
                        }
                        if (tag.isBlank() || !hasApk) {
                            throw IllegalStateException("No APK or APK package is published in the latest Pangu release.")
                        }
                        Triple(tag, releaseUrl, compareVersions(tag, BuildConfig.VERSION_NAME) > 0)
                    } finally {
                        connection.disconnect()
                    }
                }
            }.onSuccess { (tag, url, newer) ->
                _uiState.value = if (newer) {
                    PlayUpdateUiState.GitHubUpdateAvailable(tag, url)
                } else {
                    PlayUpdateUiState.GitHubUpToDate
                }
            }.onFailure { error ->
                Log.w(TAG, "GitHub APK update check failed: ${error.message}")
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    error.message?.takeIf { it.contains("No APK", ignoreCase = true) }
                        ?: "Could not check GitHub for updates. Please try again later."
                )
            }
        }
    }

    private fun compareVersions(remote: String, current: String): Int {
        fun parts(value: String) = value.substringBefore('-').split('.')
            .map { it.toIntOrNull() ?: 0 }
        val left = parts(remote)
        val right = parts(current)
        for (index in 0 until maxOf(left.size, right.size)) {
            val diff = (left.getOrElse(index) { 0 }).compareTo(right.getOrElse(index) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    fun openPlayStoreListing(context: Context) {
        val packageName = BuildConfig.APPLICATION_ID
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(marketIntent)
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(webIntent) }
        }
    }

    fun release() {
        unregisterListener()
        updateScope.cancel()
    }

    private fun launchUpdateFlow(info: AppUpdateInfo, immediate: Boolean) {
        val updateType = when {
            immediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> {
                _uiState.value = PlayUpdateUiState.InfoMessage("Update is available on Google Play.")
                return
            }
        }

        if (updateType == AppUpdateType.FLEXIBLE && !listenerRegistered) {
            appUpdateManager.registerListener(installStateListener)
            listenerRegistered = true
        }

        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                updateResultLauncher,
                AppUpdateOptions.newBuilder(updateType).build()
            )
        }.onFailure { err ->
            Log.e(TAG, "Failed to launch Play update flow", err)
            _uiState.value = PlayUpdateUiState.InfoMessage("Could not launch Play Store update dialog.")
        }
    }

    private fun unregisterListener() {
        if (listenerRegistered) {
            runCatching { appUpdateManager.unregisterListener(installStateListener) }
            listenerRegistered = false
        }
    }

    companion object {
        private const val TAG = "PanguPlayUpdate"
        private const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/vasantharaidu/Pangu-Downloads/releases/latest"
        private const val GITHUB_RELEASES_URL = "https://github.com/vasantharaidu/Pangu-Downloads/releases/latest"
        private const val IMMEDIATE_PRIORITY_THRESHOLD = 4
        private const val IMMEDIATE_STALENESS_DAYS = 7
    }
}
