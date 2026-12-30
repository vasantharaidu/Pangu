package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityAuditLog
import com.example.data.model.AuditActionType
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LiquidGlassSurface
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
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun PanguCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val layout = LocalPanguLayout.current
    val theme = LocalPanguTheme.current
    val isGlass = layout.isGlassStyle || theme.isGlassTheme
    val shape = RoundedCornerShape(layout.cardCornerRadius)

    if (isGlass) {
        val customTint = if (containerColor == MaterialTheme.colorScheme.surface) null else containerColor
        LiquidGlassSurface(
            modifier = modifier,
            shape = shape,
            tintColor = customTint,
            elevation = if (layout.cardElevation > 0.dp) layout.cardElevation else 8.dp,
            onClick = onClick,
            contentPadding = layout.cardPadding
        ) {
            content()
        }
        return
    }

    val borderColor = when (layout) {
        com.example.ui.theme.PanguLayoutPreset.COMIC_PANEL -> MaterialTheme.colorScheme.onSurface
        com.example.ui.theme.PanguLayoutPreset.STARK_HUD -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
        com.example.ui.theme.PanguLayoutPreset.COMMAND_GRID -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val border = if (layout.borderWidth > 0.dp) {
        BorderStroke(layout.borderWidth, borderColor)
    } else null

    val effectiveContentColor = if (containerColor == MaterialTheme.colorScheme.surface) {
        MaterialTheme.colorScheme.onSurface
    } else if (containerColor.alpha < 0.6f) {
        MaterialTheme.colorScheme.onSurface
    } else if (containerColor.luminance() > 0.5f) {
        Color(0xFF0B172A)
    } else {
        Color(0xFFF3F6FC)
    }

    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        shape = shape,
        color = containerColor,
        contentColor = effectiveContentColor,
        tonalElevation = layout.cardElevation,
        shadowElevation = if (layout.cardElevation > 1.dp) layout.cardElevation else 0.dp,
        border = border
    ) {
        Box(modifier = Modifier.padding(layout.cardPadding)) {
            CompositionLocalProvider(LocalContentColor provides effectiveContentColor) {
                content()
            }
        }
    }
}

/**
 * Renders an immutable `ActivityAuditLog` entry with an expandable "Before → After" diff panel.
 */
@Composable
fun AuditLogDiffCard(
    log: ActivityAuditLog,
    groupName: String? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember(log.id) { mutableStateOf(false) }
    val style = auditVisualStyle(log.actionType)
    val formattedTime = remember(log.timestamp) { formatAuditTimestamp(log.timestamp) }

    PanguCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("audit_log_card_${log.id}"),
        onClick = { expanded = !expanded }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = style.badgeBg,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = style.label,
                            tint = style.badgeFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = style.badgeFg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• ${MonthlyRolloverManager.formatCycleLabel(log.cycleId)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = log.targetLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append(log.actorName)
                            if (!groupName.isNullOrBlank()) append(" • $groupName")
                            append(" • $formattedTime")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse diff" else "Expand Before to After diff",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (log.reason.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Reason: ${log.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "BEFORE → AFTER DIFF (IMMUTABLE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))

                    val allKeys = (log.beforeState.keys + log.afterState.keys).sorted()
                    if (allKeys.isEmpty()) {
                        Text(
                            text = "No field changes recorded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp)
                        ) {
                            allKeys.forEach { key ->
                                val beforeVal = log.beforeState[key] ?: "—"
                                val afterVal = log.afterState[key] ?: "—"
                                val changed = beforeVal != afterVal
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.32f)
                                    )
                                    Text(
                                        text = "$beforeVal → $afterVal",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (changed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(0.68f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class AuditVisualStyle(
    val label: String,
    val icon: ImageVector,
    val badgeBg: Color,
    val badgeFg: Color
)

private fun auditVisualStyle(actionType: String): AuditVisualStyle = when (actionType) {
    AuditActionType.EXPENSE_CREATED -> AuditVisualStyle(
        "EXPENSE ADDED", Icons.Rounded.AddCircle, PanguCreditGreenContainer, PanguCreditGreen
    )
    AuditActionType.EXPENSE_CORRECTED -> AuditVisualStyle(
        "CORRECTED", Icons.Rounded.EditNote, PanguWarningAmberContainer, PanguWarningAmber
    )
    AuditActionType.EXPENSE_DELETED -> AuditVisualStyle(
        "DELETED", Icons.Rounded.DeleteOutline, PanguDeficitCoralContainer, PanguDeficitCoral
    )
    AuditActionType.EXPENSE_CHANGE_REQUESTED -> AuditVisualStyle(
        "CHANGE REQUESTED", Icons.Rounded.Schedule, PanguWarningAmberContainer, PanguWarningAmber
    )
    AuditActionType.EXPENSE_CHANGE_APPROVED -> AuditVisualStyle(
        "CHANGE CONFIRMED", Icons.Rounded.CheckCircle, PanguCreditGreenContainer, PanguCreditGreen
    )
    AuditActionType.EXPENSE_CHANGE_REJECTED -> AuditVisualStyle(
        "CHANGE REJECTED", Icons.Rounded.DeleteOutline, PanguDeficitCoralContainer, PanguDeficitCoral
    )
    AuditActionType.EXPENSE_CHANGE_CANCELLED -> AuditVisualStyle(
        "REQUEST CANCELLED", Icons.Rounded.EditNote, PanguExcessIndigoContainer, PanguExcessIndigo
    )
    AuditActionType.SETTLEMENT_INITIATED -> AuditVisualStyle(
        "UPI PENDING", Icons.Rounded.Schedule, PanguWarningAmberContainer, PanguWarningAmber
    )
    AuditActionType.SETTLEMENT_CONFIRMED -> AuditVisualStyle(
        "SETTLED", Icons.Rounded.CheckCircle, PanguCreditGreenContainer, PanguCreditGreen
    )
    AuditActionType.SETTLEMENT_UPDATED -> AuditVisualStyle(
        "SETTLEMENT EDITED", Icons.Rounded.EditNote, PanguExcessIndigoContainer, PanguExcessIndigo
    )
    AuditActionType.MONTHLY_ROLLOVER -> AuditVisualStyle(
        "CARRY FORWARD", Icons.Rounded.Autorenew, PanguExcessIndigoContainer, PanguExcessIndigo
    )
    AuditActionType.MONTHLY_ROLLOVER_REVERTED -> AuditVisualStyle(
        "MONTH REVERTED", Icons.Rounded.Autorenew, PanguWarningAmberContainer, PanguWarningAmber
    )
    else -> AuditVisualStyle(
        actionType, Icons.Rounded.EditNote, PanguExcessIndigoContainer, PanguExcessIndigo
    )
}

private fun formatAuditTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(date)
}
