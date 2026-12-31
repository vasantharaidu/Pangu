package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import com.example.data.model.EXPENSE_CATEGORIES
import com.example.util.SmartCategoryEngine
import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.SettlementEngine
import com.example.domain.accounting.SettlementVarianceType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.PanguCreditGreen
import com.example.ui.theme.PanguCreditGreenContainer
import com.example.ui.theme.PanguDeficitCoral
import com.example.ui.theme.PanguDeficitCoralContainer
import com.example.ui.theme.PanguExcessIndigo
import com.example.ui.theme.PanguExcessIndigoContainer
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.example.ui.theme.PanguWhatsAppGreen
import com.example.util.PanguIntentHelper
import com.example.util.ParsedUpiPayment
import java.util.UUID

/**
 * Variable UPI Settlement Bottom Sheet:
 * - Pre-fills `expectedAmountPaise` while letting the payer edit `actualPaidPaise`
 * - Shows live tabular (`tnum`) variance preview banner (Exact / Deficit / Excess)
 * - Strictly records `PENDING_CONFIRMATION` (never marks `CONFIRMED` just for opening `upi://pay`)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariableSettlementSheet(
    groupName: String,
    fromMember: GroupMember,
    toMember: GroupMember,
    expectedAmountPaise: Long,
    onDismiss: () -> Unit,
    onRecordPending: (
        actualPaidPaise: Long,
        paymentMethod: String,
        upiId: String,
        upiTxnId: String,
        note: String,
        launchUpiIntent: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var actualPaidInput by remember(expectedAmountPaise) {
        mutableStateOf(PaiseFormatter.toEditableRupees(expectedAmountPaise))
    }
    var upiIdInput by remember(toMember.upiId) { mutableStateOf(toMember.upiId) }
    var noteInput by remember { mutableStateOf("Pangu settlement • $groupName") }
    var upiTxnIdInput by remember {
        mutableStateOf("PGU${System.currentTimeMillis().toString().takeLast(8)}${UUID.randomUUID().toString().take(4).uppercase()}")
    }

    val parsedActualPaise = PaiseFormatter.parseRupeesToPaise(actualPaidInput)
    val liveVariance = if (parsedActualPaise != null && parsedActualPaise >= 0L) {
        SettlementEngine.computeSettlementVariance(expectedAmountPaise, parsedActualPaise)
    } else null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Variable UPI Settlement",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${fromMember.name} → ${toMember.name}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Simplified expected debt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PanguAmountText(
                        text = PaiseFormatter.formatInr(expectedAmountPaise),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedTextField(
                value = actualPaidInput,
                onValueChange = { actualPaidInput = it },
                label = { Text("Actual Paid Amount (₹)") },
                prefix = { Text("₹ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                supportingText = {
                    Text("Edit to pay partial (deficit) or extra advance (excess)")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settlement_actual_amount_input")
            )

            // Live Tabular Variance Preview Banner
            if (liveVariance != null) {
                val (bg, fg, icon) = when (liveVariance.varianceType) {
                    SettlementVarianceType.EXACT -> Triple(
                        PanguCreditGreenContainer, PanguCreditGreen, Icons.Rounded.CheckCircle
                    )
                    SettlementVarianceType.DEFICIT -> Triple(
                        PanguDeficitCoralContainer, PanguDeficitCoral, Icons.Rounded.WarningAmber
                    )
                    SettlementVarianceType.EXCESS -> Triple(
                        PanguExcessIndigoContainer, PanguExcessIndigo, Icons.Rounded.Info
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settlement_variance_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = liveVariance.varianceType.name,
                            tint = fg,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        PanguAmountText(
                            text = liveVariance.previewBannerText,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                            maxLines = 3
                        )
                    }
                }
            }

            OutlinedTextField(
                value = upiIdInput,
                onValueChange = { upiIdInput = it },
                label = { Text("Receiver UPI ID (pa=)") },
                placeholder = { Text("e.g., karthik@okhdfcbank") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settlement_upi_id_input")
            )

            OutlinedTextField(
                value = upiTxnIdInput,
                onValueChange = { upiTxnIdInput = it },
                label = { Text("Unique Transaction Ref (Dedup Guard)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Launching UPI records this payment as PENDING_CONFIRMATION. Balances update only after a member confirms receipt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val canSubmit = parsedActualPaise != null && parsedActualPaise > 0L && upiTxnIdInput.trim().length >= 4

            Button(
                onClick = {
                    val paid = parsedActualPaise ?: return@Button
                    val upi = upiIdInput.trim()
                    if (upi.isNotBlank()) {
                        val uri = PanguIntentHelper.buildUpiPayUri(
                            upiId = upi,
                            payeeName = toMember.name,
                            amountPaise = paid,
                            txnRef = upiTxnIdInput.trim(),
                            note = noteInput
                        )
                        PanguIntentHelper.launchUpiPayment(context, uri)
                    }
                    onRecordPending(paid, "UPI", upi, upiTxnIdInput.trim(), noteInput, true)
                },
                enabled = canSubmit && upiIdInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("launch_upi_settlement_button")
            ) {
                Icon(Icons.Rounded.Payment, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Pay via UPI (Mark Pending)")
            }

            OutlinedButton(
                onClick = {
                    val paid = parsedActualPaise ?: return@OutlinedButton
                    onRecordPending(paid, "MANUAL", upiIdInput.trim(), upiTxnIdInput.trim(), noteInput, false)
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("record_manual_pending_button")
            ) {
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Record Manual Settlement (Pending)")
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * Pre-send preview dialog for +91 WhatsApp Nudge reminders.
 */
