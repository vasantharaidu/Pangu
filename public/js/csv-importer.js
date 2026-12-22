import { createGroup, createExpense, getGroupById, parsedMembers } from "./repository.js";
import { TEA_GANG_PARTICIPANTS, TEA_GANG_TRANSACTIONS } from "./tea-gang-data.js";

/**
 * Unified CSV template generator, RFC-4180 parser, validator, and Firestore importer.
 * One file holds group metadata, members (mandatory email + phone), and expenses (EQUAL or EXACT splits).
 */
export const CSV_TEMPLATE_HEADER =
  "ROW_TYPE,GROUP_NAME,NAME_OR_TITLE,EMAIL_OR_CATEGORY,PHONE_OR_DATE,UPI_OR_PAID_BY,AMOUNT_INR,SPLIT_TYPE,PARTICIPANTS_OR_SHARES,NOTES";

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const DATE_RE = /^(\d{4})-(\d{2})-(\d{2})$/;

function csvEscape(v) {
  const s = String(v ?? "");
  return /[,"\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

export function buildBlankTemplateCsv() {
  return [
    CSV_TEMPLATE_HEADER,
    "MEMBER,My Group,Asha Kumar,asha@example.com,9876543210,asha@upi,,,,",
    "MEMBER,My Group,Ravi Menon,ravi@example.com,9876543211,ravi@upi,,,,",
    "MEMBER,My Group,Divya Nair,divya@example.com,9876543212,divya@upi,,,,",
    "EXPENSE,My Group,Lunch,Food & Dining,2026-12-05,Asha Kumar,300.00,EQUAL,ALL,Equal split across all members",
    'EXPENSE,My Group,Coffee,Food & Dining,2026-12-06,Ravi Menon,150.00,EQUAL,"Asha Kumar;Ravi Menon",Split between two members',
    'EXPENSE,My Group,Snacks,Food & Dining,2026-12-07,Divya Nair,200.00,EXACT,"Asha Kumar:50.00;Ravi Menon:70.00;Divya Nair:80.00",Custom per-person amounts must match total'
  ].join("\n") + "\n";
}

export function buildTeaGangTemplateCsv() {
  const lines = [CSV_TEMPLATE_HEADER];
  TEA_GANG_PARTICIPANTS.forEach((name, idx) => {
    const slug = name.toLowerCase().replace(/[^a-z0-9]+/g, ".").replace(/^\.+|\.+$/g, "");
    lines.push(
      ["MEMBER", "Tea Gang", name, `${slug}@teagang.example`, `900000000${idx + 1}`, "", "", "", "", ""]
        .map(csvEscape).join(",")
    );
  });
  TEA_GANG_TRANSACTIONS.forEach((tx) => {
    const dateIso = `2026-12-${String(tx.day).padStart(2, "0")}`;
    const amount = (tx.amountPaise / 100).toFixed(2);
    const participants = tx.participants.length === TEA_GANG_PARTICIPANTS.length
      ? "ALL"
      : tx.participants.join(";");
    lines.push(
      ["EXPENSE", "Tea Gang", tx.title, "Food & Dining", dateIso, tx.paidBy, amount, "EQUAL", participants, ""]
        .map(csvEscape).join(",")
    );
  });
  return lines.join("\n") + "\n";
}

export function triggerCsvDownload(filename, content) {
  const blob = new Blob(["\uFEFF" + content], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function parseCsvRows(rawText) {
  const text = String(rawText || "").replace(/^\uFEFF/, "");
  const rows = [];
  let row = [];
  let field = "";
  let inQuotes = false;
  let lineNo = 1;
  let rowStart = 1;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"') {
        if (text[i + 1] === '"') { field += '"'; i++; }
        else inQuotes = false;
      } else {
        field += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === ",") {
      row.push(field.trim());
      field = "";
    } else if (ch === "\r" || ch === "\n") {
      if (ch === "\r" && text[i + 1] === "\n") i++;
      row.push(field.trim());
      field = "";
      if (row.some((c) => c !== "") && !row[0].startsWith("#")) {
        rows.push({ lineNo: rowStart, cols: row });
      }
      row = [];
      lineNo++;
      rowStart = lineNo;
    } else {
      field += ch;
    }
  }
  if (field !== "" || row.length > 0) {
    row.push(field.trim());
    if (row.some((c) => c !== "") && !row[0].startsWith("#")) {
      rows.push({ lineNo: rowStart, cols: row });
    }
  }
  return rows;
}

function parseRupeesToPaise(raw) {
  const clean = String(raw || "").replace(/₹/g, "").replace(/,/g, "").replace(/INR/gi, "").trim();
  const m = /^(\d+)(?:\.(\d{1,2}))?$/.exec(clean);
  if (!m) return null;
  return Number(m[1]) * 100 + Number((m[2] || "").padEnd(2, "0"));
}

function equalSplits(amountPaise, ids) {
  const base = Math.floor(amountPaise / ids.length);
  const rem = amountPaise % ids.length;
  const out = {};
  ids.forEach((id, idx) => { out[id] = base + (idx < rem ? 1 : 0); });
  return out;
}

const normKey = (s) => String(s || "").trim().toLowerCase();
const normPhone = (s) => String(s || "").replace(/\D/g, "");

export function parseAndValidateCsv(csvText, fallbackGroupName = "Imported Group") {
  const rows = parseCsvRows(csvText);
  if (rows.length === 0) throw new Error("CSV file is empty.");
  const dataRows = rows[0].cols[0]?.toUpperCase() === "ROW_TYPE" ? rows.slice(1) : rows;

  const members = [];
  const memberByKey = new Map();
  const seenEmails = new Set();
  const seenPhones = new Set();
  let groupName = String(fallbackGroupName || "Imported Group").trim().slice(0, 80) || "Imported Group";
  let capturedName = false;
  const expenseRaw = [];

  for (const { lineNo, cols } of dataRows) {
    const col = (i) => String(cols[i] ?? "").trim();
    const rowType = col(0).toUpperCase();
    if (col(1) && !capturedName) {
      groupName = col(1).slice(0, 80);
      capturedName = true;
    }
    if (rowType === "MEMBER") {
      const name = col(2);
      const email = col(3).toLowerCase();
      const phone = normPhone(col(4));
      const upiId = col(5).slice(0, 120);
      if (!name) throw new Error(`Row ${lineNo}: Member name is required.`);
      if (!email || !EMAIL_RE.test(email)) throw new Error(`Row ${lineNo} (${name}): Valid email address is required.`);
      if (phone.length < 10 || phone.length > 13) throw new Error(`Row ${lineNo} (${name}): Valid 10–13 digit mobile number is required.`);
      if (seenEmails.has(email)) throw new Error(`Row ${lineNo} (${name}): Duplicate email ${email}.`);
      if (seenPhones.has(phone)) throw new Error(`Row ${lineNo} (${name}): Duplicate mobile ${phone}.`);
      seenEmails.add(email);
      seenPhones.add(phone);
      const member = { name: name.slice(0, 80), email, phone, upiId };
      members.push(member);
      memberByKey.set(normKey(name), member);
      memberByKey.set(email, member);
    } else if (rowType === "EXPENSE") {
      expenseRaw.push({ lineNo, cols });
    } else {
      throw new Error(`Row ${lineNo}: ROW_TYPE must be MEMBER or EXPENSE (found '${col(0)}').`);
    }
  }

  if (members.length === 0) throw new Error("CSV must include at least one MEMBER row.");
  if (expenseRaw.length === 0) throw new Error("CSV must include at least one EXPENSE row.");

  let sharedCycleId = null;
  const expenses = [];
  for (const { lineNo, cols } of expenseRaw) {
    const col = (i) => String(cols[i] ?? "").trim();
    const title = col(2).slice(0, 120);
    const category = (col(3) || "Other").slice(0, 40);
    const dateIso = col(4);
    const paidByRaw = col(5);
    const amountRaw = col(6);
    const splitType = (col(7) || "EQUAL").toUpperCase();
    const sharesRaw = col(8);
    const notes = col(9).slice(0, 300);

    if (!title) throw new Error(`Row ${lineNo}: Expense title is required.`);
    const dm = DATE_RE.exec(dateIso);
    if (!dm) throw new Error(`Row ${lineNo} (${title}): Date must be YYYY-MM-DD (found '${dateIso}').`);
    const epochMs = Date.parse(`${dateIso}T12:00:00+05:30`);
    if (Number.isNaN(epochMs)) throw new Error(`Row ${lineNo} (${title}): Invalid date '${dateIso}'.`);
    const cycleId = `${dm[1]}-${dm[2]}`;
    if (!sharedCycleId) sharedCycleId = cycleId;
    else if (sharedCycleId !== cycleId) {
      throw new Error(`Row ${lineNo} (${title}): All expenses in one CSV import must share month ${sharedCycleId} (found ${cycleId}).`);
    }
    const payer = memberByKey.get(normKey(paidByRaw));
    if (!payer) throw new Error(`Row ${lineNo} (${title}): Paid By '${paidByRaw}' does not match any MEMBER row.`);
    const amountPaise = parseRupeesToPaise(amountRaw);
    if (!amountPaise || amountPaise <= 0) throw new Error(`Row ${lineNo} (${title}): Invalid amount '${amountRaw}'.`);

    let splitSpec;
    if (splitType === "EQUAL") {
      let participants = [];
      if (!sharesRaw || sharesRaw.toUpperCase() === "ALL") {
        participants = [...members];
      } else if (sharesRaw.toUpperCase().startsWith("ALL EXCEPT ")) {
        const excluded = new Set(sharesRaw.slice(11).split(";").map(normKey).filter(Boolean));
        participants = members.filter((m) => !excluded.has(normKey(m.name)) && !excluded.has(m.email));
      } else {
        const tokens = sharesRaw.split(";").map((t) => t.trim()).filter(Boolean);
        const seen = new Set();
        for (const tok of tokens) {
          const m = memberByKey.get(normKey(tok));
          if (!m) throw new Error(`Row ${lineNo} (${title}): Unknown participant '${tok}'.`);
          if (!seen.has(m.email)) { seen.add(m.email); participants.push(m); }
        }
      }
      if (participants.length === 0) throw new Error(`Row ${lineNo} (${title}): No participants resolved.`);
      splitSpec = { type: "EQUAL", emails: participants.map((m) => m.email) };
    } else if (splitType === "EXACT") {
      const pairs = sharesRaw.split(";").map((t) => t.trim()).filter(Boolean);
      if (pairs.length === 0) throw new Error(`Row ${lineNo} (${title}): EXACT split requires 'Name:Amount;Name:Amount'.`);
      const byEmail = {};
      let sum = 0;
      for (const pair of pairs) {
        const idx = pair.indexOf(":");
        if (idx === -1) throw new Error(`Row ${lineNo} (${title}): Invalid EXACT share '${pair}' (use Name:Amount).`);
        const m = memberByKey.get(normKey(pair.slice(0, idx)));
        if (!m) throw new Error(`Row ${lineNo} (${title}): Unknown participant '${pair.slice(0, idx).trim()}'.`);
        const sharePaise = parseRupeesToPaise(pair.slice(idx + 1));
        if (sharePaise === null) throw new Error(`Row ${lineNo} (${title}): Invalid share amount for ${m.name}.`);
        byEmail[m.email] = (byEmail[m.email] || 0) + sharePaise;
        sum += sharePaise;
      }
      if (sum !== amountPaise) {
        throw new Error(`Row ${lineNo} (${title}): EXACT shares sum to ₹${(sum / 100).toFixed(2)}, expected ₹${(amountPaise / 100).toFixed(2)}.`);
      }
      splitSpec = { type: "EXACT", byEmail };
    } else {
      throw new Error(`Row ${lineNo} (${title}): SPLIT_TYPE must be EQUAL or EXACT (found '${splitType}').`);
    }

    expenses.push({
      rowNumber: lineNo,
      title,
      category,
      dateIso,
      epochMs,
      paidByEmail: payer.email,
      amountPaise,
      splitType,
      splitSpec,
      notes
    });
  }

  return {
    groupName,
    cycleId: sharedCycleId,
    members,
    expenses,
    totalPaise: expenses.reduce((a, e) => a + e.amountPaise, 0)
  };
}

export async function importParsedCsvToFirestore(parsed, onProgress = () => {}) {
  const groupId = await createGroup({
    name: parsed.groupName,
    description: `CSV Import (${parsed.cycleId} · ${parsed.expenses.length} txns · ₹${(parsed.totalPaise / 100).toFixed(2)})`,
    initialCycleId: parsed.cycleId,
    additionalMembers: parsed.members
  });
  const grp = await getGroupById(groupId);
  if (!grp) throw new Error("Could not load newly created group.");
  const idByEmail = {};
  parsedMembers(grp).forEach((m) => {
    if (m.email) idByEmail[m.email.toLowerCase()] = m.memberId;
  });

  const total = parsed.expenses.length;
  for (let i = 0; i < total; i++) {
    const exp = parsed.expenses[i];
    const paidByMemberId = idByEmail[exp.paidByEmail];
    if (!paidByMemberId) throw new Error(`Missing memberId for payer ${exp.paidByEmail}.`);
    let splitsPaise = {};
    if (exp.splitSpec.type === "EQUAL") {
      const ids = exp.splitSpec.emails.map((em) => idByEmail[em]);
      splitsPaise = equalSplits(exp.amountPaise, ids);
    } else {
      Object.entries(exp.splitSpec.byEmail).forEach(([em, paise]) => {
        splitsPaise[idByEmail[em]] = paise;
      });
    }
    await createExpense(groupId, {
      title: exp.title,
      category: exp.category,
      amountPaise: exp.amountPaise,
      paidByMemberId,
      splitType: exp.splitType,
      splitsPaise,
      notes: exp.notes,
      expenseDateMillis: exp.epochMs
    });
    onProgress(i + 1, total);
  }
  return groupId;
}
