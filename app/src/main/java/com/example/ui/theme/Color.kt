package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Semantic financial accents consistent across themes
val PanguCreditGreen = Color(0xFF0E9F6E)
val PanguCreditGreenContainer = Color(0xFFDEF7EC)
val PanguDeficitCoral = Color(0xFFD9463E)
val PanguDeficitCoralContainer = Color(0xFFFDE8E8)
val PanguExcessIndigo = Color(0xFF3F51B5)
val PanguExcessIndigoContainer = Color(0xFFE8EAF6)
val PanguWarningAmber = Color(0xFFD97706)
val PanguWarningAmberContainer = Color(0xFFFEF3C7)
val PanguWhatsAppGreen = Color(0xFF1FAF54)

// Dark-safe semantic tones so tinted cards and badges stay readable across all 24 themes
@androidx.compose.runtime.Composable
fun panguCreditFg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF34D399) else PanguCreditGreen
@androidx.compose.runtime.Composable
fun panguCreditBg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF064E3B).copy(alpha = 0.72f) else PanguCreditGreenContainer
@androidx.compose.runtime.Composable
fun panguDeficitFg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFFF87171) else PanguDeficitCoral
@androidx.compose.runtime.Composable
fun panguDeficitBg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF5F1B1B).copy(alpha = 0.72f) else PanguDeficitCoralContainer
@androidx.compose.runtime.Composable
fun panguWarningFg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFFFBBF24) else PanguWarningAmber
@androidx.compose.runtime.Composable
fun panguWarningBg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF4A3106).copy(alpha = 0.72f) else PanguWarningAmberContainer
@androidx.compose.runtime.Composable
fun panguExcessFg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF818CF8) else PanguExcessIndigo
@androidx.compose.runtime.Composable
fun panguExcessBg(): Color = if (LocalPanguTheme.current.isDark) Color(0xFF23285C).copy(alpha = 0.72f) else PanguExcessIndigoContainer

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
        swatchPrimary = Color(0xFF0A66FF),
        swatchAccent = Color(0xFF06B6D4),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF60A5FA), Color(0xFF2DD4BF), Color(0xFFA78BFA))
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
    ),
    SUNSET_GLASS(
        displayName = "Sunset Glass",
        tamilSubtitle = "மாலை கண்ணாடி",
        swatchPrimary = Color(0xFFE11D48),
        swatchAccent = Color(0xFFF59E0B),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFFB7185), Color(0xFFFBBF24), Color(0xFFF97316))
    ),
    EMERALD_PRISM(
        displayName = "Emerald Prism",
        tamilSubtitle = "மரகத ஒளி",
        swatchPrimary = Color(0xFF059669),
        swatchAccent = Color(0xFF0891B2),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF34D399), Color(0xFF22D3EE), Color(0xFF60A5FA))
    ),
    OBSIDIAN_GOLD(
        displayName = "Obsidian Gold",
        tamilSubtitle = "தங்க இருள்",
        swatchPrimary = Color(0xFFF59E0B),
        swatchAccent = Color(0xFFFDE68A),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFD97706), Color(0xFF92400E), Color(0xFFFBBF24))
    ),
    NEON_CYBER(
        displayName = "Neon Cyber",
        tamilSubtitle = "ஒளி நகரம்",
        swatchPrimary = Color(0xFF22D3EE),
        swatchAccent = Color(0xFFEC4899),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF06B6D4), Color(0xFFEC4899), Color(0xFF8B5CF6))
    ),
    LAVENDER_MIST(
        displayName = "Lavender Mist",
        tamilSubtitle = "வாடாமல்லி",
        swatchPrimary = Color(0xFF7C3AED),
        swatchAccent = Color(0xFFEC4899),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFA78BFA), Color(0xFFF472B6), Color(0xFF60A5FA))
    ),
    CORAL_REEF(
        displayName = "Coral Reef",
        tamilSubtitle = "பவளப் பாறை",
        swatchPrimary = Color(0xFF0E7490),
        swatchAccent = Color(0xFFF97316),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF06B6D4), Color(0xFFFB923C), Color(0xFF2DD4BF))
    ),
    ARMORED_CRIMSON(
        displayName = "Armored Crimson",
        tamilSubtitle = "கவசச் சிவப்பு",
        swatchPrimary = Color(0xFFDC2626),
        swatchAccent = Color(0xFFFBBF24),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFDC2626), Color(0xFFF59E0B), Color(0xFF38BDF8))
    ),
    SHIELD_COBALT(
        displayName = "Shield Cobalt",
        tamilSubtitle = "கேடய நீலம்",
        swatchPrimary = Color(0xFF1D4ED8),
        swatchAccent = Color(0xFFDC2626),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF2563EB), Color(0xFFEF4444), Color(0xFF93C5FD))
    ),
    THUNDER_STORM(
        displayName = "Thunder Storm",
        tamilSubtitle = "இடி மின்னல்",
        swatchPrimary = Color(0xFF38BDF8),
        swatchAccent = Color(0xFFEAB308),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF0EA5E9), Color(0xFF6366F1), Color(0xFFFACC15))
    ),
    GAMMA_TITAN(
        displayName = "Gamma Titan",
        tamilSubtitle = "பச்சை சக்தி",
        swatchPrimary = Color(0xFF22C55E),
        swatchAccent = Color(0xFFA855F7),
        isDark = true,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF16A34A), Color(0xFF9333EA), Color(0xFF84CC16))
    ),
    VIBRANIUM_ROYAL(
        displayName = "Vibranium Royal",
        tamilSubtitle = "வைப்ரேனியம்",
        swatchPrimary = Color(0xFFA855F7),
        swatchAccent = Color(0xFFF59E0B),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF9333EA), Color(0xFF4F46E5), Color(0xFFFBBF24))
    ),
    QUANTUM_NEXUS(
        displayName = "Quantum Nexus",
        tamilSubtitle = "குவாண்டம் ஒளி",
        swatchPrimary = Color(0xFFF97316),
        swatchAccent = Color(0xFF06B6D4),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFF97316), Color(0xFF06B6D4), Color(0xFFEC4899))
    ),
    SAKURA_TOKYO(
        displayName = "Sakura Glass",
        tamilSubtitle = "செர்ரி மலர்",
        swatchPrimary = Color(0xFFDB2777),
        swatchAccent = Color(0xFF6366F1),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFFF472B6), Color(0xFFA5B4FC), Color(0xFFFBCFE8))
    ),
    SAFFRON_SUNRISE(
        displayName = "Saffron Dawn",
        tamilSubtitle = "குங்கும உதயம்",
        swatchPrimary = Color(0xFFEA580C),
        swatchAccent = Color(0xFF0D9488),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFFB923C), Color(0xFFFACC15), Color(0xFF14B8A6))
    ),
    FOREST_CAMP(
        displayName = "Forest Camp",
        tamilSubtitle = "காட்டு இரவு",
        swatchPrimary = Color(0xFF10B981),
        swatchAccent = Color(0xFFF59E0B),
        isDark = true,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFF059669), Color(0xFFD97706), Color(0xFF047857))
    ),
    ARCTIC_FROST(
        displayName = "Arctic Frost",
        tamilSubtitle = "பனி ஒளி",
        swatchPrimary = Color(0xFF0284C7),
        swatchAccent = Color(0xFF64748B),
        isDark = false,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF7DD3FC), Color(0xFFCBD5E1), Color(0xFF38BDF8))
    ),
    COSMIC_NEBULA(
        displayName = "Cosmic Nebula",
        tamilSubtitle = "விண்வெளி ஒளி",
        swatchPrimary = Color(0xFF8B5CF6),
        swatchAccent = Color(0xFF06B6D4),
        isDark = true,
        isGlassTheme = true,
        glassOrbColors = Triple(Color(0xFF7C3AED), Color(0xFF06B6D4), Color(0xFFEC4899))
    ),
    RETRO_SEPIA(
        displayName = "Retro Paper",
        tamilSubtitle = "பழைய ஏடு",
        swatchPrimary = Color(0xFF78350F),
        swatchAccent = Color(0xFFB45309),
        isDark = false,
        isGlassTheme = false,
        glassOrbColors = Triple(Color(0xFFD6B98C), Color(0xFFB45309), Color(0xFFA8A29E))
    );

    fun toColorScheme(): ColorScheme = when (this) {
        LIQUID_GLASS -> lightColorScheme(
            primary = Color(0xFF0A66FF),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDCEBFF),
            onPrimaryContainer = Color(0xFF002664),
            secondary = Color(0xFF0891B2),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCFFAFE),
            onSecondaryContainer = Color(0xFF083344),
            tertiary = Color(0xFF6D28D9),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFEEF4FC),
            onBackground = Color(0xFF0B172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0B172A),
            surfaceVariant = Color(0xFFE1ECF9),
            onSurfaceVariant = Color(0xFF42556E),
            outline = Color(0xFFBBD0EA),
            error = PanguDeficitCoral,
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
        SUNSET_GLASS -> lightColorScheme(
            primary = Color(0xFFE11D48),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFE4E6),
            onPrimaryContainer = Color(0xFF881337),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF451A03),
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF78350F),
            tertiary = Color(0xFFEA580C),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFFFF4F0),
            onBackground = Color(0xFF2A1215),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF2A1215),
            surfaceVariant = Color(0xFFFCE7E2),
            onSurfaceVariant = Color(0xFF6E4448),
            outline = Color(0xFFF1C5C1),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        EMERALD_PRISM -> lightColorScheme(
            primary = Color(0xFF059669),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD1FAE5),
            onPrimaryContainer = Color(0xFF064E3B),
            secondary = Color(0xFF0891B2),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCFFAFE),
            onSecondaryContainer = Color(0xFF164E63),
            tertiary = Color(0xFF2563EB),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFECFBF7),
            onBackground = Color(0xFF0A2420),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0A2420),
            surfaceVariant = Color(0xFFD8F3EC),
            onSurfaceVariant = Color(0xFF335B55),
            outline = Color(0xFFA7DED1),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        OBSIDIAN_GOLD -> darkColorScheme(
            primary = Color(0xFFF59E0B),
            onPrimary = Color(0xFF241600),
            primaryContainer = Color(0xFF4B3206),
            onPrimaryContainer = Color(0xFFFDE68A),
            secondary = Color(0xFFE5C07B),
            onSecondary = Color(0xFF2A1E08),
            secondaryContainer = Color(0xFF3A2D15),
            onSecondaryContainer = Color(0xFFFEF3C7),
            tertiary = Color(0xFF34D399),
            onTertiary = Color(0xFF052E1E),
            background = Color(0xFF09090B),
            onBackground = Color(0xFFFAF6EE),
            surface = Color(0xFF151518),
            onSurface = Color(0xFFFAF6EE),
            surfaceVariant = Color(0xFF222126),
            onSurfaceVariant = Color(0xFFC0B6A2),
            outline = Color(0xFF3F382C),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        NEON_CYBER -> darkColorScheme(
            primary = Color(0xFF22D3EE),
            onPrimary = Color(0xFF00252C),
            primaryContainer = Color(0xFF094252),
            onPrimaryContainer = Color(0xFFA5F3FC),
            secondary = Color(0xFFEC4899),
            onSecondary = Color(0xFF35051F),
            secondaryContainer = Color(0xFF5A1238),
            onSecondaryContainer = Color(0xFFFBCFE8),
            tertiary = Color(0xFFA78BFA),
            onTertiary = Color(0xFF1F1047),
            background = Color(0xFF0A0818),
            onBackground = Color(0xFFF3F0FF),
            surface = Color(0xFF141129),
            onSurface = Color(0xFFF3F0FF),
            surfaceVariant = Color(0xFF201A3D),
            onSurfaceVariant = Color(0xFFB5ACDA),
            outline = Color(0xFF3A3168),
            error = Color(0xFFFB7185),
            errorContainer = Color(0xFF5F1426)
        )
        LAVENDER_MIST -> lightColorScheme(
            primary = Color(0xFF7C3AED),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFEDE9FE),
            onPrimaryContainer = Color(0xFF4C1D95),
            secondary = Color(0xFFDB2777),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFCE7F3),
            onSecondaryContainer = Color(0xFF831843),
            tertiary = Color(0xFF2563EB),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF6F2FF),
            onBackground = Color(0xFF1C1333),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1C1333),
            surfaceVariant = Color(0xFFEBE4FA),
            onSurfaceVariant = Color(0xFF584A7A),
            outline = Color(0xFFD2C4F2),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        CORAL_REEF -> lightColorScheme(
            primary = Color(0xFF0E7490),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFCFFAFE),
            onPrimaryContainer = Color(0xFF164E63),
            secondary = Color(0xFFF97316),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFEDD5),
            onSecondaryContainer = Color(0xFF7C2D12),
            tertiary = Color(0xFF0D9488),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF2FAFC),
            onBackground = Color(0xFF0E252D),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0E252D),
            surfaceVariant = Color(0xFFDFEFF4),
            onSurfaceVariant = Color(0xFF3E616D),
            outline = Color(0xFFB6D7E1),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        ARMORED_CRIMSON -> darkColorScheme(
            primary = Color(0xFFEF4444),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF5C1111),
            onPrimaryContainer = Color(0xFFFECACA),
            secondary = Color(0xFFFBBF24),
            onSecondary = Color(0xFF2B1A00),
            secondaryContainer = Color(0xFF4D3404),
            onSecondaryContainer = Color(0xFFFEF08A),
            tertiary = Color(0xFF38BDF8),
            onTertiary = Color(0xFF002133),
            background = Color(0xFF0C090B),
            onBackground = Color(0xFFFAF3F3),
            surface = Color(0xFF181113),
            onSurface = Color(0xFFFAF3F3),
            surfaceVariant = Color(0xFF2A1B1E),
            onSurfaceVariant = Color(0xFFD1B3B6),
            outline = Color(0xFF5A2B2F),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        SHIELD_COBALT -> lightColorScheme(
            primary = Color(0xFF1D4ED8),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = Color(0xFF1E3A8A),
            secondary = Color(0xFFDC2626),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFEE2E2),
            onSecondaryContainer = Color(0xFF7F1D1D),
            tertiary = Color(0xFF475569),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF3F6FC),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE2E8F5),
            onSurfaceVariant = Color(0xFF3E4C66),
            outline = Color(0xFF9FB2D4),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        THUNDER_STORM -> darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF021E2F),
            primaryContainer = Color(0xFF0D3A59),
            onPrimaryContainer = Color(0xFFBAE6FD),
            secondary = Color(0xFFFACC15),
            onSecondary = Color(0xFF2A2100),
            secondaryContainer = Color(0xFF483A04),
            onSecondaryContainer = Color(0xFFFEF08A),
            tertiary = Color(0xFF818CF8),
            onTertiary = Color(0xFF12153E),
            background = Color(0xFF070B16),
            onBackground = Color(0xFFEDF6FF),
            surface = Color(0xFF10192B),
            onSurface = Color(0xFFEDF6FF),
            surfaceVariant = Color(0xFF1B2842),
            onSurfaceVariant = Color(0xFF99B2D1),
            outline = Color(0xFF33527A),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        GAMMA_TITAN -> darkColorScheme(
            primary = Color(0xFF22C55E),
            onPrimary = Color(0xFF03210E),
            primaryContainer = Color(0xFF0B4622),
            onPrimaryContainer = Color(0xFFBBF7D0),
            secondary = Color(0xFFA855F7),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFF3B155E),
            onSecondaryContainer = Color(0xFFE9D5FF),
            tertiary = Color(0xFF84CC16),
            onTertiary = Color(0xFF142402),
            background = Color(0xFF070F0A),
            onBackground = Color(0xFFECFAF0),
            surface = Color(0xFF101D15),
            onSurface = Color(0xFFECFAF0),
            surfaceVariant = Color(0xFF1B2E22),
            onSurfaceVariant = Color(0xFF95BEA2),
            outline = Color(0xFF2E543B),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        VIBRANIUM_ROYAL -> darkColorScheme(
            primary = Color(0xFFA855F7),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF3F1A63),
            onPrimaryContainer = Color(0xFFE9D5FF),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF291700),
            secondaryContainer = Color(0xFF472C04),
            onSecondaryContainer = Color(0xFFFDE68A),
            tertiary = Color(0xFF6366F1),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFF090611),
            onBackground = Color(0xFFF5F0FF),
            surface = Color(0xFF140E21),
            onSurface = Color(0xFFF5F0FF),
            surfaceVariant = Color(0xFF231938),
            onSurfaceVariant = Color(0xFFBCA8D6),
            outline = Color(0xFF4C3375),
            error = Color(0xFFFB7185),
            errorContainer = Color(0xFF5F1426)
        )
        QUANTUM_NEXUS -> darkColorScheme(
            primary = Color(0xFFF97316),
            onPrimary = Color(0xFF240F00),
            primaryContainer = Color(0xFF542204),
            onPrimaryContainer = Color(0xFFFED7AA),
            secondary = Color(0xFF06B6D4),
            onSecondary = Color(0xFF002129),
            secondaryContainer = Color(0xFF06424F),
            onSecondaryContainer = Color(0xFFA5F3FC),
            tertiary = Color(0xFFEC4899),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFF090710),
            onBackground = Color(0xFFFFF5EE),
            surface = Color(0xFF14101F),
            onSurface = Color(0xFFFFF5EE),
            surfaceVariant = Color(0xFF241B35),
            onSurfaceVariant = Color(0xFFCBB8CE),
            outline = Color(0xFF52384D),
            error = Color(0xFFFB7185),
            errorContainer = Color(0xFF5F1426)
        )
        SAKURA_TOKYO -> lightColorScheme(
            primary = Color(0xFFDB2777),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFCE7F3),
            onPrimaryContainer = Color(0xFF831843),
            secondary = Color(0xFF6366F1),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE0E7FF),
            onSecondaryContainer = Color(0xFF312E81),
            tertiary = Color(0xFFF43F5E),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFFFF5F9),
            onBackground = Color(0xFF261220),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF261220),
            surfaceVariant = Color(0xFFF8E8F0),
            onSurfaceVariant = Color(0xFF6B475C),
            outline = Color(0xFFE7C2D5),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        SAFFRON_SUNRISE -> lightColorScheme(
            primary = Color(0xFFEA580C),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFEDD5),
            onPrimaryContainer = Color(0xFF7C2D12),
            secondary = Color(0xFF0D9488),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF134E4A),
            tertiary = Color(0xFFD97706),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFFFF8F1),
            onBackground = Color(0xFF24160A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF24160A),
            surfaceVariant = Color(0xFFF7EAE0),
            onSurfaceVariant = Color(0xFF6C4F3B),
            outline = Color(0xFFE4CBB7),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        FOREST_CAMP -> darkColorScheme(
            primary = Color(0xFF10B981),
            onPrimary = Color(0xFF022C22),
            primaryContainer = Color(0xFF064E3B),
            onPrimaryContainer = Color(0xFFA7F3D0),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF291800),
            secondaryContainer = Color(0xFF4B3005),
            onSecondaryContainer = Color(0xFFFDE68A),
            tertiary = Color(0xFF34D399),
            onTertiary = Color(0xFF042F21),
            background = Color(0xFF08110D),
            onBackground = Color(0xFFECFDF5),
            surface = Color(0xFF111E18),
            onSurface = Color(0xFFECFDF5),
            surfaceVariant = Color(0xFF1C2E26),
            onSurfaceVariant = Color(0xFF9AC2B0),
            outline = Color(0xFF2F4C3F),
            error = Color(0xFFF87171),
            errorContainer = Color(0xFF5B1B1B)
        )
        ARCTIC_FROST -> lightColorScheme(
            primary = Color(0xFF0284C7),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE0F2FE),
            onPrimaryContainer = Color(0xFF0C4A6E),
            secondary = Color(0xFF475569),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE2E8F0),
            onSecondaryContainer = Color(0xFF1E293B),
            tertiary = Color(0xFF06B6D4),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF2F8FC),
            onBackground = Color(0xFF0C1A24),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0C1A24),
            surfaceVariant = Color(0xFFE2EEF5),
            onSurfaceVariant = Color(0xFF415969),
            outline = Color(0xFFBCD4E2),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
        COSMIC_NEBULA -> darkColorScheme(
            primary = Color(0xFF8B5CF6),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF371C6D),
            onPrimaryContainer = Color(0xFFDDD6FE),
            secondary = Color(0xFF06B6D4),
            onSecondary = Color(0xFF002129),
            secondaryContainer = Color(0xFF084252),
            onSecondaryContainer = Color(0xFFA5F3FC),
            tertiary = Color(0xFFEC4899),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFF060612),
            onBackground = Color(0xFFF5F3FF),
            surface = Color(0xFF101024),
            onSurface = Color(0xFFF5F3FF),
            surfaceVariant = Color(0xFF1D1A3B),
            onSurfaceVariant = Color(0xFFB5B0D8),
            outline = Color(0xFF3F3870),
            error = Color(0xFFFB7185),
            errorContainer = Color(0xFF5F1426)
        )
        RETRO_SEPIA -> lightColorScheme(
            primary = Color(0xFF78350F),
            onPrimary = Color(0xFFFFFBEB),
            primaryContainer = Color(0xFFEDE0CC),
            onPrimaryContainer = Color(0xFF451A03),
            secondary = Color(0xFFB45309),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF451A03),
            tertiary = Color(0xFF0F766E),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF7F1E3),
            onBackground = Color(0xFF2B2118),
            surface = Color(0xFFFFFCF5),
            onSurface = Color(0xFF2B2118),
            surfaceVariant = Color(0xFFEDE4D2),
            onSurfaceVariant = Color(0xFF6B5B4A),
            outline = Color(0xFFD2C3A9),
            error = PanguDeficitCoral,
            errorContainer = PanguDeficitCoralContainer
        )
    }

    companion object {
        fun fromNameOrDefault(name: String?): PanguColorTheme =
            entries.firstOrNull { it.name == name } ?: LIQUID_GLASS
    }
}
