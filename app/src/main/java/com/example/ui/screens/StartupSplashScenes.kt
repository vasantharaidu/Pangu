package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PanguAnimatedButton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
private fun SplashGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(
            1.2.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.12f),
                    Color(0xFFFBBF24).copy(alpha = 0.28f)
                )
            )
        ),
        shadowElevation = 18.dp,
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(20.dp)) { content() }
    }
}

@Composable
private fun SplashCaption(eyebrow: String, title: String, subtitle: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = eyebrow.uppercase(),
            color = Color(0xFFFCD34D),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SpeechBubblePill(text: String, accent: Color, visibleScale: Float) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier.graphicsLayer {
            alpha = visibleScale.coerceIn(0f, 1f)
            scaleX = 0.72f + 0.28f * visibleScale.coerceIn(0f, 1f)
            scaleY = 0.72f + 0.28f * visibleScale.coerceIn(0f, 1f)
        }
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/** Scene 1 (0–3.5s): Evening kadai awning, glowing string lights, pouring brass kettle & bilingual bubbles. */
@Composable
internal fun SplashSceneTeaShop(progress: Float) {
    val inf = rememberInfiniteTransition(label = "s1")
    val steamPhase by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "steam"
    )
    val glowPulse by inf.animateFloat(
        initialValue = 0.65f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        SplashGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    // Striped kadai awning
                    val stripes = 7
                    val stripeW = w / stripes
                    repeat(stripes) { i ->
                        val color = if (i % 2 == 0) Color(0xFFB45309) else Color(0xFFFFE4B5)
                        drawRect(color = color, topLeft = Offset(i * stripeW, 0f), size = Size(stripeW, 38f))
                        drawCircle(
                            color = color,
                            radius = stripeW / 2f,
                            center = Offset(i * stripeW + stripeW / 2f, 38f)
                        )
                    }

                    // Warm glowing string lights
                    val bulbCount = 6
                    val stringPath = Path().apply {
                        moveTo(0f, 52f)
                        quadraticTo(w * 0.5f, 84f, w, 52f)
                    }
                    drawPath(stringPath, Color(0x88FDE68A), style = Stroke(width = 2.5f))
                    repeat(bulbCount) { idx ->
                        val t = (idx + 0.5f) / bulbCount
                        val bx = w * t
                        val by = 52f + 32f * (4f * t * (1f - t)) * 0.5f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFFFDE68A).copy(alpha = glowPulse), Color.Transparent),
                                center = Offset(bx, by + 6f),
                                radius = 26f
                            ),
                            radius = 26f,
                            center = Offset(bx, by + 6f)
                        )
                        drawCircle(Color(0xFFFFFBEB), radius = 5.5f, center = Offset(bx, by + 6f))
                    }

                    // Wooden kadai counter
                    drawRoundRect(
                        color = Color(0xFF4E2B19),
                        topLeft = Offset(w * 0.1f, h - 34f),
                        size = Size(w * 0.8f, 22f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )

                    // Glass tumblers
                    val cupPositions = listOf(w * 0.38f, w * 0.54f, w * 0.70f)
                    val chaiFill = (progress * 1.45f).coerceIn(0.15f, 0.78f)
                    cupPositions.forEachIndexed { idx, cx ->
                        val topY = h - 78f
                        val botY = h - 34f
                        val fillH = (botY - topY) * (if (idx == 0) chaiFill else (chaiFill - 0.12f * idx).coerceIn(0.1f, 0.7f))
                        drawRect(
                            color = Color(0xFFD97706),
                            topLeft = Offset(cx - 12f, botY - fillH),
                            size = Size(24f, fillH)
                        )
                        val cup = Path().apply {
                            moveTo(cx - 15f, topY)
                            lineTo(cx - 12f, botY)
                            lineTo(cx + 12f, botY)
                            lineTo(cx + 15f, topY)
                            close()
                        }
                        drawPath(cup, Color.White.copy(alpha = 0.72f), style = Stroke(width = 3f))

                        // Rising steam wisps
                        repeat(2) { sIdx ->
                            val sp = (steamPhase + sIdx * 0.5f + idx * 0.18f) % 1f
                            val sy = topY - 6f - sp * 34f
                            val sx = cx + sin(sp * PI.toFloat() * 2f) * 6f
                            drawCircle(
                                color = Color.White.copy(alpha = (1f - sp) * 0.42f),
                                radius = 4f + sp * 4f,
                                center = Offset(sx, sy)
                            )
                        }
                    }

                    // Tilted brass kettle pouring chai stream into first tumbler
                    val kx = w * 0.24f
                    val ky = h - 124f
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFCD34D), Color(0xFFB45309))),
                        radius = 30f,
                        center = Offset(kx, ky)
                    )
                    // Handle & lid
                    drawArc(
                        color = Color(0xFFF59E0B),
                        startAngle = 140f, sweepAngle = 170f, useCenter = false,
                        topLeft = Offset(kx - 42f, ky - 28f), size = Size(34f, 44f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                    drawLine(
                        color = Color(0xFFFDE68A),
                        start = Offset(kx + 22f, ky - 2f),
                        end = Offset(kx + 50f, ky + 10f),
                        strokeWidth = 9f,
                        cap = StrokeCap.Round
                    )
                    // Pouring chai stream
                    val streamEndY = (h - 76f) + (1f - (progress * 1.2f).coerceIn(0f, 1f)) * 12f
                    val streamPath = Path().apply {
                        moveTo(kx + 50f, ky + 10f)
                        quadraticTo(cupPositions.first() - 6f, ky + 28f, cupPositions.first(), streamEndY)
                    }
                    drawPath(streamPath, Color(0xFFD97706), style = Stroke(width = 5.5f, cap = StrokeCap.Round))
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SpeechBubblePill(
                        text = "\"Tea polama?\"",
                        accent = Color(0xFFFBBF24),
                        visibleScale = ((progress - 0.08f) / 0.28f)
                    )
                    SpeechBubblePill(
                        text = "\"Evening 5 PM sharp!\"",
                        accent = Color(0xFF14B8A6),
                        visibleScale = ((progress - 0.34f) / 0.28f)
                    )
                }
            }
        }
        SplashCaption(
            eyebrow = "Scene 1 • Tea Kadai",
            title = "Every plan starts over chai",
            subtitle = "From evening tea breaks to unforgettable trips"
        )
    }
}

