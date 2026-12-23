// Lightweight Web Audio API sound synthesizer + offline speechSynthesis voice cues
// + DOM celebration FX overlay matching Android's PanguSoundEngine, PanguVoiceEngine & PackCelebrationOverlay.

import { PANGU_THEME_PACKS } from "./firebase-config.js";

let sharedCtx = null;

function getAudioContext() {
  if (typeof window === "undefined") return null;
  const Ctx = window.AudioContext || window.webkitAudioContext;
  if (!Ctx) return null;
  if (!sharedCtx) sharedCtx = new Ctx();
  if (sharedCtx.state === "suspended") sharedCtx.resume().catch(() => {});
  return sharedCtx;
}

export function isPackSoundsEnabled() {
  try { return localStorage.getItem("pangu_pack_sounds") !== "0"; } catch { return true; }
}
export function setPackSoundsEnabled(enabled) {
  try { localStorage.setItem("pangu_pack_sounds", enabled ? "1" : "0"); } catch {}
}

export function isPackVoiceEnabled() {
  try { return localStorage.getItem("pangu_pack_voice") !== "0"; } catch { return true; }
}
export function setPackVoiceEnabled(enabled) {
  try { localStorage.setItem("pangu_pack_voice", enabled ? "1" : "0"); } catch {}
}

export function isPackEffectsEnabled() {
  try { return localStorage.getItem("pangu_pack_fx") !== "0"; } catch { return true; }
}
export function setPackEffectsEnabled(enabled) {
  try { localStorage.setItem("pangu_pack_fx", enabled ? "1" : "0"); } catch {}
}

export function getPackVoiceLanguage() {
  try { return localStorage.getItem("pangu_pack_voice_lang") || "EN"; } catch { return "EN"; }
}
export function setPackVoiceLanguage(code) {
  try { localStorage.setItem("pangu_pack_voice_lang", code); } catch {}
}

export const SOUND_PROFILE_LABELS = {
  HUD_TECH: "Arc Pulse",
  TACTICAL_GRID: "Command Ping",
  COMIC_POP: "Comic Hit",
  CRYSTAL_GLASS: "Glass Chime",
  CLASSIC_COIN: "Coin Spark"
};

export function soundProfileFor(themeId, layoutId) {
  if (layoutId === "COMIC_PANEL" || themeId === "GAMMA_TITAN" || themeId === "QUANTUM_NEXUS") return "COMIC_POP";
  if (layoutId === "STARK_HUD" || themeId === "ARMORED_CRIMSON" || themeId === "THUNDER_STORM") return "HUD_TECH";
  if (layoutId === "COMMAND_GRID" || themeId === "SHIELD_COBALT" || themeId === "VIBRANIUM_ROYAL") return "TACTICAL_GRID";
  if (["LIQUID_GLASS", "AURORA_GLASS", "SUNSET_GLASS", "EMERALD_PRISM", "LAVENDER_MIST", "NEON_CYBER", "OBSIDIAN_GOLD"].includes(themeId) || layoutId === "PILL_MODERN") {
    return "CRYSTAL_GLASS";
  }
  return "CLASSIC_COIN";
}

