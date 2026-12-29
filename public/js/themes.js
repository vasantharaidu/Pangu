// themes.js — Dynamic Seasonal & Heroic Theme Engine for Pangu (பங்கு) Web PWA
export const PANGU_SEASONAL_THEMES = {
  doomsday: {
    id: "doomsday",
    name: "Doomsday / Heroic Default",
    badgeLabel: "Heroic Mode",
    greetingText: "Pangu Command Center",
    tamilGreeting: "பங்கு",
    backgroundImage: "/assets/themes/doomsday-symbols-bg.jpg",
    emblemType: "arc-reactor-mjolnir",
    overlayEffect: "lightning-glow",
    priority: 0,
    dateWindow: null,
    cssVars: {
      "--bg-image": "url('/assets/themes/doomsday-symbols-bg.jpg')",
      "--bg-scrim": "linear-gradient(180deg, rgba(6,10,16,0.68) 0%, rgba(8,14,18,0.48) 45%, rgba(4,8,12,0.92) 100%)",
      "--accent-primary": "#38bdf8",
      "--accent-secondary": "#22c55e",
      "--accent-glow": "rgba(56, 189, 248, 0.35)",
      "--card-bg": "rgba(15, 23, 34, 0.58)",
      "--card-border": "rgba(148, 163, 184, 0.22)",
      "--greeting-text": "#f1f5f9"
    }
  },
  christmas: {
    id: "christmas",
    name: "Christmas / Winter",
    badgeLabel: "Christmas Season",
    greetingText: "Merry Christmas! Split & celebrate together.",
    tamilGreeting: "இனிய கிறிஸ்துமஸ் நல்வாழ்த்துக்கள்",
    backgroundImage: "/assets/themes/christmas-winter-bg.jpg",
    emblemType: "holiday-lights",
    overlayEffect: "christmas_bells_sleigh",
    priority: 10,
    dateWindow: { startMonth: 12, startDay: 1, endMonth: 12, endDay: 26 },
    cssVars: {
      "--bg-image": "url('/assets/themes/christmas-winter-bg.jpg')",
      "--bg-scrim": "linear-gradient(180deg, rgba(6,24,18,0.65) 0%, rgba(8,20,16,0.48) 50%, rgba(4,12,10,0.92) 100%)",
      "--accent-primary": "#f59e0b",
      "--accent-secondary": "#10b981",
      "--accent-glow": "rgba(245, 158, 11, 0.35)",
      "--card-bg": "rgba(12, 32, 24, 0.58)",
      "--card-border": "rgba(251, 191, 36, 0.26)",
      "--greeting-text": "#fef3c7"
    }
  },
  "new-year": {
    id: "new-year",
    name: "New Year Celebration",
    badgeLabel: "New Year",
    greetingText: "Happy New Year! Fresh balances, fresh start.",
    tamilGreeting: "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்",
    backgroundImage: "/assets/themes/new-year-bg.jpg",
    emblemType: "fireworks",
    overlayEffect: "sparks",
    priority: 20,
    dateWindow: { startMonth: 12, startDay: 27, endMonth: 1, endDay: 5 },
    cssVars: {
      "--bg-image": "url('/assets/themes/new-year-bg.jpg')",
      "--bg-scrim": "linear-gradient(180deg, rgba(10,14,32,0.68) 0%, rgba(12,18,38,0.45) 50%, rgba(6,9,20,0.92) 100%)",
      "--accent-primary": "#e2e8f0",
      "--accent-secondary": "#eab308",
      "--accent-glow": "rgba(234, 179, 8, 0.30)",
      "--card-bg": "rgba(15, 23, 42, 0.58)",
      "--card-border": "rgba(226, 232, 240, 0.24)",
      "--greeting-text": "#f8fafc"
    }
  },
  pongal: {
    id: "pongal",
    name: "Pongal / Harvest Festival",
    badgeLabel: "Pongal Special",
    greetingText: "Happy Pongal! Celebrating harvest & togetherness.",
    tamilGreeting: "இனிய பொங்கல் நல்வாழ்த்துக்கள்",
    backgroundImage: "/assets/themes/pongal-harvest-bg.jpg",
    emblemType: "kolam-sun",
    overlayEffect: "kolam-glow",
    priority: 15,
    dateWindow: { startMonth: 1, startDay: 13, endMonth: 1, endDay: 18 },
    cssVars: {
      "--bg-image": "url('/assets/themes/pongal-harvest-bg.jpg')",
      "--bg-scrim": "linear-gradient(180deg, rgba(42,18,8,0.62) 0%, rgba(36,16,8,0.46) 50%, rgba(20,10,6,0.92) 100%)",
      "--accent-primary": "#f97316",
      "--accent-secondary": "#facc15",
      "--accent-glow": "rgba(249, 115, 22, 0.35)",
      "--card-bg": "rgba(48, 22, 12, 0.58)",
      "--card-border": "rgba(250, 204, 21, 0.28)",
      "--greeting-text": "#ffedd5"
    }
  },
  diwali: {
    id: "diwali",
    name: "Diwali / Festival of Lights",
    badgeLabel: "Diwali",
    greetingText: "Happy Diwali! Wishing you light and prosperity.",
    tamilGreeting: "இனிய தீபாவளி நல்வாழ்த்துக்கள்",
    backgroundImage: "/assets/themes/diwali-lights-bg.jpg",
    emblemType: "diya",
    overlayEffect: "bokeh",
    priority: 15,
    dateWindow: { startMonth: 11, startDay: 4, endMonth: 11, endDay: 12 },
    cssVars: {
      "--bg-image": "url('/assets/themes/diwali-lights-bg.jpg')",
      "--bg-scrim": "linear-gradient(180deg, rgba(18,12,42,0.65) 0%, rgba(22,14,48,0.46) 50%, rgba(10,6,24,0.92) 100%)",
      "--accent-primary": "#fbbf24",
      "--accent-secondary": "#a855f7",
      "--accent-glow": "rgba(251, 191, 36, 0.38)",
      "--card-bg": "rgba(28, 18, 56, 0.58)",
      "--card-border": "rgba(251, 191, 36, 0.28)",
      "--greeting-text": "#fef3c7"
    }
  }
};

