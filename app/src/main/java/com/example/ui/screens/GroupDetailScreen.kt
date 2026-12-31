package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.PanguCsvTemplateImporter
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.GroupMember
import com.example.export.PanguReportExporter
import com.example.data.model.PanguExpense
import com.example.data.model.PanguExpenseChangeRequest
import com.example.data.model.PanguSettlement
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.PairwiseDebt
import com.example.domain.accounting.SettlementEngine
import com.example.domain.accounting.SettlementStatus
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.toArgb
import com.example.export.MonthlyWrapImageGenerator
import com.example.ui.components.AuditLogDiffCard
import com.example.ui.components.ExpenseEditorSheet
import com.example.ui.components.GroupAvatar
import com.example.ui.components.GroupStyleDialog
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.PanguCard
import com.example.ui.components.PanguQuickNavBar
import com.example.ui.components.UserAvatar
import com.example.ui.components.VariableSettlementSheet
import com.example.ui.components.WhatsAppPreviewDialog
import androidx.compose.material.icons.rounded.RestartAlt
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.LiquidGlassPill
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.PanguAnimatedButton
import com.example.ui.theme.PanguAnimatedOutlinedButton
import com.example.ui.theme.PanguAnimatedTonalButton
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.ui.theme.panguCreditBg
import com.example.ui.theme.panguCreditFg
import com.example.ui.theme.panguDeficitBg
import com.example.ui.theme.panguDeficitFg
import com.example.ui.theme.panguExcessBg
import com.example.ui.theme.panguExcessFg
import com.example.ui.theme.panguWarningBg
import com.example.ui.theme.panguWarningFg
import com.example.ui.theme.PanguWhatsAppGreen
import com.example.ui.viewmodel.GroupDetailState
import com.example.util.ImageCompressor
import com.example.util.PanguIntentHelper
import kotlin.math.abs
import java.util.Calendar

