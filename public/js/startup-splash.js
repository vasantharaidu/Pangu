/**
 * Zero-dependency 6-scene Pangu (பங்கு) Startup Splash Animation for the Web PWA (~22s).
 * Built with pure inline SVG, CSS keyframes, and vanilla ES module code.
 * Does NOT touch Firebase/Firestore, Supabase, auth, theme pack CSS vars, or routing.
 */

import { PANGU_WEB_VERSION } from "./firebase-config.js";

export const SPLASH_STORAGE_KEY = "pangu_splash_shown";
export const SPLASH_VERSION_KEY = "pangu_splash_version";
export const SPLASH_SCENE_DURATIONS_MS = [3500, 3500, 4000, 3500, 4000, 3500];
const AUTO_EXIT_HOLD_MS = 1500;

export function hasSplashBeenShown() {
  try {
    return localStorage.getItem(SPLASH_VERSION_KEY) === PANGU_WEB_VERSION;
  } catch {
    try {
      return sessionStorage.getItem(SPLASH_STORAGE_KEY) === PANGU_WEB_VERSION;
    } catch {
      return false;
    }
  }
}

export function markSplashShown() {
  try {
    localStorage.setItem(SPLASH_VERSION_KEY, PANGU_WEB_VERSION);
  } catch {
    // Ignore restricted storage contexts.
  }
  try {
    sessionStorage.setItem(SPLASH_STORAGE_KEY, PANGU_WEB_VERSION);
  } catch {
    // Ignore restricted storage contexts.
  }
}

function scene1Html() {
  return `
    <div class="ps-scene">
      <div class="ps-glass-card">
        <svg viewBox="0 0 360 190" width="100%" aria-hidden="true">
          <!-- Striped evening kadai awning -->
          ${[0, 1, 2, 3, 4, 5, 6].map((i) => {
            const x = i * (360 / 7);
            const w = 360 / 7;
            const c = i % 2 === 0 ? "#B45309" : "#FFE4B5";
            return `<rect x="${x.toFixed(1)}" y="0" width="${(w + 0.5).toFixed(1)}" height="32" fill="${c}"/>
                    <circle cx="${(x + w / 2).toFixed(1)}" cy="32" r="${(w / 2).toFixed(1)}" fill="${c}"/>`;
          }).join("")}
          <!-- Glowing string lights -->
          <path d="M 0 46 Q 180 78 360 46" fill="none" stroke="rgba(253,230,138,0.65)" stroke-width="2"/>
          ${[30, 90, 150, 210, 270, 330].map((cx, idx) => {
            const cy = 46 + (idx === 0 || idx === 5 ? 9 : idx === 1 || idx === 4 ? 17 : 21);
            return `<circle class="ps-bulb-glow" cx="${cx}" cy="${cy + 5}" r="14" fill="rgba(253,230,138,0.34)"/>
                    <circle cx="${cx}" cy="${cy + 5}" r="4.5" fill="#FFFBEB"/>`;
          }).join("")}
          <!-- Counter -->
          <rect x="34" y="158" width="292" height="18" rx="9" fill="#4E2B19"/>
          <!-- Tumblers + chai fill + rising steam -->
          ${[145, 200, 255].map((cx, idx) => `
            <rect class="ps-chai-fill" x="${cx - 10}" y="${130 + idx * 4}" width="20" height="${28 - idx * 4}" fill="#D97706"/>
            <polygon points="${cx - 13},116 ${cx - 10},158 ${cx + 10},158 ${cx + 13},116" fill="none" stroke="rgba(255,255,255,0.75)" stroke-width="2.5"/>
            <circle class="ps-steam ${idx === 1 ? "ps-steam-2" : idx === 2 ? "ps-steam-3" : ""}" cx="${cx}" cy="108" r="5" fill="rgba(255,255,255,0.45)"/>
          `).join("")}
          <!-- Brass kettle pouring chai -->
          <circle cx="88" cy="84" r="26" fill="#D97706" stroke="#FDE68A" stroke-width="2"/>
          <path d="M 62 72 A 16 18 0 1 0 62 98" fill="none" stroke="#F59E0B" stroke-width="5" stroke-linecap="round"/>
          <line x1="110" y1="82" x2="136" y2="94" stroke="#FDE68A" stroke-width="8" stroke-linecap="round"/>
          <path d="M 136 94 Q 144 108 145 128" fill="none" stroke="#D97706" stroke-width="5" stroke-linecap="round"/>
        </svg>
        <div class="ps-bubbles-row">
          <span class="ps-bubble">"Tea polama?"</span>
          <span class="ps-bubble ps-teal">"Evening 5 PM sharp!"</span>
        </div>
      </div>
      <div class="ps-caption">
        <span class="ps-eyebrow">Scene 1 • Tea Kadai</span>
        <h2 class="ps-title">Every plan starts over chai</h2>
        <p class="ps-subtitle">From evening tea breaks to unforgettable trips</p>
      </div>
    </div>`;
}