/** Scene 2 (3.5–7s): Three bouncing teacup friend avatars laughing with banter pills & confetti. */
@Composable
internal fun SplashSceneBanter(progress: Float) {
    val inf = rememberInfiniteTransition(label = "s2")
    val bounce by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bounce"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        SplashGlassCard(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth().height(235.dp)) {
                // Confetti particles
                Canvas(modifier = Modifier.fillMaxWidth().height(235.dp)) {
                    val palette = listOf(Color(0xFFFBBF24), Color(0xFF34D399), Color(0xFFF472B6), Color(0xFF60A5FA), Color(0xFFFB923C))
                    repeat(18) { i ->
                        val angle = (i * 47f) * (PI / 180.0)
                        val spread = (progress * 1.15f).coerceIn(0f, 1f)
                        val x = size.width * 0.5f + cos(angle).toFloat() * (size.width * 0.44f * spread)
                        val y = size.height * 0.42f + sin(angle).toFloat() * (85f * spread) - (1f - spread) * 18f
                        drawCircle(
                            color = palette[i % palette.size].copy(alpha = (0.35f + 0.6f * (1f - abs(progress - 0.5f) * 1.2f)).coerceIn(0f, 0.9f)),
                            radius = 5f + (i % 3) * 2.5f,
                            center = Offset(x, y)
                        )
                    }
                }

                // Floating banter pills
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SpeechBubblePill("\"Next round mine 😄\"", Color(0xFFF472B6), (progress - 0.05f) / 0.25f)
                    SpeechBubblePill("\"Kolli Hills ah?\"", Color(0xFF60A5FA), (progress - 0.28f) / 0.25f)
                }

                // Three bouncing teacup friend avatars
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.Center).padding(top = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Triple("Arun", Color(0xFFF59E0B), 0f),
                        Triple("Divya", Color(0xFF14B8A6), 0.5f),
                        Triple("Karthik", Color(0xFFEC4899), 0.25f)
                    ).forEachIndexed { idx, (name, color, phase) ->
                        val yOffset = -12f * sin(((bounce + phase) % 1f) * PI.toFloat())
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.offset(y = yOffset.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(color.copy(alpha = 0.28f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(52.dp)) {
                                    // Teacup body
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(8f, 16f),
                                        size = Size(size.width - 18f, size.height - 22f),
                                        cornerRadius = CornerRadius(14f, 14f)
                                    )
                                    // Handle
                                    drawArc(
                                        color = color,
                                        startAngle = -75f, sweepAngle = 150f, useCenter = false,
                                        topLeft = Offset(size.width - 16f, 20f), size = Size(14f, 18f),
                                        style = Stroke(width = 4.5f)
                                    )
                                    // Happy laughing eyes + smile
                                    val ink = Color(0xFF1A120D)
                                    drawLine(ink, Offset(16f, 27f), Offset(22f, 24f), strokeWidth = 3f, cap = StrokeCap.Round)
                                    drawLine(ink, Offset(30f, 24f), Offset(36f, 27f), strokeWidth = 3f, cap = StrokeCap.Round)
                                    drawArc(ink, 10f, 160f, false, Offset(18f, 29f), Size(16f, 11f), style = Stroke(width = 3f, cap = StrokeCap.Round))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (idx == 1) {
                                Text("HAHA!", color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
        SplashCaption(
            eyebrow = "Scene 2 • Good Vibes",
            title = "Jokes, banter & zero awkwardness",
            subtitle = "Keep the laughs flowing — let Pangu track the math"
        )
    }
}

/** Scene 3 (7–11s): Frosted Kolli Hills Road Trip card with animated dashed route & budget chips. */
@Composable
internal fun SplashSceneTripPlanning(progress: Float) {
    val dashOffset = progress * 60f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        SplashGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("UPCOMING PLAN", color = Color(0xFF5EEAD4), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text("Kolli Hills Road Trip", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF14B8A6).copy(alpha = 0.24f)
                    ) {
                        Text(
                            "70 hairpin bends",
                            color = Color(0xFF99F6E4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Animated dashed route with moving rider
                Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                    val w = size.width
                    val h = size.height
                    val p0 = Offset(24f, h - 22f)
                    val p1 = Offset(w * 0.34f, 10f)
                    val p2 = Offset(w * 0.66f, h - 10f)
                    val p3 = Offset(w - 26f, 24f)

                    val route = Path().apply {
                        moveTo(p0.x, p0.y)
                        cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                    }
                    drawPath(
                        route,
                        color = Color(0xFF5EEAD4).copy(alpha = 0.72f),
                        style = Stroke(
                            width = 5f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), -dashOffset)
                        )
                    )
                    // Start & destination pins
                    drawCircle(Color(0xFFFBBF24), 9f, p0)
                    drawCircle(Color(0xFF34D399), 11f, p3)
                    drawCircle(Color.White, 4.5f, p3)

                    // Moving rider along cubic Bézier
                    val t = (progress * 1.05f).coerceIn(0f, 1f)
                    val u = 1f - t
                    val rx = u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x
                    val ry = u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y
                    drawCircle(Color(0x66FBBF24), 22f, Offset(rx, ry))
                    drawCircle(Color(0xFFFBBF24), 11f, Offset(rx, ry))
                    drawCircle(Color(0xFF1A120D), 4f, Offset(rx, ry))
                }

                // Staggered budget chips with tabular numerals
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("₹1,200", "Fuel", 0.08f),
                        Triple("₹3,000", "Stay", 0.28f),
                        Triple("₹1,800", "Food", 0.48f)
                    ).forEach { (amt, label, delayFrac) ->
                        val vis = ((progress - delayFrac) / 0.25f).coerceIn(0f, 1f)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    alpha = vis
                                    translationY = (1f - vis) * 16f
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(amt, color = Color(0xFFFDE68A), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, style = TabularStyle)
                                Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        SplashCaption(
            eyebrow = "Scene 3 • Trip Planning",
            title = "Every rupee mapped clearly",
            subtitle = "Fuel, stay, snacks & tolls in one shared group"
        )
    }
}

/** Scene 4 (11–14.5s): Sliding ₹6,060 bill splitting into three ₹2,020 gold coins with checkmarks. */
@Composable
internal fun SplashSceneSplitExpenses(progress: Float) {
    val billEnter = (progress / 0.28f).coerceIn(0f, 1f)
    val splitPhase = ((progress - 0.28f) / 0.46f).coerceIn(0f, 1f)
    val checkPop = ((progress - 0.68f) / 0.26f).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        SplashGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFFBBF24).copy(alpha = 0.20f),
                    border = BorderStroke(1.2.dp, Color(0xFFFBBF24).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = billEnter
                            translationY = (1f - billEnter) * -36f
                        }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("TOTAL GROUP BILL", color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                            Text("Kolli Hills Weekend", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("₹6,060", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, style = TabularStyle)
                    }
                }

                // Animated gold coins flying to 3 friends
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("Arun", "Divya", "Karthik").forEachIndexed { idx, name ->
                        val startOffsetX = (1 - idx) * 78f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(74.dp)
                                    .graphicsLayer {
                                        translationX = startOffsetX * (1f - splitPhase)
                                        translationY = -28f * (1f - splitPhase)
                                        alpha = 0.2f + 0.8f * splitPhase
                                        scaleX = 0.65f + 0.35f * splitPhase
                                        scaleY = 0.65f + 0.35f * splitPhase
                                    }
                            ) {
                                Canvas(modifier = Modifier.size(68.dp)) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(Color(0xFFFEF08A), Color(0xFFF59E0B), Color(0xFFB45309))
                                        ),
                                        radius = size.minDimension / 2f
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.55f),
                                        radius = size.minDimension / 2f - 4f,
                                        style = Stroke(width = 2.5f)
                                    )
                                }
                                Text(
                                    "₹2,020",
                                    color = Color(0xFF2B1810),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = TabularStyle
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = checkPop
                                            scaleY = checkPop
                                        }
                                        .clip(CircleShape)
                                        .background(Color(0xFF10B981)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(name, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        SplashCaption(
            eyebrow = "Scene 4 • Fair Splits",
            title = "Exact integer-paise splits",
            subtitle = "₹6,060 split equally → ₹2,020 each, zero drift"
        )
    }
}