private val GROUP_TABS = listOf("Overview", "Activity", "Member", "Chat", "Chart")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    detail: GroupDetailState,
    currentUserId: String,
    isAppOwnerAccount: Boolean = false,
    onBack: () -> Unit,
    onHome: () -> Unit = {},
    onSelectCycle: (String) -> Unit,
    onTriggerAutoRollover: (GroupDetailState) -> Unit,
    onManualCloseMonth: (GroupDetailState) -> Unit,
    onCreateExpense: (title: String, category: String, amountPaise: Long, paidBy: String, splitType: String, splits: Map<String, Long>, notes: String, expenseDateMillis: Long) -> Unit,
    onCorrectExpense: (expenseId: String, title: String, category: String, amountPaise: Long, paidBy: String, splitType: String, splits: Map<String, Long>, notes: String, reason: String) -> Unit,
    onDeleteExpense: (expenseId: String, reason: String) -> Unit,
    onApproveExpenseChangeRequest: (requestId: String, reviewNote: String) -> Unit = { _, _ -> },
    onRejectExpenseChangeRequest: (requestId: String, reviewNote: String) -> Unit = { _, _ -> },
    onCancelExpenseChangeRequest: (requestId: String) -> Unit = {},
    onInitiateSettlement: (fromId: String, toId: String, expectedPaise: Long, actualPaise: Long, method: String, upiId: String, txnId: String, note: String) -> Unit,
    onConfirmSettlement: (settlementId: String) -> Unit,
    onCorrectSettlement: (settlementId: String, newPaidPaise: Long, reason: String) -> Unit,
    onCancelSettlement: (settlementId: String, reason: String) -> Unit,
    onAddMember: (name: String, phone: String, email: String, upiId: String) -> Unit,
    onUpdateMember: (memberId: String, name: String, phone: String, email: String, upiId: String) -> Unit,
    onRemoveMember: (memberId: String, reason: String) -> Unit,
    onRestoreMember: (memberId: String) -> Unit = {},
    onDeleteGroup: () -> Unit,
    onSendMessage: (body: String) -> Unit,
    onSendSettlementReminder: () -> Unit,
    onCreateInvite: () -> Unit,
    onSyncGroup: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefreshGroup: () -> Unit = onSyncGroup,
    onReconcileOrphanedLateExpense: (expenseId: String, title: String) -> Unit = { _, _ -> },
    groupThemeOverride: PanguColorTheme? = null,
    groupLayoutOverride: PanguLayoutPreset? = null,
    onUpdateGroupStyle: (PanguColorTheme?, PanguLayoutPreset?) -> Unit = { _, _ -> },
    onUpdateGroupCurrency: (String) -> Unit = {},
    onUpdateGroupPhoto: (String) -> Unit = {},
    currentUserPhotoDataUrl: String? = null,
    onSyncMemberPhoto: (groupId: String, photoDataUrl: String) -> Unit = { _, _ -> },
    seasonalConfig: com.example.ui.theme.SeasonalAdminConfig = com.example.ui.theme.SeasonalAdminConfig(),
    onRequestRevertCloseMonth: (targetCycleId: String, reason: String, directOwnerRevert: Boolean) -> Unit = { _, _, _ -> },
    onApproveRevertCloseMonth: () -> Unit = {},
    onCancelOrRejectRevertCloseMonth: (isReject: Boolean) -> Unit = {},
    onReconcileBalances: (silent: Boolean) -> Unit = {},
    onReconcileCarryForwardAndBalances: () -> Unit = {},
    onOwnerArchiveAndStartFresh: (reason: String) -> Unit = {},
    onOwnerResetGroupFresh: (reason: String) -> Unit = {},
    csvImportProgress: Pair<Int, Int>? = null,
    onImportCsvIntoGroup: (csvText: String) -> Unit = {},
    onImportCsvAsNewGroup: (csvText: String) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showGroupStyleDialog by remember { mutableStateOf(false) }
    var showMonthlyWrapDialog by remember { mutableStateOf(false) }
    var pendingGroupCropBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val dismissGroupCrop: () -> Unit = {
        val old = pendingGroupCropBitmap
        pendingGroupCropBitmap = null
        if (old != null && !old.isRecycled) old.recycle()
    }
    pendingGroupCropBitmap?.let { cropBitmap ->
        ImageCropDialog(
            bitmap = cropBitmap,
            title = "Crop Group Photo",
            isCircle = false,
            onDismiss = dismissGroupCrop,
            onCropped = { dataUrl ->
                dismissGroupCrop()
                onUpdateGroupPhoto(dataUrl)
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    val groupCurrency = detail.group.currency.ifBlank { "INR" }
    val currentUserGroupPhoto = remember(detail.group.members, currentUserId) {
        detail.group.parsedMembers().firstOrNull { it.uid == currentUserId }?.photoDataUrl.orEmpty()
    }
    LaunchedEffect(detail.group.id, currentUserPhotoDataUrl, currentUserGroupPhoto) {
        val profilePhoto = currentUserPhotoDataUrl.orEmpty().trim()
        if (profilePhoto.isNotEmpty() && profilePhoto != currentUserGroupPhoto.trim()) {
            onSyncMemberPhoto(detail.group.id, profilePhoto)
        }
    }

    val groupPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = ImageCompressor.decodeUriForCrop(context, uri)
                res.onSuccess { bmp ->
                    val old = pendingGroupCropBitmap
                    pendingGroupCropBitmap = bmp
                    if (old != null && old !== bmp && !old.isRecycled) old.recycle()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Could not load group photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    if (showGroupStyleDialog) {
        GroupStyleDialog(
            groupName = detail.group.name,
            currentCurrency = groupCurrency,
            currentThemeOverride = groupThemeOverride,
            currentLayoutOverride = groupLayoutOverride,
            onDismiss = { showGroupStyleDialog = false },
            onApply = { theme, layoutPreset, selectedCurrency ->
                showGroupStyleDialog = false
                onUpdateGroupStyle(theme, layoutPreset)
                if (!selectedCurrency.equals(groupCurrency, ignoreCase = true)) {
                    onUpdateGroupCurrency(selectedCurrency)
                }
            }
        )
    }
    if (showMonthlyWrapDialog) {
        val currentMemberIdForWrap = remember(detail.group.members, currentUserId) {
            detail.group.parsedMembers().firstOrNull { it.active && it.uid == currentUserId }?.memberId ?: currentUserId
        }
        val myNetForWrap = detail.cycleSummary.closingBalancesPaise[currentMemberIdForWrap] ?: 0L
        com.example.ui.components.MonthlyWrapDialog(
            groupName = detail.group.name,
            currencyCode = groupCurrency,
            cycleId = detail.viewingCycleId,
            expenses = detail.cycleExpenses,
            members = detail.group.parsedMembers(),
            currentUserNetPaise = myNetForWrap,
            cycleSummary = detail.cycleSummary,
            cycleAdjustments = detail.cycleAdjustments,
            allAdjustments = detail.adjustments,
            storedMemberBalances = detail.group.parsedMemberBalances(),
            isActiveCycle = detail.viewingCycleId == detail.group.activeCycleId,
            simplifiedDebts = detail.simplifiedDebts,
            onDismiss = { showMonthlyWrapDialog = false }
        )
    }

    // Automatic month-end rollover when opening a group in a new calendar month
    LaunchedEffect(detail.group.id, detail.group.activeCycleId, detail.autoRolloverPending) {
        if (detail.autoRolloverPending) {
            onTriggerAutoRollover(detail)
        }
    }

    // Self-heal stored summary balances or carry-forward drift if historical mutations fell out of sync
    LaunchedEffect(
        detail.group.id,
        detail.group.activeCycleId,
        detail.hasCarryForwardDrift,
        detail.hasBalanceMismatch,
        detail.orphanedLateAdjustments.size
    ) {
        if ((detail.hasCarryForwardDrift || detail.hasBalanceMismatch) && detail.orphanedLateAdjustments.isEmpty()) {
            onReconcileBalances(true)
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showAddExpenseSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<PanguExpense?>(null) }
    var deletingExpense by remember { mutableStateOf<PanguExpense?>(null) }
    var rejectingChangeRequest by remember { mutableStateOf<PanguExpenseChangeRequest?>(null) }
    var settlingDebt by remember { mutableStateOf<PairwiseDebt?>(null) }
    var editingSettlement by remember { mutableStateOf<PanguSettlement?>(null) }
    var whatsAppNudgeTarget by remember { mutableStateOf<PairwiseDebt?>(null) }
    var showCloseMonthDialog by remember { mutableStateOf(false) }
    var showRevertCloseMonthDialog by remember { mutableStateOf(false) }
    var showOwnerArchiveFreshDialog by remember { mutableStateOf(false) }
    var showOwnerResetFreshDialog by remember { mutableStateOf(false) }
    var pendingBackupCsvText by remember { mutableStateOf<String?>(null) }
    var backupExportedForDialog by remember { mutableStateOf(false) }
    var pendingImportCsvText by remember { mutableStateOf<String?>(null) }
    var pendingImportParsed by remember { mutableStateOf<PanguCsvTemplateImporter.ParsedImport?>(null) }
    var pendingImportError by remember { mutableStateOf<String?>(null) }
    val saveBackupCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingBackupCsvText
        pendingBackupCsvText = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write("\uFEFF".toByteArray(Charsets.UTF_8))
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                backupExportedForDialog = true
                Toast.makeText(context, "Backup CSV exported! You can edit and re-import it anytime.", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not save backup CSV.", Toast.LENGTH_LONG).show()
            }
        }
    }
    val openCorrectedCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.onSuccess { text ->
                if (text.isNullOrBlank()) {
                    Toast.makeText(context, "Selected CSV file is empty.", Toast.LENGTH_SHORT).show()
                } else {
                    val res = PanguCsvTemplateImporter.parseAndValidate(
                        csvText = text,
                        fallbackGroupName = detail.group.name,
                        allowMissingContacts = true,
                        allowMultiCycle = true
                    )
                    res.onSuccess { parsed ->
                        pendingImportCsvText = text
                        pendingImportParsed = parsed
                        pendingImportError = null
                    }.onFailure { err ->
                        pendingImportCsvText = null
                        pendingImportParsed = null
                        pendingImportError = err.message ?: "Invalid CSV file."
                    }
                }
            }.onFailure {
                Toast.makeText(context, "Could not read CSV file.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val distinctExpenseCycles = remember(detail.expenses) {
        detail.expenses.filter { !it.deleted }.map { it.cycleId }.distinct().sorted()
    }
    fun launchBackupExport(cycleFilter: String?) {
        val activeMembersList = detail.group.parsedMembers()
        val csvText = PanguCsvTemplateImporter.buildReimportableCsv(
            groupName = detail.group.name,
            currency = groupCurrency,
            cycleFilter = cycleFilter,
            members = activeMembersList,
            expenses = detail.expenses,
            settlements = detail.settlements
        )
        pendingBackupCsvText = csvText
        saveBackupCsvLauncher.launch(PanguCsvTemplateImporter.backupFileName(detail.group.name, cycleFilter))
    }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var removingMember by remember { mutableStateOf<GroupMember?>(null) }
    val groupFestivalTheme = remember(groupCurrency, seasonalConfig) {
        com.example.ui.theme.GlobalFestivalEngine.resolveForCurrency(
            currencyCode = groupCurrency,
            date = java.util.Date(),
            config = seasonalConfig
        )
    }
    var editingMember by remember { mutableStateOf<GroupMember?>(null) }
    var showDeleteGroupDialog by remember { mutableStateOf(false) }

    val members = remember(detail.group.members) { detail.group.parsedMembers() }
    val activeMembers = remember(members) { members.filter { it.active } }
    val currentMemberId = activeMembers.firstOrNull { it.uid == currentUserId }?.memberId ?: currentUserId
    val membersById = remember(members) { members.associateBy { it.memberId } }
    val isViewingActiveCycle = detail.viewingCycleId == detail.group.activeCycleId
    val defaultExpenseDateMillis = remember(detail.viewingCycleId, isViewingActiveCycle) {
        if (isViewingActiveCycle) {
            System.currentTimeMillis()
        } else {
            val parts = detail.viewingCycleId.split("-")
            val year = parts.getOrNull(0)?.toIntOrNull()
            val month = parts.getOrNull(1)?.toIntOrNull()
            if (year != null && month != null && month in 1..12) {
                Calendar.getInstance().apply {
                    set(year, month - 1, 1, 12, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            } else System.currentTimeMillis()
        }
    }
    val isGlass = LocalPanguLayout.current.isGlassStyle || LocalPanguTheme.current.isGlassTheme

    Scaffold(
        containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                PanguQuickNavBar(
                    breadcrumb = "Groups › ${detail.group.name}",
                    onBack = onBack,
                    onHome = onHome,
                    backContentDescription = "Back to groups",
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
                TopAppBar(
                    windowInsets = WindowInsets(0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surface
                    ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GroupAvatar(
                            photoDataUrl = detail.group.photoDataUrl,
                            groupName = detail.group.name,
                            size = 38.dp,
                            shape = RoundedCornerShape(12.dp),
                            showCameraBadge = true,
                            onClick = {
                                groupPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            testTag = "group_header_avatar"
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = detail.group.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            if (isGlass) {
                                LiquidGlassPill(
                                    modifier = Modifier.padding(top = 2.dp),
                                    accentColor = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = "${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)} • ${detail.viewingCycleId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                Text(
                                    text = "${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)} (${detail.viewingCycleId})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showMonthlyWrapDialog = true },
                        modifier = Modifier.testTag("group_topbar_wrap_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Monthly Wrap summary")
                    }
                    IconButton(
                        onClick = { showGroupStyleDialog = true },
                        modifier = Modifier.testTag("group_topbar_style_button")
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Group currency, theme and layout style")
                    }
                    IconButton(
                        onClick = onSyncGroup,
                        modifier = Modifier.testTag("group_topbar_sync_button")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = "Sync balances from server")
                    }
                    IconButton(
                        onClick = onCreateInvite,
                        modifier = Modifier.testTag("group_topbar_invite_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Invite to group")
                    }
                    val isSoloCreatorGroup = detail.group.createdBy == currentUserId &&
                        detail.group.memberUids.size == 1 &&
                        currentUserId in detail.group.memberUids
                    if (isSoloCreatorGroup || (activeMembers.size == 1 && activeMembers.single().uid == currentUserId)) {
                        IconButton(onClick = { showDeleteGroupDialog = true }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete group")
                        }
                    }
                },
                navigationIcon = {}
            )
            }
        },
        bottomBar = {
            val isOnAuditTab = selectedTabIndex == 1
            val auditCount = detail.auditLogs.size
            Surface(
                color = if (isGlass) MaterialTheme.colorScheme.surface.copy(alpha = 0.88f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { selectedTabIndex = 1 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .weight(1f)
                            .testTag("group_bottom_audit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = "Activity Audit",
                            tint = if (isOnAuditTab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (auditCount > 0) "Activity Audit ($auditCount)" else "Activity Audit",
                            fontWeight = if (isOnAuditTab) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isOnAuditTab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                    if (isOnAuditTab) {
                        TextButton(
                            onClick = { selectedTabIndex = 0 },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("group_bottom_overview_button")
                        ) {
                            Text("Overview", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedTabIndex == 0) {
                FloatingActionButton(
                    onClick = { showAddExpenseSheet = true },
                    modifier = Modifier.testTag("add_expense_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add expense")
                }
            } else if (selectedTabIndex == 2) {
                FloatingActionButton(
                    onClick = { showAddMemberDialog = true },
                    modifier = Modifier.testTag("add_member_fab")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add member")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 5-Tab Group Details Strip: Overview, Activity, Member, Chat, Chart
            if (isGlass) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 3.dp,
                    contentPadding = 4.dp
                ) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = Color.Transparent,
                        edgePadding = 8.dp,
                        divider = {}
                    ) {
                        GROUP_TABS.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTabIndex == idx,
                                onClick = { selectedTabIndex = idx },
                                text = { Text(title, fontWeight = if (selectedTabIndex == idx) FontWeight.Bold else FontWeight.Medium) },
                                modifier = Modifier.testTag("group_tab_${title.lowercase()}")
                            )
                        }
                    }
                }
            } else {
                ScrollableTabRow(
                    selectedTabIndex = selectedTabIndex,
                    edgePadding = 12.dp
                ) {
                    GROUP_TABS.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            text = { Text(title, fontWeight = if (selectedTabIndex == idx) FontWeight.Bold else FontWeight.Medium) },
                            modifier = Modifier.testTag("group_tab_${title.lowercase()}")
                        )
                    }
                }
            }

            // Cycle switcher row
            if (detail.availableCycles.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(detail.availableCycles) { cycle ->
                        val isActive = cycle == detail.group.activeCycleId
                        val isSelected = cycle == detail.viewingCycleId
                        val cycleLabel = MonthlyRolloverManager.formatCycleLabel(cycle) +
                            if (isActive) " • Active" else " • Closed"
                        if (isGlass) {
                            LiquidGlassSurface(
                                modifier = Modifier.testTag("cycle_chip_$cycle"),
                                shape = RoundedCornerShape(50),
                                tintColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (LocalPanguTheme.current.isDark) 0.34f else 0.20f
                                ) else null,
                                elevation = if (isSelected) 5.dp else 2.dp,
                                onClick = { onSelectCycle(cycle) },
                                contentPadding = 0.dp
                            ) {
                                Text(
                                    text = cycleLabel,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        } else {
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectCycle(cycle) },
                                label = { Text(cycleLabel.replace(" • ", " ")) }
                            )
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefreshGroup,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("group_pull_to_refresh")
            ) {
                when (selectedTabIndex) {
                    0 -> GroupOverviewTab(
                        detail = detail,
                        currentUserId = currentUserId,
                        isAppOwnerAccount = isAppOwnerAccount,
                        currentUserPhotoDataUrl = currentUserPhotoDataUrl,
                        groupFestivalTheme = groupFestivalTheme,
                        membersById = membersById,
                        isViewingActiveCycle = isViewingActiveCycle,
                        onSettleDebt = { settlingDebt = it },
                        onWhatsAppNudge = { whatsAppNudgeTarget = it },
                        onConfirmSettlement = onConfirmSettlement,
                        onEditSettlement = { editingSettlement = it },
                        onCancelSettlement = { onCancelSettlement(it, "Cancelled from Group Overview") },
                        onOpenCloseMonth = { showCloseMonthDialog = true },
                        onOpenRevertCloseMonth = { showRevertCloseMonthDialog = true },
                        onApproveRevertCloseMonth = onApproveRevertCloseMonth,
                        onCancelOrRejectRevertCloseMonth = onCancelOrRejectRevertCloseMonth,
                        onEditExpense = { editingExpense = it },
                        onDeleteExpense = { deletingExpense = it },
                        onApproveExpenseChangeRequest = { reqId -> onApproveExpenseChangeRequest(reqId, "") },
                        onOpenRejectExpenseChangeRequest = { rejectingChangeRequest = it },
                        onCancelExpenseChangeRequest = onCancelExpenseChangeRequest,
                        onSendSettlementReminder = onSendSettlementReminder,
                        onReconcileOrphanedLateExpense = onReconcileOrphanedLateExpense,
                        onReconcileBalances = { onReconcileBalances(false) },
                        onReconcileCarryForwardAndBalances = onReconcileCarryForwardAndBalances,
                        onOpenOwnerArchiveFresh = {
                            backupExportedForDialog = false
                            showOwnerArchiveFreshDialog = true
                        },
                        onOpenOwnerResetFresh = {
                            backupExportedForDialog = false
                            showOwnerResetFreshDialog = true
                        },
                        csvImportProgress = csvImportProgress,
                        onExportBackupCsv = {
                            launchBackupExport(if (isViewingActiveCycle) detail.viewingCycleId else null)
                        },
                        onImportCorrectedCsv = {
                            openCorrectedCsvLauncher.launch(
                                arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain")
                            )
                        }
                    )
                    1 -> GroupActivityTab(detail = detail)
                    2 -> GroupMembersTab(
                        detail = detail,
                        currentUserId = currentUserId,
                        currentUserPhotoDataUrl = currentUserPhotoDataUrl,
                        members = members,
                        membersById = membersById,
                        onSettleDebt = { settlingDebt = it },
                        onWhatsAppNudge = { whatsAppNudgeTarget = it },
                        onAddMemberClick = { showAddMemberDialog = true },
                        onEditMemberClick = { editingMember = it },
                        onRemoveMemberClick = { removingMember = it },
                        onRestoreMemberClick = { onRestoreMember(it.memberId) },
                        onCreateInvite = onCreateInvite
                    )
                    3 -> GroupChatTab(
                        detail = detail,
                        currentUserId = currentUserId,
                        currentUserPhotoDataUrl = currentUserPhotoDataUrl,
                        membersById = membersById,
                        onSendMessage = onSendMessage
                    )
                    4 -> GroupChartTab(detail = detail)
                }
            }
        }
    }

    if (showDeleteGroupDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteGroupDialog = false },
            title = { Text("Delete group?") },
            text = {
                val isSoloCreator = detail.group.createdBy == currentUserId &&
                    detail.group.memberUids.size == 1 &&
                    currentUserId in detail.group.memberUids
                Text(
                    if (isSoloCreator) {
                        "No other signed-in users have joined this group yet. Deleting will archive it and hide it from your group list."
                    } else {
                        "This is allowed only when one active member remains and all balances and pending settlements are cleared. The group will be archived; historical expenses and reports will be retained."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteGroupDialog = false
                    onDeleteGroup()
                }) { Text("Delete Group") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGroupDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Add Expense Sheet
    val historyCategoryByTitle = remember(detail.expenses) {
        buildMap {
            detail.expenses.forEach { exp ->
                val key = exp.title.trim().lowercase()
                if (key.length >= 2 && exp.category.isNotBlank()) {
                    put(key, exp.category)
                }
            }
        }
    }
    if (showAddExpenseSheet) {
        ExpenseEditorSheet(
            members = activeMembers,
            existingExpense = null,
            defaultPaidByMemberId = currentMemberId,
            initialExpenseDateMillis = defaultExpenseDateMillis,
            historyCategoryByTitle = historyCategoryByTitle,
            closedCycles = detail.group.closedCycles.toSet(),
            activeCycleId = detail.group.activeCycleId,
            onDismiss = { showAddExpenseSheet = false },
            onSave = { title, cat, paise, paidBy, splitType, splits, notes, _, expenseDateMillis ->
                onCreateExpense(title, cat, paise, paidBy, splitType, splits, notes, expenseDateMillis)
                showAddExpenseSheet = false
            }
        )
    }

    // All-Member Expense Correction Sheet
    val targetEditExpense = editingExpense
    if (targetEditExpense != null) {
        val requiresPeerApproval = detail.group.memberUids.size > 1
        ExpenseEditorSheet(
            members = members,
            existingExpense = targetEditExpense,
            defaultPaidByMemberId = targetEditExpense.paidByMemberId,
            requiresPeerApproval = requiresPeerApproval,
            historyCategoryByTitle = historyCategoryByTitle,
            closedCycles = detail.group.closedCycles.toSet(),
            activeCycleId = detail.group.activeCycleId,
            onDismiss = { editingExpense = null },
            onSave = { title, cat, paise, paidBy, splitType, splits, notes, reason, _ ->
                onCorrectExpense(targetEditExpense.id, title, cat, paise, paidBy, splitType, splits, notes, reason)
                editingExpense = null
            }
        )
    }

    // Delete Expense Confirmation with Reason
    val targetDeleteExpense = deletingExpense
    if (targetDeleteExpense != null) {
        var deleteReason by remember { mutableStateOf("") }
        val requiresPeerApproval = detail.group.memberUids.size > 1
        AlertDialog(
            onDismissRequest = { deletingExpense = null },
            title = { Text(if (requiresPeerApproval) "Request Expense Removal" else "Remove Expense (Audited)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (requiresPeerApproval) {
                            "Requesting removal of \"${targetDeleteExpense.title}\" (${com.example.domain.accounting.PanguCurrency.format(targetDeleteExpense.amountPaise, groupCurrency)}) will NOT alter balances yet. It applies only after another member (original payer, group admin, or any other active member apart from you) confirms."
                        } else {
                            "Removing \"${targetDeleteExpense.title}\" (${com.example.domain.accounting.PanguCurrency.format(targetDeleteExpense.amountPaise, groupCurrency)}) updates balances atomically and logs a Before → After entry."
                        }
                    )
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Reason") },
                        placeholder = { Text("e.g., Duplicate entry") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpense(targetDeleteExpense.id, deleteReason.ifBlank { "Removed by member" })
                        deletingExpense = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (requiresPeerApproval) "Request Removal" else "Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExpense = null }) { Text("Cancel") }
            }
        )
    }

    val targetRejectRequest = rejectingChangeRequest
    if (targetRejectRequest != null) {
        var rejectNote by remember(targetRejectRequest.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingChangeRequest = null },
            title = { Text("Reject Expense Change?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Rejecting ${targetRejectRequest.requestedByName}'s ${targetRejectRequest.changeType.lowercase()} request for \"${targetRejectRequest.beforeTitle}\" keeps the original expense and all group balances unchanged."
                    )
                    OutlinedTextField(
                        value = rejectNote,
                        onValueChange = { rejectNote = it },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("e.g., Amount matches paper bill") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reject_expense_change_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectExpenseChangeRequest(targetRejectRequest.id, rejectNote.trim())
                        rejectingChangeRequest = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_reject_expense_change_button")
                ) {
                    Text("Reject Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingChangeRequest = null }) { Text("Cancel") }
            }
        )
    }

    // Variable UPI Settlement Bottom Sheet
    val activeDebt = settlingDebt
    if (activeDebt != null) {
        val fromMember = membersById[activeDebt.fromMemberId]
            ?: GroupMember(activeDebt.fromMemberId, activeDebt.fromMemberId)
        val toMember = membersById[activeDebt.toMemberId]
            ?: GroupMember(activeDebt.toMemberId, activeDebt.toMemberId)

        VariableSettlementSheet(
            groupName = detail.group.name,
            fromMember = fromMember,
            toMember = toMember,
            expectedAmountPaise = activeDebt.amountPaise,
            onDismiss = { settlingDebt = null },
            onRecordPending = { actualPaid, method, upiId, txnId, note, _ ->
                onInitiateSettlement(
                    activeDebt.fromMemberId,
                    activeDebt.toMemberId,
                    activeDebt.amountPaise,
                    actualPaid,
                    method,
                    upiId,
                    txnId,
                    note
                )
                settlingDebt = null
            }
        )
    }

    // All-Member Settlement Correction Dialog
    val targetEditSettlement = editingSettlement
    if (targetEditSettlement != null) {
        var newAmtInput by remember(targetEditSettlement.id) {
            mutableStateOf(PaiseFormatter.toEditableRupees(targetEditSettlement.actualPaidPaise))
        }
        var editReason by remember { mutableStateOf("") }
        val parsedNewPaise = PaiseFormatter.parseRupeesToPaise(newAmtInput)

        AlertDialog(
            onDismissRequest = { editingSettlement = null },
            title = { Text("Correct Settlement Amount") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newAmtInput,
                        onValueChange = { newAmtInput = it },
                        label = { Text("Corrected Actual Paid (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editReason,
                        onValueChange = { editReason = it },
                        label = { Text("Correction Reason (Required)") },
                        placeholder = { Text("e.g., Adjusted per UPI screenshot") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paise = parsedNewPaise ?: return@Button
                        onCorrectSettlement(targetEditSettlement.id, paise, editReason)
                        editingSettlement = null
                    },
                    enabled = parsedNewPaise != null && parsedNewPaise > 0L && editReason.isNotBlank()
                ) {
                    Text("Save Correction")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSettlement = null }) { Text("Cancel") }
            }
        )
    }

    // WhatsApp Nudge Pre-Send Preview Dialog
    val nudgeDebt = whatsAppNudgeTarget
    if (nudgeDebt != null) {
        val debtor = membersById[nudgeDebt.fromMemberId]
            ?: GroupMember(nudgeDebt.fromMemberId, nudgeDebt.fromMemberId)
        val receiver = membersById[nudgeDebt.toMemberId]
            ?: GroupMember(nudgeDebt.toMemberId, nudgeDebt.toMemberId)
        val breakdown = detail.cycleSummary.breakdowns[debtor.memberId]
        val carriedForward = breakdown?.openingPaise ?: 0L
        val currentMonthDelta = (breakdown?.closingPaise ?: 0L) - carriedForward

        WhatsAppPreviewDialog(
            groupName = detail.group.name,
            cycleId = detail.viewingCycleId,
            debtorName = debtor.name,
            debtorRawPhone = debtor.phone,
            receiverName = receiver.name,
            carriedForwardPaise = carriedForward,
            currentMonthDeltaPaise = currentMonthDelta,
            netPayablePaise = nudgeDebt.amountPaise,
            receiverUpiId = receiver.upiId,
            onDismiss = { whatsAppNudgeTarget = null }
        )
    }

    // Manual Close Month & Carry Forward Dialog
    if (showCloseMonthDialog) {
        val memberNames = detail.group.memberNamesMap()
        val previewText = MonthlyRolloverManager.buildCarryForwardSummaryBody(detail.cycleSummary, memberNames)
        val pendingCount = detail.cycleSettlements.count { it.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION }
        val calendarCycleId = remember { MonthlyRolloverManager.currentCycleId() }
        val isEarlyClose = MonthlyRolloverManager.compareCycles(detail.group.activeCycleId, calendarCycleId) >= 0
        AlertDialog(
            onDismissRequest = { showCloseMonthDialog = false },
            title = { Text("Close Month & Carry Forward") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Atomically closes ${MonthlyRolloverManager.formatCycleLabel(detail.group.activeCycleId)} and writes non-zero closing balances as opening balances in ${MonthlyRolloverManager.formatCycleLabel(detail.cycleSummary.nextCycleId)}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (isEarlyClose) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = panguWarningBg(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Early Close Notice: ${MonthlyRolloverManager.formatCycleLabel(detail.group.activeCycleId)} has not ended on the calendar yet. Any new expenses dated this month will carry into ${MonthlyRolloverManager.formatCycleLabel(detail.cycleSummary.nextCycleId)} as Late Entries. If closed accidentally, use Revert Close Month (2-member confirmation) before adding new entries.",
                                style = MaterialTheme.typography.bodySmall,
                                color = panguWarningFg(),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (pendingCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = panguWarningBg(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "$pendingCount pending settlement(s) (${com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.totalPendingSettlementsPaise, groupCurrency)}) are excluded from the closing carry-forward. Confirm or cancel them before closing, or re-record them after rollover.",
                                style = MaterialTheme.typography.bodySmall,
                                color = panguWarningFg(),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onManualCloseMonth(detail)
                        showCloseMonthDialog = false
                    },
                    modifier = Modifier.testTag("confirm_close_month_button")
                ) {
                    Text("Close & Roll Forward")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseMonthDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Two-Person & Owner Revert Close Month Request Dialog
    val latestClosedCycleForRevert = detail.group.closedCycles.lastOrNull()
    if (showRevertCloseMonthDialog && latestClosedCycleForRevert != null) {
        var revertReason by remember(latestClosedCycleForRevert) { mutableStateOf("") }
        val targetLabel = MonthlyRolloverManager.formatCycleLabel(latestClosedCycleForRevert)
        val activeLabel = MonthlyRolloverManager.formatCycleLabel(detail.group.activeCycleId)
        val isOwner = detail.group.createdBy == currentUserId
        val activeCounts = remember(detail.expenses, detail.settlements, detail.adjustments, detail.group.activeCycleId) {
            MonthlyRolloverManager.countActiveCycleEntries(
                cycleId = detail.group.activeCycleId,
                expenses = detail.expenses.map { it.toLedgerEntry() },
                settlements = detail.settlements.map { it.toLedgerEntry() },
                adjustments = detail.adjustments.map { it.toLedgerEntry() }
            )
        }
        val activeLinkedMembersCount = remember(detail.group.members) {
            detail.group.parsedMembers().count { it.active && it.uid.isNotBlank() }
        }
        AlertDialog(
            onDismissRequest = { showRevertCloseMonthDialog = false },
            title = { Text("Revert Close Month: $targetLabel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = buildString {
                            append("Reopens $targetLabel cleanly so balances revert strictly to $targetLabel.")
                            if (activeCounts.totalCount > 0) {
                                append(" ${activeCounts.totalCount} entry/reversal item(s) in $activeLabel will move back into $targetLabel automatically (and same-cycle reversals will fold cleanly).")
                            }
                            if (isOwner) {
                                append(" As group owner, you can revert right away or send a confirmation request for another active member.")
                            } else {
                                append(" Approval from the group owner or another active member completes the revert.")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = revertReason,
                        onValueChange = { if (it.length <= 300) revertReason = it },
                        label = { Text("Reason for reverting (required)") },
                        placeholder = { Text("e.g. Closed accidentally before adding electricity bill") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revert_close_month_reason_input")
                    )
                }
            },
            confirmButton = {
                PanguAnimatedButton(
                    onClick = {
                        onRequestRevertCloseMonth(
                            latestClosedCycleForRevert,
                            revertReason.trim(),
                            isOwner || activeLinkedMembersCount <= 1
                        )
                        showRevertCloseMonthDialog = false
                    },
                    enabled = revertReason.trim().isNotEmpty(),
                    modifier = Modifier.testTag("submit_revert_close_month_button")
                ) {
                    Text(
                        if (isOwner) "Revert Now (Owner)"
                        else if (activeLinkedMembersCount <= 1) "Revert Now"
                        else "Send Request"
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isOwner && activeLinkedMembersCount >= 2) {
                        TextButton(
                            onClick = {
                                onRequestRevertCloseMonth(
                                    latestClosedCycleForRevert,
                                    revertReason.trim(),
                                    false
                                )
                                showRevertCloseMonthDialog = false
                            },
                            enabled = revertReason.trim().isNotEmpty()
                        ) {
                            Text("Request Member")
                        }
                    }
                    TextButton(onClick = { showRevertCloseMonthDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    // Owner Mode (a): Archive Old Group & Create Fresh Copy at ₹0.00
    if (showOwnerArchiveFreshDialog) {
        var archiveReason by remember { mutableStateOf("Restarting clean ledger cycle") }
        var exportAllCycles by remember { mutableStateOf(false) }
        val activeExportCount = remember(detail.expenses, detail.viewingCycleId, exportAllCycles) {
            detail.expenses.count { !it.deleted && (exportAllCycles || it.cycleId == detail.viewingCycleId) }
        }
        AlertDialog(
            onDismissRequest = { showOwnerArchiveFreshDialog = false },
            title = { Text("Archive & Start Fresh Copy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Archives \"${detail.group.name}\" (preserving historical expenses, wrap & audit logs read-only) and opens a fresh group copy with the same active members & currency at ₹0.00.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (backupExportedForDialog) panguCreditBg() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (backupExportedForDialog) {
                                    "✓ Backup CSV exported — edit in Excel/Sheets & re-import anytime."
                                } else {
                                    "Optional backup before archiving (re-importable CSV):"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (backupExportedForDialog) panguCreditFg() else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (distinctExpenseCycles.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !exportAllCycles,
                                        onClick = { exportAllCycles = false },
                                        label = { Text(MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)) }
                                    )
                                    FilterChip(
                                        selected = exportAllCycles,
                                        onClick = { exportAllCycles = true },
                                        label = { Text("All Months") }
                                    )
                                }
                            }
                            PanguAnimatedOutlinedButton(
                                onClick = {
                                    launchBackupExport(if (exportAllCycles) null else detail.viewingCycleId)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_backup_before_archive_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export Backup CSV ($activeExportCount txns)")
                            }
                        }
                    }
                    OutlinedTextField(
                        value = archiveReason,
                        onValueChange = { if (it.length <= 240) archiveReason = it },
                        label = { Text("Archive reason (required)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                PanguAnimatedButton(
                    onClick = {
                        onOwnerArchiveAndStartFresh(archiveReason.trim())
                        showOwnerArchiveFreshDialog = false
                    },
                    enabled = archiveReason.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_owner_archive_fresh_button")
                ) {
                    Text("Archive & Create Fresh")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOwnerArchiveFreshDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Owner Mode (b): Erase & Reset Same Group to ₹0.00
    if (showOwnerResetFreshDialog) {
        var resetReason by remember { mutableStateOf("") }
        var confirmKeyword by remember { mutableStateOf("") }
        var exportAllCycles by remember { mutableStateOf(false) }
        val activeExportCount = remember(detail.expenses, detail.viewingCycleId, exportAllCycles) {
            detail.expenses.count { !it.deleted && (exportAllCycles || it.cycleId == detail.viewingCycleId) }
        }
        val isConfirmed = resetReason.trim().isNotEmpty() && confirmKeyword.trim().equals("RESET", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { showOwnerResetFreshDialog = false },
            title = { Text("Erase & Reset Same Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = panguDeficitBg(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Permanent action: permanently erases all expenses, settlements, adjustments, closed cycles, and chat cards inside \"${detail.group.name}\" and resets every member to ₹0.00 for ${MonthlyRolloverManager.formatCycleLabel(MonthlyRolloverManager.currentCycleId())}. Member list stays intact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = panguDeficitFg(),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (backupExportedForDialog) panguCreditBg() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (backupExportedForDialog) {
                                    "✓ Backup CSV saved — fix entries in Excel/Sheets & import after reset."
                                } else {
                                    "Recommended: export a re-importable backup CSV before erasing."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (backupExportedForDialog) panguCreditFg() else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (distinctExpenseCycles.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !exportAllCycles,
                                        onClick = { exportAllCycles = false },
                                        label = { Text(MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)) }
                                    )
                                    FilterChip(
                                        selected = exportAllCycles,
                                        onClick = { exportAllCycles = true },
                                        label = { Text("All Months") }
                                    )
                                }
                            }
                            PanguAnimatedOutlinedButton(
                                onClick = {
                                    launchBackupExport(if (exportAllCycles) null else detail.viewingCycleId)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_backup_before_reset_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export Backup CSV ($activeExportCount txns)")
                            }
                        }
                    }
                    OutlinedTextField(
                        value = resetReason,
                        onValueChange = { if (it.length <= 240) resetReason = it },
                        label = { Text("Reason for reset (required)") },
                        placeholder = { Text("e.g. Cleared test/mistaken entries") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmKeyword,
                        onValueChange = { confirmKeyword = it },
                        label = { Text("Type RESET to confirm") },
                        placeholder = { Text("RESET") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_reset_confirm_keyword")
                    )
                }
            },
            confirmButton = {
                PanguAnimatedButton(
                    onClick = {
                        onOwnerResetGroupFresh(resetReason.trim())
                        showOwnerResetFreshDialog = false
                    },
                    enabled = isConfirmed,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_owner_reset_fresh_button")
                ) {
                    Text("Erase & Reset to ₹0.00")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOwnerResetFreshDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Preview & Confirm Import Corrected CSV Dialog
    val parsedImportPreview = pendingImportParsed
    val importCsvRaw = pendingImportCsvText
    if (parsedImportPreview != null && importCsvRaw != null) {
        val activeCycle = detail.group.activeCycleId
        val closedSet = detail.group.closedCycles.toSet()
        val hasCycleMismatch = parsedImportPreview.expenses.any {
            val cmp = MonthlyRolloverManager.compareCycles(it.cycleId, activeCycle)
            cmp > 0 || (cmp < 0 && it.cycleId !in closedSet)
        }
        AlertDialog(
            onDismissRequest = {
                pendingImportParsed = null
                pendingImportCsvText = null
            },
            title = { Text("Import Corrected CSV") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${parsedImportPreview.expenses.size} transaction(s) • ${com.example.domain.accounting.PanguCurrency.format(parsedImportPreview.totalPaise, groupCurrency)} • Month(s): ${parsedImportPreview.distinctCycles.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Members in file: ${parsedImportPreview.members.size}. Importing into \"${detail.group.name}\" matches existing members automatically by email or name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasCycleMismatch) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = panguWarningBg(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Some rows are dated outside this group's open cycle ($activeCycle). Import as a New Group instead, or update those dates in the CSV.",
                                style = MaterialTheme.typography.bodySmall,
                                color = panguWarningFg(),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!hasCycleMismatch) {
                        PanguAnimatedButton(
                            onClick = {
                                onImportCsvIntoGroup(importCsvRaw)
                                pendingImportParsed = null
                                pendingImportCsvText = null
                            },
                            modifier = Modifier.testTag("confirm_import_into_current_group_button")
                        ) {
                            Text("Import Into This Group")
                        }
                    }
                    TextButton(
                        onClick = {
                            onImportCsvAsNewGroup(importCsvRaw)
                            pendingImportParsed = null
                            pendingImportCsvText = null
                        },
                        modifier = Modifier.testTag("confirm_import_as_new_group_button")
                    ) {
                        Text("Import As New Group")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingImportParsed = null
                    pendingImportCsvText = null
                }) { Text("Cancel") }
            }
        )
    }

    val importErrMsg = pendingImportError
    if (importErrMsg != null) {
        AlertDialog(
            onDismissRequest = { pendingImportError = null },
            title = { Text("CSV Validation Error") },
            text = { Text(importErrMsg, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = { pendingImportError = null }) { Text("OK") }
            }
        )
    }

    // Add Member Dialog
    if (showAddMemberDialog) {
        var newName by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var newEmail by remember { mutableStateOf("") }
        var newUpi by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Add Group Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Member Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("+91 Mobile Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newEmail = it },
                        label = { Text("Email address (required)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newUpi,
                        onValueChange = { newUpi = it },
                        label = { Text("UPI ID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMember(newName, newPhone, newEmail, newUpi)
                        showAddMemberDialog = false
                    },
                    enabled = newName.isNotBlank() && newPhone.isNotBlank() && newEmail.isNotBlank()
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text("Cancel") }
            }
        )
    }

    val memberToEdit = editingMember
    if (memberToEdit != null) {
        var editName by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.name) }
        var editPhone by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.phone) }
        var editEmail by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.email) }
        var editUpi by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.upiId) }
        AlertDialog(
            onDismissRequest = { editingMember = null },
            title = { Text("Edit Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Member name") }, singleLine = true)
                    OutlinedTextField(value = editPhone, onValueChange = { editPhone = it }, label = { Text("Mobile number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(value = editEmail, onValueChange = { editEmail = it }, label = { Text("Email address") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
                    OutlinedTextField(value = editUpi, onValueChange = { editUpi = it }, label = { Text("UPI ID (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMember(memberToEdit.memberId, editName, editPhone, editEmail, editUpi)
                    editingMember = null
                }, enabled = editName.isNotBlank() && editPhone.isNotBlank() && editEmail.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingMember = null }) { Text("Cancel") } }
        )
    }

    val memberToRemove = removingMember
    if (memberToRemove != null) {
        val isSelfLeave = memberToRemove.uid == currentUserId
        var removalReason by remember(memberToRemove.memberId) {
            mutableStateOf(if (isSelfLeave) "Left group" else "")
        }
        AlertDialog(
            onDismissRequest = { removingMember = null },
            title = { Text(if (isSelfLeave) "Leave group?" else "Remove ${memberToRemove.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isSelfLeave) {
                            "Your past expenses, settlements, and reports stay intact. If you leave accidentally, you can rejoin using the group invite link or ask any active member to restore you."
                        } else {
                            "This removes the member from future group activity. Their previous expenses, shares, settlements, and reports stay unchanged, and any active member can restore them anytime."
                        }
                    )
                    OutlinedTextField(
                        value = removalReason,
                        onValueChange = { removalReason = it },
                        label = { Text("Reason (required)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveMember(memberToRemove.memberId, removalReason)
                        removingMember = null
                    },
                    enabled = removalReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(if (isSelfLeave) "Leave Group" else "Remove Member") }
            },
            dismissButton = {
                TextButton(onClick = { removingMember = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GroupOverviewTab(
    detail: GroupDetailState,
    currentUserId: String,
    isAppOwnerAccount: Boolean = false,
    currentUserPhotoDataUrl: String? = null,
    groupFestivalTheme: com.example.ui.theme.SeasonalThemeSpec,
    membersById: Map<String, GroupMember>,
    isViewingActiveCycle: Boolean,
    onSettleDebt: (PairwiseDebt) -> Unit,
    onWhatsAppNudge: (PairwiseDebt) -> Unit,
    onConfirmSettlement: (String) -> Unit,
    onEditSettlement: (PanguSettlement) -> Unit,
    onCancelSettlement: (String) -> Unit,
    onOpenCloseMonth: () -> Unit,
    onOpenRevertCloseMonth: () -> Unit,
    onApproveRevertCloseMonth: () -> Unit,
    onCancelOrRejectRevertCloseMonth: (isReject: Boolean) -> Unit,
    onEditExpense: (PanguExpense) -> Unit,
    onDeleteExpense: (PanguExpense) -> Unit,
    onApproveExpenseChangeRequest: (String) -> Unit = {},
    onOpenRejectExpenseChangeRequest: (PanguExpenseChangeRequest) -> Unit = {},
    onCancelExpenseChangeRequest: (String) -> Unit = {},
    onSendSettlementReminder: () -> Unit,
    onReconcileOrphanedLateExpense: (expenseId: String, title: String) -> Unit,
    onReconcileBalances: () -> Unit = {},
    onReconcileCarryForwardAndBalances: () -> Unit = {},
    onOpenOwnerArchiveFresh: () -> Unit = {},
    onOpenOwnerResetFresh: () -> Unit = {},
    csvImportProgress: Pair<Int, Int>? = null,
    onExportBackupCsv: () -> Unit = {},
    onImportCorrectedCsv: () -> Unit = {}
) {
    val layout = LocalPanguLayout.current
    val context = LocalContext.current
    val pendingSettlements = detail.cycleSettlements.filter { it.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION }
    val confirmedSettlements = detail.cycleSettlements.filter { it.parsedStatus() == SettlementStatus.CONFIRMED }
    val pendingExpenseChanges = remember(detail.expenseChangeRequests) {
        detail.expenseChangeRequests.filter { it.status == "PENDING" }
    }
    val pendingExpenseChangeByExpenseId = remember(pendingExpenseChanges) {
        pendingExpenseChanges.associateBy { it.expenseId }
    }

    val outstandingDebts = detail.simplifiedDebts
    val unsettledMemberCount = outstandingDebts
        .flatMap { listOf(it.fromMemberId, it.toMemberId) }
        .distinct()
        .size
    val pendingRevert = detail.group.pendingRolloverRevert
    val latestClosedCycle = detail.group.closedCycles.lastOrNull()
    val isOwner = detail.group.createdBy == currentUserId
    val activeEntryCounts = remember(detail.expenses, detail.settlements, detail.adjustments, detail.group.activeCycleId) {
        MonthlyRolloverManager.countActiveCycleEntries(
            cycleId = detail.group.activeCycleId,
            expenses = detail.expenses.map { it.toLedgerEntry() },
            settlements = detail.settlements.map { it.toLedgerEntry() },
            adjustments = detail.adjustments.map { it.toLedgerEntry() }
        )
    }
    val activeCycleHasEntries = activeEntryCounts.hasEntries
    val linkedActiveMembersCount = remember(detail.group.members) {
        detail.group.parsedMembers().count { it.active && it.uid.isNotBlank() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        // Currency-Aware Global Festival Banner (shown only while a festival is active; blank otherwise)
        val hasActiveGroupFestival = groupFestivalTheme.id != com.example.ui.theme.PanguSeasonalThemeId.DOOMSDAY ||
            groupFestivalTheme.festivalKey != com.example.ui.theme.PanguSeasonalThemeId.DOOMSDAY.wireKey
        if (hasActiveGroupFestival) {
            item(key = "group_festival_banner") {
            com.example.ui.theme.SeasonalHeroSurface(
                theme = groupFestivalTheme,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = groupFestivalTheme.accentPrimary.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, groupFestivalTheme.accentPrimary.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "${detail.group.currency.ifBlank { "INR" }} • ${groupFestivalTheme.badgeLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = groupFestivalTheme.greetingColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = groupFestivalTheme.greetingText,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = groupFestivalTheme.tamilGreeting,
                        style = MaterialTheme.typography.labelSmall,
                        color = groupFestivalTheme.greetingColor.copy(alpha = 0.9f)
                    )
                }
            }
            }
        }

        // Pending Revert Close Month Banner (Owner or Another Active Member Confirmation + Email Request)
        if (pendingRevert != null) {
            item(key = "pending_rollover_revert_banner") {
                val isRequester = pendingRevert.requestedByUid == currentUserId
                val canApproveHere = isOwner || !isRequester || linkedActiveMembersCount <= 1
                val fromLbl = MonthlyRolloverManager.formatCycleLabel(pendingRevert.fromActiveCycleId)
                val targetLbl = MonthlyRolloverManager.formatCycleLabel(pendingRevert.targetCycleId)
                val ownerOrMemberEmails = remember(detail.group.members, detail.group.createdBy) {
                    val activeList = detail.group.parsedMembers().filter { it.active && it.email.isNotBlank() }
                    val ownerEmail = activeList.firstOrNull { it.uid == detail.group.createdBy }?.email?.trim()
                    val otherEmails = activeList.filter { it.uid != currentUserId }.map { it.email.trim() }
                    (listOfNotNull(ownerEmail) + otherEmails).filter { it.isNotBlank() }.distinct()
                }
                PanguCard(
                    containerColor = panguWarningBg(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Revert Close Month Pending: $fromLbl ↩ $targetLbl",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = panguWarningFg()
                        )
                        Text(
                            text = "Requested by ${pendingRevert.requestedByName}: \"${pendingRevert.reason}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (activeCycleHasEntries) {
                            Text(
                                text = "Includes ${activeEntryCounts.totalCount} active entry/reversal(s) in $fromLbl — approving cleanly moves them back into $targetLbl.",
                                style = MaterialTheme.typography.labelSmall,
                                color = panguWarningFg()
                            )
                        }
                        if (canApproveHere) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PanguAnimatedButton(
                                    onClick = onApproveRevertCloseMonth,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("approve_revert_close_month_button")
                                ) {
                                    Text(if (isOwner && isRequester) "Approve (Owner)" else "Approve & Revert")
                                }
                                PanguAnimatedOutlinedButton(
                                    onClick = { onCancelOrRejectRevertCloseMonth(!isRequester) },
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .testTag("reject_revert_close_month_button")
                                ) {
                                    Text(if (isRequester) "Cancel" else "Reject")
                                }
                            }
                        } else {
                            Text(
                                text = "Waiting for group owner or another active member to approve (notification sent to Group Chat).",
                                style = MaterialTheme.typography.labelSmall,
                                color = panguWarningFg(),
                                fontWeight = FontWeight.Medium
                            )
                            PanguAnimatedOutlinedButton(
                                onClick = { onCancelOrRejectRevertCloseMonth(false) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cancel_revert_close_month_button")
                            ) {
                                Text("Cancel Revert Request")
                            }
                        }
                        if (ownerOrMemberEmails.isNotEmpty()) {
                            PanguAnimatedOutlinedButton(
                                onClick = {
                                    val opened = PanguIntentHelper.launchEmail(
                                        context = context,
                                        recipients = ownerOrMemberEmails,
                                        subject = "Pangu Revert Request — ${detail.group.name} ($fromLbl ↩ $targetLbl)",
                                        body = buildString {
                                            appendLine("Hi Group Owner / Members,")
                                            appendLine()
                                            appendLine("${pendingRevert.requestedByName} requested to revert closing $targetLbl in \"${detail.group.name}\".")
                                            appendLine("Reason: ${pendingRevert.reason}")
                                            if (activeCycleHasEntries) {
                                                appendLine("Note: ${activeEntryCounts.totalCount} active entry/reversal(s) in $fromLbl will migrate back into $targetLbl cleanly.")
                                            }
                                            appendLine()
                                            appendLine("Open Pangu → ${detail.group.name} → Overview → Approve & Revert.")
                                        }
                                    )
                                    if (!opened) {
                                        Toast.makeText(context, "No compatible email app found.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_revert_request_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Email Request to Owner / Members (${ownerOrMemberEmails.size})")
                            }
                        }
                    }
                }
            }
        }

        // Pending Expense Change Confirmations (Option A: Payer, Group Admin, or Any Other Member)
        if (pendingExpenseChanges.isNotEmpty()) {
            item(key = "pending_expense_changes_header") {
                Text(
                    text = "Pending Expense Confirmations (${pendingExpenseChanges.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = panguWarningFg()
                )
            }
            items(pendingExpenseChanges, key = { "exp_chg_${it.id}" }) { req ->
                val isRequester = req.requestedByUid == currentUserId
                val isDelete = req.changeType == "DELETE"
                val beforePayerName = membersById[req.beforePaidByMemberId]?.name ?: req.beforePaidByMemberId
                val proposedPayerName = membersById[req.proposedPaidByMemberId]?.name ?: req.proposedPaidByMemberId
                val beforeAmt = com.example.domain.accounting.PanguCurrency.format(req.beforeAmountPaise, detail.group.currency)
                val proposedAmt = com.example.domain.accounting.PanguCurrency.format(req.proposedAmountPaise, detail.group.currency)
                PanguCard(
                    containerColor = panguWarningBg(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_expense_change_card_${req.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDelete) Icons.Rounded.DeleteOutline else Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = panguWarningFg(),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isDelete) "Delete Request: ${req.beforeTitle}" else "Edit Request: ${req.beforeTitle}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = panguWarningFg()
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = if (isDelete) "DELETE" else "EDIT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = panguWarningFg(),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = "Requested by ${req.requestedByName} • ${MonthlyRolloverManager.formatCycleLabel(req.cycleId)}" +
                                if (req.isFromClosedCycle) " (Closed cycle — posts reversal + replacement)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (req.reason.isNotBlank()) {
                            Text(
                                text = "Reason: ${req.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isDelete) {
                                    Text(
                                        text = "Original: ${req.beforeTitle} • $beforeAmt • Paid by $beforePayerName (${req.beforeCategory}, ${req.beforeSplitType})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Database & balances stay unchanged until confirmed.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    if (req.beforeTitle != req.proposedTitle) {
                                        Text(
                                            text = "Title: ${req.beforeTitle} → ${req.proposedTitle}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (req.beforeAmountPaise != req.proposedAmountPaise) {
                                        PanguAmountText(
                                            text = "Amount: $beforeAmt → $proposedAmt",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        PanguAmountText(
                                            text = "Amount: $beforeAmt",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (req.beforePaidByMemberId != req.proposedPaidByMemberId) {
                                        Text(
                                            text = "Paid by: $beforePayerName → $proposedPayerName",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (req.beforeCategory != req.proposedCategory) {
                                        Text(
                                            text = "Category: ${req.beforeCategory} → ${req.proposedCategory}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (req.beforeSplitType != req.proposedSplitType || req.beforeSplitsPaise != req.proposedSplitsPaise) {
                                        Text(
                                            text = "Split: ${req.beforeSplitType} → ${req.proposedSplitType} (shares updated)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (req.beforeNotes != req.proposedNotes) {
                                        Text(
                                            text = "Notes: ${req.beforeNotes.ifBlank { "—" }} → ${req.proposedNotes.ifBlank { "—" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        val beforePayerUid = membersById[req.beforePaidByMemberId]?.uid?.takeIf { it.isNotBlank() }
                            ?: req.originalPaidByUid
                        val payerIsDifferent = if (beforePayerUid.isNotBlank()) {
                            beforePayerUid != req.requestedByUid
                        } else {
                            req.beforePaidByMemberId != req.requestedByMemberId
                        }
                        val adminUid = detail.group.createdBy.ifBlank { req.groupAdminUid }
                        val adminIsDifferent = adminUid.isNotBlank() && adminUid != req.requestedByUid
                        val eligibleRoles = buildList {
                            if (payerIsDifferent) add("original payer ($beforePayerName)")
                            if (adminIsDifferent) add("group admin")
                            add("any other active member")
                        }
                        val isPrivilegedReviewer = detail.group.createdBy == currentUserId || isAppOwnerAccount
                        val canReviewRequest = !isRequester || isPrivilegedReviewer
                        val confirmerText = when {
                            isRequester && isPrivilegedReviewer ->
                                "As group creator/admin, you can confirm & apply, reject, or cancel this request. Regular members cannot approve their own edits."
                            isRequester ->
                                "Waiting for another member to confirm — you cannot approve your own request. Eligible: ${eligibleRoles.joinToString(", ")}."
                            else ->
                                "Who can confirm: ${eligibleRoles.joinToString(", ")} (apart from ${req.requestedByName})."
                        }
                        Text(
                            text = confirmerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = panguWarningFg()
                        )

                        if (canReviewRequest) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PanguAnimatedButton(
                                    onClick = { onApproveExpenseChangeRequest(req.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("approve_expense_change_${req.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirm & Apply")
                                }
                                PanguAnimatedOutlinedButton(
                                    onClick = { onOpenRejectExpenseChangeRequest(req) },
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .heightIn(min = 48.dp)
                                        .testTag("reject_expense_change_${req.id}")
                                ) {
                                    Text("Reject")
                                }
                            }
                        }
                        if (isRequester) {
                            PanguAnimatedOutlinedButton(
                                onClick = { onCancelExpenseChangeRequest(req.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_expense_change_${req.id}")
                            ) {
                                Text("Cancel Pending Request")
                            }
                        }
                    }
                }
            }
        }

        if (detail.orphanedLateAdjustments.isNotEmpty() && isViewingActiveCycle) {
            items(detail.orphanedLateAdjustments, key = { (_, adj) -> "orphan_${adj.id}" }) { (expense, adj) ->
                PanguCard(
                    containerColor = panguWarningBg(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Unreversed deleted late expense: ${expense.title} (${com.example.domain.accounting.PanguCurrency.format(kotlin.math.abs(adj.amountPaise), detail.group.currency)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = panguWarningFg()
                        )
                        Text(
                            text = "This late entry was deleted earlier without reversing its carry-forward adjustment, so it is still included in Simplified Settlements. Tap below to reverse it once and resync balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        PanguAnimatedButton(
                            onClick = { onReconcileOrphanedLateExpense(expense.id, expense.title) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reconcile_orphaned_late_expense_button")
                        ) {
                            Text("Reverse Adjustment & Fix Balances")
                        }
                    }
                }
            }
        }

        if (outstandingDebts.isNotEmpty()) {
            item {
                PanguAnimatedOutlinedButton(
                    onClick = onSendSettlementReminder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Remind all unsettled members ($unsettledMemberCount)")
                }
            }
        }

        // Monthly Cycle Summary & Rollover Card
        item {
            PanguCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cycle ${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = panguCreditBg()
                        ) {
                            Text(
                                text = "Σ = ₹0.00 Verified",
                                style = MaterialTheme.typography.labelSmall,
                                color = panguCreditFg(),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Current Month", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PanguAmountText(
                                text = com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.regularSpendPaise, detail.group.currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Confirmed Settled", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PanguAmountText(
                                text = com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.totalConfirmedSettlementsPaise, detail.group.currency),
                                style = MaterialTheme.typography.titleMedium,
                                color = panguCreditFg(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (detail.cycleSummary.lateSpendPaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Late Entries (Prior Months)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                PanguAmountText(
                                    text = com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.lateSpendPaise, detail.group.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = panguWarningFg(),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Total Posted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                PanguAmountText(
                                    text = com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.totalSpendPaise, detail.group.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    val hasNetAdjustmentShift = detail.cycleSummary.breakdowns.values.any { it.adjustmentsPaise != 0L }
                    if (hasNetAdjustmentShift) {
                        val netAdjustmentShiftPaise = detail.cycleSummary.breakdowns.values
                            .sumOf { kotlin.math.abs(it.adjustmentsPaise) } / 2L
                        val signedExpenseAdjPaise = detail.cycleAdjustments
                            .filter { it.type == "LATE_EXPENSE" || it.type == "EXPENSE_REVERSAL" }
                            .sumOf { it.amountPaise }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ledger Adjustments (${detail.cycleAdjustments.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Net balance effect applied to settlements",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            PanguAmountText(
                                text = if (signedExpenseAdjPaise != 0L) {
                                    com.example.domain.accounting.PanguCurrency.format(
                                        signedExpenseAdjPaise,
                                        detail.group.currency,
                                        showPlusSign = true
                                    )
                                } else {
                                    com.example.domain.accounting.PanguCurrency.format(
                                        netAdjustmentShiftPaise,
                                        detail.group.currency
                                    )
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (signedExpenseAdjPaise < 0L) panguDeficitFg() else panguWarningFg(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val hasCarryForward = detail.cycleSummary.openingBalancesPaise.values.any { it != 0L }
                    if (hasCarryForward) {
                        Text(
                            text = "Includes opening carry-forward from ${MonthlyRolloverManager.formatCycleLabel(MonthlyRolloverManager.previousCycleId(detail.viewingCycleId))}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (detail.cycleSummary.totalPendingSettlementsPaise > 0L) {
                        Text(
                            text = "Pending settlements (excluded from balances): ${com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.totalPendingSettlementsPaise, detail.group.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = panguWarningFg()
                        )
                    }
                    if (detail.hasCarryForwardDrift || detail.hasBalanceMismatch) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = panguWarningBg(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = when {
                                        detail.hasCarryForwardDrift ->
                                            "Carry-forward check: stored opening balance differs from prior closed month(s) due to an earlier out-of-band edit. Review the Audit Log and Carry-Forward tab in exports."
                                        else ->
                                            "Balance check: stored group summary differs from this cycle's double-entry ledger. Figures shown here use the verified split calculation."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = panguWarningFg()
                                )
                                if (detail.hasCarryForwardDrift) {
                                    PanguAnimatedButton(
                                        onClick = onReconcileCarryForwardAndBalances,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reconcile_carry_forward_button")
                                    ) {
                                        Text("Reconcile Carry-Forward & Balances")
                                    }
                                }
                                if (detail.hasBalanceMismatch) {
                                    PanguAnimatedOutlinedButton(
                                        onClick = onReconcileBalances,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reconcile_balances_button")
                                    ) {
                                        Text("Sync Stored Balances")
                                    }
                                }
                            }
                        }
                    }

                    val activeTheme = LocalPanguTheme.current
                    val reportRecipients = detail.group.parsedMembers()
                        .filter { it.active && it.email.isNotBlank() }
                        .map { it.email.trim() }
                        .distinct()
                    PanguAnimatedOutlinedButton(
                        onClick = {
                            try {
                                val excelUri = PanguReportExporter.exportExcelXlsx(context, detail)
                                val pdfUri = PanguReportExporter.exportPdf(context, detail)
                                val wrapUri = MonthlyWrapImageGenerator.exportWrapImage(
                                    context = context,
                                    detail = detail,
                                    primaryArgb = activeTheme.swatchPrimary.toArgb(),
                                    secondaryArgb = activeTheme.swatchAccent.toArgb()
                                )
                                val report = PanguReportExporter.buildGroupEmailBody(detail)
                                val opened = PanguIntentHelper.launchEmailWithAttachments(
                                    context = context,
                                    recipients = reportRecipients,
                                    subject = PanguReportExporter.buildGroupEmailSubject(detail),
                                    body = report,
                                    attachments = listOf(wrapUri, excelUri, pdfUri)
                                )
                                if (!opened) {
                                    Toast.makeText(context, "No compatible email app found.", Toast.LENGTH_LONG).show()
                                }
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    "Could not prepare report attachments: ${error.message ?: "Unknown error"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        enabled = reportRecipients.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Email Group Report • Wrap + Excel + PDF (${reportRecipients.size})")
                    }
                    if (reportRecipients.isEmpty()) {
                        Text(
                            "Add email addresses to active members to send the report to the group.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isViewingActiveCycle) {
                        if (detail.group.autoRolloverPausedCycle == detail.group.activeCycleId) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = panguWarningBg(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Auto-rollover is paused after reverting a mistaken month close. Close this month manually whenever you are ready.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = panguWarningFg(),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        PanguAnimatedButton(
                            onClick = onOpenCloseMonth,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("close_month_carry_forward_button")
                        ) {
                            Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Close Month & Carry Forward")
                        }
                    }

                    if (pendingRevert == null && latestClosedCycle != null && (isViewingActiveCycle || detail.viewingCycleId == latestClosedCycle)) {
                        val canTriggerRevert = isOwner || linkedActiveMembersCount <= 1 || linkedActiveMembersCount >= 2
                        PanguAnimatedOutlinedButton(
                            onClick = onOpenRevertCloseMonth,
                            enabled = canTriggerRevert,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_revert_close_month_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Revert Close Month (${MonthlyRolloverManager.formatCycleLabel(latestClosedCycle)})")
                        }
                        if (activeCycleHasEntries) {
                            Text(
                                text = "${activeEntryCounts.totalCount} entry/reversal(s) in ${MonthlyRolloverManager.formatCycleLabel(detail.group.activeCycleId)} will move back cleanly into ${MonthlyRolloverManager.formatCycleLabel(latestClosedCycle)} on revert.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (!isOwner && linkedActiveMembersCount >= 2) {
                            Text(
                                text = "Requires group owner approval or another active member's confirmation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Simplified Pairwise Debts
        item {
            Text(
                text = "Simplified Settlements (${detail.simplifiedDebts.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (detail.simplifiedDebts.isEmpty()) {
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "All balances are completely settled for ${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)}!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = panguCreditFg()
                    )
                }
            }
        } else {
            items(detail.simplifiedDebts, key = { "${it.fromMemberId}_${it.toMemberId}" }) { debt ->
                val fromMember = membersById[debt.fromMemberId]
                val toMember = membersById[debt.toMemberId]
                val fromName = fromMember?.name ?: debt.fromMemberId
                val toName = toMember?.name ?: debt.toMemberId
                val fromPhoto = resolveMemberPhotoUrl(fromMember, currentUserId, currentUserPhotoDataUrl)
                val toPhoto = resolveMemberPhotoUrl(toMember, currentUserId, currentUserPhotoDataUrl)
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UserAvatar(
                                        photoDataUrl = fromPhoto,
                                        displayName = fromName,
                                        email = fromMember?.email.orEmpty(),
                                        size = 30.dp
                                    )
                                    Box(modifier = Modifier.offset(x = (-8).dp)) {
                                        UserAvatar(
                                            photoDataUrl = toPhoto,
                                            displayName = toName,
                                            email = toMember?.email.orEmpty(),
                                            size = 30.dp
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$fromName owes $toName",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Pre-fills variable UPI settlement sheet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            PanguAmountText(
                                text = com.example.domain.accounting.PanguCurrency.format(debt.amountPaise, detail.group.currency),
                                style = MaterialTheme.typography.titleMedium,
                                color = panguDeficitFg(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isViewingActiveCycle) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PanguAnimatedButton(
                                    onClick = { onSettleDebt(debt) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settle_upi_button_${debt.fromMemberId}")
                                ) {
                                    Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Settle (UPI)")
                                }
                                PanguAnimatedTonalButton(
                                    onClick = { onWhatsAppNudge(debt) },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = PanguWhatsAppGreen.copy(alpha = 0.16f),
                                        contentColor = PanguWhatsAppGreen
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("whatsapp_nudge_button_${debt.fromMemberId}")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pending Confirmations Section
        if (pendingSettlements.isNotEmpty()) {
            item {
                Text(
                    text = "Pending Confirmation (${pendingSettlements.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = panguWarningFg()
                )
            }
            items(pendingSettlements, key = { it.id }) { stl ->
                val fromName = membersById[stl.fromMemberId]?.name ?: stl.fromMemberId
                val toName = membersById[stl.toMemberId]?.name ?: stl.toMemberId
                PanguCard(
                    containerColor = panguWarningBg(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = panguWarningFg(), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "$fromName → $toName",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            PanguAmountText(
                                text = com.example.domain.accounting.PanguCurrency.format(stl.actualPaidPaise, detail.group.currency),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Status: PENDING_CONFIRMATION • ${stl.varianceType} (Expected ${com.example.domain.accounting.PanguCurrency.format(stl.expectedAmountPaise, detail.group.currency)}) • Ref: ${stl.upiTxnId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PanguAnimatedButton(
                                onClick = { onConfirmSettlement(stl.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("confirm_settlement_button_${stl.id}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Confirm Settled")
                            }
                            OutlinedButton(onClick = { onEditSettlement(stl) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit settlement", modifier = Modifier.size(16.dp))
                            }
                            OutlinedButton(onClick = { onCancelSettlement(stl.id) }) {
                                Icon(Icons.Rounded.Cancel, contentDescription = "Cancel settlement", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Confirmed Settlements
        if (confirmedSettlements.isNotEmpty()) {
            item {
                Text("Confirmed Settlements (${confirmedSettlements.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(confirmedSettlements, key = { it.id }) { stl ->
                val fromName = membersById[stl.fromMemberId]?.name ?: stl.fromMemberId
                val toName = membersById[stl.toMemberId]?.name ?: stl.toMemberId
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("$fromName → $toName", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "CONFIRMED • ${stl.varianceType} • Ref ${stl.upiTxnId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = panguCreditFg()
                            )
                        }
                        PanguAmountText(
                            text = com.example.domain.accounting.PanguCurrency.format(stl.actualPaidPaise, detail.group.currency),
                            style = MaterialTheme.typography.titleSmall,
                            color = panguCreditFg(),
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { onEditSettlement(stl) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Correct settlement", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Expenses List (All active members can edit/correct or remove)
        item {
            Text(
                text = "Cycle Expenses (${detail.cycleExpenses.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (detail.cycleExpenses.isEmpty()) {
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "No expenses logged in ${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)} yet. Tap + to add one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            val adjustmentsBySource = detail.adjustments
                .filter { it.sourceExpenseId.isNotBlank() }
                .groupBy { it.sourceExpenseId }
            val expensesById = detail.expenses.associateBy { it.id }
            val reversedCycleByExpenseId = detail.adjustments
                .filter { adj ->
                    adj.type == "EXPENSE_REVERSAL" && adj.sourceExpenseId.isNotBlank() && run {
                        val srcExp = expensesById[adj.sourceExpenseId]
                        val sameSourceAdjs = adjustmentsBySource[adj.sourceExpenseId].orEmpty()
                        val hasLate = sameSourceAdjs.any { it.type == "LATE_EXPENSE" }
                        srcExp == null || MonthlyRolloverManager.isFinalExpenseReversal(
                            expenseId = srcExp.id,
                            expenseCycleId = srcExp.cycleId,
                            reversalId = adj.id,
                            reversalCycleId = adj.cycleId,
                            reversalIdempotencyKey = adj.idempotencyKey,
                            sameSourceHasLateExpense = hasLate
                        )
                    }
                }
                .associate { it.sourceExpenseId to it.cycleId }
            items(detail.cycleExpenses, key = { it.id }) { expense ->
                val payerName = membersById[expense.paidByMemberId]?.name ?: expense.paidByMemberId
                val reversedInCycle = reversedCycleByExpenseId[expense.id]
                val isReversedClosedExpense = reversedInCycle != null && expense.cycleId in detail.group.closedCycles
                val pendingReq = pendingExpenseChangeByExpenseId[expense.id]
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(expense.title, style = MaterialTheme.typography.titleSmall)
                            val lateBadge = if (expense.isLateEntry) {
                                " • Late (${MonthlyRolloverManager.formatCycleLabel(expense.originalCycleId.ifBlank { expense.cycleId })})"
                            } else ""
                            val reversedBadge = if (isReversedClosedExpense) {
                                " • Reversed in ${MonthlyRolloverManager.formatCycleLabel(reversedInCycle!!)}"
                            } else ""
                            Text(
                                text = "${expense.category} • Paid by $payerName • ${expense.splitType}$lateBadge$reversedBadge",
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isReversedClosedExpense -> panguDeficitFg()
                                    expense.isLateEntry -> panguWarningFg()
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (pendingReq != null) {
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = panguWarningBg(),
                                    modifier = Modifier.testTag("expense_pending_badge_${expense.id}")
                                ) {
                                    Text(
                                        text = if (pendingReq.changeType == "DELETE") {
                                            "Deletion pending confirmation (${pendingReq.requestedByName})"
                                        } else {
                                            "Edit pending confirmation (${pendingReq.requestedByName})"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = panguWarningFg(),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        PanguAmountText(
                            text = com.example.domain.accounting.PanguCurrency.format(expense.amountPaise, detail.group.currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (!isReversedClosedExpense) {
                            val canRequestChange = pendingReq == null
                            IconButton(
                                onClick = { onEditExpense(expense) },
                                enabled = canRequestChange,
                                modifier = Modifier.testTag("edit_expense_${expense.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Correct expense", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onDeleteExpense(expense) },
                                enabled = canRequestChange,
                                modifier = Modifier.testTag("delete_expense_${expense.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove expense",
                                    tint = if (canRequestChange) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (detail.cycleAdjustments.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Ledger Adjustments (${detail.cycleAdjustments.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(detail.cycleAdjustments, key = { it.id }) { adj ->
                val deltasText = adj.parsedMemberDeltasPaise().entries
                    .filter { it.value != 0L }
                    .sortedBy { (membersById[it.key]?.name ?: it.key).lowercase() }
                    .joinToString(" • ") { (mId, delta) ->
                        "${membersById[mId]?.name ?: mId}: ${com.example.domain.accounting.PanguCurrency.format(delta, detail.group.currency, showPlusSign = true)}"
                    }
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = adj.type.replace('_', ' '),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (adj.type == "EXPENSE_REVERSAL") panguDeficitFg() else panguWarningFg(),
                                fontWeight = FontWeight.Bold
                            )
                            PanguAmountText(
                                text = com.example.domain.accounting.PanguCurrency.format(adj.amountPaise, detail.group.currency, showPlusSign = true),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (adj.reason.isNotBlank()) {
                            Text(
                                text = adj.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "From ${MonthlyRolloverManager.formatCycleLabel(adj.originalCycleId.ifBlank { adj.cycleId })} • $deltasText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (isOwner) {
            item(key = "owner_group_controls_card") {
                PanguCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Owner Group Reset Controls",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Export a re-importable backup CSV before archiving or erasing, fix entries in Excel/Sheets, and re-import cleanly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (csvImportProgress != null) {
                            val (done, total) = csvImportProgress
                            LinearProgressIndicator(
                                progress = { if (total > 0) done.toFloat() / total.toFloat() else 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Importing $done / $total transaction(s)…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PanguAnimatedOutlinedButton(
                                    onClick = onExportBackupCsv,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("owner_export_backup_csv_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export CSV", maxLines = 1)
                                }
                                PanguAnimatedTonalButton(
                                    onClick = onImportCorrectedCsv,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("owner_import_corrected_csv_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import CSV", maxLines = 1)
                                }
                            }
                        }
                        PanguAnimatedOutlinedButton(
                            onClick = onOpenOwnerArchiveFresh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_archive_fresh_button")
                        ) {
                            Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Archive Old & Start Fresh (₹0.00 Copy)")
                        }
                        PanguAnimatedOutlinedButton(
                            onClick = onOpenOwnerResetFresh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_reset_fresh_button")
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Erase & Reset Same Group to ₹0.00",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun GroupActivityTab(detail: GroupDetailState) {
    val layout = LocalPanguLayout.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        if (detail.auditLogs.isEmpty()) {
            item {
                PanguCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No immutable activity logs yet for this group.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(detail.auditLogs, key = { it.id }) { log ->
                AuditLogDiffCard(log = log)
            }
        }
    }
}

private fun resolveMemberPhotoUrl(
    member: GroupMember?,
    currentUserId: String,
    currentUserPhotoDataUrl: String?
): String? {
    val stored = member?.photoDataUrl?.trim().orEmpty()
    if (stored.isNotEmpty()) return stored
    if (member != null && member.uid.isNotBlank() && member.uid == currentUserId) {
        return currentUserPhotoDataUrl?.trim()?.takeIf { it.isNotEmpty() }
    }
    return null
}

@Composable
private fun GroupMembersTab(
    detail: GroupDetailState,
    currentUserId: String,
    currentUserPhotoDataUrl: String? = null,
    members: List<GroupMember>,
    membersById: Map<String, GroupMember>,
    onSettleDebt: (PairwiseDebt) -> Unit,
    onWhatsAppNudge: (PairwiseDebt) -> Unit,
    onAddMemberClick: () -> Unit,
    onEditMemberClick: (GroupMember) -> Unit,
    onRemoveMemberClick: (GroupMember) -> Unit,
    onRestoreMemberClick: (GroupMember) -> Unit,
    onCreateInvite: () -> Unit
) {
    val layout = LocalPanguLayout.current
    val context = LocalContext.current
    val activeMembers = remember(members) { members.filter { it.active } }
    val removedMembers = remember(members) { members.filterNot { it.active } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        item {
            val smsRecipients = remember(activeMembers, currentUserId) {
                activeMembers
                    .filter { it.uid != currentUserId && it.phone.isNotBlank() }
                    .ifEmpty { activeMembers.filter { it.phone.isNotBlank() } }
            }
            val smsSummaryLines = remember(activeMembers, detail.cycleSummary.closingBalancesPaise, detail.group.currency) {
                activeMembers.mapNotNull { m ->
                    val bal = detail.cycleSummary.closingBalancesPaise[m.memberId] ?: 0L
                    when {
                        bal < 0L -> "${m.name}: Pay ${com.example.domain.accounting.PanguCurrency.format(-bal, detail.group.currency)}"
                        bal > 0L -> "${m.name}: Receive ${com.example.domain.accounting.PanguCurrency.format(bal, detail.group.currency)}"
                        else -> null
                    }
                }
            }
            val totalSpendLabel = remember(detail.cycleSummary.totalSpendPaise, detail.group.currency) {
                if (detail.cycleSummary.totalSpendPaise > 0L) {
                    com.example.domain.accounting.PanguCurrency.format(detail.cycleSummary.totalSpendPaise, detail.group.currency)
                } else null
            }
            var showSmsComposer by remember { mutableStateOf(false) }
            var selectedTemplate by remember { mutableStateOf(PanguIntentHelper.GroupSmsTemplate.SUMMARY) }
            var smsDraft by remember { mutableStateOf("") }

            if (showSmsComposer) {
                AlertDialog(
                    onDismissRequest = { showSmsComposer = false },
                    title = { Text("Group SMS (${smsRecipients.size})") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Sending to: ${smsRecipients.joinToString(", ") { it.name }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PanguIntentHelper.GroupSmsTemplate.entries.forEach { tpl ->
                                    FilterChip(
                                        selected = selectedTemplate == tpl,
                                        onClick = {
                                            selectedTemplate = tpl
                                            smsDraft = PanguIntentHelper.buildGroupSmsMessage(
                                                groupName = detail.group.name,
                                                cycleId = detail.viewingCycleId,
                                                summaryLines = smsSummaryLines,
                                                totalSpendLabel = totalSpendLabel,
                                                template = tpl
                                            )
                                        },
                                        label = { Text(tpl.label, maxLines = 1) },
                                        modifier = Modifier.testTag("group_sms_template_${tpl.name.lowercase()}")
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = smsDraft,
                                onValueChange = { smsDraft = it },
                                label = { Text("Message (editable)") },
                                minLines = 5,
                                maxLines = 9,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("group_sms_draft_input")
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showSmsComposer = false
                                PanguIntentHelper.launchGroupSms(
                                    context = context,
                                    rawPhones = smsRecipients.map { it.phone },
                                    messageText = smsDraft.trim()
                                )
                            },
                            enabled = smsDraft.isNotBlank(),
                            modifier = Modifier.testTag("group_sms_send_button")
                        ) {
                            Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Messages")
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, smsDraft.trim())
                                    }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(shareIntent, "Share Group Message")
                                        )
                                    }
                                },
                                enabled = smsDraft.isNotBlank()
                            ) {
                                Text("Share")
                            }
                            TextButton(onClick = { showSmsComposer = false }) {
                                Text("Cancel")
                            }
                        }
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Members (${activeMembers.size} active)", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PanguAnimatedTonalButton(
                        onClick = onAddMemberClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_member_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Member")
                    }
                    PanguAnimatedOutlinedButton(
                        onClick = onCreateInvite,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("invite_member_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite")
                    }
                }
                PanguAnimatedOutlinedButton(
                    onClick = {
                        selectedTemplate = PanguIntentHelper.GroupSmsTemplate.SUMMARY
                        smsDraft = PanguIntentHelper.buildGroupSmsMessage(
                            groupName = detail.group.name,
                            cycleId = detail.viewingCycleId,
                            summaryLines = smsSummaryLines,
                            totalSpendLabel = totalSpendLabel,
                            template = PanguIntentHelper.GroupSmsTemplate.SUMMARY
                        )
                        showSmsComposer = true
                    },
                    enabled = smsRecipients.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_sms_button")
                ) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (smsRecipients.isNotEmpty()) {
                            "Group SMS (${smsRecipients.size})"
                        } else {
                            "Group SMS (Add phone numbers)"
                        }
                    )
                }
            }
        }

        items(activeMembers, key = { it.memberId }) { member ->
            GroupMemberCard(
                detail = detail,
                currentUserId = currentUserId,
                currentUserPhotoDataUrl = currentUserPhotoDataUrl,
                member = member,
                membersById = membersById,
                context = context,
                onSettleDebt = onSettleDebt,
                onWhatsAppNudge = onWhatsAppNudge,
                onEditMemberClick = onEditMemberClick,
                onRemoveMemberClick = onRemoveMemberClick,
                onRestoreMemberClick = onRestoreMemberClick
            )
        }

        if (removedMembers.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Removed / Left Members (${removedMembers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("removed_members_header")
                    )
                    Text(
                        text = "Restore anytime without losing ledger history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(removedMembers, key = { it.memberId }) { member ->
                GroupMemberCard(
                    detail = detail,
                    currentUserId = currentUserId,
                    currentUserPhotoDataUrl = currentUserPhotoDataUrl,
                    member = member,
                    membersById = membersById,
                    context = context,
                    onSettleDebt = onSettleDebt,
                    onWhatsAppNudge = onWhatsAppNudge,
                    onEditMemberClick = onEditMemberClick,
                    onRemoveMemberClick = onRemoveMemberClick,
                    onRestoreMemberClick = onRestoreMemberClick
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun GroupMemberCard(
    detail: GroupDetailState,
    currentUserId: String,
    currentUserPhotoDataUrl: String? = null,
    member: GroupMember,
    membersById: Map<String, GroupMember>,
    context: android.content.Context,
    onSettleDebt: (PairwiseDebt) -> Unit,
    onWhatsAppNudge: (PairwiseDebt) -> Unit,
    onEditMemberClick: (GroupMember) -> Unit,
    onRemoveMemberClick: (GroupMember) -> Unit,
    onRestoreMemberClick: (GroupMember) -> Unit
) {
    val breakdown = detail.cycleSummary.breakdowns[member.memberId]
    val closing = breakdown?.closingPaise ?: 0L
    val opening = breakdown?.openingPaise ?: 0L
    val paid = breakdown?.paidInMonthPaise ?: 0L
    val share = breakdown?.shareInMonthPaise ?: 0L
    val settledPaid = breakdown?.settlementsPaidPaise ?: 0L
    val settledRecv = breakdown?.settlementsReceivedPaise ?: 0L
    val adjustments = breakdown?.adjustmentsPaise ?: 0L
    val debtForMember = detail.simplifiedDebts.firstOrNull { it.fromMemberId == member.memberId }
    val memberPhoto = resolveMemberPhotoUrl(member, currentUserId, currentUserPhotoDataUrl)

    PanguCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    photoDataUrl = memberPhoto,
                    displayName = member.name,
                    email = member.email,
                    size = 48.dp,
                    testTag = "member_avatar_${member.memberId}"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(member.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when {
                            !member.active -> "Removed • ID: ${member.memberId}"
                            member.uid.isBlank() -> "Manual member • awaiting verified email sign-in • ID: ${member.memberId}"
                            else -> "Account linked • ID: ${member.memberId}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!member.active) {
                        Text("Removed — historical records retained", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = buildString {
                            append(if (member.phone.isNotBlank()) PanguIntentHelper.formatDisplayIndianPhone(member.phone) else "No +91 phone")
                            append(" • ")
                            append(member.email.ifBlank { "No email" })
                            append("\n")
                            append(member.upiId.ifBlank { "No UPI ID" })
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PanguAmountText(
                    text = com.example.domain.accounting.PanguCurrency.format(closing, detail.group.currency, showPlusSign = true),
                    style = MaterialTheme.typography.titleMedium,
                    color = when {
                        closing > 0L -> panguCreditFg()
                        closing < 0L -> panguDeficitFg()
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Open: ${com.example.domain.accounting.PanguCurrency.format(opening, detail.group.currency, true)}", style = MaterialTheme.typography.labelSmall)
                Text("Paid: ${com.example.domain.accounting.PanguCurrency.format(paid, detail.group.currency)}", style = MaterialTheme.typography.labelSmall)
                Text("Share: ${com.example.domain.accounting.PanguCurrency.format(share, detail.group.currency)}", style = MaterialTheme.typography.labelSmall)
            }
            if (settledPaid != 0L || settledRecv != 0L || adjustments != 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("S.Paid: ${com.example.domain.accounting.PanguCurrency.format(settledPaid, detail.group.currency)}", style = MaterialTheme.typography.labelSmall)
                    Text("S.Recv: ${com.example.domain.accounting.PanguCurrency.format(settledRecv, detail.group.currency)}", style = MaterialTheme.typography.labelSmall)
                    Text("Adj: ${com.example.domain.accounting.PanguCurrency.format(adjustments, detail.group.currency, true)}", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (member.email.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        val statement = buildString {
                            appendLine("Pangu (பங்கு) member statement")
                            appendLine("Group: ${detail.group.name}")
                            appendLine("Cycle: ${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)} (${detail.viewingCycleId})")
                            appendLine("Member: ${member.name}")
                            appendLine()
                            appendLine("Opening balance: ${com.example.domain.accounting.PanguCurrency.format(opening, detail.group.currency, true)}")
                            appendLine("Paid during cycle: ${com.example.domain.accounting.PanguCurrency.format(paid, detail.group.currency)}")
                            appendLine("Actual expense share: ${com.example.domain.accounting.PanguCurrency.format(share, detail.group.currency)}")
                            appendLine("Settlements paid: ${com.example.domain.accounting.PanguCurrency.format(settledPaid, detail.group.currency)}")
                            appendLine("Settlements received: ${com.example.domain.accounting.PanguCurrency.format(settledRecv, detail.group.currency)}")
                            appendLine("Adjustments / late entries: ${com.example.domain.accounting.PanguCurrency.format(adjustments, detail.group.currency, true)}")
                            appendLine("Closing balance: ${com.example.domain.accounting.PanguCurrency.format(closing, detail.group.currency, true)}")
                            appendLine()
                            appendLine("Mobile: ${member.phone.ifBlank { "Not provided" }}")
                            appendLine("UPI ID: ${member.upiId.ifBlank { "Not provided" }}")
                            appendLine()
                            append("This statement is generated from the Pangu group ledger. Please contact the group members if anything needs correction.")
                        }
                        PanguIntentHelper.launchEmail(
                            context = context,
                            recipients = listOf(member.email),
                            subject = "Pangu statement - ${detail.group.name} - ${detail.viewingCycleId}",
                            body = statement
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Email Member Statement")
                }
            }

            if (member.active) {
                TextButton(
                    onClick = { onEditMemberClick(member) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (member.uid == currentUserId) "Edit My Details" else "Edit Member Details")
                }
            }

            if (member.active) {
                TextButton(
                    onClick = { onRemoveMemberClick(member) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (member.uid == currentUserId) "Leave Group" else "Remove Member")
                }
            } else {
                FilledTonalButton(
                    onClick = { onRestoreMemberClick(member) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_member_${member.memberId}")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore Member")
                }
            }

            if (member.active && debtForMember != null) {
                val receiverName = membersById[debtForMember.toMemberId]?.name ?: debtForMember.toMemberId
                Button(
                    onClick = { onSettleDebt(debtForMember) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Settle ${com.example.domain.accounting.PanguCurrency.format(debtForMember.amountPaise, detail.group.currency)} with $receiverName")
                }
                val receiver = membersById[debtForMember.toMemberId]
                if (!receiver?.upiId.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            val uri = PanguIntentHelper.buildUpiPayUri(
                                upiId = receiver!!.upiId,
                                payeeName = receiver.name,
                                amountPaise = debtForMember.amountPaise,
                                txnRef = "PANGU-${detail.group.id.take(8)}-${member.memberId.take(8)}",
                                note = "${detail.group.name} settlement"
                            )
                            PanguIntentHelper.launchUpiPayment(context, uri)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pay ${com.example.domain.accounting.PanguCurrency.format(debtForMember.amountPaise, detail.group.currency)} via UPI")
                    }
                }
                FilledTonalButton(
                    onClick = { onWhatsAppNudge(debtForMember) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = PanguWhatsAppGreen.copy(alpha = 0.16f),
                        contentColor = PanguWhatsAppGreen
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nudge ${member.name} to pay $receiverName (${com.example.domain.accounting.PanguCurrency.format(abs(debtForMember.amountPaise), detail.group.currency)})")
                }
            }
        }
    }
}

@Composable
private fun GroupChatTab(
    detail: GroupDetailState,
    currentUserId: String,
    currentUserPhotoDataUrl: String? = null,
    membersById: Map<String, GroupMember> = emptyMap(),
    onSendMessage: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (detail.messages.isEmpty()) {
                item {
                    PanguCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Group chat & automatic CARRY_FORWARD rollover cards appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(detail.messages, key = { it.id }) { msg ->
                    when (msg.type) {
                        "CARRY_FORWARD" -> {
                            PanguCard(
                                containerColor = panguExcessBg(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = panguExcessFg(), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "CARRY_FORWARD ROLLOVER CARD",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = panguExcessFg(),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = msg.body,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        "SETTLEMENT_UPDATE", "EXPENSE_UPDATE", "LATE_EXPENSE_ADJUSTMENT", "SETTLEMENT_ADJUSTMENT" -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${msg.senderName}: ${msg.body}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        else -> {
                            val isMe = msg.senderId == currentUserId
                            val senderMember = remember(membersById, msg.senderId) {
                                membersById.values.firstOrNull { it.uid == msg.senderId || it.memberId == msg.senderId }
                            }
                            val senderPhoto = resolveMemberPhotoUrl(senderMember, currentUserId, currentUserPhotoDataUrl)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                if (!isMe) {
                                    UserAvatar(
                                        photoDataUrl = senderPhoto,
                                        displayName = msg.senderName.ifBlank { senderMember?.name.orEmpty() },
                                        email = senderMember?.email.orEmpty(),
                                        size = 28.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        if (!isMe) {
                                            Text(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = msg.body,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Row
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Message group…") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
