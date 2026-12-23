package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    val subtitle: String = "",
    val theme: PanguColorTheme,
    val layout: PanguLayoutPreset,
    val isChristmasSeason: Boolean = false
)

/**
 * Non-blocking animated popup window + theme/festival Canvas FX triggered on transactions
 * (added / updated / deleted / removed), settlement confirmation, cycle revert, group reset,
 * or Theme Pack preview/apply.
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
            animationSpec = tween(durationMillis = 1450, easing = FastOutSlowInEasing)
        )
        onFinished(trigger.id)
    }

    val p = progress.value
    val fadeOut = (1f - ((p - 0.72f) / 0.28f).coerceIn(0f, 1f))
    val primary = trigger.theme.swatchPrimary
    val accent = trigger.theme.swatchAccent
    val isComic = trigger.layout == PanguLayoutPreset.COMIC_PANEL
    val isHud = trigger.layout == PanguLayoutPreset.STARK_HUD
    val isStorm = trigger.theme == PanguColorTheme.THUNDER_STORM
    val isArcade = trigger.theme == PanguColorTheme.NEON_CYBER
    val isSakura = trigger.theme == PanguColorTheme.SAKURA_TOKYO
    val isNebula = trigger.theme == PanguColorTheme.COSMIC_NEBULA
    val isFrost = trigger.theme == PanguColorTheme.ARCTIC_FROST
    val isCoffee = trigger.theme == PanguColorTheme.CHOLA_BRONZE ||
        trigger.theme == PanguColorTheme.SAFFRON_SUNRISE ||
        trigger.theme == PanguColorTheme.RETRO_SEPIA
    val isGoldDiamond = trigger.theme == PanguColorTheme.KANCHI_SILK ||
        trigger.theme == PanguColorTheme.OBSIDIAN_GOLD ||
        trigger.theme == PanguColorTheme.CHOLA_BRONZE ||
        trigger.theme == PanguColorTheme.RETRO_SEPIA ||
        isFrost
    val isDelete = trigger.event == PanguSoundEvent.EXPENSE_DELETED
    val isChristmas = trigger.isChristmasSeason

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.43f)
            val maxR = size.minDimension * 0.46f

            // Expanding ring / diamond burst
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
                    color = accent.copy(alpha = fadeOut * 0.72f),
                    style = Stroke(width = 5f)
                )
            } else {
                val ringColor = if (isDelete) Color(0xFFEF4444) else primary
                drawCircle(
                    color = ringColor.copy(alpha = fadeOut * 0.55f),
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
                    style = Stroke(width = if (isSakura) 6f else 3.5f)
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

            // Cozy ascending chai/coffee aroma waves
            if (isCoffee && !isChristmas) {
                for (s in -1..1) {
                    val sx = center.x + s * 42f
                    val steamPath = Path().apply {
                        val baseY = center.y - 30f - p * 95f
                        moveTo(sx, baseY + 55f)
                        cubicTo(
                            sx - 18f, baseY + 32f,
                            sx + 18f, baseY + 12f,
                            sx, baseY - 12f
                        )
                    }
                    drawPath(
                        path = steamPath,
                        color = Color(0xFFFDE68A).copy(alpha = fadeOut * 0.7f),
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                }
            }

            // Christmas FX: Falling snow, twinkling golden stars, swinging jingle bells & Santa sleigh across top
            if (isChristmas) {
                // Falling snowflakes + stars around the celebration burst
                for (i in 0 until 18) {
                    val angle = (2.0 * PI * i / 18.0)
                    val dist = maxR * (0.28f + p * 0.82f)
                    val x = center.x + (cos(angle) * dist).toFloat()
                    val y = center.y + (sin(angle) * dist * 0.85f).toFloat() + p * 54f
                    if (i % 2 == 0) {
                        drawCircle(
                            color = Color.White.copy(alpha = fadeOut * 0.92f),
                            radius = (5.5f - (i % 3)) * (0.7f + 0.3f * fadeOut),
                            center = Offset(x, y)
                        )
                    } else {
                        drawStarBurst(
                            cx = x,
                            cy = y,
                            outerR = 9f * fadeOut + 2f,
                            color = Color(0xFFFACC15).copy(alpha = fadeOut * 0.95f)
                        )
                    }
                }
                // Santa sleigh + 2 reindeer silhouette soaring across the top arc
                val sleighX = size.width * (-0.1f + 1.2f * p)
                val sleighY = center.y - maxR * 0.85f - sin(p * PI).toFloat() * 38f
                val sleighColor = Color(0xFFFDE047).copy(alpha = fadeOut * 0.95f)
                // Reindeer 1 & 2
                drawCircle(sleighColor, radius = 6f, center = Offset(sleighX + 64f, sleighY - 4f))
                drawCircle(sleighColor, radius = 6f, center = Offset(sleighX + 42f, sleighY - 2f))
                drawLine(sleighColor, Offset(sleighX + 14f, sleighY + 2f), Offset(sleighX + 64f, sleighY - 2f), strokeWidth = 2.2f)
                // Sleigh runner + Santa hat dot
                drawArc(
                    color = Color(0xFFEF4444).copy(alpha = fadeOut),
                    startAngle = 10f,
                    sweepAngle = 155f,
                    useCenter = false,
                    topLeft = Offset(sleighX - 18f, sleighY - 4f),
                    size = androidx.compose.ui.geometry.Size(34f, 18f),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
                drawCircle(Color(0xFFDC2626).copy(alpha = fadeOut), radius = 6.5f, center = Offset(sleighX - 2f, sleighY - 8f))
                drawCircle(Color.White.copy(alpha = fadeOut), radius = 2.5f, center = Offset(sleighX - 7f, sleighY - 13f))
            }

            // Radial confetti / pixels / petals
            val particleCount = 18
            for (i in 0 until particleCount) {
                val angle = (2.0 * PI * i / particleCount) + (if (i % 2 == 0) 0.1 else -0.08)
                val speed = if (i % 3 == 0) 1.05f else 0.78f
                val dist = maxR * p * speed + 24f
                val x = center.x + (cos(angle) * dist).toFloat()
                val y = center.y + (sin(angle) * dist).toFloat() + (p * p * 36f)
                val dotColor = when {
                    isChristmas && i % 2 == 0 -> Color(0xFFDC2626)
                    isChristmas -> Color(0xFF22C55E)
                    isDelete && i % 2 == 0 -> Color(0xFFF87171)
                    i % 3 == 0 -> primary
                    i % 3 == 1 -> accent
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

        // Bouncy animated Transaction / Event Popup Card
        val popScale = when {
            p < 0.18f -> 0.52f + (p / 0.18f) * 0.60f
            p < 0.30f -> 1.12f - ((p - 0.18f) / 0.12f) * 0.12f
            else -> 1f
        }
        val popupBg = when {
            isDelete -> Color(0xFF7F1D1D)
            isChristmas -> Color(0xFF991B1B)
            isComic -> accent
            else -> primary
        }
        val contentInk = if (isComic && !isDelete && !isChristmas) Color(0xFF0F172A) else Color.White
        val eventIcon = when (trigger.event) {
            PanguSoundEvent.EXPENSE_ADDED -> Icons.Rounded.CheckCircle
            PanguSoundEvent.EXPENSE_UPDATED -> Icons.Rounded.Edit
            PanguSoundEvent.EXPENSE_DELETED -> Icons.Rounded.DeleteOutline
            PanguSoundEvent.SETTLEMENT_CONFIRMED -> Icons.Rounded.CheckCircle
            PanguSoundEvent.MONTH_REVERTED -> Icons.Rounded.Undo
            PanguSoundEvent.GROUP_RESET -> Icons.Rounded.RestartAlt
            else -> Icons.Rounded.AutoAwesome
        }

        Surface(
            shape = RoundedCornerShape(if (isComic) 10.dp else 22.dp),
            color = popupBg,
            border = BorderStroke(
                width = 1.5.dp,
                color = if (isChristmas) Color(0xFFFDE047) else Color.White.copy(alpha = 0.35f)
            ),
            shadowElevation = 14.dp,
            modifier = Modifier
                .widthIn(min = 210.dp, max = 310.dp)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                    alpha = fadeOut
                }
                .padding(horizontal = 24.dp)
                .padding(bottom = 110.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = eventIcon,
                    contentDescription = trigger.label,
                    tint = if (isChristmas) Color(0xFFFDE047) else contentInk,
                    modifier = Modifier.size(26.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isChristmas) "🔔 ${trigger.label} ⭐" else trigger.label,
                        color = contentInk,
                        fontFamily = trigger.layout.displayFontFamily(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.5.sp,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (trigger.subtitle.isNotBlank()) {
                        Text(
                            text = trigger.subtitle,
                            color = contentInk.copy(alpha = 0.90f),
                            fontFamily = trigger.layout.bodyFontFamily(),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawStarBurst(cx: Float, cy: Float, outerR: Float, color: Color) {
    val innerR = outerR * 0.44f
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = -PI / 2.0 + (PI * i / 5.0)
        val px = cx + (cos(angle) * r).toFloat()
        val py = cy + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path = path, color = color)
}
