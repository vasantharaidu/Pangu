// themes.ts
import { useEffect, useMemo, useState } from 'react';

export type ThemeId =
  | 'doomsday'
  | 'christmas'
  | 'new-year'
  | 'pongal'
  | 'diwali';

export type OverlayEffect = 'none' | 'snow' | 'sparks' | 'lightning-glow' | 'bokeh' | 'kolam-glow';

export interface DateWindow {
  /** 1-based month (1 = Jan, 12 = Dec) */
  startMonth: number;
  startDay: number;
  endMonth: number;
  endDay: number;
}

export interface PanguTheme {
  id: ThemeId;
  name: string;
  badgeLabel: string;
  greetingText: string;
  tamilGreeting?: string;
  /** Path or URL to symbol-only background artwork (no people/faces) */
  backgroundImage: string;
  /** Subtle ambient icon/emblem hint for UI headers */
  emblemType: 'arc-reactor-mjolnir' | 'holiday-lights' | 'fireworks' | 'kolam-sun' | 'diya';
  overlayEffect: OverlayEffect;
  /** CSS variables applied directly to document.documentElement */
  cssVars: {
    '--bg-image': string;
    '--bg-scrim': string;
    '--accent-primary': string;
    '--accent-secondary': string;
    '--accent-glow': string;
    '--card-bg': string;
    '--card-border': string;
    '--greeting-text': string;
  };
  /** Optional recurring or configurable seasonal window */
  dateWindow?: DateWindow;
  /** Higher number wins if two windows overlap */
  priority: number;
}

export const PANGU_THEMES: Record<ThemeId, PanguTheme> = {
  doomsday: {
    id: 'doomsday',
    name: 'Doomsday / Heroic Default',
    badgeLabel: 'Heroic Mode',
    greetingText: 'Pangu Command Center',
    tamilGreeting: 'பங்கு',
    backgroundImage: '/assets/themes/doomsday-symbols-bg.jpg', // Arc reactor + Mjolnir + cosmic green/gold clouds (no people)
    emblemType: 'arc-reactor-mjolnir',
    overlayEffect: 'lightning-glow',
    priority: 0,
    cssVars: {
      '--bg-image': "url('/assets/themes/doomsday-symbols-bg.jpg')",
      '--bg-scrim': 'linear-gradient(180deg, rgba(6,10,16,0.68) 0%, rgba(8,14,18,0.48) 45%, rgba(4,8,12,0.92) 100%)',
      '--accent-primary': '#38bdf8',   // Arc reactor cyan
      '--accent-secondary': '#22c55e', // Cosmic green
      '--accent-glow': 'rgba(56, 189, 248, 0.35)',
      '--card-bg': 'rgba(15, 23, 34, 0.55)',
      '--card-border': 'rgba(148, 163, 184, 0.18)',
      '--greeting-text': '#f1f5f9',
    },
  },

  christmas: {
    id: 'christmas',
    name: 'Christmas / Winter',
    badgeLabel: 'Christmas Season',
    greetingText: 'Merry Christmas! Split & celebrate together.',
    tamilGreeting: 'இனிய கிறிஸ்துமஸ் நல்வாழ்த்துக்கள்',
    backgroundImage: '/assets/themes/christmas-winter-bg.jpg', // Warm fairy lights, pine, gold accents
    emblemType: 'holiday-lights',
    overlayEffect: 'snow',
    priority: 10,
    dateWindow: {
      startMonth: 12,
      startDay: 15,
      endMonth: 12,
      endDay: 31,
    },
    cssVars: {
      '--bg-image': "url('/assets/themes/christmas-winter-bg.jpg')",
      '--bg-scrim': 'linear-gradient(180deg, rgba(6,24,18,0.65) 0%, rgba(8,20,16,0.48) 50%, rgba(4,12,10,0.92) 100%)',
      '--accent-primary': '#f59e0b',   // Warm gold
      '--accent-secondary': '#10b981', // Pine emerald
      '--accent-glow': 'rgba(245, 158, 11, 0.35)',
      '--card-bg': 'rgba(12, 32, 24, 0.52)',
      '--card-border': 'rgba(251, 191, 36, 0.22)',
      '--greeting-text': '#fef3c7',
    },
  },

  'new-year': {
    id: 'new-year',
    name: 'New Year Celebration',
    badgeLabel: 'New Year',
    greetingText: 'Happy New Year! Fresh balances, fresh start.',
    tamilGreeting: 'இனிய புத்தாண்டு நல்வாழ்த்துக்கள்',
    backgroundImage: '/assets/themes/new-year-bg.jpg', // Midnight navy, silver & gold sparks
    emblemType: 'fireworks',
    overlayEffect: 'sparks',
    priority: 20,
    dateWindow: {
      startMonth: 1,
      startDay: 1,
      endMonth: 1,
      endDay: 7,
    },
    cssVars: {
      '--bg-image': "url('/assets/themes/new-year-bg.jpg')",
      '--bg-scrim': 'linear-gradient(180deg, rgba(10,14,32,0.68) 0%, rgba(12,18,38,0.45) 50%, rgba(6,9,20,0.92) 100%)',
      '--accent-primary': '#e2e8f0',   // Crisp silver
      '--accent-secondary': '#eab308', // Celebration gold
      '--accent-glow': 'rgba(234, 179, 8, 0.30)',
      '--card-bg': 'rgba(15, 23, 42, 0.55)',
      '--card-border': 'rgba(226, 232, 240, 0.22)',
      '--greeting-text': '#f8fafc',
    },
  },

  pongal: {
    id: 'pongal',
    name: 'Pongal / Harvest Festival',
    badgeLabel: 'Pongal Special',
    greetingText: 'Happy Pongal! Celebrating harvest & togetherness.',
    tamilGreeting: 'இனிய பொங்கல் நல்வாழ்த்துக்கள்',
    backgroundImage: '/assets/themes/pongal-harvest-bg.jpg', // Warm sunrise gold, sugarcane & kolam motif
    emblemType: 'kolam-sun',
    overlayEffect: 'kolam-glow',
    priority: 15,
    dateWindow: {
      startMonth: 1,
      startDay: 13,
      endMonth: 1,
      endDay: 18,
    },
    cssVars: {
      '--bg-image': "url('/assets/themes/pongal-harvest-bg.jpg')",
      '--bg-scrim': 'linear-gradient(180deg, rgba(42,18,8,0.62) 0%, rgba(36,16,8,0.46) 50%, rgba(20,10,6,0.92) 100%)',
      '--accent-primary': '#f97316',   // Terracotta / sunrise orange
      '--accent-secondary': '#facc15', // Turmeric gold
      '--accent-glow': 'rgba(249, 115, 22, 0.35)',
      '--card-bg': 'rgba(48, 22, 12, 0.52)',
      '--card-border': 'rgba(250, 204, 21, 0.24)',
      '--greeting-text': '#ffedd5',
    },
  },

  diwali: {
    id: 'diwali',
    name: 'Diwali / Festival of Lights',
    badgeLabel: 'Diwali',
    greetingText: 'Happy Diwali! Wishing you light and prosperity.',
    tamilGreeting: 'இனிய தீபாவளி நல்வாழ்த்துக்கள்',
    backgroundImage: '/assets/themes/diwali-lights-bg.jpg', // Deep indigo with glowing diya amber bokeh
    emblemType: 'diya',
    overlayEffect: 'bokeh',
    priority: 15,
    // Update yearly or override directly in Owner Admin
    dateWindow: {
      startMonth: 11,
      startDay: 4,
      endMonth: 11,
      endDay: 12,
    },
    cssVars: {
      '--bg-image': "url('/assets/themes/diwali-lights-bg.jpg')",
      '--bg-scrim': 'linear-gradient(180deg, rgba(18,12,42,0.65) 0%, rgba(22,14,48,0.46) 50%, rgba(10,6,24,0.92) 100%)',
      '--accent-primary': '#fbbf24',   // Diya amber
      '--accent-secondary': '#a855f7', // Festive royal violet
      '--accent-glow': 'rgba(251, 191, 36, 0.38)',
      '--card-bg': 'rgba(28, 18, 56, 0.52)',
      '--card-border': 'rgba(251, 191, 36, 0.25)',
      '--greeting-text': '#fef3c7',
    },
  },
};

