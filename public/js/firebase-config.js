// Public client-side Firebase configuration (same project & Firestore database as the Pangu Android app).
// Access control is enforced strictly by Cloud Firestore Security Rules and Firebase Authentication.
export const PANGU_WEB_VERSION = "1.0.35";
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
  { id: "CORAL_REEF", name: "Coral Reef", tamil: "பவளப் பாறை", primary: "#0E7490", accent: "#F97316", isDark: false, isGlass: false }
];

export const PANGU_LAYOUTS = [
  { id: "PILL_MODERN", name: "ColorOS-inspired Glass", desc: "Luminous translucent layers, soft depth & floating dock" },
  { id: "CLASSIC_LEDGER", name: "Classic Ledger", desc: "Balanced cards & crisp section rhythm" },
  { id: "COMPACT_FINTECH", name: "Compact Fintech", desc: "High-density scannable ledger rows" },
  { id: "EDITORIAL_CARDS", name: "Editorial Cards", desc: "Generous whitespace & bold metric blocks" },
  { id: "SWISS_GRID", name: "Swiss Grid", desc: "Sharp architectural borders, zero shadow" }
];