/** Scene 5 (14.5–18.5s): Glowing upi://pay Bézier arcs, live ₹2,020 → ₹0 countdown, shield check & WhatsApp ping. */
@Composable
internal fun SplashSceneInstantSettlement(progress: Float) {
    val countdownTarget = when {
        progress < 0.16f -> 2020
        progress < 0.72f -> ((1f - (progress - 0.16f) / 0.56f) * 2020f).toInt().coerceAtLeast(0)
        else -> 0
    }
    val displayedDue by animateIntAsState(targetValue = countdownTarget, animationSpec = tween(120), label = "due_countdown")
    val isSettled = displayedDue == 0
    val pingAlpha = ((progress - 0.52f) / 0.25f).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        SplashGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                    val left = Offset(52f, size.height - 20f)
                    val mid = Offset(size.width * 0.5f, 10f)
                    val right = Offset(size.width - 52f, size.height - 20f)

                    val arc = Path().apply {
                        moveTo(left.x, left.y)
                        quadraticTo(mid.x, mid.y, right.x, right.y)
                    }
                    drawPath(
                        arc,
                        color = Color(0xFF14B8A6).copy(alpha = 0.45f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), -progress * 90f))
                    )
                    // Moving glowing UPI dot
                    val t = (progress * 1.4f).coerceIn(0f, 1f)
                    val u = 1f - t
                    val px = u * u * left.x + 2 * u * t * mid.x + t * t * right.x
                    val py = u * u * left.y + 2 * u * t * mid.y + t * t * right.y
                    drawCircle(Color(0x8834D399), 20f, Offset(px, py))
                    drawCircle(Color(0xFF34D399), 9f, Offset(px, py))

                    drawCircle(Color(0xFFF59E0B), 18f, left)
                    drawCircle(Color(0xFF14B8A6), 18f, right)
                }

                Text(
                    text = "upi://pay",
                    color = Color(0xFF5EEAD4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isSettled) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "Settled",
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = if (isSettled) "₹0 Settled!" else "₹$displayedDue due",
                        color = if (isSettled) Color(0xFF34D399) else Color(0xFFFDE68A),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TabularStyle
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF22C55E).copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.6f)),
                    modifier = Modifier.graphicsLayer { alpha = pingAlpha; translationY = (1f - pingAlpha) * 10f }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(15.dp))
                        Text("WhatsApp reminder sent", color = Color(0xFFDCFCE7), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        SplashCaption(
            eyebrow = "Scene 5 • Instant Settlement",
            title = "Tap, pay & verify in seconds",
            subtitle = "Zero-friction UPI links with polite nudges"
        )
    }
}

