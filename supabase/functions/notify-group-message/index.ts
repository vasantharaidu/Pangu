import { createRemoteJWKSet, importPKCS8, jwtVerify, SignJWT } from "npm:jose@5.9.6";

const FIREBASE_PROJECT_ID = Deno.env.get("FIREBASE_PROJECT_ID") ?? "gen-lang-client-0094084672";
const FIRESTORE_DATABASE_ID = Deno.env.get("FIRESTORE_DATABASE_ID") ?? "ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd";
const SERVICE_ACCOUNT_JSON = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
const FIREBASE_JWKS = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));
const GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
const GOOGLE_SCOPES = ["https://www.googleapis.com/auth/datastore", "https://www.googleapis.com/auth/firebase.messaging"];
const MAX_RECIPIENTS = 20;
const MAX_TOKENS = 20;
const ALLOWED_ORIGINS = new Set(["https://ourpangu.web.app"]);
const VALID_PATHS = new Set(["/notify-group-message", "/functions/v1/notify-group-message"]);
const TOKEN_DOC_NAME_PATTERN = /^projects\/[^/]+\/databases\/[^/]+\/documents\/(users\/[^/]+\/fcm_tokens\/[A-Za-z0-9_-]{1,128})$/;

type Json = Record<string, unknown>;

function baseHeaders(request?: Request): Record<string, string> {
  const headers: Record<string, string> = {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
    "x-content-type-options": "nosniff",
    "referrer-policy": "no-referrer",
  };
  const origin = request?.headers.get("origin") ?? "";
  if (origin && ALLOWED_ORIGINS.has(origin)) {
    headers["access-control-allow-origin"] = origin;
    headers["vary"] = "Origin";
  }
  return headers;
}

function json(body: Json, status = 200, request?: Request): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: baseHeaders(request),
  });
}

export function isAuthorizedActiveMember(group: Json, uid: string): boolean {
  if (!uid || group.archived === true) return false;
  const memberUids = Array.isArray(group.memberUids) ? (group.memberUids as string[]) : [];
  const inMemberUids = memberUids.includes(uid);
  const isCreator = group.createdBy === uid;
  if (!inMemberUids && !isCreator) return false;
  const members = (group.members || {}) as Record<string, any>;
  const matchingEntries = Object.values(members).filter((member: any) => member && member.uid === uid);
  if (matchingEntries.some((member: any) => member.active === false)) return false;
  if (inMemberUids) return true;
  return isCreator;
}

export function isUnregisteredFcmError(status: number, bodyText: string): boolean {
  if (status === 404) return true;
  try {
    const parsed = JSON.parse(bodyText);
    const details = Array.isArray(parsed?.error?.details) ? parsed.error.details : [];
    return details.some((detail: any) => detail?.errorCode === "UNREGISTERED");
  } catch {
    return false;
  }
}

export function firestoreValue(value: any): any {
  if (!value || typeof value !== "object") return null;
  if ("stringValue" in value) return value.stringValue;
  if ("integerValue" in value) return Number(value.integerValue);
  if ("doubleValue" in value) return Number(value.doubleValue);
  if ("booleanValue" in value) return value.booleanValue;
  if ("nullValue" in value) return null;
  if ("mapValue" in value) return firestoreFields(value.mapValue.fields || {});
  if ("arrayValue" in value) return (value.arrayValue.values || []).map(firestoreValue);
  return null;
}

export function firestoreFields(fields: Record<string, unknown> = {}): Json {
  return Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, firestoreValue(value)]));
}