const STORAGE_KEY = "pangu_theme_admin_config";
const MONTH_NAMES = ["", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

export function isDateInWindow(date, win) {
  if (!win) return false;
  const current = (date.getMonth() + 1) * 100 + date.getDate();
  const start = win.startMonth * 100 + win.startDay;
  const end = win.endMonth * 100 + win.endDay;
  return start <= end ? current >= start && current <= end : current >= start || current <= end;
}

export function formatDateWindow(win) {
  if (!win) return "Fallback (All Year)";
  const sm = MONTH_NAMES[win.startMonth] || "Jan";
  const em = MONTH_NAMES[win.endMonth] || "Dec";
  return `${sm} ${win.startDay} – ${em} ${win.endDay}`;
}

export function resolveActiveTheme(date = new Date(), adminConfig = null) {
  if (adminConfig?.mode === "manual" && PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId]) {
    return PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId];
  }
  const candidates = Object.values(PANGU_SEASONAL_THEMES)
    .filter((theme) => {
      const win = adminConfig?.customWindows?.[theme.id] || theme.dateWindow;
      return win ? isDateInWindow(date, win) : false;
    })
    .sort((a, b) => b.priority - a.priority);
  return candidates[0] || PANGU_SEASONAL_THEMES.doomsday;
}

export function applyThemeCssVars(theme) {
  if (typeof document === "undefined" || !theme?.cssVars) return;
  const root = document.documentElement;
  Object.entries(theme.cssVars).forEach(([key, value]) => {
    root.style.setProperty(key, value);
  });
  root.setAttribute("data-seasonal-theme", theme.id);
}

export function loadThemeAdminConfig() {
  if (typeof window === "undefined") {
    return { mode: "auto", overrideThemeId: "doomsday", customWindows: {} };
  }
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      return {
        mode: parsed.mode === "manual" ? "manual" : "auto",
        overrideThemeId: PANGU_SEASONAL_THEMES[parsed.overrideThemeId] ? parsed.overrideThemeId : "doomsday",
        customWindows: parsed.customWindows && typeof parsed.customWindows === "object" ? parsed.customWindows : {}
      };
    }
  } catch {
    // Fallback cleanly to auto mode
  }
  return { mode: "auto", overrideThemeId: "doomsday", customWindows: {} };
}

export function saveThemeAdminConfig(config) {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(config));
  } catch {
    // Ignore storage quota issues
  }
}

export function useActiveTheme(adminConfig = loadThemeAdminConfig()) {
  const activeTheme = resolveActiveTheme(new Date(), adminConfig);
  applyThemeCssVars(activeTheme);
  return {
    activeTheme,
    adminConfig,
    allThemes: Object.values(PANGU_SEASONAL_THEMES)
  };
}