function scene2Html() {
  const confetti = [
    ["12%", "18%", "#fbbf24", "-35px", "60px"],
    ["24%", "10%", "#34d399", "-22px", "80px"],
    ["48%", "12%", "#f472b6", "10px", "95px"],
    ["72%", "14%", "#60a5fa", "28px", "75px"],
    ["86%", "22%", "#fb923c", "42px", "65px"],
    ["34%", "24%", "#fde68a", "-48px", "55px"],
    ["66%", "20%", "#34d399", "45px", "58px"]
  ].map(([l, t, bg, dx, dy], i) =>
    `<span class="ps-confetti" style="left:${l};top:${t};background:${bg};--dx:${dx};--dy:${dy};animation-delay:${(i * 0.2).toFixed(1)}s"></span>`
  ).join("");

  const cupSvg = (color) => `
    <svg viewBox="0 0 64 64" width="60" height="60" aria-hidden="true">
      <rect x="10" y="16" width="38" height="36" rx="12" fill="${color}"/>
      <path d="M 48 24 A 8 9 0 1 1 48 42" fill="none" stroke="${color}" stroke-width="5"/>
      <line x1="20" y1="30" x2="26" y2="27" stroke="#1a120d" stroke-width="3" stroke-linecap="round"/>
      <line x1="34" y1="27" x2="40" y2="30" stroke="#1a120d" stroke-width="3" stroke-linecap="round"/>
      <path d="M 22 36 Q 30 44 38 36" fill="none" stroke="#1a120d" stroke-width="3" stroke-linecap="round"/>
    </svg>`;

  return `
    <div class="ps-scene">
      <div class="ps-glass-card ps-confetti-wrap">
        ${confetti}
        <div class="ps-bubbles-row" style="margin-top:0;margin-bottom:8px;">
          <span class="ps-bubble ps-pink">"Next round mine 😄"</span>
          <span class="ps-bubble ps-blue">"Kolli Hills ah?"</span>
        </div>
        <div class="ps-avatars-row">
          <div class="ps-avatar">${cupSvg("#F59E0B")}<span class="ps-avatar-name">Arun</span></div>
          <div class="ps-avatar">${cupSvg("#14B8A6")}<span class="ps-avatar-name">Divya</span><span class="ps-avatar-laugh">HAHA!</span></div>
          <div class="ps-avatar">${cupSvg("#EC4899")}<span class="ps-avatar-name">Karthik</span></div>
        </div>
      </div>
      <div class="ps-caption">
        <span class="ps-eyebrow">Scene 2 • Good Vibes</span>
        <h2 class="ps-title">Jokes, banter &amp; zero awkwardness</h2>
        <p class="ps-subtitle">Keep the laughs flowing — let Pangu track the math</p>
      </div>
    </div>`;
}

function scene3Html() {
  return `
    <div class="ps-scene">
      <div class="ps-glass-card">
        <div class="ps-trip-head">
          <div>
            <div class="ps-eyebrow" style="color:#5eead4;letter-spacing:1.2px;">Upcoming Plan</div>
            <div style="font-size:20px;font-weight:800;color:#fff;">Kolli Hills Road Trip</div>
          </div>
          <span class="ps-trip-pill">70 hairpin bends</span>
        </div>
        <svg viewBox="0 0 360 92" width="100%" aria-hidden="true">
          <path id="ps-route-path" d="M 24 72 C 125 8, 235 84, 334 24" fill="none" stroke="rgba(94,234,212,0.8)" stroke-width="4.5" stroke-linecap="round" class="ps-route-dash"/>
          <circle cx="24" cy="72" r="8" fill="#FBBF24"/>
          <circle cx="334" cy="24" r="10" fill="#34D399"/>
          <circle cx="334" cy="24" r="4" fill="#fff"/>
          <circle r="10" fill="#FBBF24" stroke="#1A120D" stroke-width="3">
            <animateMotion dur="3.4s" repeatCount="indefinite" path="M 24 72 C 125 8, 235 84, 334 24"/>
          </circle>
        </svg>
        <div class="ps-budget-grid">
          <div class="ps-budget-chip"><div class="ps-budget-amt ps-tabular">₹1,200</div><div class="ps-budget-lbl">Fuel</div></div>
          <div class="ps-budget-chip"><div class="ps-budget-amt ps-tabular">₹3,000</div><div class="ps-budget-lbl">Stay</div></div>
          <div class="ps-budget-chip"><div class="ps-budget-amt ps-tabular">₹1,800</div><div class="ps-budget-lbl">Food</div></div>
        </div>
      </div>
      <div class="ps-caption">
        <span class="ps-eyebrow">Scene 3 • Trip Planning</span>
        <h2 class="ps-title">Every rupee mapped clearly</h2>
        <p class="ps-subtitle">Fuel, stay, snacks &amp; tolls in one shared group</p>
      </div>
    </div>`;
}

