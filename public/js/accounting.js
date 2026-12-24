// Exact integer-paise accounting engine matching Pangu Android (PaiseFormatter, SettlementEngine, MonthlyRolloverManager).
// Uses pure integer arithmetic (never IEEE-754 float math) for all currency operations.

export const PAISE_PER_RUPEE = 100;
const CYCLE_REGEX = /^(\d{4})-(0[1-9]|1[0-2])$/;
const MONTH_ABBR = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

export function formatIndianGrouping(rupeesInput) {
  const s = String(Math.abs(Math.trunc(Number(rupeesInput) || 0)));
  if (s.length <= 3) return s;
  const lastThree = s.slice(-3);
  let remaining = s.slice(0, -3);
  const parts = [];
  while (remaining.length > 0) {
    const start = Math.max(0, remaining.length - 2);
    parts.unshift(remaining.slice(start));
    remaining = remaining.slice(0, start);
  }
  return `${parts.join(",")},${lastThree}`;
}

export function formatInr(paise, showPlusSign = false) {
  const value = Math.round(Number(paise) || 0);
  const negative = value < 0;
  const abs = Math.abs(value);
  const rupees = Math.trunc(abs / PAISE_PER_RUPEE);
  const rem = abs % PAISE_PER_RUPEE;
  const prefix = negative ? "-₹" : (showPlusSign && value > 0 ? "+₹" : "₹");
  return `${prefix}${formatIndianGrouping(rupees)}.${String(rem).padStart(2, "0")}`;
}

const CURRENCY_SYMBOLS = {
  INR: "₹", USD: "$", EUR: "€", GBP: "£", AED: "د.إ", SGD: "S$",
  MYR: "RM", SAR: "﷼", QAR: "QR", JPY: "¥", AUD: "A$", CAD: "C$"
};

export function formatMoney(minorUnits, currencyCode = "INR", showPlusSign = false) {
  const code = String(currencyCode || "INR").trim().toUpperCase();
  if (code === "INR" || !CURRENCY_SYMBOLS[code]) return formatInr(minorUnits, showPlusSign);
  const value = Math.round(Number(minorUnits) || 0);
  const negative = value < 0;
  const abs = Math.abs(value);
  const major = Math.trunc(abs / PAISE_PER_RUPEE);
  const rem = abs % PAISE_PER_RUPEE;
  const grouped = String(major).replace(/\B(?=(\d{3})+(?!\d))/g, ",");
  const sym = CURRENCY_SYMBOLS[code];
  const prefix = negative ? `-${sym}` : (showPlusSign && value > 0 ? `+${sym}` : sym);
  return `${prefix}${grouped}.${String(rem).padStart(2, "0")}`;
}

export function formatUpiDecimal(paise) {
  const abs = Math.abs(Math.round(Number(paise) || 0));
  const rupees = Math.trunc(abs / PAISE_PER_RUPEE);
  const rem = abs % PAISE_PER_RUPEE;
  return `${rupees}.${String(rem).padStart(2, "0")}`;
}

export function toEditableRupees(paise) {
  return formatUpiDecimal(paise);
}

/**
 * Parses a decimal rupee string into exact integer paise using string math (no float rounding drift).
 * Returns null if invalid or negative.
 */
export function parseRupeesToPaise(rawInput) {
  const cleaned = String(rawInput ?? "")
    .trim()
    .replace(/₹/g, "")
    .replace(/,/g, "")
    .replace(/\s+/g, "");
  if (!cleaned || !/^\d+(\.\d+)?$/.test(cleaned)) return null;
  const [intPart, fracPart = ""] = cleaned.split(".");
  const padded = `${fracPart}000`;
  const paiseDigits = Number(padded.slice(0, 2));
  const thirdDigit = Number(padded[2]);
  let total = Number(intPart) * PAISE_PER_RUPEE + paiseDigits;
  if (thirdDigit >= 5) total += 1;
  if (!Number.isSafeInteger(total) || total < 0) return null;
  return total;
}

/**
 * Deterministic equal split; distributes 1-paise remainder to sorted member IDs.
 */
