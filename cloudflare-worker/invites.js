/**
 * Secure Pangu group invitations for Cloudflare Workers.
 *
 * Uses Firebase ID tokens for caller identity and a narrowly scoped Google
 * service account secret for Firestore REST access. Raw invite tokens are
 * returned once and only SHA-256 hashes are persisted.
 */
import {
  createGoogleAccessToken,
  firestoreFields,
} from "./worker.js";

const INVITE_HOST = "https://pangu-72k.pages.dev";
const INVITE_TTL_MS = 7 * 24 * 60 * 60 * 1000;
const ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;
const TOKEN_PATTERN = /^[A-Za-z0-9_-]{40,50}$/;

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
    },
  });
}

async function verifyFirebaseUser(token, env) {
  if (!env.FIREBASE_WEB_API_KEY) throw new Error("Firebase Web API key is not configured.");
  const response = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(env.FIREBASE_WEB_API_KEY)}`,
    {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ idToken: token }),
    }
  );
  if (!response.ok) {
    const error = new Error("Firebase rejected the sign-in token.");
    error.status = 401;
    throw error;
  }
  const payload = await response.json();
  const user = payload.users?.[0];
  if (!user || typeof user.localId !== "string" || !user.localId) {
    throw new Error("Firebase did not return a valid signed-in user.");
  }
  return {
    sub: user.localId,
    email: user.email || "",
    email_verified: user.emailVerified === true,
    phone_number: user.phoneNumber || "",
  };
}

function normalizeEmail(value) {
  return String(value || "").trim().toLowerCase();
}

function normalizePhone(value) {
  const digits = String(value || "").replace(/\D/g, "");
  return digits.length === 12 && digits.startsWith("91") ? digits.slice(2) : digits;
}

function activeMemberEntries(members) {
  return Object.entries(members || {}).filter(([, member]) => member && member.active !== false);
}

function groupHasUid(group, uid) {
  return (group.memberUids || []).includes(uid) ||
    Object.values(group.members || {}).some(
      (member) => member && member.uid === uid && member.active !== false
    );
}

function encodeFirestoreValue(value) {
  if (value && typeof value === "object" && typeof value.__firestoreTimestamp === "string") {
    return { timestampValue: value.__firestoreTimestamp };
  }
  if (value === null || value === undefined) return { nullValue: "NULL_VALUE" };
  if (typeof value === "string") return { stringValue: value };
  if (typeof value === "boolean") return { booleanValue: value };
  if (typeof value === "number") {
    return Number.isInteger(value)
      ? { integerValue: String(value) }
      : { doubleValue: value };
  }
  if (Array.isArray(value)) {
    return { arrayValue: { values: value.map(encodeFirestoreValue) } };
  }
  if (typeof value === "object") {
    return { mapValue: { fields: encodeFirestoreFields(value) } };
  }
  throw new Error("Unsupported Firestore value.");
}

function firestoreTimestamp(value) { return { __firestoreTimestamp: value }; }

function encodeFirestoreFields(value) {
  return Object.fromEntries(
    Object.entries(value).map(([key, item]) => [key, encodeFirestoreValue(item)])
  );
}

function firestoreRoot(env) {
  const databaseId = String(env.FIRESTORE_DATABASE_ID || "").trim();
  return `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/${encodeURIComponent(databaseId)}/documents`;
}

async function getDocument(url, accessToken) {
  const response = await fetch(url, {
    headers: { authorization: `Bearer ${accessToken}` },
  });
  if (response.status === 404) return null;
  if (!response.ok) {
    let detail = "";
    try {
      const payload = await response.json();
      detail = typeof payload?.error?.message === "string" ? payload.error.message.slice(0, 240) : "";
    } catch {}
    throw new Error(`Firestore read failed (${response.status})${detail ? ": " + detail : "."}`);
  }
  return response.json();
}

async function createInvitation(url, accessToken, fields) {
  const response = await fetch(`${url}?currentDocument.exists=false`, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ fields: encodeFirestoreFields(fields) }),
  });
  if (response.status === 409) throw new Error("Unable to create a unique invitation. Please try again.");
  if (!response.ok) throw new Error(`Unable to create invitation (${response.status}).`);
}

async function commitClaimWithToken(root, groupDoc, invitationDoc, groupUpdates, inviteUpdates, accessToken) {
  const writes = [];
  if (groupUpdates) {
    writes.push({
      update: { name: groupDoc.name, fields: encodeFirestoreFields(groupUpdates) },
      updateMask: { fieldPaths: Object.keys(groupUpdates) },
      currentDocument: { updateTime: groupDoc.updateTime },
    });
  }
  writes.push({
    update: { name: invitationDoc.name, fields: encodeFirestoreFields(inviteUpdates) },
    updateMask: { fieldPaths: Object.keys(inviteUpdates) },
    currentDocument: { updateTime: invitationDoc.updateTime },
  });
  return fetch(`${root}:commit`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ writes }),
  });
}

async function handleCreate(body, claims, env, accessToken) {
  const groupId = String(body.groupId || "");
  if (!ID_PATTERN.test(groupId)) return json({ error: "Invalid group." }, 400);
  const root = firestoreRoot(env);
  const groupDoc = await getDocument(`${root}/groups/${encodeURIComponent(groupId)}`, accessToken);
  if (!groupDoc) return json({ error: "Group not found." }, 404);
  const group = firestoreFields(groupDoc.fields);
  if (group.archived === true || !groupHasUid(group, claims.sub)) {
    return json({ error: "Only an active group member can invite someone." }, 403);
  }

  const rawToken = crypto.getRandomValues(new Uint8Array(32));
  const token = btoa(String.fromCharCode(...rawToken))
    .replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
  const hashBytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  const tokenHash = [...new Uint8Array(hashBytes)]
    .map((byte) => byte.toString(16).padStart(2, "0")).join("");
  const now = Date.now();
  const invitationPath = `${root}/groups/${encodeURIComponent(groupId)}/invitations/${tokenHash}`;
  await createInvitation(invitationPath, accessToken, {
    groupId,
    createdBy: claims.sub,
    createdAt: firestoreTimestamp(new Date(now).toISOString()),
    expiresAt: firestoreTimestamp(new Date(now + INVITE_TTL_MS).toISOString()),
    status: "ACTIVE",
    tokenVersion: 1,
  });

  const link = new URL("/join", INVITE_HOST);
  link.searchParams.set("groupId", groupId);
  link.searchParams.set("inviteToken", token);
  return json({
    inviteLink: link.toString(),
    expiresAt: new Date(now + INVITE_TTL_MS).toISOString(),
  });
}

async function handleClaim(body, claims, env, accessToken) {
  if (claims.email_verified !== true) {
    return json({ error: "Verify your email address before accepting this invitation." }, 412);
  }
  const email = normalizeEmail(claims.email);
  const groupId = String(body.groupId || "");
  const token = String(body.inviteToken || "");
  const name = String(body.name || "").trim();
  const phone = normalizePhone(body.phone);
  const verifiedPhone = normalizePhone(claims.phone_number);
  const phoneIsVerified = verifiedPhone.length >= 10 && verifiedPhone === phone;
  if (!email || email.length > 160 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return json({ error: "A verified email address is required." }, 412);
  }
  if (!ID_PATTERN.test(groupId) || !TOKEN_PATTERN.test(token)) {
    return json({ error: "This invitation link is invalid." }, 400);
  }

  const hashBytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  const tokenHash = [...new Uint8Array(hashBytes)]
    .map((byte) => byte.toString(16).padStart(2, "0")).join("");
  const root = firestoreRoot(env);
  const groupPath = `${root}/groups/${encodeURIComponent(groupId)}`;
  const invitationPath = `${groupPath}/invitations/${tokenHash}`;
  const [groupDoc, invitationDoc] = await Promise.all([
    getDocument(groupPath, accessToken),
    getDocument(invitationPath, accessToken),
  ]);
  if (!groupDoc || !invitationDoc) {
    return json({ error: "This invitation is invalid or has expired." }, 404);
  }
  const group = firestoreFields(groupDoc.fields);
  const invitation = firestoreFields(invitationDoc.fields);
  const expiry = Date.parse(invitation.expiresAt || "");
  if (
    group.archived === true ||
    invitation.groupId !== groupId ||
    invitation.status !== "ACTIVE" ||
    !Number.isFinite(expiry) ||
    expiry <= Date.now()
  ) {
    return json({ error: "This invitation has expired or has already been used." }, 412);
  }

  const uid = claims.sub;
  const members = { ...(group.members || {}) };
  const activeEntries = activeMemberEntries(members);
  let memberId = "";
  let groupUpdates = null;

  if (groupHasUid(group, uid)) {
    memberId = activeEntries.find(([, member]) => member.uid === uid)?.[0] || "";
    if (!memberId) return json({ error: "Your account is listed in this group, but its member record could not be resolved. Ask a group member to review the roster." }, 409);

    // Refresh the roster email from the current verified Firebase token while
    // preserving the existing Member ID, profile fields, and ledger history.
    members[memberId] = { ...members[memberId], email };
    const identityIndex = {};
    for (const [id, member] of activeMemberEntries(members)) {
      const normalized = normalizeEmail(member.email);
      if (normalized) identityIndex[normalized] = { memberId: id, uid: String(member.uid || "") };
    }
    groupUpdates = {
      members,
      memberUids: [...new Set([...(group.memberUids || []), uid])],
      activeMemberIds: activeMemberEntries(members).map(([id]) => id),
      memberEmails: Object.keys(identityIndex).sort(),
      memberIdentityByEmail: identityIndex,
      memberBalancesPaise: { ...(group.memberBalancesPaise || {}) },
      updatedAt: firestoreTimestamp(new Date().toISOString()),
    };
  } else {
    // Search the complete roster, not only active members. A previously removed
    // member returning with the same verified email must reclaim the original
    // Member ID so historical expenses and settlements remain attached.
    const emailMatches = Object.entries(members).filter(
      ([, member]) => member && normalizeEmail(member.email) === email
    );
    if (emailMatches.length > 1) {
      return json({ error: "More than one member uses this email. Ask the group to correct the duplicate." }, 412);
    }
    if (emailMatches.length === 1) {
      [memberId] = emailMatches[0];
      const existing = { ...members[memberId] };
      if (existing.uid && existing.uid !== uid) {
        return json({ error: "This member is already linked to another account." }, 409);
      }
      if (existing.active === false && activeEntries.length >= 50) {
        return json({ error: "This group has reached the 50-member limit." }, 422);
      }
      members[memberId] = { ...existing, uid, email, phone: existing.phone || "", active: true };
    } else {
      if (name.length < 1 || name.length > 60) {
        return json({ error: "Enter your name (up to 60 characters)." }, 400);
      }
      if (phone.length < 10 || phone.length > 13) {
        return json({ error: "Enter a valid mobile number." }, 400);
      }
      if (!phoneIsVerified) {
        return json({ error: "Verify this mobile number with an OTP before creating a new group member." }, 412);
      }
      if (activeEntries.length >= 50) {
        return json({ error: "This group has reached the 50-member limit." }, 422);
      }
      const phoneMatches = activeEntries.filter(
        ([, member]) => normalizePhone(member.phone) === phone
      );
      if (phoneMatches.length > 0) {
        return json({
          error: "This mobile number is already recorded for another member. Ask the group to verify and update that member's email; phone number alone cannot claim an account.",
        }, 409);
      }
      memberId = "mem_" + crypto.randomUUID().replace(/-/g, "").slice(0, 12);
      members[memberId] = { memberId, name, phone, email, upiId: "", uid, active: true };
    }

    const memberUids = [...new Set([...(group.memberUids || []), uid])];
    const activeMemberIds = activeMemberEntries(members).map(([id]) => id);
    const balances = { ...(group.memberBalancesPaise || {}) };
    if (!(memberId in balances)) balances[memberId] = 0;
    const identityIndex = {};
    for (const [id, member] of activeMemberEntries(members)) {
      const normalized = normalizeEmail(member.email);
      if (normalized) identityIndex[normalized] = { memberId: id, uid: String(member.uid || "") };
    }
    groupUpdates = {
      members,
      memberUids,
      activeMemberIds,
      memberEmails: Object.keys(identityIndex).sort(),
      memberIdentityByEmail: identityIndex,
      memberBalancesPaise: balances,
      updatedAt: firestoreTimestamp(new Date().toISOString()),
    };
  }

  const inviteUpdates = {
    status: "CLAIMED",
    claimedBy: uid,
    claimedEmail: email,
    claimedAt: firestoreTimestamp(new Date().toISOString()),
  };
  if (memberId) inviteUpdates.claimedMemberId = memberId;
  const response = await commitClaimWithToken(
    root, groupDoc, invitationDoc, groupUpdates, inviteUpdates, accessToken
  );
  if (response.status === 400 || response.status === 409 || response.status === 412) {
    return json({ error: "The group changed while accepting this invitation. Please try again." }, 409);
  }
  if (!response.ok) {
    return json({ error: `Unable to complete invitation claim (${response.status}).` }, 500);
  }
  return json({ success: true, memberId });
}

export async function handleInviteRequest(request, env) {
  const path = new URL(request.url).pathname;
  if (path !== "/create-group-invite" && path !== "/claim-group-invite") return null;
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  const declaredLength = Number(request.headers.get("content-length") || 0);
  if (declaredLength > 8192) return json({ error: "Request body is too large." }, 413);
  const authorization = request.headers.get("authorization") || "";
  const token = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
  if (!token) return json({ error: "Authentication required." }, 401);

  let body;
  try {
    const raw = await request.text();
    if (raw.length > 8192) return json({ error: "Request body is too large." }, 413);
    body = JSON.parse(raw);
  } catch {
    return json({ error: "A valid JSON request body is required." }, 400);
  }
  if (!body || typeof body !== "object" || Array.isArray(body)) {
    return json({ error: "A JSON object is required." }, 400);
  }
  if (!env.FIREBASE_PROJECT_ID || !env.FIREBASE_WEB_API_KEY || !env.FIRESTORE_DATABASE_ID || !env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    return json({ error: "Invitation service is not configured." }, 503);
  }

  try {
    const claims = await verifyFirebaseUser(token, env);
    const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
    if (serviceAccount.project_id !== env.FIREBASE_PROJECT_ID) {
      return json({ error: "Service account project does not match configuration." }, 500);
    }
    const accessToken = await createGoogleAccessToken(serviceAccount);
    return path === "/create-group-invite"
      ? await handleCreate(body, claims, env, accessToken)
      : await handleClaim(body, claims, env, accessToken);
  } catch (error) {
    const status = Number.isInteger(error?.status) ? error.status : 500;
    return json({ error: error instanceof Error ? error.message : "Invitation request failed." }, status);
  }
}
