package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

internal val SPLASH_SCENE_DURATIONS_MS = longArrayOf(
    3500L, // Scene 1: Tea Shop Plan (0–3.5s)
    3500L, // Scene 2: Jokes & Banter (3.5–7s)
    4000L, // Scene 3: Trip Planning (7–11s)
    3500L, // Scene 4: Split Expenses (11–14.5s)
    4000L, // Scene 5: Instant Settlement (14.5–18.5s)
    3500L  // Scene 6: Logo Reveal (18.5–22s)
)

internal const val SPLASH_AUTO_EXIT_HOLD_MS = 1500L

/**
 * Full-screen, auto-playing 6-scene **Pangu (பங்கு)** startup splash animation (~22s).
 * Uses only native Jetpack Compose Canvas, AnimatedContent, Animatable, rememberInfiniteTransition,
 * and Material 3 APIs with zero external dependencies or assets.
 */
@Composable
fun StartupSplashScreen(
    onComplete: () -> Unit,
    showDebugControls: Boolean = false
) {
    var videoFailed by remember { mutableStateOf(false) }
    if (!videoFailed) {
        OpeningVideoSplash(
            onComplete = onComplete,
            onFallback = { videoFailed = true },
            showDebugControls = showDebugControls
        )
        return
    }

    var sceneIndex by remember { mutableIntStateOf(0) }
    var sceneElapsedMs by remember { mutableFloatStateOf(0f) }
    var isPlaying by remember { mutableStateOf(true) }
    var speedMultiplier by remember { mutableFloatStateOf(1f) }
    var exited by remember { mutableStateOf(false) }

    val overlayAlpha = remember { Animatable(1f) }

    fun finishSplash() {
        if (!exited) {
            exited = true
        }
    }

    LaunchedEffect(exited) {
        if (exited) {
            overlayAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            onComplete()
        }
    }

    // Master playback timer advancing smoothly through the 6 storyboard scenes (~22s + 1.5s hold)
    LaunchedEffect(isPlaying, sceneIndex, speedMultiplier, exited) {
        if (!isPlaying || exited) return@LaunchedEffect
        val tickMs = 32L
        while (isActive && isPlaying && !exited) {
            val targetDuration = SPLASH_SCENE_DURATIONS_MS[sceneIndex].toFloat()
            val extraHold = if (sceneIndex == SPLASH_SCENE_DURATIONS_MS.lastIndex) SPLASH_AUTO_EXIT_HOLD_MS.toFloat() else 0f
            val totalForScene = targetDuration + extraHold
            delay(tickMs)
            sceneElapsedMs += tickMs * speedMultiplier
            if (sceneElapsedMs >= totalForScene) {
                if (sceneIndex < SPLASH_SCENE_DURATIONS_MS.lastIndex) {
                    sceneIndex += 1
                    sceneElapsedMs = 0f
                } else {
                    finishSplash()
                    break
                }
            }
        }
    }

    val ambientTransition = rememberInfiniteTransition(label = "splash_ambient")
    val orbDrift by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "orb_drift"
    )

    val sceneDuration = SPLASH_SCENE_DURATIONS_MS[sceneIndex].toFloat().coerceAtLeast(1f)
    val sceneProgress = (sceneElapsedMs / sceneDuration).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A120D),
                        Color(0xFF2B1810),
                        Color(0xFF18192A),
                        Color(0xFF0E1B22)
                    )
                )
            )
            .testTag("startup_splash_screen")
    ) {
        // Ambient warm mesh gradient orbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66FF9E44), Color.Transparent),
                    center = Offset(w * (0.22f + 0.08f * sin(orbDrift)), h * (0.18f + 0.05f * cos(orbDrift))),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * (0.22f + 0.08f * sin(orbDrift)), h * (0.18f + 0.05f * cos(orbDrift)))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FBBF24), Color.Transparent),
                    center = Offset(w * (0.82f + 0.06f * cos(orbDrift)), h * (0.36f + 0.07f * sin(orbDrift))),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(w * (0.82f + 0.06f * cos(orbDrift)), h * (0.36f + 0.07f * sin(orbDrift)))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4D14B8A6), Color.Transparent),
                    center = Offset(w * (0.45f + 0.1f * sin(orbDrift + 1.4f)), h * (0.84f + 0.04f * cos(orbDrift))),
                    radius = w * 0.76f
                ),
                radius = w * 0.76f,
                center = Offset(w * (0.45f + 0.1f * sin(orbDrift + 1.4f)), h * (0.84f + 0.04f * cos(orbDrift)))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: brand hint + Skip pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Text(
                        text = "Pangu · பங்கு",
                        color = Color(0xFFFFF3DC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                TextButton(
                    onClick = { finishSplash() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                        .testTag("startup_splash_skip_button")
                ) {
                    Text(
                        text = "Skip",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }

            // Center Stage: 6-Scene Storyboard
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = sceneIndex,
                    transitionSpec = {
                        (fadeIn(tween(380)) + scaleIn(tween(420), initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 1.03f))
                    },
                    label = "splash_scene_transition"
                ) { scene ->
                    when (scene) {
                        0 -> SplashSceneTeaShop(progress = if (sceneIndex == 0) sceneProgress else 1f)
                        1 -> SplashSceneBanter(progress = if (sceneIndex == 1) sceneProgress else 1f)
                        2 -> SplashSceneTripPlanning(progress = if (sceneIndex == 2) sceneProgress else 1f)
                        3 -> SplashSceneSplitExpenses(progress = if (sceneIndex == 3) sceneProgress else 1f)
                        4 -> SplashSceneInstantSettlement(progress = if (sceneIndex == 4) sceneProgress else 1f)
                        else -> SplashSceneLogoReveal(
                            progress = if (sceneIndex == 5) sceneProgress else 1f,
                            onGetStarted = { finishSplash() }
                        )
                    }
                }
            }

            // Optional Debug / Preview Controls
            if (showDebugControls) {
                SplashDebugControlsBar(
                    sceneIndex = sceneIndex,
                    isPlaying = isPlaying,
                    speedMultiplier = speedMultiplier,
                    onTogglePlay = { isPlaying = !isPlaying },
                    onReplay = {
                        sceneIndex = 0
                        sceneElapsedMs = 0f
                        isPlaying = true
                    },
                    onToggleSpeed = {
                        speedMultiplier = if (speedMultiplier >= 1.4f) 1f else 1.5f
                    },
                    onJumpScene = { target ->
                        sceneIndex = target.coerceIn(0, SPLASH_SCENE_DURATIONS_MS.lastIndex)
                        sceneElapsedMs = 0f
                    }
                )
                Spacer(Modifier.height(10.dp))
            }

            // Slim 6-segment bottom progress bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(SPLASH_SCENE_DURATIONS_MS.size) { idx ->
                    val segFill = when {
                        idx < sceneIndex -> 1f
                        idx == sceneIndex -> sceneProgress
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.20f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(segFill)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFFBBF24), Color(0xFF34D399))
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashDebugControlsBar(
    sceneIndex: Int,
    isPlaying: Boolean,
    speedMultiplier: Float,
    onTogglePlay: () -> Unit,
    onReplay: () -> Unit,
    onToggleSpeed: () -> Unit,
    onJumpScene: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onTogglePlay)
                    .testTag("splash_debug_play_pause"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onReplay)
                    .testTag("splash_debug_replay"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = "Replay",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFFBBF24).copy(alpha = 0.24f),
                border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.55f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleSpeed)
                    .testTag("splash_debug_speed")
            ) {
                Text(
                    text = if (speedMultiplier >= 1.4f) "1.5x" else "1x",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            repeat(6) { idx ->
                val selected = idx == sceneIndex
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) Color(0xFF14B8A6) else Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onJumpScene(idx) }
                        .testTag("splash_debug_scene_${idx + 1}")
                ) {
                    Text(
                        text = "${idx + 1}",
                        color = if (selected) Color(0xFF04221E) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