function scene4Html() {
  return `
    <div class="ps-scene">
      <div class="ps-glass-card">
        <div class="ps-bill-card">
          <div>
            <div class="ps-eyebrow" style="font-size:10px;">Total Group Bill</div>
            <div style="font-size:14px;font-weight:700;color:#fff;">Kolli Hills Weekend</div>
          </div>
          <div class="ps-bill-amt ps-tabular">₹6,060</div>
        </div>
        <div class="ps-coins-row">
          ${["Arun", "Divya", "Karthik"].map((name) => `
            <div class="ps-coin-col">
              <div class="ps-coin ps-tabular">₹2,020<span class="ps-coin-check">✓</span></div>
              <span class="ps-avatar-name">${name}</span>
            </div>
          `).join("")}
        </div>
      </div>
      <div class="ps-caption">
        <span class="ps-eyebrow">Scene 4 • Fair Splits</span>
        <h2 class="ps-title">Exact integer-paise splits</h2>
        <p class="ps-subtitle ps-tabular">₹6,060 split equally → ₹2,020 each, zero drift</p>
      </div>
    </div>`;
}

function scene5Html() {
  return `
    <div class="ps-scene">
      <div class="ps-glass-card" style="text-align:center;">
        <svg viewBox="0 0 360 92" width="100%" aria-hidden="true">
          <path d="M 48 70 Q 180 4 312 70" fill="none" stroke="rgba(20,184,166,0.5)" stroke-width="5" stroke-linecap="round" class="ps-route-dash"/>
          <circle cx="48" cy="70" r="16" fill="#F59E0B"/>
          <circle cx="312" cy="70" r="16" fill="#14B8A6"/>
          <circle r="8.5" fill="#34D399">
            <animateMotion dur="2.2s" repeatCount="indefinite" path="M 48 70 Q 180 4 312 70"/>
          </circle>
        </svg>
        <div class="ps-upi-tag">upi://pay</div>
        <div class="ps-due-display ps-tabular" id="ps-due-label">₹2,020 due</div>
        <span class="ps-wa-badge">WhatsApp reminder sent</span>
      </div>
      <div class="ps-caption">
        <span class="ps-eyebrow">Scene 5 • Instant Settlement</span>
        <h2 class="ps-title">Tap, pay &amp; verify in seconds</h2>
        <p class="ps-subtitle">Zero-friction UPI links with polite nudges</p>
      </div>
    </div>`;
}

function scene6Html() {
  return `
    <div class="ps-scene">
      <div class="ps-logo-ring-wrap">
        <div class="ps-swirl-ring"></div>
        <div class="ps-logo-core">
          <svg viewBox="0 0 80 80" width="70" height="70" aria-hidden="true">
            <defs>
              <linearGradient id="psCupGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="#FDE68A"/>
                <stop offset="100%" stop-color="#F59E0B"/>
              </linearGradient>
            </defs>
            <path d="M 28 20 Q 22 12 30 6" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"/>
            <path d="M 44 20 Q 38 12 46 6" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"/>
            <rect x="12" y="28" width="48" height="38" rx="14" fill="url(#psCupGrad)"/>
            <line x1="36" y1="32" x2="36" y2="62" stroke="#1a120d" stroke-width="3.5" stroke-linecap="round"/>
            <path d="M 60 36 A 8 10 0 1 1 60 56" fill="none" stroke="#FBBF24" stroke-width="4.5"/>
          </svg>
        </div>
      </div>
      <div style="text-align:center;">
        <h2 class="ps-logo-title">Pangu · பங்கு</h2>
        <p class="ps-logo-tagline">Sip. Laugh. Share.</p>
      </div>
      <button type="button" class="ps-get-started-btn" id="ps-get-started-btn">Get Started</button>
    </div>`;
}