@Composable
fun WhatsAppPreviewDialog(
    groupName: String,
    cycleId: String,
    debtorName: String,
    debtorRawPhone: String,
    receiverName: String,
    carriedForwardPaise: Long,
    currentMonthDeltaPaise: Long,
    netPayablePaise: Long,
    receiverUpiId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var phoneInput by remember(debtorRawPhone) { mutableStateOf(debtorRawPhone) }
    val normalizedPhone = PanguIntentHelper.normalizeIndianPhone(phoneInput)
    val previewMessage = remember(
        groupName, cycleId, debtorName, receiverName,
        carriedForwardPaise, currentMonthDeltaPaise, netPayablePaise, receiverUpiId
    ) {
        PanguIntentHelper.buildWhatsAppReminderText(
            groupName = groupName,
            cycleId = cycleId,
            debtorName = debtorName,
            receiverName = receiverName,
            carriedForwardPaise = carriedForwardPaise,
            currentMonthDeltaPaise = currentMonthDeltaPaise,
            netPayablePaise = netPayablePaise,
            receiverUpiId = receiverUpiId
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WhatsApp Nudge Preview") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Indian Mobile Number (+91)") },
                    placeholder = { Text("98765 43210") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = {
                        Text(
                            text = if (normalizedPhone != null) {
                                "Normalized: https://wa.me/$normalizedPhone"
                            } else {
                                "Invalid 10-digit number — will use Android Share fallback"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_phone_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    PanguIntentHelper.launchWhatsAppReminder(
                        context = context,
                        rawPhone = phoneInput,
                        messageText = previewMessage
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PanguWhatsAppGreen,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("send_whatsapp_nudge_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send on WhatsApp")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Bottom sheet for creating a new expense OR correcting an existing expense (all-member edit with mandatory reason).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditorSheet(
    members: List<GroupMember>,
    existingExpense: PanguExpense? = null,
    defaultPaidByMemberId: String,
    initialExpenseDateMillis: Long = System.currentTimeMillis(),
    requiresPeerApproval: Boolean = false,
    historyCategoryByTitle: Map<String, String> = emptyMap(),
    closedCycles: Set<String> = emptySet(),
    activeCycleId: String = "",
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        category: String,
        amountPaise: Long,
        paidByMemberId: String,
        splitType: String,
        splitsPaise: Map<String, Long>,
        notes: String,
        correctionReason: String,
        expenseDateMillis: Long
    ) -> Unit
) {
    val isCorrection = existingExpense != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember { mutableStateOf(existingExpense?.title.orEmpty()) }
    var amountInput by remember {
        mutableStateOf(
            if (existingExpense != null) PaiseFormatter.toEditableRupees(existingExpense.amountPaise) else ""
        )
    }
    var category by remember { mutableStateOf(existingExpense?.category ?: EXPENSE_CATEGORIES.first()) }
    var categoryManuallyPicked by remember { mutableStateOf(isCorrection) }
    var autoCategorySource by remember { mutableStateOf<String?>(null) }
    var paidBy by remember { mutableStateOf(existingExpense?.paidByMemberId ?: defaultPaidByMemberId) }
    var splitType by remember { mutableStateOf(existingExpense?.splitType ?: "EQUAL") }
    var notes by remember { mutableStateOf(existingExpense?.notes.orEmpty()) }
    var reason by remember { mutableStateOf("") }
    var showSplitDetails by remember { mutableStateOf(isCorrection || splitType != "EQUAL") }
    var showNotesField by remember { mutableStateOf(isCorrection || notes.isNotBlank()) }
    var showUpiScanner by remember { mutableStateOf(false) }
    var scannedUpi by remember { mutableStateOf<ParsedUpiPayment?>(null) }
    val context = LocalContext.current
    var expenseDateMillis by remember(existingExpense, initialExpenseDateMillis) {
        mutableStateOf(
            existingExpense?.expenseDateMillis
                ?: existingExpense?.createdAt?.toDate()?.time
                ?: initialExpenseDateMillis
        )
    }
    val smartSuggestion = remember(title, notes, historyCategoryByTitle) {
        SmartCategoryEngine.suggest(title = title, notes = notes, historyCategoryByTitle = historyCategoryByTitle)
    }
    LaunchedEffect(smartSuggestion) {
        if (smartSuggestion != null && !categoryManuallyPicked) {
            category = smartSuggestion.category
            autoCategorySource = if (smartSuggestion.confidence == "HISTORY") "Learned" else "Auto"
        } else if (smartSuggestion == null && !categoryManuallyPicked) {
            autoCategorySource = null
        }
    }

    val selectedMembers = remember {
        mutableStateListOf<String>().apply {
            val initial = existingExpense?.parsedSplitsPaise()?.keys?.toList()
                ?.takeIf { it.isNotEmpty() }
                ?: members.map { it.memberId }
            addAll(initial)
        }
    }

    val exactInputs = remember {
        mutableStateMapOf<String, String>().apply {
            val existingSplits = existingExpense?.parsedSplitsPaise().orEmpty()
            members.forEach { m ->
                val v = existingSplits[m.memberId]
                put(m.memberId, if (v != null && v > 0L) PaiseFormatter.toEditableRupees(v) else "")
            }
        }
    }

    val percentageInputs = remember {
        mutableStateMapOf<String, String>().apply {
            val existingAmount = existingExpense?.amountPaise ?: 0L
            val existingSplits = existingExpense?.parsedSplitsPaise().orEmpty()
            members.forEach { member ->
                val share = existingSplits[member.memberId] ?: 0L
                val percent = if (existingAmount > 0L && share > 0L) {
                    BigDecimal.valueOf(share).multiply(BigDecimal("100"))
                        .divide(BigDecimal.valueOf(existingAmount), 2, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString()
                } else ""
                put(member.memberId, percent)
            }
        }
    }

    var exactResidualMemberId by remember {
        mutableStateOf(
            if (isCorrection) null else selectedMembers.lastOrNull()?.takeIf { selectedMembers.size >= 2 }
        )
    }

    fun applyExactResidual(targetTotalPaise: Long?, residualId: String? = exactResidualMemberId) {
        if (residualId == null || residualId !in selectedMembers) return
        if (targetTotalPaise == null || targetTotalPaise <= 0L) {
            exactInputs[residualId] = ""
            return
        }
        val otherSum = selectedMembers
            .filter { it != residualId }
            .sumOf { PaiseFormatter.parseRupeesToPaise(exactInputs[it].orEmpty()) ?: 0L }
        val residual = targetTotalPaise - otherSum
        exactInputs[residualId] = if (residual > 0L) PaiseFormatter.toEditableRupees(residual) else ""
    }

    val totalPaise = PaiseFormatter.parseRupeesToPaise(amountInput)
    val computedSplits: Map<String, Long>? = remember(
        totalPaise, splitType, selectedMembers.toList(), exactInputs.toMap(), percentageInputs.toMap()
    ) {
        if (totalPaise == null || totalPaise <= 0L) return@remember null
        when (splitType) {
            "EQUAL" -> if (selectedMembers.isEmpty()) null else PaiseFormatter.splitEqually(totalPaise, selectedMembers.toList())
            "PERCENTAGE" -> {
                val percentages = percentageInputs.mapNotNull { (memberId, raw) ->
                    val percent = runCatching { BigDecimal(raw.trim().removeSuffix("%")) }.getOrNull()
                    if (percent != null && percent > BigDecimal.ZERO) memberId to percent else null
                }.toMap()
                val sum = percentages.values.fold(BigDecimal.ZERO, BigDecimal::add)
                if (percentages.isNotEmpty() && sum.compareTo(BigDecimal("100")) == 0) {
                    runCatching { PaiseFormatter.splitByPercentages(totalPaise, percentages) }.getOrNull()
                } else null
            }
            else -> {
                val map = linkedMapOf<String, Long>()
                members.forEach { member ->
                    if (member.memberId in selectedMembers) {
                        val share = PaiseFormatter.parseRupeesToPaise(exactInputs[member.memberId].orEmpty()) ?: 0L
                        if (share > 0L) map[member.memberId] = share
                    }
                }
                if (map.isNotEmpty() && map.values.sum() == totalPaise) map else null
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isCorrection) "Correct Expense (Audited)" else "Add Group Expense",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!isCorrection) {
                    OutlinedButton(
                        onClick = { showUpiScanner = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scan_upi_expense_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Scan UPI QR",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (scannedUpi != null) "Rescan" else "Scan UPI")
                    }
                }
            }

            if (isCorrection && requiresPeerApproval) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_peer_approval_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Confirmation required",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Submitting an edit sends a confirmation request. Expenses & balances stay unchanged until confirmed by another member (original payer, group admin, or any other active member apart from you).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            val currentScanned = scannedUpi
            if (currentScanned != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PanguCreditGreenContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanned_upi_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "UPI scanned",
                                    tint = PanguCreditGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = currentScanned.payeeName.ifBlank { "UPI Payee" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PanguCreditGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = currentScanned.upiId,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            androidx.compose.material3.IconButton(
                                onClick = { scannedUpi = null },
                                modifier = Modifier.testTag("clear_scanned_upi_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear scanned UPI",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val statusText = when {
                            !currentScanned.isInr -> "Currency ${currentScanned.currency} detected — verify INR amount below."
                            currentScanned.amountPaise != null ->
                                "Amount captured: ${PaiseFormatter.formatInr(currentScanned.amountPaise)}. Review split below."
                            else ->
                                "No fixed amount in QR — enter the Amount Paid below to split with members."
                        }
                        PanguAmountText(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2
                        )

                        if (totalPaise != null && totalPaise > 0L) {
                            OutlinedButton(
                                onClick = {
                                    val safeRef = currentScanned.transactionRef.ifBlank {
                                        "PGU${System.currentTimeMillis().toString().takeLast(8)}"
                                    }
                                    val safeUri = PanguIntentHelper.buildUpiPayUri(
                                        upiId = currentScanned.upiId,
                                        payeeName = currentScanned.payeeName.ifBlank { currentScanned.upiId },
                                        amountPaise = totalPaise,
                                        txnRef = safeRef,
                                        note = title.ifBlank { currentScanned.transactionNote.ifBlank { "Pangu expense" } }
                                    )
                                    PanguIntentHelper.launchUpiPayment(context, safeUri)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("pay_scanned_upi_button")
                            ) {
                                Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pay ${PaiseFormatter.formatInr(totalPaise)} via UPI App")
                            }
                        }
                    }
                }
            }

            // Row 1: Amount + compact Date picker pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { next ->
                        amountInput = next
                        if (splitType == "EXACT") {
                            applyExactResidual(PaiseFormatter.parseRupeesToPaise(next))
                        }
                    },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expense_amount_input")
                )
                if (!isCorrection) {
                    val shortDate = remember(expenseDateMillis) {
                        SimpleDateFormat("dd MMM", Locale.getDefault()).format(java.util.Date(expenseDateMillis))
                    }
                    OutlinedButton(
                        onClick = {
                            val selected = Calendar.getInstance().apply { timeInMillis = expenseDateMillis }
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    expenseDateMillis = Calendar.getInstance().apply {
                                        set(year, month, day, 12, 0, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                },
                                selected.get(Calendar.YEAR),
                                selected.get(Calendar.MONTH),
                                selected.get(Calendar.DAY_OF_MONTH)
                            ).apply {
                                datePicker.maxDate = System.currentTimeMillis()
                            }.show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(56.dp)
                            .testTag("expense_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Pick expense date",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(shortDate, maxLines = 1)
                    }
                }
            }

            // Show closed-month adjustment note ONLY when picked date is actually in a closed cycle
            if (!isCorrection) {
                val pickedCycle = remember(expenseDateMillis) {
                    SimpleDateFormat("yyyy-MM", Locale.US).format(java.util.Date(expenseDateMillis))
                }
                if (pickedCycle in closedCycles && pickedCycle != activeCycleId) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${MonthlyRolloverManager.formatCycleLabel(pickedCycle)} is closed — Pangu will post an adjustment to the active month.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Row 2: Description (triggers live smart category detection)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Description") },
                placeholder = { Text("e.g., Chai, Nilgiris, Auto, EB Bill") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_title_input")
            )

            // Row 3: Smart Category in a single scrollable row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    if (autoCategorySource != null && !categoryManuallyPicked) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = autoCategorySource.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
                if (smartSuggestion != null && categoryManuallyPicked && smartSuggestion.category != category) {
                    TextButton(
                        onClick = {
                            category = smartSuggestion.category
                            categoryManuallyPicked = false
                            autoCategorySource = if (smartSuggestion.confidence == "HISTORY") "Learned" else "Auto"
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("apply_smart_category_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Use ${smartSuggestion.category}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(EXPENSE_CATEGORIES) { cat ->
                    val emoji = SmartCategoryEngine.emojiForCategory(cat)
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            category = cat
                            categoryManuallyPicked = true
                            autoCategorySource = null
                        },
                        label = { Text("$emoji $cat", maxLines = 1) },
                        modifier = Modifier.testTag("category_chip_${cat.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    )
                }
            }

            // Row 4: Paid By in a single scrollable row
            Text("Paid By", style = MaterialTheme.typography.labelLarge)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(members, key = { it.memberId }) { m ->
                    FilterChip(
                        selected = paidBy == m.memberId,
                        onClick = { paidBy = m.memberId },
                        label = { Text(m.name, maxLines = 1) },
                        modifier = Modifier.testTag("paid_by_chip_${m.memberId}")
                    )
                }
            }

            // Row 5: Collapsible Split Summary card (keeps default sheet fitting on 1 screen)
            val splitSummaryLabel = when {
                splitType == "EQUAL" -> {
                    val count = selectedMembers.size.coerceAtLeast(1)
                    val each = if (totalPaise != null && totalPaise > 0L) {
                        " · ~${PaiseFormatter.formatInr(totalPaise / count)} each"
                    } else ""
                    "Split equally · $count member${if (count == 1) "" else "s"}$each"
                }
                splitType == "PERCENTAGE" -> "Custom percentage split"
                else -> "Exact amount split"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                onClick = { showSplitDetails = !showSplitDetails },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_split_details_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = splitSummaryLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (showSplitDetails) "Done" else "Change",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (showSplitDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showSplitDetails) "Hide split options" else "Customize split",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSplitDetails) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = splitType == "EQUAL",
                            onClick = { splitType = "EQUAL" },
                            label = { Text("Equal") }
                        )
                        FilterChip(
                            selected = splitType == "EXACT",
                            onClick = {
                                splitType = "EXACT"
                                if (exactResidualMemberId == null && !isCorrection && selectedMembers.size >= 2) {
                                    exactResidualMemberId = selectedMembers.lastOrNull()
                                }
                                applyExactResidual(totalPaise)
                            },
                            label = { Text("Exact (₹)") }
                        )
                        FilterChip(
                            selected = splitType == "PERCENTAGE",
                            onClick = { splitType = "PERCENTAGE" },
                            label = { Text("Percent (%)") }
                        )
                    }

                    if (splitType == "EQUAL") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            members.forEach { m ->
                                val included = m.memberId in selectedMembers
                                FilterChip(
                                    selected = included,
                                    onClick = {
                                        if (included && selectedMembers.size > 1) {
                                            selectedMembers.remove(m.memberId)
                                        } else if (!included) {
                                            selectedMembers.add(m.memberId)
                                        }
                                    },
                                    label = { Text(m.name) }
                                )
                            }
                        }
                    } else if (splitType == "PERCENTAGE") {
                        val percentSum = percentageInputs.values.mapNotNull {
                            runCatching { BigDecimal(it.trim().removeSuffix("%")) }.getOrNull()
                        }.fold(BigDecimal.ZERO, BigDecimal::add)
                        val remainingPercent = BigDecimal("100").subtract(percentSum)
                        Text(
                            text = if (remainingPercent.compareTo(BigDecimal.ZERO) == 0) {
                                "Percentages total 100.00%"
                            } else {
                                "Percentage remaining: ${remainingPercent.stripTrailingZeros().toPlainString()}%"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (remainingPercent.compareTo(BigDecimal.ZERO) == 0) PanguCreditGreen else PanguDeficitCoral
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Member",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Share (%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                members.forEachIndexed { idx, member ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = member.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = percentageInputs[member.memberId].orEmpty(),
                                            onValueChange = { percentageInputs[member.memberId] = it },
                                            placeholder = { Text("0") },
                                            suffix = { Text("%") },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                textAlign = TextAlign.End,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.width(104.dp)
                                        )
                                    }
                                    if (idx < members.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    }
                                }
                            }
                        }
                    } else {
                        val exactSum = selectedMembers.sumOf {
                            PaiseFormatter.parseRupeesToPaise(exactInputs[it].orEmpty()) ?: 0L
                        }
                        val hasTotal = totalPaise != null && totalPaise > 0L
                        val diff = (totalPaise ?: 0L) - exactSum
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    !hasTotal && exactSum > 0L -> "Shares total ${PaiseFormatter.formatInr(exactSum)}"
                                    !hasTotal -> "Enter total above or type member amounts"
                                    diff == 0L -> "Balanced (${PaiseFormatter.formatInr(exactSum)})"
                                    diff > 0L -> "Remaining: ${PaiseFormatter.formatInr(diff)}"
                                    else -> "Over by ${PaiseFormatter.formatInr(-diff)}"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = when {
                                    !hasTotal -> MaterialTheme.colorScheme.onSurfaceVariant
                                    diff == 0L -> PanguCreditGreen
                                    else -> PanguDeficitCoral
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (!hasTotal && exactSum > 0L) {
                                TextButton(
                                    onClick = {
                                        amountInput = PaiseFormatter.toEditableRupees(exactSum)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("use_exact_sum_as_total_button")
                                ) {
                                    Text("Use ${PaiseFormatter.formatInr(exactSum)}", maxLines = 1)
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exact_split_table")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Member",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Amount (₹)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                members.forEachIndexed { idx, member ->
                                    val included = member.memberId in selectedMembers
                                    val isAutoResidual = included && exactResidualMemberId == member.memberId && hasTotal
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = included,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    if (member.memberId !in selectedMembers) {
                                                        selectedMembers.add(member.memberId)
                                                    }
                                                    exactResidualMemberId = if (selectedMembers.size >= 2) member.memberId else null
                                                    applyExactResidual(totalPaise, exactResidualMemberId)
                                                } else if (selectedMembers.size > 1) {
                                                    selectedMembers.remove(member.memberId)
                                                    exactInputs[member.memberId] = ""
                                                    if (exactResidualMemberId == member.memberId) {
                                                        exactResidualMemberId = selectedMembers.lastOrNull()
                                                            ?.takeIf { selectedMembers.size >= 2 }
                                                    }
                                                    applyExactResidual(totalPaise, exactResidualMemberId)
                                                }
                                            },
                                            modifier = Modifier.testTag("exact_member_toggle_${member.memberId}")
                                        )
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = member.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isAutoResidual) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (included) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isAutoResidual) {
                                                Surface(
                                                    shape = RoundedCornerShape(99.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "Auto",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = if (included) exactInputs[member.memberId].orEmpty() else "",
                                            onValueChange = { raw ->
                                                if (member.memberId !in selectedMembers) {
                                                    selectedMembers.add(member.memberId)
                                                }
                                                exactInputs[member.memberId] = raw
                                                val nextResidualId = if (exactResidualMemberId == member.memberId) {
                                                    selectedMembers.lastOrNull {
                                                        it != member.memberId && exactInputs[it].isNullOrBlank()
                                                    }
                                                } else if (exactResidualMemberId == null) {
                                                    selectedMembers.lastOrNull {
                                                        it != member.memberId && exactInputs[it].isNullOrBlank()
                                                    }
                                                } else {
                                                    exactResidualMemberId
                                                }
                                                exactResidualMemberId = nextResidualId
                                                applyExactResidual(totalPaise, nextResidualId)
                                            },
                                            placeholder = { Text("0") },
                                            prefix = { Text("₹") },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                textAlign = TextAlign.End,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .width(116.dp)
                                                .testTag("exact_member_amount_${member.memberId}")
                                        )
                                    }
                                    if (idx < members.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional Notes toggle (auto-shown when editing or populated via UPI scan)
            if (!showNotesField) {
                TextButton(
                    onClick = { showNotesField = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_note_toggle_button")
                ) {
                    Text("+ Add note (optional)")
                }
            } else {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isCorrection) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Correction Reason (Required for Audit Log)") },
                    placeholder = { Text("e.g., Added missing delivery fee from receipt") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_correction_reason_input")
                )
            }

            val canSave = title.isNotBlank() &&
                totalPaise != null && totalPaise > 0L &&
                computedSplits != null &&
                (!isCorrection || reason.isNotBlank())

            if (computedSplits != null && totalPaise != null && totalPaise > 0L) {
                val shareSummary = if (splitType == "EQUAL") {
                    val sampleShare = computedSplits.values.firstOrNull() ?: 0L
                    "Split equally: ${computedSplits.size} members • ~${PaiseFormatter.formatInr(sampleShare)} each"
                } else {
                    computedSplits.entries.joinToString(" • ") { (id, paise) ->
                        val name = members.firstOrNull { it.memberId == id }?.name ?: id
                        "$name: ${PaiseFormatter.formatInr(paise)}"
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PanguAmountText(
                        text = shareSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 3,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val paise = totalPaise ?: return@Button
                    val splits = computedSplits ?: return@Button
                    onSave(title.trim(), category, paise, paidBy, splitType, splits, notes.trim(), reason.trim(), expenseDateMillis)
                },
                enabled = canSave,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_expense_button")
            ) {
                Text(
                    when {
                        isCorrection && requiresPeerApproval -> "Submit Edit for Confirmation"
                        isCorrection -> "Save Correction & Log Diff"
                        else -> "Save Expense"
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showUpiScanner) {
        UpiQrScannerSheet(
            onDismiss = { showUpiScanner = false },
            onUpiScanned = { parsed ->
                showUpiScanner = false
                scannedUpi = parsed
                if (parsed.amountPaise != null && parsed.amountPaise > 0L) {
                    amountInput = PaiseFormatter.toEditableRupees(parsed.amountPaise)
                }
                if (title.isBlank()) {
                    title = parsed.suggestedTitle()
                }
                val suggestedCat = parsed.suggestedCategory(fallback = category)
                if (suggestedCat in EXPENSE_CATEGORIES) {
                    category = suggestedCat
                }
                val upiNote = parsed.suggestedNotes()
                if (upiNote.isNotBlank() && !notes.contains(parsed.upiId, ignoreCase = true)) {
                    notes = if (notes.isBlank()) upiNote else "$notes • $upiNote".take(280)
                    showNotesField = true
                }
                if (suggestedCat in EXPENSE_CATEGORIES && !categoryManuallyPicked) {
                    autoCategorySource = "UPI"
                }
            }
        )
    }
}

/**
 * Dialog to create a new collaborative group with initial members (+91 phones & UPI IDs).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, members: List<GroupMember>, cycleId: String, currency: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val currentCycle = remember { MonthlyRolloverManager.currentCycleId() }
    val prevCycle = remember { MonthlyRolloverManager.previousCycleId(currentCycle) }
    var selectedCycle by remember { mutableStateOf(currentCycle) }
    var selectedCurrency by remember { mutableStateOf("INR") }

    var memberName by remember { mutableStateOf("") }
    var memberPhone by remember { mutableStateOf("") }
    var memberEmail by remember { mutableStateOf("") }
    var memberUpi by remember { mutableStateOf("") }
    var bulkPhoneInput by remember { mutableStateOf("") }
    var bulkFeedback by remember { mutableStateOf<String?>(null) }
    val addedMembers = remember { mutableStateListOf<GroupMember>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Pangu Group") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group Name") },
                    placeholder = { Text("e.g., Velachery Flatmates") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Rent, groceries & utilities") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Starting Ledger Cycle", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedCycle == currentCycle,
                        onClick = { selectedCycle = currentCycle },
                        label = { Text(MonthlyRolloverManager.formatCycleLabel(currentCycle)) }
                    )
                    FilterChip(
                        selected = selectedCycle == prevCycle,
                        onClick = { selectedCycle = prevCycle },
                        label = { Text("${MonthlyRolloverManager.formatCycleLabel(prevCycle)} (Auto-Roll)") }
                    )
                }

                Text("Group Currency", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.example.domain.accounting.PanguCurrency.entries.forEach { currency ->
                        FilterChip(
                            selected = selectedCurrency == currency.code,
                            onClick = { selectedCurrency = currency.code },
                            label = { Text("${currency.symbol} ${currency.code}") },
                            modifier = Modifier.testTag("create_group_currency_${currency.code}")
                        )
                    }
                }

                Text("Quick Add from Phone Numbers", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = bulkPhoneInput,
                    onValueChange = {
                        bulkPhoneInput = it
                        if (bulkFeedback != null) bulkFeedback = null
                    },
                    label = { Text("Paste phone numbers (optional names)") },
                    placeholder = { Text("9876543210\nArun - +91 91234 56789") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_bulk_phones_input")
                )
                OutlinedButton(
                    onClick = {
                        val remaining = (49 - addedMembers.size).coerceAtLeast(0)
                        val result = com.example.util.PanguIntentHelper.parsePhoneMembersInput(
                            rawText = bulkPhoneInput,
                            existingPhones = addedMembers.map { it.phone },
                            maxAdd = remaining
                        )
                        result.members.forEach { parsed ->
                            addedMembers.add(
                                GroupMember(
                                    memberId = "mem_${UUID.randomUUID().toString().take(8)}",
                                    name = parsed.name,
                                    phone = parsed.phone,
                                    email = "",
                                    upiId = ""
                                )
                            )
                        }
                        bulkFeedback = buildString {
                            append("Added ${result.members.size}")
                            if (result.duplicatesSkipped > 0) append(" • ${result.duplicatesSkipped} duplicate(s) skipped")
                            if (result.invalidCount > 0) append(" • ${result.invalidCount} invalid skipped")
                        }
                        if (result.members.isNotEmpty()) bulkPhoneInput = ""
                    },
                    enabled = bulkPhoneInput.isNotBlank() && addedMembers.size < 49,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_add_phones_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Numbers")
                }
                if (bulkFeedback != null) {
                    Text(
                        text = bulkFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text("Or Add Member Manually", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = memberName,
                    onValueChange = { memberName = it },
                    label = { Text("Friend's Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = memberEmail,
                    onValueChange = { memberEmail = it },
                    label = { Text("Email address (optional — link later via invite)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = memberPhone,
                        onValueChange = { memberPhone = it },
                        label = { Text("+91 Phone") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = memberUpi,
                        onValueChange = { memberUpi = it },
                        label = { Text("UPI ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (memberName.isNotBlank() && memberPhone.isNotBlank()) {
                            addedMembers.add(
                                GroupMember(
                                    memberId = "mem_${UUID.randomUUID().toString().take(8)}",
                                    name = memberName.trim(),
                                    phone = memberPhone.trim(),
                                    email = memberEmail.trim().lowercase(),
                                    upiId = memberUpi.trim()
                                )
                            )
                            memberName = ""
                            memberPhone = ""
                            memberEmail = ""
                            memberUpi = ""
                        }
                    },
                    enabled = memberName.isNotBlank() && memberPhone.isNotBlank() && addedMembers.size < 49,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Member")
                }

                if (addedMembers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Members to add (${addedMembers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        addedMembers.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${m.name} • ${m.phone}${if (m.email.isNotBlank()) " • ${m.email}" else " • Phone only"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { addedMembers.remove(m) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove ${m.name}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(name.trim(), description.trim(), addedMembers.toList(), selectedCycle, selectedCurrency)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
