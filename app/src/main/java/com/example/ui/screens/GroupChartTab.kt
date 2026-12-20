package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.export.PanguReportExporter
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.ui.components.PanguCard
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.PanguCreditGreen
import com.example.ui.theme.PanguDeficitCoral
import com.example.ui.viewmodel.GroupDetailState
import kotlin.math.abs

private val CHART_PALETTE = listOf(
    Color(0xFF0F766E),
    Color(0xFFD97706),
    Color(0xFF3F51B5),
    Color(0xFFD9463E),
    Color(0xFF0E9F6E),
    Color(0xFF9333EA),
    Color(0xFF0284C7)
)

@Composable
fun GroupChartTab(detail: GroupDetailState) {
    val layout = LocalPanguLayout.current
    val context = LocalContext.current
    val memberNames = detail.group.memberNamesMap()
    val activeExpenses = detail.cycleExpenses.filterNot { it.deleted }
    val categoryTotals = activeExpenses
        .groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
        .entries
        .sortedByDescending { it.value }
    val categoryLateTotals = activeExpenses
        .filter { it.isLateEntry }
        .groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
    val totalSpend = categoryTotals.sumOf { it.value }
    val regularSpend = detail.cycleSummary.regularSpendPaise
    val lateSpend = detail.cycleSummary.lateSpendPaise

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Financial report exports", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Export member balances, expenses, settlements, adjustments and audit history for this month.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching { PanguReportExporter.exportExcelXlsx(context, detail) }
                                    .onSuccess {
                                        Toast.makeText(context, "Excel workbook saved to Downloads/Pangu", Toast.LENGTH_LONG).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, it.message ?: "Excel export failed", Toast.LENGTH_LONG).show()
                                    }
                            },
                            content = { Text("Excel (.xlsx)") }
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching { PanguReportExporter.exportPdf(context, detail) }
                                    .onSuccess {
                                        Toast.makeText(context, "PDF report saved to Downloads/Pangu", Toast.LENGTH_LONG).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, it.message ?: "PDF export failed", Toast.LENGTH_LONG).show()
                                    }
                            },
                            content = { Text("PDF") }
                        )
                    }
                }
            }
        }

        // Category Donut Chart
        item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Category Spend • ${MonthlyRolloverManager.formatCycleLabel(detail.viewingCycleId)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (lateSpend > 0L) {
                        Text(
                            text = "Current month: ${PaiseFormatter.formatInr(regularSpend)} • Late entries: ${PaiseFormatter.formatInr(lateSpend)} • Total posted: ${PaiseFormatter.formatInr(totalSpend)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (totalSpend == 0L) {
                        Text(
                            text = "Add expenses in this cycle to visualize category splits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(148.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokeWidth = 24.dp.toPx()
                                    val inset = strokeWidth / 2f
                                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                                    var startAngle = -90f
                                    categoryTotals.forEachIndexed { idx, entry ->
                                        val sweep = (entry.value.toFloat() / totalSpend.toFloat()) * 360f
                                        drawArc(
                                            color = CHART_PALETTE[idx % CHART_PALETTE.size],
                                            startAngle = startAngle,
                                            sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = arcSize,
                                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Total",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PanguAmountText(
                                        text = PaiseFormatter.formatInr(totalSpend),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categoryTotals.forEachIndexed { idx, entry ->
                                    val pct = ((entry.value * 100L) / totalSpend).toInt()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(CHART_PALETTE[idx % CHART_PALETTE.size])
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if ((categoryLateTotals[entry.key] ?: 0L) > 0L) "${entry.key} (incl. late)" else entry.key,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1
                                            )
                                        }
                                        PanguAmountText(
                                            text = "$pct% • ${PaiseFormatter.formatInr(entry.value)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Member Net Balance Diverging Bars
        item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Member Net Positions (Zero-Sum Verified)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    val entries = detail.cycleSummary.closingBalancesPaise.entries
                        .sortedByDescending { it.value }
                    val maxAbs = entries.maxOfOrNull { abs(it.value) }?.coerceAtLeast(1L) ?: 1L

                    entries.forEach { (memberId, balancePaise) ->
                        val name = memberNames[memberId] ?: memberId
                        val ratio = (abs(balancePaise).toFloat() / maxAbs.toFloat()).coerceIn(0f, 1f)
                        val barColor = when {
                            balancePaise > 0L -> PanguCreditGreen
                            balancePaise < 0L -> PanguDeficitCoral
                            else -> MaterialTheme.colorScheme.outline
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                PanguAmountText(
                                    text = PaiseFormatter.formatInr(balancePaise, showPlusSign = true),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = barColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio.coerceAtLeast(if (balancePaise == 0L) 0f else 0.04f))
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monthly Formula Ledger Breakdown Card
        item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Double-Entry Accounting Equation",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "closing = opening + paid - share + settlementsPaid - settlementsReceived + adjustments",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Current-Month Spend", style = MaterialTheme.typography.bodySmall)
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(regularSpend),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (lateSpend > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Late Entries (Prior Months)", style = MaterialTheme.typography.bodySmall)
                            PanguAmountText(
                                text = PaiseFormatter.formatInr(lateSpend),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Confirmed Settlements", style = MaterialTheme.typography.bodySmall)
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(detail.cycleSummary.totalConfirmedSettlementsPaise),
                            style = MaterialTheme.typography.labelLarge,
                            color = PanguCreditGreen
                        )
                    }
                    if (detail.cycleSummary.totalPendingSettlementsPaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Pending Settlements (Excluded)", style = MaterialTheme.typography.bodySmall)
                            PanguAmountText(
                                text = PaiseFormatter.formatInr(detail.cycleSummary.totalPendingSettlementsPaise),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Opening Sum", style = MaterialTheme.typography.bodySmall)
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(detail.cycleSummary.openingZeroSumPaise),
                            style = MaterialTheme.typography.labelLarge,
                            color = PanguCreditGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Adjustments Posted", style = MaterialTheme.typography.bodySmall)
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(detail.cycleSummary.totalAdjustmentsPaise),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Closing Sum", style = MaterialTheme.typography.bodySmall)
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(detail.cycleSummary.closingZeroSumPaise),
                            style = MaterialTheme.typography.labelLarge,
                            color = PanguCreditGreen
                        )
                    }
                }
            }
        }
    }
}
