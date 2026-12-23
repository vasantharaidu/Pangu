package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.util.PanguSoundEvent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CelebrationTrigger(
    val id: Long,
    val event: PanguSoundEvent,
    val label: String,
    val theme: PanguColorTheme,
    val layout: PanguLayoutPreset
)

/**
 * Non-blocking celebration overlay triggered when an expense is added, a settlement is confirmed,
 * or a user previews a Theme Pack's special effect.
 */
@Composable
fun PackCelebrationOverlay(
    trigger: CelebrationTrigger?,
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (trigger == null) return

    val progress = remember(trigger.id) { Animatable(0f) }
    LaunchedEffect(trigger.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
        )
        onFinished(trigger.id)
    }

    val p = progress.value
    val fadeOut = (1f - ((p - 0.65f) / 0.35f).coerceIn(0f, 1f))
    val primary = trigger.theme.swatchPrimary
    val accent = trigger.theme.swatchAccent
    val isComic = trigger.layout == PanguLayoutPreset.COMIC_PANEL
    val isHud = trigger.layout == PanguLayoutPreset.STARK_HUD
    val isStorm = trigger.theme == PanguColorTheme.THUNDER_STORM
    val isArcade = trigger.theme == PanguColorTheme.NEON_CYBER
    val isSakura = trigger.theme == PanguColorTheme.SAKURA_TOKYO
    val isNebula = trigger.theme == PanguColorTheme.COSMIC_NEBULA
    val isFrost = trigger.theme == PanguColorTheme.ARCTIC_FROST
    val isGoldDiamond = trigger.theme == PanguColorTheme.KANCHI_SILK ||
        trigger.theme == PanguColorTheme.OBSIDIAN_GOLD ||
        trigger.theme == PanguColorTheme.CHOLA_BRONZE ||
        trigger.theme == PanguColorTheme.RETRO_SEPIA ||
        isFrost

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.42f)
            val maxR = size.minDimension * 0.46f

            // Expanding energy rings (HUD reticle / diamond crest / tactical wave)
            val ringRadius1 = maxR * p * 1.15f
            val ringRadius2 = maxR * (p * 0.85f)
            if (isGoldDiamond) {
                val dPath = Path().apply {
                    moveTo(center.x, center.y - ringRadius1)
                    lineTo(center.x + ringRadius1, center.y)
                    lineTo(center.x, center.y + ringRadius1)
                    lineTo(center.x - ringRadius1, center.y)
                    close()
                }
                drawPath(
                    path = dPath,
                    color = accent.copy(alpha = fadeOut * 0.7f),
                    style = Stroke(width = 5f)
                )
            } else {
                drawCircle(
                    color = primary.copy(alpha = fadeOut * 0.55f),
                    radius = ringRadius1,
                    center = center,
                    style = Stroke(width = if (isComic) 10f else 5f)
                )
            }
            if (isHud || isStorm || isArcade || isNebula || isSakura) {
                drawCircle(
                    color = accent.copy(alpha = fadeOut * 0.65f),
                    radius = ringRadius2,
                    center = center,
                    style = Stroke(width = if (isSakura) 6f else 3f)
                )
            }

            // Lightning streaks for Stormbreaker / Armor HUD
            if (isStorm || isHud) {
                val boltCount = 8
                for (i in 0 until boltCount) {
                    val angle = (2.0 * PI * i / boltCount) + 0.25
                    val rStart = maxR * 0.16f + maxR * p * 0.22f
                    val rMid = rStart + maxR * 0.18f * p
                    val rEnd = rStart + maxR * 0.45f * p
                    val path = Path().apply {
                        moveTo(
                            center.x + (cos(angle) * rStart).toFloat(),
                            center.y + (sin(angle) * rStart).toFloat()
                        )
                        lineTo(
                            center.x + (cos(angle + 0.14) * rMid).toFloat(),
                            center.y + (sin(angle + 0.14) * rMid).toFloat()
                        )
                        lineTo(
                            center.x + (cos(angle) * rEnd).toFloat(),
                            center.y + (sin(angle) * rEnd).toFloat()
                        )
                    }
                    drawPath(
                        path = path,
                        color = (if (i % 2 == 0) accent else primary).copy(alpha = fadeOut * 0.85f),
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }
            }

            // Radial spark / pixel / confetti particles
            val particleCount = 18
            for (i in 0 until particleCount) {
                val angle = (2.0 * PI * i / particleCount) + (if (i % 2 == 0) 0.1 else -0.08)
                val speed = if (i % 3 == 0) 1.05f else 0.78f
                val dist = maxR * p * speed + 24f
                val x = center.x + (cos(angle) * dist).toFloat()
                val y = center.y + (sin(angle) * dist).toFloat() + (p * p * 36f)
                val dotColor = when (i % 3) {
                    0 -> primary
                    1 -> accent
                    else -> Color.White
                }
                val dotSize = if (isComic || isArcade) 11f * fadeOut + 2f else 8f * fadeOut + 2f
                if (isArcade) {
                    drawRect(
                        color = dotColor.copy(alpha = fadeOut * 0.92f),
                        topLeft = Offset(x - dotSize, y - dotSize),
                        size = androidx.compose.ui.geometry.Size(dotSize * 2f, dotSize * 2f)
                    )
                } else {
                    drawCircle(
                        color = dotColor.copy(alpha = fadeOut * 0.9f),
                        radius = dotSize,
                        center = Offset(x, y)
                    )
                }
            }
        }

        // Crisp pop-in confirmation badge
        val popScale = when {
            p < 0.22f -> 0.5f + (p / 0.22f) * 0.65f
            p < 0.35f -> 1.15f - ((p - 0.22f) / 0.13f) * 0.15f
            else -> 1f
        }
        Surface(
            shape = RoundedCornerShape(if (isComic) 6.dp else 999.dp),
            color = if (isComic) accent else primary,
            shadowElevation = 10.dp,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                    alpha = fadeOut
                }
                .padding(bottom = 120.dp)
        ) {
            Text(
                text = trigger.label,
                color = if (isComic) Color(0xFF0F172A) else Color.White,
                fontFamily = trigger.layout.displayFontFamily(),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}
