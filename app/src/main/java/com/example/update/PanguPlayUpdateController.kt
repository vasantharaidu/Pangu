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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface PlayUpdateUiState {
    data object Idle : PlayUpdateUiState
    data object Checking : PlayUpdateUiState
    data object UpToDate : PlayUpdateUiState
    data class GitHubUpdateAvailable(
        val availableVersionName: String,
        val apkDownloadUrl: String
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

/** Routes Play-installed apps through Play Core and sideloaded apps through Pangu's GitHub releases. */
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
            InstallStatus.DOWNLOADING -> _uiState.value = PlayUpdateUiState.Downloading(
                state.bytesDownloaded(), state.totalBytesToDownload()
            )
            InstallStatus.DOWNLOADED -> _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            InstallStatus.INSTALLED -> {
                _uiState.value = PlayUpdateUiState.UpToDate
                unregisterListener()
            }
            InstallStatus.FAILED -> _uiState.value = PlayUpdateUiState.InfoMessage(
                "Play Store update download failed (code ${state.installErrorCode()}). Try again later."
            )
            InstallStatus.CANCELED -> _uiState.value = PlayUpdateUiState.InfoMessage(
                "Update cancelled. You can update anytime from Profile."
            )
            else -> Unit
        }
    }

    fun checkForUpdate(userInitiated: Boolean = false) {
        if (userInitiated) _uiState.value = PlayUpdateUiState.Checking

        if (!isInstalledFromPlay()) {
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
                        val staleDays = info.clientVersionStalenessDays() ?: 0
                        val immediate = (priority >= IMMEDIATE_PRIORITY_THRESHOLD ||
                            staleDays >= IMMEDIATE_STALENESS_DAYS) &&
                            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                        _uiState.value = PlayUpdateUiState.UpdateAvailable(
                            info.availableVersionCode(), immediate
                        )
                        if (userInitiated || immediate) launchUpdateFlow(info, immediate)
                    }
                    UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            launchUpdateFlow(info, immediate = true)
                        }
                    }
                    else -> if (userInitiated) _uiState.value = PlayUpdateUiState.UpToDate
                }
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Play update check unavailable: ${error.message}")
                when ((error as? InstallException)?.errorCode) {
                    InstallErrorCode.ERROR_APP_NOT_OWNED,
                    InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND -> checkGitHubRelease()
                    else -> if (userInitiated) _uiState.value = PlayUpdateUiState.InfoMessage(
                        "Google Play update check is unavailable. Check your connection and try again."
                    )
                }
            }
    }

    fun onResume() {
        if (!isInstalledFromPlay()) return
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            cachedUpdateInfo = info
            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            } else if (
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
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
        val immediate = (_uiState.value as? PlayUpdateUiState.UpdateAvailable)
            ?.isImmediateRecommended == true
        launchUpdateFlow(info, immediate)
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

    fun openGitHubRelease(context: Context, apkDownloadUrl: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkDownloadUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                _uiState.value = PlayUpdateUiState.InfoMessage("Could not open the Pangu APK download.")
            }
    }

    private fun isInstalledFromPlay(): Boolean {
        val installer = runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getInstallerPackageName(appContext.packageName)
        }.getOrNull()
        return installer == PLAY_INSTALLER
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
                            error("GitHub release lookup returned HTTP ${connection.responseCode}")
                        }
                        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) {
                            error("No stable Pangu release is currently published.")
                        }
                        val tag = release.optString("tag_name").removePrefix("v").removePrefix("V")
                        val assets = release.optJSONArray("assets")
                        val apk = assets?.let { list ->
                            (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                                .firstOrNull { it.optString("name") == APK_ASSET_NAME }
                        }
                        val downloadUrl = apk?.optString("browser_download_url").orEmpty()
                        if (tag.isBlank() || downloadUrl.isBlank()) {
                            error("The latest stable release does not contain Pangu.apk.")
                        }
                        Triple(tag, downloadUrl, compareVersions(tag, BuildConfig.VERSION_NAME) > 0)
                    } finally {
                        connection.disconnect()
                    }
                }
            }.onSuccess { (version, downloadUrl, newer) ->
                _uiState.value = if (newer) {
                    PlayUpdateUiState.GitHubUpdateAvailable(version, downloadUrl)
                } else {
                    PlayUpdateUiState.GitHubUpToDate
                }
            }.onFailure { error ->
                Log.w(TAG, "GitHub APK update check failed: ${error.message}")
                _uiState.value = PlayUpdateUiState.InfoMessage(
                    "Pangu update check is temporarily unavailable. You can retry from Profile."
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
            val result = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
            if (result != 0) return result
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
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(webIntent) }
        }
    }

    fun release() {
        unregisterListener()
        updateScope.cancel()
    }

    private fun launchUpdateFlow(info: AppUpdateInfo, immediate: Boolean) {
        val type = when {
            immediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> {
                _uiState.value = PlayUpdateUiState.InfoMessage("Update is available on Google Play.")
                return
            }
        }
        if (type == AppUpdateType.FLEXIBLE && !listenerRegistered) {
            appUpdateManager.registerListener(installStateListener)
            listenerRegistered = true
        }
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info, updateResultLauncher, AppUpdateOptions.newBuilder(type).build()
            )
        }.onFailure { error ->
            Log.e(TAG, "Failed to launch Play update flow", error)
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
        private const val TAG = "PanguUpdate"
        private const val PLAY_INSTALLER = "com.android.vending"
        private const val GITHUB_LATEST_RELEASE_API =
            "https://api.github.com/repos/vasantharaidu/Pangu/releases/latest"
        private const val APK_ASSET_NAME = "Pangu.apk"
        private const val IMMEDIATE_PRIORITY_THRESHOLD = 4
        private const val IMMEDIATE_STALENESS_DAYS = 7
    }
}