// --- Worldwide Currency-Aware Festival Engine (All 12 Pangu Currencies, Zero Raster Bloat) ---

const GLOBAL_FESTIVALS = {
  christmas_world: {
    id: "christmas_world",
    name: "Christmas & Winter Wonderland",
    badgeLabel: "Christmas Season",
    greetingText: "Merry Christmas! Bells, stars & joyful splits.",
    tamilGreeting: "இனிய கிறிஸ்துமஸ் • Season's Greetings",
    overlayEffect: "christmas_bells_sleigh",
    priority: 22,
    dateWindow: { startMonth: 12, startDay: 1, endMonth: 12, endDay: 26 },
    accentPrimary: "#fbbf24",
    accentSecondary: "#10b981",
    bgGradient: "linear-gradient(135deg, #062119 0%, #0b3326 52%, #071915 100%)",
    greetingColor: "#fef3c7"
  },
  christmas_summer: {
    id: "christmas_summer",
    name: "Summer Christmas (AUS)",
    badgeLabel: "Merry Summer Xmas",
    greetingText: "Sunny Christmas down under! Stars, sleigh & cheer.",
    tamilGreeting: "Happy Holidays • Australia",
    overlayEffect: "christmas_bells_sleigh",
    priority: 22,
    dateWindow: { startMonth: 12, startDay: 1, endMonth: 12, endDay: 26 },
    accentPrimary: "#38bdf8",
    accentSecondary: "#fbbf24",
    bgGradient: "linear-gradient(135deg, #082032 0%, #0b3b50 55%, #04121c 100%)",
    greetingColor: "#fef3c7"
  },
  new_year_world: {
    id: "new_year_world",
    name: "New Year Celebration",
    badgeLabel: "New Year",
    greetingText: "Happy New Year! Fresh balances, fresh start.",
    tamilGreeting: "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்",
    overlayEffect: "fireworks",
    priority: 30,
    dateWindow: { startMonth: 12, startDay: 27, endMonth: 1, endDay: 5 },
    accentPrimary: "#e2e8f0",
    accentSecondary: "#eab308",
    bgGradient: "linear-gradient(135deg, #0a0e20 0%, #1a2142 55%, #060914 100%)",
    greetingColor: "#f8fafc"
  },
  lunar_new_year: {
    id: "lunar_new_year",
    name: "Lunar New Year",
    badgeLabel: "Lunar New Year",
    greetingText: "Prosperity & lanterns! Gong Xi Fa Cai.",
    tamilGreeting: "恭喜发财 • Happy Lunar New Year",
    overlayEffect: "lanterns",
    priority: 24,
    dateWindow: { startMonth: 1, startDay: 20, endMonth: 2, endDay: 16 },
    accentPrimary: "#f59e0b",
    accentSecondary: "#ef4444",
    bgGradient: "linear-gradient(135deg, #3b0a0a 0%, #631313 55%, #1f0404 100%)",
    greetingColor: "#fef3c7"
  },
  eid_ramadan: {
    id: "eid_ramadan",
    name: "Ramadan & Eid Celebration",
    badgeLabel: "Eid & Ramadan",
    greetingText: "Eid Mubarak! Peace, crescent skies & sharing.",
    tamilGreeting: "عيد مبارك • Blessed Season",
    overlayEffect: "crescent_stars",
    priority: 24,
    dateWindow: { startMonth: 3, startDay: 1, endMonth: 4, endDay: 5 },
    accentPrimary: "#fbbf24",
    accentSecondary: "#10b981",
    bgGradient: "linear-gradient(135deg, #05231c 0%, #0a382d 55%, #031410 100%)",
    greetingColor: "#fef3c7"
  },
  eid_adha: {
    id: "eid_adha",
    name: "Eid al-Adha",
    badgeLabel: "Eid al-Adha",
    greetingText: "Eid al-Adha Mubarak! Gratitude & togetherness.",
    tamilGreeting: "عيد أضحى مبارك",
    overlayEffect: "crescent_stars",
    priority: 24,
    dateWindow: { startMonth: 5, startDay: 22, endMonth: 6, endDay: 5 },
    accentPrimary: "#fbbf24",
    accentSecondary: "#10b981",
    bgGradient: "linear-gradient(135deg, #05231c 0%, #0a382d 55%, #031410 100%)",
    greetingColor: "#fef3c7"
  },
  holi: {
    id: "holi",
    name: "Holi — Festival of Colors",
    badgeLabel: "Happy Holi",
    greetingText: "Splash of colors, laughter & shared treats!",
    tamilGreeting: "இனிய ஹோலி • रंगों का त्योहार",
    overlayEffect: "color_burst",
    priority: 22,
    dateWindow: { startMonth: 3, startDay: 1, endMonth: 3, endDay: 20 },
    accentPrimary: "#ec4899",
    accentSecondary: "#facc15",
    bgGradient: "linear-gradient(135deg, #2a0d3d 0%, #18224a 55%, #12081f 100%)",
    greetingColor: "#fce7f3"
  },
  onam: {
    id: "onam",
    name: "Onam Harvest Festival",
    badgeLabel: "Happy Onam",
    greetingText: "Golden pookalam & grand sadya moments!",
    tamilGreeting: "ഓണാശംസകൾ • Happy Onam",
    overlayEffect: "kolam-glow",
    priority: 18,
    dateWindow: { startMonth: 8, startDay: 20, endMonth: 9, endDay: 10 },
    accentPrimary: "#facc15",
    accentSecondary: "#f97316",
    bgGradient: "linear-gradient(135deg, #2e1b06 0%, #472909 55%, #1a0e03 100%)",
    greetingColor: "#fef9c3"
  },
  diwali_world: {
    id: "diwali_world",
    name: "Diwali / Deepavali",
    badgeLabel: "Diwali",
    greetingText: "Happy Diwali! Lights, sweets & prosperity.",
    tamilGreeting: "இனிய தீபாவளி நல்வாழ்த்துக்கள்",
    overlayEffect: "bokeh",
    priority: 24,
    dateWindow: { startMonth: 10, startDay: 20, endMonth: 11, endDay: 15 },
    accentPrimary: "#fbbf24",
    accentSecondary: "#a855f7",
    bgGradient: "linear-gradient(135deg, #160e30 0%, #2b184a 55%, #0a0618 100%)",
    greetingColor: "#fef3c7"
  },
  pongal_world: {
    id: "pongal_world",
    name: "Pongal / Harvest Festival",
    badgeLabel: "Pongal Special",
    greetingText: "Happy Pongal! Harvest warmth & togetherness.",
    tamilGreeting: "இனிய பொங்கல் நல்வாழ்த்துக்கள்",
    overlayEffect: "kolam-glow",
    priority: 26,
    dateWindow: { startMonth: 1, startDay: 12, endMonth: 1, endDay: 18 },
    accentPrimary: "#f97316",
    accentSecondary: "#facc15",
    bgGradient: "linear-gradient(135deg, #2a1208 0%, #4a2010 55%, #140a06 100%)",
    greetingColor: "#ffedd5"
  },
  sakura_jp: {
    id: "sakura_jp",
    name: "Sakura Cherry Blossom",
    badgeLabel: "Sakura Season",
    greetingText: "Hanami blossoms & peaceful spring gatherings.",
    tamilGreeting: "桜の季節 • Sakura Season",
    overlayEffect: "sakura",
    priority: 22,
    dateWindow: { startMonth: 3, startDay: 20, endMonth: 4, endDay: 25 },
    accentPrimary: "#f9a8d4",
    accentSecondary: "#fde68a",
    bgGradient: "linear-gradient(135deg, #2b1226 0%, #4a1e3f 55%, #1a0a17 100%)",
    greetingColor: "#fce7f3"
  },
  autumn_leaves: {
    id: "autumn_leaves",
    name: "Autumn Foliage & Harvest",
    badgeLabel: "Autumn Season",
    greetingText: "Warm golden leaves & cozy group trips.",
    tamilGreeting: "紅葉 • Harvest Season",
    overlayEffect: "leaves",
    priority: 16,
    dateWindow: { startMonth: 10, startDay: 1, endMonth: 11, endDay: 20 },
    accentPrimary: "#f97316",
    accentSecondary: "#facc15",
    bgGradient: "linear-gradient(135deg, #2e1409 0%, #4f210c 55%, #1a0a04 100%)",
    greetingColor: "#ffedd5"
  },
  july_4: {
    id: "july_4",
    name: "Independence Day (USA)",
    badgeLabel: "4th of July",
    greetingText: "Stars, fireworks & summer BBQ splits!",
    tamilGreeting: "Happy Independence Day",
    overlayEffect: "fireworks",
    priority: 25,
    dateWindow: { startMonth: 7, startDay: 1, endMonth: 7, endDay: 6 },
    accentPrimary: "#60a5fa",
    accentSecondary: "#f87171",
    bgGradient: "linear-gradient(135deg, #0a1738 0%, #1d214f 55%, #060b1e 100%)",
    greetingColor: "#dbeafe"
  },
  thanksgiving_us: {
    id: "thanksgiving_us",
    name: "Thanksgiving (USA)",
    badgeLabel: "Thanksgiving",
    greetingText: "Grateful hearts, warm feasts & fair splits!",
    tamilGreeting: "Happy Thanksgiving",
    overlayEffect: "leaves",
    priority: 23,
    dateWindow: { startMonth: 11, startDay: 20, endMonth: 11, endDay: 30 },
    accentPrimary: "#f97316",
    accentSecondary: "#facc15",
    bgGradient: "linear-gradient(135deg, #2e1409 0%, #4f210c 55%, #1a0a04 100%)",
    greetingColor: "#ffedd5"
  },
  canada_day: {
    id: "canada_day",
    name: "Canada Day",
    badgeLabel: "Canada Day",
    greetingText: "Maple leaves & fireworks across the north!",
    tamilGreeting: "Bonne fête du Canada",
    overlayEffect: "leaves",
    priority: 25,
    dateWindow: { startMonth: 6, startDay: 28, endMonth: 7, endDay: 3 },
    accentPrimary: "#ef4444",
    accentSecondary: "#f8fafc",
    bgGradient: "linear-gradient(135deg, #2e0b0e 0%, #4d141b 55%, #1a0507 100%)",
    greetingColor: "#fee2e2"
  },
  thanksgiving_ca: {
    id: "thanksgiving_ca",
    name: "Thanksgiving (Canada)",
    badgeLabel: "Thanksgiving CA",
    greetingText: "Crisp autumn leaves & grateful feasts!",
    tamilGreeting: "Action de grâce",
    overlayEffect: "leaves",
    priority: 23,
    dateWindow: { startMonth: 10, startDay: 8, endMonth: 10, endDay: 15 },
    accentPrimary: "#f97316",
    accentSecondary: "#facc15",
    bgGradient: "linear-gradient(135deg, #2e1409 0%, #4f210c 55%, #1a0a04 100%)",
    greetingColor: "#ffedd5"
  },
  bonfire_uk: {
    id: "bonfire_uk",
    name: "Bonfire Night (UK)",
    badgeLabel: "Bonfire Night",
    greetingText: "Sparklers & warm skies across Britain!",
    tamilGreeting: "Remember, Remember",
    overlayEffect: "fireworks",
    priority: 26,
    dateWindow: { startMonth: 11, startDay: 3, endMonth: 11, endDay: 7 },
    accentPrimary: "#f59e0b",
    accentSecondary: "#60a5fa",
    bgGradient: "linear-gradient(135deg, #10152b 0%, #241f3f 55%, #080a17 100%)",
    greetingColor: "#fef3c7"
  },
  sg_national: {
    id: "sg_national",
    name: "Singapore National Day",
    badgeLabel: "Majulah Singapura",
    greetingText: "Red & white fireworks over Marina Bay!",
    tamilGreeting: "Happy National Day • SG",
    overlayEffect: "fireworks",
    priority: 25,
    dateWindow: { startMonth: 8, startDay: 5, endMonth: 8, endDay: 12 },
    accentPrimary: "#ef4444",
    accentSecondary: "#f8fafc",
    bgGradient: "linear-gradient(135deg, #330a0f 0%, #4f121b 55%, #1f0508 100%)",
    greetingColor: "#fee2e2"
  },
  my_merdeka: {
    id: "my_merdeka",
    name: "Hari Merdeka (Malaysia)",
    badgeLabel: "Merdeka",
    greetingText: "Selamat Hari Merdeka! Unity & celebration.",
    tamilGreeting: "Malaysia Madani",
    overlayEffect: "fireworks",
    priority: 25,
    dateWindow: { startMonth: 8, startDay: 28, endMonth: 9, endDay: 2 },
    accentPrimary: "#facc15",
    accentSecondary: "#3b82f6",
    bgGradient: "linear-gradient(135deg, #0a1836 0%, #162e57 55%, #050d1e 100%)",
    greetingColor: "#fef9c3"
  },
  au_day: {
    id: "au_day",
    name: "Australia Day",
    badgeLabel: "Australia Day",
    greetingText: "Summer skies & harbour fireworks!",
    tamilGreeting: "Cheers, Mate • AU",
    overlayEffect: "fireworks",
    priority: 25,
    dateWindow: { startMonth: 1, startDay: 24, endMonth: 1, endDay: 28 },
    accentPrimary: "#facc15",
    accentSecondary: "#10b981",
    bgGradient: "linear-gradient(135deg, #07241d 0%, #103d30 55%, #041410 100%)",
    greetingColor: "#fef9c3"
  },
  gulf_national: {
    id: "gulf_national",
    name: "National Day Celebration",
    badgeLabel: "National Day",
    greetingText: "Starlight & pride across the Gulf!",
    tamilGreeting: "يوم وطني سعيد",
    overlayEffect: "crescent_stars",
    priority: 25,
    dateWindow: { startMonth: 11, startDay: 29, endMonth: 12, endDay: 5 },
    accentPrimary: "#10b981",
    accentSecondary: "#fbbf24",
    bgGradient: "linear-gradient(135deg, #06241b 0%, #0d3d2e 55%, #03120d 100%)",
    greetingColor: "#d1fae5"
  },
  halloween: {
    id: "halloween",
    name: "Halloween Spooky Night",
    badgeLabel: "Halloween",
    greetingText: "Spooky treats, lanterns & group party splits!",
    tamilGreeting: "Happy Halloween",
    overlayEffect: "lanterns",
    priority: 22,
    dateWindow: { startMonth: 10, startDay: 26, endMonth: 11, endDay: 1 },
    accentPrimary: "#f97316",
    accentSecondary: "#a855f7",
    bgGradient: "linear-gradient(135deg, #1a0e2b 0%, #331942 55%, #0f071a 100%)",
    greetingColor: "#ffedd5"
  },
  easter_spring: {
    id: "easter_spring",
    name: "Spring & Easter Celebration",
    badgeLabel: "Spring & Easter",
    greetingText: "Bright spring days & joyful gatherings!",
    tamilGreeting: "Happy Easter • Joyful Spring",
    overlayEffect: "color_burst",
    priority: 18,
    dateWindow: { startMonth: 4, startDay: 1, endMonth: 4, endDay: 20 },
    accentPrimary: "#34d399",
    accentSecondary: "#fbbf24",
    bgGradient: "linear-gradient(135deg, #0c2929 0%, #154542 55%, #061717 100%)",
    greetingColor: "#d1fae5"
  }
};

