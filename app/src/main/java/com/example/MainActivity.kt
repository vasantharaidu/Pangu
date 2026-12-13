package com.example

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.example.ui.PanguAppRoot
import com.example.update.PanguPlayUpdateController

class MainActivity : ComponentActivity() {
    private lateinit var playUpdateController: PanguPlayUpdateController

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::playUpdateController.isInitialized) {
            playUpdateController.onUpdateFlowResult(result.resultCode)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        playUpdateController = PanguPlayUpdateController(this, playUpdateLauncher)
        playUpdateController.checkForUpdate(userInitiated = false)

        setContent {
            val playUpdateState by playUpdateController.uiState.collectAsStateWithLifecycle()
            PanguAppRoot(
                playUpdateState = playUpdateState,
                onCheckPlayUpdate = { playUpdateController.checkForUpdate(userInitiated = true) },
                onStartPlayUpdate = { playUpdateController.startAvailableUpdate() },
                onCompletePlayUpdate = { playUpdateController.completeDownloadedUpdate() },
                onOpenPlayStore = { playUpdateController.openPlayStoreListing(this) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::playUpdateController.isInitialized) {
            playUpdateController.onResume()
        }
    }

    override fun onDestroy() {
        if (::playUpdateController.isInitialized) {
            playUpdateController.release()
        }
        super.onDestroy()
    }
}
