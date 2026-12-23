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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PlayUpdateUiState {
    data object Idle : PlayUpdateUiState
    data object Checking : PlayUpdateUiState
    data object UpToDate : PlayUpdateUiState
    data class UpdateAvailable(
        val availableVersionCode: Int,
        val isImmediateRecommended: Boolean,
        val versionLabel: String? = null,
        val releaseNotes: String? = null,
        val releasedDate: String? = null,
        val apkSizeBytes: Long? = null,
        val releaseBullets: List<String> = emptyList()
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
                if (userInitiated) {
                    val friendly = when ((error as? InstallException)?.errorCode) {
                        InstallErrorCode.ERROR_APP_NOT_OWNED ->
                            "Installed outside Google Play. Once published on Play Store, in-app updates work automatically."
                        InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND ->
                            "Google Play Store is not available on this device."
                        else ->
                            "Unable to reach Google Play right now. Check your connection or open Play Store."
                    }
                    _uiState.value = PlayUpdateUiState.InfoMessage(friendly)
                }
            }
    }

    /**
     * Resumes stalled immediate updates or notifies when a flexible update finished downloading in background.
     */
    private var lastAutoCheckMs: Long = 0L

    fun onResume() {
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            cachedUpdateInfo = info
            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                _uiState.value = PlayUpdateUiState.DownloadedReadyToInstall
            } else if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            ) {
                launchUpdateFlow(info, immediate = true)
            } else if (System.currentTimeMillis() - lastAutoCheckMs >= AUTO_CHECK_INTERVAL_MS) {
                lastAutoCheckMs = System.currentTimeMillis()
                checkForUpdate(userInitiated = false)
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
        private const val IMMEDIATE_PRIORITY_THRESHOLD = 4
        private const val IMMEDIATE_STALENESS_DAYS = 7
        private const val AUTO_CHECK_INTERVAL_MS = 30L * 60L * 1000L
    }
}
