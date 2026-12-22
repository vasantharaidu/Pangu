package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.BuildConfig
import com.example.R
import com.example.util.PanguIntentHelper
import com.example.data.PanguDiagnosticsTracker
import com.example.data.PanguFirestoreProvider
import com.example.ui.components.PanguCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguCreditGreen
import com.example.ui.theme.PanguCreditGreenContainer
import com.example.ui.theme.PanguDeficitCoral
import com.example.ui.theme.PanguDeficitCoralContainer
import com.example.ui.theme.PanguExcessIndigo
import com.example.ui.theme.PanguExcessIndigoContainer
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
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layout = LocalPanguLayout.current
    val dbId = remember(context) { context.getString(R.string.firestore_database_id) }
    var issueDescription by remember { mutableStateOf("") }

    val diagnostics by PanguDiagnosticsTracker.state.collectAsStateWithLifecycle()
    val workInfos by remember(context) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosByTagFlow(OverdueReminderWorker.WORK_TAG_REMINDERS)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val listenersList = diagnostics.listeners.values
        .sortedWith(compareByDescending<com.example.data.ListenerTelemetry> { it.active }.thenBy { it.path })
    val isGlass = layout.isGlassStyle || LocalPanguTheme.current.isGlassTheme

    val diagnosticReport = remember(
        diagnostics, workInfos, issueDescription, dbId, context
    ) {
        buildString {
            appendLine("PANGU DEVELOPER DIAGNOSTICS")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${context.packageName}")
            appendLine("Build type: ${if (BuildConfig.DEBUG) "debug" else "release"}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Firestore database: $dbId")
            appendLine()
            appendLine("ISSUE REPORTED BY USER")
            appendLine(issueDescription.ifBlank { "No issue description provided." })
            appendLine()
            appendLine("RUNTIME SUMMARY")
            appendLine("Active listeners: ${diagnostics.activeListenerCount}")
            appendLine("Pending writes: ${diagnostics.inFlightWrites}")
            appendLine("Listeners with pending writes: ${diagnostics.pendingWriteListenerCount}")
            appendLine("Simulated offline: ${diagnostics.networkSimulatedOffline}")
            appendLine()
            appendLine("FIRESTORE LISTENER LOGS (${listenersList.size})")
            listenersList.forEach { listener ->
                appendLine("[${if (listener.active) "ACTIVE" else "DETACHED"}] ${listener.key} | path=${listener.path} | docs=${listener.documentCount} | cache=${listener.fromCache} | pending=${listener.hasPendingWrites} | updated=${formatDiagTime(listener.lastUpdatedEpochMs)}")
                listener.lastError?.let { appendLine("  ERROR: $it") }
            }
            appendLine()
            appendLine("RECENT WRITE LOGS (${diagnostics.recentWrites.size})")
            diagnostics.recentWrites.forEach { event ->
                appendLine("${formatDiagTime(event.timestampMs)} | ${event.status} | ${event.operation} | ${event.path} | ${event.detail}")
            }
            appendLine()
            appendLine("WORKMANAGER LOGS (${workInfos.size})")
            appendLine("Settlement reminders are evaluated locally for the signed-in member on this device; this queue does not itself send notifications to other group members.")
            workInfos.forEach { info ->
                appendLine("${info.id} | ${info.state} | attempts=${info.runAttemptCount} | tags=${info.tags.joinToString()}")
                info.outputData.getString("failure_type")?.let { appendLine("  FAILURE TYPE: $it") }
                info.outputData.getString("failure_message")?.let { appendLine("  FAILURE: $it") }
            }
        }
    }

    Scaffold(
        containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text("Developer Diagnostics", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "DB: $dbId",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("diagnostics_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Profile")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
        ) {
            // Copyable and shareable issue report with collected app diagnostics.
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Report an Issue", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Describe what happened and which screen/action caused it. Pangu will attach the available app diagnostics and recent runtime logs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = issueDescription,
                            onValueChange = { issueDescription = it },
                            modifier = Modifier.fillMaxWidth().testTag("diagnostics_issue_description"),
                            label = { Text("What went wrong?") },
                            placeholder = { Text("Example: Group list shows permission denied after reopening the app…") },
                            minLines = 3,
                            maxLines = 6
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Pangu diagnostic report", diagnosticReport))
                                    onMessage("Diagnostic report copied. You can paste it into a support message.")
                                },
                                modifier = Modifier.weight(1f).testTag("diagnostics_copy_report_button")
                            ) {
                                Text("Copy report")
                            }
                            Button(
                                onClick = {
                                    val launched = PanguIntentHelper.launchFeedbackEmail(
                                        context = context,
                                        subject = "Pangu feedback — v${BuildConfig.VERSION_NAME}",
                                        body = diagnosticReport
                                    )
                                    if (!launched) {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Pangu diagnostic report", diagnosticReport))
                                        onMessage("No email app found. Report copied — email it to ${PanguIntentHelper.CREATOR_FEEDBACK_EMAIL}.")
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("diagnostics_send_feedback_button")
                            ) {
                                Text("Send feedback")
                            }
                        }
                        Text(
                            "The report includes device/app details, listener errors, recent Firestore write telemetry and WorkManager status. It does not read other apps' or system-wide Logcat logs. Review the report before sending.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Summary KPI Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricPill(
                        label = "Active Listeners",
                        value = diagnostics.activeListenerCount.toString(),
                        accent = PanguCreditGreen,
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricPill(
                        label = "Pending Writes",
                        value = (diagnostics.inFlightWrites + diagnostics.pendingWriteListenerCount).toString(),
                        accent = if (diagnostics.inFlightWrites + diagnostics.pendingWriteListenerCount > 0) PanguWarningAmber else PanguCreditGreen,
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricPill(
                        label = "Work Queue",
                        value = workInfos.size.toString(),
                        accent = PanguExcessIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Offline Cache & Pending Write Controls
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                Text("Firestore Offline Persistence", style = MaterialTheme.typography.titleMedium)
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (diagnostics.networkSimulatedOffline) PanguWarningAmberContainer else PanguCreditGreenContainer
                            ) {
                                Text(
                                    text = if (diagnostics.networkSimulatedOffline) "OFFLINE MODE" else "ONLINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (diagnostics.networkSimulatedOffline) PanguWarningAmber else PanguCreditGreen,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val db = PanguFirestoreProvider.getInstance(context)
                                        try {
                                            if (diagnostics.networkSimulatedOffline) {
                                                db.enableNetwork().await()
                                                PanguDiagnosticsTracker.setNetworkOfflineFlag(false)
                                                onMessage("Firestore network enabled — syncing offline writes")
                                            } else {
                                                db.disableNetwork().await()
                                                PanguDiagnosticsTracker.setNetworkOfflineFlag(true)
                                                onMessage("Firestore network disabled — testing offline cache")
                                            }
                                        } catch (e: Exception) {
                                            onMessage("Network toggle failed: ${e.message}")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diagnostics_toggle_network_button")
                            ) {
                                Text(if (diagnostics.networkSimulatedOffline) "Go Online" else "Test Offline")
                            }

                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val db = PanguFirestoreProvider.getInstance(context)
                                        try {
                                            db.waitForPendingWrites().await()
                                            onMessage("All pending Firestore writes flushed to server")
                                        } catch (e: Exception) {
                                            onMessage("Pending write flush failed: ${e.message}")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diagnostics_flush_writes_button")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Flush Writes")
                            }
                        }
                    }
                }
            }

            // Section 1: Firestore Snapshot Listeners
            item {
                Text(
                    text = "Firestore Snapshot Listeners (${listenersList.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (listenersList.isEmpty()) {
                item {
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No Firestore snapshot listeners registered yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(listenersList, key = { it.key }) { listener ->
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = listener.path,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (listener.active) PanguCreditGreenContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (listener.active) "ACTIVE" else "DETACHED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (listener.active) PanguCreditGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Docs: ${listener.documentCount} • Source: ${if (listener.fromCache) "CACHE" else "SERVER"} • PendingWrites: ${listener.hasPendingWrites} • ${formatDiagTime(listener.lastUpdatedEpochMs)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (listener.hasPendingWrites) PanguWarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (listener.lastError != null) {
                                Text(
                                    text = "Error: ${listener.lastError}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PanguDeficitCoral
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Pending & Recent Offline/Cloud Writes
            item {
                Text(
                    text = "Recent Ledger Writes & Pending Queue (${diagnostics.recentWrites.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (diagnostics.recentWrites.isEmpty()) {
                item {
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No writes recorded in this session yet. Create an expense, settlement, or rollover to trace writes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(diagnostics.recentWrites.take(12), key = { it.id }) { evt ->
                    val (bg, fg) = when (evt.status) {
                        "COMMITTED" -> PanguCreditGreenContainer to PanguCreditGreen
                        "IN_FLIGHT" -> PanguWarningAmberContainer to PanguWarningAmber
                        else -> PanguDeficitCoralContainer to PanguDeficitCoral
                    }
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${evt.operation} • ${evt.path}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                                )
                                Text(
                                    text = formatDiagTime(evt.timestampMs) + if (evt.detail.isNotBlank()) " • ${evt.detail}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                                Text(
                                    text = evt.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: WorkManager Task Queue
            item {
                Text(
                    "This worker runs on this device and checks the signed-in member's own payable and receivable balances. It does not broadcast to other members; use the group reminder button for a group-wide reminder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WorkManager Task Queue (${workInfos.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(
                        onClick = {
                            OverdueReminderWorker.triggerImmediateCheck(context)
                            onMessage("Enqueued immediate OverdueReminderWorker task")
                        },
                        modifier = Modifier.testTag("diagnostics_enqueue_worker_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run Now")
                    }
                }
            }
            if (workInfos.isEmpty()) {
                item {
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "No WorkManager tasks currently queued under tag '${OverdueReminderWorker.WORK_TAG_REMINDERS}'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(workInfos, key = { it.id.toString() }) { info ->
                    val (bg, fg) = when (info.state) {
                        WorkInfo.State.SUCCEEDED -> PanguCreditGreenContainer to PanguCreditGreen
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> PanguExcessIndigoContainer to PanguExcessIndigo
                        WorkInfo.State.FAILED, WorkInfo.State.BLOCKED -> PanguDeficitCoralContainer to PanguDeficitCoral
                        WorkInfo.State.CANCELLED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.BugReport, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = info.id.toString().take(8),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily)
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                                    Text(
                                        text = info.state.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fg,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Attempts: ${info.runAttemptCount} • Tags: ${info.tags.joinToString(", ") { it.substringAfterLast('.') }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun DiagnosticMetricPill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    PanguCard(modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private fun formatDiagTime(epochMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
