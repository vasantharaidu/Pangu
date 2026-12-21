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


function firestoreString(value) { return { stringValue: value }; }
function firestoreBoolean(value) { return { booleanValue: value }; }
function firestoreMap(fields) { return { mapValue: { fields } }; }
function firestoreArray(values) {
  return { arrayValue: { values: values.map(firestoreString) } };
}
function firestoreDocument(name, fields, updateTime = "2026-12-21T18:00:00.000000Z") {
  return { name, updateTime, fields };
}

async function createMockFirebase(user, { groupDocument, invitationDocument } = {}) {
  const pair = await crypto.subtle.generateKey(
    {
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-256",
    },
    true,
    ["sign", "verify"]
  );
  const pkcs8 = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
  let binary = "";
  for (const byte of pkcs8) binary += String.fromCharCode(byte);
  const privateKey = `-----BEGIN PRIVATE KEY-----\n${btoa(binary).match(/.{1,64}/g).join("\n")}\n-----END PRIVATE KEY-----`;

  const env = {
    FIREBASE_PROJECT_ID: "pangu-isolated-test",
    FIREBASE_WEB_API_KEY: "test-web-api-key",
    FIRESTORE_DATABASE_ID: "pangu-test-db",
    FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({
      project_id: "pangu-isolated-test",
      client_email: "pangu-test-worker@pangu-isolated-test.iam.gserviceaccount.com",
      private_key: privateKey,
    }),
  };
  const requests = [];
  const previousFetch = globalThis.fetch;
  globalThis.fetch = async (input, init = {}) => {
    const url = new URL(typeof input === "string" ? input : input.url);
    requests.push({ url: url.toString(), method: init.method || "GET", body: init.body || "" });
    if (url.hostname === "identitytoolkit.googleapis.com") {
      return new Response(JSON.stringify({ users: [user] }), { status: 200 });
    }
    if (url.hostname === "oauth2.googleapis.com") {
      return new Response(JSON.stringify({ access_token: "test-google-access-token", expires_in: 3600 }), { status: 200 });
    }
    if (url.hostname === "firestore.googleapis.com") {
      if ((init.method || "GET") === "GET" && url.pathname.endsWith("/groups/group_test")) {
        return groupDocument
          ? new Response(JSON.stringify(groupDocument), { status: 200 })
          : new Response("not found", { status: 404 });
      }
      if ((init.method || "GET") === "GET" && url.pathname.includes("/invitations/")) {
        return invitationDocument
          ? new Response(JSON.stringify(invitationDocument), { status: 200 })
          : new Response("not found", { status: 404 });
      }
      if (init.method === "PATCH" && url.pathname.includes("/invitations/")) {
        return new Response("{}", { status: 200 });
      }
      if (init.method === "POST" && url.pathname.endsWith("/documents:commit")) {
        return new Response("{}", { status: 200 });
      }
    }
    throw new Error(`Unexpected test fetch: ${init.method || "GET"} ${url}`);
  };
  return {
    env,
    requests,
    restore() { globalThis.fetch = previousFetch; },
  };
}

test("creates a seven-day invite and persists only its token hash", async () => {
  const groupName = "projects/pangu-isolated-test/databases/pangu-test-db/documents/groups/group_test";
  const groupDocument = firestoreDocument(groupName, {
    archived: firestoreBoolean(false),
    memberUids: firestoreArray(["uid-inviter"]),
    members: firestoreMap({
      mem_inviter: firestoreMap({
        uid: firestoreString("uid-inviter"),
        email: firestoreString("inviter@example.test"),
        active: firestoreBoolean(true),
      }),
    }),
  });
  const mock = await createMockFirebase({
    localId: "uid-inviter",
    email: "inviter@example.test",
    emailVerified: true,
    phoneNumber: "+919876543210",
  }, { groupDocument });
  try {
    const response = await invoke("/create-group-invite", {
      method: "POST",
      headers: {
        authorization: "Bearer firebase-test-token",
        "content-type": "application/json",
      },
      body: JSON.stringify({ groupId: "group_test" }),
    }, mock.env);
    assert.equal(response.status, 200);
    const result = await response.json();
    const link = new URL(result.inviteLink);
    assert.equal(link.origin, "https://pangu-72k.pages.dev");
    assert.equal(link.pathname, "/join");
    assert.equal(link.searchParams.get("groupId"), "group_test");
    const token = link.searchParams.get("inviteToken");
    assert.match(token, /^[A-Za-z0-9_-]{40,50}$/);
    assert.ok(Date.parse(result.expiresAt) > Date.now());

    const createWrite = mock.requests.find((item) =>
      item.method === "PATCH" && item.url.includes("/invitations/")
    );
    assert.ok(createWrite);
    const hash = createWrite.url.split("/invitations/")[1].split("?")[0];
    assert.match(hash, /^[a-f0-9]{64}$/);
    assert.notEqual(hash, token);
    const stored = JSON.parse(createWrite.body).fields;
    assert.equal(stored.status.stringValue, "ACTIVE");
    assert.equal(stored.groupId.stringValue, "group_test");
    assert.equal("inviteToken" in stored, false);
  } finally {
    mock.restore();
  }
});

