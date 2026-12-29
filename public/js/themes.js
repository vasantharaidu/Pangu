// themes.js — Dynamic Seasonal & Perpetual Festival Engine for Pangu (பங்கு) Web PWA
import { epochDayOf, epochDayToYmd, ymdToEpochDay, festivalWindowsForYear } from "./festival-calendar.js";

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

function customFestivalMatchesDate(entry, date = new Date()) {
  if (!entry || !entry.name) return false;
  if (entry.repeatYearly !== false) {
    return isDateInWindow(date, {
      startMonth: entry.startMonth,
      startDay: entry.startDay,
      endMonth: entry.endMonth,
      endDay: entry.endDay
    });
  }
  const day = epochDayOf(date);
  const s = ymdToEpochDay(entry.startYear || date.getFullYear(), entry.startMonth, entry.startDay);
  const e = ymdToEpochDay(entry.endYear || entry.startYear || date.getFullYear(), entry.endMonth, entry.endDay);
  return day >= Math.min(s, e) && day <= Math.max(s, e);
}

function customFestivalMatchesCurrency(entry, currencyCode = "INR") {
  const scope = String(entry?.currencyScope || "ALL").trim().toUpperCase();
  if (!scope || scope === "ALL") return true;
  return scope === (String(currencyCode || "INR").trim().toUpperCase() || "INR");
}

function customFestivalToSpec(entry) {
  const label = entry.badgeLabel || entry.name;
  return {
    id: `custom_${entry.id}`,
    name: entry.name,
    badgeLabel: label,
    greetingText: entry.greetingText || `Happy ${entry.name}!`,
    tamilGreeting: formatCustomFestivalDate(entry),
    overlayEffect: entry.overlayKey ? String(entry.overlayKey).toLowerCase() : "sparks",
    priority: 40,
    dateWindow: {
      startMonth: entry.startMonth,
      startDay: entry.startDay,
      endMonth: entry.endMonth,
      endDay: entry.endDay
    },
    accentPrimary: "#fbbf24",
    accentSecondary: "#38bdf8",
    bgGradient: "linear-gradient(135deg, #101b2e 0%, #1b3152 55%, #080e1a 100%)",
    greetingColor: "#fef3c7"
  };
}

export function formatCustomFestivalDate(entry) {
  if (!entry) return "";
  const sm = MONTH_NAMES[entry.startMonth] || "Jan";
  const em = MONTH_NAMES[entry.endMonth] || "Dec";
  if (entry.repeatYearly !== false) {
    return entry.startMonth === entry.endMonth && entry.startDay === entry.endDay
      ? `${sm} ${entry.startDay} (Yearly)`
      : `${sm} ${entry.startDay} – ${em} ${entry.endDay} (Yearly)`;
  }
  const sy = entry.startYear || new Date().getFullYear();
  const ey = entry.endYear || sy;
  return sy === ey && entry.startMonth === entry.endMonth && entry.startDay === entry.endDay
    ? `${sm} ${entry.startDay}, ${sy}`
    : `${sm} ${entry.startDay}, ${sy} – ${em} ${entry.endDay}, ${ey}`;
}

export function resolveActiveTheme(date = new Date(), adminConfig = null, currencyCode = "INR") {
  if (adminConfig?.mode === "manual" && PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId]) {
    return PANGU_SEASONAL_THEMES[adminConfig.overrideThemeId];
  }
  const customHit = (adminConfig?.customFestivals || []).find(
    (entry) => customFestivalMatchesCurrency(entry, currencyCode) && customFestivalMatchesDate(entry, date)
  );
  if (customHit) return customFestivalToSpec(customHit);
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
    return { mode: "auto", overrideThemeId: "doomsday", customWindows: {}, customFestivals: [] };
  }
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      return {
        mode: parsed.mode === "manual" ? "manual" : "auto",
        overrideThemeId: PANGU_SEASONAL_THEMES[parsed.overrideThemeId] ? parsed.overrideThemeId : "doomsday",
        customWindows: parsed.customWindows && typeof parsed.customWindows === "object" ? parsed.customWindows : {},
        customFestivals: Array.isArray(parsed.customFestivals) ? parsed.customFestivals : []
      };
    }
  } catch {
    // Fallback cleanly to auto mode
  }
  return { mode: "auto", overrideThemeId: "doomsday", customWindows: {}, customFestivals: [] };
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