export const GLOBAL_FESTIVALS_BY_CURRENCY = {
  INR: ["new_year_world", "pongal_world", "holi", "onam", "diwali_world", "christmas_world"],
  USD: ["new_year_world", "july_4", "halloween", "thanksgiving_us", "christmas_world"],
  EUR: ["new_year_world", "easter_spring", "autumn_leaves", "christmas_world"],
  GBP: ["new_year_world", "easter_spring", "diwali_world", "bonfire_uk", "christmas_world"],
  AED: ["new_year_world", "eid_ramadan", "eid_adha", "gulf_national", "christmas_world"],
  SAR: ["new_year_world", "eid_ramadan", "eid_adha", "gulf_national"],
  QAR: ["new_year_world", "eid_ramadan", "eid_adha", "gulf_national"],
  SGD: ["new_year_world", "lunar_new_year", "eid_ramadan", "sg_national", "diwali_world", "christmas_world"],
  MYR: ["new_year_world", "lunar_new_year", "eid_ramadan", "my_merdeka", "diwali_world", "christmas_world"],
  JPY: ["new_year_world", "sakura_jp", "autumn_leaves", "christmas_world"],
  AUD: ["new_year_world", "au_day", "easter_spring", "christmas_summer"],
  CAD: ["new_year_world", "canada_day", "thanksgiving_ca", "halloween", "christmas_world"]
};

