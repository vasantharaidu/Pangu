import { formatInr, formatUpiDecimal } from "./accounting.js";

/**
 * XSS-safe DOM helper: never injects raw HTML; sets textContent and safe attributes only.
 */
export function h(tag, attrs = null, ...children) {
  const el = document.createElement(tag);
  if (attrs && typeof attrs === "object") {
    for (const [key, value] of Object.entries(attrs)) {
      if (value === null || value === undefined || value === false) continue;
      if (key === "className") {
        el.className = String(value);
      } else if (key === "text") {
        el.textContent = String(value);
      } else if (key === "dataset" && typeof value === "object") {
        for (const [dk, dv] of Object.entries(value)) {
          el.dataset[dk] = String(dv);
        }
      } else if (key === "style" && typeof value === "object") {
        Object.assign(el.style, value);
      } else if (key.startsWith("on") && typeof value === "function") {
        el.addEventListener(key.slice(2).toLowerCase(), value);
      } else if (value === true) {
        el.setAttribute(key, "");
      } else {
        el.setAttribute(key, String(value));
      }
    }
  }
  const append = (child) => {
    if (child === null || child === undefined || child === false) return;
    if (Array.isArray(child)) {
      child.forEach(append);
    } else if (child instanceof Node) {
      el.appendChild(child);
    } else {
      el.appendChild(document.createTextNode(String(child)));
    }
  };
  children.forEach(append);
  return el;
}

export function clear(node) {
  while (node.firstChild) node.removeChild(node.firstChild);
}

export function showToast(message, type = "info", durationMs = 3400) {
  const root = document.getElementById("toast-root");
  if (!root) return;
  const toast = h("div", { className: `toast toast-${type}`, role: "status" }, message);
  root.appendChild(toast);
  requestAnimationFrame(() => toast.classList.add("show"));
  window.setTimeout(() => {
    toast.classList.remove("show");
    window.setTimeout(() => toast.remove(), 260);
  }, durationMs);
}

export function openModal({ title, subtitle = "", content, onClose = null, wide = false }) {
  const root = document.getElementById("modal-root");
  if (!root) return () => {};
  const close = () => {
    overlay.remove();
    if (onClose) onClose();
  };
  const closeBtn = h("button", {
    type: "button",
    className: "icon-btn modal-close",
    "aria-label": "Close dialog",
    onClick: close
  }, "✕");

  const header = h("div", { className: "modal-header" },
    h("div", { className: "modal-title-group" },
      h("h2", { className: "modal-title" }, title),
      subtitle ? h("p", { className: "modal-subtitle" }, subtitle) : null
    ),
    closeBtn
  );

  const sheet = h("div", { className: `modal-sheet${wide ? " modal-wide" : ""}` },
    header,
    h("div", { className: "modal-body" }, content)
  );

  const overlay = h("div", {
    className: "modal-overlay",
    onClick: (ev) => { if (ev.target === overlay) close(); }
  }, sheet);

  root.appendChild(overlay);
  return close;
}

export async function copyToClipboard(text) {
  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch { /* fallback below */ }
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.style.position = "fixed";
  ta.style.opacity = "0";
  document.body.appendChild(ta);
  ta.focus();
  ta.select();
  const ok = document.execCommand("copy");
  ta.remove();
  return ok;
}

export function normalizeIndianPhone(raw) {
  const digits = String(raw || "").replace(/\D+/g, "");
  if (digits.length === 10) return `91${digits}`;
  if (digits.length === 12 && digits.startsWith("91")) return digits;
  return digits;
}

export function normalizeEmail(raw) {
  return String(raw || "").trim().toLowerCase();
}

export function isMissingOrPlaceholderEmail(raw) {
  const clean = normalizeEmail(raw);
  return !clean || clean === "member@pangu.app";
}

export function isValidGroupId(id) {
  return /^[A-Za-z0-9_-]{1,128}$/.test(String(id || ""));
}

/**
 * Matches Android PanguDeepLink.parseJoinInput(): accepts full WhatsApp message text,
 * https://.../join?groupId=..., pangu://join?groupId=..., or a raw group ID.
 */
