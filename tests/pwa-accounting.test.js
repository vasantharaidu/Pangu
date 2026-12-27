import test from "node:test";
import assert from "node:assert/strict";
import {
  formatInr,
  parseRupeesToPaise,
  splitEqually,
  splitByPercentages,
  computeSettlementVariance,
  simplifyDebts,
  computeCycleSummary,
  buildCarryForwardSummaryBody,
  nextCycleId,
  countActiveCycleEntries,
  hasActiveCycleEntries,
  computeExpectedOpeningBalances,
  isFinalExpenseReversal,
  planRevertAdjustments
} from "../public/js/accounting.js";
import { parseUpiQrPayload, suggestUpiCategory } from "../public/js/upi-qr.js";
import { buildGroupEmailSubject, buildGroupEmailBody } from "../public/js/reports.js";

test("formats INR with Indian numbering grouping", () => {
  assert.equal(formatInr(12345678), "₹1,23,456.78");
  assert.equal(formatInr(-50000), "-₹500.00");
  assert.equal(formatInr(250, true), "+₹2.50");
  assert.equal(formatInr(0), "₹0.00");
});

test("parses decimal rupees to exact integer paise without float drift", () => {
  assert.equal(parseRupeesToPaise("₹1,250.50"), 125050);
  assert.equal(parseRupeesToPaise("19.99"), 1999);
  assert.equal(parseRupeesToPaise("100.005"), 10001);
  assert.equal(parseRupeesToPaise("-10"), null);
  assert.equal(parseRupeesToPaise("abc"), null);
});

test("equal split preserves zero-sum with deterministic 1-paise remainder", () => {
  const splits = splitEqually(10000, ["c", "a", "b"]);
  assert.deepEqual(splits, { a: 3334, b: 3333, c: 3333 });
  assert.equal(Object.values(splits).reduce((a, b) => a + b, 0), 10000);
});

test("percentage split uses exact BigInt largest-remainder allocation", () => {
  const splits = splitByPercentages(1000, { a: "33.33", b: "33.33", c: "33.34" });
  assert.equal(Object.values(splits).reduce((a, b) => a + b, 0), 1000);
  assert.throws(() => splitByPercentages(1000, { a: "50", b: "40" }));
});

test("settlement variance detects exact, deficit, and excess", () => {
  assert.equal(computeSettlementVariance(50000, 50000).varianceType, "EXACT");
  assert.equal(computeSettlementVariance(50000, 40000).varianceType, "DEFICIT");
  assert.equal(computeSettlementVariance(50000, 60000).varianceType, "EXCESS");
});

test("debt simplification minimizes transfers, cancels exact 1-to-1 pairs, and satisfies zero-sum", () => {
  const transfers = simplifyDebts({ alice: 15000, bob: -10000, carol: -5000 });
  assert.equal(transfers.length, 2);
  assert.deepEqual(transfers[0], { fromMemberId: "bob", toMemberId: "alice", amountPaise: 10000 });
  assert.deepEqual(transfers[1], { fromMemberId: "carol", toMemberId: "alice", amountPaise: 5000 });

  const exactPairTransfers = simplifyDebts({
    creditorA: 50000,
    creditorB: 40000,
    debtorX: -40000,
    debtorY: -30000,
    debtorZ: -20000
  });
  assert.equal(exactPairTransfers.length, 3);
  assert.deepEqual(exactPairTransfers[0], { fromMemberId: "debtorX", toMemberId: "creditorB", amountPaise: 40000 });
  assert.deepEqual(exactPairTransfers[1], { fromMemberId: "debtorY", toMemberId: "creditorA", amountPaise: 30000 });
  assert.deepEqual(exactPairTransfers[2], { fromMemberId: "debtorZ", toMemberId: "creditorA", amountPaise: 20000 });
});

test("monthly rollover summary preserves double-entry zero-sum invariant", () => {
  const summary = computeCycleSummary({
    cycleId: "2026-12",
    memberIds: ["a", "b"],
    openingBalancesPaise: { a: 0, b: 0 },
    expenses: [
      { id: "e1", cycleId: "2026-12", amountPaise: 10000, paidByMemberId: "a", splitsPaise: { a: 5000, b: 5000 }, deleted: false }
    ],
    settlements: [
      { id: "s1", cycleId: "2026-12", fromMemberId: "b", toMemberId: "a", expectedAmountPaise: 5000, actualPaidPaise: 3000, status: "CONFIRMED", upiTxnId: "UTR1" }
    ]
  });
  assert.equal(nextCycleId("2026-12"), "2027-01");
  assert.equal(summary.closingZeroSumPaise, 0);
  assert.deepEqual(summary.carryForwardBalancesPaise, { a: 2000, b: -2000 });
  const text = buildCarryForwardSummaryBody(summary, { a: "Alice", b: "Bob" });
  assert.match(text, /Zero-Sum Verified/);
});

