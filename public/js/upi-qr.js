import { parseRupeesToPaise } from "./accounting.js";

const VPA_REGEX = /^[a-zA-Z0-9._-]{2,64}@[a-zA-Z][a-zA-Z0-9.-]{1,32}$/;
const EMBEDDED_UPI_REGEX = /upi:\/\/pay\?[^\s"'<>]+/i;

function decodeComponent(raw) {
  try {
    return decodeURIComponent(String(raw || "").replace(/\+/g, "%20"));
  } catch {
    return String(raw || "");
  }
}

export function suggestUpiCategory({ payeeName = "", transactionNote = "", upiId = "" }, fallback = "Groceries") {
  const text = `${payeeName} ${transactionNote} ${upiId}`.toLowerCase();
  if (/(tea|chai|coffee|cafe|hotel|restaurant|biryani|biriyani|food|snack|bakery|juice|swiggy|zomato|pizza|burger|tiffin|mess|canteen|dosa|idli|dinner|lunch|breakfast)/.test(text)) {
    return "Food & Dining";
  }
  if (/(mart|d-mart|dmart|grocer|supermarket|vegetable|veggie|milk|dairy|curd|egg|bread|rice|nilgiris|bigbasket|blinkit|zepto|instamart|kirana|provision|fruits?|chicken|fish|mutton|ration|water can)/.test(text)) {
    return "Groceries";
  }
  if (/(petrol|diesel|fuel|uber|ola|rapido|auto|cab|taxi|metro|bus|train|irctc|parking|toll|fastag|commute)/.test(text)) {
    return "Transport";
  }
  if (/(flight|airport|resort|trip|vacation|booking\.com|makemytrip|goibibo|redbus)/.test(text)) {
    return "Travel";
  }
  if (/(wifi|wi-fi|broadband|internet|fiber|jio|airtel|bsnl|recharge|mobile|bill|dth|netflix|hotstar|spotify|eb|tneb|electric|bescom|water|gas|cylinder|lpg|utility)/.test(text)) {
    return "Utilities";
  }
  if (/(rent|lease|hostel|maintenance|flat|\bpg\b|deposit|brokerage)/.test(text)) {
    return "Rent & Bills";
  }
  if (/(maid|cook|laundry|cleaning|housekeeping|plumber|electrician)/.test(text)) {
    return "Household";
  }
  if (/(movie|cinema|pvr|inox|bookmyshow|ticket|game)/.test(text)) {
    return "Entertainment";
  }
  if (/(pharmacy|medical|apollo|hospital|clinic|medplus|doctor|medicine)/.test(text)) {
    return "Medical";
  }
  if (/(amazon|flipkart|myntra|ajio|meesho|nykaa|zudio|clothes|shirt|shoe|bag|shopping|mall|gift)/.test(text)) {
    return "Shopping";
  }
  return fallback;
}

export function smartSuggestExpenseCategory(title = "", notes = "") {
  const raw = `${title} ${notes}`.trim();
  if (raw.length < 2) return null;
  const hit = suggestUpiCategory({ payeeName: title, transactionNote: notes, upiId: "" }, "__NONE__");
  return hit === "__NONE__" ? null : hit;
}

export function parseUpiQrPayload(rawInput) {
  const trimmed = String(rawInput || "").trim();
  if (!trimmed) return null;

  const candidate = /^upi:\/\/pay/i.test(trimmed)
    ? trimmed
    : trimmed.match(EMBEDDED_UPI_REGEX)?.[0] || null;

  if (candidate) {
    const schemeIdx = candidate.indexOf("://");
    if (schemeIdx < 0) return null;
    const scheme = candidate.slice(0, schemeIdx).toLowerCase();
    if (scheme !== "upi") return null;

    const afterScheme = candidate.slice(schemeIdx + 3);
    const qIdx = afterScheme.indexOf("?");
    const authority = (qIdx >= 0 ? afterScheme.slice(0, qIdx) : afterScheme)
      .split("#")[0]
      .split("/")[0]
      .toLowerCase();
    if (authority !== "pay" || qIdx < 0) return null;

    const query = afterScheme.slice(qIdx + 1).split("#")[0];
    const params = {};
    for (const pair of query.split("&")) {
      if (!pair) continue;
      const eqIdx = pair.indexOf("=");
      const key = decodeComponent(eqIdx >= 0 ? pair.slice(0, eqIdx) : pair).trim().toLowerCase();
      const value = decodeComponent(eqIdx >= 0 ? pair.slice(eqIdx + 1) : "").trim();
      if (key && value && !(key in params)) {
        params[key] = value;
      }
    }

    const upiId = (params.pa || "").trim();
    if (!VPA_REGEX.test(upiId)) return null;

    const payeeName = (params.pn || "").trim();
    const transactionNote = (params.tn || "").trim();
    const transactionRef = (params.tr || "").trim();
    const currency = (params.cu || "INR").trim().toUpperCase();
    const rawAmount = (params.am || "").replace(/,/g, "").trim();
    let amountPaise = null;
    if (rawAmount) {
      const parsed = parseRupeesToPaise(rawAmount);
      if (parsed && parsed > 0) amountPaise = parsed;
    }

    return buildParsedResult({ upiId, payeeName, amountPaise, transactionNote, transactionRef, currency });
  }

  if (VPA_REGEX.test(trimmed)) {
    return buildParsedResult({
      upiId: trimmed.toLowerCase(),
      payeeName: "",
      amountPaise: null,
      transactionNote: "",
      transactionRef: "",
      currency: "INR"
    });
  }

  return null;
}

function buildParsedResult({ upiId, payeeName, amountPaise, transactionNote, transactionRef, currency }) {
  const cleanNote = transactionNote.trim();
  const cleanName = payeeName.trim();
  const suggestedTitle =
    cleanNote && cleanNote.toLowerCase() !== "na"
      ? cleanNote.slice(0, 80)
      : cleanName
        ? cleanName.slice(0, 80)
        : `UPI: ${upiId.slice(0, 60)}`;

  const noteParts = [];
  if (upiId) noteParts.push(`UPI: ${upiId}`);
  if (cleanName && suggestedTitle !== cleanName) noteParts.push(`Payee: ${cleanName}`);
  if (transactionRef) noteParts.push(`Ref: ${transactionRef}`);

  return {
    upiId,
    payeeName: cleanName,
    amountPaise,
    transactionNote: cleanNote,
    transactionRef,
    currency: currency || "INR",
    isInr: !currency || currency.toUpperCase() === "INR",
    suggestedTitle,
    suggestedNotes: noteParts.join(" • ").slice(0, 240)
  };
}

export async function scanUpiFromImageFile(file) {
  if (!file) throw new Error("Choose an image containing a UPI QR code.");
  if (!("BarcodeDetector" in globalThis)) {
    throw new Error("Live QR photo decoding isn't supported in this browser. Paste the upi://pay link below instead.");
  }
  const detector = new globalThis.BarcodeDetector({ formats: ["qr_code"] });
  const bitmap = await createImageBitmap(file);
  try {
    const codes = await detector.detect(bitmap);
    for (const code of codes) {
      const parsed = parseUpiQrPayload(code.rawValue);
      if (parsed) return parsed;
    }
    if (codes.length === 0) throw new Error("No QR code found in that image.");
    throw new Error("QR code found, but it isn't a valid UPI payment code.");
  } finally {
    bitmap.close?.();
  }
}
