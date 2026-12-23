package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.ui.theme.PanguPackCategory
import com.example.ui.theme.PanguThemePack
import com.example.ui.theme.panguPressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePacksCard(
    currentTheme: PanguColorTheme,
    currentLayout: PanguLayoutPreset,
    packSoundsEnabled: Boolean = true,
    onTogglePackSounds: (Boolean) -> Unit = {},
    onPreviewPackSound: (PanguThemePack) -> Unit = {},
    onApplyPack: (PanguThemePack) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<PanguPackCategory?>(null) }
    val visiblePacks = remember(selectedCategory) {
        if (selectedCategory == null) PanguThemePack.entries
        else PanguThemePack.entries.filter { it.category == selectedCategory }
    }

    PanguCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Theme Packs (${PanguThemePack.entries.size} One-Tap)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Colors, font, layout & expense sound effects together",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (packSoundsEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Pack Sound Effects",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Plays chime on expense add & settlement confirm",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = packSoundsEnabled,
                        onCheckedChange = onTogglePackSounds,
                        modifier = Modifier.testTag("toggle_pack_sounds")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                    modifier = Modifier.testTag("pack_filter_all")
                )
                PanguPackCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("pack_filter_${cat.name}")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                visiblePacks.forEach { pack ->
                    ThemePackPreviewRow(
                        pack = pack,
                        active = pack.isActive(currentTheme, currentLayout),
                        onPreviewSound = { onPreviewPackSound(pack) },
                        onClick = { onApplyPack(pack) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePackPreviewRow(
    pack: PanguThemePack,
    active: Boolean,
    onPreviewSound: () -> Unit,
    onClick: () -> Unit
) {
    val scheme = remember(pack.theme) { pack.theme.toColorScheme() }
    val interaction = remember { MutableInteractionSource() }
    val previewBorderColor = when (pack.layout) {
        PanguLayoutPreset.COMIC_PANEL -> scheme.onSurface
        PanguLayoutPreset.STARK_HUD -> scheme.primary.copy(alpha = 0.85f)
        PanguLayoutPreset.COMMAND_GRID -> scheme.primary.copy(alpha = 0.6f)
        else -> scheme.outline
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        },
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .panguPressScale(interaction, pressedScale = 0.97f)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick
            )
            .testTag("theme_pack_${pack.name}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(pack.theme.swatchPrimary, pack.theme.swatchAccent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = active,
                            enter = scaleIn() + fadeIn(),
                            exit = scaleOut() + fadeOut()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Active pack",
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = pack.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = scheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = pack.category.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pack.theme.isDark && !MaterialTheme.colorScheme.background.let { (it.red + it.green + it.blue) / 3f < 0.5f }) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        scheme.primary
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${pack.tamilSubtitle} · ${pack.soundProfile.label} SFX",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onPreviewSound,
                    modifier = Modifier.testTag("preview_pack_sound_${pack.name}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Preview ${pack.displayName} expense sound",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Live miniature preview rendered in the pack's own palette, border, radius & font
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(pack.layout.cardCornerRadius.coerceAtMost(20.dp)))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                scheme.background,
                                scheme.surfaceVariant.copy(alpha = 0.9f)
                            )
                        )
                    )
                    .padding(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(pack.layout.cardCornerRadius.coerceAtMost(18.dp)),
                    color = scheme.surface,
                    border = BorderStroke(pack.layout.borderWidth, previewBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pack.layout.displayName} · ${pack.theme.displayName}",
                                fontFamily = pack.layout.displayFontFamily(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = pack.layout.fontLabel,
                                fontFamily = pack.layout.bodyFontFamily(),
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "₹2,450",
                            fontFamily = pack.layout.displayFontFamily(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            color = scheme.primary
                        )
                    }
                }
            }
        }
    }
}
