import test from "node:test";
import assert from "node:assert/strict";
import worker, { simplifyDebts, hasMoreFirestorePages, buildNeedsReviewFields, isWithinFreeTierDispatchLimits, FREE_TIER_MAX_RECIPIENTS, FREE_TIER_MAX_TOKENS } from "./worker.js";

test("records interrupted dispatches as requiring manual review without implying safe retry", () => {\n  const fields = buildNeedsReviewFields(new Error("FCM connection interrupted"));\n  assert.equal(fields.status.stringValue, "NEEDS_REVIEW");\n  assert.equal(fields.recoveryReason.stringValue, "FCM connection interrupted");\n  assert.equal(typeof fields.updatedAt.timestampValue, "string");\n  assert.equal(buildNeedsReviewFields("unknown").status.stringValue, "NEEDS_REVIEW");\n});\n\ntest("detects additional Firestore token pages so dispatch can fail closed", () => {
  assert.equal(hasMoreFirestorePages({ documents: [] }), false);
  assert.equal(hasMoreFirestorePages({ nextPageToken: "" }), false);
  assert.equal(hasMoreFirestorePages({ nextPageToken: "cursor-2" }), true);
  assert.equal(hasMoreFirestorePages(null), false);
});

test("accepts dispatch sizes within the conservative Workers Free request budget", () => {
  assert.equal(isWithinFreeTierDispatchLimits(1, 1), true);
  assert.equal(isWithinFreeTierDispatchLimits(FREE_TIER_MAX_RECIPIENTS, FREE_TIER_MAX_TOKENS), true);
});

test("rejects recipient and device-token counts that could exceed the Free subrequest budget", () => {
  assert.equal(isWithinFreeTierDispatchLimits(FREE_TIER_MAX_RECIPIENTS + 1, 1), false);
  assert.equal(isWithinFreeTierDispatchLimits(1, FREE_TIER_MAX_TOKENS + 1), false);
  assert.equal(isWithinFreeTierDispatchLimits(0, 0), false);
  assert.equal(isWithinFreeTierDispatchLimits(1.5, 1), false);
});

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

async function invokeWorker(path, options = {}) {
  return worker.fetch(
    new Request(`https://pangu-worker.example${path}`, options),
    {}
  );
}

test("rejects unknown routes before processing a request", async () => {
  const response = await invokeWorker("/unexpected");
  assert.equal(response.status, 404);
  assert.deepEqual(await response.json(), { error: "Not found." });
});

test("allows only POST on the notification route", async () => {
  const response = await invokeWorker("/notify-group-message", { method: "GET" });
  assert.equal(response.status, 405);
});

test("requires a bearer Firebase token", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ groupId: "group1", messageId: "message1" }),
  });
  assert.equal(response.status, 401);
});

test("rejects malformed JSON without calling external services", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: { authorization: "Bearer test-token" },
    body: "{",
  });
  assert.equal(response.status, 400);
});

test("requires a JSON object rather than an array or primitive", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: { authorization: "Bearer test-token" },
    body: JSON.stringify(["group1", "message1"]),
  });
  assert.equal(response.status, 400);
});

test("rejects malformed document identifiers before token verification", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: { authorization: "Bearer test-token" },
    body: JSON.stringify({ groupId: "../other", messageId: "message1" }),
  });
  assert.equal(response.status, 400);
});

test("rejects oversized declared request bodies", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: {
      authorization: "Bearer test-token",
      "content-length": "4097",
    },
    body: "{}",
  });
  assert.equal(response.status, 413);
});

test("rejects oversized streamed request bodies", async () => {
  const response = await invokeWorker("/notify-group-message", {
    method: "POST",
    headers: { authorization: "Bearer test-token" },
    body: "x".repeat(4097),
  });
  assert.equal(response.status, 413);
});
