// Public client-side Firebase configuration (same project & Firestore database as the Pangu Android app).
// Access control is enforced strictly by Cloud Firestore Security Rules and Firebase Authentication.
export const PANGU_WEB_VERSION = "1.0.42";
export const PANGU_WEB_URL = "https://ourpangu.web.app";
export const PANGU_RELEASE_URL = "https://github.com/vasantharaidu/Pangu/releases/latest";
export const PANGU_CREATOR_EMAIL = "vasantharaidu@gmail.com";

export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyCZC5Tc2Eco7hbPfX2YH3bs4xfFPTnKQNo",
  authDomain: "gen-lang-client-0094084672.firebaseapp.com",
  projectId: "gen-lang-client-0094084672",
  storageBucket: "gen-lang-client-0094084672.firebasestorage.app",
  messagingSenderId: "522563862826",
  appId: "1:522563862826:android:f42b78e8dec08cc80b1e53"
};

export const FIRESTORE_DATABASE_ID = "ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd";

export const EXPENSE_CATEGORIES = [
  "Groceries",
  "Food & Dining",
  "Rent & Bills",
  "Utilities",
  "Transport",
  "Travel",
  "Shopping",
  "Medical",
  "Entertainment",
  "Household",
  "Other"
];

export const PANGU_CURRENCIES = [
  { code: "INR", symbol: "₹", name: "Indian Rupee", indian: true },
  { code: "USD", symbol: "$", name: "US Dollar", indian: false },
  { code: "EUR", symbol: "€", name: "Euro", indian: false },
  { code: "GBP", symbol: "£", name: "British Pound", indian: false },
  { code: "AED", symbol: "د.إ", name: "UAE Dirham", indian: false },
  { code: "SGD", symbol: "S$", name: "Singapore Dollar", indian: false },
  { code: "MYR", symbol: "RM", name: "Malaysian Ringgit", indian: false },
  { code: "SAR", symbol: "﷼", name: "Saudi Riyal", indian: false },
  { code: "QAR", symbol: "QR", name: "Qatari Riyal", indian: false },
  { code: "JPY", symbol: "¥", name: "Japanese Yen", indian: false },
  { code: "AUD", symbol: "A$", name: "Australian Dollar", indian: false },
  { code: "CAD", symbol: "C$", name: "Canadian Dollar", indian: false }
];