test("parses NPCI upi://pay QR links, standalone VPAs, and rejects invalid URIs", () => {
  const full = parseUpiQrPayload("upi://pay?pa=teashop@okaxis&pn=Mazzi%20Tea+Shop&am=145.50&cu=INR&tn=Evening+tea&tr=TXN99");
  assert.equal(full.upiId, "teashop@okaxis");
  assert.equal(full.payeeName, "Mazzi Tea Shop");
  assert.equal(full.amountPaise, 14550);
  assert.equal(full.suggestedTitle, "Evening tea");
  assert.equal(suggestUpiCategory(full), "Food & Dining");
  assert.equal(full.isInr, true);

  const staticQr = parseUpiQrPayload("UPI://PAY?pa=nilgiris@hdfcbank&pn=Nilgiris%20Supermarket");
  assert.equal(staticQr.amountPaise, null);
  assert.equal(suggestUpiCategory(staticQr), "Groceries");

  const vpa = parseUpiQrPayload("Ravi@okicici");
  assert.equal(vpa.upiId, "ravi@okicici");

  assert.equal(parseUpiQrPayload("https://evil.example/?pa=a@b&am=100"), null);
  assert.equal(parseUpiQrPayload("upi://collect?pa=shop@okaxis&am=50"), null);
});

test("hasActiveCycleEntries unblocks revert when cancelled late adjustments net to zero", () => {
  const cancelledExpense = {
    id: "exp_late_1",
    cycleId: "2027-01",
    deleted: true,
    isLateEntry: true
  };
  const adjustments = [
    { id: "a1", cycleId: "2027-01", type: "LATE_EXPENSE", memberDeltasPaise: { a: 25000, b: -25000 } },
    { id: "a2", cycleId: "2027-01", type: "EXPENSE_REVERSAL", memberDeltasPaise: { a: -25000, b: 25000 } }
  ];
  assert.equal(hasActiveCycleEntries("2027-01", [cancelledExpense], [], adjustments), false);
  assert.equal(hasActiveCycleEntries("2027-01", [], [], [adjustments[1]]), true);
});

test("deleting closed-cycle expense reverses carry-forward balance in active cycle", () => {
  const decExpense = { id: "e_dec", cycleId: "2026-12", amountPaise: 100000, paidByMemberId: "a", splitsPaise: { a: 50000, b: 50000 }, deleted: false };
  const decSummary = computeCycleSummary({
    cycleId: "2026-12",
    memberIds: ["a", "b"],
    openingBalancesPaise: {},
    expenses: [decExpense],
    settlements: []
  });
  assert.deepEqual(decSummary.carryForwardBalancesPaise, { a: 50000, b: -50000 });

  const janSummary = computeCycleSummary({
    cycleId: "2027-01",
    memberIds: ["a", "b"],
    openingBalancesPaise: decSummary.carryForwardBalancesPaise,
    expenses: [decExpense],
    settlements: [],
    adjustments: [
      { id: "rev_e_dec", cycleId: "2027-01", type: "EXPENSE_REVERSAL", memberDeltasPaise: { a: -50000, b: 50000 } }
    ]
  });
  assert.deepEqual(janSummary.closingBalancesPaise, { a: 0, b: 0 });
  assert.deepEqual(janSummary.carryForwardBalancesPaise, {});
});

test("countActiveCycleEntries counts active expenses, settlements and non-zero adjustments", () => {
  const counts = countActiveCycleEntries(
    "2027-01",
    [
      { id: "e1", cycleId: "2027-01", deleted: false },
      { id: "e2", cycleId: "2027-01", deleted: true }
    ],
    [
      { id: "s1", cycleId: "2027-01", status: "CONFIRMED" },
      { id: "s2", cycleId: "2027-01", status: "CANCELLED" }
    ],
    [
      { id: "adj1", cycleId: "2027-01", amountPaise: 300000, memberDeltasPaise: { a: -150000, b: 150000 } }
    ]
  );
  assert.equal(counts.expenses, 1);
  assert.equal(counts.settlements, 1);
  assert.equal(counts.adjustments, 1);
  assert.equal(counts.totalCount, 3);
  assert.equal(counts.hasEntries, true);
});

