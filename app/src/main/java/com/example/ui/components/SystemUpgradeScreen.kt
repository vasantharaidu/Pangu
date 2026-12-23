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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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

    val newVersionLabel = updateInfo?.versionLabel?.let { "v$it" }
        ?: updateInfo?.availableVersionCode?.let { "build $it" }
    val sizeLabel = updateInfo?.apkSizeBytes?.let { UpdateCheckWorker.formatMb(it) }
    val releasedDate = updateInfo?.releasedDate

    val bullets = remember(state) {
        when {
            updateInfo?.releaseBullets?.isNotEmpty() == true -> updateInfo.releaseBullets
            !updateInfo?.releaseNotes.isNullOrBlank() -> updateInfo!!.releaseNotes!!.split("•").map { it.trim() }.filter { it.isNotBlank() }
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

                    // Concentric animated glowing arc rings + app icon
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .graphicsLayer {
                                scaleX = heroScale
                                scaleY = heroScale
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ConcentricUpgradeRings(modifier = Modifier.fillMaxSize())
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0xFF0E1117),
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.22f)),
                            shadowElevation = 12.dp,
                            modifier = Modifier.size(84.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.img_pangu_tamil_logo_1797183135101),
                                contentDescription = "Pangu App Icon",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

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
fun ConcentricUpgradeRings(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "upgrade_rings")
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
    val spinC by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing), RepeatMode.Restart),
        label = "ring_c"
    )

    Canvas(modifier = modifier) {
        val diameter = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f

        val ringDefs = listOf(
            RingDef(0.96f, 4.5.dp.toPx(), spinC, Color(0xFF4F8DFF), Color(0xFFEC4899), 200f),
            RingDef(0.84f, 6.dp.toPx(), spinB, Color(0xFFF59E0B), Color(0xFF10B981), 245f),
            RingDef(0.72f, 5.dp.toPx(), spinA, Color(0xFFF97316), Color(0xFF38BDF8), 270f),
            RingDef(0.60f, 3.8.dp.toPx(), spinB * 1.4f, Color(0xFF22C55E), Color(0xFFFACC15), 210f)
        )

        ringDefs.forEach { ring ->
            val d = diameter * ring.fraction
            val topLeft = Offset(cx - d / 2f, cy - d / 2f)
            val arcSize = Size(d, d)
            drawArc(
                color = ring.startColor.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = ring.strokeWidth)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    0f to ring.startColor.copy(alpha = 0.95f),
                    0.5f to ring.endColor.copy(alpha = 0.92f),
                    1f to ring.startColor.copy(alpha = 0.15f)
                ),
                startAngle = ring.rotation,
                sweepAngle = ring.sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = ring.strokeWidth, cap = StrokeCap.Round)
            )
        }
    }
}

private data class RingDef(
    val fraction: Float,
    val strokeWidth: Float,
    val rotation: Float,
    val startColor: Color,
    val endColor: Color,
    val sweep: Float
)