export function parseJoinInput(rawInput) {
  const text = String(rawInput || "").trim();
  if (!text) return null;

  const urlMatch = text.match(/(https?:\/\/[^\s]+|pangu:\/\/[^\s]+)/i);
  if (urlMatch) {
    try {
      const normalized = urlMatch[1].replace(/[),.;]+$/, "");
      const url = new URL(normalized);
      const gid = url.searchParams.get("groupId");
      if (gid && isValidGroupId(gid)) {
        return {
          groupId: gid,
          inviteToken: url.searchParams.get("inviteToken") || null
        };
      }
      const pathMatch = url.pathname.match(/^\/join\/([A-Za-z0-9_-]{1,128})\/?$/);
      if (pathMatch) {
        return { groupId: pathMatch[1], inviteToken: url.searchParams.get("inviteToken") || null };
      }
    } catch { /* fall through */ }
  }

  if (isValidGroupId(text)) {
    return { groupId: text, inviteToken: null };
  }
  return null;
}

export function buildGroupInviteUrl(groupId) {
  const origin = window.location.origin;
  return `${origin}/join?groupId=${encodeURIComponent(groupId)}`;
}

export function buildGroupInviteMessage(groupName, inviteUrl, groupId) {
  return [
    `Join my Pangu (பங்கு) group "${groupName}"!`,
    "",
    `Tap this link to join:`,
    inviteUrl,
    "",
    `Or open Pangu → Groups → Join and paste Group ID: ${groupId}`
  ].join("\n");
}

export function buildAppShareMessage(webUrl, releaseUrl) {
  return [
    "Try Pangu (பங்கு) — free shared expense tracker & group ledger with exact INR paise accounting, UPI settlements, Excel/PDF reports, and real-time sync.",
    "",
    "iPhone & Web (Add to Home Screen):",
    webUrl,
    "",
    "Android APK (free, with in-app updates):",
    releaseUrl
  ].join("\n");
}

export async function shareAppText({ title, text }) {
  if (navigator.share) {
    try {
      await navigator.share({ title, text });
      return "shared";
    } catch (err) {
      if (err?.name === "AbortError") return "cancelled";
    }
  }
  const ok = await copyToClipboard(text);
  return ok ? "copied" : "failed";
}

export function buildWhatsAppUrl(phone, text) {
  const normalizedPhone = normalizeIndianPhone(phone);
  const encoded = encodeURIComponent(text);
  return normalizedPhone
    ? `https://wa.me/${normalizedPhone}?text=${encoded}`
    : `https://wa.me/?text=${encoded}`;
}

function normalizeBulkPhoneDigits(raw) {
  const digits = String(raw || "").replace(/\D+/g, "");
  if (digits.length === 10) return `91${digits}`;
  if (digits.length === 11 && digits.startsWith("0")) return `91${digits.slice(1)}`;
  if (digits.length === 12 && digits.startsWith("91")) return digits;
  if (digits.length === 13 && digits.startsWith("091")) return digits.slice(1);
  if (digits.length >= 10 && digits.length <= 13) return digits;
  return null;
}

function formatBulkPhoneDisplay(normalizedDigits) {
  if (normalizedDigits.length === 12 && normalizedDigits.startsWith("91")) {
    const ten = normalizedDigits.slice(2);
    return `+91 ${ten.slice(0, 5)} ${ten.slice(5)}`;
  }
  return `+${normalizedDigits}`;
}

export function parsePhoneMembersInput(rawText, existingPhones = [], maxAdd = 49) {
  const seen = new Set(existingPhones.map((p) => normalizeBulkPhoneDigits(p)).filter(Boolean));
  const members = [];
  let duplicatesSkipped = 0;
  let invalidCount = 0;

  const phoneRegex = /(\+?\d[\d\s\-()]{8,17}\d)/g;
  const lines = String(rawText || "").split(/[\r\n;]+/);
  const chunks = [];
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed) continue;
    const matches = trimmed.match(phoneRegex) || [];
    if (matches.length > 1) {
      trimmed.split(",").map((s) => s.trim()).filter(Boolean).forEach((s) => chunks.push(s));
    } else {
      chunks.push(trimmed);
    }
  }

  for (const entry of chunks) {
    if (members.length >= maxAdd) break;
    const match = entry.match(/(\+?\d[\d\s\-()]{8,17}\d)/);
    if (!match) {
      invalidCount++;
      continue;
    }
    const normalized = normalizeBulkPhoneDigits(match[0]);
    if (!normalized) {
      invalidCount++;
      continue;
    }
    if (seen.has(normalized)) {
      duplicatesSkipped++;
      continue;
    }
    seen.add(normalized);
    const cleanedName = entry
      .replace(match[0], "")
      .trim()
      .replace(/^[\-:,\u2013\u2014|•\s]+|[\-:,\u2013\u2014|•\s]+$/g, "")
      .trim();
    members.push({
      name: (cleanedName || `Member • ${normalized.slice(-4)}`).slice(0, 60),
      phone: formatBulkPhoneDisplay(normalized),
      email: "",
      upiId: "",
      normalizedDigits: normalized
    });
  }
  return { members, duplicatesSkipped, invalidCount };
}