const SCENE_RENDERERS = [scene1Html, scene2Html, scene3Html, scene4Html, scene5Html, scene6Html];

/**
 * Mounts the full-screen startup splash overlay into document.body.
 * @param {{ onComplete?: () => void, autoPlay?: boolean, showDebugControls?: boolean }} options
 */
export function mountStartupSplash({ onComplete = () => {}, autoPlay = true, showDebugControls = false } = {}) {
  const existing = document.getElementById("pangu-startup-splash");
  if (existing) existing.remove();

  // Primary experience: full-screen opening app video with audio (falls back to 6-scene SVG on error).
  const videoOverlay = document.createElement("div");
  videoOverlay.id = "pangu-startup-splash";
  videoOverlay.className = "ps-overlay ps-video-overlay";
  videoOverlay.setAttribute("role", "dialog");
  videoOverlay.setAttribute("aria-label", "Pangu Opening Video");

  const videoEl = document.createElement("video");
  videoEl.className = "ps-video-el";
  videoEl.src = "/assets/splash/pangu_opening_video.mp4?v=2";
  videoEl.poster = "/assets/splash/pangu_opening_poster.jpg?v=2";
  videoEl.playsInline = true;
  videoEl.setAttribute("playsinline", "");
  videoEl.preload = "auto";
  videoEl.autoplay = Boolean(autoPlay);
  videoEl.muted = false;

  const scrimTop = document.createElement("div");
  scrimTop.className = "ps-video-scrim-top";
  const scrimBottom = document.createElement("div");
  scrimBottom.className = "ps-video-scrim-bottom";

  const chrome = document.createElement("div");
  chrome.className = "ps-video-chrome";
  chrome.innerHTML = `
    <div class="ps-topbar">
      <span class="ps-brand-pill">Pangu · பங்கு</span>
      <div class="ps-top-actions">
        <button type="button" class="ps-icon-btn" id="ps-video-mute" aria-label="Mute opening video">🔊</button>
        <button type="button" class="ps-skip-btn" id="ps-skip-btn">Skip</button>
      </div>
    </div>
    <div class="ps-bottom" style="display:flex;flex-direction:column;align-items:center;gap:10px;width:100%;">
      <button type="button" class="ps-sound-chip" id="ps-tap-sound" style="display:none;">🔊 Tap for sound</button>
      ${showDebugControls ? `
        <div class="ps-debug-bar" id="ps-debug-bar">
          <button type="button" class="ps-dbg-btn" id="ps-dbg-play" title="Play/Pause">${autoPlay ? "Pause" : "Play"}</button>
          <button type="button" class="ps-dbg-btn" id="ps-dbg-replay" title="Replay">Replay</button>
          <button type="button" class="ps-dbg-btn" id="ps-dbg-done" title="Close">Done</button>
        </div>
      ` : ""}
      <div class="ps-video-progress"><div class="ps-video-progress-fill" id="ps-video-fill"></div></div>
    </div>
  `;

  videoOverlay.append(videoEl, scrimTop, scrimBottom, chrome);
  document.body.appendChild(videoOverlay);

  let videoDestroyed = false;
  const fillEl = chrome.querySelector("#ps-video-fill");
  const muteBtn = chrome.querySelector("#ps-video-mute");
  const tapSoundBtn = chrome.querySelector("#ps-tap-sound");
  const playBtn = chrome.querySelector("#ps-dbg-play");

  const syncMuteUi = () => {
    if (muteBtn) {
      muteBtn.textContent = videoEl.muted ? "🔇" : "🔊";
      muteBtn.setAttribute("aria-label", videoEl.muted ? "Unmute opening video" : "Mute opening video");
    }
    if (tapSoundBtn && !videoEl.muted) {
      tapSoundBtn.style.display = "none";
    }
  };

  const finishVideo = () => {
    if (videoDestroyed) return;
    videoDestroyed = true;
    try { videoEl.pause(); } catch {}
    markSplashShown();
    videoOverlay.classList.add("ps-exiting");
    window.setTimeout(() => {
      videoOverlay.remove();
      onComplete();
    }, 300);
  };

  const fallbackToScenes = () => {
    if (videoDestroyed) return;
    videoDestroyed = true;
    try { videoEl.pause(); } catch {}
    videoOverlay.remove();
    mountSixSceneFallbackSplash({ onComplete, autoPlay, showDebugControls });
  };

  videoEl.addEventListener("timeupdate", () => {
    if (!fillEl || !videoEl.duration) return;
    const pct = Math.max(0, Math.min(100, (videoEl.currentTime / videoEl.duration) * 100));
    fillEl.style.width = `${pct.toFixed(1)}%`;
  });
  videoEl.addEventListener("ended", () => {
    if (fillEl) fillEl.style.width = "100%";
    if (!showDebugControls) finishVideo();
    else if (playBtn) playBtn.textContent = "Play";
  });
  videoEl.addEventListener("error", fallbackToScenes);

  muteBtn?.addEventListener("click", () => {
    videoEl.muted = !videoEl.muted;
    if (!videoEl.muted) videoEl.play().catch(() => {});
    syncMuteUi();
  });
  tapSoundBtn?.addEventListener("click", () => {
    videoEl.muted = false;
    videoEl.play().catch(() => {});
    syncMuteUi();
  });
  chrome.querySelector("#ps-skip-btn")?.addEventListener("click", finishVideo);
  chrome.querySelector("#ps-dbg-done")?.addEventListener("click", finishVideo);
  playBtn?.addEventListener("click", () => {
    if (videoEl.paused) {
      if (videoEl.ended) videoEl.currentTime = 0;
      videoEl.play().catch(() => {});
      playBtn.textContent = "Pause";
    } else {
      videoEl.pause();
      playBtn.textContent = "Play";
    }
  });
  chrome.querySelector("#ps-dbg-replay")?.addEventListener("click", () => {
    videoEl.currentTime = 0;
    videoEl.muted = false;
    syncMuteUi();
    videoEl.play().catch(() => {});
    if (playBtn) playBtn.textContent = "Pause";
  });

  if (autoPlay) {
    // Try playing with audio first; if the browser blocks unmuted autoplay on cold load, play muted with a tap-for-sound pill.
    videoEl.play().then(() => {
      syncMuteUi();
    }).catch(() => {
      videoEl.muted = true;
      syncMuteUi();
      if (tapSoundBtn) tapSoundBtn.style.display = "inline-flex";
      videoEl.play().catch(fallbackToScenes);
    });
  }
}

