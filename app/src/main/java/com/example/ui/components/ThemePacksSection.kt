package com.example.ui.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.ui.theme.PanguPackCategory
import com.example.ui.theme.PanguThemePack
import com.example.ui.theme.panguPressScale
import com.example.util.PanguSoundEvent
import com.example.util.PanguVoiceEngine
import com.example.util.PanguVoiceLanguage
import com.example.util.PanguVoiceStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePacksCard(
    currentTheme: PanguColorTheme,
    currentLayout: PanguLayoutPreset,
    packSoundsEnabled: Boolean = true,
    packVoiceEnabled: Boolean = true,
    packEffectsEnabled: Boolean = true,
    packVoiceLanguage: String = "EN",
    packVoiceStyle: String = "FRIENDLY",
    onTogglePackSounds: (Boolean) -> Unit = {},
    onTogglePackVoice: (Boolean) -> Unit = {},
    onTogglePackEffects: (Boolean) -> Unit = {},
    onSelectVoiceLanguage: (String) -> Unit = {},
    onSelectVoiceStyle: (String) -> Unit = {},
    onPreviewPack: (PanguThemePack) -> Unit = {},
    onApplyPack: (PanguThemePack) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<PanguPackCategory?>(null) }
    var pendingPreviewPack by remember { mutableStateOf<PanguThemePack?>(null) }
    var showSoundControls by remember { mutableStateOf(false) }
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
                        text = "Theme Packs (${PanguThemePack.entries.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Pick a style, preview it, and tap Apply",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { showSoundControls = !showSoundControls },
                    modifier = Modifier.testTag("toggle_sound_fx_panel")
                ) {
                    Text(if (showSoundControls) "Hide FX" else "Sound & FX")
                }
            }

            androidx.compose.animation.AnimatedVisibility(visible = showSoundControls) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SensoryToggleRow(
                            icon = {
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
                            },
                            title = "Sound Effects",
                            subtitle = "Chime on add & settle",
                            checked = packSoundsEnabled,
                            onCheckedChange = onTogglePackSounds,
                            testTag = "toggle_pack_sounds"
                        )
                        SensoryToggleRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            title = "Voice Acknowledgements",
                            subtitle = "Spoken confirmation cue",
                            checked = packVoiceEnabled,
                            onCheckedChange = onTogglePackVoice,
                            testTag = "toggle_pack_voice"
                        )
                        if (packVoiceEnabled) {
                            val activePack = remember(currentTheme, currentLayout) {
                                PanguThemePack.findMatching(currentTheme, currentLayout)
                            }
                            val activeLang = PanguVoiceLanguage.fromCode(packVoiceLanguage)
                            val activeStyle = PanguVoiceStyle.fromCode(packVoiceStyle)
                            Column(
                                modifier = Modifier.padding(start = 30.dp, bottom = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Language",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PanguVoiceLanguage.entries.forEach { lang ->
                                        FilterChip(
                                            selected = packVoiceLanguage == lang.code,
                                            onClick = { onSelectVoiceLanguage(lang.code) },
                                            label = { Text(lang.label, fontSize = 12.sp) },
                                            modifier = Modifier.testTag("voice_lang_${lang.code}")
                                        )
                                    }
                                }
                                Text(
                                    text = "Voice Style",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PanguVoiceStyle.entries.forEach { style ->
                                        FilterChip(
                                            selected = packVoiceStyle == style.code,
                                            onClick = { onSelectVoiceStyle(style.code) },
                                            label = { Text(style.label, fontSize = 12.sp) },
                                            modifier = Modifier.testTag("voice_style_${style.code}")
                                        )
                                    }
                                }
                                Text(
                                    text = "Sample: \"${PanguVoiceEngine.phraseFor(activePack, PanguSoundEvent.EXPENSE_ADDED, activeLang, activeStyle)}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        SensoryToggleRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            title = "Celebration Effects",
                            subtitle = "Subtle burst on expense & settle",
                            checked = packEffectsEnabled,
                            onCheckedChange = onTogglePackEffects,
                            testTag = "toggle_pack_effects"
                        )
                    }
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

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visiblePacks.forEach { pack ->
                    ThemePackPreviewRow(
                        pack = pack,
                        active = pack.isActive(currentTheme, currentLayout),
                        onPreview = { onPreviewPack(pack) },
                        onClick = { pendingPreviewPack = pack }
                    )
                }
            }
        }
    }

    pendingPreviewPack?.let { pack ->
        ThemePackPreviewDialog(
            pack = pack,
            isCurrentlyActive = pack.isActive(currentTheme, currentLayout),
            onDismiss = { pendingPreviewPack = null },
            onTestFxAndSound = { onPreviewPack(pack) },
            onConfirmApply = {
                onApplyPack(pack)
                pendingPreviewPack = null
            }
        )
    }
}

