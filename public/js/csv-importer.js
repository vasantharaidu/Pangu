import { createGroup, createExpense, addGroupMember, getGroupById, parsedMembers } from "./repository.js";
import { formatUpiDecimal } from "./accounting.js";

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

function formatDateIsoKol(epochMs) {
  const ms = Number(epochMs) || Date.now();
  const shifted = new Date(ms + 5.5 * 60 * 60 * 1000);
  const y = shifted.getUTCFullYear();
  const m = String(shifted.getUTCMonth() + 1).padStart(2, "0");
  const d = String(shifted.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function backupCsvFileName(groupName, cycleFilter = null) {
  const safe = String(groupName || "Group").replace(/[^A-Za-z0-9_-]+/g, "_").replace(/^_+|_+$/g, "") || "Group";
  const suffix = cycleFilter && String(cycleFilter).toUpperCase() !== "ALL" ? cycleFilter : "ALL";
  return `Pangu_${safe}_${suffix}_backup.csv`;
}

export function buildReimportableCsv({
  groupName = "Group",
  currency = "INR",
  cycleFilter = null,
  members = [],
  expenses = [],
  settlements = []
}) {
  const cleanGroup = String(groupName || "Group").trim() || "Group";
  const cleanCycle = cycleFilter && String(cycleFilter).toUpperCase() !== "ALL" ? String(cycleFilter).trim() : null;
  const activeExpenses = (expenses || [])
    .filter((e) => !e.deleted && (!cleanCycle || e.cycleId === cleanCycle))
    .sort((a, b) => (Number(a.expenseDateMillis) || a.createdAt?.toMillis?.() || 0) - (Number(b.expenseDateMillis) || b.createdAt?.toMillis?.() || 0));
  const activeSettlements = (settlements || [])
    .filter((s) => s.status !== "CANCELLED" && (!cleanCycle || s.cycleId === cleanCycle));

  const referencedIds = new Set();
  for (const exp of activeExpenses) {
    referencedIds.add(exp.paidByMemberId);
    Object.keys(exp.splitsPaise || {}).forEach((id) => referencedIds.add(id));
  }
  for (const s of activeSettlements) {
    referencedIds.add(s.fromMemberId);
    referencedIds.add(s.toMemberId);
  }
  const exportMembers = (members || [])
    .filter((m) => m.active || referencedIds.has(m.memberId))
    .sort((a, b) => String(a.name || "").localeCompare(String(b.name || "")));
  const memberById = Object.fromEntries(exportMembers.map((m) => [m.memberId, m]));
  const nameCounts = {};
  for (const m of exportMembers) {
    const k = normKey(m.name);
    nameCounts[k] = (nameCounts[k] || 0) + 1;
  }
  const memberToken = (memberId) => {
    const m = memberById[memberId];
    if (!m) return String(memberId || "");
    const dup = nameCounts[normKey(m.name)] > 1;
    return dup && m.email ? String(m.email).toLowerCase() : String(m.name || memberId).trim();
  };
  const allExportIds = new Set(exportMembers.map((m) => m.memberId));
  const missingContactCount = exportMembers.filter(
    (m) => !m.email || !EMAIL_RE.test(String(m.email).toLowerCase()) || normPhone(m.phone).length < 10 || normPhone(m.phone).length > 13
  ).length;
  const totalPaise = activeExpenses.reduce((acc, e) => acc + Math.round(Number(e.amountPaise) || 0), 0);

  const lines = [
    "# Pangu Re-importable Backup CSV",
    `# Group: ${cleanGroup} | Currency: ${currency || "INR"} | Scope: ${cleanCycle || "ALL CYCLES"} | Exported: ${formatDateIsoKol(Date.now())}`,
    `# Expenses: ${activeExpenses.length} | Total: ${formatUpiDecimal(totalPaise)}`,
    "# Edit titles, dates, payers, amounts, or splits in Excel/Sheets, then use Import Corrected CSV in Pangu."
  ];
  if (missingContactCount > 0) {
    lines.push(`# Note: ${missingContactCount} member(s) have incomplete email/phone. Importing back into the SAME group matches existing members automatically.`);
  }
  lines.push(CSV_TEMPLATE_HEADER);

  for (const m of exportMembers) {
    lines.push([
      "MEMBER",
      cleanGroup,
      String(m.name || "").trim(),
      String(m.email || "").trim().toLowerCase(),
      normPhone(m.phone),
      String(m.upiId || "").trim(),
      "", "", "", ""
    ].map(csvEscape).join(","));
  }
  for (const exp of activeExpenses) {
    const rawMs = Number(exp.expenseDateMillis) || exp.createdAt?.toMillis?.() || 0;
    const dateIso = rawMs > 0
      ? formatDateIsoKol(rawMs)
      : (/^\d{4}-\d{2}$/.test(String(exp.cycleId || "")) ? `${exp.cycleId}-01` : formatDateIsoKol(Date.now()));
    const amountPaise = Math.round(Number(exp.amountPaise) || 0);
    const splits = Object.fromEntries(
      Object.entries(exp.splitsPaise || {})
        .map(([k, v]) => [k, Math.round(Number(v) || 0)])
        .filter(([, v]) => v > 0)
    );
    const participantIds = Object.keys(splits);
    let matchesEqual = String(exp.splitType || "").toUpperCase() === "EQUAL" && participantIds.length > 0;
    if (matchesEqual) {
      const expected = equalSplits(amountPaise, participantIds);
      matchesEqual = participantIds.every((id) => expected[id] === splits[id]);
    }
    const exportIdsInOrder = exportMembers.map((m) => m.memberId);
    const matchesOrder = participantIds.length === exportIdsInOrder.length && participantIds.every((id, i) => id === exportIdsInOrder[i]);
    const canUseAllShorthand = participantIds.length === allExportIds.size &&
      participantIds.every((id) => allExportIds.has(id)) &&
      (amountPaise % participantIds.length === 0 || matchesOrder);
    const outSplitType = matchesEqual ? "EQUAL" : "EXACT";
    const outShares = matchesEqual
      ? (canUseAllShorthand
          ? "ALL"
          : participantIds.map(memberToken).join(";"))
      : Object.entries(splits).map(([id, paise]) => `${memberToken(id)}:${formatUpiDecimal(paise)}`).join(";");

    lines.push([
      "EXPENSE",
      cleanGroup,
      String(exp.title || "").trim(),
      String(exp.category || "Other").trim(),
      dateIso,
      memberToken(exp.paidByMemberId),
      formatUpiDecimal(amountPaise),
      outSplitType,
      outShares,
      String(exp.notes || "").trim()
    ].map(csvEscape).join(","));
  }
  if (activeSettlements.length > 0) {
    lines.push("# --- Reference Settlement History (not re-imported as expenses) ---");
    for (const s of activeSettlements) {
      const fromLabel = memberById[s.fromMemberId]?.name || s.fromMemberId;
      const toLabel = memberById[s.toMemberId]?.name || s.toMemberId;
      lines.push(`# SETTLEMENT | ${s.cycleId} | ${fromLabel} -> ${toLabel} | ${formatUpiDecimal(s.actualPaidPaise)} | ${s.status} | ${s.upiTxnId || ""}`);
    }
  }
  return lines.join("\n") + "\n";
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

export function parseAndValidateCsv(
  csvText,
  fallbackGroupName = "Imported Group",
  { allowMissingContacts = false, allowMultiCycle = false } = {}
) {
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
      if (!allowMissingContacts) {
        if (!email || !EMAIL_RE.test(email)) throw new Error(`Row ${lineNo} (${name}): Valid email address is required.`);
        if (phone.length < 10 || phone.length > 13) throw new Error(`Row ${lineNo} (${name}): Valid 10–13 digit mobile number is required.`);
        if (seenEmails.has(email)) throw new Error(`Row ${lineNo} (${name}): Duplicate email ${email}.`);
        if (seenPhones.has(phone)) throw new Error(`Row ${lineNo} (${name}): Duplicate mobile ${phone}.`);
      } else {
        if (email && !EMAIL_RE.test(email)) throw new Error(`Row ${lineNo} (${name}): Invalid email address '${email}'.`);
        if (email && seenEmails.has(email)) throw new Error(`Row ${lineNo} (${name}): Duplicate email ${email}.`);
        if (phone && phone.length >= 10 && phone.length <= 13 && seenPhones.has(phone)) {
          throw new Error(`Row ${lineNo} (${name}): Duplicate mobile ${phone}.`);
        }
      }
      if (email) seenEmails.add(email);
      if (phone && phone.length >= 10 && phone.length <= 13) seenPhones.add(phone);
      const slug = name.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 24) || "member";
      const member = { memberId: `csv_${slug}_${members.length + 1}`, name: name.slice(0, 80), email, phone, upiId };
      members.push(member);
      memberByKey.set(normKey(name), member);
      if (email) memberByKey.set(email, member);
    } else if (rowType === "EXPENSE") {
      expenseRaw.push({ lineNo, cols });
    } else {
      throw new Error(`Row ${lineNo}: ROW_TYPE must be MEMBER or EXPENSE (found '${col(0)}').`);
    }
  }

  if (members.length === 0) throw new Error("CSV must include at least one MEMBER row.");
  if (expenseRaw.length === 0) throw new Error("CSV must include at least one EXPENSE row.");

  let sharedCycleId = null;
  const distinctCycles = new Set();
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
    distinctCycles.add(cycleId);
    if (!sharedCycleId) sharedCycleId = cycleId;
    else if (!allowMultiCycle && sharedCycleId !== cycleId) {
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
        participants = members.filter((m) => !excluded.has(normKey(m.name)) && (!m.email || !excluded.has(m.email)));
      } else {
        const tokens = sharesRaw.split(";").map((t) => t.trim()).filter(Boolean);
        const seenIds = new Set();
        for (const tok of tokens) {
          const m = memberByKey.get(normKey(tok));
          if (!m) throw new Error(`Row ${lineNo} (${title}): Unknown participant '${tok}'.`);
          if (!seenIds.has(m.memberId)) { seenIds.add(m.memberId); participants.push(m); }
        }
      }
      if (participants.length === 0) throw new Error(`Row ${lineNo} (${title}): No participants resolved.`);
      splitSpec = {
        type: "EQUAL",
        emails: participants.map((m) => m.email),
        memberIds: participants.map((m) => m.memberId)
      };
    } else if (splitType === "EXACT") {
      const pairs = sharesRaw.split(";").map((t) => t.trim()).filter(Boolean);
      if (pairs.length === 0) throw new Error(`Row ${lineNo} (${title}): EXACT split requires 'Name:Amount;Name:Amount'.`);
      const byEmail = {};
      const byMemberId = {};
      let sum = 0;
      for (const pair of pairs) {
        const idx = pair.indexOf(":");
        if (idx === -1) throw new Error(`Row ${lineNo} (${title}): Invalid EXACT share '${pair}' (use Name:Amount).`);
        const m = memberByKey.get(normKey(pair.slice(0, idx)));
        if (!m) throw new Error(`Row ${lineNo} (${title}): Unknown participant '${pair.slice(0, idx).trim()}'.`);
        const sharePaise = parseRupeesToPaise(pair.slice(idx + 1));
        if (sharePaise === null) throw new Error(`Row ${lineNo} (${title}): Invalid share amount for ${m.name}.`);
        if (m.email) byEmail[m.email] = (byEmail[m.email] || 0) + sharePaise;
        byMemberId[m.memberId] = (byMemberId[m.memberId] || 0) + sharePaise;
        sum += sharePaise;
      }
      if (sum !== amountPaise) {
        throw new Error(`Row ${lineNo} (${title}): EXACT shares sum to ₹${(sum / 100).toFixed(2)}, expected ₹${(amountPaise / 100).toFixed(2)}.`);
      }
      splitSpec = { type: "EXACT", byEmail, byMemberId };
    } else {
      throw new Error(`Row ${lineNo} (${title}): SPLIT_TYPE must be EQUAL or EXACT (found '${splitType}').`);
    }

    expenses.push({
      rowNumber: lineNo,
      title,
      category,
      dateIso,
      cycleId,
      epochMs,
      paidByEmail: payer.email,
      paidByMemberId: payer.memberId,
      amountPaise,
      splitType,
      splitSpec,
      notes
    });
  }

  const sortedCycles = [...distinctCycles].sort();
  return {
    groupName,
    cycleId: sortedCycles[sortedCycles.length - 1] || sharedCycleId,
    distinctCycles: sortedCycles,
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

export async function importParsedCsvIntoExistingGroup(group, parsed, onProgress = () => {}) {
  const activeCycle = group.activeCycleId;
  const closedSet = new Set(group.closedCycles || []);
  for (const exp of parsed.expenses) {
    if (exp.cycleId > activeCycle) {
      throw new Error(`Row ${exp.rowNumber} (${exp.title}): date ${exp.dateIso} is in a future month (${exp.cycleId}) after active cycle ${activeCycle}.`);
    }
    if (exp.cycleId < activeCycle && !closedSet.has(exp.cycleId)) {
      throw new Error(`Row ${exp.rowNumber} (${exp.title}): date ${exp.dateIso} is in ${exp.cycleId}, while this group is on ${activeCycle}. Update dates to ${activeCycle} in the CSV, or import as a new group from Profile → Settings.`);
    }
  }

  const existingList = parsedMembers(group);
  const matchExisting = (csvMember, list) => {
    const email = String(csvMember.email || "").trim().toLowerCase();
    if (email) {
      const byEmail = list.find((m) => String(m.email || "").trim().toLowerCase() === email);
      if (byEmail) return byEmail;
    }
    const nameKey = normKey(csvMember.name);
    return list.find((m) => normKey(m.name) === nameKey) || null;
  };

  const idByCsvId = {};
  const missingMembers = [];
  for (const csvM of parsed.members) {
    const matched = matchExisting(csvM, existingList);
    if (matched) idByCsvId[csvM.memberId] = matched.memberId;
    else missingMembers.push(csvM);
  }

  if (missingMembers.length > 0) {
    for (const nm of missingMembers) {
      const phone = normPhone(nm.phone);
      if (!nm.email || !EMAIL_RE.test(nm.email) || phone.length < 10 || phone.length > 13) {
        throw new Error(`Member '${nm.name}' is not in this group and is missing a valid email/10-digit mobile number.`);
      }
      await addGroupMember(group.id, { name: nm.name, phone, email: nm.email, upiId: nm.upiId || "" });
    }
    const refreshed = await getGroupById(group.id);
    if (!refreshed) throw new Error("Could not refresh group members.");
    const refreshedList = parsedMembers(refreshed);
    for (const nm of missingMembers) {
      const matched = matchExisting(nm, refreshedList);
      if (!matched) throw new Error(`Could not resolve newly added member '${nm.name}'.`);
      idByCsvId[nm.memberId] = matched.memberId;
    }
  }

  const total = parsed.expenses.length;
  for (let i = 0; i < total; i++) {
    const exp = parsed.expenses[i];
    const paidByMemberId = idByCsvId[exp.paidByMemberId];
    if (!paidByMemberId) throw new Error(`Missing member mapping for payer on row ${exp.rowNumber} (${exp.title}).`);
    let splitsPaise = {};
    if (exp.splitSpec.type === "EQUAL") {
      const ids = (exp.splitSpec.memberIds || []).map((cid) => idByCsvId[cid]);
      if (ids.some((x) => !x)) throw new Error(`Missing participant mapping on row ${exp.rowNumber} (${exp.title}).`);
      splitsPaise = equalSplits(exp.amountPaise, ids);
    } else {
      Object.entries(exp.splitSpec.byMemberId || {}).forEach(([cid, paise]) => {
        const realId = idByCsvId[cid];
        if (!realId) throw new Error(`Missing split participant mapping on row ${exp.rowNumber} (${exp.title}).`);
        splitsPaise[realId] = (splitsPaise[realId] || 0) + paise;
      });
    }
    await createExpense(group.id, {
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
  return total;
}