export function resolveThemeForCurrency(currencyCode = "INR", date = new Date(), adminConfig = loadThemeAdminConfig()) {
  if (adminConfig?.mode === "manual" && PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId]) {
    const manual = PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId];
    return {
      ...manual,
      accentPrimary: manual.cssVars?.["--accent-primary"] || "#38bdf8",
      accentSecondary: manual.cssVars?.["--accent-secondary"] || "#22c55e",
      bgGradient: manual.cssVars?.["--bg-scrim"] || "linear-gradient(135deg, #0b1420, #122133)",
      greetingColor: manual.cssVars?.["--greeting-text"] || "#f1f5f9"
    };
  }
  const code = String(currencyCode || "INR").trim().toUpperCase() || "INR";
  const keys = GLOBAL_FESTIVALS_BY_CURRENCY[code] || GLOBAL_FESTIVALS_BY_CURRENCY.INR;
  const matched = keys
    .map((k) => GLOBAL_FESTIVALS[k])
    .filter((f) => f && isDateInWindow(date, f.dateWindow))
    .sort((a, b) => b.priority - a.priority)[0];
  if (matched) return matched;
  const base = resolveActiveTheme(date, adminConfig);
  return {
    ...base,
    accentPrimary: base.cssVars?.["--accent-primary"] || "#38bdf8",
    accentSecondary: base.cssVars?.["--accent-secondary"] || "#22c55e",
    bgGradient: "linear-gradient(135deg, #0a1420 0%, #102438 55%, #070e18 100%)",
    greetingColor: base.cssVars?.["--greeting-text"] || "#f1f5f9"
  };
}

