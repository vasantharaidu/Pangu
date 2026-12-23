package com.example.ui.components

import android.content.Intent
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
import androidx.compose.material3.Button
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
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguAmountText
import kotlin.math.roundToInt

/**
 * Animated, shareable Monthly Wrap summary card for a group's selected billing cycle.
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
    val reversalCount = remember(cycleAdjustments) {
        cycleAdjustments.count { it.type == "EXPENSE_REVERSAL" || it.type == "SETTLEMENT_CORRECTION" }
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

    val netLabel = when {
        currentUserNetPaise > 0L -> "You get back ${fmt(currentUserNetPaise)}"
        currentUserNetPaise < 0L -> "You owe ${fmt(-currentUserNetPaise)}"
        else -> "All settled up!"
    }

    val shareText = remember(groupName, cycleLabel, totalPaise, topCategory, topPayer, biggestExpense, netLabel, cycleSummary, reversalCount) {
        buildString {
            appendLine("✨ Pangu Monthly Wrap — $groupName ($cycleLabel)")
            appendLine("💰 Total Spend: ${fmt(totalPaise)} across ${activeExpenses.size} expenses")
            if (cycleSummary != null && cycleSummary.lateSpendPaise > 0L) {
                appendLine("   (${fmt(cycleSummary.regularSpendPaise)} in-month + ${fmt(cycleSummary.lateSpendPaise)} late entries)")
            }
            if (reversalCount > 0) {
                appendLine("↩ Includes $reversalCount prior-month reversal/correction adjustment(s)")
            }
            if (topCategory != null) {
                val pct = if (totalPaise > 0L) ((topCategory.value.toDouble() * 100.0) / totalPaise.toDouble()).roundToInt() else 0
                appendLine("🏆 Top Category: ${topCategory.key} (${fmt(topCategory.value)} • $pct%)")
            }
            if (topPayer != null) {
                appendLine("👑 Top Payer: ${topPayer.first} (${fmt(topPayer.second)})")
            }
            if (biggestExpense != null) {
                appendLine("⚡ Biggest Expense: ${biggestExpense.title} (${fmt(biggestExpense.amountPaise)})")
            }
            appendLine("📊 Cycle Net Closing: $netLabel")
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
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Cycle Spend ($cycleLabel)",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(2.dp))
                            PanguAmountText(
                                text = fmt(totalPaise),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            if (cycleSummary != null && cycleSummary.lateSpendPaise > 0L) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${fmt(cycleSummary.regularSpendPaise)} current + ${fmt(cycleSummary.lateSpendPaise)} late entries",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.5.sp
                                )
                            }
                            if (reversalCount > 0) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Includes $reversalCount prior-month reversal/adjustment(s)",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.5.sp
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Cycle Net Closing (incl. carry-forward): $netLabel",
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

                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share Monthly Wrap"))
                            }.onFailure {
                                Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0A0B0E)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_monthly_wrap_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Monthly Wrap", fontWeight = FontWeight.Bold)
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