export function buildGroupSmsMessage({
  groupName,
  cycleLabel,
  summaryLines = [],
  totalSpendLabel = "",
  template = "SUMMARY"
}) {
  const lines = [];
  const spendLine = totalSpendLabel ? `Total Spend: ${totalSpendLabel}` : "";
  if (template === "REMINDER") {
    lines.push(`Vanakkam machis! Friendly settlement reminder for ${groupName} (${cycleLabel}):`);
    if (spendLine) lines.push(spendLine);
    lines.push("");
    if (summaryLines.length > 0) {
      summaryLines.slice(0, 8).forEach((line) => lines.push(`• ${line}`));
      lines.push("", "Please settle when free and confirm in Pangu.");
    } else {
      lines.push("Everyone is settled up right now — nandri!");
    }
  } else if (template === "QUICK_UPDATE") {
    lines.push(`Hi team — quick update on ${groupName} (${cycleLabel}) in Pangu (பங்கு).`);
    if (spendLine) lines.push(spendLine);
    lines.push("Check the latest expenses & splits here.");
  } else {
    lines.push(`Vanakkam team! Pangu (பங்கு) — ${groupName} (${cycleLabel})`);
    if (spendLine) lines.push(spendLine);
    lines.push("");
    if (summaryLines.length > 0) {
      summaryLines.slice(0, 8).forEach((line) => lines.push(`• ${line}`));
    } else {
      lines.push("All settled (₹0.00) — super team!");
    }
  }
  lines.push("", "Open on Android, iOS & Web: https://ourpangu.web.app");
  return lines.join("\n");
}

export function buildGroupSmsUrl(phones, messageText) {
  const recipients = [...new Set(
    (phones || []).map((p) => normalizeBulkPhoneDigits(p)).filter(Boolean)
  )].map((d) => `+${d}`);
  if (recipients.length === 0) return "";
  const isIos = typeof navigator !== "undefined" && /iPad|iPhone|iPod/i.test(navigator.userAgent || "");
  const sep = isIos ? "," : ";";
  const bodyParam = isIos ? `&body=${encodeURIComponent(messageText)}` : `?body=${encodeURIComponent(messageText)}`;
  return `sms:${recipients.join(sep)}${bodyParam}`;
}

export function buildUpiPayUrl({ upiId, payeeName, amountPaise, note }) {
  const params = new URLSearchParams({
    pa: String(upiId || "").trim(),
    pn: String(payeeName || "Pangu Member").trim().slice(0, 40),
    am: formatUpiDecimal(amountPaise),
    cu: "INR",
    tn: String(note || "Pangu settlement").trim().slice(0, 50)
  });
  return `upi://pay?${params.toString()}`;
}