export const PANGU_THEMES = [
  { id: "LIQUID_GLASS", name: "Liquid Glass", tamil: "திரவக் கண்ணாடி", primary: "#0A66FF", accent: "#06B6D4", isDark: false, isGlass: true },
  { id: "AURORA_GLASS", name: "Aurora Glass", tamil: "இருள் கண்ணாடி", primary: "#38BDF8", accent: "#818CF8", isDark: true, isGlass: true },
  { id: "PEACOCK_TEAL", name: "Peacock Teal", tamil: "மயில் நீலம்", primary: "#0F3D3E", accent: "#F59E0B", isDark: false, isGlass: false },
  { id: "MARIGOLD_WARMTH", name: "Marigold", tamil: "சாமந்தி", primary: "#B45309", accent: "#0F766E", isDark: false, isGlass: false },
  { id: "MALABAR_EMERALD", name: "Malabar Jade", tamil: "மலபார் பச்சை", primary: "#065F46", accent: "#EA580C", isDark: false, isGlass: false },
  { id: "KANCHI_SILK", name: "Kanchi Silk", tamil: "காஞ்சி பட்டு", primary: "#881337", accent: "#D97706", isDark: false, isGlass: false },
  { id: "INDIGO_LEDGER", name: "Madras Indigo", tamil: "நீலக் கணக்கு", primary: "#1E3A8A", accent: "#0EA5E9", isDark: false, isGlass: false },
  { id: "CHOLA_BRONZE", name: "Chola Bronze", tamil: "சோழ வெண்கலம்", primary: "#5C3D2E", accent: "#C27803", isDark: false, isGlass: false },
  { id: "LOTUS_ROSE", name: "Lotus Rose", tamil: "தாமரை", primary: "#9D174D", accent: "#0D9488", isDark: false, isGlass: false },
  { id: "PAPER_MINIMAL", name: "Ivory Ledger", tamil: "காகித ஏடு", primary: "#18181B", accent: "#059669", isDark: false, isGlass: false },
  { id: "DECCAN_SLATE", name: "Deccan Slate", tamil: "இருள் தளம்", primary: "#34D399", accent: "#FBBF24", isDark: true, isGlass: false },
  { id: "MIDNIGHT_JADE", name: "Midnight Jade", tamil: "இரவு பச்சை", primary: "#2DD4BF", accent: "#F59E0B", isDark: true, isGlass: false },
  { id: "SUNSET_GLASS", name: "Sunset Glass", tamil: "மாலை கண்ணாடி", primary: "#E11D48", accent: "#F59E0B", isDark: false, isGlass: true },
  { id: "EMERALD_PRISM", name: "Emerald Prism", tamil: "மரகத ஒளி", primary: "#059669", accent: "#0891B2", isDark: false, isGlass: true },
  { id: "OBSIDIAN_GOLD", name: "Obsidian Gold", tamil: "தங்க இருள்", primary: "#F59E0B", accent: "#FDE68A", isDark: true, isGlass: true },
  { id: "NEON_CYBER", name: "Neon Cyber", tamil: "ஒளி நகரம்", primary: "#22D3EE", accent: "#EC4899", isDark: true, isGlass: true },
  { id: "LAVENDER_MIST", name: "Lavender Mist", tamil: "வாடாமல்லி", primary: "#7C3AED", accent: "#EC4899", isDark: false, isGlass: true },
  { id: "CORAL_REEF", name: "Coral Reef", tamil: "பவளப் பாறை", primary: "#0E7490", accent: "#F97316", isDark: false, isGlass: false },
  { id: "ARMORED_CRIMSON", name: "Armored Crimson", tamil: "கவசச் சிவப்பு", primary: "#EF4444", accent: "#FBBF24", isDark: true, isGlass: true },
  { id: "SHIELD_COBALT", name: "Shield Cobalt", tamil: "கேடய நீலம்", primary: "#1D4ED8", accent: "#DC2626", isDark: false, isGlass: false },
  { id: "THUNDER_STORM", name: "Thunder Storm", tamil: "இடி மின்னல்", primary: "#38BDF8", accent: "#FACC15", isDark: true, isGlass: true },
  { id: "GAMMA_TITAN", name: "Gamma Titan", tamil: "பச்சை சக்தி", primary: "#22C55E", accent: "#A855F7", isDark: true, isGlass: false },
  { id: "VIBRANIUM_ROYAL", name: "Vibranium Royal", tamil: "வைப்ரேனியம்", primary: "#A855F7", accent: "#F59E0B", isDark: true, isGlass: true },
  { id: "QUANTUM_NEXUS", name: "Quantum Nexus", tamil: "குவாண்டம் ஒளி", primary: "#F97316", accent: "#06B6D4", isDark: true, isGlass: true },
  { id: "SAKURA_TOKYO", name: "Sakura Glass", tamil: "செர்ரி மலர்", primary: "#DB2777", accent: "#6366F1", isDark: false, isGlass: true },
  { id: "SAFFRON_SUNRISE", name: "Saffron Dawn", tamil: "குங்கும உதயம்", primary: "#EA580C", accent: "#0D9488", isDark: false, isGlass: false },
  { id: "FOREST_CAMP", name: "Forest Camp", tamil: "காட்டு இரவு", primary: "#10B981", accent: "#F59E0B", isDark: true, isGlass: false },
  { id: "ARCTIC_FROST", name: "Arctic Frost", tamil: "பனி ஒளி", primary: "#0284C7", accent: "#64748B", isDark: false, isGlass: true },
  { id: "COSMIC_NEBULA", name: "Cosmic Nebula", tamil: "விண்வெளி ஒளி", primary: "#8B5CF6", accent: "#06B6D4", isDark: true, isGlass: true },
  { id: "RETRO_SEPIA", name: "Retro Paper", tamil: "பழைய ஏடு", primary: "#78350F", accent: "#B45309", isDark: false, isGlass: false }
];