@Composable
private fun ThemePackPreviewDialog(
    pack: PanguThemePack,
    isCurrentlyActive: Boolean,
    onDismiss: () -> Unit,
    onTestFxAndSound: () -> Unit,
    onConfirmApply: () -> Unit
) {
    val scheme = remember(pack.theme) { pack.theme.toColorScheme() }
    val cardShape = RoundedCornerShape(pack.layout.cardCornerRadius.coerceAtMost(22.dp))
    val borderColor = when (pack.layout) {
        PanguLayoutPreset.COMIC_PANEL -> scheme.onSurface
        PanguLayoutPreset.STARK_HUD -> scheme.primary.copy(alpha = 0.85f)
        PanguLayoutPreset.COMMAND_GRID -> scheme.primary.copy(alpha = 0.65f)
        else -> scheme.outline.copy(alpha = 0.55f)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Preview: ${pack.displayName}",
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${pack.tamilSubtitle} • ${pack.layout.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Simulated mini home screen in the candidate pack's exact theme/font/border/artwork
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.background,
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(cardShape)
                                .background(
                                    Brush.linearGradient(listOf(scheme.primary, scheme.secondary))
                                )
                        ) {
                            if (pack.bannerRes != null) {
                                Image(
                                    painter = painterResource(id = pack.bannerRes),
                                    contentDescription = "${pack.displayName} preview artwork",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Black.copy(0.62f), Color.Black.copy(0.76f))
                                            )
                                        )
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "NET BALANCE PREVIEW",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pack.bannerRes != null) Color.White.copy(0.85f) else scheme.onPrimary.copy(0.85f)
                                )
                                Text(
                                    text = "+₹4,820.00",
                                    fontFamily = pack.layout.displayFontFamily(),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (pack.bannerRes != null) pack.theme.swatchAccent else scheme.onPrimary
                                )
                                Text(
                                    text = "${pack.layout.fontLabel} • ${pack.fxLabel}",
                                    fontFamily = pack.layout.bodyFontFamily(),
                                    fontSize = 10.sp,
                                    color = if (pack.bannerRes != null) Color.White.copy(0.82f) else scheme.onPrimary.copy(0.82f)
                                )
                            }
                        }

                        // Sample expense card preview
                        Surface(
                            shape = cardShape,
                            color = scheme.surface,
                            border = BorderStroke(pack.layout.borderWidth.coerceAtMost(2.dp), borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Team Dinner",
                                        fontFamily = pack.layout.displayFontFamily(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = "Paid by you • Split 4 ways",
                                        fontFamily = pack.layout.bodyFontFamily(),
                                        fontSize = 10.sp,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "₹1,200",
                                    fontFamily = pack.layout.displayFontFamily(),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = scheme.primary
                                )
                            }
                        }
                    }
                }

                Text(
                    text = pack.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onTestFxAndSound,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_dialog_test_fx")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Sound, Voice & ${pack.fxLabel}")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmApply,
                modifier = Modifier.testTag("confirm_apply_theme_pack")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isCurrentlyActive) "Re-apply Pack" else "Confirm & Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SensoryToggleRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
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
            icon()
            Spacer(Modifier.width(10.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = com.example.ui.theme.panguSwitchColors(),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ThemePackPreviewRow(
    pack: PanguThemePack,
    active: Boolean,
    onPreview: () -> Unit,
    onClick: () -> Unit
) {
    val scheme = remember(pack.theme) { pack.theme.toColorScheme() }
    val interaction = remember { MutableInteractionSource() }
    val previewBorderColor = when (pack.layout) {
        PanguLayoutPreset.COMIC_PANEL -> scheme.onSurface
        PanguLayoutPreset.STARK_HUD -> scheme.primary.copy(alpha = 0.85f)
        PanguLayoutPreset.COMMAND_GRID -> scheme.primary.copy(alpha = 0.65f)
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
            modifier = Modifier.padding(10.dp),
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
                                color = if (pack.isPremiumTier) {
                                    Color(0xFFF59E0B).copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                }
                            ) {
                                Text(
                                    text = if (pack.isPremiumTier) "PRO · FREE BETA" else "FREE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pack.isPremiumTier) {
                                        if (com.example.ui.theme.LocalPanguTheme.current.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${pack.tamilSubtitle} · ${pack.fxLabel} · ${pack.soundProfile.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onPreview,
                    modifier = Modifier.testTag("preview_pack_sound_${pack.name}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview ${pack.displayName} sound, voice, and effect",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Live miniature card with generated hero artwork banner when available
            val bannerShape = RoundedCornerShape(pack.layout.cardCornerRadius.coerceAtMost(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(bannerShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                scheme.background,
                                scheme.surfaceVariant.copy(alpha = 0.92f)
                            )
                        )
                    )
            ) {
                if (pack.bannerRes != null) {
                    Image(
                        painter = painterResource(id = pack.bannerRes),
                        contentDescription = "${pack.displayName} artwork banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Left-to-right scrim for crisp readability over artwork
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.78f),
                                        Color.Black.copy(alpha = 0.36f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                Surface(
                    shape = bannerShape,
                    color = Color.Transparent,
                    border = BorderStroke(pack.layout.borderWidth, previewBorderColor),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasArt = pack.bannerRes != null
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pack.layout.displayName,
                                fontFamily = pack.layout.displayFontFamily(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (hasArt) Color.White else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = pack.layout.fontLabel,
                                fontFamily = pack.layout.bodyFontFamily(),
                                fontSize = 11.sp,
                                color = if (hasArt) Color.White.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (hasArt) Color.Black.copy(alpha = 0.6f) else scheme.primaryContainer
                        ) {
                            Text(
                                text = "₹2,450",
                                fontFamily = pack.layout.displayFontFamily(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (hasArt) pack.theme.swatchAccent else scheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Read-only Pangu Free vs Pro (₹99 / 3 months) roadmap card.
 * Billing stays disabled during early access so no user is charged or blocked.
 */
@Composable
fun PanguPlanCard(
    userProfile: UserProfile?,
    myRequest: PremiumRequest? = null,
    isOwner: Boolean = false,
    onRequestPremium: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPlanInfo by remember { mutableStateOf(false) }
    var showRequestDialog by remember { mutableStateOf(false) }
    var requestNote by remember { mutableStateOf("") }
    val isFounder = userProfile?.isFounder == true
    val isProActive = userProfile?.hasPremiumAccess(billingEnforced = true) == true
    val badgeText = when {
        isOwner -> "OWNER · FULL ACCESS"
        isFounder -> "FOUNDER"
        isProActive -> "PRO ACTIVE"
        myRequest?.status == "PENDING" -> "REQUEST PENDING"
        !UserProfile.BILLING_ENFORCED -> "FREE BETA · ALL UNLOCKED"
        else -> "FREE PLAN"
    }

    PanguCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Pangu Plan", style = MaterialTheme.typography.titleMedium)
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "Core group ledger, splits, UPI settlements, QR scan & audit trail stay free forever. Payments are disabled during testing — request Premium access for owner approval (planned Pro: ${UserProfile.PREMIUM_PRICE_LABEL}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isProActive && !isFounder && (userProfile?.planStartsAt != null || userProfile?.planExpiresAt != null)) {
                val fmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }
                val fromStr = userProfile?.planStartsAt?.toDate()?.let { fmt.format(it) } ?: "Active"
                val toStr = userProfile?.planExpiresAt?.toDate()?.let { fmt.format(it) } ?: "∞"
                val daysLeft = userProfile?.daysUntilPlanExpiry()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (daysLeft != null && daysLeft <= 7) {
                        com.example.ui.theme.panguWarningBg()
                    } else {
                        com.example.ui.theme.panguCreditBg()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Valid: $fromStr → $toStr" +
                            when {
                                daysLeft == null -> ""
                                daysLeft <= 0 -> " (Expired)"
                                daysLeft == 1 -> " (Expires tomorrow)"
                                else -> " ($daysLeft days left)"
                            },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (daysLeft != null && daysLeft <= 7) {
                            com.example.ui.theme.panguWarningFg()
                        } else {
                            com.example.ui.theme.panguCreditFg()
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
            if (myRequest != null && !isOwner) {
                val statusColor = when (myRequest.status) {
                    "APPROVED" -> com.example.ui.theme.panguCreditFg()
                    "REJECTED", "REVOKED" -> com.example.ui.theme.panguDeficitFg()
                    else -> com.example.ui.theme.panguWarningFg()
                }
                Text(
                    text = "Last request: ${myRequest.status}" +
                        if (myRequest.adminNote.isNotBlank()) " — ${myRequest.adminNote}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
            if (!isOwner && !isFounder && !isProActive) {
                Button(
                    onClick = { showRequestDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("request_premium_button")
                ) {
                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (myRequest?.status == "PENDING") "Update Premium Request" else "Request Premium Access (Testing)")
                }
            }
            OutlinedButton(
                onClick = { showPlanInfo = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("view_plan_details_button")
            ) {
                Text("Compare Free vs Pro (${UserProfile.PREMIUM_PRICE_LABEL})")
            }
        }
    }

    if (showRequestDialog) {
        AlertDialog(
            onDismissRequest = { showRequestDialog = false },
            title = { Text("Request Premium Access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No payment is charged during testing. Your request goes directly to the app owner for manual approval.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = requestNote,
                        onValueChange = { requestNote = it.take(300) },
                        label = { Text("Optional note (e.g. Testing group)") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("request_premium_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestPremium(requestNote.trim())
                        showRequestDialog = false
                        requestNote = ""
                    },
                    modifier = Modifier.testTag("submit_premium_request_button")
                ) { Text("Send Request") }
            },
            dismissButton = {
                TextButton(onClick = { showRequestDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPlanInfo) {
        AlertDialog(
            onDismissRequest = { showPlanInfo = false },
            title = { Text("Free vs Pangu Pro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "FREE — Always ₹0",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "• Unlimited joining, splits, UPI settlements & audit logs\n• Scan UPI QR & WhatsApp reminders\n• Up to 5 created groups & starter themes",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "PRO — Planned ${UserProfile.PREMIUM_PRICE_LABEL}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• All 14 Theme Packs incl. Heroic artwork, Retro Arcade & Festive Silk\n• Special celebration FX (arc reticle, lightning, pixel burst, gold diamond)\n• 4 Voice Styles across English, Tanglish, Tamil, Hinglish & Hindi\n• Unlimited created groups & future PDF/Excel exports",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Early access: Everything is currently unlocked. Billing via Google Play / Razorpay is not active yet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlanInfo = false }) { Text("Got it") }
            }
        )
    }
}