const mkFest = (id, name, badgeLabel, greetingText, tamilGreeting, overlayEffect, priority, accentPrimary, accentSecondary, bgGradient, greetingColor, category = "international") => ({
  id, name, badgeLabel, greetingText, tamilGreeting, overlayEffect, priority, accentPrimary, accentSecondary, bgGradient, greetingColor, category
});

const GRAD = {
  xmas: "linear-gradient(135deg, #062119 0%, #0b3326 52%, #071915 100%)",
  summerXmas: "linear-gradient(135deg, #082032 0%, #0b3b50 55%, #04121c 100%)",
  ny: "linear-gradient(135deg, #0a0e20 0%, #1a2142 55%, #060914 100%)",
  lunar: "linear-gradient(135deg, #3b0a0a 0%, #631313 55%, #1f0404 100%)",
  eid: "linear-gradient(135deg, #05231c 0%, #0a382d 55%, #031410 100%)",
  color: "linear-gradient(135deg, #2a0d3d 0%, #18224a 55%, #12081f 100%)",
  gold: "linear-gradient(135deg, #2e1b06 0%, #472909 55%, #1a0e03 100%)",
  diwali: "linear-gradient(135deg, #160e30 0%, #2b184a 55%, #0a0618 100%)",
  pongal: "linear-gradient(135deg, #2a1208 0%, #4a2010 55%, #140a06 100%)",
  sakura: "linear-gradient(135deg, #2b1226 0%, #4a1e3f 55%, #1a0a17 100%)",
  autumn: "linear-gradient(135deg, #2e1409 0%, #4f210c 55%, #1a0a04 100%)",
  blue: "linear-gradient(135deg, #0a1738 0%, #1d214f 55%, #060b1e 100%)",
  red: "linear-gradient(135deg, #2e0b0e 0%, #4d141b 55%, #1a0507 100%)",
  tricolor: "linear-gradient(135deg, #0c1a2e 0%, #112b22 55%, #060e18 100%)",
  purple: "linear-gradient(135deg, #0e1030 0%, #1a1d4d 55%, #07081a 100%)",
  spring: "linear-gradient(135deg, #0c2929 0%, #154542 55%, #061717 100%)",
  halloween: "linear-gradient(135deg, #1a0e2b 0%, #331942 55%, #0f071a 100%)"
};