function mountSixSceneFallbackSplash({ onComplete = () => {}, autoPlay = true, showDebugControls = false } = {}) {
  let sceneIndex = 0;
  let elapsedMs = 0;
  let isPlaying = Boolean(autoPlay);
  let speed = 1;
  let destroyed = false;
  let timerId = null;
  let lastTick = performance.now();

  const overlay = document.createElement("div");
  overlay.id = "pangu-startup-splash";
  overlay.className = "ps-overlay";
  overlay.setAttribute("role", "dialog");
  overlay.setAttribute("aria-label", "Pangu Startup Animation");

  overlay.innerHTML = `
    <span class="ps-orb ps-orb-1" aria-hidden="true"></span>
    <span class="ps-orb ps-orb-2" aria-hidden="true"></span>
    <span class="ps-orb ps-orb-3" aria-hidden="true"></span>
    <div class="ps-topbar">
      <span class="ps-brand-pill">Pangu · பங்கு</span>
      <button type="button" class="ps-skip-btn" id="ps-skip-btn">Skip</button>
    </div>
    <div class="ps-stage" id="ps-stage"></div>
    <div class="ps-bottom">
      ${showDebugControls ? `
        <div class="ps-debug-bar" id="ps-debug-bar">
          <button type="button" class="ps-dbg-btn" id="ps-dbg-play" title="Play/Pause">${isPlaying ? "Pause" : "Play"}</button>
          <button type="button" class="ps-dbg-btn" id="ps-dbg-replay" title="Replay">Replay</button>
          <button type="button" class="ps-dbg-btn ps-speed" id="ps-dbg-speed" title="Speed">1x</button>
          ${[1, 2, 3, 4, 5, 6].map((n) => `<button type="button" class="ps-dbg-btn" data-ps-jump="${n - 1}">${n}</button>`).join("")}
        </div>
      ` : ""}
      <div class="ps-progress">
        ${SPLASH_SCENE_DURATIONS_MS.map(() => `<div class="ps-seg"><div class="ps-seg-fill"></div></div>`).join("")}
      </div>
    </div>
  `;

  document.body.appendChild(overlay);
  const stageEl = overlay.querySelector("#ps-stage");
  const segFills = [...overlay.querySelectorAll(".ps-seg-fill")];

  const finish = () => {
    if (destroyed) return;
    destroyed = true;
    if (timerId) window.clearInterval(timerId);
    markSplashShown();
    overlay.classList.add("ps-exiting");
    window.setTimeout(() => {
      overlay.remove();
      onComplete();
    }, 300);
  };

  const renderScene = () => {
    stageEl.innerHTML = SCENE_RENDERERS[sceneIndex]();
    const startBtn = stageEl.querySelector("#ps-get-started-btn");
    if (startBtn) startBtn.addEventListener("click", finish);
    if (showDebugControls) {
      overlay.querySelectorAll("[data-ps-jump]").forEach((btn) => {
        btn.classList.toggle("ps-active", Number(btn.dataset.psJump) === sceneIndex);
      });
    }
  };

  const updateProgressAndCounters = () => {
    const dur = SPLASH_SCENE_DURATIONS_MS[sceneIndex];
    const frac = Math.max(0, Math.min(1, elapsedMs / dur));
    segFills.forEach((el, idx) => {
      el.style.width = idx < sceneIndex ? "100%" : idx === sceneIndex ? `${(frac * 100).toFixed(1)}%` : "0%";
    });
    if (sceneIndex === 4) {
      const dueEl = stageEl.querySelector("#ps-due-label");
      if (dueEl) {
        const due = frac < 0.16 ? 2020 : frac < 0.72 ? Math.max(0, Math.round((1 - (frac - 0.16) / 0.56) * 2020)) : 0;
        if (due === 0) {
          dueEl.textContent = "✓ ₹0.00 Settled!";
          dueEl.classList.add("ps-settled");
        } else {
          dueEl.textContent = `₹${due.toLocaleString("en-IN")} due`;
          dueEl.classList.remove("ps-settled");
        }
      }
    }
  };

  const jumpToScene = (idx) => {
    sceneIndex = Math.max(0, Math.min(SPLASH_SCENE_DURATIONS_MS.length - 1, idx));
    elapsedMs = 0;
    lastTick = performance.now();
    renderScene();
    updateProgressAndCounters();
  };

  overlay.querySelector("#ps-skip-btn")?.addEventListener("click", finish);

  if (showDebugControls) {
    const playBtn = overlay.querySelector("#ps-dbg-play");
    playBtn?.addEventListener("click", () => {
      isPlaying = !isPlaying;
      lastTick = performance.now();
      playBtn.textContent = isPlaying ? "Pause" : "Play";
    });
    overlay.querySelector("#ps-dbg-replay")?.addEventListener("click", () => {
      isPlaying = true;
      if (playBtn) playBtn.textContent = "Pause";
      jumpToScene(0);
    });
    const speedBtn = overlay.querySelector("#ps-dbg-speed");
    speedBtn?.addEventListener("click", () => {
      speed = speed >= 1.4 ? 1 : 1.5;
      speedBtn.textContent = speed >= 1.4 ? "1.5x" : "1x";
    });
    overlay.querySelectorAll("[data-ps-jump]").forEach((btn) => {
      btn.addEventListener("click", () => jumpToScene(Number(btn.dataset.psJump)));
    });
  }

  renderScene();
  updateProgressAndCounters();

  timerId = window.setInterval(() => {
    if (destroyed || !isPlaying) {
      lastTick = performance.now();
      return;
    }
    const now = performance.now();
    const dt = Math.min(200, Math.max(0, now - lastTick));
    lastTick = now;
    elapsedMs += dt * speed;
    const total = SPLASH_SCENE_DURATIONS_MS[sceneIndex] + (sceneIndex === SPLASH_SCENE_DURATIONS_MS.length - 1 ? AUTO_EXIT_HOLD_MS : 0);
    if (elapsedMs >= total) {
      if (sceneIndex < SPLASH_SCENE_DURATIONS_MS.length - 1) {
        sceneIndex += 1;
        elapsedMs = 0;
        renderScene();
      } else {
        finish();
        return;
      }
    }
    updateProgressAndCounters();
  }, 40);

  return {
    destroy: () => {
      destroyed = true;
      if (timerId) window.clearInterval(timerId);
      overlay.remove();
    },
    play: () => { isPlaying = true; lastTick = performance.now(); },
    pause: () => { isPlaying = false; },
    jumpToScene
  };
}