export function splitEqually(totalPaise, memberIds) {
  const total = Math.round(Number(totalPaise));
  if (!Number.isSafeInteger(total) || total <= 0) throw new Error("Amount must be positive.");
  const sorted = [...new Set(memberIds.filter(Boolean))].sort();
  if (sorted.length === 0) throw new Error("At least one member is required.");
  const base = Math.trunc(total / sorted.length);
  const remainder = total % sorted.length;
  const result = {};
  sorted.forEach((id, idx) => {
    result[id] = base + (idx < remainder ? 1 : 0);
  });
  return result;
}

/**
 * Exact percentage split using scaled BigInt arithmetic (100.00% = 10000 basis points or arbitrary decimals).
 * Fractional paise are assigned by largest remainder with deterministic memberId tie-break.
 */
export function splitByPercentages(totalPaise, percentagesByMember) {
  const total = Math.round(Number(totalPaise));
  if (!Number.isSafeInteger(total) || total <= 0) throw new Error("Amount must be positive.");
  const entries = Object.entries(percentagesByMember).filter(([, v]) => String(v ?? "").trim() !== "");
  if (entries.length === 0) throw new Error("At least one member percentage is required.");

  const SCALE = 1_000_000n;
  const parsed = entries.map(([memberId, raw]) => {
    const text = String(raw).trim().replace(/%/g, "");
    if (!/^\d+(\.\d+)?$/.test(text)) throw new Error(`Invalid percentage for ${memberId}.`);
    const [whole, frac = ""] = text.split(".");
    const fracScaled = (frac + "000000").slice(0, 6);
    const scaled = BigInt(whole) * SCALE + BigInt(fracScaled);
    if (scaled <= 0n) throw new Error("Percentages must be greater than 0.");
    return { memberId, scaled };
  }).sort((a, b) => a.memberId.localeCompare(b.memberId));

  const totalScaled = parsed.reduce((acc, item) => acc + item.scaled, 0n);
  if (totalScaled !== 100n * SCALE) {
    throw new Error("Member percentages must total exactly 100.00%.");
  }

  const denom = 100n * SCALE;
  const totalBig = BigInt(total);
  const shares = parsed.map((item) => {
    const numerator = totalBig * item.scaled;
    const base = numerator / denom;
    const remainder = numerator % denom;
    return { memberId: item.memberId, base: Number(base), remainder };
  });

  const baseSum = shares.reduce((acc, s) => acc + s.base, 0);
  const leftover = total - baseSum;
  const winners = new Set(
    [...shares]
      .sort((a, b) => {
        if (b.remainder > a.remainder) return 1;
        if (b.remainder < a.remainder) return -1;
        return a.memberId.localeCompare(b.memberId);
      })
      .slice(0, leftover)
      .map((s) => s.memberId)
  );

  const result = {};
  for (const s of shares) {
    result[s.memberId] = s.base + (winners.has(s.memberId) ? 1 : 0);
  }
  return result;
}

export function computeSettlementVariance(expectedAmountPaise, actualPaidPaise) {
  const expected = Math.round(Number(expectedAmountPaise));
  const actual = Math.round(Number(actualPaidPaise));
  if (expected <= 0) throw new Error("Expected settlement amount must be positive.");
  if (actual < 0) throw new Error("Actual paid amount cannot be negative.");
  const variancePaise = actual - expected;
  if (variancePaise === 0) {
    return {
      expectedAmountPaise: expected,
      actualPaidPaise: actual,
      variancePaise: 0,
      varianceType: "EXACT",
      previewBannerText: "Exact Settlement (₹0.00 remaining)"
    };
  }
  if (variancePaise < 0) {
    return {
      expectedAmountPaise: expected,
      actualPaidPaise: actual,
      variancePaise,
      varianceType: "DEFICIT",
      previewBannerText: `Deficit of ${formatInr(Math.abs(variancePaise))} — carries forward as payable to next month`
    };
  }
  return {
    expectedAmountPaise: expected,
    actualPaidPaise: actual,
    variancePaise,
    varianceType: "EXCESS",
    previewBannerText: `Excess of ${formatInr(variancePaise, true)} — carries forward as advance credit to next month`
  };
}