// ALL 64 Perpetual Indian & International Festival Definitions (computed dynamically for ANY year)
const GLOBAL_FESTIVALS = {
  // Core & Global Celebrations
  new_year_world: mkFest("new_year_world", "New Year Celebration", "New Year", "Happy New Year! Fresh balances, fresh start.", "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்", "fireworks", 30, "#e2e8f0", "#eab308", GRAD.ny, "#f8fafc"),
  christmas_world: mkFest("christmas_world", "Christmas & Winter Wonderland", "Christmas Season", "Merry Christmas! Bells, stars & joyful splits.", "இனிய கிறிஸ்துமஸ் • Season's Greetings", "christmas_bells_sleigh", 24, "#fbbf24", "#10b981", GRAD.xmas, "#fef3c7"),
  christmas_summer: mkFest("christmas_summer", "Summer Christmas (AUS)", "Merry Summer Xmas", "Sunny Christmas down under! Stars, sleigh & cheer.", "Happy Holidays • Australia", "christmas_bells_sleigh", 24, "#38bdf8", "#fbbf24", GRAD.summerXmas, "#fef3c7"),
  easter_spring: mkFest("easter_spring", "Easter & Spring Celebration", "Easter", "Happy Easter! Bright spring days & joyful gatherings.", "ஈஸ்டர் நல்வாழ்த்துக்கள் • Joyful Spring", "color_burst", 21, "#34d399", "#fbbf24", GRAD.spring, "#d1fae5"),
  valentines_day: mkFest("valentines_day", "Valentine's Day", "Valentine's Day", "Celebrate love, dinners & thoughtful gestures.", "Happy Valentine's Day", "sakura", 17, "#f43f5e", "#fda4af", GRAD.sakura, "#fce7f3"),
  womens_day: mkFest("womens_day", "International Women's Day", "Women's Day", "Celebrating strength, grace & inspiring women everywhere.", "மகளிர் தின வாழ்த்துக்கள்", "sakura", 17, "#c084fc", "#f472b6", GRAD.sakura, "#fce7f3"),
  earth_day: mkFest("earth_day", "Earth Day", "Earth Day", "Small mindful choices make a greener tomorrow.", "Happy Earth Day", "color_burst", 14, "#34d399", "#fbbf24", GRAD.spring, "#d1fae5"),
  labour_day: mkFest("labour_day", "International Workers' Day", "May Day", "Cheers to hard work, rest & shared wins!", "உழைப்பாளர் தின வாழ்த்துக்கள்", "sparks", 17, "#60a5fa", "#fbbf24", GRAD.blue, "#dbeafe"),
  mothers_day: mkFest("mothers_day", "Mother's Day", "Mother's Day", "Celebrating unconditional love & family warmth.", "அன்னையர் தின வாழ்த்துக்கள்", "sakura", 19, "#f9a8d4", "#fde68a", GRAD.sakura, "#fce7f3"),
  fathers_day: mkFest("fathers_day", "Father's Day", "Father's Day", "Thanking every dad for steady guidance & care.", "தந்தையர் தின வாழ்த்துக்கள்", "sparks", 19, "#60a5fa", "#fbbf24", GRAD.blue, "#dbeafe"),
  halloween: mkFest("halloween", "Halloween Spooky Night", "Halloween", "Spooky treats, lanterns & group party splits!", "Happy Halloween", "lanterns", 22, "#f97316", "#a855f7", GRAD.halloween, "#ffedd5"),

  // East Asian / Lunar
  lunar_new_year: mkFest("lunar_new_year", "Lunar New Year", "Lunar New Year", "Prosperity & lanterns! Gong Xi Fa Cai.", "恭喜发财 • Happy Lunar New Year", "lanterns", 25, "#f59e0b", "#ef4444", GRAD.lunar, "#fef3c7"),
  lantern_festival: mkFest("lantern_festival", "Lantern Festival", "Lantern Festival", "Warm glowing skies & sweet reunion moments.", "元宵节快乐 • Lantern Festival", "lanterns", 20, "#f59e0b", "#ef4444", GRAD.lunar, "#fef3c7"),
  mid_autumn: mkFest("mid_autumn", "Mid-Autumn Festival", "Mid-Autumn", "Mooncakes, lantern walks & autumn family gatherings.", "中秋节快乐 • Mid-Autumn", "lanterns", 21, "#fbbf24", "#f97316", GRAD.gold, "#fef3c7"),
  sakura_jp: mkFest("sakura_jp", "Sakura Cherry Blossom", "Sakura Season", "Hanami blossoms & peaceful spring gatherings.", "桜の季節 • Sakura Season", "sakura", 16, "#f9a8d4", "#fde68a", GRAD.sakura, "#fce7f3"),

  // Islamic / Hijri
  islamic_new_year: mkFest("islamic_new_year", "Islamic New Year (Hijri)", "Hijri New Year", "Peaceful beginnings & blessings for the year ahead.", "سنة هجرية سعيدة", "crescent_stars", 22, "#fbbf24", "#10b981", GRAD.eid, "#fef3c7"),
  ashura: mkFest("ashura", "Day of Ashura", "Ashura", "Reflection, gratitude & kindness to all.", "يوم عاشوراء", "crescent_stars", 20, "#818cf8", "#38bdf8", GRAD.purple, "#e0e7ff"),
  mawlid: mkFest("mawlid", "Mawlid al-Nabi", "Milad-un-Nabi", "Peace, compassion & community blessings.", "المولد النبوي الشريف", "crescent_stars", 22, "#fbbf24", "#10b981", GRAD.eid, "#fef3c7"),
  ramadan: mkFest("ramadan", "Ramadan", "Ramadan Mubarak", "Blessed month of reflection, generosity & shared iftar.", "رمضان كريم • Ramadan Kareem", "crescent_stars", 8, "#fbbf24", "#10b981", GRAD.eid, "#fef3c7"),
  eid_ramadan: mkFest("eid_ramadan", "Eid al-Fitr", "Eid Mubarak", "Eid Mubarak! Peace, crescent skies & sweet feasts.", "عيد مبارك • ரம்ஜான் வாழ்த்துக்கள்", "crescent_stars", 28, "#fbbf24", "#10b981", GRAD.eid, "#fef3c7"),
  eid_adha: mkFest("eid_adha", "Eid al-Adha", "Eid al-Adha", "Eid al-Adha Mubarak! Gratitude & togetherness.", "عيد أضحى مبارك • பக்ரீத் வாழ்த்துக்கள்", "crescent_stars", 28, "#fbbf24", "#10b981", GRAD.eid, "#fef3c7"),

  // Regional International
  au_day: mkFest("au_day", "Australia Day", "Australia Day", "Summer skies & harbour fireworks!", "Cheers, Mate • AU", "fireworks", 25, "#facc15", "#10b981", GRAD.eid, "#fef9c3"),
  st_patricks_day: mkFest("st_patricks_day", "St. Patrick's Day", "St. Patrick's", "Emerald cheer, good luck & festive rounds!", "Lá Fhéile Pádraig sona duit", "sparks", 20, "#10b981", "#fbbf24", GRAD.eid, "#d1fae5"),
  cinco_de_mayo: mkFest("cinco_de_mayo", "Cinco de Mayo", "Cinco de Mayo", "Vibrant music, tacos & joyful fiesta splits!", "¡Feliz Cinco de Mayo!", "color_burst", 19, "#ec4899", "#facc15", GRAD.color, "#fce7f3"),
  canada_day: mkFest("canada_day", "Canada Day", "Canada Day", "Maple leaves & fireworks across the north!", "Bonne fête du Canada", "leaves", 25, "#ef4444", "#f8fafc", GRAD.red, "#fee2e2"),
  july_4: mkFest("july_4", "Independence Day (USA)", "4th of July", "Stars, fireworks & summer BBQ splits!", "Happy Independence Day • US", "fireworks", 25, "#60a5fa", "#f87171", GRAD.blue, "#dbeafe"),
  bastille_day: mkFest("bastille_day", "Bastille Day (France)", "Bastille Day", "Summer skies & sparkling celebrations across Europe!", "Joyeux 14 Juillet", "fireworks", 22, "#60a5fa", "#f87171", GRAD.blue, "#dbeafe"),
  sg_national: mkFest("sg_national", "Singapore National Day", "Majulah Singapura", "Red & white fireworks over Marina Bay!", "Happy National Day • SG", "fireworks", 25, "#ef4444", "#f8fafc", GRAD.red, "#fee2e2"),
  my_merdeka: mkFest("my_merdeka", "Hari Merdeka (Malaysia)", "Merdeka", "Selamat Hari Merdeka! Unity & celebration.", "Malaysia Madani", "fireworks", 25, "#facc15", "#3b82f6", GRAD.blue, "#fef9c3"),
  oktoberfest: mkFest("oktoberfest", "Oktoberfest Season", "Oktoberfest", "Crisp autumn evenings, music & group tables!", "Prost! • Autumn Celebration", "leaves", 16, "#f97316", "#facc15", GRAD.autumn, "#ffedd5"),
  thanksgiving_ca: mkFest("thanksgiving_ca", "Thanksgiving (Canada)", "Thanksgiving CA", "Crisp autumn leaves & grateful feasts!", "Action de grâce", "leaves", 23, "#f97316", "#facc15", GRAD.autumn, "#ffedd5"),
  bonfire_uk: mkFest("bonfire_uk", "Bonfire Night (UK)", "Bonfire Night", "Sparklers & warm skies across Britain!", "Remember, Remember • 5th Nov", "fireworks", 26, "#f59e0b", "#60a5fa", GRAD.blue, "#fef3c7"),
  thanksgiving_us: mkFest("thanksgiving_us", "Thanksgiving (USA)", "Thanksgiving", "Grateful hearts, warm feasts & fair splits!", "Happy Thanksgiving", "leaves", 24, "#f97316", "#facc15", GRAD.autumn, "#ffedd5"),
  gulf_national: mkFest("gulf_national", "Gulf National Day", "National Day", "Starlight & pride across the Gulf!", "يوم وطني سعيد", "crescent_stars", 25, "#10b981", "#fbbf24", GRAD.eid, "#d1fae5"),

  // ALL Indian National, Regional, Solar & Lunisolar Festivals
  lohri: mkFest("lohri", "Lohri Harvest Festival", "Happy Lohri", "Warm bonfires, rewri & Punjabi harvest cheer!", "लोहड़ी की शुभकामनाएं", "kolam-glow", 22, "#f97316", "#facc15", GRAD.pongal, "#ffedd5", "indian"),
  pongal_world: mkFest("pongal_world", "Pongal / Makar Sankranti", "Pongal Special", "Happy Pongal & Sankranti! Harvest warmth & togetherness.", "இனிய பொங்கல் நல்வாழ்த்துக்கள்", "kolam-glow", 26, "#f97316", "#facc15", GRAD.pongal, "#ffedd5", "indian"),
  republic_day_in: mkFest("republic_day_in", "Republic Day (India)", "Republic Day", "Celebrating unity, pride & the spirit of India!", "குடியரசு தின வாழ்த்துக்கள்", "fireworks", 27, "#f97316", "#22c55e", GRAD.tricolor, "#f8fafc", "indian"),
  vasant_panchami: mkFest("vasant_panchami", "Vasant Panchami", "Vasant Panchami", "Golden spring blooms, music & bright beginnings.", "वसंत पंचमी की शुभकामनाएं", "kolam-glow", 20, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  maha_shivaratri: mkFest("maha_shivaratri", "Maha Shivaratri", "Maha Shivaratri", "Night of serenity, devotion & inner light.", "மகா சிவராத்திரி • हर हर महादेव", "crescent_stars", 24, "#818cf8", "#38bdf8", GRAD.purple, "#e0e7ff", "indian"),
  holi: mkFest("holi", "Holi — Festival of Colors", "Happy Holi", "Splash of colors, laughter & shared treats!", "இனிய ஹோலி • रंगों का त्योहार", "color_burst", 25, "#ec4899", "#facc15", GRAD.color, "#fce7f3", "indian"),
  ugadi: mkFest("ugadi", "Ugadi / Gudi Padwa", "Happy Ugadi", "New year sweetness, fresh beginnings & prosperity.", "உகாதி • युगादि शुभकामनाएं", "sparks", 24, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  rama_navami: mkFest("rama_navami", "Rama Navami", "Rama Navami", "Harmony, joy & festive blessings to your family.", "ஸ்ரீ ராம நவமி • राम नवमी", "kolam-glow", 22, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  mahavir_jayanti: mkFest("mahavir_jayanti", "Mahavir Jayanti", "Mahavir Jayanti", "Peace, kindness & harmony for every soul.", "महावीर जयंती की शुभकामनाएं", "sparks", 21, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  tamil_new_year: mkFest("tamil_new_year", "Tamil New Year / Vishu / Baisakhi", "Puthandu • Vishu", "Prosperity, harvest joy & bright new beginnings!", "இனிய தமிழ் புத்தாண்டு • വിഷു • Baisakhi", "kolam-glow", 25, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  ambedkar_jayanti: mkFest("ambedkar_jayanti", "Ambedkar Jayanti", "Ambedkar Jayanti", "Honoring equality, knowledge & social progress.", "அம்பேத்கர் ஜெயந்தி", "sparks", 20, "#60a5fa", "#fbbf24", GRAD.blue, "#dbeafe", "indian"),
  hanuman_jayanti: mkFest("hanuman_jayanti", "Hanuman Jayanti", "Hanuman Jayanti", "Strength, courage & devoted spirit.", "हनुमान जयंती की शुभकामनाएं", "kolam-glow", 20, "#f97316", "#facc15", GRAD.pongal, "#ffedd5", "indian"),
  akshaya_tritiya: mkFest("akshaya_tritiya", "Akshaya Tritiya", "Akshaya Tritiya", "Wishing lasting abundance & golden milestones!", "அட்சய திருதியை நல்வாழ்த்துக்கள்", "lanterns", 21, "#fbbf24", "#f97316", GRAD.gold, "#fef3c7", "indian"),
  buddha_purnima: mkFest("buddha_purnima", "Buddha Purnima (Vesak)", "Buddha Purnima", "Mindfulness, peace & bright full-moon blessings.", "புத்த பூர்ணிமா • Happy Vesak", "crescent_stars", 22, "#fde68a", "#38bdf8", GRAD.purple, "#fef9c3", "indian"),
  rath_yatra: mkFest("rath_yatra", "Rath Yatra", "Rath Yatra", "Grand chariots, devotion & festive community joy.", "रथ यात्रा की शुभकामनाएं", "kolam-glow", 21, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  guru_purnima: mkFest("guru_purnima", "Guru Purnima", "Guru Purnima", "Gratitude to every mentor, guide & teacher.", "குரு பூர்ணிமா • गुरु पूर्णिमा", "sparks", 20, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  independence_day_in: mkFest("independence_day_in", "Independence Day (India)", "Independence Day", "Happy Independence Day! Pride & unity across India.", "சுதந்திர தின வாழ்த்துக்கள்", "fireworks", 27, "#f97316", "#22c55e", GRAD.tricolor, "#f8fafc", "indian"),
  raksha_bandhan: mkFest("raksha_bandhan", "Raksha Bandhan", "Raksha Bandhan", "Celebrating sibling bonds, sweets & lifelong care.", "रक्षा बंधन की शुभकामनाएं", "sakura", 23, "#fbbf24", "#f472b6", GRAD.sakura, "#fce7f3", "indian"),
  janmashtami: mkFest("janmashtami", "Krishna Janmashtami", "Janmashtami", "Joyful midnight celebrations & festive sweets!", "கோகுலாஷ்டமி • कृष्ण जन्माष्टमी", "crescent_stars", 24, "#38bdf8", "#facc15", GRAD.purple, "#e0e7ff", "indian"),
  onam: mkFest("onam", "Onam Harvest Festival", "Happy Onam", "Golden pookalam & grand sadya moments!", "ഓണാശംസകൾ • Happy Onam", "kolam-glow", 23, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  ganesh_chaturthi: mkFest("ganesh_chaturthi", "Ganesh Chaturthi", "Ganesh Chaturthi", "Wishing wisdom, joy & sweet modak splits!", "விநாயகர் சதுர்த்தி • गणपति बप्पा मोरया", "lanterns", 25, "#fbbf24", "#f97316", GRAD.gold, "#fef3c7", "indian"),
  navaratri: mkFest("navaratri", "Navaratri / Durga Puja", "Navaratri", "Nine vibrant nights of music, dance & devotion!", "நவராத்திரி • শুভ শারদীয়", "color_burst", 23, "#ec4899", "#facc15", GRAD.color, "#fce7f3", "indian"),
  gandhi_jayanti: mkFest("gandhi_jayanti", "Gandhi Jayanti", "Gandhi Jayanti", "Peace, simplicity & harmony for all.", "காந்தி ஜெயந்தி • सत्य अहिंसा", "sparks", 24, "#f97316", "#22c55e", GRAD.tricolor, "#f8fafc", "indian"),
  dussehra: mkFest("dussehra", "Dussehra / Vijayadashami", "Dussehra", "Victory of light, learning & bright new ventures!", "விஜயதசமி • दशहरा शुभकामनाएं", "sparks", 27, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  karva_chauth: mkFest("karva_chauth", "Karva Chauth", "Karva Chauth", "Moonlit evening of love, devotion & togetherness.", "करवा चौथ की शुभकामनाएं", "crescent_stars", 21, "#f59e0b", "#ef4444", GRAD.lunar, "#fef3c7", "indian"),
  diwali_world: mkFest("diwali_world", "Diwali / Deepavali", "Diwali", "Happy Diwali! Lights, sweets & prosperity.", "இனிய தீபாவளி நல்வாழ்த்துக்கள்", "bokeh", 28, "#fbbf24", "#a855f7", GRAD.diwali, "#fef3c7", "indian"),
  chhath_puja: mkFest("chhath_puja", "Chhath Puja", "Chhath Puja", "Warm sunrise prayers, gratitude & family gatherings.", "छठ पूजा की शुभकामनाएं", "kolam-glow", 22, "#f97316", "#facc15", GRAD.pongal, "#ffedd5", "indian"),
  childrens_day_in: mkFest("childrens_day_in", "Children's Day (India)", "Children's Day", "Celebrating curiosity, laughter & bright dreams!", "குழந்தைகள் தின வாழ்த்துக்கள்", "color_burst", 20, "#ec4899", "#facc15", GRAD.color, "#fce7f3", "indian"),
  guru_nanak_jayanti: mkFest("guru_nanak_jayanti", "Guru Nanak Jayanti (Gurpurab)", "Gurpurab", "Warm langar, kindness & community harmony.", "ਗੁਰਪੁਰਬ ਦੀਆਂ ਵਧਾਈਆਂ", "kolam-glow", 24, "#facc15", "#f97316", GRAD.gold, "#fef9c3", "indian"),
  karthigai_deepam: mkFest("karthigai_deepam", "Karthigai Deepam", "Karthigai Deepam", "Rows of glowing lamps illuminating the night!", "கார்த்திகை தீபம் நல்வாழ்த்துக்கள்", "lanterns", 24, "#fbbf24", "#f97316", GRAD.gold, "#fef3c7", "indian")
};

const ALL_INDIAN_IDS = [
  "lohri", "pongal_world", "republic_day_in", "vasant_panchami", "maha_shivaratri", "holi",
  "ugadi", "rama_navami", "mahavir_jayanti", "tamil_new_year", "ambedkar_jayanti",
  "hanuman_jayanti", "akshaya_tritiya", "buddha_purnima", "rath_yatra", "guru_purnima",
  "independence_day_in", "raksha_bandhan", "janmashtami", "onam", "ganesh_chaturthi",
  "navaratri", "gandhi_jayanti", "dussehra", "karva_chauth", "diwali_world", "chhath_puja",
  "childrens_day_in", "guru_nanak_jayanti", "karthigai_deepam"
];

const SHARED_GLOBAL_IDS = [
  "new_year_world", "valentines_day", "womens_day", "earth_day", "labour_day",
  "mothers_day", "fathers_day", "easter_spring", "eid_ramadan", "eid_adha",
  "christmas_world"
];

const uniq = (arr) => [...new Set(arr)];

export const GLOBAL_FESTIVALS_BY_CURRENCY = {
  INR: uniq([...ALL_INDIAN_IDS, ...SHARED_GLOBAL_IDS, "lunar_new_year", "islamic_new_year", "ashura", "mawlid", "ramadan", "halloween"]),
  USD: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "st_patricks_day", "cinco_de_mayo", "july_4", "halloween", "thanksgiving_us", "diwali_world", "holi"]),
  EUR: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "st_patricks_day", "bastille_day", "oktoberfest", "halloween", "diwali_world"]),
  GBP: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "st_patricks_day", "holi", "diwali_world", "halloween", "bonfire_uk", "ramadan"]),
  AED: uniq([...SHARED_GLOBAL_IDS, "islamic_new_year", "ashura", "mawlid", "ramadan", "diwali_world", "holi", "onam", "gulf_national"]),
  SAR: ["new_year_world", "islamic_new_year", "ashura", "mawlid", "ramadan", "eid_ramadan", "eid_adha", "earth_day", "gulf_national"],
  QAR: ["new_year_world", "islamic_new_year", "ashura", "mawlid", "ramadan", "eid_ramadan", "eid_adha", "earth_day", "gulf_national"],
  SGD: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "lantern_festival", "mid_autumn", "buddha_purnima", "sg_national", "ramadan", "pongal_world", "tamil_new_year", "diwali_world"]),
  MYR: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "lantern_festival", "mid_autumn", "buddha_purnima", "my_merdeka", "ramadan", "islamic_new_year", "mawlid", "pongal_world", "tamil_new_year", "diwali_world"]),
  JPY: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "sakura_jp", "mid_autumn", "halloween", "oktoberfest"]),
  AUD: uniq([...SHARED_GLOBAL_IDS.filter((id) => id !== "christmas_world"), "au_day", "lunar_new_year", "st_patricks_day", "diwali_world", "holi", "christmas_summer"]),
  CAD: uniq([...SHARED_GLOBAL_IDS, "lunar_new_year", "st_patricks_day", "canada_day", "thanksgiving_ca", "halloween", "diwali_world", "guru_nanak_jayanti"])
};

