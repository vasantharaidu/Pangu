package com.example

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.PanguAppRoot
import com.example.update.PanguPlayUpdateController
import com.example.update.PlayUpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private var playUpdateController: PanguPlayUpdateController? = null
    private val fallbackUpdateState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    private val pendingInviteLink = MutableStateFlow<String?>(null)

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        playUpdateController?.onUpdateFlowResult(result.resultCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingInviteLink.value = intent?.dataString
        enableEdgeToEdge()

        playUpdateController = runCatching {
            PanguPlayUpdateController(this, playUpdateLauncher).also {
                it.checkForUpdate(userInitiated = false)
            }
        }.onFailure { err ->
            Log.w("MainActivity", "Play In-App Update controller unavailable: ${err.message}")
        }.getOrNull()

        setContent {
            val stateFlow = playUpdateController?.uiState ?: fallbackUpdateState
            val playUpdateState by stateFlow.collectAsStateWithLifecycle()
            val inviteLink by pendingInviteLink.collectAsStateWithLifecycle()
            PanguAppRoot(
                playUpdateState = playUpdateState,
                pendingInviteLink = inviteLink,
                onInviteHandled = { pendingInviteLink.value = null },
                onCheckPlayUpdate = { playUpdateController?.checkForUpdate(userInitiated = true) },
                onStartPlayUpdate = { playUpdateController?.startAvailableUpdate() },
                onCompletePlayUpdate = { playUpdateController?.completeDownloadedUpdate() },
                onOpenPlayStore = { playUpdateController?.openPlayStoreListing(this) },
                onOpenGitHubRelease = { url -> playUpdateController?.openGitHubRelease(this, url) }
            )
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingInviteLink.value = intent.dataString
    }

    override fun onResume() {
        super.onResume()
        runCatching { playUpdateController?.onResume() }
    }

    override fun onDestroy() {
        runCatching { playUpdateController?.release() }
        super.onDestroy()
    }
}
