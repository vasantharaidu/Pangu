package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Semantic financial accents consistent across themes
val PanguCreditGreen = PanguBrandTokens.Positive
val PanguCreditGreenContainer = Color(0xFFDEF7EC)
val PanguDeficitCoral = PanguBrandTokens.Negative
val PanguDeficitCoralContainer = Color(0xFFFDE8E8)
val PanguExcessIndigo = PanguBrandTokens.Info
val PanguExcessIndigoContainer = Color(0xFFE8EAF6)
val PanguWarningAmber = PanguBrandTokens.Warning
val PanguWarningAmberContainer = Color(0xFFFEF3C7)
val PanguWhatsAppGreen = Color(0xFF1FAF54)

enum class PanguColorTheme(
    val displayName: String,
    val tamilSubtitle: String,
    val swatchPrimary: Color,
    val swatchAccent: Color,
    val isDark: Boolean,
    val isGlassTheme: Boolean,
    val glassOrbColors: Triple<Color, Color, Color>
) {
    LIQUID_GLASS(
        displayName = "Liquid Glass",
        tamilSubtitle = "திரவக் கண்ணாடி",
        swatchPrimary = PanguBrandTokens.Teal,
        swatchAccent = PanguBrandTokens.Gold,
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(PanguBrandTokens.Teal, PanguBrandTokens.Gold, Color(0xFF7ECFC0))
    ),
    AURORA_GLASS(
        displayName = "Aurora Glass",
        tamilSubtitle = "இருள் கண்ணாடி",
        swatchPrimary = Color(0xFF38BDF8),
        swatchAccent = Color(0xFF818CF8),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF0284C7), Color(0xFF6366F1), Color(0xFF14B8A6))
    ),
    PEACOCK_TEAL(
        displayName = "Peacock Teal",
        tamilSubtitle = "மயில் நீலம்",
        swatchPrimary = Color(0xFF0F3D3E),
        swatchAccent = Color(0xFFF59E0B),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF14B8A6), Color(0xFFF59E0B), Color(0xFF0F766E))
    ),
    MARIGOLD_WARMTH(
        displayName = "Marigold",
        tamilSubtitle = "சாமந்தி",
        swatchPrimary = Color(0xFFB45309),
        swatchAccent = Color(0xFF0F766E),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFF59E0B), Color(0xFF14B8A6), Color(0xFFFB923C))
    ),
    MALABAR_EMERALD(
        displayName = "Malabar Jade",
        tamilSubtitle = "மலபார் பச்சை",
        swatchPrimary = Color(0xFF065F46),
        swatchAccent = Color(0xFFEA580C),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF10B981), Color(0xFFF97316), Color(0xFF34D399))
    ),
    KANCHI_SILK(
        displayName = "Kanchi Silk",
        tamilSubtitle = "காஞ்சி பட்டு",
        swatchPrimary = Color(0xFF881337),
        swatchAccent = Color(0xFFD97706),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFF43F5E), Color(0xFFF59E0B), Color(0xFFEC4899))
    ),
    INDIGO_LEDGER(
        displayName = "Madras Indigo",
        tamilSubtitle = "நீலக் கணக்கு",
        swatchPrimary = Color(0xFF1E3A8A),
        swatchAccent = Color(0xFF0EA5E9),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF3B82F6), Color(0xFF06B6D4), Color(0xFF6366F1))
    ),
    CHOLA_BRONZE(
        displayName = "Chola Bronze",
        tamilSubtitle = "சோழ வெண்கலம்",
        swatchPrimary = Color(0xFF5C3D2E),
        swatchAccent = Color(0xFFC27803),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFD97706), Color(0xFFA16207), Color(0xFF78716C))
    ),
    LOTUS_ROSE(
        displayName = "Lotus Rose",
        tamilSubtitle = "தாமரை",
        swatchPrimary = Color(0xFF9D174D),
        swatchAccent = Color(0xFF0D9488),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFEC4899), Color(0xFF14B8A6), Color(0xFFF472B6))
    ),
    PAPER_MINIMAL(
        displayName = "Ivory Ledger",
        tamilSubtitle = "காகித ஏடு",
        swatchPrimary = Color(0xFF18181B),
        swatchAccent = Color(0xFF059669),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF94A3B8), Color(0xFF10B981), Color(0xFFCBD5E1))
    ),
    DECCAN_SLATE(
        displayName = "Deccan Slate",
        tamilSubtitle = "இருள் தளம்",
        swatchPrimary = Color(0xFF34D399),
        swatchAccent = Color(0xFFFBBF24),
        isDark = true,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFF0EA5E9))
    ),
    MIDNIGHT_JADE(
        displayName = "Midnight Jade",
        tamilSubtitle = "இரவு பச்சை",
        swatchPrimary = Color(0xFF2DD4BF),
        swatchAccent = Color(0xFFF59E0B),
        isDark = true,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF14B8A6), Color(0xFF0EA5E9), Color(0xFFF59E0B))
    );

    fun toColorScheme(): ColorScheme = when (this) {
        LIQUID_GLASS -> lightColorScheme(
            primary = PanguBrandTokens.Teal,
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD9EFEC),
            onPrimaryContainer = Color(0xFF073E3C),
            secondary = PanguBrandTokens.Gold,
            onSecondary = Color(0xFF26312D),
            secondaryContainer = Color(0xFFFFF1C7),
            onSecondaryContainer = Color(0xFF553A00),
            tertiary = PanguBrandTokens.Positive,
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFEEF4FC),
            onBackground = Color(0xFF0B172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0B172A),
            surfaceVariant = Color(0xFFE6F0ED),
            onSurfaceVariant = Color(0xFF405653),
            outline = Color(0xFFB9CFCA),
            error = PanguBrandTokens.Negative,
            errorContainer = PanguDeficitCoralContainer
        )
        AURORA_GLASS -> darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF022233),
            primaryContainer = Color(0xFF0C3B5E),
            onPrimaryContainer = Color(0xFFBAE6FD),
            secondary = Color(0xFF818CF8),
            onSecondary = Color(0xFF12153E),
            secondaryContainer = Color(0xFF292E6B),
            onSecondaryContainer = Color(0xFFE0E7FF),
            tertiary = Color(0xFF2DD4BF),
            onTertiary = Color(0xFF042F2E),
            background = Color(0xFF070D17),
            onBackground = Color(0xFFF0F6FF),
            surface = Color(0xFF111C2D),
            onSurface = Color(0xFFF0F6FF),
            surfaceVariant = Color(0xFF1A2940),
            onSurfaceVariant = Color(0xFF9DB4D0),
            outline = Color(0xFF324866),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        PEACOCK_TEAL -> lightColorScheme(
            primary = Color(0xFF0F3D3E),
            onPrimary = Color(0xFFFFFBEB),
            primaryContainer = Color(0xFFD0ECEB),
            onPrimaryContainer = Color(0xFF072526),
            secondary = Color(0xFFD97706),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF451A03),
            tertiary = Color(0xFF0E9F6E),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF7F6F2),
            onBackground = Color(0xFF132020),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF132020),
            surfaceVariant = Color(0xFFECEAE3),
            onSurfaceVariant = Color(0xFF475757),
            outline = Color(0xFFC9D1CE),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        MARIGOLD_WARMTH -> lightColorScheme(
            primary = Color(0xFFB45309),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFEDD5),
            onPrimaryContainer = Color(0xFF431407),
            secondary = Color(0xFF0F766E),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF115E59),
            background = Color(0xFFFFFAF5),
            onBackground = Color(0xFF23180F),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF23180F),
            surfaceVariant = Color(0xFFF4E8DC),
            onSurfaceVariant = Color(0xFF6B4F3B),
            outline = Color(0xFFDEC8B4)
        )
        MALABAR_EMERALD -> lightColorScheme(
            primary = Color(0xFF065F46),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD1FAE5),
            onPrimaryContainer = Color(0xFF064E3B),
            secondary = Color(0xFFEA580C),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFEDD5),
            onSecondaryContainer = Color(0xFF7C2D12),
            background = Color(0xFFF3F8F5),
            onBackground = Color(0xFF0D231B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0D231B),
            surfaceVariant = Color(0xFFE3EFE8),
            onSurfaceVariant = Color(0xFF3E5B4F),
            outline = Color(0xFFC0D7CB)
        )
        KANCHI_SILK -> lightColorScheme(
            primary = Color(0xFF881337),
            onPrimary = Color(0xFFFFFBEB),
            primaryContainer = Color(0xFFFFE4E6),
            onPrimaryContainer = Color(0xFF4C0519),
            secondary = Color(0xFFB45309),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF451A03),
            background = Color(0xFFFCF7F8),
            onBackground = Color(0xFF261017),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF261017),
            surfaceVariant = Color(0xFFF4E6EA),
            onSurfaceVariant = Color(0xFF68424E),
            outline = Color(0xFFE2C6CE)
        )
        INDIGO_LEDGER -> lightColorScheme(
            primary = Color(0xFF1E3A8A),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = Color(0xFF172554),
            secondary = Color(0xFF0284C7),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0C4A6E),
            background = Color(0xFFF5F8FC),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE6ECF7),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1)
        )
        CHOLA_BRONZE -> lightColorScheme(
            primary = Color(0xFF5C3D2E),
            onPrimary = Color(0xFFFFFBF5),
            primaryContainer = Color(0xFFEDE0D4),
            onPrimaryContainer = Color(0xFF2E1B12),
            secondary = Color(0xFFC27803),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF451A03),
            background = Color(0xFFFAF6F0),
            onBackground = Color(0xFF241913),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF241913),
            surfaceVariant = Color(0xFFEEE6DC),
            onSurfaceVariant = Color(0xFF645144),
            outline = Color(0xFFD8C9BA)
        )
        LOTUS_ROSE -> lightColorScheme(
            primary = Color(0xFF9D174D),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFCE7F3),
            onPrimaryContainer = Color(0xFF500724),
            secondary = Color(0xFF0D9488),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF134E4A),
            background = Color(0xFFFDF7FA),
            onBackground = Color(0xFF28111D),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF28111D),
            surfaceVariant = Color(0xFFF5E6EE),
            onSurfaceVariant = Color(0xFF6B4358),
            outline = Color(0xFFE5C7D7)
        )
        PAPER_MINIMAL -> lightColorScheme(
            primary = Color(0xFF18181B),
            onPrimary = Color(0xFFFAFAFA),
            primaryContainer = Color(0xFFE4E4E7),
            onPrimaryContainer = Color(0xFF09090B),
            secondary = Color(0xFF059669),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFD1FAE5),
            onSecondaryContainer = Color(0xFF064E3B),
            background = Color(0xFFF9F9F7),
            onBackground = Color(0xFF111113),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111113),
            surfaceVariant = Color(0xFFEEEEEC),
            onSurfaceVariant = Color(0xFF52525B),
            outline = Color(0xFFD4D4D8)
        )
        DECCAN_SLATE -> darkColorScheme(
            primary = Color(0xFF34D399),
            onPrimary = Color(0xFF042F21),
            primaryContainer = Color(0xFF0F4C3A),
            onPrimaryContainer = Color(0xFFA7F3D0),
            secondary = Color(0xFFFBBF24),
            onSecondary = Color(0xFF3B2200),
            secondaryContainer = Color(0xFF523805),
            onSecondaryContainer = Color(0xFFFDE68A),
            background = Color(0xFF0E1416),
            onBackground = Color(0xFFEDF2F4),
            surface = Color(0xFF161F22),
            onSurface = Color(0xFFEDF2F4),
            surfaceVariant = Color(0xFF212D31),
            onSurfaceVariant = Color(0xFFA0B3B8),
            outline = Color(0xFF34454B)
        )
        MIDNIGHT_JADE -> darkColorScheme(
            primary = Color(0xFF2DD4BF),
            onPrimary = Color(0xFF042F2E),
            primaryContainer = Color(0xFF114B47),
            onPrimaryContainer = Color(0xFF99F6E4),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF361D00),
            secondaryContainer = Color(0xFF4D2E05),
            onSecondaryContainer = Color(0xFFFDE68A),
            background = Color(0xFF091414),
            onBackground = Color(0xFFE6F4F3),
            surface = Color(0xFF102020),
            onSurface = Color(0xFFE6F4F3),
            surfaceVariant = Color(0xFF1A3030),
            onSurfaceVariant = Color(0xFF96B7B5),
            outline = Color(0xFF2D4B4A)
        )
    }

    companion object {
        fun fromNameOrDefault(name: String?): PanguColorTheme =
            entries.firstOrNull { it.name == name } ?: LIQUID_GLASS
    }
}
