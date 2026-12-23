package com.example.ui.theme

enum class PanguPackCategory(val label: String) {
    HEROIC("Heroic"),
    GLASS("Glass"),
    CLASSIC("Classic")
}

/**
 * Curated 1-tap Theme Packs pairing a color palette, font family, and card layout.
 */
enum class PanguThemePack(
    val displayName: String,
    val tamilSubtitle: String,
    val tagline: String,
    val category: PanguPackCategory,
    val theme: PanguColorTheme,
    val layout: PanguLayoutPreset
) {
    ARMOR_HUD(
        displayName = "Armor HUD",
        tamilSubtitle = "கவசத் திரை",
        tagline = "Crimson-gold visor glass & tactical tech type",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.ARMORED_CRIMSON,
        layout = PanguLayoutPreset.STARK_HUD
    ),
    SHIELD_ISSUE(
        displayName = "Shield Issue",
        tamilSubtitle = "கேடய அணி",
        tagline = "Crisp cobalt-red mission brief & bold geometry",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.SHIELD_COBALT,
        layout = PanguLayoutPreset.COMMAND_GRID
    ),
    STORMBREAKER(
        displayName = "Stormbreaker",
        tamilSubtitle = "இடி மின்னல்",
        tagline = "Electric sky-lightning HUD & sharp edges",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.THUNDER_STORM,
        layout = PanguLayoutPreset.STARK_HUD
    ),
    GAMMA_SMASH(
        displayName = "Gamma Smash",
        tamilSubtitle = "பச்சை அதிரடி",
        tagline = "Bold comic borders & condensed power titles",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.GAMMA_TITAN,
        layout = PanguLayoutPreset.COMIC_PANEL
    ),
    VIBRANIUM_NOIR(
        displayName = "Vibranium Noir",
        tamilSubtitle = "வைப்ரேனியம்",
        tagline = "Royal violet-gold dark grid & sleek Rajdhani",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.VIBRANIUM_ROYAL,
        layout = PanguLayoutPreset.COMMAND_GRID
    ),
    QUANTUM_PULSE(
        displayName = "Quantum Pulse",
        tamilSubtitle = "குவாண்டம் ஒளி",
        tagline = "High-energy orange-cyan comic panel contrast",
        category = PanguPackCategory.HEROIC,
        theme = PanguColorTheme.QUANTUM_NEXUS,
        layout = PanguLayoutPreset.COMIC_PANEL
    ),
    COLOROS_GLASS(
        displayName = "ColorOS Glass",
        tamilSubtitle = "திரவக் கண்ணாடி",
        tagline = "Luminous frosted layers & floating modern dock",
        category = PanguPackCategory.GLASS,
        theme = PanguColorTheme.LIQUID_GLASS,
        layout = PanguLayoutPreset.PILL_MODERN
    ),
    ROYAL_LEDGER(
        displayName = "Royal Ledger",
        tamilSubtitle = "தங்க ஏடு",
        tagline = "Obsidian gold dark luxury & Playfair serif",
        category = PanguPackCategory.CLASSIC,
        theme = PanguColorTheme.OBSIDIAN_GOLD,
        layout = PanguLayoutPreset.SERIF_LUXE
    );

    fun isActive(currentTheme: PanguColorTheme, currentLayout: PanguLayoutPreset): Boolean =
        theme == currentTheme && layout == currentLayout

    val soundProfile: com.example.util.PanguSoundProfile
        get() = com.example.util.PanguSoundProfile.forSelection(theme, layout)
}
