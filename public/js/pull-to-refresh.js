// Lightweight zero-dependency touch pull-to-refresh for Pangu Web PWA.

const THRESHOLD_PX = 68;
const MAX_PULL_PX = 108;
const MIN_REFRESH_MS = 400;

function hasScrolledAncestor(target) {
  let node = target instanceof Element ? target : null;
  while (node && node !== document.body && node !== document.documentElement) {
    const style = window.getComputedStyle(node);
    const overflowY = style.overflowY;
    if ((overflowY === "auto" || overflowY === "scroll") && node.scrollTop > 0) {
      return true;
    }
    node = node.parentElement;
  }
  return false;
}

function isInteractiveInput(target) {
  if (!(target instanceof Element)) return false;
  return Boolean(target.closest("input, textarea, select, canvas, [contenteditable='true']"));
}

function isOverlayVisible() {
  return Boolean(
    document.querySelector(".modal-backdrop, .pangu-crop-backdrop, .pangu-splash-overlay, .ps-overlay, .cv-overlay")
  );
}

function isAtTop() {
  return (window.scrollY || document.documentElement.scrollTop || document.body.scrollTop || 0) <= 0;
}

function createIndicator() {
  const existing = document.getElementById("pangu-ptr-indicator");
  if (existing) return existing;

  const el = document.createElement("div");
  el.id = "pangu-ptr-indicator";
  el.className = "pangu-ptr-indicator";
  el.setAttribute("role", "status");
  el.setAttribute("aria-live", "polite");

  const badge = document.createElement("span");
  badge.className = "pangu-ptr-badge";

  const svgNs = "http://www.w3.org/2000/svg";
  const arrow = document.createElementNS(svgNs, "svg");
  arrow.setAttribute("viewBox", "0 0 24 24");
  arrow.setAttribute("fill", "none");
  arrow.setAttribute("stroke", "currentColor");
  arrow.setAttribute("stroke-width", "2.6");
  arrow.setAttribute("stroke-linecap", "round");
  arrow.setAttribute("stroke-linejoin", "round");
  arrow.classList.add("pangu-ptr-arrow");

  const line = document.createElementNS(svgNs, "path");
  line.setAttribute("d", "M12 5v14");
  const head = document.createElementNS(svgNs, "path");
  head.setAttribute("d", "M19 12l-7 7-7-7");
  arrow.appendChild(line);
  arrow.appendChild(head);

  const spinner = document.createElement("span");
  spinner.className = "pangu-ptr-spinner";

  badge.appendChild(arrow);
  badge.appendChild(spinner);

  const label = document.createElement("span");
  label.className = "pangu-ptr-label";
  label.textContent = "Pull to refresh";

  el.appendChild(badge);
  el.appendChild(label);
  document.body.appendChild(el);
  return el;
}

export function initPullToRefresh({ onRefresh, isBlocked = () => false } = {}) {
  if (typeof onRefresh !== "function") return () => {};
  const indicator = createIndicator();
  const label = indicator.querySelector(".pangu-ptr-label");

  let tracking = false;
  let pulling = false;
  let refreshing = false;
  let startX = 0;
  let startY = 0;
  let currentPull = 0;

  const setOffset = (px, opacity, scale = 1, settling = false) => {
    indicator.classList.toggle("is-settling", settling);
    indicator.style.transform = `translate(-50%, ${px}px) scale(${scale})`;
    indicator.style.opacity = String(opacity);
  };

  const resetVisual = () => {
    indicator.classList.remove("is-ready", "is-refreshing");
    if (label) label.textContent = "Pull to refresh";
    setOffset(-72, 0, 0.92, true);
  };

  const handleTouchStart = (ev) => {
    if (refreshing || ev.touches.length !== 1) return;
    if (!isAtTop() || isOverlayVisible() || isBlocked()) return;
    if (isInteractiveInput(ev.target) || hasScrolledAncestor(ev.target)) return;
    const t = ev.touches[0];
    startX = t.clientX;
    startY = t.clientY;
    currentPull = 0;
    tracking = true;
    pulling = false;
  };

  const handleTouchMove = (ev) => {
    if (!tracking || refreshing || ev.touches.length !== 1) return;
    if (!isAtTop() || isOverlayVisible() || isBlocked()) {
      tracking = false;
      if (pulling) {
        pulling = false;
        resetVisual();
      }
      return;
    }

    const t = ev.touches[0];
    const dy = t.clientY - startY;
    const dx = t.clientX - startX;

    if (dy <= 0) {
      if (pulling) {
        pulling = false;
        currentPull = 0;
        resetVisual();
      }
      return;
    }

    if (!pulling) {
      if (dy < 10) return;
      if (Math.abs(dx) * 1.15 > dy) {
        tracking = false;
        return;
      }
      pulling = true;
    }

    if (ev.cancelable) ev.preventDefault();
    currentPull = Math.min(MAX_PULL_PX, dy * 0.56);
    const progress = Math.min(1, currentPull / THRESHOLD_PX);
    const ready = currentPull >= THRESHOLD_PX;

    indicator.classList.toggle("is-ready", ready);
    if (label) label.textContent = ready ? "Release to refresh" : "Pull to refresh";
    setOffset(-52 + currentPull * 0.62, Math.min(1, progress * 1.15), 0.92 + progress * 0.08, false);
  };

  const finishTouch = async () => {
    if (!tracking && !pulling) return;
    const shouldRefresh = pulling && currentPull >= THRESHOLD_PX && !refreshing;
    tracking = false;
    pulling = false;
    currentPull = 0;

    if (!shouldRefresh) {
      resetVisual();
      return;
    }

    refreshing = true;
    indicator.classList.remove("is-ready");
    indicator.classList.add("is-refreshing");
    if (label) label.textContent = "Refreshing…";
    setOffset(8, 1, 1, true);

    const startedAt = Date.now();
    try {
      await onRefresh();
    } finally {
      const elapsed = Date.now() - startedAt;
      if (elapsed < MIN_REFRESH_MS) {
        await new Promise((r) => setTimeout(r, MIN_REFRESH_MS - elapsed));
      }
      refreshing = false;
      resetVisual();
    }
  };

  window.addEventListener("touchstart", handleTouchStart, { passive: true });
  window.addEventListener("touchmove", handleTouchMove, { passive: false });
  window.addEventListener("touchend", finishTouch, { passive: true });
  window.addEventListener("touchcancel", finishTouch, { passive: true });

  return () => {
    window.removeEventListener("touchstart", handleTouchStart);
    window.removeEventListener("touchmove", handleTouchMove);
    window.removeEventListener("touchend", finishTouch);
    window.removeEventListener("touchcancel", finishTouch);
    indicator.remove();
  };
}