test("claims an invite with verified email and phone, preserving the ledger member ID model", async () => {
  const groupName = "projects/pangu-isolated-test/databases/pangu-test-db/documents/groups/group_test";
  const groupDocument = firestoreDocument(groupName, {
    archived: firestoreBoolean(false),
    memberUids: firestoreArray(["uid-existing"]),
    members: firestoreMap({
      mem_existing: firestoreMap({
        uid: firestoreString("uid-existing"),
        email: firestoreString("existing@example.test"),
        name: firestoreString("Existing member"),
        active: firestoreBoolean(true),
      }),
    }),
    memberBalancesPaise: firestoreMap({
      mem_existing: { integerValue: "12500" },
    }),
  });
  const token = "A".repeat(43);
  const hashBytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  const hash = [...new Uint8Array(hashBytes)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
  const invitationPath = `${groupName}/invitations/${hash}`;
  const invitationDocument = firestoreDocument(invitationPath, {
    groupId: firestoreString("group_test"),
    status: firestoreString("ACTIVE"),
    expiresAt: { timestampValue: new Date(Date.now() + 60 * 60 * 1000).toISOString() },
  }, "2026-12-21T18:01:00.000000Z");
  const mock = await createMockFirebase({
    localId: "uid-new-member",
    email: "new.member@example.test",
    emailVerified: true,
    phoneNumber: "+919876543210",
  }, { groupDocument, invitationDocument });
  try {
    const response = await invoke("/claim-group-invite", {
      method: "POST",
      headers: {
        authorization: "Bearer firebase-test-token",
        "content-type": "application/json",
      },
      body: JSON.stringify({
        groupId: "group_test",
        inviteToken: token,
        name: "New Member",
        phone: "+91 98765 43210",
      }),
    }, mock.env);
    assert.equal(response.status, 200);
    const result = await response.json();
    assert.equal(result.success, true);
    assert.match(result.memberId, /^mem_[a-f0-9]{12}$/);

    const commit = mock.requests.find((item) =>
      item.method === "POST" && item.url.endsWith("/documents:commit")
    );
    assert.ok(commit);
    const writes = JSON.parse(commit.body).writes;
    assert.equal(writes.length, 2);
    const groupWrite = writes.find((write) => write.update.name === groupName);
    const inviteWrite = writes.find((write) => write.update.name === invitationPath);
    assert.ok(groupWrite?.currentDocument?.updateTime);
    assert.ok(inviteWrite?.currentDocument?.updateTime);
    const encodedMembers = groupWrite.update.fields.members.mapValue.fields;
    assert.equal(encodedMembers[result.memberId].mapValue.fields.uid.stringValue, "uid-new-member");
    assert.equal(encodedMembers[result.memberId].mapValue.fields.active.booleanValue, true);
    assert.equal(groupWrite.update.fields.memberUids.arrayValue.values.some((item) => item.stringValue === "uid-new-member"), true);
    assert.equal(inviteWrite.update.fields.status.stringValue, "CLAIMED");
    assert.equal(inviteWrite.update.fields.claimedBy.stringValue, "uid-new-member");
  } finally {
    mock.restore();
  }
});


test("refreshes the verified email for an already-linked member without changing the Member ID", async () => {
  const groupName = "projects/pangu-isolated-test/databases/pangu-test-db/documents/groups/group_test";
  const groupDocument = firestoreDocument(groupName, {
    archived: firestoreBoolean(false),
    memberUids: firestoreArray(["uid-existing"]),
    members: firestoreMap({
      mem_existing: firestoreMap({
        memberId: firestoreString("mem_existing"),
        uid: firestoreString("uid-existing"),
        email: firestoreString("old-address@example.test"),
        name: firestoreString("Existing member"),
        phone: firestoreString("+919876543210"),
        active: firestoreBoolean(true),
      }),
    }),
    memberBalancesPaise: firestoreMap({ mem_existing: { integerValue: "12500" } }),
  });
  const token = "B".repeat(43);
  const hashBytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  const hash = [...new Uint8Array(hashBytes)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
  const invitationPath = `${groupName}/invitations/${hash}`;
  const invitationDocument = firestoreDocument(invitationPath, {
    groupId: firestoreString("group_test"),
    status: firestoreString("ACTIVE"),
    expiresAt: { timestampValue: new Date(Date.now() + 60 * 60 * 1000).toISOString() },
  }, "2026-12-21T18:02:00.000000Z");
  const mock = await createMockFirebase({
    localId: "uid-existing",
    email: "verified.current@example.test",
    emailVerified: true,
    phoneNumber: "+919876543210",
  }, { groupDocument, invitationDocument });
  try {
    const response = await invoke("/claim-group-invite", {
      method: "POST",
      headers: { authorization: "Bearer firebase-test-token", "content-type": "application/json" },
      body: JSON.stringify({
        groupId: "group_test", inviteToken: token,
        name: "Ignored client name", phone: "+919876543210",
      }),
    }, mock.env);
    assert.equal(response.status, 200);
    const result = await response.json();
    assert.equal(result.memberId, "mem_existing");
    const commit = mock.requests.find((item) => item.method === "POST" && item.url.endsWith("/documents:commit"));
    assert.ok(commit);
    const writes = JSON.parse(commit.body).writes;
    const groupWrite = writes.find((write) => write.update.name === groupName);
    assert.ok(groupWrite);
    const fields = groupWrite.update.fields;
    const member = fields.members.mapValue.fields.mem_existing.mapValue.fields;
    assert.equal(member.email.stringValue, "verified.current@example.test");
    assert.equal(member.name.stringValue, "Existing member");
    assert.equal(fields.memberEmails.arrayValue.values[0].stringValue, "verified.current@example.test");
    assert.equal(fields.memberBalancesPaise.mapValue.fields.mem_existing.integerValue, "12500");
    assert.equal(fields.memberUids.arrayValue.values[0].stringValue, "uid-existing");
  } finally {
    mock.restore();
  }
});