export function simplifyDebts(balances: Record<string, unknown>) {
  const values = Object.entries(balances || {}).map(([memberId, amount]) => ({
    memberId, amount: Number(amount) || 0,
  }));
  const sum = values.reduce((total, item) => total + item.amount, 0);
  if (sum !== 0) throw new Error("Group balance invariant failed: balances must sum to zero.");
  const debtors = values.filter((item) => item.amount < 0)
    .map((item) => ({ memberId: item.memberId, remaining: -item.amount }))
    .sort((a, b) => b.remaining - a.remaining || a.memberId.localeCompare(b.memberId));
  const creditors = values.filter((item) => item.amount > 0)
    .map((item) => ({ memberId: item.memberId, remaining: item.amount }))
    .sort((a, b) => b.remaining - a.remaining || a.memberId.localeCompare(b.memberId));
  const debts: Array<{ fromMemberId: string; toMemberId: string; amountPaise: number }> = [];
  let di = 0, ci = 0;
  while (di < debtors.length && ci < creditors.length) {
    const d = debtors[di], c = creditors[ci];
    const amountPaise = Math.min(d.remaining, c.remaining);
    if (amountPaise > 0) debts.push({ fromMemberId: d.memberId, toMemberId: c.memberId, amountPaise });
    d.remaining -= amountPaise; c.remaining -= amountPaise;
    if (d.remaining === 0) di++;
    if (c.remaining === 0) ci++;
  }
  return debts;
}

class AuthError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "AuthError";
  }
}

async function firebaseUid(token: string): Promise<string> {
  try {
    const { payload } = await jwtVerify(token, FIREBASE_JWKS, {
      algorithms: ["RS256"],
      issuer: `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`,
      audience: FIREBASE_PROJECT_ID,
    });
    const provider = (payload.firebase as { sign_in_provider?: string } | undefined)?.sign_in_provider;
    if (provider === "anonymous") {
      throw new AuthError("Anonymous sessions cannot dispatch group notifications.");
    }
    if (typeof payload.sub !== "string" || !payload.sub || payload.sub.length > 128) {
      throw new AuthError("Invalid Firebase user identity.");
    }
    return payload.sub;
  } catch (error) {
    if (error instanceof AuthError) throw error;
    throw new AuthError("Invalid or expired authentication token.");
  }
}

async function googleAccessToken(): Promise<string> {
  if (!SERVICE_ACCOUNT_JSON) throw new Error("Notification service is not configured.");
  const account = JSON.parse(SERVICE_ACCOUNT_JSON);
  if (account.project_id !== FIREBASE_PROJECT_ID || !account.client_email || !account.private_key) {
    throw new Error("Firebase service account configuration is invalid.");
  }
  const key = await importPKCS8(account.private_key, "RS256");
  const now = Math.floor(Date.now() / 1000);
  const assertion = await new SignJWT({ scope: GOOGLE_SCOPES.join(" ") })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(account.client_email)
    .setAudience(GOOGLE_TOKEN_URL)
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(key);
  const response = await fetch(GOOGLE_TOKEN_URL, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion,
    }),
  });
  if (!response.ok) throw new Error("Firebase service-account authentication failed.");
  const result = await response.json();
  if (typeof result.access_token !== "string") throw new Error("Google did not return an access token.");
  return result.access_token;
}

const firestoreRoot = () => `https://firestore.googleapis.com/v1/projects/${FIREBASE_PROJECT_ID}/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}/documents`;

async function firestoreRequest(path: string, accessToken: string, init: RequestInit = {}) {
  const response = await fetch(`${firestoreRoot()}/${path}`, {
    ...init,
    headers: { authorization: `Bearer ${accessToken}`, ...(init.headers || {}) },
  });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`Firestore request failed (${response.status}).`);
  return response.status === 204 ? {} : await response.json();
}

async function deleteStaleToken(docName: string, accessToken: string): Promise<void> {
  const match = TOKEN_DOC_NAME_PATTERN.exec(docName);
  if (!match) return;
  await fetch(`${firestoreRoot()}/${match[1]}`, {
    method: "DELETE",
    headers: { authorization: `Bearer ${accessToken}` },
  }).catch(() => undefined);
}