function buildPattern(profile, event) {
  const patterns = {
    HUD_TECH: {
      EXPENSE_ADDED: [{ t: 0, d: 0.12, f0: 520, f1: 980, g: 0.14, type: "triangle" }, { t: 0.095, d: 0.19, f0: 988, f1: 1318, g: 0.13, type: "sine" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.11, f0: 587, f1: 880, g: 0.14, type: "triangle" }, { t: 0.08, d: 0.13, f0: 880, f1: 1175, g: 0.14, type: "triangle" }, { t: 0.17, d: 0.26, f0: 1318, f1: 1568, g: 0.16, type: "sine" }],
      PACK_APPLIED: [{ t: 0, d: 0.18, f0: 320, f1: 880, g: 0.15, type: "triangle" }, { t: 0.12, d: 0.22, f0: 1046, f1: 1046, g: 0.12, type: "sine" }]
    },
    TACTICAL_GRID: {
      EXPENSE_ADDED: [{ t: 0, d: 0.11, f0: 440, f1: 440, g: 0.15, type: "triangle" }, { t: 0.085, d: 0.20, f0: 659, f1: 659, g: 0.16, type: "triangle" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.12, f0: 440, f1: 440, g: 0.14, type: "triangle" }, { t: 0.09, d: 0.12, f0: 554, f1: 554, g: 0.14, type: "triangle" }, { t: 0.18, d: 0.28, f0: 659, f1: 659, g: 0.17, type: "triangle" }],
      PACK_APPLIED: [{ t: 0, d: 0.15, f0: 392, f1: 392, g: 0.14, type: "triangle" }, { t: 0.095, d: 0.23, f0: 587, f1: 587, g: 0.15, type: "triangle" }]
    },
    COMIC_POP: {
      EXPENSE_ADDED: [{ t: 0, d: 0.12, f0: 190, f1: 78, g: 0.24, type: "sine" }, { t: 0.04, d: 0.17, f0: 523, f1: 784, g: 0.14, type: "square" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.13, f0: 210, f1: 82, g: 0.24, type: "sine" }, { t: 0.065, d: 0.13, f0: 659, f1: 659, g: 0.12, type: "triangle" }, { t: 0.15, d: 0.24, f0: 1046, f1: 1046, g: 0.14, type: "triangle" }],
      PACK_APPLIED: [{ t: 0, d: 0.15, f0: 170, f1: 68, g: 0.24, type: "sine" }, { t: 0.055, d: 0.20, f0: 440, f1: 880, g: 0.12, type: "triangle" }]
    },
    CRYSTAL_GLASS: {
      EXPENSE_ADDED: [{ t: 0, d: 0.16, f0: 784, f1: 784, g: 0.11, type: "sine" }, { t: 0.09, d: 0.24, f0: 1175, f1: 1175, g: 0.10, type: "sine" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.15, f0: 784, f1: 784, g: 0.11, type: "sine" }, { t: 0.08, d: 0.18, f0: 1046, f1: 1046, g: 0.11, type: "sine" }, { t: 0.16, d: 0.30, f0: 1568, f1: 1568, g: 0.11, type: "sine" }],
      PACK_APPLIED: [{ t: 0, d: 0.22, f0: 659, f1: 659, g: 0.10, type: "sine" }, { t: 0.095, d: 0.26, f0: 988, f1: 988, g: 0.10, type: "sine" }]
    },
    CLASSIC_COIN: {
      EXPENSE_ADDED: [{ t: 0, d: 0.095, f0: 988, f1: 988, g: 0.13, type: "sine" }, { t: 0.075, d: 0.24, f0: 1318, f1: 1318, g: 0.14, type: "sine" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.10, f0: 988, f1: 988, g: 0.13, type: "sine" }, { t: 0.08, d: 0.10, f0: 1318, f1: 1318, g: 0.13, type: "sine" }, { t: 0.16, d: 0.28, f0: 1568, f1: 1568, g: 0.14, type: "sine" }],
      PACK_APPLIED: [{ t: 0, d: 0.11, f0: 880, f1: 880, g: 0.12, type: "sine" }, { t: 0.085, d: 0.24, f0: 1318, f1: 1318, g: 0.13, type: "sine" }]
    }
  };
  return (patterns[profile] || patterns.CRYSTAL_GLASS)[event] || patterns.CRYSTAL_GLASS.EXPENSE_ADDED;
}

export function voicePhraseFor(packId, event, lang = "EN") {
  if (lang === "TA") {
    if (event === "SETTLEMENT_CONFIRMED") return "கணக்கு முடிந்தது. நன்றி!";
    if (event === "PACK_APPLIED") return "புதிய தீம் தயார்!";
    return "செலவு சேர்க்கப்பட்டது. நன்றி!";
  }
  if (lang === "TANGLISH") {
    if (event === "SETTLEMENT_CONFIRMED") return "Settle aachu. Nandri!";
    if (event === "PACK_APPLIED") return "Theme ready! Super!";
    if (packId === "GAMMA_SMASH") return "Boom! Expense add aachu, nandri!";
    if (packId === "STORMBREAKER") return "Flash la save aachu, nandri!";
    return "Expense add aachu. Nandri!";
  }
  if (event === "SETTLEMENT_CONFIRMED") {
    if (packId === "STORMBREAKER") return "Settled in a flash. Thank you.";
    if (packId === "GAMMA_SMASH") return "All clear! Settled, thank you!";
    return "Payment confirmed. Thank you!";
  }
  if (event === "PACK_APPLIED") return "Theme pack activated!";
  const byPack = {
    ARMOR_HUD: "Expense logged. Thank you.",
    SHIELD_ISSUE: "Recorded, team. Thank you.",
    STORMBREAKER: "Saved in a flash. Thank you.",
    GAMMA_SMASH: "Boom! Expense added, thank you!",
    VIBRANIUM_NOIR: "Secured in the ledger. Thank you.",
    QUANTUM_PULSE: "Synced across the grid. Thank you."
  };
  return byPack[packId] || "Expense added. Thank you!";
}

