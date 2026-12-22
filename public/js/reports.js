/**
 * Pure zero-dependency client-side financial report exporter for Pangu PWA.
 * Mirrors Android's PanguReportExporter.kt:
 *  - Real multi-sheet OpenXML .xlsx workbook (10 sheets, INR number format, frozen panes, autoFilter)
 *  - Real multi-page binary PDF 1.4 report (A4, header banner, KPI cards, tables, page numbers)
 *  - Formula-safe UTF-8 BOM CSV
 *  - Native iOS/Android Web Share (Excel + PDF attachments) with mailto fallback
 */

import { formatInr, formatIndianGrouping, simplifyDebts } from "./accounting.js";

// --- Small binary utilities (CRC-32 + uncompressed ZIP writer) ---

const TEXT_ENCODER = new TextEncoder();

const CRC32_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    }
    table[i] = c >>> 0;
  }
  return table;
})();

function crc32(bytes) {
  let c = 0xffffffff;
  for (let i = 0; i < bytes.length; i++) {
    c = CRC32_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function concatBytes(chunks) {
  let total = 0;
  for (const ch of chunks) total += ch.length;
  const out = new Uint8Array(total);
  let offset = 0;
  for (const ch of chunks) {
    out.set(ch, offset);
    offset += ch.length;
  }
  return out;
}

function buildZip(entries) {
  const localParts = [];
  const centralParts = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBytes = TEXT_ENCODER.encode(entry.name);
    const data = entry.data instanceof Uint8Array ? entry.data : TEXT_ENCODER.encode(String(entry.data));
    const crc = crc32(data);
    const size = data.length;

    // Local file header (30 bytes + name)
    const lh = new Uint8Array(30 + nameBytes.length);
    const lhv = new DataView(lh.buffer);
    lhv.setUint32(0, 0x04034b50, true); // signature
    lhv.setUint16(4, 20, true); // version needed
    lhv.setUint16(6, 0x0800, true); // UTF-8 filename flag
    lhv.setUint16(8, 0, true); // method: stored (no compression needed, 100% compatible)
    lhv.setUint16(10, 0, true); // mod time
    lhv.setUint16(12, 0x5421, true); // mod date (2022-01-01)
    lhv.setUint32(14, crc, true);
    lhv.setUint32(18, size, true);
    lhv.setUint32(22, size, true);
    lhv.setUint16(26, nameBytes.length, true);
    lhv.setUint16(28, 0, true);
    lh.set(nameBytes, 30);

    localParts.push(lh, data);

    // Central directory header (46 bytes + name)
    const ch = new Uint8Array(46 + nameBytes.length);
    const chv = new DataView(ch.buffer);
    chv.setUint32(0, 0x02014b50, true);
    chv.setUint16(4, 20, true);
    chv.setUint16(6, 20, true);
    chv.setUint16(8, 0x0800, true);
    chv.setUint16(10, 0, true);
    chv.setUint16(12, 0, true);
    chv.setUint16(14, 0x5421, true);
    chv.setUint32(16, crc, true);
    chv.setUint32(20, size, true);
    chv.setUint32(24, size, true);
    chv.setUint16(28, nameBytes.length, true);
    chv.setUint16(30, 0, true);
    chv.setUint16(32, 0, true);
    chv.setUint16(34, 0, true);
    chv.setUint16(36, 0, true);
    chv.setUint32(38, 0, true);
    chv.setUint32(42, offset, true);
    ch.set(nameBytes, 46);

    centralParts.push(ch);
    offset += lh.length + data.length;
  }

  const centralBytes = concatBytes(centralParts);
  const eocd = new Uint8Array(22);
  const ev = new DataView(eocd.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(4, 0, true);
  ev.setUint16(6, 0, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, centralBytes.length, true);
  ev.setUint32(16, offset, true);
  ev.setUint16(20, 0, true);

  return concatBytes([...localParts, centralBytes, eocd]);
}

// --- Shared formatting & cycle helpers ---

function xmlEscape(value) {
  return String(value ?? "")
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function pdfAscii(value) {
  const s = String(value ?? "")
    .replace(/₹/g, "Rs. ")
    .replace(/[–—]/g, "-")
    .replace(/[•·]/g, "|")
    .replace(/[−]/g, "-")
    .replace(/[“”]/g, '"')
    .replace(/[‘’]/g, "'")
    .replace(/[^\x20-\x7E]/g, " ");
  return s.replace(/\\/g, "\\\\").replace(/\(/g, "\\(").replace(/\)/g, "\\)");
}

function formatPdfRs(paise, showPlus = false) {
  const value = Math.round(Number(paise) || 0);
  const sign = value < 0 ? "-" : (showPlus && value > 0 ? "+" : "");
  const abs = Math.abs(value);
  const rupees = Math.floor(abs / 100);
  const dec = String(abs % 100).padStart(2, "0");
  return `${sign}Rs. ${formatIndianGrouping(rupees)}.${dec}`;
}

function toPlainRupees(paise) {
  const n = Math.round(Number(paise) || 0);
  const sign = n < 0 ? "-" : "";
  const abs = Math.abs(n);
  return `${sign}${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, "0")}`;
}

function safeFileBase(groupName, cycleId) {
  const cleaned = String(groupName || "Pangu")
    .trim()
    .replace(/[^A-Za-z0-9_-]+/g, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, 48) || "Pangu";
  return `Pangu_${cleaned}_${cycleId}`;
}

function formatDate(ts) {
  if (!ts) return "";
  const d = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts);
  if (Number.isNaN(d.getTime())) return "";
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function formatDateTime(ts) {
  if (!ts) return "";
  const d = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts);
  if (Number.isNaN(d.getTime())) return "";
  return `${formatDate(d)} ${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
}

function previousCycleId(cycleId) {
  const match = /^(\d{4})-(\d{2})$/.exec(String(cycleId || ""));
  if (!match) return "";
  let y = Number(match[1]);
  let m = Number(match[2]) - 1;
  if (m < 1) { m = 12; y -= 1; }
  return `${y}-${String(m).padStart(2, "0")}`;
}

function nextCycleId(cycleId) {
  const match = /^(\d{4})-(\d{2})$/.exec(String(cycleId || ""));
  if (!match) return "";
  let y = Number(match[1]);
  let m = Number(match[2]) + 1;
  if (m > 12) { m = 1; y += 1; }
  return `${y}-${String(m).padStart(2, "0")}`;
}

function parsedSplits(expense) {
  const out = {};
  Object.entries(expense?.splitsPaise || {}).forEach(([k, v]) => {
    out[k] = Math.round(Number(v) || 0);
  });
  return out;
}

function parsedDeltas(adjustment) {
  const out = {};
  Object.entries(adjustment?.memberDeltasPaise || {}).forEach(([k, v]) => {
    out[k] = Math.round(Number(v) || 0);
  });
  return out;
}

function lateExpenseMemberDeltas(cycleAdjustments = [], cycleId = "") {
  const totals = {};
  for (const adj of cycleAdjustments) {
    const origCycle = String(adj?.originalCycleId || "").trim();
    const hasSource = Boolean(String(adj?.sourceExpenseId || "").trim());
    if (!origCycle || !hasSource) continue;
    if (cycleId && origCycle === cycleId) continue;
    for (const [mid, delta] of Object.entries(parsedDeltas(adj))) {
      totals[mid] = (totals[mid] || 0) + delta;
    }
  }
  return totals;
}

function computeSuggestedTransfers(summary) {
  try {
    return simplifyDebts(summary?.closingBalancesPaise || {});
  } catch {
    return [];
  }
}

function memberUpiMap(group) {
  const map = {};
  Object.entries(group?.members || {}).forEach(([id, raw]) => {
    const key = raw?.memberId || id;
    map[key] = String(raw?.upiId || "").trim();
  });
  return map;
}

function columnName(index1) {
  let n = index1;
  let res = "";
  while (n > 0) {
    const rem = (n - 1) % 26;
    res = String.fromCharCode(65 + rem) + res;
    n = Math.floor((n - 1) / 26);
  }
  return res;
}

// --- Excel (.xlsx) generator — exact 10-sheet match to Android PanguReportExporter ---

function buildWorksheetXml(sheet) {
  const rows = sheet.rows;
  let colCount = 1;
  for (const r of rows) {
    if (r.length > colCount) colCount = r.length;
  }

  let colsXml = "<cols>";
  for (let i = 0; i < colCount; i++) {
    let maxLen = 12;
    for (const r of rows) {
      const len = String(r[i]?.v ?? "").length;
      if (len > maxLen) maxLen = len;
    }
    const width = Math.min(42, Math.max(12, maxLen + 2));
    colsXml += `<col min="${i + 1}" max="${i + 1}" width="${width}" customWidth="1"/>`;
  }
  colsXml += "</cols>";

  let dataXml = "<sheetData>";
  rows.forEach((row, ri) => {
    const rn = ri + 1;
    const ht = row.some((c) => c.s === 1) ? 28 : row.some((c) => c.s === 3) ? 32 : 20;
    dataXml += `<row r="${rn}" ht="${ht}" customHeight="1">`;
    row.forEach((cell, ci) => {
      const ref = columnName(ci + 1) + rn;
      if (cell.num) {
        dataXml += `<c r="${ref}" s="${cell.s}"><v>${cell.v}</v></c>`;
      } else {
        dataXml += `<c r="${ref}" s="${cell.s}" t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.v)}</t></is></c>`;
      }
    });
    dataXml += "</row>";
  });
  dataXml += "</sheetData>";

  const headerRowIdx = rows.findIndex((r) => r.some((c) => c.s === 3));
  const autoFilter = headerRowIdx >= 0 && rows.length > headerRowIdx + 1
    ? `<autoFilter ref="A${headerRowIdx + 1}:${columnName(colCount)}${rows.length}"/>`
    : "";

  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">`
    + `<sheetViews><sheetView workbookViewId="0"><pane ySplit="2" topLeftCell="A3" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>`
    + colsXml
    + dataXml
    + autoFilter
    + `<pageMargins left="0.25" right="0.25" top="0.5" bottom="0.5" header="0.2" footer="0.2"/></worksheet>`;
}