test("Dec -> Jan -> Feb carry-forward stays balanced when Dec expense is reversed in Jan", () => {
  const decExp = {
    id: "e_dec",
    cycleId: "2026-12",
    amountPaise: 300000,
    paidByMemberId: "a",
    splitsPaise: { a: 150000, b: 150000 },
    deleted: false
  };
  const decSummary = computeCycleSummary({
    cycleId: "2026-12",
    memberIds: ["a", "b"],
    openingBalancesPaise: {},
    expenses: [decExp],
    settlements: []
  });
  const janReversal = {
    id: "adj_rev",
    cycleId: "2027-01",
    type: "EXPENSE_REVERSAL",
    memberDeltasPaise: { a: -150000, b: 150000 }
  };
  const janSummary = computeCycleSummary({
    cycleId: "2027-01",
    memberIds: ["a", "b"],
    openingBalancesPaise: decSummary.carryForwardBalancesPaise,
    expenses: [decExp],
    settlements: [],
    adjustments: [janReversal]
  });
  const febSummary = computeCycleSummary({
    cycleId: "2027-02",
    memberIds: ["a", "b"],
    openingBalancesPaise: janSummary.carryForwardBalancesPaise,
    expenses: [decExp],
    settlements: [],
    adjustments: [janReversal]
  });
  assert.deepEqual(janSummary.carryForwardBalancesPaise, {});
  assert.deepEqual(febSummary.closingBalancesPaise, { a: 0, b: 0 });
  assert.equal(febSummary.closingZeroSumPaise, 0);

  const expectedFebOpening = computeExpectedOpeningBalances({
    targetCycleId: "2027-02",
    closedCycles: ["2026-12", "2027-01"],
    storedOpeningsByCycle: { "2027-02": { a: 99999, b: -99999 } },
    memberIds: ["a", "b"],
    expenses: [decExp],
    settlements: [],
    adjustments: [janReversal]
  });
  assert.deepEqual(expectedFebOpening, {});
});

test("isFinalExpenseReversal distinguishes in-place edit from permanent reversal", () => {
  const openExp = { id: "e1", cycleId: "2027-01" };
  const editRev = {
    id: "adj_edit",
    cycleId: "2027-01",
    type: "EXPENSE_REVERSAL",
    idempotencyKey: "late-expense-reversal:e1:aud1"
  };
  const sameCycleLate = { id: "adj_late", cycleId: "2027-01", type: "LATE_EXPENSE" };
  assert.equal(isFinalExpenseReversal(openExp, editRev, [editRev, sameCycleLate]), false);

  const delRev = {
    id: "rev_del_e1",
    cycleId: "2027-01",
    type: "EXPENSE_REVERSAL",
    idempotencyKey: "late-expense-delete:e1:aud2"
  };
  assert.equal(isFinalExpenseReversal(openExp, delRev, [delRev, sameCycleLate]), true);
  assert.equal(
    isFinalExpenseReversal({ id: "e1", cycleId: "2026-12" }, editRev, [editRev, sameCycleLate]),
    true
  );
});

test("planRevertAdjustments deletes deleted-late orphans, protects active edited late entries, and preserves external offsets", () => {
  const orphanDecision = planRevertAdjustments({
    fromActiveCycleId: "2027-01",
    targetCycleId: "2026-12",
    preRevertExpenses: [{ id: "e_del", cycleId: "2027-01", originalCycleId: "2026-12", deleted: true }],
    migratedExpenseIds: new Set(),
    adjustments: [
      { id: "adj_orphan", cycleId: "2027-01", type: "LATE_EXPENSE", sourceExpenseId: "e_del", memberDeltasPaise: { a: 300000, b: -300000 } }
    ]
  });
  assert.equal(orphanDecision.adj_orphan.disposition, "DELETE_ADJUSTMENT");
  assert.equal(orphanDecision.adj_orphan.markSourceExpenseDeleted, false);

  const editedHomeDecisions = planRevertAdjustments({
    fromActiveCycleId: "2027-01",
    targetCycleId: "2026-12",
    preRevertExpenses: [{ id: "e_edit", cycleId: "2027-01", originalCycleId: "2026-12", deleted: false }],
    migratedExpenseIds: new Set(["e_edit"]),
    adjustments: [
      { id: "adj1", cycleId: "2027-01", type: "LATE_EXPENSE", sourceExpenseId: "e_edit", memberDeltasPaise: { a: 10000, b: -10000 } },
      { id: "adj2", cycleId: "2027-01", type: "EXPENSE_REVERSAL", sourceExpenseId: "e_edit", memberDeltasPaise: { a: -10000, b: 10000 } },
      { id: "adj3", cycleId: "2027-01", type: "LATE_EXPENSE", sourceExpenseId: "e_edit", memberDeltasPaise: { a: 15000, b: -15000 } }
    ]
  });
  for (const d of Object.values(editedHomeDecisions)) {
    assert.equal(d.disposition, "DELETE_ADJUSTMENT");
    assert.equal(d.markSourceExpenseDeleted, false);
  }

  const pairedTargetDecisions = planRevertAdjustments({
    fromActiveCycleId: "2027-01",
    targetCycleId: "2026-12",
    preRevertExpenses: [{ id: "e_dec_late", cycleId: "2026-12", originalCycleId: "2026-11", deleted: true }],
    migratedExpenseIds: new Set(),
    adjustments: [
      { id: "adj_dec", cycleId: "2026-12", type: "LATE_EXPENSE", sourceExpenseId: "e_dec_late", memberDeltasPaise: { a: 50000, b: -50000 } },
      { id: "rev_jan", cycleId: "2027-01", type: "EXPENSE_REVERSAL", sourceExpenseId: "e_dec_late", memberDeltasPaise: { a: -50000, b: 50000 } }
    ]
  });
  assert.equal(pairedTargetDecisions.rev_jan.disposition, "MOVE_TO_TARGET");
});

