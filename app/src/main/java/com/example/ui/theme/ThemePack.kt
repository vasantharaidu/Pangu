package com.example.ui.theme

import androidx.annotation.DrawableRes
import com.example.R

enum class PanguPackCategory(val label: String) {
    HEROIC("Heroic"),
    FESTIVE("Festive & Retro"),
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
    NEON_ARCADE(
        displayName = "Neon Arcade",
        tamilSubtitle = "நியான் ஆட்டம்",
        tagline = "Electric cyan-magenta retro terminal & 8-bit coin FX",
        category = PanguPackCategory.FESTIVE,
        theme = PanguColorTheme.NEON_CYBER,
        layout = PanguLayoutPreset.TERMINAL_MONO,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Pixel Burst"
    ),
    TEMPLE_SILK(
        displayName = "Temple Silk",
        tamilSubtitle = "காஞ்சிப் பட்டு",
        tagline = "Festive maroon-gold silk & resonant temple bell",
        category = PanguPackCategory.FESTIVE,
        theme = PanguColorTheme.KANCHI_SILK,
        layout = PanguLayoutPreset.EDITORIAL_CARDS,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Gold Diamond"
    ),
    MADRAS_COFFEE(
        displayName = "Madras Coffee",
        tamilSubtitle = "ஃபில்டர் காபி",
        tagline = "Chola bronze warmth, journal serif & brass chime",
        category = PanguPackCategory.FESTIVE,
        theme = PanguColorTheme.CHOLA_BRONZE,
        layout = PanguLayoutPreset.WARM_JOURNAL,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Warm Spark"
    ),
    MONSOON_AURORA(
        displayName = "Monsoon Aurora",
        tamilSubtitle = "மழை ஒளி",
        tagline = "Midnight rain glass with glowing aurora ripple",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.AURORA_GLASS,
        layout = PanguLayoutPreset.PILL_MODERN,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Aurora Wave"
    ),
    SOLAR_SUNSET(
        displayName = "Solar Sunset",
        tamilSubtitle = "மாலை வெயில்",
        tagline = "Rose-amber golden hour bubbles & cheerful pop",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.SUNSET_GLASS,
        layout = PanguLayoutPreset.SOFT_BUBBLE,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Sunburst"
    ),
    EMERALD_ZEN(
        displayName = "Emerald Zen",
        tamilSubtitle = "மரகத அமைதி",
        tagline = "Calm emerald prism glass & crisp ledger balance",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.EMERALD_PRISM,
        layout = PanguLayoutPreset.CLASSIC_LEDGER,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Zen Ripple"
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
        fxLabel = "Gold Diamond"
    ),
    TOKYO_SAKURA(
        displayName = "Tokyo Sakura",
        tamilSubtitle = "செர்ரி மலர்",
        tagline = "Soft blossom glass bubbles & gentle pink glow",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.SAKURA_TOKYO,
        layout = PanguLayoutPreset.SOFT_BUBBLE,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Petal Burst"
    ),
    SAFFRON_DAWN(
        displayName = "Saffron Dawn",
        tamilSubtitle = "குங்கும உதயம்",
        tagline = "Warm morning saffron & calm journal typography",
        category = PanguPackCategory.FESTIVE,
        theme = PanguColorTheme.SAFFRON_SUNRISE,
        layout = PanguLayoutPreset.WARM_JOURNAL,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Sunburst"
    ),
    CAMPFIRE_PINES(
        displayName = "Forest Camp",
        tamilSubtitle = "காட்டு இரவு",
        tagline = "Deep pine green with glowing amber sparks",
        category = PanguPackCategory.CLASSIC,
        theme = PanguColorTheme.FOREST_CAMP,
        layout = PanguLayoutPreset.COMMAND_GRID,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Campfire Spark"
    ),
    ARCTIC_GLACIER(
        displayName = "Arctic Frost",
        tamilSubtitle = "பனி ஒளி",
        tagline = "Crisp glacier glass & razor-sharp Swiss grid",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.ARCTIC_FROST,
        layout = PanguLayoutPreset.SWISS_GRID,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Frost Shimmer"
    ),
    NEBULA_DRIFT(
        displayName = "Cosmic Nebula",
        tamilSubtitle = "விண்வெளி ஒளி",
        tagline = "Deep galaxy violet, cyan stars & tactical HUD",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.COSMIC_NEBULA,
        layout = PanguLayoutPreset.STARK_HUD,
        bannerRes = null,
        isPremiumTier = true,
        fxLabel = "Star Pulse"
    ),
    VINTAGE_PRESS(
        displayName = "Retro Paper",
        tamilSubtitle = "பழைய ஏடு",
        tagline = "Parchment cream editorial ledger & espresso ink",
        category = PanguPackCategory.CLASSIC,
        theme = PanguColorTheme.RETRO_SEPIA,
        layout = PanguLayoutPreset.EDITORIAL_CARDS,
        bannerRes = null,
        isPremiumTier = false,
        fxLabel = "Ink Stamp"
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
