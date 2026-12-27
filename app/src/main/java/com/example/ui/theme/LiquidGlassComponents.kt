package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tactile spring scale animation for buttons, chips, swatches, and interactive cards.
 */
@Composable
fun Modifier.panguPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pangu_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * ColorOS-inspired luminous animated atmospheric backdrop.
 * Draws slow-breathing translucent light orbs behind frosted glass surfaces so cards
 * and floating docks show layered depth and soft color highlights.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPanguTheme.current
    val layout = LocalPanguLayout.current
    val isGlassActive = layout.isGlassStyle || theme.isGlassTheme
    val bgBase = MaterialTheme.colorScheme.background

    if (!isGlassActive) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgBase),
            content = content
        )
        return
    }

    val (rawOrbA, rawOrbB, rawOrbC) = theme.glassOrbColors
    val orbA by animateColorAsState(rawOrbA, tween(450), label = "orb_a_color")
    val orbB by animateColorAsState(rawOrbB, tween(450), label = "orb_b_color")
    val orbC by animateColorAsState(rawOrbC, tween(450), label = "orb_c_color")
    val infinite = rememberInfiniteTransition(label = "liquid_glass_orbs")
    val driftX by infinite.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_drift_x"
    )
    val driftY by infinite.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_drift_y"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val topTint = if (theme.isDark) orbA.copy(alpha = 0.22f) else orbA.copy(alpha = 0.24f)
    val midTint = if (theme.isDark) orbB.copy(alpha = 0.18f) else orbB.copy(alpha = 0.20f)
    val bottomTint = if (theme.isDark) orbC.copy(alpha = 0.16f) else orbC.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBase)
            .drawBehind {
                val w = size.width
                val h = size.height

                // Primary top-left luminous lightfield
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topTint, Color.Transparent),
                        center = Offset(w * driftX * 0.65f, h * 0.10f),
                        radius = w * 0.92f * pulse
                    ),
                    radius = w * 0.92f * pulse,
                    center = Offset(w * driftX * 0.65f, h * 0.10f)
                )

                // Secondary mid-right aqua/accent refraction orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(midTint, Color.Transparent),
                        center = Offset(w * (1.05f - driftX * 0.35f), h * (0.36f + driftY * 0.22f)),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * (1.05f - driftX * 0.35f), h * (0.36f + driftY * 0.22f))
                )

                // Warm lower-left depth bloom behind floating dock
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomTint, Color.Transparent),
                        center = Offset(w * 0.24f, h * 0.88f),
                        radius = w * 0.78f * pulse
                    ),
                    radius = w * 0.78f * pulse,
                    center = Offset(w * 0.24f, h * 0.88f)
                )
            },
        content = content
    )
}

/**
 * Pangu glass surface inspired by ColorOS-style layered materials. Uses translucent
 * gradient fills, a specular rim, diagonal light reflection and a soft inner sheen.
 * This is a Compose glass treatment, not an OEM system-level backdrop blur.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color? = null,
    elevation: Dp = 8.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPanguTheme.current
    val isDark = theme.isDark
    val baseFill = tintColor ?: if (isDark) MaterialTheme.colorScheme.surface else Color(0xFFFFFFFF)
    val contentColor = remember(tintColor, isDark, baseFill) {
        when {
            tintColor == null -> if (isDark) Color(0xFFF3F6FC) else Color(0xFF0B172A)
            baseFill.alpha < 0.6f -> if (isDark) Color(0xFFF3F6FC) else Color(0xFF0B172A)
            baseFill.luminance() > 0.5f -> Color(0xFF0B172A)
            else -> Color(0xFFF3F6FC)
        }
    }

    val glassFillBrush = remember(baseFill, isDark, tintColor) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    baseFill.copy(alpha = if (tintColor != null) baseFill.alpha.coerceAtLeast(0.76f) else 0.80f),
                    baseFill.copy(alpha = if (tintColor != null) (baseFill.alpha * 0.88f).coerceAtLeast(0.62f) else 0.66f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    baseFill.copy(alpha = 0.88f),
                    baseFill.copy(alpha = 0.72f)
                )
            )
        }
    }

    val specularBorderBrush = remember(isDark, theme.swatchPrimary) {
        if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.38f),
                    theme.swatchPrimary.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color.White.copy(alpha = 0.48f),
                    theme.swatchPrimary.copy(alpha = 0.16f)
                )
            )
        }
    }

    val topSheenColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.58f)
    val shadowAmbient = if (isDark) Color.Black.copy(alpha = 0.45f) else theme.swatchPrimary.copy(alpha = 0.14f)

    val surfaceInteraction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = surfaceInteraction,
            indication = ripple(bounded = true),
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.panguPressScale(surfaceInteraction, 0.975f) else Modifier)
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = shadowAmbient,
                spotColor = shadowAmbient
            )
            .clip(shape)
            .background(glassFillBrush)
            .drawBehind {
                // Soft top-edge curved-glass specular highlight
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topSheenColor, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.36f
                    )
                )
                // Restrained diagonal reflection gives the surface a curved-glass highlight.
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isDark) 0.075f else 0.16f),
                            Color.Transparent
                        ),
                        start = Offset(0f, size.height * 0.12f),
                        end = Offset(size.width, size.height * 0.88f)
                    )
                )
            }
            .border(
                border = BorderStroke(1.2.dp, specularBorderBrush),
                shape = shape
            )
            .then(clickModifier)
            .padding(contentPadding)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

data class LiquidDockItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * ColorOS-inspired floating translucent navigation capsule dock.
 * Respects WindowInsets.navigationBars and enforces 48.dp+ touch targets.
 */