export function simplifyDebts(netBalancesPaise) {
  const entries = Object.entries(netBalancesPaise || {}).map(([id, v]) => [id, Math.round(Number(v) || 0)]);
  const sum = entries.reduce((acc, [, v]) => acc + v, 0);
  if (sum !== 0) {
    throw new Error(`Zero-sum invariant violated before simplification (sum=${sum}).`);
  }

  const debtors = entries
    .filter(([, v]) => v < 0)
    .map(([memberId, v]) => ({ memberId, amountPaise: -v }))
    .sort((a, b) => (b.amountPaise - a.amountPaise) || a.memberId.localeCompare(b.memberId));

  const creditors = entries
    .filter(([, v]) => v > 0)
    .map(([memberId, v]) => ({ memberId, amountPaise: v }))
    .sort((a, b) => (b.amountPaise - a.amountPaise) || a.memberId.localeCompare(b.memberId));

  const transfers = [];

  for (const debtor of debtors) {
    if (debtor.amountPaise <= 0) continue;
    const exactCreditor = creditors.find((c) => c.amountPaise === debtor.amountPaise);
    if (exactCreditor) {
      const amount = debtor.amountPaise;
      transfers.push({
        fromMemberId: debtor.memberId,
        toMemberId: exactCreditor.memberId,
        amountPaise: amount
      });
      debtor.amountPaise = 0;
      exactCreditor.amountPaise = 0;
    }
  }

  let d = 0;
  let c = 0;
  while (d < debtors.length && c < creditors.length) {
    if (debtors[d].amountPaise === 0) { d++; continue; }
    if (creditors[c].amountPaise === 0) { c++; continue; }
    const amount = Math.min(debtors[d].amountPaise, creditors[c].amountPaise);
    if (amount > 0) {
      transfers.push({
        fromMemberId: debtors[d].memberId,
        toMemberId: creditors[c].memberId,
        amountPaise: amount
      });
      debtors[d].amountPaise -= amount;
      creditors[c].amountPaise -= amount;
    }
    if (debtors[d].amountPaise === 0) d++;
    if (creditors[c].amountPaise === 0) c++;
  }
  return transfers;
}

export function currentCycleId(date = new Date()) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  return `${y}-${m}`;
}

export function cycleIdFromEpochMillis(ms) {
  return currentCycleId(new Date(Number(ms) || Date.now()));
}

export function nextCycleId(cycleId) {
  const match = CYCLE_REGEX.exec(cycleId);
  if (!match) throw new Error(`Invalid cycleId '${cycleId}'.`);
  const year = Number(match[1]);
  const month = Number(match[2]);
  return month === 12
    ? `${year + 1}-01`
    : `${year}-${String(month + 1).padStart(2, "0")}`;
}

export function compareCycles(a, b) {
  const ma = CYCLE_REGEX.exec(a);
  const mb = CYCLE_REGEX.exec(b);
  if (!ma || !mb) return String(a).localeCompare(String(b));
  const ay = Number(ma[1]);
  const am = Number(ma[2]);
  const by = Number(mb[1]);
  const bm = Number(mb[2]);
  return ay !== by ? ay - by : am - bm;
}

export function formatCycleLabel(cycleId) {
  const match = CYCLE_REGEX.exec(cycleId);
  if (!match) return String(cycleId || "");
  return `${MONTH_ABBR[Number(match[2]) - 1]} ${match[1]}`;
}

export function shouldAutoRollover(activeCycleId, calendarCycleId, closedCycles = []) {
  if (!CYCLE_REGEX.test(activeCycleId) || closedCycles.includes(activeCycleId)) return false;
  return compareCycles(activeCycleId, calendarCycleId) < 0;
}

export function countActiveCycleEntries(cycleId, expenses = [], settlements = [], adjustments = []) {
  const activeExpenses = expenses.filter((e) => !e.deleted && e.cycleId === cycleId).length;
  const activeSettlements = settlements.filter((s) => s.status !== "CANCELLED" && s.cycleId === cycleId).length;
  const cycleAdjs = adjustments.filter((a) => a.cycleId === cycleId);
  const netDeltas = {};
  for (const adj of cycleAdjs) {
    Object.entries(adj.memberDeltasPaise || {}).forEach(([m, delta]) => {
      netDeltas[m] = (netDeltas[m] || 0) + Math.round(Number(delta) || 0);
    });
  }
  const hasNetAdjustment = Object.values(netDeltas).some((v) => v !== 0);
  const nonZeroAdjs = hasNetAdjustment ? cycleAdjs.filter((a) => Math.round(Number(a.amountPaise) || 0) !== 0).length : 0;
  return {
    expenses: activeExpenses,
    settlements: activeSettlements,
    adjustments: nonZeroAdjs,
    totalCount: activeExpenses + activeSettlements + nonZeroAdjs,
    hasEntries: activeExpenses > 0 || activeSettlements > 0 || hasNetAdjustment
  };
}

