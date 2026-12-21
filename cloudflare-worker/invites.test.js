import test from "node:test";
import assert from "node:assert/strict";
import { handleInviteRequest } from "./invites.js";
import { firestoreFields } from "./worker.js";

async function invoke(path, options = {}, env = {}) {
  return handleInviteRequest(
    new Request(`https://pangu-api.example${path}`, options),
    env
  );
}

test("leaves unrelated Worker routes to the existing router", async () => {
  assert.equal(await invoke("/notify-group-message"), null);
  assert.equal(await invoke("/other"), null);
});

test("requires POST for invitation endpoints", async () => {
  const response = await invoke("/create-group-invite", { method: "GET" });
  assert.equal(response.status, 405);
});

test("requires a Firebase bearer token", async () => {
  const response = await invoke("/create-group-invite", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ groupId: "group_123" }),
  });
  assert.equal(response.status, 401);
});

test("rejects malformed JSON", async () => {
  const response = await invoke("/claim-group-invite", {
    method: "POST",
    headers: { authorization: "Bearer test", "content-type": "application/json" },
    body: "{",
  });
  assert.equal(response.status, 400);
});

test("rejects array bodies", async () => {
  const response = await invoke("/claim-group-invite", {
    method: "POST",
    headers: { authorization: "Bearer test", "content-type": "application/json" },
    body: JSON.stringify(["group", "token"]),
  });
  assert.equal(response.status, 400);
});

test("rejects oversized declared bodies", async () => {
  const response = await invoke("/create-group-invite", {
    method: "POST",
    headers: {
      authorization: "Bearer test",
      "content-length": "8193",
    },
    body: "{}",
  });
  assert.equal(response.status, 413);
});

test("fails closed when invitation service secrets are not configured", async () => {
  const response = await invoke("/create-group-invite", {
    method: "POST",
    headers: { authorization: "Bearer test", "content-type": "application/json" },
    body: JSON.stringify({ groupId: "group_123" }),
  });
  assert.equal(response.status, 503);
  assert.deepEqual(await response.json(), { error: "Invitation service is not configured." });
});

test("decodes Firestore timestamps rather than treating them as null", () => {
  const fields = firestoreFields({
    createdAt: { timestampValue: "2026-12-21T17:00:00.000Z" },
    status: { stringValue: "ACTIVE" },
  });
  assert.equal(fields.createdAt, "2026-12-21T17:00:00.000Z");
  assert.equal(fields.status, "ACTIVE");
});
