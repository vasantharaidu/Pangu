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
    overlayEffect: "snow",
    priority: 10,
    dateWindow: { startMonth: 12, startDay: 15, endMonth: 12, endDay: 31 },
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
    dateWindow: { startMonth: 1, startDay: 1, endMonth: 1, endDay: 7 },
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
