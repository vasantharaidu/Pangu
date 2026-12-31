package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkManager
import com.example.BuildConfig
import com.example.data.PanguDiagnosticsTracker
import com.example.data.PanguFirestoreProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import com.example.ui.components.PanguCard
import com.example.ui.components.PanguQuickNavBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguCreditGreen
import com.example.ui.theme.PanguCreditGreenContainer
import com.example.ui.theme.PanguDeficitCoral
import com.example.ui.theme.PanguWarningAmber
import com.example.ui.theme.PanguWarningAmberContainer
import com.example.worker.OverdueReminderWorker
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperDiagnosticsScreen(
    onBack: () -> Unit,
    onHome: () -> Unit = {},
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layout = LocalPanguLayout.current
    val isGlass = layout.isGlassStyle || LocalPanguTheme.current.isGlassTheme
    var showTechnicalDetails by remember { mutableStateOf(false) }

    val diagnostics by PanguDiagnosticsTracker.state.collectAsStateWithLifecycle()
    val workInfos by remember(context) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosByTagFlow(OverdueReminderWorker.WORK_TAG_REMINDERS)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val pendingTotal = diagnostics.inFlightWrites + diagnostics.pendingWriteListenerCount
    val recentErrors = remember(diagnostics) {
        val listenerErrors = diagnostics.listeners.values.mapNotNull { l ->
            l.lastError?.let { "${l.key}: $it" }
        }
        val writeErrors = diagnostics.recentWrites
            .filter { it.status != "COMMITTED" && it.status != "IN_FLIGHT" }
            .map { "${it.operation}: ${it.detail}" }
        (listenerErrors + writeErrors).take(6)
    }

    val compactReport = remember(diagnostics, workInfos, recentErrors) {
        buildString {
            appendLine("Pangu v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Status: ${if (diagnostics.networkSimulatedOffline) "OFFLINE" else "ONLINE"}")
            appendLine("Listeners: ${diagnostics.activeListenerCount} | Pending writes: $pendingTotal | Reminders queued: ${workInfos.size}")
            if (recentErrors.isNotEmpty()) {
                appendLine("Errors:")
                recentErrors.forEach { appendLine("• $it") }
            }
        }
    }

    Scaffold(
        containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                PanguQuickNavBar(
                    breadcrumb = "Diagnostics",
                    onBack = onBack,
                    onHome = onHome,
                    backContentDescription = "Back to Profile",
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
                TopAppBar(
                    windowInsets = WindowInsets(0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surface
                    ),
                    title = { Text("Diagnostics", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {}
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (diagnostics.networkSimulatedOffline) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = if (diagnostics.networkSimulatedOffline) PanguWarningAmber else PanguCreditGreen
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("App Health", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (diagnostics.networkSimulatedOffline) PanguWarningAmberContainer else PanguCreditGreenContainer
                            ) {
                                Text(
                                    text = if (diagnostics.networkSimulatedOffline) "OFFLINE" else "HEALTHY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (diagnostics.networkSimulatedOffline) PanguWarningAmber else PanguCreditGreen,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactStat("Sync", "${diagnostics.activeListenerCount}", Modifier.weight(1f))
                            CompactStat("Pending", "$pendingTotal", Modifier.weight(1f))
                            CompactStat("Errors", "${recentErrors.size}", Modifier.weight(1f))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val db = PanguFirestoreProvider.getInstance(context)
                                        try {
                                            db.waitForPendingWrites().await()
                                            onMessage("All pending writes synced")
                                        } catch (e: Exception) {
                                            onMessage("Sync check failed: ${e.message}")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diagnostics_flush_writes_button")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Now")
                            }
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Pangu status", compactReport))
                                    onMessage("Compact status copied")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diagnostics_copy_report_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Status")
                            }
                        }
                    }
                }
            }

            if (recentErrors.isNotEmpty()) {
                item {
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Recent Issues", style = MaterialTheme.typography.titleSmall, color = PanguDeficitCoral)
                            recentErrors.forEach { err ->
                                Text(
                                    text = "• $err",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Technical Details", style = MaterialTheme.typography.titleSmall)
                            TextButton(
                                onClick = { showTechnicalDetails = !showTechnicalDetails },
                                modifier = Modifier.testTag("diagnostics_expand_details")
                            ) {
                                Text(if (showTechnicalDetails) "Hide" else "Show")
                                Icon(
                                    imageVector = if (showTechnicalDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        AnimatedVisibility(visible = showTechnicalDetails) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Reminder jobs: ${workInfos.size} · Last update: ${
                                        diagnostics.listeners.values.maxOfOrNull { it.lastUpdatedEpochMs }
                                            ?.takeIf { it > 0 }
                                            ?.let { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) }
                                            ?: "—"
                                    }",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val db = PanguFirestoreProvider.getInstance(context)
                                            try {
                                                if (diagnostics.networkSimulatedOffline) {
                                                    db.enableNetwork().await()
                                                    PanguDiagnosticsTracker.setNetworkOfflineFlag(false)
                                                    onMessage("Network restored")
                                                } else {
                                                    db.disableNetwork().await()
                                                    PanguDiagnosticsTracker.setNetworkOfflineFlag(true)
                                                    onMessage("Offline test mode active")
                                                }
                                            } catch (e: Exception) {
                                                onMessage("Toggle failed: ${e.message}")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("diagnostics_toggle_network_button")
                                ) {
                                    Text(if (diagnostics.networkSimulatedOffline) "Go Online" else "Test Offline Mode")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CompactStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
