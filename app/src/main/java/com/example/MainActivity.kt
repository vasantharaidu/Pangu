package com.example

import android.annotation.SuppressLint
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.PanguAppRoot
import com.example.notifications.PanguFcmTokenRegistrar
import com.google.firebase.auth.FirebaseAuth
import com.example.update.PanguPlayUpdateController
import com.example.update.PlayUpdateUiState
import com.example.update.PanguGitHubUpdateController
import com.example.util.PanguDeepLink
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private var playUpdateController: PanguPlayUpdateController? = null
    private var githubUpdateController: PanguGitHubUpdateController? = null
    private val fallbackUpdateState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    private val pendingGroupId = MutableStateFlow<String?>(null)
    private val pendingInviteToken = MutableStateFlow<String?>(null)
    private val openUpdateScreenRequested = MutableStateFlow(false)
    private val quickAddRequested = MutableStateFlow(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* FCM registration remains available even when display permission is denied. */ }

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        if (firebaseAuth.currentUser != null) {
            runCatching { PanguFcmTokenRegistrar.refresh(applicationContext) }
                .onFailure { Log.w("MainActivity", "FCM token registration unavailable: ${it.message}") }
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                val preferences = getSharedPreferences("pangu_notifications", MODE_PRIVATE)
                if (!preferences.getBoolean("permission_prompted", false)) {
                    preferences.edit().putBoolean("permission_prompted", true).apply()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        playUpdateController?.onUpdateFlowResult(result.resultCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingGroupId.value = PanguDeepLink.groupIdFrom(intent?.dataString)
        pendingInviteToken.value = PanguDeepLink.inviteTokenFrom(intent?.dataString)
        if (intent?.getBooleanExtra(com.example.update.UpdateCheckWorker.EXTRA_OPEN_UPDATE_SCREEN, false) == true) {
            openUpdateScreenRequested.value = true
        }
        if (PanguDeepLink.isQuickAdd(intent?.dataString)) {
            quickAddRequested.value = true
        }
        runCatching { com.example.update.UpdateCheckWorker.schedulePeriodic(applicationContext) }

        val installedFromPlay = PanguGitHubUpdateController.isInstalledFromGooglePlay(this)

        if (installedFromPlay) {
            playUpdateController = runCatching {
                PanguPlayUpdateController(this, playUpdateLauncher).also {
                    it.checkForUpdate(userInitiated = false)
                }
            }.onFailure { err ->
                Log.w("MainActivity", "Play In-App Update controller unavailable: ${err.message}")
            }.getOrNull()
        } else {
            githubUpdateController = runCatching {
                PanguGitHubUpdateController(this).also { it.checkForUpdate(userInitiated = false) }
            }.onFailure { err ->
                Log.w("MainActivity", "GitHub APK updater unavailable: ${err.message}")
            }.getOrNull()
        }

        setContent {
            val useGitHubUpdates = !installedFromPlay && githubUpdateController != null
            val stateFlow = if (useGitHubUpdates) {
                githubUpdateController?.uiState ?: fallbackUpdateState
            } else {
                playUpdateController?.uiState ?: fallbackUpdateState
            }
            val requestedGroupId by pendingGroupId.collectAsStateWithLifecycle()
            val requestedInviteToken by pendingInviteToken.collectAsStateWithLifecycle()
            val openUpdateRequested by openUpdateScreenRequested.collectAsStateWithLifecycle()
            val quickAddPending by quickAddRequested.collectAsStateWithLifecycle()
            val playUpdateState by stateFlow.collectAsStateWithLifecycle()
            PanguAppRoot(
                playUpdateState = playUpdateState,
                isGitHubUpdateChannel = useGitHubUpdates,
                pendingGroupId = requestedGroupId,
                pendingInviteToken = requestedInviteToken,
                openUpdateScreenTrigger = openUpdateRequested,
                quickAddTrigger = quickAddPending,
                onUpdateScreenTriggerHandled = { openUpdateScreenRequested.value = false },
                onQuickAddTriggerHandled = { quickAddRequested.value = false },
                onGroupLinkHandled = {
                    pendingGroupId.value = null
                    pendingInviteToken.value = null
                },
                onCheckPlayUpdate = {
                    if (useGitHubUpdates) {
                        githubUpdateController?.checkForUpdate(userInitiated = true)
                    } else {
                        playUpdateController?.checkForUpdate(userInitiated = true)
                    }
                },
                onStartPlayUpdate = {
                    if (useGitHubUpdates) {
                        githubUpdateController?.startAvailableUpdate()
                    } else {
                        playUpdateController?.startAvailableUpdate()
                    }
                },
                onCompletePlayUpdate = {
                    if (useGitHubUpdates) {
                        githubUpdateController?.completeDownloadedUpdate()
                    } else {
                        playUpdateController?.completeDownloadedUpdate()
                    }
                },
                onOpenPlayStore = {
                    if (useGitHubUpdates) {
                        githubUpdateController?.openReleasesPage(this)
                    } else {
                        playUpdateController?.openPlayStoreListing(this)
                    }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingGroupId.value = PanguDeepLink.groupIdFrom(intent.dataString)
        pendingInviteToken.value = PanguDeepLink.inviteTokenFrom(intent.dataString)
        if (intent.getBooleanExtra(com.example.update.UpdateCheckWorker.EXTRA_OPEN_UPDATE_SCREEN, false)) {
            openUpdateScreenRequested.value = true
        }
        if (PanguDeepLink.isQuickAdd(intent.dataString)) {
            quickAddRequested.value = true
        }
    }

    override fun onStart() {
        super.onStart()
        FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
    }

    override fun onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(authStateListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        runCatching { playUpdateController?.onResume() }
        runCatching { githubUpdateController?.onResume() }
    }

    override fun onDestroy() {
        runCatching { playUpdateController?.release() }
        runCatching { githubUpdateController?.release() }
        super.onDestroy()
    }
}
