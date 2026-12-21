import { handleInviteRequest } from "./invites.js";

/**
 * Pangu settlement push proof of concept.
 *
 * The Worker is source-controlled but is not deployed automatically by Cloudflare Pages.
 * Secure invitation endpoints are opt-in until the Android Worker URL is configured.
 */

const FIREBASE_ID_TOKEN_KEYS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
const FIREBASE_MESSAGING_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const FIRESTORE_SCOPE = "https://www.googleapis.com/auth/datastore";
const FCM_BATCH_SIZE = 20;
export const FREE_TIER_MAX_RECIPIENTS = 20;
export const FREE_TIER_MAX_TOKENS = 20;

// Cloudflare may reuse an isolate between requests. Cache public signing keys and
// short-lived Google OAuth tokens to avoid repeating RSA work on every reminder.
// These caches are best-effort only; correctness never depends on them.
let cachedFirebaseJwks = null;
let firebaseJwksExpiresAt = 0;
const importedFirebaseKeys = new Map();
let cachedGoogleAccessToken = "";
let googleAccessTokenExpiresAt = 0;
let googleAccessTokenOwner = "";

function base64UrlToBytes(value) {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - value.length % 4) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

function decodeBase64UrlJson(value) {
  return JSON.parse(new TextDecoder().decode(base64UrlToBytes(value)));
}

function encodeBase64UrlBytes(bytes) {
  let binary = "";
  for (const byte of new Uint8Array(bytes)) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function encodeBase64UrlText(value) {
  return encodeBase64UrlBytes(new TextEncoder().encode(value));
}

function firestoreValue(value) {
  if (!value || typeof value !== "object") return null;
  if ("stringValue" in value) return value.stringValue;
  if ("integerValue" in value) return Number(value.integerValue);
  if ("doubleValue" in value) return Number(value.doubleValue);
  if ("timestampValue" in value) return value.timestampValue;
  if ("booleanValue" in value) return value.booleanValue;
  if ("nullValue" in value) return null;
  if ("mapValue" in value) return firestoreFields(value.mapValue.fields || {});
  if ("arrayValue" in value) return (value.arrayValue.values || []).map(firestoreValue);
  return null;
}

export function firestoreFields(fields = {}) {
  return Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, firestoreValue(value)]));
}

export function hasMoreFirestorePages(result) {
  return Boolean(result && typeof result.nextPageToken === "string" && result.nextPageToken.length > 0);
}

export function isWithinFreeTierDispatchLimits(recipientCount, tokenCount) {
  return Number.isInteger(recipientCount) && Number.isInteger(tokenCount) &&
    recipientCount > 0 && tokenCount > 0 &&
    recipientCount <= FREE_TIER_MAX_RECIPIENTS &&
    tokenCount <= FREE_TIER_MAX_TOKENS;
}

export function simplifyDebts(balances) {
  const values = Object.entries(balances || {}).map(([memberId, amount]) => ({
    memberId,
    amount: Number(amount) || 0,
  }));
  const sum = values.reduce((total, item) => total + item.amount, 0);
  if (sum !== 0) throw new Error("Group balance invariant failed: balances must sum to zero.");

  const debtors = values.filter((item) => item.amount < 0)
    .map((item) => ({ memberId: item.memberId, remaining: -item.amount }))
    .sort((a, b) => b.remaining - a.remaining || a.memberId.localeCompare(b.memberId));
  const creditors = values.filter((item) => item.amount > 0)
    .map((item) => ({ memberId: item.memberId, remaining: item.amount }))
    .sort((a, b) => b.remaining - a.remaining || a.memberId.localeCompare(b.memberId));

  const debts = [];
  let debtorIndex = 0;
  let creditorIndex = 0;
  while (debtorIndex < debtors.length && creditorIndex < creditors.length) {
    const debtor = debtors[debtorIndex];
    const creditor = creditors[creditorIndex];
    const amountPaise = Math.min(debtor.remaining, creditor.remaining);
    if (amountPaise > 0) debts.push({ fromMemberId: debtor.memberId, toMemberId: creditor.memberId, amountPaise });
    debtor.remaining -= amountPaise;
    creditor.remaining -= amountPaise;
    if (debtor.remaining === 0) debtorIndex++;
    if (creditor.remaining === 0) creditorIndex++;
  }
  return debts;
}