@Composable
fun LiquidGlassBottomDock(
    items: List<LiquidDockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPanguTheme.current
    val isDark = theme.isDark
    val dockShape = RoundedCornerShape(32.dp)

    val dockFill = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color(0xFF1A2838).copy(alpha = 0.84f),
                Color(0xFF0E1722).copy(alpha = 0.78f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.88f),
                Color(0xFFF3F8FF).copy(alpha = 0.76f)
            )
        )
    }

    val dockBorder = if (isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.40f),
                theme.swatchPrimary.copy(alpha = 0.30f),
                Color.White.copy(alpha = 0.12f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.96f),
                theme.swatchPrimary.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.65f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 16.dp,
                    shape = dockShape,
                    ambientColor = theme.swatchPrimary.copy(alpha = 0.22f),
                    spotColor = theme.swatchPrimary.copy(alpha = 0.22f)
                )
                .clip(dockShape)
                .background(dockFill)
                .border(1.25.dp, dockBorder, dockShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, item ->
                val selected = idx == selectedIndex
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.28f else 0.15f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "dock_pill_color"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "dock_content_color"
                )
                val iconSize by animateDpAsState(
                    targetValue = if (selected) 24.dp else 22.dp,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                    label = "dock_icon_size"
                )

                val iconLift by animateDpAsState(
                    targetValue = if (selected) (-2).dp else 0.dp,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                    label = "dock_icon_lift"
                )
                val tabInteraction = remember { MutableInteractionSource() }

                val pillShape = RoundedCornerShape(24.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .panguPressScale(tabInteraction, pressedScale = 0.91f)
                        .clip(pillShape)
                        .background(pillColor)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = if (isDark) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                    } else {
                                        Color.White.copy(alpha = 0.85f)
                                    },
                                    shape = pillShape
                                )
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = tabInteraction,
                            indication = ripple(bounded = true),
                            onClick = { onSelect(idx) }
                        )
                        .testTag(item.testTag)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier
                                .graphicsLayer { translationY = iconLift.toPx() }
                                .size(iconSize)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Small translucent glass pill badge for cycle labels and semantic highlights.
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPanguTheme.current
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier,
        shape = shape,
        color = accentColor.copy(alpha = if (theme.isDark) 0.24f else 0.14f),
        border = BorderStroke(
            width = 1.dp,
            color = if (theme.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.78f)
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/**
 * Tactile spring-animated primary Material 3 button with optional shimmer pulse on Christmas / theme modes.
 */
@Composable
fun PanguAnimatedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = androidx.compose.material3.ButtonDefaults.shape,
    colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.buttonColors(),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = colors,
        interactionSource = interaction,
        modifier = modifier.panguPressScale(interaction, pressedScale = 0.94f),
        content = content
    )
}

@Composable
fun PanguAnimatedOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = androidx.compose.material3.ButtonDefaults.outlinedShape,
    colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(),
    border: androidx.compose.foundation.BorderStroke? = androidx.compose.material3.ButtonDefaults.outlinedButtonBorder(enabled),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = colors,
        border = border,
        interactionSource = interaction,
        modifier = modifier.panguPressScale(interaction, pressedScale = 0.94f),
        content = content
    )
}

@Composable
fun PanguAnimatedTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.material3.ButtonDefaults.filledTonalShape,
    colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = colors,
        interactionSource = interaction,
        modifier = modifier.panguPressScale(interaction, pressedScale = 0.94f),
        content = content
    )
}