test("buildGroupEmailBody includes current-month data, settlement suggestions, UPI IDs, and attachments", () => {
  const detail = {
    group: {
      name: "Team Lunch",
      currency: "INR",
      members: {
        m1: { memberId: "m1", name: "Asha", email: "asha@example.com", upiId: "asha@upi", active: true },
        m2: { memberId: "m2", name: "Ravi", email: "ravi@example.com", upiId: "ravi@upi", active: true }
      }
    },
    cycleId: "2026-12",
    names: { m1: "Asha", m2: "Ravi" },
    cycleExpenses: [
      {
        id: "e1",
        cycleId: "2026-12",
        title: "Biryani Feast",
        category: "Food & Dining",
        amountPaise: 100000,
        paidByMemberId: "m1",
        splitType: "EQUAL",
        splitsPaise: { m1: 50000, m2: 50000 },
        expenseDateMillis: 1764916200000,
        deleted: false
      },
      {
        id: "e2",
        cycleId: "2026-12",
        title: "Deleted Duplicate",
        amountPaise: 99900,
        paidByMemberId: "m2",
        splitType: "EQUAL",
        splitsPaise: { m1: 49950, m2: 49950 },
        deleted: true
      }
    ],
    cycleSettlements: [],
    cycleAdjustments: [],
    summary: {
      totalSpendPaise: 100000,
      totalConfirmedSettlementsPaise: 0,
      totalPendingSettlementsPaise: 0,
      openingBalancesPaise: { m1: 0, m2: 0 },
      closingBalancesPaise: { m1: 50000, m2: -50000 },
      breakdowns: {
        m1: { memberId: "m1", openingPaise: 0, paidInMonthPaise: 100000, shareInMonthPaise: 50000, settlementsPaidPaise: 0, settlementsReceivedPaise: 0, adjustmentsPaise: 0, closingPaise: 50000 },
        m2: { memberId: "m2", openingPaise: 0, paidInMonthPaise: 0, shareInMonthPaise: 50000, settlementsPaidPaise: 0, settlementsReceivedPaise: 0, adjustmentsPaise: 0, closingPaise: -50000 }
      }
    }
  };
  const subject = buildGroupEmailSubject(detail);
  const body = buildGroupEmailBody(detail, new Date(1765000000000));

  assert.equal(subject, "Pangu Monthly Report — Team Lunch (Dec 2026)");
  assert.ok(body.includes("QUICK SUMMARY (Dec 2026)"));
  assert.ok(body.includes("₹1,000.00"));
  assert.ok(body.includes("SUGGESTED SETTLEMENTS (Who Pays Whom)"));
  assert.ok(body.includes("Ravi  →  Asha : ₹500.00"));
  assert.ok(body.includes("UPI ID: asha@upi"));
  assert.ok(body.includes("Asha — Gets back ₹500.00"));
  assert.ok(body.includes("Ravi — Owes ₹500.00"));
  assert.ok(body.includes("Biryani Feast"));
  assert.ok(!body.includes("Deleted Duplicate"));
  assert.ok(body.includes("Monthly Wrap Card (PNG"));
  assert.ok(body.includes("Excel Workbook (.xlsx)"));
  assert.ok(body.includes("Statement PDF (.pdf"));
});

