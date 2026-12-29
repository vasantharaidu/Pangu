package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.update.PlayUpdateUiState
import com.example.update.UpdateCheckWorker

/**
 * Full-screen "SYSTEM UPGRADE" overlay styled with glowing concentric progress arcs,
 * version pills, a 3-step Ready → Download → Install tracker, and a scrollable What's New card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemUpgradeScreen(
    state: PlayUpdateUiState,
    isGitHubChannel: Boolean,
    onDismiss: () -> Unit,
    onStartUpdate: () -> Unit,
    onCompleteUpdate: () -> Unit,
    onOpenBrowser: () -> Unit,
    onCheckAgain: () -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val heroScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.78f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "upgrade_hero_scale"
    )

    val bgTop = Color(0xFF0A0B0E)
    val bgBottom = Color(0xFF0F1115)
    val cardBg = Color(0xFF15181E)
    val cardBorder = Color(0xFF282D38)
    val chipBg = Color(0xFF1F242E)
    val textPrimary = Color(0xFFF8FAFC)
    val textMuted = Color(0xFF94A3B8)
    val accentBlue = Color(0xFF2F80FF)

    val updateInfo = state as? PlayUpdateUiState.UpdateAvailable
    val downloading = state as? PlayUpdateUiState.Downloading
    val isReadyToInstall = state is PlayUpdateUiState.DownloadedReadyToInstall
    val isChecking = state is PlayUpdateUiState.Checking
    val isUpToDate = state is PlayUpdateUiState.UpToDate

    val activeStep = when {
        isReadyToInstall -> 3
        downloading != null -> 2
        else -> 1
    }

    val videoSyncProgress: Float? = when {
        isReadyToInstall -> 1f
        downloading != null && downloading.totalBytesToDownload > 0L ->
            (downloading.bytesDownloaded.toFloat() / downloading.totalBytesToDownload.toFloat()).coerceIn(0f, 1f)
        downloading != null -> 0f
        else -> null
    }

    val newVersionLabel = updateInfo?.versionLabel?.let { "v$it" }
        ?: updateInfo?.availableVersionCode?.let { "build $it" }
    val sizeLabel = updateInfo?.apkSizeBytes?.let { UpdateCheckWorker.formatMb(it) }
    val releasedDate = updateInfo?.releasedDate

    val bullets = remember(state) {
        when {
            updateInfo?.releaseBullets?.isNotEmpty() == true -> updateInfo.releaseBullets
            !updateInfo?.releaseNotes.isNullOrBlank() -> updateInfo.releaseNotes.orEmpty().split("•").map { it.trim() }.filter { it.isNotBlank() }
            isUpToDate -> listOf(
                "You are running the latest Pangu release (v${BuildConfig.VERSION_NAME}).",
                "Background update checks run automatically every 15 minutes with instant notifications."
            )
            else -> listOf(
                "Includes the latest themes, voices, accounting safeguards, and performance upgrades.",
                "Your saved groups, balances, theme preferences, and sign-in stay completely intact."
            )
        }
    }

    val headline = when {
        isReadyToInstall -> "Ready to install"
        downloading != null -> "Downloading update"
        isChecking -> "Checking for updates"
        isUpToDate -> "You're up to date"
        else -> "Update ready"
    }
    val subtitle = when {
        isReadyToInstall -> "Download complete. Tap below to install Pangu with all your saved data intact."
        downloading != null -> "Fetching the latest Pangu package in the background. You can keep using the app anytime."
        isChecking -> "Looking for a newer Pangu release from ${if (isGitHubChannel) "GitHub Releases" else "Google Play"}…"
        isUpToDate -> "Pangu automatically checks every 15 minutes and alerts you the moment a new version ships."
        else -> "A newer version is ready to install over your current app with your saved settings intact."
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header brand strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.img_pangu_tamil_logo_1797183135101),
                        contentDescription = "Pangu",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Pangu",
                            color = textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "SYSTEM UPGRADE",
                            color = textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Scrollable middle showcase
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Pill badge
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentBlue)
                            )
                            Text(
                                text = "SYSTEM UPGRADE",
                                color = textPrimary.copy(alpha = 0.9f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Animated Tea Master pouring meter-tea & friends chatting (with hidden 5-tap Easter egg!)
                    var teaTapCount by remember { mutableIntStateOf(0) }
                    val easterEggUnlocked = teaTapCount >= 5
                    val haptics = LocalHapticFeedback.current
                    val tapSource = remember { MutableInteractionSource() }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF141118),
                        border = BorderStroke(
                            1.5.dp,
                            if (easterEggUnlocked) Color(0xFFFBBF24) else Color(0xFFF59E0B).copy(alpha = 0.35f)
                        ),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                            .aspectRatio(670f / 430f)
                            .graphicsLayer {
                                scaleX = heroScale
                                scaleY = heroScale
                            }
                            .clickable(
                                interactionSource = tapSource,
                                indication = null
                            ) {
                                teaTapCount += 1
                                haptics.performHapticFeedback(
                                    if (teaTapCount == 5) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                                )
                            }
                            .testTag("upgrade_tea_kadai_scene")
                    ) {
                        TeaKadaiVideoBanner(
                            turboSpeed = easterEggUnlocked,
                            syncProgress = videoSyncProgress,
                            modifier = Modifier.fillMaxSize(),
                            fallback = {
                                TeaKadaiUpgradeScene(
                                    turboPour = easterEggUnlocked,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    AnimatedVisibility(visible = easterEggUnlocked) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF3F2B08),
                            border = BorderStroke(1.dp, Color(0xFFFBBF24)),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = "Secret unlocked: Double Strong Meter Tea! ☕",
                                color = Color(0xFFFEF08A),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF1E1914),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (easterEggUnlocked) "Master's Special • Share & Cheers" else "Chai Kadai • Snacks • Share",
                            color = Color(0xFFFDE68A),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = headline,
                        color = textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = subtitle,
                        color = textMuted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )

                    Spacer(Modifier.height(18.dp))

                    // Version chips row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UpgradeChip(
                            text = "Current: v${BuildConfig.VERSION_NAME}",
                            background = chipBg,
                            contentColor = textMuted
                        )
                        if (newVersionLabel != null) {
                            UpgradeChip(
                                text = "New: $newVersionLabel",
                                background = Color.White,
                                contentColor = Color(0xFF0A0B0E),
                                bold = true
                            )
                        }
                        if (sizeLabel != null) {
                            UpgradeChip(
                                text = sizeLabel,
                                background = chipBg,
                                contentColor = textPrimary.copy(alpha = 0.9f)
                            )
                        }
                    }
                    if (!releasedDate.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        UpgradeChip(
                            text = "Released $releasedDate",
                            background = chipBg,
                            contentColor = textMuted
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    // 3-step horizontal progress indicator
                    UpgradeStepIndicator(
                        activeStep = activeStep,
                        accentBlue = accentBlue,
                        muted = textMuted
                    )

                    if (downloading != null) {
                        Spacer(Modifier.height(14.dp))
                        val progress = if (downloading.totalBytesToDownload > 0L) {
                            (downloading.bytesDownloaded.toFloat() / downloading.totalBytesToDownload.toFloat()).coerceIn(0f, 1f)
                        } else null
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = accentBlue,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${(progress * 100).toInt()}% downloaded",
                                color = textMuted,
                                fontSize = 12.sp
                            )
                        } else {
                            LinearProgressIndicator(
                                color = accentBlue,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // What's new card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "What's new",
                                color = textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            bullets.forEach { bullet ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(textPrimary.copy(alpha = 0.8f))
                                    )
                                    Text(
                                        text = bullet,
                                        color = textPrimary.copy(alpha = 0.88f),
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                // Bottom anchored CTA bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0B0E).copy(alpha = 0.96f))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val primaryText = when {
                        isReadyToInstall -> if (isGitHubChannel) "Install now" else "Restart to install"
                        downloading != null -> "Downloading…"
                        isChecking -> "Checking…"
                        isUpToDate -> "Check again"
                        updateInfo != null -> "Update now"
                        else -> "Check for updates"
                    }
                    Button(
                        onClick = {
                            when {
                                isReadyToInstall -> onCompleteUpdate()
                                updateInfo != null -> onStartUpdate()
                                downloading == null && !isChecking -> onCheckAgain()
                            }
                        },
                        enabled = downloading == null && !isChecking,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0A0B0E),
                            disabledContainerColor = Color(0xFF2B303A),
                            disabledContentColor = textMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("system_upgrade_primary_button")
                    ) {
                        Text(
                            text = primaryText,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("system_upgrade_dismiss_button")
                        ) {
                            Text("Not now", color = textPrimary.copy(alpha = 0.88f), fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = onOpenBrowser,
                            modifier = Modifier.testTag("system_upgrade_browser_button")
                        ) {
                            Text(
                                text = if (isGitHubChannel) "Download in browser" else "Open Play Store",
                                color = textMuted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeChip(
    text: String,
    background: Color,
    contentColor: Color,
    bold: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 12.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun UpgradeStepIndicator(
    activeStep: Int,
    accentBlue: Color,
    muted: Color
) {
    val steps = listOf(1 to "Ready", 2 to "Download", 3 to "Install")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        steps.forEachIndexed { idx, (number, label) ->
            val completed = number < activeStep
            val current = number == activeStep
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                current || completed -> accentBlue
                                else -> Color(0xFF232833)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (completed) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "$number",
                            color = if (current) Color.White else muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    color = if (current || completed) Color.White else muted,
                    fontSize = 11.5.sp,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium
                )
            }
            if (idx < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (number < activeStep) accentBlue else Color.White.copy(alpha = 0.14f)
                        )
                )
            }
        }
    }
}

@Composable
fun TeaKadaiUpgradeScene(
    turboPour: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "tea_kadai_scene")
    val pourPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (turboPour) 1250 else 2100, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "pour_phase"
    )
    val steamPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2300, easing = LinearEasing), RepeatMode.Restart),
        label = "steam_phase"
    )
    val chatPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "chat_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Evening warm tea-shop sky glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF131624), Color(0xFF1D1821), Color(0xFF2B1C14))
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(if (turboPour) 0x66FBBF24 else 0x44F59E0B),
                    Color.Transparent
                ),
                center = Offset(w * 0.30f, h * 0.35f),
                radius = w * 0.42f
            ),
            radius = w * 0.42f,
            center = Offset(w * 0.30f, h * 0.35f)
        )

        // Tea shop roof awning & hanging warm bulb
        val awningPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.56f, 0f)
            lineTo(w * 0.52f, h * 0.17f)
            lineTo(0f, h * 0.17f)
            close()
        }
        drawPath(awningPath, color = Color(0xFF7C2D12))
        for (i in 0..5) {
            val sx = i * (w * 0.095f)
            drawRect(
                color = if (i % 2 == 0) Color(0xFFF59E0B).copy(alpha = 0.25f) else Color.Transparent,
                topLeft = Offset(sx, 0f),
                size = Size(w * 0.045f, h * 0.17f)
            )
        }
        // Hanging warm bulb
        val bulbX = w * 0.29f
        drawLine(Color(0xFF64748B), Offset(bulbX, h * 0.17f), Offset(bulbX, h * 0.26f), strokeWidth = 1.5.dp.toPx())
        drawCircle(Color(0x55FDE047), radius = 14.dp.toPx(), center = Offset(bulbX, h * 0.28f))
        drawCircle(Color(0xFFFEF08A), radius = 4.2.dp.toPx(), center = Offset(bulbX, h * 0.28f))

        // Ground strip
        val groundY = h * 0.85f
        drawRect(
            color = Color(0xFF1F1B24),
            topLeft = Offset(0f, groundY),
            size = Size(w, h - groundY)
        )

        // Wooden tea counter on the left
        val counterTop = h * 0.61f
        drawRect(
            color = Color(0xFF6D442B),
            topLeft = Offset(w * 0.05f, counterTop),
            size = Size(w * 0.44f, groundY - counterTop)
        )
        drawRect(
            color = Color(0xFF9A623C),
            topLeft = Offset(w * 0.03f, counterTop - 5.dp.toPx()),
            size = Size(w * 0.48f, 7.dp.toPx())
        )

        // Steaming brass kettle on the counter
        val kettleCx = w * 0.14f
        val kettleCy = counterTop - 16.dp.toPx()
        drawOval(
            color = Color(0xFFD97706),
            topLeft = Offset(kettleCx - 11.dp.toPx(), kettleCy - 9.dp.toPx()),
            size = Size(22.dp.toPx(), 19.dp.toPx())
        )
        drawLine(
            Color(0xFFFDE68A),
            Offset(kettleCx + 8.dp.toPx(), kettleCy - 2.dp.toPx()),
            Offset(kettleCx + 16.dp.toPx(), kettleCy - 9.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        // Rising steam wisps from kettle
        for (i in 0..2) {
            val ph = (steamPhase + i * 0.33f) % 1f
            val alpha = sin(ph * PI).toFloat().coerceIn(0f, 1f) * 0.72f
            val rise = ph * 26.dp.toPx()
            val sway = sin((ph * 2f + i) * PI).toFloat() * 4.dp.toPx()
            drawCircle(
                color = Color(0xFFFFF7ED).copy(alpha = alpha),
                radius = (2.5f + ph * 3f).dp.toPx(),
                center = Offset(kettleCx + 14.dp.toPx() + sway, kettleCy - 12.dp.toPx() - rise)
            )
        }

        // Crispy samosa plate on counter
        val plateX = w * 0.41f
        val plateY = counterTop - 6.dp.toPx()
        drawOval(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(plateX - 11.dp.toPx(), plateY),
            size = Size(22.dp.toPx(), 5.dp.toPx())
        )
        val samosa = Path().apply {
            moveTo(plateX, plateY - 9.dp.toPx())
            lineTo(plateX + 7.dp.toPx(), plateY + 1.dp.toPx())
            lineTo(plateX - 7.dp.toPx(), plateY + 1.dp.toPx())
            close()
        }
        drawPath(samosa, color = Color(0xFFF59E0B))

        // --- TEA MASTER (behind counter) ---
        val masterX = w * 0.27f
        val masterHeadY = h * 0.36f
        val bodyColor = Color(0xFFF8FAFC)
        val skinColor = Color(0xFFD99A6C)

        // Torso & lungi hint + shoulder towel
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(masterX - 13.dp.toPx(), masterHeadY + 11.dp.toPx()),
            size = Size(26.dp.toPx(), 36.dp.toPx()),
            cornerRadius = CornerRadius(10.dp.toPx())
        )
        // Red-gold shoulder towel (classic Tamil tea master!)
        drawRoundRect(
            color = Color(0xFFDC2626),
            topLeft = Offset(masterX - 14.dp.toPx(), masterHeadY + 12.dp.toPx()),
            size = Size(7.dp.toPx(), 24.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        // Head & mustache
        drawCircle(skinColor, radius = 10.5.dp.toPx(), center = Offset(masterX, masterHeadY))
        drawArc(
            color = Color(0xFF1E293B),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(masterX - 10.5.dp.toPx(), masterHeadY - 11.dp.toPx()),
            size = Size(21.dp.toPx(), 15.dp.toPx())
        )
        drawLine(
            Color(0xFF1E293B),
            Offset(masterX - 4.dp.toPx(), masterHeadY + 4.dp.toPx()),
            Offset(masterX + 4.dp.toPx(), masterHeadY + 4.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Animated meter-tea pulling hands!
        val liftRange = if (turboPour) 26.dp.toPx() else 18.dp.toPx()
        val topHandY = masterHeadY + 10.dp.toPx() - pourPhase * liftRange
        val botHandY = masterHeadY + 26.dp.toPx() + pourPhase * 5.dp.toPx()
        val topHandX = masterX + 18.dp.toPx()
        val botHandX = masterX + 21.dp.toPx()

        // Master's arms
        drawLine(
            skinColor,
            Offset(masterX + 10.dp.toPx(), masterHeadY + 18.dp.toPx()),
            Offset(topHandX, topHandY),
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            skinColor,
            Offset(masterX + 10.dp.toPx(), masterHeadY + 25.dp.toPx()),
            Offset(botHandX, botHandY),
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Glowing golden meter-tea stream arc!
        val streamPath = Path().apply {
            moveTo(topHandX - 1.dp.toPx(), topHandY + 4.dp.toPx())
            quadraticTo(
                topHandX + 5.dp.toPx(),
                (topHandY + botHandY) / 2f,
                botHandX,
                botHandY - 2.dp.toPx()
            )
        }
        drawPath(
            path = streamPath,
            color = if (turboPour) Color(0xFFFDE047) else Color(0xFFF59E0B),
            style = Stroke(width = (if (turboPour) 3.8f else 2.8f).dp.toPx(), cap = StrokeCap.Round)
        )
        // Upper & lower steel tumblers
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(topHandX - 5.dp.toPx(), topHandY - 5.dp.toPx()),
            size = Size(10.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(botHandX - 5.5.dp.toPx(), botHandY - 4.dp.toPx()),
            size = Size(11.dp.toPx(), 11.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        // Frothy foam puff in lower glass
        drawCircle(
            color = Color(0xFFFFFBEB).copy(alpha = 0.78f),
            radius = (3.5f + pourPhase * 2f).dp.toPx(),
            center = Offset(botHandX, botHandY - 3.dp.toPx())
        )

        // --- NEARBY SHOP FRIENDS STANDING & CHATTING (right side) ---
        val friendConfigs = listOf(
            Triple(w * 0.65f, Color(0xFF38BDF8), 0f),
            Triple(w * 0.79f, Color(0xFF34D399), 0.35f),
            Triple(w * 0.91f, Color(0xFFA78BFA), 0.68f)
        )
        friendConfigs.forEachIndexed { idx, (fx, shirtColor, delay) ->
            val bob = sin(((chatPhase + delay) % 1f) * 2f * PI).toFloat() * 2.2.dp.toPx()
            val headY = groundY - 56.dp.toPx() + bob
            // Legs
            drawLine(
                Color(0xFF334155),
                Offset(fx - 4.dp.toPx(), groundY - 22.dp.toPx()),
                Offset(fx - 5.dp.toPx(), groundY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                Color(0xFF334155),
                Offset(fx + 4.dp.toPx(), groundY - 22.dp.toPx()),
                Offset(fx + 5.dp.toPx(), groundY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Shirt
            drawRoundRect(
                color = shirtColor,
                topLeft = Offset(fx - 9.5.dp.toPx(), headY + 9.dp.toPx()),
                size = Size(19.dp.toPx(), 26.dp.toPx()),
                cornerRadius = CornerRadius(7.dp.toPx())
            )
            // Head
            drawCircle(
                color = if (idx == 1) Color(0xFFC68652) else Color(0xFFD99A6C),
                radius = 8.dp.toPx(),
                center = Offset(fx, headY)
            )
            // Little chai glass in hand
            val cupX = if (idx == 0) fx + 12.dp.toPx() else fx - 12.dp.toPx()
            val cupY = headY + 20.dp.toPx() - bob * 0.6f
            drawRect(
                color = Color(0xFFFDE68A),
                topLeft = Offset(cupX - 2.5.dp.toPx(), cupY),
                size = Size(5.dp.toPx(), 6.5.dp.toPx())
            )
            // Alternating animated chat bubbles above talking friends
            val bubbleAlpha = sin(((chatPhase + delay) % 1f) * PI).toFloat().coerceIn(0f, 1f)
            if (bubbleAlpha > 0.2f) {
                val bY = headY - 22.dp.toPx() - bubbleAlpha * 4.dp.toPx()
                drawRoundRect(
                    color = Color(0xFFF8FAFC).copy(alpha = bubbleAlpha * 0.92f),
                    topLeft = Offset(fx - 13.dp.toPx(), bY),
                    size = Size(26.dp.toPx(), 12.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                for (dot in 0..2) {
                    drawCircle(
                        color = Color(0xFF0F172A).copy(alpha = bubbleAlpha * 0.7f),
                        radius = 1.6.dp.toPx(),
                        center = Offset(fx - 6.dp.toPx() + dot * 6.dp.toPx(), bY + 6.dp.toPx())
                    )
                }
            }
        }

        // Hidden Easter Egg sparkle burst when unlocked (5 taps)!
        if (turboPour) {
            for (i in 0..9) {
                val angle = (chatPhase * 360f + i * 36f) * PI / 180.0
                val rad = (24f + sin((steamPhase + i * 0.2f) * PI).toFloat() * 26f).dp.toPx()
                val px = masterX + 18.dp.toPx() + (cos(angle) * rad).toFloat()
                val py = masterHeadY + 12.dp.toPx() + (sin(angle) * rad * 0.7f).toFloat()
                drawCircle(
                    color = if (i % 2 == 0) Color(0xFFFDE047) else Color(0xFF34D399),
                    radius = 2.6.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }
    }
}

@Composable
fun ConcentricUpgradeRings(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "splash_rings")
    val spinA by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "ring_a"
    )
    val spinB by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart),
        label = "ring_b"
    )

    Canvas(modifier = modifier) {
        val diameter = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rings = listOf(
            Triple(0.94f, spinA, Color(0xFF4F8DFF) to Color(0xFFEC4899)),
            Triple(0.80f, spinB, Color(0xFFF59E0B) to Color(0xFF10B981)),
            Triple(0.66f, spinA * 1.3f, Color(0xFFF97316) to Color(0xFF38BDF8))
        )
        rings.forEach { (frac, rot, colors) ->
            val d = diameter * frac
            val topLeft = Offset(cx - d / 2f, cy - d / 2f)
            val arcSize = Size(d, d)
            drawArc(
                color = colors.first.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 4.5.dp.toPx())
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(colors.first, colors.second, colors.first.copy(alpha = 0.15f))),
                startAngle = rot,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}