/** Scene 6 (18.5–22s): Swirling reveal into Pangu · பங்கு teacup + split emblem & pulsing Get Started CTA. */
@Composable
internal fun SplashSceneLogoReveal(progress: Float, onGetStarted: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "s6")
    val pulse by inf.animateFloat(
        initialValue = 1f, targetValue = 1.045f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val swirl by inf.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "swirl"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(168.dp)) {
            Canvas(modifier = Modifier.size(168.dp).graphicsLayer { rotationZ = swirl }) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color(0xFFFBBF24), Color(0xFF14B8A6), Color(0xFFF472B6), Color(0xFFFBBF24))),
                    startAngle = 0f, sweepAngle = 310f, useCenter = false,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                modifier = Modifier.size(124.dp)
            ) {
                Canvas(modifier = Modifier.padding(24.dp)) {
                    val w = size.width
                    val h = size.height
                    // Steaming teacup + split emblem
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFDE68A), Color(0xFFF59E0B))),
                        topLeft = Offset(w * 0.14f, h * 0.34f),
                        size = Size(w * 0.66f, h * 0.50f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )
                    // Center split-share divider line
                    drawLine(Color(0xFF1A120D), Offset(w * 0.47f, h * 0.38f), Offset(w * 0.47f, h * 0.80f), strokeWidth = 4f, cap = StrokeCap.Round)
                    drawArc(
                        color = Color(0xFFFBBF24),
                        startAngle = -75f, sweepAngle = 150f, useCenter = false,
                        topLeft = Offset(w * 0.72f, h * 0.42f), size = Size(w * 0.22f, h * 0.30f),
                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                    )
                    // Steam curls
                    repeat(2) { i ->
                        val sx = w * (0.34f + i * 0.24f)
                        drawPath(
                            Path().apply {
                                moveTo(sx, h * 0.26f)
                                quadraticTo(sx - 8f, h * 0.16f, sx + 4f, h * 0.06f)
                            },
                            Color.White.copy(alpha = 0.85f),
                            style = Stroke(width = 4f, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Pangu · பங்கு",
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Sip. Laugh. Share.",
                color = Color(0xFFFDE68A),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
        }

        PanguAnimatedButton(
            onClick = onGetStarted,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFFBBF24),
                contentColor = Color(0xFF1A120D)
            ),
            modifier = Modifier
                .width(210.dp)
                .height(50.dp)
                .graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    alpha = (0.3f + 0.7f * (progress / 0.25f).coerceIn(0f, 1f))
                }
                .testTag("startup_splash_get_started_button")
        ) {
            Text("Get Started", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