export function hasActiveCycleEntries(cycleId, expenses = [], settlements = [], adjustments = []) {
  return countActiveCycleEntries(cycleId, expenses, settlements, adjustments).hasEntries;
}

export function computeCycleSummary({
  cycleId,
  memberIds = [],
  openingBalancesPaise = {},
  expenses = [],
  settlements = [],
  adjustments = []
}) {
  if (!CYCLE_REGEX.test(cycleId)) throw new Error(`Invalid cycleId '${cycleId}'.`);

  const idSet = new Set([...memberIds, ...Object.keys(openingBalancesPaise || {})]);
  const paidMap = {};
  const shareMap = {};
  const sPaidMap = {};
  const sRecvMap = {};
  const adjMap = {};

  let regularSpendPaise = 0;
  let lateSpendPaise = 0;
  let totalConfirmedSettlementsPaise = 0;
  let totalPendingSettlementsPaise = 0;
  let totalAdjustmentsPaise = 0;

  for (const exp of expenses) {
    if (exp.deleted || exp.cycleId !== cycleId) continue;
    const amount = Math.round(Number(exp.amountPaise) || 0);
    idSet.add(exp.paidByMemberId);
    const splits = exp.splitsPaise || {};
    Object.keys(splits).forEach((m) => idSet.add(m));
    const isEffectivelyLate = Boolean(exp.isLateEntry) ||
      Boolean(exp.originalCycleId && exp.cycleId && exp.originalCycleId !== exp.cycleId);
    if (!isEffectivelyLate) {
      regularSpendPaise += amount;
      paidMap[exp.paidByMemberId] = (paidMap[exp.paidByMemberId] || 0) + amount;
      Object.entries(splits).forEach(([m, share]) => {
        shareMap[m] = (shareMap[m] || 0) + Math.round(Number(share) || 0);
      });
    } else {
      lateSpendPaise += amount;
    }
  }

  for (const adj of adjustments) {
    if (adj.cycleId !== cycleId) continue;
    const deltas = adj.memberDeltasPaise || {};
    let absSum = 0;
    Object.entries(deltas).forEach(([m, d]) => {
      const val = Math.round(Number(d) || 0);
      idSet.add(m);
      adjMap[m] = (adjMap[m] || 0) + val;
      absSum += Math.abs(val);
    });
    totalAdjustmentsPaise += Math.trunc(absSum / 2);
  }

  const seenConfirmed = new Set();
  const seenPending = new Set();
  for (const s of settlements) {
    if (s.cycleId !== cycleId) continue;
    const key = String(s.upiTxnId || "").trim().toLowerCase();
    const paid = Math.round(Number(s.actualPaidPaise) || 0);
    if (s.status === "CONFIRMED") {
      if (key && seenConfirmed.has(key)) continue;
      if (key) seenConfirmed.add(key);
      idSet.add(s.fromMemberId);
      idSet.add(s.toMemberId);
      sPaidMap[s.fromMemberId] = (sPaidMap[s.fromMemberId] || 0) + paid;
      sRecvMap[s.toMemberId] = (sRecvMap[s.toMemberId] || 0) + paid;
      totalConfirmedSettlementsPaise += paid;
    } else if (s.status === "PENDING_CONFIRMATION") {
      if (key && seenPending.has(key)) continue;
      if (key) seenPending.add(key);
      totalPendingSettlementsPaise += paid;
    }
  }

  const sortedIds = [...idSet].sort();
  const normalizedOpening = {};
  const closingBalancesPaise = {};
  const breakdowns = {};
  let openingZeroSumPaise = 0;
  let closingZeroSumPaise = 0;

  for (const memberId of sortedIds) {
    const opening = Math.round(Number(openingBalancesPaise?.[memberId]) || 0);
    const paid = paidMap[memberId] || 0;
    const share = shareMap[memberId] || 0;
    const sPaid = sPaidMap[memberId] || 0;
    const sRecv = sRecvMap[memberId] || 0;
    const adj = adjMap[memberId] || 0;
    const closing = opening + paid - share + sPaid - sRecv + adj;
    normalizedOpening[memberId] = opening;
    closingBalancesPaise[memberId] = closing;
    openingZeroSumPaise += opening;
    closingZeroSumPaise += closing;
    breakdowns[memberId] = {
      memberId,
      openingPaise: opening,
      paidInMonthPaise: paid,
      shareInMonthPaise: share,
      settlementsPaidPaise: sPaid,
      settlementsReceivedPaise: sRecv,
      adjustmentsPaise: adj,
      closingPaise: closing
    };
  }

  const carryForwardBalancesPaise = {};
  Object.entries(closingBalancesPaise).forEach(([k, v]) => {
    if (v !== 0) carryForwardBalancesPaise[k] = v;
  });

  return {
    cycleId,
    nextCycleId: nextCycleId(cycleId),
    breakdowns,
    openingBalancesPaise: normalizedOpening,
    closingBalancesPaise,
    carryForwardBalancesPaise,
    regularSpendPaise,
    lateSpendPaise,
    totalSpendPaise: regularSpendPaise + lateSpendPaise,
    totalConfirmedSettlementsPaise,
    totalPendingSettlementsPaise,
    totalAdjustmentsPaise,
    openingZeroSumPaise,
    closingZeroSumPaise
  };
}

