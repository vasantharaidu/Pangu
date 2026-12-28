import { assertEquals, assertThrows } from "https://deno.land/std@0.224.0/assert/mod.ts";
import {
  firestoreFields,
  handleRequest,
  isAuthorizedActiveMember,
  isUnregisteredFcmError,
  simplifyDebts,
} from "./index.ts";

Deno.test("decodes Firestore maps and arrays", () => {
  assertEquals(firestoreFields({
    title: { stringValue: "Pangu" },
    amount: { integerValue: "1250" },
    active: { booleanValue: true },
    tags: { arrayValue: { values: [{ stringValue: "one" }, { stringValue: "two" }] } },
  }), { title: "Pangu", amount: 1250, active: true, tags: ["one", "two"] });
});

Deno.test("simplifies balances into exact debtor-to-creditor transfers", () => {
  assertEquals(simplifyDebts({ alice: -700, bob: -300, carol: 600, dave: 400 }), [
    { fromMemberId: "alice", toMemberId: "carol", amountPaise: 600 },
    { fromMemberId: "alice", toMemberId: "dave", amountPaise: 100 },
    { fromMemberId: "bob", toMemberId: "dave", amountPaise: 300 },
  ]);
});

Deno.test("rejects balances that do not sum to zero", () => {
  assertThrows(() => simplifyDebts({ alice: -100, bob: 90 }), Error, "balances must sum to zero");
});

Deno.test("allows only active non-archived members of that specific group", () => {
  const group = {
    archived: false,
    createdBy: "owner",
    memberUids: ["owner", "alice", "removed"],
    members: {
      m1: { uid: "owner", active: true },
      m2: { uid: "alice", active: true },
      m3: { uid: "removed", active: false },
    },
  };
  assertEquals(isAuthorizedActiveMember(group, "alice"), true);
  assertEquals(isAuthorizedActiveMember(group, "owner"), true);
  assertEquals(isAuthorizedActiveMember(group, "removed"), false);
  assertEquals(isAuthorizedActiveMember(group, "outsider"), false);
  assertEquals(isAuthorizedActiveMember({ ...group, archived: true }, "alice"), false);
});

Deno.test("detects stale unregistered FCM tokens for automatic cleanup", () => {
  assertEquals(isUnregisteredFcmError(404, "{}"), true);
  assertEquals(isUnregisteredFcmError(400, JSON.stringify({ error: { details: [{ errorCode: "UNREGISTERED" }] } })), true);
  assertEquals(isUnregisteredFcmError(500, "{}"), false);
});

Deno.test("rejects unknown route, wrong method, and untrusted CORS preflight", async () => {
  assertEquals((await handleRequest(new Request("https://test.invalid/other"))).status, 404);
  assertEquals((await handleRequest(new Request("https://test.invalid/notify-group-message", { method: "GET" }))).status, 405);
  assertEquals((await handleRequest(new Request("https://test.invalid/functions/v1/notify-group-message", { method: "GET" }))).status, 405);
  assertEquals((await handleRequest(new Request("https://test.invalid/notify-group-message", {
    method: "OPTIONS", headers: { origin: "https://evil.invalid" },
  }))).status, 403);
  const okCors = await handleRequest(new Request("https://test.invalid/notify-group-message", {
    method: "OPTIONS", headers: { origin: "https://ourpangu.web.app" },
  }));
  assertEquals(okCors.status, 204);
  assertEquals(okCors.headers.get("access-control-allow-origin"), "https://ourpangu.web.app");
});

Deno.test("requires bearer authentication and validates identifiers before external calls", async () => {
  const missing = await handleRequest(new Request("https://test.invalid/notify-group-message", {
    method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ groupId: "g", messageId: "m" }),
  }));
  assertEquals(missing.status, 401);
  const malformed = await handleRequest(new Request("https://test.invalid/notify-group-message", {
    method: "POST", headers: { authorization: "Bearer dummy" }, body: JSON.stringify({ groupId: "../bad", messageId: "m" }),
  }));
  assertEquals(malformed.status, 400);
});
