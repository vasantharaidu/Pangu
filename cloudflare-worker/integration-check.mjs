import assert from "node:assert/strict";
import { createSign, randomUUID } from "node:crypto";

const projectId = process.env.FIREBASE_PROJECT_ID;
const databaseId = (process.env.FIRESTORE_DATABASE_ID || "").trim();
const apiKey = process.env.FIREBASE_WEB_API_KEY;
const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "{}");
const workerUrl = process.env.WORKER_URL || "https://pangu-api-test.vasantharaidu.workers.dev";

assert.equal(projectId, "pangu-isolated-test", "Refusing to run outside the isolated Firebase project");
assert.equal(serviceAccount.project_id, projectId, "Service account project mismatch");
assert.ok(databaseId && apiKey && serviceAccount.client_email && serviceAccount.private_key);
assert.ok(databaseId === "(default)" || /^[a-z][a-z0-9-]{2,61}[a-z0-9]$/.test(databaseId),
  "Invalid isolated Firestore database ID; use (default) or a valid 4–63 character database ID.");
console.log("Using isolated Firestore database ID: " + databaseId);

const base64url = (value) => Buffer.from(value).toString("base64url");
async function googleAccessToken() {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 900,
  }));
  const unsigned = header + "." + payload;
  const signer = createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const assertion = unsigned + "." + signer.sign(serviceAccount.private_key, "base64url");
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  assert.equal(response.status, 200, "Google service-account token request failed");
  return (await response.json()).access_token;
}
async function expectOk(response, label) {
  if (!response.ok) throw new Error(label + " failed (HTTP " + response.status + "): " + await response.text());
  return response;
}

const root = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${encodeURIComponent(databaseId)}/documents`;
const email = `pangu-worker-smoke+${randomUUID()}@example.com`;
const groupId = "worker_smoke_" + randomUUID().replaceAll("-", "").slice(0, 20);
let idToken = "";
let uid = "";
let accessToken = "";
let invitePath = "";
let groupPath = "";
let groupCreated = false;

try {
  // Use a Firebase custom token so the test does not depend on Email/Password being enabled.
  uid = "worker-smoke-" + randomUUID();
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64url(JSON.stringify({
    iss: serviceAccount.client_email,
    sub: serviceAccount.client_email,
    aud: "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit",
    iat: now,
    exp: now + 600,
    uid,
    claims: { email, email_verified: true },
  }));
  const unsigned = header + "." + payload;
  const signer = createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const customToken = unsigned + "." + signer.sign(serviceAccount.private_key, "base64url");
  const signinResponse = await expectOk(await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=${encodeURIComponent(apiKey)}`,
    {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ token: customToken, returnSecureToken: true }),
    }
  ), "Create temporary isolated Firebase custom-token identity");
  const auth = await signinResponse.json();
  if (!auth.idToken) {
    const safeError = auth.error ? { code: auth.error.code, message: auth.error.message } : null;
    throw new Error("Firebase custom-token sign-in response missing ID token; returned keys: " + Object.keys(auth).sort().join(", ") + (safeError ? "; Firebase error: " + JSON.stringify(safeError) : ""));
  }
  // Identity Toolkit's custom-token response omits localId; retain the UID embedded in our signed custom token.
  idToken = auth.idToken;

  accessToken = await googleAccessToken();
  groupPath = `${root}/groups/${groupId}`;
  const group = {
    fields: {
      name: { stringValue: "Temporary Worker integration test" },
      archived: { booleanValue: false },
      memberUids: { arrayValue: { values: [{ stringValue: uid }] } },
      members: { mapValue: { fields: {
        mem_worker_smoke: { mapValue: { fields: {
          uid: { stringValue: uid },
          email: { stringValue: email },
          active: { booleanValue: true },
        } } },
      } } },
    },
  };
  await expectOk(await fetch(groupPath + "?currentDocument.exists=false", {
    method: "PATCH",
    headers: { authorization: "Bearer " + accessToken, "content-type": "application/json" },
    body: JSON.stringify(group),
  }), "Create temporary isolated Firestore group");
  groupCreated = true;

  const createResponse = await fetch(workerUrl + "/create-group-invite", {
    method: "POST",
    headers: { authorization: "Bearer " + idToken, "content-type": "application/json" },
    body: JSON.stringify({ groupId }),
  });
  await expectOk(createResponse, "Authenticated Worker invitation creation");
  const result = await createResponse.json();
  const inviteLink = new URL(result.inviteLink);
  assert.equal(inviteLink.searchParams.get("groupId"), groupId);
  const rawToken = inviteLink.searchParams.get("inviteToken");
  assert.match(rawToken || "", /^[A-Za-z0-9_-]{40,50}$/);
  assert.ok(Date.parse(result.expiresAt) > Date.now());

  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(rawToken));
  const tokenHash = [...new Uint8Array(hash)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
  invitePath = groupPath + "/invitations/" + tokenHash;
  const storedResponse = await expectOk(await fetch(invitePath, {
    headers: { authorization: "Bearer " + accessToken },
  }), "Read back isolated invitation record");
  const stored = await storedResponse.json();
  assert.equal(stored.fields.status.stringValue, "ACTIVE");
  assert.equal(stored.fields.groupId.stringValue, groupId);
  assert.equal(stored.fields.createdBy.stringValue, uid);
  assert.equal(stored.fields.inviteToken, undefined);
  assert.notEqual(tokenHash, rawToken);
  console.log("PASS authenticated invitation creation; isolated Firestore record verified; raw token not persisted.");
} finally {
  // Remove only this run's temporary invite, group and Auth user.
  if (accessToken && invitePath) {
    const response = await fetch(invitePath, { method: "DELETE", headers: { authorization: "Bearer " + accessToken } });
    if (!response.ok && response.status !== 404) console.error("WARN: temporary invitation cleanup returned HTTP " + response.status);
  }
  if (accessToken && groupPath && groupCreated) {
    const response = await fetch(groupPath, { method: "DELETE", headers: { authorization: "Bearer " + accessToken } });
    if (!response.ok && response.status !== 404) console.error("WARN: temporary group cleanup returned HTTP " + response.status);
  }
  if (idToken) {
    const response = await fetch(
      `https://identitytoolkit.googleapis.com/v1/accounts:delete?key=${encodeURIComponent(apiKey)}`,
      {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ idToken }),
      }
    );
    if (!response.ok) console.error("WARN: temporary Firebase Auth user cleanup returned HTTP " + response.status);
  }
}