export function buildMemberStatementText({ group, member, breakdown, cycleLabel }) {
  const lines = [
    `Pangu (பங்கு) Member Statement — ${group.name}`,
    `Cycle: ${cycleLabel}`,
    `Member: ${member.name} (ID: ${member.memberId})`,
    member.email ? `Email: ${member.email}` : null,
    member.phone ? `Phone: ${member.phone}` : null,
    member.upiId ? `UPI ID: ${member.upiId}` : null,
    "",
    `Opening Balance: ${formatInr(breakdown.openingPaise, true)}`,
    `Paid in Month: ${formatInr(breakdown.paidInMonthPaise)}`,
    `Share in Month: ${formatInr(breakdown.shareInMonthPaise)}`,
    `Settlements Paid: ${formatInr(breakdown.settlementsPaidPaise)}`,
    `Settlements Received: ${formatInr(breakdown.settlementsReceivedPaise)}`,
    `Adjustments: ${formatInr(breakdown.adjustmentsPaise, true)}`,
    `Closing Balance: ${formatInr(breakdown.closingPaise, true)}`,
    "",
    breakdown.closingPaise > 0
      ? "Status: To receive"
      : breakdown.closingPaise < 0
        ? "Status: To pay"
        : "Status: Settled (₹0.00)"
  ].filter((x) => x !== null);
  return lines.join("\n");
}

export function downloadCsv(filename, rows) {
  const escape = (cell) => {
    const str = String(cell ?? "");
    const safe = /^[=+\-@\t\r]/.test(str) ? `'${str}` : str;
    return `"${safe.replace(/"/g, '""')}"`;
  };
  const csv = rows.map((row) => row.map(escape).join(",")).join("\r\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export function formatTimestamp(ts) {
  if (!ts) return "Just now";
  const date = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts);
  if (Number.isNaN(date.getTime())) return "Just now";
  return date.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    hour: "2-digit",
    minute: "2-digit"
  });
}

export function isIosSafari() {
  const ua = navigator.userAgent || "";
  const isIos = /iPad|iPhone|iPod/.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS/.test(ua);
  return isIos && isSafari;
}

export function isStandalonePwa() {
  return window.matchMedia?.("(display-mode: standalone)").matches || window.navigator.standalone === true;
}

export function initials(name) {
  return String(name || "?")
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || "")
    .join("") || "?";
}

const EMAIL_AVATAR_PAIRS = [
  ["#0A66FF", "#06B6D4"],
  ["#059669", "#10B981"],
  ["#7C3AED", "#EC4899"],
  ["#D97706", "#F59E0B"],
  ["#DC2626", "#F97316"],
  ["#0F766E", "#38BDF8"],
  ["#BE185D", "#8B5CF6"],
  ["#1D4ED8", "#4F46E5"]
];

export function emailAvatarGradient(seed) {
  const clean = String(seed || "pangu").trim().toLowerCase() || "pangu";
  let hVal = 0;
  for (let i = 0; i < clean.length; i++) {
    hVal = (hVal * 31 + clean.charCodeAt(i)) | 0;
  }
  const idx = Math.abs(hVal) % EMAIL_AVATAR_PAIRS.length;
  const [c1, c2] = EMAIL_AVATAR_PAIRS[idx];
  return `linear-gradient(135deg, ${c1}, ${c2})`;
}

export function isSafeAvatarDataUrl(url) {
  const s = String(url || "").trim();
  return s.length <= 20000 && (
    s.startsWith("data:image/jpeg;base64,") ||
    s.startsWith("data:image/png;base64,") ||
    s.startsWith("data:image/webp;base64,")
  );
}

/**
 * Center-crops and compresses a user-selected image file into a tiny JPEG data URL
 * (<= 112px, <= 18,000 chars) suitable for offline/online avatar sync in Firestore.
 */
export function compressImageFileToDataUrl(file, maxSize = 112, maxChars = 18000) {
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
      img.onload = () => {
        try {
          const side = Math.min(img.width, img.height);
          const sx = Math.max(0, (img.width - side) / 2);
          const sy = Math.max(0, (img.height - side) / 2);
          const sizes = [maxSize, 88];
          const qualities = [0.68, 0.56, 0.44, 0.34, 0.25];
          for (const dim of sizes) {
            const canvas = document.createElement("canvas");
            canvas.width = dim;
            canvas.height = dim;
            const ctx = canvas.getContext("2d");
            ctx.drawImage(img, sx, sy, side, side, 0, 0, dim, dim);
            for (const q of qualities) {
              const out = canvas.toDataURL("image/jpeg", q);
              if (out.length <= maxChars) {
                resolve(out);
                return;
              }
            }
          }
          reject(new Error("Image is too large after compression. Pick another photo."));
        } catch (err) {
          reject(err);
        }
      };
      img.src = String(reader.result || "");
    };
    reader.readAsDataURL(file);
  });
}