export async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Invalid Firebase ID token.");
  const header = decodeBase64UrlJson(parts[0]);
  const claims = decodeBase64UrlJson(parts[1]);
  if (header.alg !== "RS256" || !header.kid) throw new Error("Unsupported Firebase ID token.");
  const now = Math.floor(Date.now() / 1000);
  if (
    claims.aud !== projectId ||
    claims.iss !== `https://securetoken.google.com/${projectId}` ||
    typeof claims.sub !== "string" || claims.sub.length === 0 ||
    typeof claims.exp !== "number" || claims.exp <= now ||
    typeof claims.iat !== "number" || claims.iat > now + 60
  ) throw new Error("Firebase ID token claims are invalid or expired.");

  const nowMs = Date.now();
  if (!cachedFirebaseJwks || firebaseJwksExpiresAt <= nowMs) {
    const keyResponse = await fetch(FIREBASE_ID_TOKEN_KEYS_URL);
    if (!keyResponse.ok) throw new Error("Unable to retrieve Firebase token verification keys.");
    const cacheControl = keyResponse.headers.get("cache-control") || "";
    const maxAge = Number(cacheControl.match(/max-age=(\d+)/i)?.[1] || 300);
    cachedFirebaseJwks = await keyResponse.json();
    firebaseJwksExpiresAt = nowMs + Math.min(maxAge, 3600) * 1000;
    importedFirebaseKeys.clear();
  }
  let publicKey = importedFirebaseKeys.get(header.kid);
  if (!publicKey) {
    const jwk = cachedFirebaseJwks.keys.find((key) => key.kid === header.kid);
    if (!jwk) throw new Error("Firebase token signing key was not found.");
    publicKey = await crypto.subtle.importKey(
      "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]
    );
    importedFirebaseKeys.set(header.kid, publicKey);
  }
  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", publicKey, base64UrlToBytes(parts[2]), signingInput
  );
  if (!valid) throw new Error("Firebase ID token signature is invalid.");
  return claims;
}

function pemToArrayBuffer(pem) {
  const base64 = pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  return base64UrlToBytes(base64.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, ""));
}

export async function createGoogleAccessToken(serviceAccount) {
  const owner = `${serviceAccount.client_email}:${serviceAccount.project_id}`;
  if (cachedGoogleAccessToken && googleAccessTokenOwner === owner &&
      googleAccessTokenExpiresAt > Date.now() + 60_000) {
    return cachedGoogleAccessToken;
  }
  const now = Math.floor(Date.now() / 1000);
  const header = encodeBase64UrlText(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = encodeBase64UrlText(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: `${FIRESTORE_SCOPE} ${FIREBASE_MESSAGING_SCOPE}`,
    aud: GOOGLE_TOKEN_URL,
    iat: now,
    exp: now + 3600,
  }));
  const unsigned = `${header}.${payload}`;
  const privateKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(serviceAccount.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5", privateKey, new TextEncoder().encode(unsigned)
  );
  const assertion = `${unsigned}.${encodeBase64UrlBytes(signature)}`;
  const response = await fetch(GOOGLE_TOKEN_URL, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!response.ok) throw new Error("Google service-account authentication failed.");
  const result = await response.json();
  cachedGoogleAccessToken = result.access_token;
  googleAccessTokenOwner = owner;
  googleAccessTokenExpiresAt = Date.now() + Math.max(60, Number(result.expires_in || 3600) - 60) * 1000;
  return cachedGoogleAccessToken;
}

async function firestoreGet(url, accessToken) {
  const response = await fetch(url, { headers: { authorization: `Bearer ${accessToken}` } });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`Firestore read failed (${response.status}).`);
  return response.json();
}

async function firestoreList(url, accessToken) {
  const response = await fetch(url, { headers: { authorization: `Bearer ${accessToken}` } });
  if (!response.ok) throw new Error(`Firestore token lookup failed (${response.status}).`);
  return response.json();
}

async function claimReminderDispatch(root, groupId, messageId, uid, accessToken) {
  const documentPath = `groups/${encodeURIComponent(groupId)}/reminderDispatches/${encodeURIComponent(messageId)}`;
  const url = `${root}/${documentPath}?currentDocument.exists=false`;
  const response = await fetch(url, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      fields: {
        requesterUid: { stringValue: uid },
        messageId: { stringValue: messageId },
        status: { stringValue: "DISPATCH_STARTED" },
        createdAt: { timestampValue: new Date().toISOString() },
      },
    }),
  });
  if (response.status === 409) return false;
  if (!response.ok) throw new Error(`Unable to claim reminder dispatch (${response.status}).`);
  return true;
}

export function buildNeedsReviewFields(error) {
  const message = error instanceof Error ? error.message : "Reminder dispatch interrupted.";
  return {
    status: { stringValue: "NEEDS_REVIEW" },
    recoveryReason: { stringValue: message.slice(0, 300) },
    updatedAt: { timestampValue: new Date().toISOString() },
  };
}