async function sendFcm(
  accessToken: string,
  tokenEntry: { token: string; docName: string },
  title: string,
  body: string,
  data: Json,
): Promise<boolean> {
  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${FIREBASE_PROJECT_ID}/messages:send`, {
    method: "POST",
    headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
    body: JSON.stringify({
      message: {
        token: tokenEntry.token,
        notification: { title, body },
        data,
        android: { priority: "HIGH", notification: { channel_id: "pangu_group_updates" } },
      },
    }),
  });
  if (response.ok) return true;
  const errorText = await response.text().catch(() => "");
  if (isUnregisteredFcmError(response.status, errorText)) {
    await deleteStaleToken(tokenEntry.docName, accessToken);
  }
  return false;
}

export async function handleRequest(request: Request): Promise<Response> {
  const pathname = new URL(request.url).pathname;
  if (!VALID_PATHS.has(pathname)) return json({ error: "Not found." }, 404, request);
  if (request.method === "OPTIONS") {
    const origin = request.headers.get("origin") ?? "";
    if (!ALLOWED_ORIGINS.has(origin)) return new Response(null, { status: 403 });
    return new Response(null, {
      status: 204,
      headers: {
        ...baseHeaders(request),
        "access-control-allow-methods": "POST, OPTIONS",
        "access-control-allow-headers": "authorization, apikey, content-type",
      },
    });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405, request);
  const length = Number(request.headers.get("content-length") || 0);
  if (length > 4096) return json({ error: "Request body is too large." }, 413, request);
  const authorization = request.headers.get("authorization") || "";
  const token = authorization.startsWith("Bearer ") ? authorization.slice(7).trim() : "";
  if (!token) return json({ error: "Authentication required." }, 401, request);

  let body: any;
  try {
    const raw = await request.text();
    if (raw.length > 4096) return json({ error: "Request body is too large." }, 413, request);
    body = JSON.parse(raw);
  } catch { return json({ error: "A valid JSON request body is required." }, 400, request); }
  if (!body || typeof body !== "object" || Array.isArray(body)) return json({ error: "A JSON object is required." }, 400, request);
  const groupId = String(body.groupId || ""), messageId = String(body.messageId || "");
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(groupId) || !/^[A-Za-z0-9_-]{1,150}$/.test(messageId)) {
    return json({ error: "Invalid group or message identifier." }, 400, request);
  }

  try {
    const uid = await firebaseUid(token);
    const accessToken = await googleAccessToken();
    const [groupDoc, messageDoc] = await Promise.all([
      firestoreRequest(`groups/${groupId}`, accessToken),
      firestoreRequest(`groups/${groupId}/messages/${messageId}`, accessToken),
    ]);
    if (!groupDoc || !messageDoc) return json({ error: "Group or reminder message not found." }, 404, request);
    const group = firestoreFields(groupDoc.fields || {});
    const message = firestoreFields(messageDoc.fields || {});
    const members = (group.members || {}) as Record<string, any>;
    const messageMemberUids = Array.isArray(message.memberUids) ? (message.memberUids as string[]) : null;
    if (
      !isAuthorizedActiveMember(group, uid) ||
      message.senderId !== uid ||
      message.groupId !== groupId ||
      (messageMemberUids !== null && !messageMemberUids.includes(uid))
    ) {
      return json({ error: "Not authorized to dispatch this group reminder." }, 403, request);
    }
    if (message.type !== "TEXT" || !String(message.body || "").startsWith("SETTLEMENT REMINDER")) {
      return json({ error: "Only settlement reminder messages can be dispatched." }, 400, request);
    }

    const debts = simplifyDebts((group.memberBalancesPaise || {}) as Record<string, unknown>);
    if (!debts.length) return json({ sent: 0, skipped: true, reason: "No outstanding balances." }, 200, request);
    const unsettled = new Set(debts.flatMap((debt) => [debt.fromMemberId, debt.toMemberId]));
    const activeUids = new Set((group.memberUids || []) as string[]);
    const recipients = [...new Set([...unsettled].map((id) => members[id])
      .filter((member: any) => member && member.active !== false)
      .map((member: any) => member.uid)
      .filter((recipient: any) => typeof recipient === "string" && recipient && recipient !== uid && activeUids.has(recipient)))];
    if (!recipients.length) return json({ sent: 0, skipped: true, reason: "No other unsettled members have linked accounts." }, 200, request);
    if (recipients.length > MAX_RECIPIENTS) return json({ sent: 0, skipped: true, reason: "FREE_TIER_RECIPIENT_LIMIT" }, 422, request);

    const tokens: Array<{ token: string; docName: string }> = [];
    for (const recipient of recipients) {
      const listing = await firestoreRequest(`users/${encodeURIComponent(recipient)}/fcm_tokens?pageSize=100`, accessToken);
      if (!listing) continue;
      if (listing.nextPageToken) return json({ sent: 0, skipped: true, reason: "FIRESTORE_TOKEN_PAGINATION_REQUIRED" }, 422, request);
      for (const doc of listing.documents || []) {
        const value = firestoreFields(doc.fields || {});
        if (typeof value.token === "string" && value.token.length >= 20 && value.token.length <= 4096) {
          tokens.push({ token: value.token, docName: String(doc.name || "") });
          if (tokens.length > MAX_TOKENS) return json({ sent: 0, skipped: true, reason: "FREE_TIER_TOKEN_LIMIT" }, 422, request);
        }
      }
    }
    if (!tokens.length) return json({ sent: 0, failed: 0, skipped: true, reason: "No registered notification tokens." }, 200, request);

    // Create-only dispatch claim prevents concurrent/repeated requests from sending duplicates.
    const claim = await fetch(`${firestoreRoot()}/groups/${groupId}/reminderDispatches?documentId=${encodeURIComponent(messageId)}`, {
      method: "POST",
      headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
      body: JSON.stringify({ fields: {
        requesterUid: { stringValue: uid }, messageId: { stringValue: messageId },
        status: { stringValue: "DISPATCH_STARTED" }, createdAt: { timestampValue: new Date().toISOString() },
      } }),
    });
    if (claim.status === 409) return json({ error: "This reminder has already been dispatched or attempted." }, 409, request);
    if (!claim.ok) throw new Error(`Unable to claim reminder dispatch (${claim.status}).`);

    let sent = 0, failed = 0;
    try {
      const title = `${String(group.name || "Pangu group").slice(0, 80)} settlement reminder`;
      const notificationBody = "Your group has an outstanding settlement. Open Pangu to view your payable or receivable amount.";
      const results = await Promise.all(tokens.map((tokenEntry) =>
        sendFcm(accessToken, tokenEntry, title, notificationBody, { type: "SETTLEMENT_REMINDER", groupId, messageId })
      ));
      sent = results.filter(Boolean).length;
      failed = results.length - sent;
      const complete = await fetch(`${firestoreRoot()}/groups/${groupId}/reminderDispatches/${encodeURIComponent(messageId)}?updateMask.fieldPaths=status&updateMask.fieldPaths=sent&updateMask.fieldPaths=failed`, {
        method: "PATCH",
        headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
        body: JSON.stringify({ fields: {
          status: { stringValue: "COMPLETED" }, sent: { integerValue: String(sent) }, failed: { integerValue: String(failed) },
        } }),
      });
      if (!complete.ok) throw new Error(`Unable to record reminder dispatch result (${complete.status}).`);
    } catch (error) {
      // Never auto-retry after claim: FCM may already have accepted some messages.
      await fetch(`${firestoreRoot()}/groups/${groupId}/reminderDispatches/${encodeURIComponent(messageId)}?updateMask.fieldPaths=status&updateMask.fieldPaths=recoveryReason&updateMask.fieldPaths=updatedAt`, {
        method: "PATCH",
        headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
        body: JSON.stringify({ fields: {
          status: { stringValue: "NEEDS_REVIEW" },
          recoveryReason: { stringValue: (error instanceof Error ? error.message : "Dispatch interrupted.").slice(0, 300) },
          updatedAt: { timestampValue: new Date().toISOString() },
        } }),
      }).catch(() => undefined);
      throw error;
    }
    return json({ sent, failed, recipients: recipients.length, tokenCount: tokens.length }, 200, request);
  } catch (error) {
    if (error instanceof AuthError) {
      return json({ error: error.message }, 401, request);
    }
    // Avoid returning internal credentials, token contents, or upstream response bodies.
    const message = error instanceof Error ? error.message : "Reminder dispatch failed.";
    return json({ error: message.includes("not configured") ? message : "Reminder dispatch failed. Check function logs." }, 500, request);
  }
}

if (import.meta.main) Deno.serve(handleRequest);