export function buildXlsxBytes({ group, cycleId, summary, names, cycleExpenses, cycleSettlements, cycleAdjustments, auditLogs = [] }) {
  const t = (v) => ({ v: String(v ?? ""), s: 0, num: false });
  const money = (paise) => ({ v: toPlainRupees(paise), s: 4, num: true });
  const intCell = (n) => ({ v: String(Math.round(Number(n) || 0)), s: 5, num: true });
  const head = (...vals) => vals.map((v) => ({ v: String(v), s: 3, num: false }));
  const title = (v) => [{ v: String(v), s: 1, num: false }];
  const who = (id) => names[id] || id || "";

  const activeExpenses = cycleExpenses.filter((e) => !e.deleted);
  const lateExpenses = activeExpenses.filter((e) => e.isLateEntry);
  const postedTotal = activeExpenses.reduce((s, e) => s + (Number(e.amountPaise) || 0), 0);
  const lateTotal = lateExpenses.reduce((s, e) => s + (Number(e.amountPaise) || 0), 0);
  const regularTotal = postedTotal - lateTotal;
  const confirmedSettled = summary.totalConfirmedSettlementsPaise || 0;
  const pendingSettled = summary.totalPendingSettlementsPaise || 0;
  const lateDeltas = lateExpenseMemberDeltas(cycleAdjustments, cycleId);
  const breakdowns = Object.values(summary.breakdowns || {});
  const cycleAudit = auditLogs.filter((a) => a.cycleId === cycleId);
  const suggestedTransfers = computeSuggestedTransfers(summary);
  const upiByMember = memberUpiMap(group);
  const whoPaysWhomRows = suggestedTransfers.length === 0
    ? [[t("All settled"), t(""), money(0), t("")]]
    : suggestedTransfers.map((tr) => [
      t(who(tr.fromMemberId)),
      t(who(tr.toMemberId)),
      money(tr.amountPaise),
      t(upiByMember[tr.toMemberId] || "")
    ]);

  const balanceRows = breakdowns.map((b) => {
    const lateImpact = lateDeltas[b.memberId] || 0;
    const otherAdj = b.adjustmentsPaise - lateImpact;
    return [
      t(who(b.memberId)),
      money(b.openingPaise),
      money(b.paidInMonthPaise),
      money(b.shareInMonthPaise),
      money(b.settlementsPaidPaise),
      money(b.settlementsReceivedPaise),
      money(lateImpact),
      money(otherAdj),
      money(b.closingPaise < 0 ? -b.closingPaise : 0),
      money(b.closingPaise > 0 ? b.closingPaise : 0),
      money(b.closingPaise)
    ];
  });

  const ledgerRows = [
    title("PANGU FINANCIAL LEDGER"),
    [t("Group"), t(group.name), t("Cycle"), t(cycleId)],
    [t("Current-month expenses"), money(regularTotal), t("Late entries"), money(lateTotal)],
    [t("Total posted expenses"), money(postedTotal), t("Transactions (late)"), t(`${activeExpenses.length} (${lateExpenses.length})`)],
    [t("Confirmed settlements"), money(confirmedSettled), t("Pending settlements (excluded)"), money(pendingSettled)],
    [],
    title("MEMBER BALANCES"),
    head("Member", "Opening", "Paid", "Current-month share", "Settlements paid", "Settlements received", "Late expense impact", "Other adjustments", "Owed", "Receivable", "Closing"),
    ...balanceRows,
    [],
    title("WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"),
    head("From (payer)", "To (receiver)", "Amount", "UPI ID"),
    ...whoPaysWhomRows,
    [],
    title("EXPENSE LEDGER — ONE ROW PER MEMBER SHARE"),
    head("Expense date", "Expense", "Category", "Paid by", "Expense total", "Split method", "Member", "Member share", "Member balance impact", "Original month", "Posted month", "Late entry")
  ];

  for (const exp of activeExpenses) {
    const expDate = formatDate(exp.expenseDateMillis || exp.createdAt);
    const shares = Object.entries(parsedSplits(exp)).sort((a, b) => who(a[0]).localeCompare(who(b[0])));
    if (shares.length === 0) {
      ledgerRows.push([
        t(expDate), t(exp.title), t(exp.category), t(who(exp.paidByMemberId)), money(exp.amountPaise),
        t(exp.splitType), t("No split details"), money(0), money(0),
        t(exp.originalCycleId || exp.cycleId), t(exp.cycleId), t(exp.isLateEntry ? "Yes" : "No")
      ]);
    } else {
      for (const [mid, sharePaise] of shares) {
        const impact = (mid === exp.paidByMemberId ? (Number(exp.amountPaise) || 0) : 0) - sharePaise;
        ledgerRows.push([
          t(expDate), t(exp.title), t(exp.category), t(who(exp.paidByMemberId)), money(exp.amountPaise),
          t(exp.splitType), t(who(mid)), money(sharePaise), money(impact),
          t(exp.originalCycleId || exp.cycleId), t(exp.cycleId), t(exp.isLateEntry ? "Yes" : "No")
        ]);
      }
    }
  }

  ledgerRows.push(
    [],
    title("SETTLEMENTS"),
    head("Date", "From member", "To member", "Expected", "Actually paid", "Payment method", "Status", "UPI transaction ID", "Note"),
    ...cycleSettlements.map((s) => [
      t(formatDate(s.createdAt)), t(who(s.fromMemberId)), t(who(s.toMemberId)),
      money(s.expectedAmountPaise), money(s.actualPaidPaise),
      t(s.paymentMethod), t(s.status), t(s.upiTxnId), t(s.note)
    ]),
    [],
    title("CARRY-FORWARD AND CORRECTIONS"),
    head("Adjustment ID", "Type", "Original month", "Posted month", "Amount", "Member deltas", "Reason"),
    ...cycleAdjustments.map((a) => [
      t(a.id), t(a.type), t(a.originalCycleId), t(a.cycleId), money(a.amountPaise),
      t(Object.entries(parsedDeltas(a)).map(([k, v]) => `${who(k)}=${formatInr(v, true)}`).join("; ")),
      t(a.reason)
    ])
  );

  if (cycleAudit.length > 0) {
    ledgerRows.push(
      [],
      title("AUDIT LOG"),
      head("Date / time", "Action", "Member", "Target", "Reason"),
      ...cycleAudit.map((l) => [t(formatDateTime(l.timestamp)), t(l.actionType), t(l.actorName), t(l.targetLabel), t(l.reason)])
    );
  }

  const categoryMap = new Map();
  for (const exp of activeExpenses) {
    const cat = exp.category || "Other";
    const entry = categoryMap.get(cat) || { regular: 0, late: 0 };
    if (exp.isLateEntry) entry.late += Number(exp.amountPaise) || 0;
    else entry.regular += Number(exp.amountPaise) || 0;
    categoryMap.set(cat, entry);
  }
  const categoryRows = [...categoryMap.entries()]
    .sort((a, b) => a[0].localeCompare(b[0]))
    .map(([cat, v]) => [t(cat), money(v.regular), money(v.late), money(v.regular + v.late)]);

  const openingZeroSum = breakdowns.reduce((s, b) => s + b.openingPaise, 0);
  const closingZeroSum = breakdowns.reduce((s, b) => s + b.closingPaise, 0);

  const sheets = [
    { name: "Ledger", rows: ledgerRows },
    {
      name: "Summary",
      rows: [
        title("PANGU FINANCIAL REPORT"),
        [t("Group"), t(group.name)],
        [t("Reporting cycle"), t(cycleId)],
        [],
        head("Metric", "Value"),
        [t("Current-month expenses"), money(regularTotal)],
        [t("Late expenses posted this month"), money(lateTotal)],
        [t("Total posted expenses"), money(postedTotal)],
        [t("Transactions"), intCell(activeExpenses.length)],
        [t("Confirmed settlements"), money(confirmedSettled)],
        [t("Pending settlements (excluded)"), money(pendingSettled)],
        [],
        title("MEMBER CLOSING BALANCES"),
        head("Member", "Opening", "Paid", "Actual share", "Settlements paid", "Settlements received", "Late expense impact", "Other adjustments", "Owed", "Receivable", "Closing"),
        ...balanceRows,
        [],
        title("WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"),
        head("From (payer)", "To (receiver)", "Amount", "UPI ID"),
        ...whoPaysWhomRows
      ]
    },
    {
      name: "Member Balances",
      rows: [
        title("MONTHLY MEMBER BALANCES"),
        head("Member", "Opening", "Paid", "Actual share", "Settlements paid", "Settlements received", "Late expense impact", "Other adjustments", "Owed", "Receivable", "Closing"),
        ...balanceRows
      ]
    },
    {
      name: "Categories",
      rows: [
        title("CATEGORY SUMMARY"),
        head("Category", "Regular spend", "Late entries", "Posted total"),
        ...categoryRows
      ]
    },
    {
      name: "Carry Forward",
      rows: [
        title("MONTHLY CARRY-FORWARD"),
        [t("Reporting month"), t(cycleId)],
        [t("Previous month"), t(previousCycleId(cycleId))],
        [t("Next month"), t(nextCycleId(cycleId))],
        [],
        head("Member", "Opening from previous month", "Closing carried to next month"),
        ...[...breakdowns].sort((a, b) => who(a.memberId).localeCompare(who(b.memberId)))
          .map((b) => [t(who(b.memberId)), money(b.openingPaise), money(b.closingPaise)]),
        [],
        [t("Opening zero-sum check"), money(openingZeroSum)],
        [t("Closing zero-sum check"), money(closingZeroSum)],
        [t("Note"), t("Closed periods are immutable; late expenses carry into the active open month per original member share.")]
      ]
    },
    {
      name: "Expenses",
      rows: [
        title("EXPENSE TRANSACTIONS"),
        head("Date", "Description", "Category", "Paid by", "Amount", "Original month", "Late entry", "Split type", "Split details"),
        ...activeExpenses.map((e) => [
          t(formatDate(e.expenseDateMillis || e.createdAt)),
          t(e.title), t(e.category), t(who(e.paidByMemberId)), money(e.amountPaise),
          t(e.originalCycleId || e.cycleId), t(e.isLateEntry ? "Yes" : "No"), t(e.splitType),
          t(Object.entries(parsedSplits(e)).map(([k, v]) => `${who(k)}=${formatInr(v)}`).join("; "))
        ])
      ]
    },
    {
      name: "Settlements",
      rows: [
        title("SETTLEMENTS"),
        [t("Confirmed total"), money(confirmedSettled), t("Pending excluded"), money(pendingSettled)],
        head("From", "To", "Expected", "Paid", "Status", "UPI transaction ID"),
        ...cycleSettlements.map((s) => [
          t(who(s.fromMemberId)), t(who(s.toMemberId)),
          money(s.expectedAmountPaise), money(s.actualPaidPaise), t(s.status), t(s.upiTxnId)
        ])
      ]
    },
    {
      name: "Adjustments",
      rows: [
        title("CARRY-FORWARD AND CORRECTIONS"),
        head("Adjustment ID", "Type", "Original month", "Posted month", "Amount", "Member deltas", "Reason", "Idempotency key"),
        ...cycleAdjustments.map((a) => [
          t(a.id), t(a.type), t(a.originalCycleId), t(a.cycleId), money(a.amountPaise),
          t(Object.entries(parsedDeltas(a)).map(([k, v]) => `${who(k)}=${formatInr(v, true)}`).join("; ")),
          t(a.reason), t(a.idempotencyKey)
        ])
      ]
    },
    {
      name: "Audit Log",
      rows: [
        title("AUDIT HISTORY"),
        head("Date / time", "Action", "Member", "Target", "Reason", "Before", "After"),
        ...cycleAudit.map((l) => [
          t(formatDateTime(l.timestamp)), t(l.actionType), t(l.actorName), t(l.targetLabel), t(l.reason),
          t(Object.entries(l.beforeState || {}).map(([k, v]) => `${k}=${v}`).join("; ")),
          t(Object.entries(l.afterState || {}).map(([k, v]) => `${k}=${v}`).join("; "))
        ])
      ]
    },
    {
      name: "Who Pays Whom",
      rows: [
        title("WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"),
        [t("Group"), t(group.name), t("Cycle"), t(cycleId)],
        [t("Note"), t("Minimum transfers to clear closing balances. Closed periods are immutable; late expenses carry into the active open month per original member share.")],
        [],
        head("From (payer)", "To (receiver)", "Amount", "UPI ID"),
        ...whoPaysWhomRows
      ]
    }
  ];

  const stylesXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">`
    + `<numFmts count="1"><numFmt numFmtId="164" formatCode="&quot;₹&quot;#,##0.00;[Red]-&quot;₹&quot;#,##0.00"/></numFmts>`
    + `<fonts count="3"><font><sz val="10"/><name val="Aptos"/></font><font><b/><sz val="15"/><color rgb="FFFFFFFF"/></font><font><b/><sz val="10"/><color rgb="FFFFFFFF"/></font></fonts>`
    + `<fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF22577A"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFEFF4F8"/></patternFill></fill></fills>`
    + `<borders count="2"><border/><border><bottom style="thin"><color rgb="FFDDE5EC"/></bottom></border></borders>`
    + `<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>`
    + `<cellXfs count="6">`
    + `<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0"/>`
    + `<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0"/>`
    + `<xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0"/>`
    + `<xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="center"/></xf>`
    + `<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1"/>`
    + `<xf numFmtId="3" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1"/>`
    + `</cellXfs>`
    + `<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>`
    + `</styleSheet>`;

  const contentTypes = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">`
    + `<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>`
    + `<Default Extension="xml" ContentType="application/xml"/>`
    + `<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>`
    + `<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>`
    + sheets.map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join("")
    + `</Types>`;

  const rootRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">`
    + `<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>`
    + `</Relationships>`;

  const workbookXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">`
    + `<sheets>`
    + sheets.map((s, i) => `<sheet name="${xmlEscape(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join("")
    + `</sheets></workbook>`;

  const workbookRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>`
    + `<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">`
    + sheets.map((_, i) => `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join("")
    + `<Relationship Id="rId${sheets.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>`
    + `</Relationships>`;

  const entries = [
    { name: "[Content_Types].xml", data: contentTypes },
    { name: "_rels/.rels", data: rootRels },
    { name: "xl/workbook.xml", data: workbookXml },
    { name: "xl/_rels/workbook.xml.rels", data: workbookRels },
    { name: "xl/styles.xml", data: stylesXml },
    ...sheets.map((s, i) => ({ name: `xl/worksheets/sheet${i + 1}.xml`, data: buildWorksheetXml(s) }))
  ];

  return buildZip(entries);
}

// --- Pure-JS binary PDF 1.4 generator (A4, multi-page, Helvetica) ---

function wrapChars(text, maxChars) {
  const s = pdfAscii(text).replace(/\\\\/g, "\\").replace(/\\\(/g, "(").replace(/\\\)/g, ")");
  const limit = Math.max(6, Math.floor(maxChars));
  if (!s.trim()) return [""];
  const words = s.trim().split(/\s+/);
  const lines = [];
  let cur = "";
  for (const w of words) {
    if (!cur) {
      if (w.length <= limit) cur = w;
      else {
        for (let i = 0; i < w.length; i += limit) {
          lines.push(w.slice(i, i + limit));
        }
      }
    } else if (cur.length + 1 + w.length <= limit) {
      cur += " " + w;
    } else {
      lines.push(cur);
      if (w.length <= limit) cur = w;
      else {
        for (let i = 0; i < w.length; i += limit) {
          lines.push(w.slice(i, i + limit));
        }
        cur = "";
      }
    }
  }
  if (cur) lines.push(cur);
  return lines.length ? lines : [""];
}

function pdfEscapeRaw(s) {
  return String(s).replace(/\\/g, "\\\\").replace(/\(/g, "\\(").replace(/\)/g, "\\)");
}

export function buildPdfBytes({ group, cycleId, summary, names, cycleExpenses, cycleSettlements, cycleAdjustments, auditLogs = [] }) {
  const W = 595;
  const H = 842;
  const M = 32;
  const CW = W - M * 2;
  const pages = [];
  let cmds = [];
  let y = 0; // top-down coordinate

  const py = (topY) => (H - topY).toFixed(2);
  const rect = (x, topY, w, h, rgb) => {
    cmds.push(`${rgb} rg ${x.toFixed(2)} ${(H - topY - h).toFixed(2)} ${w.toFixed(2)} ${h.toFixed(2)} re f`);
  };
  const hline = (x1, x2, topY, rgb = "0.87 0.89 0.92", lw = 0.5) => {
    cmds.push(`${rgb} RG ${lw} w ${x1.toFixed(2)} ${py(topY)} m ${x2.toFixed(2)} ${py(topY)} l S`);
  };
  const drawText = (str, x, topY, size = 7.5, font = "F1", rgb = "0.14 0.18 0.23") => {
    cmds.push(`BT /${font} ${size} Tf ${rgb} rg ${x.toFixed(2)} ${py(topY)} Td (${pdfEscapeRaw(str)}) Tj ET`);
  };

  const beginPage = () => {
    cmds = [];
    rect(0, 0, W, 78, "0.133 0.341 0.478"); // #22577A
    drawText("PANGU", M, 24, 8, "F2", "0.85 0.92 0.97");
    drawText("Financial Report", M, 48, 18, "F2", "1 1 1");
    drawText(pdfAscii(group.name).slice(0, 62), M, 65, 8.5, "F1", "0.90 0.95 0.98");
    const cycleText = pdfAscii(cycleId);
    drawText(cycleText, W - M - cycleText.length * 4.7, 48, 9, "F2", "1 1 1");
    y = 98;
  };

  const finishPage = () => {
    hline(M, W - M, H - 34, "0.85 0.88 0.91", 0.6);
    const footer = `Generated by Pangu  |  Page ${pages.length + 1}`;
    drawText(footer, W / 2 - footer.length * 1.9, H - 20, 7, "F1", "0.45 0.50 0.55");
    pages.push(cmds.join("\n"));
  };

  const newPage = () => { finishPage(); beginPage(); };

  const section = (label) => {
    if (y > H - 96) newPage();
    rect(M, y, CW, 20, "0.937 0.957 0.973");
    drawText(label.toUpperCase(), M + 8, y + 13.5, 8.2, "F2", "0.133 0.341 0.478");
    y += 26;
  };

  const note = (text) => {
    const lines = wrapChars(text, 108);
    for (const line of lines) {
      if (y > H - 52) newPage();
      drawText(line, M, y + 8, 6.8, "F1", "0.41 0.46 0.51");
      y += 10;
    }
    y += 4;
  };

  const drawTable = (headers, rows, weights) => {
    const totalW = weights.reduce((a, b) => a + b, 0);
    const widths = weights.map((w) => (CW * w) / totalW);
    const drawHeader = () => {
      rect(M, y, CW, 20, "0.937 0.957 0.973");
      let x = M;
      headers.forEach((hd, i) => {
        const line = wrapChars(hd, (widths[i] - 6) / 3.9)[0] || "";
        drawText(line, x + 3, y + 13, 6.4, "F2", "0.14 0.18 0.23");
        x += widths[i];
      });
      y += 20;
    };
    if (y > H - 86) newPage();
    drawHeader();
    rows.forEach((row, ri) => {
      const wrapped = headers.map((_, i) => wrapChars(row[i] ?? "", (widths[i] - 6) / 3.55));
      const maxLines = Math.max(1, ...wrapped.map((w) => w.length));
      const rowH = Math.max(17, maxLines * 9 + 7);
      if (y + rowH > H - 46) { newPage(); drawHeader(); }
      if (ri % 2 === 1) rect(M, y, CW, rowH, "0.976 0.984 0.992");
      let x = M;
      wrapped.forEach((cellLines, ci) => {
        cellLines.forEach((txt, li) => {
          drawText(txt, x + 3, y + 10.5 + li * 9, 6.5, "F1", "0.14 0.18 0.23");
        });
        x += widths[ci];
      });
      hline(M, W - M, y + rowH, "0.89 0.91 0.94", 0.4);
      y += rowH;
    });
    y += 10;
  };

  const who = (id) => names[id] || id || "";
  const activeExpenses = cycleExpenses.filter((e) => !e.deleted);
  const postedTotal = activeExpenses.reduce((s, e) => s + (Number(e.amountPaise) || 0), 0);
  const lateTotal = activeExpenses.filter((e) => e.isLateEntry).reduce((s, e) => s + (Number(e.amountPaise) || 0), 0);
  const regularTotal = postedTotal - lateTotal;
  const confirmedSettled = summary.totalConfirmedSettlementsPaise || 0;
  const pendingSettled = summary.totalPendingSettlementsPaise || 0;
  const lateDeltas = lateExpenseMemberDeltas(cycleAdjustments, cycleId);
  const breakdowns = Object.values(summary.breakdowns || {});
  const cycleAudit = auditLogs.filter((a) => a.cycleId === cycleId);
  const suggestedTransfers = computeSuggestedTransfers(summary);
  const upiByMember = memberUpiMap(group);

  beginPage();

  // 3 KPI metric cards
  const gap = 8;
  const cardW = (CW - gap * 2) / 3;
  [
    ["CURRENT MONTH", formatPdfRs(regularTotal)],
    ["LATE ENTRIES", formatPdfRs(lateTotal)],
    ["CONFIRMED SETTLED", formatPdfRs(confirmedSettled)]
  ].forEach(([label, val], i) => {
    const lx = M + i * (cardW + gap);
    rect(lx, y, cardW, 44, "0.937 0.957 0.973");
    drawText(label, lx + 8, y + 14, 6.6, "F1", "0.41 0.46 0.51");
    drawText(val, lx + 8, y + 32, 10.5, "F2", "0.14 0.18 0.23");
  });
  y += 56;
  const pendingNote = pendingSettled > 0 ? ` Pending settlements excluded from balances: ${formatPdfRs(pendingSettled)}.` : "";
  note(`Total posted: ${formatPdfRs(postedTotal)} = current month (${formatPdfRs(regularTotal)}) + late entries (${formatPdfRs(lateTotal)}).${pendingNote}`);

  section("Member Balances");
  drawTable(
    ["Member", "Opening", "Paid", "Share", "S.Paid", "S.Recv", "Late", "Other Adj", "Closing"],
    breakdowns.map((b) => {
      const lateImpact = lateDeltas[b.memberId] || 0;
      return [
        who(b.memberId),
        formatPdfRs(b.openingPaise, true),
        formatPdfRs(b.paidInMonthPaise),
        formatPdfRs(b.shareInMonthPaise),
        formatPdfRs(b.settlementsPaidPaise),
        formatPdfRs(b.settlementsReceivedPaise),
        formatPdfRs(lateImpact, true),
        formatPdfRs(b.adjustmentsPaise - lateImpact, true),
        formatPdfRs(b.closingPaise, true)
      ];
    }),
    [1.3, 0.92, 0.85, 0.85, 0.82, 0.82, 0.82, 0.88, 0.92]
  );
  note("Formula: Closing = Opening + Paid - Share + Settlements Paid - Settlements Received + Late Impact + Other Adjustments.");

  section("Who Pays Whom (Suggested Settlements)");
  if (suggestedTransfers.length === 0) {
    note("All member balances are settled for this cycle.");
  } else {
    drawTable(
      ["From (Payer)", "To (Receiver)", "Amount", "UPI ID"],
      suggestedTransfers.map((tr) => [
        who(tr.fromMemberId),
        who(tr.toMemberId),
        formatPdfRs(tr.amountPaise),
        upiByMember[tr.toMemberId] || "-"
      ]),
      [1.3, 1.3, 0.95, 1.65]
    );
    note(`Minimum transfers to clear closing balances for ${cycleId}. Amounts reflect verified double-entry closing balances.`);
  }

  section("Category Summary");
  const catMap = new Map();
  for (const e of activeExpenses) {
    const c = e.category || "Other";
    const cur = catMap.get(c) || { reg: 0, late: 0 };
    if (e.isLateEntry) cur.late += Number(e.amountPaise) || 0;
    else cur.reg += Number(e.amountPaise) || 0;
    catMap.set(c, cur);
  }
  if (catMap.size === 0) note("No category expenses for this cycle.");
  else {
    drawTable(
      ["Category", "Regular", "Late Entries", "Posted Total"],
      [...catMap.entries()].sort((a, b) => a[0].localeCompare(b[0])).map(([c, v]) => [
        c, formatPdfRs(v.reg), formatPdfRs(v.late), formatPdfRs(v.reg + v.late)
      ]),
      [1.6, 1, 1, 1.1]
    );
  }

  section(`Expenses (${activeExpenses.length})`);
  if (activeExpenses.length === 0) note("No expenses recorded for this cycle.");
  else {
    drawTable(
      ["Date", "Title", "Category", "Paid By", "Split", "Amount"],
      activeExpenses.map((e) => [
        formatDate(e.expenseDateMillis || e.createdAt),
        e.title + (e.isLateEntry ? " (Late)" : ""),
        e.category || "Other",
        who(e.paidByMemberId),
        e.splitType || "EQUAL",
        formatPdfRs(e.amountPaise)
      ]),
      [0.85, 1.75, 0.9, 1.0, 0.72, 0.95]
    );
  }

  const lateExpenses = activeExpenses.filter((e) => e.isLateEntry);
  section("Late Expenses Carried from Previous Months");
  if (lateExpenses.length === 0) {
    note("No late expenses carried into this cycle.");
  } else {
    const lateRows = [];
    for (const exp of lateExpenses) {
      const expDate = formatDate(exp.expenseDateMillis || exp.createdAt);
      const shares = Object.entries(parsedSplits(exp)).sort((a, b) => who(a[0]).localeCompare(who(b[0])));
      for (const [mid, sharePaise] of shares) {
        const impact = (mid === exp.paidByMemberId ? (Number(exp.amountPaise) || 0) : 0) - sharePaise;
        lateRows.push([
          expDate,
          exp.title || "",
          exp.originalCycleId || exp.cycleId || "",
          exp.cycleId || "",
          who(exp.paidByMemberId),
          who(mid),
          formatPdfRs(sharePaise),
          formatPdfRs(impact, true)
        ]);
      }
    }
    drawTable(
      ["Date", "Expense", "Orig.", "Posted", "Paid By", "Member", "Share", "Impact"],
      lateRows,
      [0.85, 1.4, 0.72, 0.72, 0.95, 0.95, 0.8, 0.95]
    );
  }

  section(`Settlements (${cycleSettlements.length})`);
  if (cycleSettlements.length === 0) note("No settlements recorded for this cycle.");
  else {
    drawTable(
      ["Date", "From", "To", "Method", "Status", "Ref", "Paid"],
      cycleSettlements.map((s) => [
        formatDate(s.createdAt),
        who(s.fromMemberId),
        who(s.toMemberId),
        s.paymentMethod || "",
        String(s.status || "").replace(/_/g, " "),
        s.upiTxnId || "",
        formatPdfRs(s.actualPaidPaise)
      ]),
      [0.75, 0.95, 0.95, 0.65, 0.95, 0.9, 0.9]
    );
  }

  section("Monthly Carry-Forward");
  drawTable(
    ["Member", "From Previous Month", "To Next Month"],
    [...breakdowns]
      .sort((a, b) => who(a.memberId).localeCompare(who(b.memberId)))
      .map((b) => [who(b.memberId), formatPdfRs(b.openingPaise, true), formatPdfRs(b.closingPaise, true)]),
    [1.4, 1.1, 1.1]
  );
  note(`Opening balances are carried from ${previousCycleId(cycleId)}. Closing balances carry into ${nextCycleId(cycleId)}. Closed periods are immutable; late expenses dated in a closed month carry into the active open month per original member share via adjustments.`);

  if (cycleAdjustments.length > 0) {
    section(`Carry-Forward & Adjustments (${cycleAdjustments.length})`);
    drawTable(
      ["Type", "Orig. -> Posted", "Amount", "Member Deltas", "Reason"],
      cycleAdjustments.map((a) => {
        const deltasText = Object.entries(parsedDeltas(a))
          .sort((x, y) => who(x[0]).localeCompare(who(y[0])))
          .map(([mid, d]) => `${who(mid)} ${formatPdfRs(d, true)}`)
          .join("; ") || "-";
        return [
          a.type || "",
          `${a.originalCycleId || ""} -> ${a.cycleId || ""}`,
          formatPdfRs(a.amountPaise, true),
          deltasText,
          a.reason || "-"
        ];
      }),
      [0.9, 0.95, 0.78, 1.65, 1.45]
    );
  }

  if (cycleAudit.length > 0) {
    section(`Audit Log (${cycleAudit.length})`);
    drawTable(
      ["Date / Time", "Action", "By", "Target", "Reason"],
      cycleAudit.slice(0, 60).map((l) => [
        formatDateTime(l.timestamp), l.actionType || "", l.actorName || "", l.targetLabel || "", l.reason || ""
      ]),
      [0.95, 1.0, 0.85, 1.1, 1.4]
    );
  }

  finishPage();

  // Assemble valid PDF 1.4 objects
  const objects = [];
  const addObj = (body) => { objects.push(body); return objects.length; };

  const catalogId = addObj(""); // placeholder 1
  const pagesId = addObj(""); // placeholder 2
  const fontRegId = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
  const fontBoldId = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");

  const pageIds = [];
  for (const content of pages) {
    const streamLen = TEXT_ENCODER.encode(content).length;
    const contentId = addObj(`<< /Length ${streamLen} >>\nstream\n${content}\nendstream`);
    const pageId = addObj(
      `<< /Type /Page /Parent ${pagesId} 0 R /MediaBox [0 0 ${W} ${H}] `
      + `/Resources << /Font << /F1 ${fontRegId} 0 R /F2 ${fontBoldId} 0 R >> >> `
      + `/Contents ${contentId} 0 R >>`
    );
    pageIds.push(pageId);
  }

  objects[catalogId - 1] = `<< /Type /Catalog /Pages ${pagesId} 0 R >>`;
  objects[pagesId - 1] = `<< /Type /Pages /Kids [${pageIds.map((id) => `${id} 0 R`).join(" ")}] /Count ${pageIds.length} >>`;

  const chunks = [TEXT_ENCODER.encode("%PDF-1.4\n")];
  let byteOffset = chunks[0].length;
  const offsets = [0];

  objects.forEach((body, idx) => {
    offsets.push(byteOffset);
    const bytes = TEXT_ENCODER.encode(`${idx + 1} 0 obj\n${body}\nendobj\n`);
    chunks.push(bytes);
    byteOffset += bytes.length;
  });

  const xrefOffset = byteOffset;
  let xref = `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  for (let i = 1; i <= objects.length; i++) {
    xref += `${String(offsets[i]).padStart(10, "0")} 00000 n \n`;
  }
  xref += `trailer\n<< /Size ${objects.length + 1} /Root ${catalogId} 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`;
  chunks.push(TEXT_ENCODER.encode(xref));

  return concatBytes(chunks);
}

// --- CSV (UTF-8 BOM, formula-injection safe) ---

export function buildCsvText({ group, cycleId, summary, names, cycleExpenses, cycleSettlements }) {
  const who = (id) => names[id] || id || "";
  const esc = (cell) => {
    const str = String(cell ?? "");
    const safe = /^[=+\-@\t\r]/.test(str) ? `'${str}` : str;
    return `"${safe.replace(/"/g, '""')}"`;
  };
  const rows = [
    ["PANGU FINANCIAL REPORT", group.name, cycleId],
    [],
    ["MEMBER BALANCES"],
    ["Member", "Opening", "Paid", "Share", "Settlements Paid", "Settlements Received", "Adjustments", "Closing"],
    ...Object.values(summary.breakdowns || {}).map((b) => [
      who(b.memberId),
      toPlainRupees(b.openingPaise),
      toPlainRupees(b.paidInMonthPaise),
      toPlainRupees(b.shareInMonthPaise),
      toPlainRupees(b.settlementsPaidPaise),
      toPlainRupees(b.settlementsReceivedPaise),
      toPlainRupees(b.adjustmentsPaise),
      toPlainRupees(b.closingPaise)
    ]),
    [],
    ["WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"],
    ["From (Payer)", "To (Receiver)", "Amount (INR)", "UPI ID"],
    ...(() => {
      const transfers = computeSuggestedTransfers(summary);
      const upis = memberUpiMap(group);
      return transfers.length === 0
        ? [["All settled", "", "0.00", ""]]
        : transfers.map((tr) => [who(tr.fromMemberId), who(tr.toMemberId), toPlainRupees(tr.amountPaise), upis[tr.toMemberId] || ""]);
    })(),
    [],
    ["EXPENSES"],
    ["Date", "Title", "Category", "Paid By", "Amount (INR)", "Split Type", "Late Entry", "Notes"],
    ...cycleExpenses.filter((e) => !e.deleted).map((e) => [
      formatDate(e.expenseDateMillis || e.createdAt),
      e.title, e.category, who(e.paidByMemberId), toPlainRupees(e.amountPaise),
      e.splitType, e.isLateEntry ? "Yes" : "No", e.notes || ""
    ]),
    [],
    ["SETTLEMENTS"],
    ["Date", "From", "To", "Expected", "Paid", "Method", "Status", "Ref", "Note"],
    ...cycleSettlements.map((s) => [
      formatDate(s.createdAt), who(s.fromMemberId), who(s.toMemberId),
      toPlainRupees(s.expectedAmountPaise), toPlainRupees(s.actualPaidPaise),
      s.paymentMethod, s.status, s.upiTxnId, s.note || ""
    ])
  ];
  return "\uFEFF" + rows.map((r) => r.map(esc).join(",")).join("\r\n");
}

function triggerDownload(bytes, mimeType, fileName) {
  const blob = new Blob([bytes], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 4000);
}

export function exportGroupExcel(detail) {
  const bytes = buildXlsxBytes(detail);
  const name = `${safeFileBase(detail.group.name, detail.cycleId)}.xlsx`;
  triggerDownload(bytes, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", name);
  return name;
}

export function exportGroupPdf(detail) {
  const bytes = buildPdfBytes(detail);
  const name = `${safeFileBase(detail.group.name, detail.cycleId)}.pdf`;
  triggerDownload(bytes, "application/pdf", name);
  return name;
}

export function exportGroupCsv(detail) {
  const text = buildCsvText(detail);
  const name = `${safeFileBase(detail.group.name, detail.cycleId)}.csv`;
  triggerDownload(TEXT_ENCODER.encode(text), "text/csv;charset=utf-8", name);
  return name;
}

export async function shareOrEmailGroupReport(detail, recipientEmails = []) {
  const base = safeFileBase(detail.group.name, detail.cycleId);
  const xlsxBytes = buildXlsxBytes(detail);
  const pdfBytes = buildPdfBytes(detail);
  const xlsxFile = new File([xlsxBytes], `${base}.xlsx`, {
    type: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
  });
  const pdfFile = new File([pdfBytes], `${base}.pdf`, { type: "application/pdf" });

  const who = (id) => detail.names[id] || id || "";
  const summaryLines = [
    `Pangu (பங்கு) Financial Report — ${detail.group.name}`,
    `Cycle: ${detail.cycleId}`,
    `Total Spend: ${formatInr(detail.summary.totalSpendPaise)}`,
    `Confirmed Settlements: ${formatInr(detail.summary.totalConfirmedSettlementsPaise)}`,
    "",
    "Member Balances:",
    ...Object.values(detail.summary.breakdowns || {}).map(
      (b) => `• ${who(b.memberId)}: ${formatInr(b.closingPaise, true)}`
    )
  ].join("\n");

  if (navigator.canShare && navigator.canShare({ files: [xlsxFile, pdfFile] })) {
    try {
      await navigator.share({
        title: `Pangu Report — ${detail.group.name} (${detail.cycleId})`,
        text: summaryLines,
        files: [xlsxFile, pdfFile]
      });
      return "shared";
    } catch (err) {
      if (err?.name === "AbortError") return "cancelled";
    }
  }

  // Fallback: download both files and open email client with summary
  triggerDownload(xlsxBytes, xlsxFile.type, xlsxFile.name);
  window.setTimeout(() => triggerDownload(pdfBytes, pdfFile.type, pdfFile.name), 350);
  const to = recipientEmails.filter(Boolean).join(",");
  const mailto = `mailto:${encodeURIComponent(to)}?subject=${encodeURIComponent(`Pangu Financial Report — ${detail.group.name} (${detail.cycleId})`)}&body=${encodeURIComponent(`${summaryLines}\n\n(Excel .xlsx and PDF reports downloaded — attach them before sending.)`)}`;
  window.location.href = mailto;
  return "downloaded_mailto";
}