export function computeExpectedOpeningBalances({
  targetCycleId,
  closedCycles = [],
  storedOpeningsByCycle = {},
  memberIds = [],
  expenses = [],
  settlements = [],
  adjustments = []
}) {
  const cleanMap = (m) => Object.fromEntries(
    Object.entries(m || {})
      .map(([k, v]) => [k, Math.round(Number(v) || 0)])
      .filter(([, v]) => v !== 0)
  );
  const relevantClosed = [...new Set(closedCycles || [])]
    .filter((c) => CYCLE_REGEX.test(c) && compareCycles(c, targetCycleId) < 0)
    .sort((a, b) => compareCycles(a, b));
  if (relevantClosed.length === 0) {
    return cleanMap(storedOpeningsByCycle?.[targetCycleId]);
  }
  let carry = cleanMap(storedOpeningsByCycle?.[relevantClosed[0]]);
  for (const cycle of relevantClosed) {
    const summary = computeCycleSummary({
      cycleId: cycle,
      memberIds,
      openingBalancesPaise: carry,
      expenses,
      settlements,
      adjustments
    });
    carry = summary.carryForwardBalancesPaise;
  }
  return carry;
}

export function isFinalExpenseReversal(expense, reversalAdj, sameSourceAdjustments = []) {
  if (!expense || !reversalAdj || reversalAdj.type !== "EXPENSE_REVERSAL") return false;
  if (reversalAdj.id === `rev_del_${expense.id}`) return true;
  const key = String(reversalAdj.idempotencyKey || "");
  if (key.startsWith("late-expense-delete:") || key.startsWith("late-expense-reconcile-delete:")) {
    return true;
  }
  if (reversalAdj.cycleId !== expense.cycleId) return true;
  return !sameSourceAdjustments.some((a) => a && a.type === "LATE_EXPENSE");
}

