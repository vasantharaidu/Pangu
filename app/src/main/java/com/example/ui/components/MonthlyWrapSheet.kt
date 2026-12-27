package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.data.model.PanguLedgerAdjustment
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PanguCurrency
import androidx.compose.material.icons.rounded.Send
import androidx.compose.ui.graphics.toArgb
import com.example.domain.accounting.PairwiseDebt
import com.example.domain.accounting.SettlementEngine
import com.example.export.MonthlyWrapImageGenerator
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.PanguAnimatedButton
import com.example.ui.theme.PanguAnimatedOutlinedButton
import com.example.util.PanguIntentHelper
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Animated, shareable Monthly Wrap summary card capturing expenses, late entries, close-cycle
 * reversals, carry-forward openings, settlements, and verified member closing balances.
 */
@Composable
fun MonthlyWrapDialog(
    groupName: String,
    currencyCode: String,
    cycleId: String,
    expenses: List<PanguExpense>,
    members: List<GroupMember>,
    currentUserNetPaise: Long,
    cycleSummary: MonthlyCycleSummary? = null,
    cycleAdjustments: List<PanguLedgerAdjustment> = emptyList(),
    allAdjustments: List<PanguLedgerAdjustment> = emptyList(),
    storedMemberBalances: Map<String, Long> = emptyMap(),
    isActiveCycle: Boolean = true,
    simplifiedDebts: List<PairwiseDebt> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalPanguTheme.current
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val cardScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.88f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "wrap_scale"
    )

    val activeExpenses = remember(expenses, cycleId) {
        expenses.filter { !it.deleted && (it.cycleId.isBlank() || it.cycleId == cycleId) }
    }
    val totalPaise = remember(activeExpenses, cycleSummary) {
        cycleSummary?.totalSpendPaise ?: activeExpenses.sumOf { it.amountPaise }
    }
    val inCycleReversals = remember(cycleAdjustments) {
        cycleAdjustments.filter { it.type == "EXPENSE_REVERSAL" || it.type == "SETTLEMENT_CORRECTION" }
    }
    val laterCycleReversalsForThisCycle = remember(allAdjustments, cycleId) {
        allAdjustments.filter {
            it.type == "EXPENSE_REVERSAL" &&
                it.cycleId != cycleId &&
                it.originalCycleId == cycleId
        }
    }
    val reversalTotalPaise = remember(inCycleReversals) {
        inCycleReversals.sumOf { abs(it.amountPaise) }
    }
    val openingCarryNetMax = remember(cycleSummary) {
        cycleSummary?.openingBalancesPaise?.values?.filter { it > 0L }?.sum() ?: 0L
    }
    val hasStoredMismatch = remember(isActiveCycle, cycleSummary, storedMemberBalances) {
        if (!isActiveCycle || cycleSummary == null || storedMemberBalances.isEmpty()) false
        else {
            storedMemberBalances.filterValues { it != 0L } !=
                cycleSummary.closingBalancesPaise.filterValues { it != 0L }
        }
    }
    val membersById = remember(members) { members.associateBy { it.memberId } }

    val topCategories = remember(activeExpenses) {
        activeExpenses.groupBy { it.category.ifBlank { "General" } }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries.sortedByDescending { it.value }
            .take(4)
    }
    val topCategory = topCategories.firstOrNull()
    val topPayer = remember(activeExpenses, membersById) {
        activeExpenses.groupBy { it.paidByMemberId }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .maxByOrNull { it.value }
            ?.let { (id, amount) -> (membersById[id]?.name ?: "Member") to amount }
    }
    val biggestExpense = remember(activeExpenses) {
        activeExpenses.maxByOrNull { it.amountPaise }
    }
    val cycleLabel = remember(cycleId) { MonthlyRolloverManager.formatCycleLabel(cycleId) }
    val fmt = { amount: Long -> PanguCurrency.format(amount, currencyCode) }
    val fmtSigned = { amount: Long -> PanguCurrency.format(amount, currencyCode, showPlusSign = true) }

    val netLabel = when {
        currentUserNetPaise > 0L -> "You get back ${fmt(currentUserNetPaise)}"
        currentUserNetPaise < 0L -> "You owe ${fmt(-currentUserNetPaise)}"
        else -> "All settled up!"
    }

    val memberClosingRows = remember(cycleSummary, membersById) {
        cycleSummary?.closingBalancesPaise?.entries
            ?.sortedByDescending { abs(it.value) }
            ?.map { (mId, bal) -> (membersById[mId]?.name ?: mId) to bal }
            .orEmpty()
    }

    val effectiveDebts = remember(simplifiedDebts, cycleSummary) {
        if (simplifiedDebts.isNotEmpty()) simplifiedDebts
        else if (cycleSummary != null) {
            runCatching { SettlementEngine.simplifyDebts(cycleSummary.closingBalancesPaise) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    val wrapCardData = remember(
        groupName, currencyCode, cycleId, activeExpenses, members,
        cycleSummary, cycleAdjustments, allAdjustments, effectiveDebts,
        theme.swatchPrimary, theme.swatchAccent
    ) {
        MonthlyWrapImageGenerator.buildWrapCardData(
            groupName = groupName,
            currencyCode = currencyCode,
            cycleId = cycleId,
            expenses = activeExpenses,
            members = members,
            cycleSummary = cycleSummary,
            cycleAdjustments = cycleAdjustments,
            allAdjustments = allAdjustments,
            simplifiedDebts = effectiveDebts,
            primaryArgb = theme.swatchPrimary.toArgb(),
            secondaryArgb = theme.swatchAccent.toArgb()
        )
    }

    val shareText = remember(
        groupName, cycleLabel, totalPaise, activeExpenses.size, topCategory, topPayer,
        biggestExpense, netLabel, cycleSummary, inCycleReversals,
        laterCycleReversalsForThisCycle, effectiveDebts, membersById
    ) {
        buildString {
            appendLine("✨ Pangu Monthly Wrap — $groupName ($cycleLabel)")
            appendLine("Total Spend: ${fmt(totalPaise)} (${activeExpenses.size} expenses)")
            if (cycleSummary != null && cycleSummary.totalConfirmedSettlementsPaise > 0L) {
                appendLine("Confirmed Settled: ${fmt(cycleSummary.totalConfirmedSettlementsPaise)}")
            }
            if (effectiveDebts.isNotEmpty()) {
                appendLine("Settlement Plan:")
                effectiveDebts.take(5).forEach { d ->
                    val from = membersById[d.fromMemberId]?.name ?: d.fromMemberId
                    val to = membersById[d.toMemberId]?.name ?: d.toMemberId
                    appendLine("• $from → $to: ${fmt(d.amountPaise)}")
                }
            } else {
                appendLine("All settled up! 🎉")
            }
            append("Tracked with Pangu • Split fair. Settle fast.")
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0C101A),
            border = BorderStroke(1.5.dp, theme.swatchPrimary.copy(alpha = 0.55f)),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .testTag("monthly_wrap_card")
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(
                                theme.swatchPrimary.copy(alpha = 0.34f),
                                Color(0xFF0B101D),
                                theme.swatchAccent.copy(alpha = 0.24f)
                            )
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "MONTHLY WRAP",
                                color = Color(0xFFFBBF24),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.6.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close Monthly Wrap",
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = groupName,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "$cycleLabel • ${activeExpenses.size} expenses",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.sp
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Cycle Spend ($cycleLabel)",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 12.sp
                            )
                            PanguAmountText(
                                text = fmt(totalPaise),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            if (cycleSummary != null && cycleSummary.lateSpendPaise > 0L) {
                                Text(
                                    text = "${fmt(cycleSummary.regularSpendPaise)} current + ${fmt(cycleSummary.lateSpendPaise)} late entries",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (openingCarryNetMax > 0L) {
                                Text(
                                    text = "Opening carry-forward volume: ${fmt(openingCarryNetMax)}",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (cycleSummary != null && cycleSummary.totalConfirmedSettlementsPaise > 0L) {
                                Text(
                                    text = "Confirmed settlements: ${fmt(cycleSummary.totalConfirmedSettlementsPaise)}",
                                    color = Color(0xFF34D399),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (inCycleReversals.isNotEmpty()) {
                                Text(
                                    text = "Close-cycle reversals / corrections: ${inCycleReversals.size} (${fmt(reversalTotalPaise)})",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (laterCycleReversalsForThisCycle.isNotEmpty()) {
                                val nextCyclesText = laterCycleReversalsForThisCycle
                                    .map { MonthlyRolloverManager.formatCycleLabel(it.cycleId) }
                                    .distinct()
                                    .joinToString(", ")
                                Text(
                                    text = "${laterCycleReversalsForThisCycle.size} entry reversed later in $nextCyclesText",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (hasStoredMismatch) {
                                Text(
                                    text = "Note: stored summary balance differs — verified double-entry figures shown below.",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Your Net Closing (incl. carry-forward): $netLabel",
                                color = when {
                                    currentUserNetPaise > 0L -> Color(0xFF34D399)
                                    currentUserNetPaise < 0L -> Color(0xFFF87171)
                                    else -> Color(0xFF93C5FD)
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WrapStatTile(
                            label = "Top Category",
                            value = topCategory?.key ?: "—",
                            sub = topCategory?.let { fmt(it.value) } ?: "",
                            modifier = Modifier.weight(1f)
                        )
                        WrapStatTile(
                            label = "Top Payer",
                            value = topPayer?.first ?: "—",
                            sub = topPayer?.let { fmt(it.second) } ?: "",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (biggestExpense != null) {
                        WrapStatTile(
                            label = "Biggest Single Expense",
                            value = biggestExpense.title,
                            sub = fmt(biggestExpense.amountPaise),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (memberClosingRows.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Member Closing Balances ($cycleLabel)",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                memberClosingRows.forEach { (name, bal) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(name, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
                                        PanguAmountText(
                                            text = if (bal == 0L) "Settled" else fmtSigned(bal),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                bal > 0L -> Color(0xFF34D399)
                                                bal < 0L -> Color(0xFFF87171)
                                                else -> Color(0xFF93C5FD)
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (topCategories.isNotEmpty() && totalPaise > 0L) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Category Breakdown",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val palette = listOf(
                                theme.swatchPrimary,
                                theme.swatchAccent,
                                Color(0xFF34D399),
                                Color(0xFFFBBF24)
                            )
                            topCategories.forEachIndexed { idx, (cat, amount) ->
                                val barFill = (amount.toFloat() / totalPaise.toFloat()).coerceIn(0.03f, 1f)
                                val pct = ((amount.toDouble() * 100.0) / totalPaise.toDouble()).roundToInt()
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                                        Text(
                                            "${fmt(amount)} ($pct%)",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barFill)
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(palette[idx % palette.size])
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (effectiveDebts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = theme.swatchAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, theme.swatchAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Settlement Plan (${effectiveDebts.size})",
                                    color = Color(0xFF5EEAD4),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                effectiveDebts.forEach { debt ->
                                    val fromName = membersById[debt.fromMemberId]?.name ?: debt.fromMemberId
                                    val toName = membersById[debt.toMemberId]?.name ?: debt.toMemberId
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "$fromName → $toName",
                                            color = Color.White.copy(alpha = 0.92f),
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        PanguAmountText(
                                            text = fmt(debt.amountPaise),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFFBBF24),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PanguAnimatedButton(
                        onClick = {
                            runCatching {
                                val imageUri = MonthlyWrapImageGenerator.exportWrapImage(context, wrapCardData)
                                val ok = PanguIntentHelper.launchShareImageWhatsApp(
                                    context = context,
                                    imageUri = imageUri,
                                    caption = shareText,
                                    chooserTitle = "Share Monthly Wrap to WhatsApp"
                                )
                                if (!ok) {
                                    Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
                                }
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Could not generate wrap image: ${err.message ?: "Unknown error"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF22C55E),
                            contentColor = Color(0xFF04210F)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_monthly_wrap_whatsapp_button")
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Image to WhatsApp", fontWeight = FontWeight.Bold)
                    }

                    PanguAnimatedOutlinedButton(
                        onClick = {
                            runCatching {
                                val imageUri = MonthlyWrapImageGenerator.exportWrapImage(context, wrapCardData)
                                val ok = PanguIntentHelper.launchShareImage(
                                    context = context,
                                    imageUri = imageUri,
                                    caption = shareText,
                                    chooserTitle = "Share Monthly Wrap Image"
                                )
                                if (!ok) {
                                    Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
                                }
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Could not generate wrap image: ${err.message ?: "Unknown error"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_monthly_wrap_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Image (Other Apps)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapStatTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
            Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (sub.isNotBlank()) {
                Text(sub, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            }
        }
    }
}