export const PANGU_LAYOUTS = [
  { id: "PILL_MODERN", name: "ColorOS-inspired Glass", desc: "Luminous layers, soft depth & floating dock", fontLabel: "Space Grotesk + Plus Jakarta", displayFont: "'Space Grotesk', system-ui, sans-serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "26px", borderW: "1.2px", shadow: "0 8px 20px rgba(15,23,42,0.08)" },
  { id: "CLASSIC_LEDGER", name: "Classic Ledger", desc: "Balanced cards & crisp section rhythm", fontLabel: "Plus Jakarta + JetBrains Mono", displayFont: "'Plus Jakarta Sans', system-ui, sans-serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "18px", borderW: "1px", shadow: "0 2px 10px rgba(15,23,42,0.05)" },
  { id: "COMPACT_FINTECH", name: "Compact Fintech", desc: "High-density scannable ledger rows", fontLabel: "Space Grotesk + JetBrains Mono", displayFont: "'Space Grotesk', system-ui, sans-serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "12px", borderW: "1px", shadow: "none" },
  { id: "EDITORIAL_CARDS", name: "Editorial Cards", desc: "Magazine whitespace & bold serif headings", fontLabel: "Playfair Display + Lora", displayFont: "'Playfair Display', Georgia, serif", bodyFont: "'Lora', Georgia, serif", radius: "24px", borderW: "0.6px", shadow: "0 6px 18px rgba(15,23,42,0.06)" },
  { id: "SWISS_GRID", name: "Swiss Grid", desc: "Sharp architectural borders, zero shadow", fontLabel: "Space Grotesk + Roboto Mono", displayFont: "'Space Grotesk', system-ui, sans-serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "6px", borderW: "1.4px", shadow: "none" },
  { id: "SERIF_LUXE", name: "Serif Luxe", desc: "Refined serif figures & airy hairline cards", fontLabel: "Playfair Display + Plus Jakarta", displayFont: "'Playfair Display', Georgia, serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "20px", borderW: "0.8px", shadow: "0 4px 14px rgba(15,23,42,0.05)" },
  { id: "SOFT_BUBBLE", name: "Soft Bubble", desc: "Ultra-rounded pill cards with friendly modern type", fontLabel: "Outfit Geometric Sans", displayFont: "'Outfit', system-ui, sans-serif", bodyFont: "'Outfit', system-ui, sans-serif", radius: "30px", borderW: "0.5px", shadow: "0 10px 26px rgba(15,23,42,0.10)" },
  { id: "TERMINAL_MONO", name: "Terminal Mono", desc: "Receipt-style monospace grid & razor alignment", fontLabel: "JetBrains Mono + Roboto Mono", displayFont: "'JetBrains Mono', monospace", bodyFont: "'Roboto Mono', monospace", radius: "8px", borderW: "1.25px", shadow: "none" },
  { id: "WARM_JOURNAL", name: "Warm Journal", desc: "Calm bookish notebook rhythm & soft borders", fontLabel: "Lora Serif + Plus Jakarta", displayFont: "'Lora', Georgia, serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "16px", borderW: "0.9px", shadow: "0 4px 12px rgba(15,23,42,0.05)" },
  { id: "STARK_HUD", name: "Stark HUD", desc: "Tactical glass visor cards & sharp armor-tech type", fontLabel: "Chakra Petch + JetBrains Mono", displayFont: "'Chakra Petch', system-ui, sans-serif", bodyFont: "'Chakra Petch', system-ui, sans-serif", radius: "10px", borderW: "1.6px", shadow: "0 0 18px rgba(56,189,248,0.18)" },
  { id: "COMIC_PANEL", name: "Comic Panel", desc: "Bold graphic-novel borders & punchy condensed titles", fontLabel: "Oswald + Plus Jakarta", displayFont: "'Oswald', system-ui, sans-serif", bodyFont: "'Plus Jakarta Sans', system-ui, sans-serif", radius: "4px", borderW: "2.4px", shadow: "4px 4px 0 rgba(15,23,42,0.85)" },
  { id: "COMMAND_GRID", name: "Command Grid", desc: "Heroic mission-brief cards & sleek wide geometry", fontLabel: "Rajdhani + Roboto Mono", displayFont: "'Rajdhani', system-ui, sans-serif", bodyFont: "'Rajdhani', system-ui, sans-serif", radius: "14px", borderW: "1.5px", shadow: "0 6px 16px rgba(15,23,42,0.14)" }
];

export const PANGU_THEME_PACKS = [
  { id: "ARMOR_HUD", name: "Armor HUD", tamil: "கவசத் திரை", category: "HEROIC", tagline: "Crimson-gold visor art, arc sparks & tactical type", themeId: "ARMORED_CRIMSON", layoutId: "STARK_HUD", banner: "/images/img_pack_armor_hud.jpg", isPremiumTier: true, fxLabel: "Arc Reticle", bg: "#0C090B", card: "#181113", fg: "#FAF3F3", primary: "#EF4444", accent: "#FBBF24", border: "rgba(239,68,68,0.78)", radius: "10px", borderW: "1.6px", shadow: "0 0 14px rgba(239,68,68,0.22)" },
  { id: "SHIELD_ISSUE", name: "Shield Issue", tamil: "கேடய அணி", category: "HEROIC", tagline: "Cobalt-silver ring art, shockwave & bold geometry", themeId: "SHIELD_COBALT", layoutId: "COMMAND_GRID", banner: "/images/img_pack_shield_issue.jpg", isPremiumTier: true, fxLabel: "Pulse Wave", bg: "#F3F6FC", card: "#FFFFFF", fg: "#0F172A", primary: "#1D4ED8", accent: "#DC2626", border: "rgba(29,78,216,0.6)", radius: "14px", borderW: "1.5px", shadow: "0 4px 12px rgba(29,78,216,0.14)" },
  { id: "STORMBREAKER", name: "Stormbreaker", tamil: "இடி மின்னல்", category: "HEROIC", tagline: "Storm sky banner, lightning streaks & sharp HUD", themeId: "THUNDER_STORM", layoutId: "STARK_HUD", banner: "/images/img_pack_stormbreaker.jpg", isPremiumTier: true, fxLabel: "Lightning Flash", bg: "#070B16", card: "#10192B", fg: "#EDF6FF", primary: "#38BDF8", accent: "#FACC15", border: "rgba(56,189,248,0.78)", radius: "10px", borderW: "1.6px", shadow: "0 0 14px rgba(56,189,248,0.24)" },
  { id: "GAMMA_SMASH", name: "Gamma Smash", tamil: "பச்சை அதிரடி", category: "HEROIC", tagline: "Comic halftone art, punchy pop burst & Oswald", themeId: "GAMMA_TITAN", layoutId: "COMIC_PANEL", banner: "/images/img_pack_gamma_smash.jpg", isPremiumTier: true, fxLabel: "Comic Burst", bg: "#070F0A", card: "#101D15", fg: "#ECFAF0", primary: "#22C55E", accent: "#A855F7", border: "#ECFAF0", radius: "4px", borderW: "2.2px", shadow: "3px 3px 0 rgba(34,197,94,0.85)" },
  { id: "VIBRANIUM_NOIR", name: "Vibranium Noir", tamil: "வைப்ரேனியம்", category: "HEROIC", tagline: "Royal violet weave art, energy ripple & Rajdhani", themeId: "VIBRANIUM_ROYAL", layoutId: "COMMAND_GRID", banner: "/images/img_pack_vibranium_noir.jpg", isPremiumTier: true, fxLabel: "Energy Ripple", bg: "#090611", card: "#140E21", fg: "#F5F0FF", primary: "#A855F7", accent: "#F59E0B", border: "rgba(168,85,247,0.68)", radius: "14px", borderW: "1.5px", shadow: "0 4px 14px rgba(168,85,247,0.22)" },
  { id: "QUANTUM_PULSE", name: "Quantum Pulse", tamil: "குவாண்டம் ஒளி", category: "HEROIC", tagline: "High-energy orange-cyan comic panel contrast", themeId: "QUANTUM_NEXUS", layoutId: "COMIC_PANEL", banner: null, isPremiumTier: true, fxLabel: "Portal Pop", bg: "#090710", card: "#14101F", fg: "#FFF5EE", primary: "#F97316", accent: "#06B6D4", border: "#FFF5EE", radius: "4px", borderW: "2.2px", shadow: "3px 3px 0 rgba(249,115,22,0.85)" },
  { id: "NEON_ARCADE", name: "Neon Arcade", tamil: "நியான் ஆட்டம்", category: "FESTIVE", tagline: "Electric cyan-magenta retro terminal & 8-bit coin FX", themeId: "NEON_CYBER", layoutId: "TERMINAL_MONO", banner: null, isPremiumTier: true, fxLabel: "Pixel Burst", bg: "#0A0818", card: "#141129", fg: "#F3F0FF", primary: "#22D3EE", accent: "#EC4899", border: "rgba(34,211,238,0.65)", radius: "8px", borderW: "1.4px", shadow: "0 0 14px rgba(236,72,153,0.22)" },
  { id: "TEMPLE_SILK", name: "Temple Silk", tamil: "காஞ்சிப் பட்டு", category: "FESTIVE", tagline: "Festive maroon-gold silk & resonant temple bell", themeId: "KANCHI_SILK", layoutId: "EDITORIAL_CARDS", banner: null, isPremiumTier: true, fxLabel: "Gold Diamond", bg: "#FCF7F8", card: "#FFFFFF", fg: "#261017", primary: "#881337", accent: "#D97706", border: "rgba(217,119,6,0.55)", radius: "22px", borderW: "1px", shadow: "0 6px 16px rgba(136,19,55,0.12)" },
  { id: "MADRAS_COFFEE", name: "Madras Coffee", tamil: "ஃபில்டர் காபி", category: "FESTIVE", tagline: "Chola bronze warmth, journal serif & brass chime", themeId: "CHOLA_BRONZE", layoutId: "WARM_JOURNAL", banner: null, isPremiumTier: false, fxLabel: "Warm Spark", bg: "#FAF6F0", card: "#FFFFFF", fg: "#241913", primary: "#5C3D2E", accent: "#C27803", border: "rgba(194,120,3,0.45)", radius: "16px", borderW: "1px", shadow: "0 4px 12px rgba(92,61,46,0.10)" },
  { id: "MONSOON_AURORA", name: "Monsoon Aurora", tamil: "மழை ஒளி", category: "GLASS", tagline: "Midnight rain glass with glowing aurora ripple", themeId: "AURORA_GLASS", layoutId: "PILL_MODERN", banner: null, isPremiumTier: true, fxLabel: "Aurora Wave", bg: "#070D17", card: "#111C2D", fg: "#F0F6FF", primary: "#38BDF8", accent: "#818CF8", border: "rgba(56,189,248,0.55)", radius: "24px", borderW: "1.2px", shadow: "0 8px 20px rgba(56,189,248,0.18)" },
  { id: "SOLAR_SUNSET", name: "Solar Sunset", tamil: "மாலை வெயில்", category: "GLASS", tagline: "Rose-amber golden hour bubbles & cheerful pop", themeId: "SUNSET_GLASS", layoutId: "SOFT_BUBBLE", banner: null, isPremiumTier: false, fxLabel: "Sunburst", bg: "#FFF4F0", card: "#FFFFFF", fg: "#2A1215", primary: "#E11D48", accent: "#F59E0B", border: "rgba(225,29,72,0.35)", radius: "28px", borderW: "0.8px", shadow: "0 8px 22px rgba(225,29,72,0.12)" },
  { id: "EMERALD_ZEN", name: "Emerald Zen", tamil: "மரகத அமைதி", category: "GLASS", tagline: "Calm emerald prism glass & crisp ledger balance", themeId: "EMERALD_PRISM", layoutId: "CLASSIC_LEDGER", banner: null, isPremiumTier: false, fxLabel: "Zen Ripple", bg: "#ECFBF7", card: "#FFFFFF", fg: "#0A2420", primary: "#059669", accent: "#0891B2", border: "rgba(5,150,105,0.4)", radius: "18px", borderW: "1px", shadow: "0 4px 12px rgba(5,150,105,0.12)" },
  { id: "COLOROS_GLASS", name: "ColorOS Glass", tamil: "திரவக் கண்ணாடி", category: "GLASS", tagline: "Luminous frosted layers & floating modern dock", themeId: "LIQUID_GLASS", layoutId: "PILL_MODERN", banner: null, isPremiumTier: false, fxLabel: "Glass Shimmer", bg: "#EEF4FC", card: "rgba(255,255,255,0.92)", fg: "#0B172A", primary: "#0A66FF", accent: "#06B6D4", border: "rgba(187,208,234,0.95)", radius: "22px", borderW: "1.2px", shadow: "0 6px 16px rgba(10,102,255,0.12)" },
  { id: "ROYAL_LEDGER", name: "Royal Ledger", tamil: "தங்க ஏடு", category: "CLASSIC", tagline: "Obsidian gold dark luxury & Playfair serif", themeId: "OBSIDIAN_GOLD", layoutId: "SERIF_LUXE", banner: null, isPremiumTier: true, fxLabel: "Gold Diamond", bg: "#09090B", card: "#151518", fg: "#FAF6EE", primary: "#F59E0B", accent: "#FDE68A", border: "rgba(245,158,11,0.45)", radius: "18px", borderW: "1px", shadow: "0 6px 14px rgba(0,0,0,0.4)" },
  { id: "TOKYO_SAKURA", name: "Tokyo Sakura", tamil: "செர்ரி மலர்", category: "GLASS", tagline: "Soft blossom glass bubbles & gentle pink glow", themeId: "SAKURA_TOKYO", layoutId: "SOFT_BUBBLE", banner: null, isPremiumTier: false, fxLabel: "Petal Burst", bg: "#FFF1F5", card: "rgba(255,255,255,0.92)", fg: "#2E1020", primary: "#DB2777", accent: "#6366F1", border: "rgba(219,39,119,0.35)", radius: "28px", borderW: "0.8px", shadow: "0 8px 22px rgba(219,39,119,0.12)" },
  { id: "SAFFRON_DAWN", name: "Saffron Dawn", tamil: "குங்கும உதயம்", category: "FESTIVE", tagline: "Warm morning saffron & calm journal typography", themeId: "SAFFRON_SUNRISE", layoutId: "WARM_JOURNAL", banner: null, isPremiumTier: false, fxLabel: "Sunburst", bg: "#FFF8F0", card: "#FFFFFF", fg: "#2D1608", primary: "#EA580C", accent: "#0D9488", border: "rgba(234,88,12,0.4)", radius: "16px", borderW: "1px", shadow: "0 4px 12px rgba(234,88,12,0.10)" },
  { id: "CAMPFIRE_PINES", name: "Forest Camp", tamil: "காட்டு இரவு", category: "CLASSIC", tagline: "Deep pine green with glowing amber sparks", themeId: "FOREST_CAMP", layoutId: "COMMAND_GRID", banner: null, isPremiumTier: true, fxLabel: "Campfire Spark", bg: "#07140F", card: "#0F221A", fg: "#ECFDF5", primary: "#10B981", accent: "#F59E0B", border: "rgba(16,185,129,0.55)", radius: "14px", borderW: "1.4px", shadow: "0 6px 16px rgba(16,185,129,0.18)" },
  { id: "ARCTIC_GLACIER", name: "Arctic Frost", tamil: "பனி ஒளி", category: "GLASS", tagline: "Crisp glacier glass & razor-sharp Swiss grid", themeId: "ARCTIC_FROST", layoutId: "SWISS_GRID", banner: null, isPremiumTier: false, fxLabel: "Frost Shimmer", bg: "#F0F7FC", card: "rgba(255,255,255,0.92)", fg: "#0C1E2E", primary: "#0284C7", accent: "#64748B", border: "rgba(2,132,199,0.45)", radius: "6px", borderW: "1.3px", shadow: "none" },
  { id: "NEBULA_DRIFT", name: "Cosmic Nebula", tamil: "விண்வெளி ஒளி", category: "HEROIC", tagline: "Deep galaxy violet, cyan stars & tactical HUD", themeId: "COSMIC_NEBULA", layoutId: "STARK_HUD", banner: null, isPremiumTier: true, fxLabel: "Star Pulse", bg: "#090617", card: "#140E2B", fg: "#F5F3FF", primary: "#8B5CF6", accent: "#06B6D4", border: "rgba(139,92,246,0.68)", radius: "10px", borderW: "1.5px", shadow: "0 0 16px rgba(139,92,246,0.22)" },
  { id: "VINTAGE_PRESS", name: "Retro Paper", tamil: "பழைய ஏடு", category: "CLASSIC", tagline: "Parchment cream editorial ledger & espresso ink", themeId: "RETRO_SEPIA", layoutId: "EDITORIAL_CARDS", banner: null, isPremiumTier: false, fxLabel: "Ink Stamp", bg: "#F8F1E3", card: "#FFFDF7", fg: "#2C1D0E", primary: "#78350F", accent: "#B45309", border: "rgba(120,53,15,0.38)", radius: "22px", borderW: "0.9px", shadow: "0 4px 12px rgba(120,53,15,0.08)" }
];

export const PANGU_BILLING_ENFORCED = false;
export const PANGU_PREMIUM_PRICE_LABEL = "₹99 / 3 months";
