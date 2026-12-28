/**
 * Interactive zero-dependency HTML5 Canvas image cropper for Pangu Web PWA.
 * Supports pointer drag-to-pan, two-finger pinch zoom, wheel zoom, range slider,
 * 90° rotation, and reset. Outputs a compressed JPEG data URL (<= 112px, <= 18,000 chars).
 */

function loadImageFromFile(file) {
  return new Promise((resolve, reject) => {
    const type = String(file?.type || "").toLowerCase();
    const looksLikeImage = type.startsWith("image/") || /\.(jpe?g|png|webp|gif|heic|heif|bmp)$/i.test(file?.name || "");
    if (!file || !looksLikeImage) {
      reject(new Error("Please pick a valid image file."));
      return;
    }
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Could not read selected image."));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("Unsupported image format."));
      img.onload = () => resolve(img);
      img.src = String(reader.result || "");
    };
    reader.readAsDataURL(file);
  });
}

function clampTransform(img, zoom, offXFrac, offYFrac, rotDeg) {
  const srcW = Math.max(1, img.naturalWidth || img.width);
  const srcH = Math.max(1, img.naturalHeight || img.height);
  const rot = ((rotDeg % 360) + 360) % 360;
  const swapped = (rot % 180) !== 0;
  const effW = swapped ? srcH : srcW;
  const effH = swapped ? srcW : srcH;
  const clampedZoom = Math.min(4, Math.max(1, zoom));
  const scale = (1 / Math.min(effW, effH)) * clampedZoom;
  const maxX = Math.max(0, (effW * scale - 1) / 2);
  const maxY = Math.max(0, (effH * scale - 1) / 2);
  return {
    zoom: clampedZoom,
    rotDeg: rot,
    offXFrac: Math.min(maxX, Math.max(-maxX, offXFrac)),
    offYFrac: Math.min(maxY, Math.max(-maxY, offYFrac))
  };
}

function drawTransformedImage(ctx, img, sizePx, zoom, offXFrac, offYFrac, rotDeg, bgColor = "#ffffff") {
  const srcW = Math.max(1, img.naturalWidth || img.width);
  const srcH = Math.max(1, img.naturalHeight || img.height);
  const swapped = (rotDeg % 180) !== 0;
  const effW = swapped ? srcH : srcW;
  const effH = swapped ? srcW : srcH;
  const scale = (sizePx / Math.min(effW, effH)) * zoom;
  const panX = offXFrac * sizePx;
  const panY = offYFrac * sizePx;

  ctx.save();
  ctx.fillStyle = bgColor;
  ctx.fillRect(0, 0, sizePx, sizePx);
  ctx.translate(sizePx / 2 + panX, sizePx / 2 + panY);
  ctx.rotate((rotDeg * Math.PI) / 180);
  ctx.scale(scale, scale);
  ctx.translate(-srcW / 2, -srcH / 2);
  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(img, 0, 0, srcW, srcH);
  ctx.restore();
}

function exportCroppedDataUrl(img, zoom, offXFrac, offYFrac, rotDeg, maxSize = 112, maxChars = 18000) {
  const sizes = [maxSize, 88];
  const qualities = [0.68, 0.56, 0.44, 0.34, 0.25];
  for (const dim of sizes) {
    const canvas = document.createElement("canvas");
    canvas.width = dim;
    canvas.height = dim;
    const ctx = canvas.getContext("2d");
    drawTransformedImage(ctx, img, dim, zoom, offXFrac, offYFrac, rotDeg, "#ffffff");
    for (const q of qualities) {
      const out = canvas.toDataURL("image/jpeg", q);
      if (out.length <= maxChars) return out;
    }
  }
  throw new Error("Image is too large after compression. Try another photo.");
}