async function markReminderDispatchNeedsReview(root, groupId, messageId, error, accessToken) {
  const documentPath = `groups/${encodeURIComponent(groupId)}/reminderDispatches/${encodeURIComponent(messageId)}`;
  const url = `${root}/${documentPath}?updateMask.fieldPaths=status&updateMask.fieldPaths=recoveryReason&updateMask.fieldPaths=updatedAt`;
  const response = await fetch(url, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ fields: buildNeedsReviewFields(error) }),
  });
  if (!response.ok) throw new Error(`Unable to flag interrupted reminder for review (${response.status}).`);
}

async function completeReminderDispatch(root, groupId, messageId, sent, failed, accessToken) {
  const documentPath = `groups/${encodeURIComponent(groupId)}/reminderDispatches/${encodeURIComponent(messageId)}`;
  const url = `${root}/${documentPath}?updateMask.fieldPaths=status&updateMask.fieldPaths=sent&updateMask.fieldPaths=failed`;
  const response = await fetch(url, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      fields: {
        status: { stringValue: "COMPLETED" },
        sent: { integerValue: String(sent) },
        failed: { integerValue: String(failed) },
      },
    }),
  });
  if (!response.ok) throw new Error(`Unable to record reminder dispatch result (${response.status}).`);
}

async function sendFcm(accessToken, projectId, token, title, body, data) {
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
    {
      method: "POST",
      headers: {
        authorization: `Bearer ${accessToken}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          notification: { title, body },
          data,
          android: { priority: "HIGH", notification: { channel_id: "pangu_group_updates" } },
        },
      }),
    }
  );
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    const code = error.error?.details?.[0]?.errorCode || error.error?.status || "FCM_ERROR";
    return { success: false, invalidToken: ["UNREGISTERED", "INVALID_ARGUMENT"].includes(code) && response.status === 404, code };
  }
  return { success: true };
}

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export default {
  async fetch(request, env) {
    const inviteResponse = await handleInviteRequest(request, env);
    if (inviteResponse) return inviteResponse;
    if (new URL(request.url).pathname !== "/notify-group-message") {
      return jsonResponse({ error: "Not found." }, 404);
    }
    if (request.method !== "POST") return jsonResponse({ error: "Method not allowed." }, 405);
    const declaredLength = Number(request.headers.get("content-length") || 0);
    if (declaredLength > 4096) return jsonResponse({ error: "Request body is too large." }, 413);
    const authorization = request.headers.get("authorization") || "";
    const token = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
    if (!token) return jsonResponse({ error: "Authentication required." }, 401);

    let body;
    try {
      const rawBody = await request.text();
      if (rawBody.length > 4096) return jsonResponse({ error: "Request body is too large." }, 413);
      body = JSON.parse(rawBody);
    } catch {
      return jsonResponse({ error: "A valid JSON request body is required." }, 400);
    }
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return jsonResponse({ error: "A JSON object is required." }, 400);
    }
    const groupId = String(body.groupId || "");
    const messageId = String(body.messageId || "");
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(groupId) || !/^[A-Za-z0-9_-]{1,150}$/.test(messageId)) {
      return jsonResponse({ error: "Invalid group or message identifier." }, 400);
    }

    try {
      const claims = await verifyFirebaseIdToken(token, env.FIREBASE_PROJECT_ID);
      const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
      if (serviceAccount.project_id !== env.FIREBASE_PROJECT_ID) {
        return jsonResponse({ error: "Service account project does not match configuration." }, 500);
      }
      const accessToken = await createGoogleAccessToken(serviceAccount);
      const root = `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/${encodeURIComponent(env.FIRESTORE_DATABASE_ID)}/documents`;
      const [groupDoc, messageDoc] = await Promise.all([
        firestoreGet(`${root}/groups/${groupId}`, accessToken),
        firestoreGet(`${root}/groups/${groupId}/messages/${messageId}`, accessToken),
      ]);
      if (!groupDoc || !messageDoc) return jsonResponse({ error: "Group or reminder message not found." }, 404);
      const group = firestoreFields(groupDoc.fields);
      const message = firestoreFields(messageDoc.fields);
      const uid = claims.sub;
      const activeMember = group.archived !== true && (
        (group.memberUids || []).includes(uid) ||
        Object.values(group.members || {}).some((member) => member?.uid === uid && member.active !== false)
      );
      if (!activeMember || message.senderId !== uid || message.groupId !== groupId) {
        return jsonResponse({ error: "Not authorized to dispatch this group reminder." }, 403);
      }
      if (message.type !== "TEXT" || !String(message.body || "").startsWith("SETTLEMENT REMINDER")) {
        return jsonResponse({ error: "Only settlement reminder messages can be dispatched." }, 400);
      }

      const debts = simplifyDebts(group.memberBalancesPaise || {});
      if (debts.length === 0) return jsonResponse({ sent: 0, skipped: true, reason: "No outstanding balances." });
      const unsettledMemberIds = new Set(debts.flatMap((debt) => [debt.fromMemberId, debt.toMemberId]));
      const members = group.members || {};
      const activeGroupUids = new Set(group.memberUids || []);
      const recipientUids = [...new Set([...unsettledMemberIds]
        .map((memberId) => members[memberId])
        .filter((member) => member && member.active !== false)
        .map((member) => member.uid)
        .filter((recipientUid) =>
          typeof recipientUid === "string" &&
          recipientUid &&
          recipientUid !== uid &&
          activeGroupUids.has(recipientUid)
        ))];
      if (recipientUids.length === 0) return jsonResponse({ sent: 0, skipped: true, reason: "No other unsettled members have linked accounts." });
      // Bound Firestore token-list requests before making them. With at most 20
      // recipients and 20 tokens, the complete cold-start path uses at most
      // 46 outbound requests (2 auth + 2 document reads + 20 token lists +
      // claim + 20 FCM sends + completion), below the Workers Free 50 limit.
      if (recipientUids.length > FREE_TIER_MAX_RECIPIENTS) {
        return jsonResponse({
          sent: 0, skipped: true, reason: "FREE_TIER_RECIPIENT_LIMIT",
          recipientCount: recipientUids.length, maximumRecipients: FREE_TIER_MAX_RECIPIENTS,
        }, 422);
      }

      const title = `${String(group.name || "Pangu group")} settlement reminder`;
      const notificationBody = "Your group has an outstanding settlement. Open Pangu to view your payable or receivable amount.";
      const tokens = [];
      for (const recipientUid of recipientUids) {
        const listUrl = `${root}/users/${encodeURIComponent(recipientUid)}/fcm_tokens?pageSize=100`;
        const tokenList = await firestoreList(listUrl, accessToken);
        // Never silently omit devices on later Firestore pages. This first POC
        // rejects the whole dispatch before claiming it or sending any FCM message.
        if (hasMoreFirestorePages(tokenList)) {
          return jsonResponse({
            sent: 0, skipped: true, reason: "FIRESTORE_TOKEN_PAGINATION_REQUIRED",
            recipientUid,
          }, 422);
        }
        for (const document of tokenList.documents || []) {
          const fields = firestoreFields(document.fields);
          if (typeof fields.token === "string" && fields.token.length > 20) {
            tokens.push({ token: fields.token, documentName: document.name });
            if (tokens.length > FREE_TIER_MAX_TOKENS) {
              return jsonResponse({
                sent: 0, skipped: true, reason: "FREE_TIER_TOKEN_LIMIT",
                tokenCount: tokens.length, maximumTokens: FREE_TIER_MAX_TOKENS,
              }, 422);
            }
          }
        }
      }

      if (tokens.length === 0) {
        return jsonResponse({ sent: 0, failed: 0, recipients: recipientUids.length, tokenCount: 0, skipped: true, reason: "No registered notification tokens." });
      }

      // Claim once per stored reminder message. The create-only precondition makes
      // concurrent/retried requests fail closed instead of delivering duplicates.
      const claimed = await claimReminderDispatch(root, groupId, messageId, uid, accessToken);
      if (!claimed) {
        return jsonResponse({ error: "This reminder has already been dispatched or attempted." }, 409);
      }

      let sent = 0;
      let failed = 0;
      try {
        for (let index = 0; index < tokens.length; index += FCM_BATCH_SIZE) {
          const results = await Promise.all(tokens.slice(index, index + FCM_BATCH_SIZE).map(async (entry) => {
            const result = await sendFcm(accessToken, env.FIREBASE_PROJECT_ID, entry.token, title, notificationBody, {
              type: "SETTLEMENT_REMINDER",
              groupId,
              messageId,
            });
            if (result.success) sent++;
            else failed++;
            return { ...result, documentName: entry.documentName };
          }));
          // Invalid token cleanup is intentionally omitted from this first POC.
          void results;
        }
        await completeReminderDispatch(root, groupId, messageId, sent, failed, accessToken);
      } catch (dispatchError) {
        // FCM may have accepted some sends before an invocation failed. Never
        // auto-retry this message: record an explicit review state to prevent
        // an operator mistaking DISPATCH_STARTED for a safe retry.
        try {
          await markReminderDispatchNeedsReview(root, groupId, messageId, dispatchError, accessToken);
        } catch {
          // Preserve the original delivery error. The record may remain started
          // if Firestore is also unavailable; that state is still fail-closed.
        }
        throw dispatchError;
      }
      return jsonResponse({ sent, failed, recipients: recipientUids.length, tokenCount: tokens.length });
    } catch (error) {
      return jsonResponse({ error: error instanceof Error ? error.message : "Reminder dispatch failed." }, 500);
    }
  },
};
