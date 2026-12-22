package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.auth.findActivity

enum class PanguLayoutPreset(
    val displayName: String,
    val description: String,
    val cardCornerRadius: Dp,
    val cardPadding: Dp,
    val itemSpacing: Dp,
    val cardElevation: Dp,
    val borderWidth: Dp,
    val isGlassStyle: Boolean = false
) {
    PILL_MODERN(
        displayName = "ColorOS-inspired Glass",
        description = "Pangu glass styling with luminous layers, soft depth & floating navigation",
        cardCornerRadius = 26.dp,
        cardPadding = 16.dp,
        itemSpacing = 12.dp,
        cardElevation = 6.dp,
        borderWidth = 1.2.dp,
        isGlassStyle = true
    ),
    CLASSIC_LEDGER(
        displayName = "Classic Ledger",
        description = "Balanced cards & crisp section rhythm",
        cardCornerRadius = 18.dp,
        cardPadding = 16.dp,
        itemSpacing = 12.dp,
        cardElevation = 1.dp,
        borderWidth = 1.dp
    ),
    COMPACT_FINTECH(
        displayName = "Compact Fintech",
        description = "High-density scannable ledger rows",
        cardCornerRadius = 12.dp,
        cardPadding = 12.dp,
        itemSpacing = 8.dp,
        cardElevation = 0.dp,
        borderWidth = 1.dp
    ),
    EDITORIAL_CARDS(
        displayName = "Editorial Cards",
        description = "Generous whitespace & bold metric blocks",
        cardCornerRadius = 24.dp,
        cardPadding = 20.dp,
        itemSpacing = 16.dp,
        cardElevation = 3.dp,
        borderWidth = 0.5.dp
    ),
    SWISS_GRID(
        displayName = "Swiss Grid",
        description = "Sharp architectural borders, zero shadow",
        cardCornerRadius = 6.dp,
        cardPadding = 14.dp,
        itemSpacing = 10.dp,
        cardElevation = 0.dp,
        borderWidth = 1.25.dp
    );

    companion object {
        fun fromNameOrDefault(name: String?): PanguLayoutPreset =
            entries.firstOrNull { it.name == name } ?: PILL_MODERN
    }
}

val LocalPanguLayout = staticCompositionLocalOf { PanguLayoutPreset.PILL_MODERN }
val LocalPanguTheme = staticCompositionLocalOf { PanguColorTheme.LIQUID_GLASS }

@Composable
fun PanguTheme(
    theme: PanguColorTheme = PanguColorTheme.LIQUID_GLASS,
    layoutPreset: PanguLayoutPreset = PanguLayoutPreset.PILL_MODERN,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !theme.isDark
            insetsController.isAppearanceLightNavigationBars = !theme.isDark
        }
    }

    val shapes = Shapes(
        small = RoundedCornerShape(layoutPreset.cardCornerRadius * 0.5f),
        medium = RoundedCornerShape(layoutPreset.cardCornerRadius),
        large = RoundedCornerShape(layoutPreset.cardCornerRadius * 1.25f)
    )
    val rawScheme = theme.toColorScheme()
    val animSpec = tween<Color>(durationMillis = 360)
    val primary by animateColorAsState(rawScheme.primary, animSpec, label = "theme_primary")
    val onPrimary by animateColorAsState(rawScheme.onPrimary, animSpec, label = "theme_onPrimary")
    val primaryContainer by animateColorAsState(rawScheme.primaryContainer, animSpec, label = "theme_primaryContainer")
    val onPrimaryContainer by animateColorAsState(rawScheme.onPrimaryContainer, animSpec, label = "theme_onPrimaryContainer")
    val secondary by animateColorAsState(rawScheme.secondary, animSpec, label = "theme_secondary")
    val onSecondary by animateColorAsState(rawScheme.onSecondary, animSpec, label = "theme_onSecondary")
    val secondaryContainer by animateColorAsState(rawScheme.secondaryContainer, animSpec, label = "theme_secondaryContainer")
    val onSecondaryContainer by animateColorAsState(rawScheme.onSecondaryContainer, animSpec, label = "theme_onSecondaryContainer")
    val tertiary by animateColorAsState(rawScheme.tertiary, animSpec, label = "theme_tertiary")
    val background by animateColorAsState(rawScheme.background, animSpec, label = "theme_background")
    val onBackground by animateColorAsState(rawScheme.onBackground, animSpec, label = "theme_onBackground")
    val surface by animateColorAsState(rawScheme.surface, animSpec, label = "theme_surface")
    val onSurface by animateColorAsState(rawScheme.onSurface, animSpec, label = "theme_onSurface")
    val surfaceVariant by animateColorAsState(rawScheme.surfaceVariant, animSpec, label = "theme_surfaceVariant")
    val onSurfaceVariant by animateColorAsState(rawScheme.onSurfaceVariant, animSpec, label = "theme_onSurfaceVariant")
    val outline by animateColorAsState(rawScheme.outline, animSpec, label = "theme_outline")
    val animatedScheme = rawScheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline
    )
    CompositionLocalProvider(
        LocalPanguLayout provides layoutPreset,
        LocalPanguTheme provides theme
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = PanguTypography,
            shapes = shapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    PanguTheme(content = content)
}

/**
 * Enforces tabular numerals (`fontFeatureSettings = "tnum"`) on every INR currency figure.
 */
@Composable
fun PanguAmountText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = style.copy(
            fontFeatureSettings = "tnum",
            fontWeight = fontWeight ?: style.fontWeight
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}
