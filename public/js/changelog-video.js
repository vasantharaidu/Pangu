/**
 * Zero-dependency animated version-to-version Changelog Video Reel Player
 * with synthesized Web Audio API ambient lo-fi BGM for the Pangu Web PWA.
 */

export const CHANGELOG_REEL_CHAPTERS = [
  {
    fromVersion: "v1.0.43",
    toVersion: "v1.0.44",
    headline: "Instant Web PWA Launch",
    tag: "FIX",
    accentStart: "#0EA5E9",
    accentEnd: "#6366F1",
    highlights: [
      "Fixed Web PWA startup SyntaxError on ourpangu.web.app",
      "Network-first Service Worker prevents stale module crashes",
      "Non-blocking auth boot & preserved Follow Phone theme"
    ]
  },
  {
    fromVersion: "v1.0.44",
    toVersion: "v1.0.45",
    headline: "Cycle Safety & Festivals",
    tag: "NEW",
    accentStart: "#10B981",
    accentEnd: "#06B6D4",
    highlights: [
      "Two-person Revert Close Month with zero-sum checks",
      "Worldwide festivals across 12 currencies & Christmas FX",
      "Animated Chai Kadai update showcase under 20 MB"
    ]
  },
  {
    fromVersion: "v1.0.45",
    toVersion: "v1.0.46",
    headline: "Wrap Accuracy & Reversals",
    tag: "FIX",
    accentStart: "#F59E0B",
    accentEnd: "#EA580C",
    highlights: [
      "Early Close Notice when closing before month end",
      "Unblocked revert when cancelled late entries net to ₹0",
      "Cycle-scoped Monthly Wrap & Sync Stored Balances"
    ]
  },
  {
    fromVersion: "v1.0.46",
    toVersion: "v1.0.47",
    headline: "Tea Kadai Polish & Privacy",
    tag: "NEW",
    accentStart: "#EC4899",
    accentEnd: "#8B5CF6",
    highlights: [
      "Meter-tea pouring upgrade scene with 5-tap Easter egg",
      "Harmonized Theme Pack switches & faster Sign Out",
      "Truly anonymous Feedback & Photo Picker DP upload"
    ]
  },
  {
    fromVersion: "v1.0.47",
    toVersion: "v1.0.48",
    headline: "Owner Reset & Character Voices",
    tag: "NEW",
    accentStart: "#14B8A6",
    accentEnd: "#0284C7",
    highlights: [
      "Archive & Start Fresh (₹0.00) or double-confirm reset",
      "Full Revert Close Month with email approval notices",
      "Transaction popups, spring buttons & natural voices"
    ]
  },
  {
    fromVersion: "v1.0.48",
    toVersion: "v1.0.49",
    headline: "Liquid Glass Splash & Wrap Share",
    tag: "NEW",
    accentStart: "#F97316",
    accentEnd: "#14B8A6",
    highlights: [
      "6-scene Pangu (பங்கு) startup splash with Replay controls",
      "Re-importable backup CSV before archiving & clearing",
      "Readable Group Email + Monthly Wrap PNG for WhatsApp",
      "Clean launcher app name: plain \"Pangu\""
    ]
  },
  {
    fromVersion: "v1.0.49",
    toVersion: "v1.0.50",
    headline: "Member Photos, Cropper & Share Sheet",
    tag: "NEW",
    accentStart: "#0EA5E9",
    accentEnd: "#8B5CF6",
    highlights: [
      "Member avatars visible across Member, Settlements & Chat",
      "Interactive zoom, pan & rotate image cropper (DP & Group)",
      "Share App (APK or Link) bottom sheet with release link"
    ]
  },
  {
    fromVersion: "v1.0.50",
    toVersion: "v1.0.51",
    headline: "Pull-to-Refresh, Web Link & Chai Kadai Video",
    tag: "NEW",
    accentStart: "#F59E0B",
    accentEnd: "#10B981",
    highlights: [
      "Pull down to refresh across home, groups & detail tabs",
      "Share Download Link now includes iOS & Web URL",
      "New animated Chai Kadai update screen video with audio"
    ]
  },
  {
    fromVersion: "v1.0.51",
    toVersion: "v1.0.52",
    headline: "Opening Video, Chai Kadai v3 & Release Fix",
    tag: "NEW",
    accentStart: "#F97316",
    accentEnd: "#14B8A6",
    highlights: [
      "Opening app video with audio, mute, Skip & fallback",
      "Chai Kadai update video with drink close-ups & token line",
      "Removed stray Studio Mobile workflow — always Pangu.apk"
    ]
  },
  {
    fromVersion: "v1.0.52",
    toVersion: "v1.0.53",
    headline: "Phone-Number Groups & 1-Tap Group SMS",
    tag: "NEW",
    accentStart: "#10B981",
    accentEnd: "#0EA5E9",
    highlights: [
      "Bulk paste phone numbers (optional names) in Create Group",
      "Optional email at creation — link Google login later",
      "1-tap Group SMS with all numbers & cycle balance summary"
    ]
  },
  {
    fromVersion: "v1.0.53",
    toVersion: "v1.0.54",
    headline: "Tanglish SMS Composer & Updater Fallback",
    tag: "RELEASE",
    accentStart: "#F59E0B",
    accentEnd: "#14B8A6",
    highlights: [
      "Editable Group SMS with Summary, Reminder & Quick Note",
      "Tanglish greeting, Total Spend & Share/Copy actions",
      "Updater falls back across releases for newest Pangu.apk"
    ]
  },
  {
    fromVersion: "v1.0.54",
    toVersion: "v1.0.55",
    headline: "Member-Only Push Security & Token Cleanup",
    tag: "RELEASE",
    accentStart: "#10B981",
    accentEnd: "#6366F1",
    highlights: [
      "Device FCM token cleared automatically on sign-out & delete",
      "Hardened free-forever reminder sender (active members only)",
      "Server-only Firestore lock prevents replayed alerts"
    ]
  },
  {
    fromVersion: "v1.0.55",
    toVersion: "v1.0.56",
    headline: "Clean Opening Video, Synced Updates & Smart Greetings",
    tag: "RELEASE",
    accentStart: "#F59E0B",
    accentEnd: "#EC4899",
    highlights: [
      "Gemini sparkle logo removed from opening splash video",
      "Update video plays once or syncs 0% → 100% with download",
      "Festivals auto-advance cleanly or stay blank when over"
    ]
  },
  {
    fromVersion: "v1.0.56",
    toVersion: "v1.0.57",
    headline: "Perpetual Global Festivals & Calendar Picker",
    tag: "RELEASE",
    accentStart: "#F97316",
    accentEnd: "#38BDF8",
    highlights: [
      "64 Indian & International festivals auto-computed every year",
      "Perpetual festival browser with year stepper & filters",
      "Calendar date pickers for custom manual festivals"
    ]
  },
  {
    fromVersion: "v1.0.57",
    toVersion: "v1.0.58",
    headline: "Video, Audio & Download Sync + Audio Focus",
    tag: "RELEASE",
    accentStart: "#F59E0B",
    accentEnd: "#10B981",
    highlights: [
      "Update video, audio & download progress synced live 0% → 100%",
      "Boost-without-sugar timing & polished celebration ending",
      "Zero-B-frame opening video + polite Android audio focus"
    ]
  },
  {
    fromVersion: "v1.0.58",
    toVersion: "v1.0.59",
    headline: "Install & Upgrade Welcome Showcase Video",
    tag: "RELEASE",
    accentStart: "#16A34A",
    accentEnd: "#F59E0B",
    highlights: [
      "New Tamil voiceover Pangu opening video (logo-free, 2.1 MB)",
      "Plays only on first install or newer version upgrade",
      "Instant daily launches & manual replay in Theme Packs"
    ]
  },
  {
    fromVersion: "v1.0.59",
    toVersion: "v1.0.60",
    headline: "Peer Confirmation for Expense Changes",
    tag: "RELEASE",
    accentStart: "#0A66FF",
    accentEnd: "#14B8A6",
    highlights: [
      "All multi-member expense edits & deletes queue for confirmation",
      "Balances & adjustments stay untouched until a peer confirms",
      "Original payer, admin, or any other member can confirm/reject"
    ]
  },
  {
    fromVersion: "v1.0.60",
    toVersion: "v1.0.61",
    headline: "Creator & Admin Review Controls",
    tag: "RELEASE",
    accentStart: "#10B981",
    accentEnd: "#0A66FF",
    highlights: [
      "Group creators & app admin can confirm, reject, or cancel own requests",
      "Regular members still require another member's confirmation",
      "Clearer eligible-approver labels excluding the requester"
    ]
  },
  {
    fromVersion: "v1.0.61",
    toVersion: "v1.0.62",
    headline: "Quick Nav, Bottom Audit & Smart Categories",
    tag: "RELEASE",
    accentStart: "#14B8A6",
    accentEnd: "#6366F1",
    highlights: [
      "Back & Home navigation bar with history on Web & Android",
      "Pinned Activity Audit bar inside Group Details",
      "Simplified Add Expense & offline Smart Category auto-detection"
    ]
  },
  {
    fromVersion: "v1.0.62",
    toVersion: "v1.0.63",
    headline: "Silent Background Updates",
    tag: "LATEST",
    accentStart: "#0EA5E9",
    accentEnd: "#10B981",
    highlights: [
      "Silent Android APK downloads with archive validation & 1-tap Install",
      "Auto-cleans stale update files after manual or in-app upgrades",
      "Silent Web PWA cache refresh & safe auto-reload when idle"
    ]
  }
];