export async function openImageCropModal(file, { title = "Crop Photo", shape = "circle" } = {}) {
  const img = await loadImageFromFile(file);

  return new Promise((resolve) => {
    let state = { zoom: 1, offXFrac: 0, offYFrac: 0, rotDeg: 0 };
    const isCircle = shape !== "rounded";

    const backdrop = document.createElement("div");
    backdrop.className = "pangu-crop-backdrop";
    backdrop.setAttribute("role", "dialog");
    backdrop.setAttribute("aria-modal", "true");
    backdrop.setAttribute("aria-label", title);

    const card = document.createElement("div");
    card.className = "pangu-crop-card";

    const header = document.createElement("div");
    header.className = "pangu-crop-header";
    const titleWrap = document.createElement("div");
    const h3 = document.createElement("h3");
    h3.textContent = title;
    const sub = document.createElement("p");
    sub.className = "pangu-crop-sub";
    sub.textContent = "Drag, pinch, or slide to frame your photo";
    titleWrap.append(h3, sub);

    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.className = "icon-btn";
    closeBtn.setAttribute("aria-label", "Close cropper");
    closeBtn.textContent = "✕";
    header.append(titleWrap, closeBtn);

    const stage = document.createElement("div");
    stage.className = "pangu-crop-stage";
    const canvas = document.createElement("canvas");
    canvas.className = "pangu-crop-canvas";
    stage.appendChild(canvas);

    const zoomRow = document.createElement("div");
    zoomRow.className = "pangu-crop-zoom-row";
    const zoomIcon = document.createElement("span");
    zoomIcon.textContent = "🔍";
    zoomIcon.setAttribute("aria-hidden", "true");
    const zoomSlider = document.createElement("input");
    zoomSlider.type = "range";
    zoomSlider.min = "1";
    zoomSlider.max = "4";
    zoomSlider.step = "0.02";
    zoomSlider.value = "1";
    zoomSlider.setAttribute("aria-label", "Zoom level");
    const zoomLabel = document.createElement("span");
    zoomLabel.className = "pangu-crop-zoom-label";
    zoomLabel.textContent = "1.0×";
    zoomRow.append(zoomIcon, zoomSlider, zoomLabel);

    const tools = document.createElement("div");
    tools.className = "pangu-crop-tools";
    const rotateBtn = document.createElement("button");
    rotateBtn.type = "button";
    rotateBtn.className = "btn btn-outline btn-sm";
    rotateBtn.textContent = "↻ Rotate 90°";
    const resetBtn = document.createElement("button");
    resetBtn.type = "button";
    resetBtn.className = "btn btn-ghost btn-sm";
    resetBtn.textContent = "Reset";
    tools.append(rotateBtn, resetBtn);

    const actions = document.createElement("div");
    actions.className = "pangu-crop-actions";
    const cancelBtn = document.createElement("button");
    cancelBtn.type = "button";
    cancelBtn.className = "btn btn-outline";
    cancelBtn.textContent = "Cancel";
    const saveBtn = document.createElement("button");
    saveBtn.type = "button";
    saveBtn.className = "btn btn-primary";
    saveBtn.textContent = "Use Photo";
    actions.append(cancelBtn, saveBtn);

    card.append(header, stage, zoomRow, tools, actions);
    backdrop.appendChild(card);
    document.body.appendChild(backdrop);

    const ctx = canvas.getContext("2d");

    function renderPreview() {
      const rect = stage.getBoundingClientRect();
      const cssSize = Math.max(200, Math.round(rect.width || 320));
      const dpr = Math.min(2, window.devicePixelRatio || 1);
      const pxSize = Math.round(cssSize * dpr);
      if (canvas.width !== pxSize || canvas.height !== pxSize) {
        canvas.width = pxSize;
        canvas.height = pxSize;
      }
      drawTransformedImage(ctx, img, pxSize, state.zoom, state.offXFrac, state.offYFrac, state.rotDeg, "#0f172a");

      // Translucent exterior mask with circular or rounded-square cutout
      const inset = pxSize * 0.05;
      const side = pxSize - inset * 2;
      const radius = isCircle ? side / 2 : side * 0.22;

      ctx.save();
      ctx.beginPath();
      ctx.rect(0, 0, pxSize, pxSize);
      if (isCircle) {
        ctx.arc(pxSize / 2, pxSize / 2, radius, 0, Math.PI * 2, true);
      } else {
        ctx.roundRect(inset, inset, side, side, radius);
      }
      ctx.fillStyle = "rgba(0, 0, 0, 0.56)";
      ctx.fill("evenodd");

      // Crisp border
      ctx.beginPath();
      if (isCircle) {
        ctx.arc(pxSize / 2, pxSize / 2, radius, 0, Math.PI * 2);
      } else {
        ctx.roundRect(inset, inset, side, side, radius);
      }
      ctx.strokeStyle = "rgba(255, 255, 255, 0.92)";
      ctx.lineWidth = Math.max(2, 2 * dpr);
      ctx.stroke();

      // Subtle rule-of-thirds guides
      ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
      ctx.lineWidth = Math.max(1, dpr);
      const third = side / 3;
      ctx.beginPath();
      ctx.moveTo(inset + third, inset + side * 0.08);
      ctx.lineTo(inset + third, inset + side * 0.92);
      ctx.moveTo(inset + third * 2, inset + side * 0.08);
      ctx.lineTo(inset + third * 2, inset + side * 0.92);
      ctx.moveTo(inset + side * 0.08, inset + third);
      ctx.lineTo(inset + side * 0.92, inset + third);
      ctx.moveTo(inset + side * 0.08, inset + third * 2);
      ctx.lineTo(inset + side * 0.92, inset + third * 2);
      ctx.stroke();
      ctx.restore();

      zoomSlider.value = String(state.zoom);
      zoomLabel.textContent = `${state.zoom.toFixed(1)}×`;
      resetBtn.disabled = state.zoom === 1 && state.offXFrac === 0 && state.offYFrac === 0 && state.rotDeg === 0;
    }

    function updateState(zoom, offXFrac, offYFrac, rotDeg) {
      state = clampTransform(img, zoom, offXFrac, offYFrac, rotDeg);
      renderPreview();
    }

    // Pointer drag & pinch handling
    const pointers = new Map();
    let lastPinchDist = null;

    function pointerDist() {
      const vals = Array.from(pointers.values());
      if (vals.length < 2) return null;
      return Math.hypot(vals[0].x - vals[1].x, vals[0].y - vals[1].y);
    }

    stage.addEventListener("pointerdown", (ev) => {
      stage.setPointerCapture(ev.pointerId);
      pointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
      if (pointers.size === 2) lastPinchDist = pointerDist();
    });

    stage.addEventListener("pointermove", (ev) => {
      const prev = pointers.get(ev.pointerId);
      if (!prev) return;
      const dx = ev.clientX - prev.x;
      const dy = ev.clientY - prev.y;
      pointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
      const stageSize = Math.max(1, stage.getBoundingClientRect().width);
      if (pointers.size === 1) {
        updateState(state.zoom, state.offXFrac + dx / stageSize, state.offYFrac + dy / stageSize, state.rotDeg);
      } else if (pointers.size === 2) {
        const dist = pointerDist();
        if (dist && lastPinchDist && lastPinchDist > 8) {
          const factor = dist / lastPinchDist;
          updateState(state.zoom * factor, state.offXFrac, state.offYFrac, state.rotDeg);
        }
        lastPinchDist = dist;
      }
    });

    const endPointer = (ev) => {
      pointers.delete(ev.pointerId);
      if (pointers.size < 2) lastPinchDist = null;
    };
    stage.addEventListener("pointerup", endPointer);
    stage.addEventListener("pointercancel", endPointer);

    stage.addEventListener("wheel", (ev) => {
      ev.preventDefault();
      const delta = ev.deltaY < 0 ? 0.14 : -0.14;
      updateState(state.zoom + delta, state.offXFrac, state.offYFrac, state.rotDeg);
    }, { passive: false });

    zoomSlider.addEventListener("input", () => {
      updateState(Number(zoomSlider.value), state.offXFrac, state.offYFrac, state.rotDeg);
    });
    rotateBtn.addEventListener("click", () => {
      updateState(state.zoom, state.offXFrac, state.offYFrac, state.rotDeg + 90);
    });
    resetBtn.addEventListener("click", () => {
      updateState(1, 0, 0, 0);
    });

    const cleanup = (result) => {
      document.removeEventListener("keydown", onKeyDown);
      backdrop.remove();
      resolve(result);
    };

    const onKeyDown = (ev) => {
      if (ev.key === "Escape") cleanup(null);
    };
    document.addEventListener("keydown", onKeyDown);

    closeBtn.addEventListener("click", () => cleanup(null));
    cancelBtn.addEventListener("click", () => cleanup(null));
    backdrop.addEventListener("click", (ev) => {
      if (ev.target === backdrop) cleanup(null);
    });

    saveBtn.addEventListener("click", () => {
      try {
        const dataUrl = exportCroppedDataUrl(img, state.zoom, state.offXFrac, state.offYFrac, state.rotDeg);
        cleanup(dataUrl);
      } catch (err) {
        alert(err?.message || "Could not crop image.");
      }
    });

    requestAnimationFrame(renderPreview);
  });
}
