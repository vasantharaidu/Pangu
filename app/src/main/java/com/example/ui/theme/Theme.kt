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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.auth.findActivity

enum class PanguLayoutPreset(
    val displayName: String,
    val description: String,
    val fontLabel: String,
    val cardCornerRadius: Dp,
    val cardPadding: Dp,
    val itemSpacing: Dp,
    val cardElevation: Dp,
    val borderWidth: Dp,
    val isGlassStyle: Boolean = false
) {
    PILL_MODERN(
        displayName = "ColorOS-inspired Glass",
        description = "Luminous layers, soft depth & floating navigation",
        fontLabel = "Space Grotesk + Plus Jakarta",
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
        fontLabel = "Plus Jakarta + JetBrains Mono",
        cardCornerRadius = 18.dp,
        cardPadding = 16.dp,
        itemSpacing = 12.dp,
        cardElevation = 1.dp,
        borderWidth = 1.dp
    ),
    COMPACT_FINTECH(
        displayName = "Compact Fintech",
        description = "High-density scannable ledger rows",
        fontLabel = "Space Grotesk + JetBrains Mono",
        cardCornerRadius = 12.dp,
        cardPadding = 12.dp,
        itemSpacing = 8.dp,
        cardElevation = 0.dp,
        borderWidth = 1.dp
    ),
    EDITORIAL_CARDS(
        displayName = "Editorial Cards",
        description = "Magazine whitespace & bold serif headings",
        fontLabel = "Playfair Display + Lora",
        cardCornerRadius = 24.dp,
        cardPadding = 20.dp,
        itemSpacing = 16.dp,
        cardElevation = 3.dp,
        borderWidth = 0.6.dp
    ),
    SWISS_GRID(
        displayName = "Swiss Grid",
        description = "Sharp architectural borders, zero shadow",
        fontLabel = "Space Grotesk + Roboto Mono",
        cardCornerRadius = 6.dp,
        cardPadding = 14.dp,
        itemSpacing = 10.dp,
        cardElevation = 0.dp,
        borderWidth = 1.4.dp
    ),
    SERIF_LUXE(
        displayName = "Serif Luxe",
        description = "Refined serif figures & airy hairline cards",
        fontLabel = "Playfair Display + Plus Jakarta",
        cardCornerRadius = 20.dp,
        cardPadding = 18.dp,
        itemSpacing = 14.dp,
        cardElevation = 2.dp,
        borderWidth = 0.8.dp
    ),
    SOFT_BUBBLE(
        displayName = "Soft Bubble",
        description = "Ultra-rounded pill cards with friendly modern type",
        fontLabel = "Outfit Geometric Sans",
        cardCornerRadius = 30.dp,
        cardPadding = 18.dp,
        itemSpacing = 14.dp,
        cardElevation = 7.dp,
        borderWidth = 0.5.dp
    ),
    TERMINAL_MONO(
        displayName = "Terminal Mono",
        description = "Receipt-style monospace grid & razor alignment",
        fontLabel = "JetBrains Mono + Roboto Mono",
        cardCornerRadius = 8.dp,
        cardPadding = 14.dp,
        itemSpacing = 9.dp,
        cardElevation = 0.dp,
        borderWidth = 1.25.dp
    ),
    WARM_JOURNAL(
        displayName = "Warm Journal",
        description = "Calm bookish notebook rhythm & soft borders",
        fontLabel = "Lora Serif + Plus Jakarta",
        cardCornerRadius = 16.dp,
        cardPadding = 17.dp,
        itemSpacing = 13.dp,
        cardElevation = 2.dp,
        borderWidth = 0.9.dp
    ),
    STARK_HUD(
        displayName = "Stark HUD",
        description = "Tactical glass visor cards & sharp armor-tech type",
        fontLabel = "Chakra Petch + JetBrains Mono",
        cardCornerRadius = 10.dp,
        cardPadding = 15.dp,
        itemSpacing = 11.dp,
        cardElevation = 6.dp,
        borderWidth = 1.6.dp,
        isGlassStyle = true
    ),
    COMIC_PANEL(
        displayName = "Comic Panel",
        description = "Bold graphic-novel borders & punchy condensed titles",
        fontLabel = "Oswald + Plus Jakarta",
        cardCornerRadius = 4.dp,
        cardPadding = 15.dp,
        itemSpacing = 12.dp,
        cardElevation = 0.dp,
        borderWidth = 2.4.dp
    ),
    COMMAND_GRID(
        displayName = "Command Grid",
        description = "Heroic mission-brief cards & sleek wide geometry",
        fontLabel = "Rajdhani + Roboto Mono",
        cardCornerRadius = 14.dp,
        cardPadding = 15.dp,
        itemSpacing = 10.dp,
        cardElevation = 4.dp,
        borderWidth = 1.5.dp
    );

    fun displayFontFamily(): FontFamily = when (this) {
        PILL_MODERN, COMPACT_FINTECH, SWISS_GRID -> SpaceGroteskFamily
        CLASSIC_LEDGER -> PlusJakartaSansFamily
        EDITORIAL_CARDS, SERIF_LUXE -> PlayfairDisplayFamily
        SOFT_BUBBLE -> OutfitFamily
        TERMINAL_MONO -> JetBrainsMonoFamily
        WARM_JOURNAL -> LoraFamily
        STARK_HUD -> ChakraPetchFamily
        COMIC_PANEL -> OswaldFamily
        COMMAND_GRID -> RajdhaniFamily
    }

    fun bodyFontFamily(): FontFamily = when (this) {
        EDITORIAL_CARDS -> LoraFamily
        SOFT_BUBBLE -> OutfitFamily
        TERMINAL_MONO -> RobotoMonoFamily
        STARK_HUD -> ChakraPetchFamily
        COMMAND_GRID -> RajdhaniFamily
        else -> PlusJakartaSansFamily
    }

    fun monoFontFamily(): FontFamily = when (this) {
        SWISS_GRID, TERMINAL_MONO, COMMAND_GRID -> RobotoMonoFamily
        else -> JetBrainsMonoFamily
    }

    fun toTypography() = panguTypographyFor(
        displayFamily = displayFontFamily(),
        bodyFamily = bodyFontFamily(),
        monoFamily = monoFontFamily()
    )

    companion object {
        fun fromNameOrDefault(name: String?): PanguLayoutPreset =
            entries.firstOrNull { it.name == name } ?: PILL_MODERN
    }
}

