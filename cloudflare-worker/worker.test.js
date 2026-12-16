import test from "node:test";
import assert from "node:assert/strict";
import { simplifyDebts } from "./worker.js";

test("simplifies a debtor and creditor into one exact transfer", () => {
  assert.deepEqual(simplifyDebts({ alice: -12500, bob: 12500 }), [
    { fromMemberId: "alice", toMemberId: "bob", amountPaise: 12500 },
  ]);
});

test("splits multiple debtors across creditors without changing total", () => {
  const debts = simplifyDebts({ a: -700, b: -300, c: 600, d: 400 });
  assert.equal(debts.reduce((sum, debt) => sum + debt.amountPaise, 0), 1000);
  assert.deepEqual(debts, [
    { fromMemberId: "a", toMemberId: "c", amountPaise: 600 },
    { fromMemberId: "a", toMemberId: "d", amountPaise: 100 },
    { fromMemberId: "b", toMemberId: "d", amountPaise: 300 },
  ]);
});

test("rejects non-zero-sum group balances", () => {
  assert.throws(() => simplifyDebts({ alice: -100, bob: 90 }), /must sum to zero/);
});

test("returns no debts when every member is settled", () => {
  assert.deepEqual(simplifyDebts({ alice: 0, bob: 0 }), []);
});