const CHAPTER_DURATION_MS = 5600;

function createAmbientBgm() {
  const Ctx = typeof window !== "undefined" ? (window.AudioContext || window.webkitAudioContext) : null;
  let ctx = null;
  let loopTimer = null;
  let active = false;
  let chordIndex = 0;

  // Fmaj7 -> Em7 -> Dm7 -> Cmaj7
  const chords = [
    [174.61, 220.0, 261.63, 329.63],
    [164.81, 196.0, 246.94, 293.66],
    [146.83, 174.61, 220.0, 261.63],
    [130.81, 164.81, 196.0, 246.94]
  ];
  const arp = [
    [523.25, 659.25, 440.0, 659.25],
    [493.88, 587.33, 392.0, 587.33],
    [440.0, 523.25, 349.23, 523.25],
    [392.0, 493.88, 329.63, 493.88]
  ];

  function scheduleChord() {
    if (!active || !ctx) return;
    const now = ctx.currentTime;
    const dur = 2.8;
    const chord = chords[chordIndex % chords.length];
    const notes = arp[chordIndex % arp.length];
    chordIndex += 1;

    chord.forEach((freq) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(freq, now);
      gain.gain.setValueAtTime(0.0001, now);
      gain.gain.linearRampToValueAtTime(0.032, now + 0.35);
      gain.gain.linearRampToValueAtTime(0.025, now + dur - 0.5);
      gain.gain.linearRampToValueAtTime(0.0001, now + dur);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now);
      osc.stop(now + dur + 0.05);
    });

    notes.forEach((freq, i) => {
      const start = now + i * (dur / 4);
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "triangle";
      osc.frequency.setValueAtTime(freq, start);
      gain.gain.setValueAtTime(0.0001, start);
      gain.gain.linearRampToValueAtTime(0.028, start + 0.03);
      gain.gain.exponentialRampToValueAtTime(0.0001, start + 0.85);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(start);
      osc.stop(start + 0.9);
    });
  }

  return {
    start() {
      if (active || !Ctx) return;
      try {
        if (!ctx) ctx = new Ctx();
        if (ctx.state === "suspended") ctx.resume().catch(() => {});
        active = true;
        scheduleChord();
        loopTimer = window.setInterval(scheduleChord, 2750);
      } catch {}
    },
    pause() {
      active = false;
      if (loopTimer) {
        window.clearInterval(loopTimer);
        loopTimer = null;
      }
      if (ctx && ctx.state === "running") {
        ctx.suspend().catch(() => {});
      }
    },
    stop() {
      active = false;
      if (loopTimer) {
        window.clearInterval(loopTimer);
        loopTimer = null;
      }
      if (ctx) {
        ctx.close().catch(() => {});
        ctx = null;
      }
    }
  };
}