function coreThemeIdForFestival(id) {
  if (id === "christmas_world" || id === "christmas_summer") return "christmas";
  if (id === "new_year_world") return "new-year";
  if (id === "pongal_world") return "pongal";
  if (id === "diwali_world") return "diwali";
  return null;
}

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
  const customHit = (adminConfig?.customFestivals || []).find(
    (entry) => customFestivalMatchesCurrency(entry, currencyCode) && customFestivalMatchesDate(entry, date)
  );
  if (customHit) return customFestivalToSpec(customHit);

  const code = String(currencyCode || "INR").trim().toUpperCase() || "INR";
  const keys = GLOBAL_FESTIVALS_BY_CURRENCY[code] || GLOBAL_FESTIVALS_BY_CURRENCY.INR;
  const year = date.getFullYear();
  const todayEpoch = epochDayOf(date);
  const yearWindows = festivalWindowsForYear(year);

  const matched = keys
    .map((k) => {
      const def = GLOBAL_FESTIVALS[k];
      if (!def) return null;
      const coreId = coreThemeIdForFestival(k);
      const customWin = coreId ? adminConfig?.customWindows?.[coreId] : null;
      if (customWin) {
        return isDateInWindow(date, customWin) ? { ...def, dateWindow: customWin } : null;
      }
      const wins = yearWindows[k] || [];
      const activeWin = wins.find((w) => todayEpoch >= w.startDay && todayEpoch <= w.endDay);
      if (!activeWin) return null;
      const s = epochDayToYmd(activeWin.startDay);
      const e = epochDayToYmd(activeWin.endDay);
      return { ...def, dateWindow: { startMonth: s.month, startDay: s.day, endMonth: e.month, endDay: e.day } };
    })
    .filter(Boolean)
    .sort((a, b) => b.priority - a.priority)[0];

  if (matched) return matched;
  const base = resolveActiveTheme(date, adminConfig, code);
  return {
    ...base,
    accentPrimary: base.cssVars?.["--accent-primary"] || "#38bdf8",
    accentSecondary: base.cssVars?.["--accent-secondary"] || "#22c55e",
    bgGradient: "linear-gradient(135deg, #0a1420 0%, #102438 55%, #070e18 100%)",
    greetingColor: base.cssVars?.["--greeting-text"] || "#f1f5f9"
  };
}