export function speakPanguVoice(event = "EXPENSE_ADDED", overridePackId = null, force = false) {
  if (!force && !isPackVoiceEnabled()) return;
  if (typeof window === "undefined" || !("speechSynthesis" in window)) return;
  try {
    const lang = getPackVoiceLanguage();
    const packId = overridePackId || PANGU_THEME_PACKS.find(
      (p) => p.themeId === document.body.dataset.theme && p.layoutId === document.body.dataset.layout
    )?.id || null;
    const text = voicePhraseFor(packId, event, lang);
    const u = new SpeechSynthesisUtterance(text);
    u.lang = lang === "TA" ? "ta-IN" : "en-IN";
    u.rate = 1.06;
    u.volume = 0.85;
    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(u);
  } catch {}
}

export function triggerCelebrationFx(event = "EXPENSE_ADDED", overridePack = null, force = false) {
  if (!force && !isPackEffectsEnabled()) return;
  if (typeof document === "undefined") return;
  try {
    const pack = overridePack || PANGU_THEME_PACKS.find(
      (p) => p.themeId === document.body.dataset.theme && p.layoutId === document.body.dataset.layout
    );
    const primary = pack?.primary || getComputedStyle(document.body).getPropertyValue("--primary").trim() || "#0a66ff";
    const accent = pack?.accent || "#fbbf24";
    const isComic = (pack?.layoutId || document.body.dataset.layout) === "COMIC_PANEL";
    const badgeLabel = event === "SETTLEMENT_CONFIRMED"
      ? "SETTLED!"
      : event === "PACK_APPLIED"
        ? `${(pack?.name || "THEME").toUpperCase()} ACTIVE`
        : isComic ? "BOOM! ADDED!" : "EXPENSE ADDED!";

    const overlay = document.createElement("div");
    overlay.className = "pangu-fx-overlay";
    overlay.setAttribute("aria-hidden", "true");

    const ring = document.createElement("div");
    ring.className = "pangu-fx-ring";
    ring.style.borderColor = primary;
    ring.style.borderWidth = isComic ? "6px" : "3px";
    overlay.appendChild(ring);

    const badge = document.createElement("div");
    badge.className = "pangu-fx-badge";
    badge.textContent = badgeLabel;
    badge.style.background = isComic ? accent : primary;
    badge.style.color = isComic ? "#0f172a" : "#ffffff";
    badge.style.borderRadius = isComic ? "6px" : "999px";
    overlay.appendChild(badge);

    for (let i = 0; i < 14; i++) {
      const spark = document.createElement("span");
      spark.className = "pangu-fx-spark";
      const angle = (Math.PI * 2 * i) / 14;
      const dist = 110 + (i % 3) * 28;
      spark.style.setProperty("--dx", `${Math.cos(angle) * dist}px`);
      spark.style.setProperty("--dy", `${Math.sin(angle) * dist}px`);
      spark.style.background = i % 3 === 0 ? primary : i % 3 === 1 ? accent : "#ffffff";
      overlay.appendChild(spark);
    }

    document.body.appendChild(overlay);
    setTimeout(() => overlay.remove(), 1100);
  } catch {}
}

export function playPanguSound(event = "EXPENSE_ADDED", overrideThemeId = null, overrideLayoutId = null, force = false) {
  if (!force && !isPackSoundsEnabled()) return;
  try {
    const ctx = getAudioContext();
    if (!ctx) return;
    const themeId = overrideThemeId || document.body.dataset.theme || "LIQUID_GLASS";
    const layoutId = overrideLayoutId || document.body.dataset.layout || "PILL_MODERN";
    const profile = soundProfileFor(themeId, layoutId);
    const notes = buildPattern(profile, event);
    const now = ctx.currentTime;
    notes.forEach((n) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = n.type || "sine";
      osc.frequency.setValueAtTime(n.f0, now + n.t);
      if (n.f1 !== n.f0) osc.frequency.exponentialRampToValueAtTime(Math.max(20, n.f1), now + n.t + n.d);
      gain.gain.setValueAtTime(0.0001, now + n.t);
      gain.gain.linearRampToValueAtTime(n.g, now + n.t + 0.008);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + n.t + n.d);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + n.t);
      osc.stop(now + n.t + n.d + 0.02);
    });
  } catch {}
}

export function triggerPackFeedback(event = "EXPENSE_ADDED", overridePack = null, force = false) {
  playPanguSound(event, overridePack?.themeId || null, overridePack?.layoutId || null, force);
  speakPanguVoice(event, overridePack?.id || null, force);
  triggerCelebrationFx(event, overridePack, force);
}
