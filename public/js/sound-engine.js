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

export function getPackVoiceStyle() {
  try { return localStorage.getItem("pangu_pack_voice_style") || "FRIENDLY"; } catch { return "FRIENDLY"; }
}
export function setPackVoiceStyle(code) {
  try { localStorage.setItem("pangu_pack_voice_style", code); } catch {}
}

export const VOICE_LANGUAGES = [
  ["EN", "English"],
  ["TANGLISH", "Tanglish"],
  ["TA", "தமிழ்"],
  ["HINGLISH", "Hinglish"],
  ["HI", "हिन्दी"]
];

export const VOICE_STYLES = [
  { id: "FRIENDLY", label: "Warm Buddy", pitch: 1.03, rate: 1.04 },
  { id: "HEROIC", label: "Commander", pitch: 0.84, rate: 0.96 },
  { id: "ENERGETIC", label: "Hype Spark", pitch: 1.18, rate: 1.14 },
  { id: "CALM", label: "Zen Calm", pitch: 0.95, rate: 0.92 }
];

export const SOUND_PROFILE_LABELS = {
  HUD_TECH: "Arc Pulse",
  TACTICAL_GRID: "Command Ping",
  COMIC_POP: "Comic Hit",
  ARCADE_8BIT: "Retro 8-Bit",
  TEMPLE_BELL: "Temple Bell",
  CRYSTAL_GLASS: "Glass Chime",
  CLASSIC_COIN: "Coin Spark"
};

export function soundProfileFor(themeId, layoutId) {
  if (themeId === "NEON_CYBER") return "ARCADE_8BIT";
  if (themeId === "KANCHI_SILK" || themeId === "CHOLA_BRONZE" || themeId === "OBSIDIAN_GOLD") return "TEMPLE_BELL";
  if (layoutId === "COMIC_PANEL" || themeId === "GAMMA_TITAN" || themeId === "QUANTUM_NEXUS") return "COMIC_POP";
  if (layoutId === "STARK_HUD" || themeId === "ARMORED_CRIMSON" || themeId === "THUNDER_STORM") return "HUD_TECH";
  if (layoutId === "COMMAND_GRID" || themeId === "SHIELD_COBALT" || themeId === "VIBRANIUM_ROYAL") return "TACTICAL_GRID";
  if (["LIQUID_GLASS", "AURORA_GLASS", "SUNSET_GLASS", "EMERALD_PRISM", "LAVENDER_MIST"].includes(themeId) || layoutId === "PILL_MODERN") {
    return "CRYSTAL_GLASS";
  }
  return "CLASSIC_COIN";
}