export function mountChangelogVideo({
  chapters = CHANGELOG_REEL_CHAPTERS,
  startIndex = 0,
  autoPlay = true,
  onClose = () => {}
} = {}) {
  const existing = document.getElementById("pangu-changelog-video");
  if (existing) existing.remove();

  const safeChapters = chapters.length ? chapters : CHANGELOG_REEL_CHAPTERS;
  let chapterIndex = Math.max(0, Math.min(safeChapters.length - 1, startIndex));
  let isPlaying = Boolean(autoPlay);
  let isMuted = false;
  let speed = 1;
  let elapsedMs = 0;
  let finished = false;
  let destroyed = false;
  let lastTick = performance.now();

  const bgm = createAmbientBgm();

  const overlay = document.createElement("div");
  overlay.id = "pangu-changelog-video";
  overlay.className = "cv-overlay";
  overlay.setAttribute("role", "dialog");
  overlay.setAttribute("aria-label", "Pangu Release Changelog Video");

  overlay.innerHTML = `
    <span class="cv-orb cv-orb-1" aria-hidden="true"></span>
    <span class="cv-orb cv-orb-2" aria-hidden="true"></span>
    <div class="cv-topbar">
      <span class="cv-transition-pill" id="cv-top-pill"></span>
      <div class="cv-top-actions">
        <span class="cv-eq" id="cv-eq" aria-hidden="true"><span></span><span></span><span></span><span></span></span>
        <button type="button" class="cv-icon-btn" id="cv-mute-btn" aria-label="Mute or unmute BGM">🔊</button>
        <button type="button" class="cv-icon-btn" id="cv-close-btn" aria-label="Close release video">✕</button>
      </div>
    </div>
    <div class="cv-stage" id="cv-stage"></div>
    <div class="cv-bottom">
      <div class="cv-jump-strip">
        ${safeChapters.map((c, idx) => `<button type="button" class="cv-jump-pill" data-cv-jump="${idx}">${c.toVersion}</button>`).join("")}
      </div>
      <div class="cv-progress">
        ${safeChapters.map(() => `<div class="cv-seg"><div class="cv-seg-fill"></div></div>`).join("")}
      </div>
      <div class="cv-controls">
        <button type="button" class="cv-text-btn" id="cv-speed-btn">1x</button>
        <div class="cv-transport">
          <button type="button" class="cv-icon-btn" id="cv-prev-btn" aria-label="Previous version">⏮</button>
          <button type="button" class="cv-play-main" id="cv-play-btn" aria-label="Play or pause">❚❚</button>
          <button type="button" class="cv-icon-btn" id="cv-next-btn" aria-label="Next version">⏭</button>
        </div>
        <button type="button" class="cv-text-btn cv-light" id="cv-replay-btn">Replay</button>
      </div>
    </div>
  `;

  document.body.appendChild(overlay);

  const orb1 = overlay.querySelector(".cv-orb-1");
  const orb2 = overlay.querySelector(".cv-orb-2");
  const topPill = overlay.querySelector("#cv-top-pill");
  const eqEl = overlay.querySelector("#cv-eq");
  const stageEl = overlay.querySelector("#cv-stage");
  const segFills = [...overlay.querySelectorAll(".cv-seg-fill")];
  const playBtn = overlay.querySelector("#cv-play-btn");
  const muteBtn = overlay.querySelector("#cv-mute-btn");
  const speedBtn = overlay.querySelector("#cv-speed-btn");

  const syncAudio = () => {
    const shouldPlay = isPlaying && !isMuted && !finished && !destroyed;
    eqEl.classList.toggle("cv-active", shouldPlay);
    muteBtn.textContent = isMuted ? "🔇" : "🔊";
    playBtn.textContent = finished ? "↺" : isPlaying ? "❚❚" : "▶";
    if (shouldPlay) bgm.start();
    else bgm.pause();
  };

  const renderChapter = () => {
    const c = safeChapters[chapterIndex];
    topPill.textContent = `${c.fromVersion} → ${c.toVersion}`;
    orb1.style.background = c.accentStart;
    orb2.style.background = c.accentEnd;
    stageEl.innerHTML = `
      <div class="cv-card">
        <div class="cv-card-meta">
          <span class="cv-tag-pill">✦ ${c.tag}</span>
          <span class="cv-count">${chapterIndex + 1} / ${safeChapters.length}</span>
        </div>
        <div>
          <div class="cv-ver-label">${c.fromVersion}  →  ${c.toVersion}</div>
          <h2 class="cv-headline">${c.headline}</h2>
        </div>
        <div class="cv-highlights">
          ${c.highlights.map((line, i) => `
            <div class="cv-highlight-row" data-cv-hi="${i}">
              <span class="cv-check">✓</span>
              <span>${line}</span>
            </div>
          `).join("")}
        </div>
      </div>
    `;
    overlay.querySelectorAll("[data-cv-jump]").forEach((btn) => {
      btn.classList.toggle("cv-active", Number(btn.dataset.cvJump) === chapterIndex);
    });
  };

  const updateProgress = () => {
    const frac = Math.max(0, Math.min(1, elapsedMs / CHAPTER_DURATION_MS));
    segFills.forEach((el, idx) => {
      el.style.width = idx < chapterIndex ? "100%" : idx === chapterIndex ? `${(frac * 100).toFixed(1)}%` : "0%";
    });
    stageEl.querySelectorAll("[data-cv-hi]").forEach((row) => {
      const i = Number(row.dataset.cvHi);
      const lit = frac >= 0.08 + i * 0.16 || !isPlaying || finished;
      row.classList.toggle("cv-lit", lit);
    });
  };

  const close = () => {
    if (destroyed) return;
    destroyed = true;
    bgm.stop();
    window.clearInterval(timerId);
    overlay.classList.add("cv-closing");
    window.setTimeout(() => {
      overlay.remove();
      onClose();
    }, 240);
  };

  overlay.querySelector("#cv-close-btn")?.addEventListener("click", close);
  muteBtn?.addEventListener("click", () => {
    isMuted = !isMuted;
    syncAudio();
  });
  speedBtn?.addEventListener("click", () => {
    speed = speed >= 1.4 ? 1 : 1.5;
    speedBtn.textContent = speed >= 1.4 ? "1.5x" : "1x";
  });
  playBtn?.addEventListener("click", () => {
    if (finished) {
      chapterIndex = 0;
      elapsedMs = 0;
      finished = false;
      isPlaying = true;
      renderChapter();
    } else {
      isPlaying = !isPlaying;
    }
    lastTick = performance.now();
    syncAudio();
    updateProgress();
  });
  overlay.querySelector("#cv-prev-btn")?.addEventListener("click", () => {
    if (chapterIndex > 0) {
      chapterIndex -= 1;
      elapsedMs = 0;
      finished = false;
      renderChapter();
      updateProgress();
      syncAudio();
    }
  });
  overlay.querySelector("#cv-next-btn")?.addEventListener("click", () => {
    if (chapterIndex < safeChapters.length - 1) {
      chapterIndex += 1;
      elapsedMs = 0;
      finished = false;
      renderChapter();
      updateProgress();
      syncAudio();
    }
  });
  overlay.querySelector("#cv-replay-btn")?.addEventListener("click", () => {
    chapterIndex = 0;
    elapsedMs = 0;
    finished = false;
    isPlaying = true;
    lastTick = performance.now();
    renderChapter();
    updateProgress();
    syncAudio();
  });
  overlay.querySelectorAll("[data-cv-jump]").forEach((btn) => {
    btn.addEventListener("click", () => {
      chapterIndex = Number(btn.dataset.cvJump);
      elapsedMs = 0;
      finished = false;
      isPlaying = true;
      lastTick = performance.now();
      renderChapter();
      updateProgress();
      syncAudio();
    });
  });

  renderChapter();
  updateProgress();
  syncAudio();

  const timerId = window.setInterval(() => {
    if (destroyed || !isPlaying || finished) {
      lastTick = performance.now();
      return;
    }
    const now = performance.now();
    const dt = Math.min(200, Math.max(0, now - lastTick));
    lastTick = now;
    elapsedMs += dt * speed;
    if (elapsedMs >= CHAPTER_DURATION_MS) {
      if (chapterIndex < safeChapters.length - 1) {
        chapterIndex += 1;
        elapsedMs = 0;
        renderChapter();
      } else {
        elapsedMs = CHAPTER_DURATION_MS;
        isPlaying = false;
        finished = true;
        syncAudio();
      }
    }
    updateProgress();
  }, 40);

  return { destroy: close };
}
