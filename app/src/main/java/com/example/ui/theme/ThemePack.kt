package com.example.ui.theme

import androidx.annotation.DrawableRes
import com.example.R

enum class PanguPackCategory(val label: String) {
    HEROIC("Heroic"),
    GLASS("Glass"),
    CLASSIC("Classic")
}

/**
 * Curated 1-tap Theme Packs pairing a color palette, font family, card layout,
 * optional bundled hero artwork banner, special celebration effects, and chime/voice cues.
 */
enum class PanguThemePack(
    val displayName: String,
    val tamilSubtitle: String,
    val tagline: String,
    val category: PanguPackCategory,
    val theme: PanguColorTheme,
    val layout: PanguLayoutPreset,
    @DrawableRes val bannerRes: Int? = null,
    val isPremiumTier: Boolean = false,
    val fxLabel: String = "Spark Burst"
) {
    ARMOR_HUD(
        displayName = "Armor HUD",
        tamilSubtitle = "கவசத் திரை",
        tagline = "Crimson-gold visor art, arc sparks & tactical type",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.ARMORED_CRIMSON,
        layout = PanguLayoutPreset.STARK_HUD,
        bannerRes = R.drawable.img_pack_armor_hud,
        isPremiumTier = true,
        fxLabel = "Arc Reticle"
    ),
    SHIELD_ISSUE(
        displayName = "Shield Issue",
        tamilSubtitle = "கேடய அணி",
        tagline = "Cobalt-silver ring art, shockwave & bold geometry",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.SHIELD_COBALT,
        layout = PanguLayoutPreset.COMMAND_GRID,
        bannerRes = R.drawable.img_pack_shield_issue,
        isPremiumTier = true,
        fxLabel = "Pulse Wave"
    ),
    STORMBREAKER(
        displayName = "Stormbreaker",
        tamilSubtitle = "இடி மின்னல்",
        tagline = "Storm sky banner, lightning streaks & sharp HUD",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.THUNDER_STORM,
        layout = PanguLayoutPreset.STARK_HUD,
        bannerRes = R.drawable.img_pack_stormbreaker,
        isPremiumTier = true,
        fxLabel = "Lightning Flash"
    ),
    GAMMA_SMASH(
        displayName = "Gamma Smash",
        tamilSubtitle = "பச்சை அதிரடி",
        tagline = "Comic halftone art, punchy pop burst & Oswald",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.GAMMA_TITAN,
        layout = PanguLayoutPreset.COMIC_PANEL,
        bannerRes = R.drawable.img_pack_gamma_smash,
        isPremiumTier = true,
        fxLabel = "Comic Burst"
    ),
    VIBRANIUM_NOIR(
        displayName = "Vibranium Noir",
        tamilSubtitle = "வைப்ரேனியம்",
        tagline = "Royal violet weave art, energy ripple & Rajdhani",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.VIBRANIUM_ROYAL,
        layout = PanguLayoutPreset.COMMAND_GRID,
        bannerRes = R.drawable.img_pack_vibranium_noir,
        isPremiumTier = true,
        fxLabel = "Energy Ripple"
    ),
    QUANTUM_PULSE(
        displayName = "Quantum Pulse",
        tamilSubtitle = "குவாண்டம் ஒளி",
        tagline = "High-energy orange-cyan comic panel contrast",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.QUANTUM_NEXUS,
        layout = PanguLayoutPreset.COMIC_PANEL,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Portal Pop"
    ),
    COLOROS_GLASS(
        displayName = "ColorOS Glass",
        tamilSubtitle = "திரவக் கண்ணாடி",
        tagline = "Luminous frosted layers & floating modern dock",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.LIQUID_GLASS,
        layout = PanguLayoutPreset.PILL_MODERN,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Glass Shimmer"
    ),
    ROYAL_LEDGER(
        displayName = "Royal Ledger",
        tamilSubtitle = "தங்க ஏடு",
        tagline = "Obsidian gold dark luxury & Playfair serif",
        category = PanguPackCategory.CLASSIC,
        theme = PanguColorTheme.OBSIDIAN_GOLD,
        layout = PanguLayoutPreset.SERIF_LUXE,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Gold Spark"
    );

    fun isActive(currentTheme: PanguColorTheme, currentLayout: PanguLayoutPreset): Boolean =
        theme == currentTheme && layout == currentLayout

    val soundProfile: com.example.util.PanguSoundProfile
        get() = com.example.util.PanguSoundProfile.forSelection(theme, layout)

    companion object {
        fun findMatching(theme: PanguColorTheme, layout: PanguLayoutPreset): PanguThemePack? =
            entries.firstOrNull { it.theme == theme && it.layout == layout }
    }
}