export interface ThemeAdminConfig {
  mode: 'auto' | 'manual';
  overrideThemeId: ThemeId;
  /** Optional custom date windows configured from Owner Admin */
  customWindows?: Partial<Record<ThemeId, DateWindow>>;
}

const STORAGE_KEY = 'pangu_theme_admin_config';

function isDateInWindow(date: Date, window: DateWindow): boolean {
  const current = (date.getMonth() + 1) * 100 + date.getDate();
  const start = window.startMonth * 100 + window.startDay;
  const end = window.endMonth * 100 + window.endDay;

  if (start <= end) {
    return current >= start && current <= end;
  }
  // Handles wrap-around windows (e.g., Dec 20 – Jan 5)
  return current >= start || current <= end;
}

export function resolveActiveTheme(
  date: Date = new Date(),
  adminConfig?: ThemeAdminConfig
): PanguTheme {
  if (adminConfig?.mode === 'manual' && PANGU_THEMES[adminConfig.overrideThemeId]) {
    return PANGU_THEMES[adminConfig.overrideThemeId];
  }

  const candidates = Object.values(PANGU_THEMES)
    .filter((theme) => {
      const window = adminConfig?.customWindows?.[theme.id] ?? theme.dateWindow;
      return window ? isDateInWindow(date, window) : false;
    })
    .sort((a, b) => b.priority - a.priority);

  return candidates[0] ?? PANGU_THEMES.doomsday;
}

export function applyThemeCssVars(theme: PanguTheme): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  Object.entries(theme.cssVars).forEach(([key, value]) => {
    root.style.setProperty(key, value);
  });
}

export function loadThemeAdminConfig(): ThemeAdminConfig {
  if (typeof window === 'undefined') {
    return { mode: 'auto', overrideThemeId: 'doomsday' };
  }
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (raw) {
      return JSON.parse(raw) as ThemeAdminConfig;
    }
  } catch {
    // Fallback cleanly to auto mode
  }
  return { mode: 'auto', overrideThemeId: 'doomsday' };
}

export function saveThemeAdminConfig(config: ThemeAdminConfig): void {
  if (typeof window === 'undefined') return;
  window.localStorage.setItem(STORAGE_KEY, JSON.stringify(config));
}

export function useActiveTheme() {
  const [adminConfig, setAdminConfig] = useState<ThemeAdminConfig>(() => loadThemeAdminConfig());

  const activeTheme = useMemo(
    () => resolveActiveTheme(new Date(), adminConfig),
    [adminConfig]
  );

  useEffect(() => {
    applyThemeCssVars(activeTheme);
  }, [activeTheme]);

  const updateAdminConfig = (next: ThemeAdminConfig) => {
    setAdminConfig(next);
    saveThemeAdminConfig(next);
  };

  return {
    activeTheme,
    adminConfig,
    updateAdminConfig,
    allThemes: Object.values(PANGU_THEMES),
  };
}