function buildPattern(profile, event) {
  const baseEvent = event === "EXPENSE_UPDATED"
    ? "EXPENSE_ADDED"
    : event === "GROUP_RESET"
      ? "SETTLEMENT_CONFIRMED"
      : (event === "EXPENSE_DELETED" || event === "MONTH_REVERTED")
        ? "PACK_APPLIED"
        : event;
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
    ARCADE_8BIT: {
      EXPENSE_ADDED: [{ t: 0, d: 0.07, f0: 587, f1: 587, g: 0.09, type: "square" }, { t: 0.065, d: 0.07, f0: 880, f1: 880, g: 0.09, type: "square" }, { t: 0.13, d: 0.15, f0: 1175, f1: 1175, g: 0.10, type: "square" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.07, f0: 523, f1: 523, g: 0.09, type: "square" }, { t: 0.06, d: 0.07, f0: 659, f1: 659, g: 0.09, type: "square" }, { t: 0.12, d: 0.07, f0: 784, f1: 784, g: 0.09, type: "square" }, { t: 0.18, d: 0.22, f0: 1046, f1: 1046, g: 0.10, type: "square" }],
      PACK_APPLIED: [{ t: 0, d: 0.065, f0: 440, f1: 880, g: 0.09, type: "square" }, { t: 0.07, d: 0.065, f0: 659, f1: 1318, g: 0.09, type: "square" }, { t: 0.14, d: 0.18, f0: 1568, f1: 1568, g: 0.10, type: "square" }]
    },
    TEMPLE_BELL: {
      EXPENSE_ADDED: [{ t: 0, d: 0.34, f0: 659, f1: 659, g: 0.14, type: "sine" }, { t: 0.11, d: 0.38, f0: 988, f1: 988, g: 0.10, type: "triangle" }],
      SETTLEMENT_CONFIRMED: [{ t: 0, d: 0.30, f0: 523, f1: 523, g: 0.13, type: "sine" }, { t: 0.12, d: 0.34, f0: 659, f1: 659, g: 0.12, type: "sine" }, { t: 0.24, d: 0.44, f0: 1046, f1: 1046, g: 0.12, type: "triangle" }],
      PACK_APPLIED: [{ t: 0, d: 0.38, f0: 440, f1: 440, g: 0.13, type: "sine" }, { t: 0.12, d: 0.42, f0: 659, f1: 659, g: 0.11, type: "triangle" }]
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
  let notes = (patterns[profile] || patterns.CRYSTAL_GLASS)[baseEvent] || patterns.CRYSTAL_GLASS.EXPENSE_ADDED;
  if (event === "EXPENSE_DELETED" || event === "MONTH_REVERTED") {
    notes = [{ t: 0, d: 0.11, f0: 784, f1: 523, g: 0.11, type: "triangle" }, { t: 0.09, d: 0.2, f0: 523, f1: 392, g: 0.12, type: "sine" }];
  }
  return isChristmasPeriodNow()
    ? [...notes, { t: 0.02, d: 0.09, f0: 2093, f1: 2093, g: 0.06, type: "sine" }, { t: 0.12, d: 0.11, f0: 2637, f1: 2637, g: 0.06, type: "sine" }]
    : notes;
}

let voiceVariantIdx = 0;
function pickVariant(list) {
  if (!list || list.length === 0) return "";
  const chosen = list[voiceVariantIdx % list.length];
  voiceVariantIdx = (voiceVariantIdx + 1) % 10000;
  return chosen;
}

function isChristmasPeriodNow() {
  return new Date().getMonth() === 11;
}

export function voicePhraseFor(packId, event, lang = "EN", style = "FRIENDLY", subtitle = "") {
  const cleanSub = String(subtitle || "").trim().slice(0, 48);
  const tail = cleanSub ? ` ${cleanSub}.` : "";
  const xmas = isChristmasPeriodNow();

  if (lang === "TA") {
    if (event === "EXPENSE_UPDATED") return "செலவு திருத்தப்பட்டது. நன்றி!";
    if (event === "EXPENSE_DELETED") return "செலவு நீக்கப்பட்டு கணக்கு சரி செய்யப்பட்டது.";
    if (event === "SETTLEMENT_CONFIRMED") return "கணக்கு முடிந்தது. மிக்க நன்றி!";
    if (event === "MONTH_REVERTED") return "மாத கணக்கு மீண்டும் திறக்கப்பட்டது!";
    if (event === "GROUP_RESET") return "குழு கணக்கு பூஜ்ஜியத்தில் இருந்து புதிதாக தொடங்கியது!";
    if (event === "PACK_APPLIED") return "புதிய தீம் இப்போது தயார்!";
    if (packId === "ARMOR_HUD") return pickVariant(["ஜார்விஸ் தயார். செலவு கணக்கில் பதிவாகிவிட்டது.", "வணக்கம், செலவு துல்லியமாக சேர்க்கப்பட்டது."]);
    if (packId === "STORMBREAKER") return pickVariant(["மின்னல் வேகத்தில் செலவு சேர்க்கப்பட்டது!", "இடி முழக்கம்! புதிய செலவு பதிவாகியது!"]);
    if (packId === "GAMMA_SMASH") return "பூம்! செலவு அதிரடியாக பதிவானது!";
    if (packId === "MADRAS_COFFEE") return "சுடச்சுட ஃபில்டர் காபி போல செலவு பதிவானது! நன்றி!";
    if (xmas) return "ஹோ ஹோ ஹோ! கிறிஸ்துமஸ் வாழ்த்துகளுடன் செலவு சேர்க்கப்பட்டது!";
    if (style === "HEROIC") return "அருமை அணி! செலவு பதிவாகிவிட்டது.";
    if (style === "ENERGETIC") return "அசத்தல்! செலவு சேர்க்கப்பட்டது!";
    if (style === "CALM") return "அமைதியாக சேமிக்கப்பட்டது. நன்றி.";
    return "செலவு சேர்க்கப்பட்டது. நன்றி!";
  }
  if (lang === "HI") {
    if (event === "EXPENSE_UPDATED") return "खर्च अपडेट हो गया। धन्यवाद!";
    if (event === "EXPENSE_DELETED") return "खर्च हटा दिया गया और हिसाब बराबर हो गया।";
    if (event === "SETTLEMENT_CONFIRMED") return "हिसाब पूरा हुआ। धन्यवाद!";
    if (event === "MONTH_REVERTED") return "पिछला महीना फिर से खुल गया है।";
    if (event === "GROUP_RESET") return "ग्रुप हिसाब फिर से शून्य से शुरू हुआ!";
    if (event === "PACK_APPLIED") return "नई थीम तैयार है!";
    if (packId === "ARMOR_HUD") return "जार्विस बोल रहा है, खर्च दर्ज हो गया।";
    if (packId === "STORMBREAKER") return "बिजली की रफ्तार से खर्च दर्ज हुआ!";
    if (packId === "GAMMA_SMASH") return "धमाका! खर्च जुड़ गया!";
    if (style === "HEROIC") return "खर्च दर्ज हो गया। शाबाश टीम!";
    if (style === "ENERGETIC") return "वाह! खर्च जुड़ गया, धन्यवाद!";
    if (style === "CALM") return "आसानी से सेव हो गया। धन्यवाद।";
    return "खर्च जुड़ गया। धन्यवाद!";
  }
  if (lang === "HINGLISH") {
    if (event === "EXPENSE_UPDATED") return "Transaction update ho gaya!";
    if (event === "EXPENSE_DELETED") return "Transaction delete kar diya aur hisaab sync hai.";
    if (event === "SETTLEMENT_CONFIRMED") return "Hisaab clear! Shukriya!";
    if (event === "MONTH_REVERTED") return "Month close revert ho gaya, ledger reopened!";
    if (event === "GROUP_RESET") return "Group clean slate! Sab zero se shuru.";
    if (event === "PACK_APPLIED") return "Theme ready hai!";
    if (packId === "ARMOR_HUD") return "Jarvis online — transaction log ho gaya, boss!";
    if (packId === "STORMBREAKER") return "Bijli ke jhatke jaisa fast save ho gaya!";
    if (packId === "GAMMA_SMASH") return "Boom! Bawaal entry add ho gayi!";
    if (style === "HEROIC") return "Mission expense logged. Shabaash team!";
    if (style === "ENERGETIC") return "Bawaal! Expense add ho gaya, shukriya!";
    if (style === "CALM") return "Aaram se save ho gaya. Shukriya.";
    return "Expense add ho gaya. Shukriya!";
  }
  if (lang === "TANGLISH") {
    if (event === "EXPENSE_UPDATED") return "Transaction update aachu!";
    if (event === "EXPENSE_DELETED") return "Transaction remove panniyachu, kanakku sari!";
    if (event === "SETTLEMENT_CONFIRMED") return "Settle aachu. Nandri!";
    if (event === "MONTH_REVERTED") return "Closed month thirumba open panniyachu!";
    if (event === "GROUP_RESET") return "Group clean reset! Zero la irundhu start!";
    if (event === "PACK_APPLIED") return "Theme ready! Super!";
    if (packId === "ARMOR_HUD") return "Jarvis solluren boss, expense correct-aa log aachu!";
    if (packId === "STORMBREAKER") return "Minnaal vegathula save aachu, mass!";
    if (packId === "GAMMA_SMASH") return "Boom! Adhiradiya add aachu, nandri!";
    if (packId === "MADRAS_COFFEE") return "Suda suda filter coffee vibe! Expense save aachu, nandri!";
    if (style === "ENERGETIC") return "Vera level! Expense add aachu, nandri!";
    return "Expense add aachu. Nandri!";
  }

  // English — expressive rotating movie character & seasonal personas
  if (event === "EXPENSE_UPDATED") {
    if (packId === "ARMOR_HUD") return `Correction calibrated, sir.${tail}`;
    if (packId === "STORMBREAKER") return `By thunder, updated and balanced!${tail}`;
    if (packId === "GAMMA_SMASH") return `Hulk fixed the math! Smash complete!${tail}`;
    return `Transaction updated and balanced.${tail}`;
  }
  if (event === "EXPENSE_DELETED") {
    if (packId === "ARMOR_HUD") return `Entry purged cleanly from the ledger, sir.${tail}`;
    if (packId === "STORMBREAKER") return `Banished back to Asgard! Entry removed.${tail}`;
    if (packId === "GAMMA_SMASH") return `Puny duplicate smashed! Removed cleanly.${tail}`;
    return `Transaction removed and balances updated.${tail}`;
  }
  if (event === "SETTLEMENT_CONFIRMED") {
    if (packId === "ARMOR_HUD") return pickVariant(["Payment telemetry verified. Ledger is crisp, sir.", "Jarvis confirms settlement received. All systems balanced."]);
    if (packId === "STORMBREAKER") return "For Asgard! Debt repaid with thunderous honor!";
    if (packId === "GAMMA_SMASH") return "Settled! Even Hulk approves zero debt!";
    if (packId === "MADRAS_COFFEE") return "Chai bills squared up! Nothing owes nobody.";
    if (xmas) return "Ho ho ho! Nice-list settlement confirmed!";
    return "Payment confirmed. Balances squared up!";
  }
  if (event === "MONTH_REVERTED") {
    if (packId === "ARMOR_HUD") return "Time-reversal protocol complete. Prior cycle unlocked, sir.";
    if (packId === "STORMBREAKER") return "Turned back the Bifrost! Cycle reopened cleanly.";
    return "Month close reverted cleanly. Balances restored!";
  }
  if (event === "GROUP_RESET") {
    if (packId === "ARMOR_HUD") return "Group ledger wiped to clean zero baseline, sir.";
    return "Group reset complete. Fresh zero baseline ready!";
  }
  if (event === "PACK_APPLIED") {
    if (packId === "ARMOR_HUD") return "Jarvis online. Mark armor HUD calibrated and ready, sir.";
    if (packId === "STORMBREAKER") return "I am Thor, god of thunder! Stormbreaker theme unleashed!";
    if (packId === "GAMMA_SMASH") return "Hulk smash! Gamma mode activated!";
    if (packId === "MADRAS_COFFEE") return "Vanakkam! Filter kaapi theme brewed hot!";
    return `${packId ? packId.replaceAll("_", " ") : "Theme pack"} activated!`;
  }
  if (xmas && packId !== "ARMOR_HUD" && packId !== "STORMBREAKER" && packId !== "GAMMA_SMASH") {
    return pickVariant([
      `Ho ho ho! Merry Christmas — transaction added!${tail}`,
      `Jingle all the way! Added cleanly to the group ledger.${tail}`
    ]);
  }
  const byPack = {
    ARMOR_HUD: [
      `At your service, sir. Transaction logged with precision.${tail}`,
      `Jarvis reporting: expense verified across all splits.${tail}`,
      `Telemetry locked in, boss. Balances updated cleanly.${tail}`
    ],
    STORMBREAKER: [
      `By Odin's beard! Transaction struck into the ledger!${tail}`,
      `Bring me expenses! Logged with Asgardian speed.${tail}`,
      `Heimdall sees every rupee — saved in a flash!${tail}`
    ],
    GAMMA_SMASH: [
      `Hulk smash! Expense logged big time!${tail}`,
      `Boom! Added and balanced!${tail}`
    ],
    SHIELD_ISSUE: [
      `Roger that, team. Transaction briefed and secured.${tail}`,
      `Squad expense synced. Eyes on the goal.${tail}`
    ],
    VIBRANIUM_NOIR: [
      `Vibranium precision — entry locked in. Wakanda forever.${tail}`
    ],
    MADRAS_COFFEE: [
      `Hot degree filter kaapi energy! Transaction brewed and logged!${tail}`,
      `Two teas, one split, zero tension! Added cleanly.${tail}`
    ]
  };
  if (byPack[packId]) return pickVariant(byPack[packId]);
  if (style === "HEROIC") return `Mission transaction logged. Great teamwork!${tail}`;
  if (style === "ENERGETIC") return `Awesome! Transaction added in style!${tail}`;
  if (style === "CALM") return `Smoothly recorded and balanced.${tail}`;
  return `Transaction added. Thank you!${tail}`;
}

function selectPreferredWebVoice(lang, packId) {
  const voices = window.speechSynthesis.getVoices?.() || [];
  if (!voices.length) return null;
  if (lang === "TA") return voices.find((v) => v.lang.toLowerCase().startsWith("ta")) || null;
  if (lang === "HI") return voices.find((v) => v.lang.toLowerCase().startsWith("hi")) || null;
  const preferredLangs = packId === "ARMOR_HUD"
    ? ["en-gb", "en-us", "en-in", "en"]
    : packId === "MADRAS_COFFEE" || lang === "TANGLISH" || lang === "HINGLISH"
      ? ["en-in", "en-gb", "en"]
      : ["en-us", "en-gb", "en-in", "en"];
  for (const tag of preferredLangs) {
    const natural = voices.find((v) =>
      v.lang.toLowerCase().startsWith(tag) &&
      (v.localService || /natural|google|siri|daniel|samantha|rishi|heera|ravi/i.test(v.name))
    );
    if (natural) return natural;
    const any = voices.find((v) => v.lang.toLowerCase().startsWith(tag));
    if (any) return any;
  }
  return null;
}

export function speakPanguVoice(event = "EXPENSE_ADDED", overridePackId = null, force = false, subtitle = "") {
  if (!force && !isPackVoiceEnabled()) return;
  if (typeof window === "undefined" || !("speechSynthesis" in window)) return;
  try {
    const lang = getPackVoiceLanguage();
    const styleId = getPackVoiceStyle();
    const styleDef = VOICE_STYLES.find((s) => s.id === styleId) || VOICE_STYLES[0];
    const packId = overridePackId || PANGU_THEME_PACKS.find(
      (p) => p.themeId === document.body.dataset.theme && p.layoutId === document.body.dataset.layout
    )?.id || null;
    const text = voicePhraseFor(packId, event, lang, styleId, subtitle);
    const u = new SpeechSynthesisUtterance(text);
    const chosenVoice = selectPreferredWebVoice(lang, packId);
    if (chosenVoice) u.voice = chosenVoice;
    u.lang = chosenVoice?.lang || (lang === "TA" ? "ta-IN" : lang === "HI" ? "hi-IN" : packId === "ARMOR_HUD" ? "en-GB" : "en-IN");
    let pitch = styleDef.pitch;
    let rate = styleDef.rate;
    if (packId === "ARMOR_HUD") { pitch = 0.94; rate = 1.03; }
    else if (packId === "STORMBREAKER") { pitch = 0.80; rate = 0.97; }
    else if (packId === "GAMMA_SMASH") { pitch = 0.72; rate = 0.92; }
    else if (packId === "MADRAS_COFFEE") { pitch = 1.06; rate = 1.02; }
    u.pitch = pitch;
    u.rate = rate;
    u.volume = 0.9;
    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(u);
  } catch {}
}

export function triggerCelebrationFx(event = "EXPENSE_ADDED", overridePack = null, force = false, subtitle = "") {
  if (!force && !isPackEffectsEnabled()) return;
  if (typeof document === "undefined") return;
  try {
    const pack = overridePack || PANGU_THEME_PACKS.find(
      (p) => p.themeId === document.body.dataset.theme && p.layoutId === document.body.dataset.layout
    );
    const themeId = pack?.themeId || document.body.dataset.theme;
    const layoutId = pack?.layoutId || document.body.dataset.layout;
    const primary = pack?.primary || getComputedStyle(document.body).getPropertyValue("--primary").trim() || "#0a66ff";
    const accent = pack?.accent || "#fbbf24";
    const isComic = layoutId === "COMIC_PANEL";
    const isArcade = themeId === "NEON_CYBER";
    const isDiamond = themeId === "KANCHI_SILK" || themeId === "OBSIDIAN_GOLD" || themeId === "CHOLA_BRONZE";
    const isXmas = isChristmasPeriodNow();

    const titles = {
      EXPENSE_ADDED: isComic ? "BOOM! ADDED!" : isArcade ? "1UP! ADDED!" : isXmas ? "🎄 Transaction Added!" : "Transaction Added",
      EXPENSE_UPDATED: "Transaction Updated",
      EXPENSE_DELETED: "Transaction Removed",
      SETTLEMENT_CONFIRMED: "Settlement Confirmed",
      MONTH_REVERTED: "Cycle Reverted",
      GROUP_RESET: "Group Reset Complete",
      PACK_APPLIED: `${pack?.name || "Theme"} Active`
    };
    const badgeLabel = titles[event] || "Pangu Ledger Updated";

    document.querySelectorAll(".pangu-fx-overlay").forEach((n) => n.remove());
    const overlay = document.createElement("div");
    overlay.className = `pangu-fx-overlay${isXmas ? " pangu-fx-christmas" : ""}`;
    overlay.setAttribute("aria-hidden", "true");

    const ring = document.createElement("div");
    ring.className = isDiamond ? "pangu-fx-ring pangu-fx-diamond" : "pangu-fx-ring";
    ring.style.borderColor = event === "EXPENSE_DELETED" ? "#ef4444" : (isXmas ? "#fbbf24" : (isDiamond ? accent : primary));
    ring.style.borderWidth = isComic ? "6px" : "3px";
    overlay.appendChild(ring);

    const card = document.createElement("div");
    card.className = "pangu-fx-card";
    card.style.borderColor = event === "EXPENSE_DELETED" ? "#ef4444" : (isXmas ? "#fbbf24" : primary);
    if (isComic) card.style.borderRadius = "8px";
    const badgeTitle = document.createElement("div");
    badgeTitle.className = "pangu-fx-title";
    badgeTitle.textContent = badgeLabel;
    badgeTitle.style.color = event === "EXPENSE_DELETED" ? "#f87171" : (isXmas ? "#fde68a" : accent);
    card.appendChild(badgeTitle);
    if (subtitle) {
      const sub = document.createElement("div");
      sub.className = "pangu-fx-sub";
      sub.textContent = subtitle;
      card.appendChild(sub);
    }
    if (isXmas) {
      const festLine = document.createElement("div");
      festLine.className = "pangu-fx-sub";
      festLine.textContent = "🔔 ❄️ ⭐ 🎅 🦌";
      card.appendChild(festLine);
    }
    overlay.appendChild(card);

    for (let i = 0; i < 16; i++) {
      const spark = document.createElement("span");
      spark.className = isArcade ? "pangu-fx-spark pangu-fx-pixel" : "pangu-fx-spark";
      const angle = (Math.PI * 2 * i) / 16;
      const dist = 115 + (i % 3) * 32;
      spark.style.setProperty("--dx", `${Math.cos(angle) * dist}px`);
      spark.style.setProperty("--dy", `${Math.sin(angle) * dist}px`);
      spark.style.background = isXmas
        ? (i % 3 === 0 ? "#fbbf24" : i % 3 === 1 ? "#ef4444" : "#10b981")
        : (i % 3 === 0 ? primary : i % 3 === 1 ? accent : "#ffffff");
      overlay.appendChild(spark);
    }

    document.body.appendChild(overlay);
    setTimeout(() => overlay.remove(), 1400);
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

export function triggerPackFeedback(event = "EXPENSE_ADDED", overridePack = null, force = false, subtitle = "") {
  playPanguSound(event, overridePack?.themeId || null, overridePack?.layoutId || null, force);
  speakPanguVoice(event, overridePack?.id || null, force, subtitle);
  triggerCelebrationFx(event, overridePack, force, subtitle);
}

export function playToggleChime(enabled) {
  try {
    const ctx = getAudioContext();
    if (!ctx) return;
    const notes = enabled
      ? [{ t: 0, d: 0.08, f0: 620, f1: 740, g: 0.12, type: "sine" }, { t: 0.065, d: 0.13, f0: 880, f1: 1046, g: 0.14, type: "sine" }]
      : [{ t: 0, d: 0.085, f0: 740, f1: 620, g: 0.12, type: "sine" }, { t: 0.07, d: 0.13, f0: 523, f1: 415, g: 0.12, type: "sine" }];
    const now = ctx.currentTime;
    notes.forEach((n) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = n.type;
      osc.frequency.setValueAtTime(n.f0, now + n.t);
      osc.frequency.exponentialRampToValueAtTime(Math.max(20, n.f1), now + n.t + n.d);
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

export function speakToggleCue(featureLabel, enabled) {
  if (typeof window === "undefined" || !("speechSynthesis" in window)) return;
  try {
    const lang = getPackVoiceLanguage();
    const styleId = getPackVoiceStyle();
    const styleDef = VOICE_STYLES.find((s) => s.id === styleId) || VOICE_STYLES[0];
    const text = lang === "TA"
      ? `${featureLabel} ${enabled ? "ஆன்" : "ஆஃப்"}`
      : lang === "HI"
        ? `${featureLabel} ${enabled ? "चालू" : "बंद"}`
        : lang === "TANGLISH"
          ? `${featureLabel} ${enabled ? "on aachu" : "off aachu"}`
          : lang === "HINGLISH"
            ? `${featureLabel} ${enabled ? "on ho gaya" : "off ho gaya"}`
            : `${featureLabel} ${enabled ? "on" : "off"}`;
    const u = new SpeechSynthesisUtterance(text);
    u.lang = lang === "TA" ? "ta-IN" : lang === "HI" ? "hi-IN" : "en-IN";
    u.pitch = styleDef.pitch;
    u.rate = styleDef.rate;
    u.volume = 0.85;
    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(u);
  } catch {}
}