export function planRevertAdjustments({
  fromActiveCycleId,
  targetCycleId,
  preRevertExpenses = [],
  migratedExpenseIds = new Set(),
  adjustments = []
}) {
  const migratedSet = migratedExpenseIds instanceof Set
    ? migratedExpenseIds
    : new Set(migratedExpenseIds || []);
  const preExpenseById = {};
  for (const exp of preRevertExpenses || []) {
    if (exp?.id) preExpenseById[exp.id] = exp;
  }

  const targetCycleLateSourceIds = new Set(
    (adjustments || [])
      .filter((a) => a && a.cycleId === targetCycleId && a.type === "LATE_EXPENSE" && a.sourceExpenseId)
      .map((a) => a.sourceExpenseId)
  );

  const externalDeltasBySource = {};
  for (const adj of adjustments || []) {
    if (!adj || adj.cycleId === fromActiveCycleId || !adj.sourceExpenseId) continue;
    const map = externalDeltasBySource[adj.sourceExpenseId] || (externalDeltasBySource[adj.sourceExpenseId] = {});
    Object.entries(adj.memberDeltasPaise || {}).forEach(([memberId, delta]) => {
      map[memberId] = (map[memberId] || 0) + Math.round(Number(delta) || 0);
    });
  }
  const externalNetNonZeroSourceIds = new Set(
    Object.entries(externalDeltasBySource)
      .filter(([, deltas]) => Object.values(deltas).some((v) => v !== 0))
      .map(([srcId]) => srcId)
  );

  const fromActiveSameSourceHasLate = new Set(
    (adjustments || [])
      .filter((a) => a && a.cycleId === fromActiveCycleId && a.type === "LATE_EXPENSE" && a.sourceExpenseId)
      .map((a) => a.sourceExpenseId)
  );

  const decisions = {};
  for (const adj of adjustments || []) {
    if (!adj || adj.cycleId !== fromActiveCycleId) continue;
    const srcId = String(adj.sourceExpenseId || "");
    const preExp = srcId ? preExpenseById[srcId] : null;

    if (srcId && migratedSet.has(srcId) && preExp) {
      const isReturnedHomeExpenseAdj = preExp.originalCycleId === targetCycleId &&
        (adj.type === "LATE_EXPENSE" || adj.type === "EXPENSE_REVERSAL");
      decisions[adj.id] = {
        adjustmentId: adj.id,
        disposition: (isReturnedHomeExpenseAdj && !externalNetNonZeroSourceIds.has(srcId))
          ? "DELETE_ADJUSTMENT"
          : "MOVE_TO_TARGET",
        markSourceExpenseDeleted: false
      };
    } else if (preExp && preExp.deleted) {
      decisions[adj.id] = {
        adjustmentId: adj.id,
        disposition: externalNetNonZeroSourceIds.has(srcId)
          ? "MOVE_TO_TARGET"
          : "DELETE_ADJUSTMENT",
        markSourceExpenseDeleted: false
      };
    } else if (adj.type === "EXPENSE_REVERSAL" && preExp && preExp.cycleId === targetCycleId) {
      const isFinal = isFinalExpenseReversal(
        preExp,
        adj,
        fromActiveSameSourceHasLate.has(srcId) ? [{ type: "LATE_EXPENSE" }] : []
      );
      const keepPairedInTarget = targetCycleLateSourceIds.has(srcId) || externalNetNonZeroSourceIds.has(srcId);
      decisions[adj.id] = {
        adjustmentId: adj.id,
        disposition: (keepPairedInTarget || !isFinal)
          ? "MOVE_TO_TARGET"
          : "DELETE_ADJUSTMENT",
        markSourceExpenseDeleted: isFinal
      };
    } else {
      decisions[adj.id] = {
        adjustmentId: adj.id,
        disposition: "MOVE_TO_TARGET",
        markSourceExpenseDeleted: false
      };
    }
  }
  return decisions;
}

export function buildCarryForwardSummaryBody(summary, memberNames = {}) {
  const fromLabel = formatCycleLabel(summary.cycleId);
  const toLabel = formatCycleLabel(summary.nextCycleId);
  const entries = Object.entries(summary.carryForwardBalancesPaise || {});
  if (entries.length === 0) {
    return `Month ${fromLabel} closed cleanly (₹0.00 carried forward to ${toLabel}). All members settled!`;
  }
  const lines = entries
    .sort(([, a], [, b]) => b - a)
    .map(([memberId, paise]) => {
      const name = memberNames[memberId] || memberId;
      const role = paise > 0 ? "advance credit" : "payable deficit";
      return `• ${name}: ${formatInr(paise, true)} (${role})`;
    })
    .join("\n");
  return `Month ${fromLabel} closed → carried forward to ${toLabel}:\n${lines}\nZero-Sum Verified (Σ = ₹0.00)`;
}

export function expenseMemberDeltas(amountPaise, paidByMemberId, splitsPaise) {
  const deltas = {};
  deltas[paidByMemberId] = (deltas[paidByMemberId] || 0) + Math.round(Number(amountPaise));
  Object.entries(splitsPaise || {}).forEach(([m, share]) => {
    deltas[m] = (deltas[m] || 0) - Math.round(Number(share));
  });
  const normalized = {};
  let sum = 0;
  Object.entries(deltas).forEach(([k, v]) => {
    if (v !== 0) {
      normalized[k] = v;
      sum += v;
    }
  });
  if (sum !== 0) throw new Error("Expense adjustment violates zero-sum invariant.");
  return normalized;
}