/**
 * Returns ALL scheduled festivals (automatic perpetual + manual custom entries)
 * sorted chronologically for ANY Gregorian year.
 */
export function getFestivalsForYear(year, scope = "ALL", customFestivals = []) {
  const normScope = String(scope || "ALL").trim().toUpperCase() || "ALL";
  const yearWindows = festivalWindowsForYear(year);
  const fmt = (epochDay) => {
    const { month, day } = epochDayToYmd(epochDay);
    return `${MONTH_NAMES[month] || "Jan"} ${day}`;
  };
  let ids;
  if (normScope === "ALL") ids = Object.keys(GLOBAL_FESTIVALS);
  else if (normScope === "INDIAN") ids = Object.values(GLOBAL_FESTIVALS).filter((f) => f.category === "indian").map((f) => f.id);
  else if (normScope === "INTERNATIONAL") ids = Object.values(GLOBAL_FESTIVALS).filter((f) => f.category === "international").map((f) => f.id);
  else ids = GLOBAL_FESTIVALS_BY_CURRENCY[normScope] || GLOBAL_FESTIVALS_BY_CURRENCY.INR;

  const items = [];
  ids.forEach((id) => {
    const def = GLOBAL_FESTIVALS[id];
    if (!def) return;
    (yearWindows[id] || []).forEach((w) => {
      const s = epochDayToYmd(w.startDay);
      const e = epochDayToYmd(w.endDay);
      if (s.year === year || e.year === year) {
        items.push({
          id: `${def.id}_${w.startDay}`,
          name: def.name,
          badgeLabel: def.badgeLabel,
          startDay: w.startDay,
          endDay: w.endDay,
          startDate: fmt(w.startDay),
          endDate: fmt(w.endDay),
          category: def.category,
          isCustom: false
        });
      }
    });
  });

  (customFestivals || []).forEach((entry) => {
    if (!entry || !entry.name) return;
    const include =
      normScope === "ALL" || normScope === "CUSTOM"
        ? true
        : normScope === "INDIAN"
          ? !entry.currencyScope || entry.currencyScope === "ALL" || entry.currencyScope === "INR"
          : normScope === "INTERNATIONAL"
            ? entry.currencyScope !== "INR"
            : customFestivalMatchesCurrency(entry, normScope);
    if (!include) return;
    let sDay;
    let eDay;
    if (entry.repeatYearly !== false) {
      sDay = ymdToEpochDay(year, entry.startMonth, entry.startDay);
      eDay = ymdToEpochDay(year, entry.endMonth, entry.endDay);
      if (eDay < sDay) eDay = ymdToEpochDay(year + 1, entry.endMonth, entry.endDay);
    } else {
      const sy = entry.startYear || year;
      const ey = entry.endYear || sy;
      if (year < Math.min(sy, ey) || year > Math.max(sy, ey)) return;
      sDay = ymdToEpochDay(sy, entry.startMonth, entry.startDay);
      eDay = ymdToEpochDay(ey, entry.endMonth, entry.endDay);
    }
    items.push({
      id: `${entry.id}_${sDay}`,
      name: entry.name,
      badgeLabel: entry.badgeLabel || entry.name,
      startDay: Math.min(sDay, eDay),
      endDay: Math.max(sDay, eDay),
      startDate: fmt(Math.min(sDay, eDay)),
      endDate: fmt(Math.max(sDay, eDay)),
      category: "custom",
      isCustom: true
    });
  });

  return items.sort((a, b) => a.startDay - b.startDay);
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
