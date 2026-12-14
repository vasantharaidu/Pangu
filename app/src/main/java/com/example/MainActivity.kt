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

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        playUpdateController?.onUpdateFlowResult(result.resultCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            PanguAppRoot(
                playUpdateState = playUpdateState,
                onCheckPlayUpdate = { playUpdateController?.checkForUpdate(userInitiated = true) },
                onStartPlayUpdate = { playUpdateController?.startAvailableUpdate() },
                onCompletePlayUpdate = { playUpdateController?.completeDownloadedUpdate() },
                onOpenPlayStore = { playUpdateController?.openPlayStoreListing(this) },
                onOpenGitHubRelease = { url -> playUpdateController?.openGitHubRelease(this, url) }
            )
        }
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
