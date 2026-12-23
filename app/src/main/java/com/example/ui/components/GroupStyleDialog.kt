package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupStyleDialog(
    groupName: String,
    currentCurrency: String = "INR",
    currentThemeOverride: PanguColorTheme?,
    currentLayoutOverride: PanguLayoutPreset?,
    onDismiss: () -> Unit,
    onApply: (theme: PanguColorTheme?, layout: PanguLayoutPreset?, currency: String) -> Unit
) {
    var selectedTheme by remember(currentThemeOverride) { mutableStateOf(currentThemeOverride) }
    var selectedLayout by remember(currentLayoutOverride) { mutableStateOf(currentLayoutOverride) }
    var selectedCurrency by remember(currentCurrency) { mutableStateOf(currentCurrency) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
        title = {
            Text(
                text = "Style for $groupName",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Customize this group's currency, layout, and color palette. Leaving theme or layout on Default follows your Profile theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Group Currency",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.example.domain.accounting.PanguCurrency.entries.forEach { currency ->
                        FilterChip(
                            selected = selectedCurrency.equals(currency.code, ignoreCase = true),
                            onClick = { selectedCurrency = currency.code },
                            label = { Text("${currency.symbol} ${currency.code}") },
                            modifier = Modifier.testTag("group_currency_${currency.code}")
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Group Layout",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedLayout == null,
                        onClick = { selectedLayout = null },
                        label = { Text("Default") },
                        modifier = Modifier.testTag("group_layout_default")
                    )
                    PanguLayoutPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedLayout == preset,
                            onClick = { selectedLayout = preset },
                            label = { Text(preset.displayName, maxLines = 1) },
                            modifier = Modifier.testTag("group_layout_${preset.name}")
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Group Theme Palette",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FilterChip(
                    selected = selectedTheme == null,
                    onClick = { selectedTheme = null },
                    label = { Text("Use Global Profile Theme") },
                    modifier = Modifier.testTag("group_theme_default")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PanguColorTheme.entries.forEach { theme ->
                        val active = selectedTheme == theme
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { selectedTheme = theme }
                                .testTag("group_theme_${theme.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(theme.swatchPrimary, theme.swatchAccent)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (active) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selectedTheme, selectedLayout, selectedCurrency) },
                modifier = Modifier.testTag("save_group_style_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (selectedTheme != null || selectedLayout != null) {
                    TextButton(
                        onClick = { onApply(null, null, selectedCurrency) },
                        modifier = Modifier.testTag("reset_group_style_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