/**
 * Pure inline SVG decorative overlays for worldwide festivals (0 KB raster bloat).
 * Christmas includes swaying golden bells, twinkling 5-point stars & gliding Santa sleigh + 2 reindeer silhouette.
 */
export function buildFestivalOverlaySvg(effect, accentPrimary = "#fbbf24", accentSecondary = "#10b981") {
  if (effect === "christmas_bells_sleigh") {
    return `
      <svg class="festival-svg" viewBox="0 0 360 110" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <!-- Twinkling 5-point stars -->
        <g class="fest-stars" fill="#fef08a">
          <polygon class="fest-twinkle" points="32,12 34,18 40,18 35,22 37,28 32,24 27,28 29,22 24,18 30,18" />
          <polygon class="fest-twinkle d2" points="165,8 166.5,12.5 171,12.5 167.5,15.5 169,20 165,17 161,20 162.5,15.5 159,12.5 163.5,12.5" />
          <polygon class="fest-twinkle d3" points="256,14 258,20 264,20 259,24 261,30 256,26 251,30 253,24 248,20 254,20" />
          <circle cx="95" cy="18" r="1.8" class="fest-twinkle d2" />
          <circle cx="215" cy="24" r="1.6" class="fest-twinkle" />
          <circle cx="332" cy="48" r="1.8" class="fest-twinkle d3" />
        </g>
        <!-- Twin swaying golden Christmas bells (top right) -->
        <g class="fest-bells" transform="translate(312, 6)">
          <g transform="rotate(-14, 14, 8)">
            <path d="M14,8 C7,8 5,18 3,26 L25,26 C23,18 21,8 14,8 Z" fill="#f59e0b" stroke="#fef3c7" stroke-width="1"/>
            <circle cx="14" cy="28" r="2.8" fill="#fef08a"/>
          </g>
          <g transform="rotate(14, 24, 8)">
            <path d="M24,8 C17,8 15,18 13,26 L35,26 C33,18 31,8 24,8 Z" fill="#fbbf24" stroke="#fef3c7" stroke-width="1"/>
            <circle cx="24" cy="28" r="2.8" fill="#fef08a"/>
          </g>
          <path d="M13,8 Q19,1 25,8 Q19,12 13,8 Z" fill="#ef4444"/>
          <circle cx="19" cy="8" r="2.4" fill="#dc2626"/>
        </g>
        <!-- Gliding Santa Sleigh + 2 Reindeer Silhouette -->
        <g class="fest-sleigh" fill="rgba(254,243,199,0.22)">
          <!-- Sleigh -->
          <path d="M4,24 C8,28 24,28 28,24 L26,22 C22,25 10,25 6,22 Z" />
          <path d="M7,16 L23,16 L24,22 L9,22 Z" />
          <circle cx="12" cy="13" r="3" />
          <!-- Reins -->
          <path d="M23,18 Q36,15 50,17" fill="none" stroke="rgba(254,243,199,0.28)" stroke-width="0.9"/>
          <!-- Reindeer 1 -->
          <ellipse cx="42" cy="19" rx="5.5" ry="2.8"/>
          <circle cx="48" cy="15" r="2.1"/>
          <path d="M48,13 L50,9 M47,13 L46,9" stroke="rgba(254,243,199,0.32)" stroke-width="0.9"/>
          <path d="M38,21 L36,26 M45,21 L47,26" stroke="rgba(254,243,199,0.28)" stroke-width="1"/>
          <!-- Reindeer 2 (lead Rudolph) -->
          <ellipse cx="59" cy="17" rx="5.5" ry="2.8"/>
          <circle cx="65" cy="13" r="2.1"/>
          <path d="M65,11 L67,7 M64,11 L63,7" stroke="rgba(254,243,199,0.32)" stroke-width="0.9"/>
          <path d="M55,19 L53,24 M62,19 L64,24" stroke="rgba(254,243,199,0.28)" stroke-width="1"/>
          <circle cx="67.5" cy="13.2" r="1.7" fill="#ef4444" class="fest-twinkle"/>
        </g>
        <!-- Falling snow specks -->
        <g fill="rgba(255,255,255,0.65)" class="fest-snow">
          <circle cx="52" cy="40" r="1.8"/><circle cx="122" cy="65" r="1.4"/>
          <circle cx="198" cy="36" r="2"/><circle cx="278" cy="62" r="1.5"/>
          <circle cx="342" cy="78" r="1.9"/><circle cx="18" cy="82" r="1.4"/>
        </g>
      </svg>`;
  }
  if (effect === "crescent_stars") {
    return `
      <svg class="festival-svg" viewBox="0 0 360 110" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <g transform="translate(302, 12)">
          <path d="M22,2 A20,20 0 1,0 38,32 A15,15 0 1,1 22,2 Z" fill="${accentPrimary}" opacity="0.5"/>
        </g>
        <g fill="#fef08a">
          <polygon class="fest-twinkle" points="282,22 284,28 290,28 285,32 287,38 282,34 277,38 279,32 274,28 280,28" />
          <circle cx="242" cy="18" r="2" class="fest-twinkle d2"/>
          <circle cx="338" cy="58" r="1.8" class="fest-twinkle d3"/>
        </g>
      </svg>`;
  }
  if (effect === "lanterns") {
    return `
      <svg class="festival-svg" viewBox="0 0 360 110" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <g class="fest-lantern-group">
          <rect x="268" y="34" width="16" height="22" rx="6" fill="${accentPrimary}" opacity="0.55"/>
          <rect x="308" y="20" width="14" height="19" rx="5" fill="${accentSecondary}" opacity="0.5"/>
          <rect x="334" y="48" width="12" height="16" rx="4" fill="${accentPrimary}" opacity="0.45"/>
        </g>
      </svg>`;
  }
  if (effect === "fireworks") {
    return `
      <svg class="festival-svg" viewBox="0 0 360 110" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <g class="fest-twinkle" stroke="${accentPrimary}" stroke-width="1.6" stroke-linecap="round" opacity="0.55" transform="translate(306, 36)">
          <line x1="0" y1="-16" x2="0" y2="-6"/><line x1="0" y1="6" x2="0" y2="16"/>
          <line x1="-16" y1="0" x2="-6" y2="0"/><line x1="6" y1="0" x2="16" y2="0"/>
          <line x1="-11" y1="-11" x2="-4" y2="-4"/><line x1="4" y1="4" x2="11" y2="11"/>
          <line x1="11" y1="-11" x2="4" y2="-4"/><line x1="-4" y1="4" x2="-11" y2="11"/>
        </g>
        <g class="fest-twinkle d2" stroke="${accentSecondary}" stroke-width="1.4" stroke-linecap="round" opacity="0.5" transform="translate(254, 24)">
          <line x1="0" y1="-10" x2="0" y2="-4"/><line x1="0" y1="4" x2="0" y2="10"/>
          <line x1="-10" y1="0" x2="-4" y2="0"/><line x1="4" y1="0" x2="10" y2="0"/>
        </g>
      </svg>`;
  }
  return `
    <svg class="festival-svg" viewBox="0 0 360 110" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <circle cx="312" cy="34" r="24" fill="${accentPrimary}" opacity="0.18" class="fest-twinkle"/>
      <circle cx="272" cy="64" r="14" fill="${accentSecondary}" opacity="0.16" class="fest-twinkle d2"/>
      <circle cx="338" cy="72" r="9" fill="${accentPrimary}" opacity="0.24" class="fest-twinkle d3"/>
    </svg>`;
}