enum class PanguThemeMode(val displayName: String, val subtitle: String) {
    FOLLOW_PHONE("Follow Phone", "Auto Light / Dark"),
    LIGHT("Light", "Always Bright"),
    DARK("Dark", "Always Dark"),
    CUSTOM("Custom", "Chosen Palette");

    companion object {
        fun fromNameOrDefault(name: String?): PanguThemeMode =
            entries.firstOrNull { it.name == name } ?: FOLLOW_PHONE
    }
}

fun resolveAdaptiveTheme(
    selectedTheme: PanguColorTheme,
    themeMode: PanguThemeMode,
    systemIsDark: Boolean
): PanguColorTheme = when (themeMode) {
    PanguThemeMode.FOLLOW_PHONE -> if (systemIsDark) PanguColorTheme.AURORA_GLASS else PanguColorTheme.LIQUID_GLASS
    PanguThemeMode.LIGHT -> if (selectedTheme.isDark) PanguColorTheme.LIQUID_GLASS else selectedTheme
    PanguThemeMode.DARK -> if (selectedTheme.isDark) selectedTheme else PanguColorTheme.AURORA_GLASS
    PanguThemeMode.CUSTOM -> selectedTheme
}

val LocalPanguLayout = staticCompositionLocalOf { PanguLayoutPreset.PILL_MODERN }
val LocalPanguTheme = staticCompositionLocalOf { PanguColorTheme.LIQUID_GLASS }

@Composable
fun PanguTheme(
    theme: PanguColorTheme = PanguColorTheme.LIQUID_GLASS,
    layoutPreset: PanguLayoutPreset = PanguLayoutPreset.PILL_MODERN,
    useDynamicColor: Boolean = false,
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
    val rawScheme = if (useDynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        if (theme.isDark) androidx.compose.material3.dynamicDarkColorScheme(view.context)
        else androidx.compose.material3.dynamicLightColorScheme(view.context)
    } else {
        theme.toColorScheme()
    }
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
    val onErrorResolved = if (theme.isDark) Color(0xFF2B0707) else Color.White
    val onErrorContainerResolved = if (theme.isDark) Color(0xFFFECACA) else Color(0xFF5F1414)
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
        outline = outline,
        outlineVariant = outline.copy(alpha = if (theme.isDark) 0.45f else 0.55f),
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceVariant,
        surfaceContainerHighest = surfaceVariant,
        onError = onErrorResolved,
        onErrorContainer = onErrorContainerResolved
    )
    CompositionLocalProvider(
        LocalPanguLayout provides layoutPreset,
        LocalPanguTheme provides theme,
        androidx.compose.material3.LocalContentColor provides animatedScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = layoutPreset.toTypography(),
            shapes = shapes,
            content = content
        )
    }
}

@Composable
fun panguSwitchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedBorderColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline
)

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
