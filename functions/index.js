const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd";
const db = getFirestore(undefined, DATABASE_ID);

function chunks(values, size) {
  const result = [];
  for (let i = 0; i < values.length; i += size) result.push(values.slice(i, i + size));
  return result;
}

exports.notifyGroupMembers = onDocumentCreated(
  { document: "groups/{groupId}/messages/{messageId}", database: DATABASE_ID },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;

    const groupId = event.params.groupId;
    const senderId = message.senderId || "";
    const recipients = [...new Set(message.memberUids || [])].filter(
      (uid) => typeof uid === "string" && uid.length > 0 && uid !== senderId
    );
    if (recipients.length === 0) return;

    const groupSnapshot = await db.collection("groups").doc(groupId).get();
    const groupName = groupSnapshot.get("name") || "Pangu group";
    const title = `${groupName} update`;
    const body = String(message.body || "A group ledger was updated.").slice(0, 180);

    const tokenSnapshots = await Promise.all(
      recipients.map((uid) =>
        db.collection("users").doc(uid).collection("fcm_tokens").get()
      )
    );
    const tokenOwners = [];
    tokenSnapshots.forEach((snapshot, index) => {
      snapshot.forEach((doc) => {
        const token = doc.get("token");
        if (typeof token === "string" && token.length > 20) {
          tokenOwners.push({ token, ref: doc.ref });
        }
      });
    });
    if (tokenOwners.length === 0) return;

    const data = {
      title,
      body,
      groupId: String(groupId),
      messageId: String(event.params.messageId),
      type: String(message.type || "GROUP_UPDATE"),
    };

    for (const batch of chunks(tokenOwners, 500)) {
      const response = await getMessaging().sendEachForMulticast({
        tokens: batch.map((entry) => entry.token),
        notification: { title, body },
        data,
        android: {
          priority: "high",
          notification: { channelId: "pangu_group_updates" },
        },
      });
      const deletions = [];
      response.responses.forEach((result, index) => {
        if (
          !result.success &&
          ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(
            result.error?.code
          )
        ) {
          deletions.push(batch[index].ref.delete());
        }
      });
      if (deletions.length) await Promise.all(deletions);
    }
  }
);


// Secure group invitations. Raw invite tokens are returned only once to the
// inviter and are stored in Firestore only as SHA-256 hashes.
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const crypto = require("node:crypto");
const { FieldValue, Timestamp } = require("firebase-admin/firestore");

const INVITE_HOST = "https://gen-lang-client-0094084672.web.app";
const INVITE_TTL_MS = 7 * 24 * 60 * 60 * 1000;

function requireAuthenticatedMember(request) {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to continue.");
  return uid;
}

function normalizeEmail(value) {
  return String(value || "").trim().toLowerCase();
}

function normalizePhone(value) {
  const digits = String(value || "").replace(/\D/g, "");
  return digits.length === 12 && digits.startsWith("91") ? digits.slice(2) : digits;
}

function groupHasUid(group, uid) {
  if ((group.memberUids || []).includes(uid)) return true;
  return Object.values(group.members || {}).some(
    (member) => member && member.uid === uid && member.active !== false
  );
}

function activeMemberEntries(members) {
  return Object.entries(members || {}).filter(([, member]) => member && member.active !== false);
}

function buildEmailIdentityIndex(members) {
  const index = {};
  for (const [memberId, member] of activeMemberEntries(members)) {
    const email = normalizeEmail(member.email);
    if (email) index[email] = { memberId, uid: String(member.uid || "") };
  }
  return index;
}

exports.createGroupInvite = onCall({ region: "asia-south1" }, async (request) => {
  const uid = requireAuthenticatedMember(request);
  const groupId = String(request.data?.groupId || "");
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(groupId)) {
    throw new HttpsError("invalid-argument", "Invalid group.");
  }

  const groupRef = db.collection("groups").doc(groupId);
  const groupSnapshot = await groupRef.get();
  if (!groupSnapshot.exists) throw new HttpsError("not-found", "Group not found.");
  const group = groupSnapshot.data();
  if (group.archived === true || !groupHasUid(group, uid)) {
    throw new HttpsError("permission-denied", "Only an active group member can invite someone.");
  }

  const rawToken = crypto.randomBytes(32).toString("base64url");
  const tokenHash = crypto.createHash("sha256").update(rawToken).digest("hex");
  const now = Date.now();
  const invitationRef = groupRef.collection("invitations").doc(tokenHash);
  await invitationRef.create({
    groupId,
    createdBy: uid,
    createdAt: FieldValue.serverTimestamp(),
    expiresAt: Timestamp.fromMillis(now + INVITE_TTL_MS),
    status: "ACTIVE",
    tokenVersion: 1,
  });

  const link = new URL("/join", INVITE_HOST);
  link.searchParams.set("groupId", groupId);
  link.searchParams.set("inviteToken", rawToken);
  return {
    inviteLink: link.toString(),
    expiresAt: new Date(now + INVITE_TTL_MS).toISOString(),
  };
});

exports.claimGroupInvite = onCall({ region: "asia-south1" }, async (request) => {
  const uid = requireAuthenticatedMember(request);
  if (request.auth.token.email_verified !== true) {
    throw new HttpsError("failed-precondition", "Verify your email address before joining a group.");
  }

  const email = normalizeEmail(request.auth.token.email);
  const groupId = String(request.data?.groupId || "");
  const token = String(request.data?.inviteToken || "");
  const name = String(request.data?.name || "").trim();
  const phone = normalizePhone(request.data?.phone);
  const upiId = String(request.data?.upiId || "").trim();
  if (!email || email.length > 160 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    throw new HttpsError("failed-precondition", "A verified email address is required.");
  }
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(groupId) || !/^[A-Za-z0-9_-]{40,50}$/.test(token)) {
    throw new HttpsError("invalid-argument", "This invitation link is invalid.");
  }
  const groupRef = db.collection("groups").doc(groupId);
  const tokenHash = crypto.createHash("sha256").update(token).digest("hex");
  const invitationRef = groupRef.collection("invitations").doc(tokenHash);
  const result = await db.runTransaction(async (tx) => {
    const [groupSnapshot, invitationSnapshot] = await Promise.all([
      tx.get(groupRef),
      tx.get(invitationRef),
    ]);
    if (!groupSnapshot.exists || !invitationSnapshot.exists) {
      throw new HttpsError("not-found", "This invitation is invalid or has expired.");
    }
    const group = groupSnapshot.data();
    const invitation = invitationSnapshot.data();
    const expiry = invitation.expiresAt?.toMillis?.() || 0;
    // A claimed link may be opened again by the exact same signed-in account.
    // It is not reusable by another account, and it cannot reactivate a removed member.
    const repeatClaim =
      invitation.status === "CLAIMED" &&
      invitation.claimedBy === uid &&
      normalizeEmail(invitation.claimedEmail) === email &&
      typeof invitation.claimedMemberId === "string" &&
      invitation.claimedMemberId.length > 0;
    if (
      group.archived === true ||
      invitation.groupId !== groupId ||
      (invitation.status !== "ACTIVE" && !repeatClaim) ||
      expiry <= Date.now()
    ) {
      throw new HttpsError("failed-precondition", "This invitation has expired or has already been used.");
    }

    const members = { ...(group.members || {}) };
    const activeEntries = activeMemberEntries(members);
    const emailMatches = Object.entries(members).filter(
      ([, member]) => member && normalizeEmail(member.email) === email
    );
    let memberId;
    if (emailMatches.length > 1) {
      throw new HttpsError("failed-precondition", "More than one member uses this email. Ask the group to correct the duplicate.");
    }
    if (emailMatches.length === 1) {
      [memberId] = emailMatches[0];
      const existing = { ...members[memberId] };
      if (existing.uid && existing.uid !== uid) {
        throw new HttpsError("already-exists", "This member is already linked to another account.");
      }
      // Reuse the original Member ID even when the member was previously removed.
      // Rejoining by the same verified email reactivates the historical identity.
      members[memberId] = { ...existing, uid, email, active: true, phone: existing.phone || "" };
    } else if (groupHasUid(group, uid)) {
      const existing = activeEntries.find(([, member]) => member.uid === uid);
      if (existing) {
        memberId = existing[0];
      } else {
        throw new HttpsError("failed-precondition", "Your account is already linked to this group. Ask a group member to review the member record.");
      }
    } else {
      if (name.length < 1 || name.length > 60) {
        throw new HttpsError("invalid-argument", "Enter your name (up to 60 characters).");
      }
      if (phone.length !== 10 || !/^[6-9]/.test(phone)) {
        throw new HttpsError("invalid-argument", "Enter a valid mobile number.");
      }
      if (activeEntries.length >= 50) {
        throw new HttpsError("resource-exhausted", "This group has reached the 50-member limit.");
      }
      const phoneMatches = activeEntries.filter(
        ([, member]) => normalizePhone(member.phone) === phone
      );
      if (phoneMatches.length > 0) {
        throw new HttpsError(
          "already-exists",
          "This mobile number is already recorded for another member. Ask the group to verify and update that member's email; phone number alone cannot claim an account."
        );
      }
      if (upiId.length > 80 || (upiId && !/^[A-Za-z0-9._-]{2,}@[A-Za-z0-9.-]{2,}$/.test(upiId))) {
        throw new HttpsError("invalid-argument", "Enter a valid UPI ID or leave it blank.");
      }
      memberId = "mem_" + crypto.randomUUID().replace(/-/g, "").slice(0, 12);
      members[memberId] = {
        memberId,
        name,
        phone,
        email,
        upiId,
        uid,
        active: true,
      };
    }

    if (repeatClaim) {
      const claimedMember = members[memberId];
      if (
        memberId !== invitation.claimedMemberId ||
        !claimedMember ||
        claimedMember.active === false ||
        claimedMember.uid !== uid ||
        normalizeEmail(claimedMember.email) !== email
      ) {
        throw new HttpsError(
          "failed-precondition",
          "This invitation was already used. Ask a group member for a new invite if you were removed."
        );
      }
      // Idempotent re-open: preserve the existing roster, balances and invitation.
      return { memberId };
    }

    const memberUids = [...new Set([...(group.memberUids || []), uid])];
    const activeMemberIds = activeMemberEntries(members).map(([id]) => id);
    const balances = { ...(group.memberBalancesPaise || {}) };
    if (!(memberId in balances)) balances[memberId] = 0;
    const identityIndex = buildEmailIdentityIndex(members);

    tx.update(groupRef, {
      members,
      memberUids,
      activeMemberIds,
      memberEmails: Object.keys(identityIndex).sort(),
      memberIdentityByEmail: identityIndex,
      memberBalancesPaise: balances,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(invitationRef, {
      status: "CLAIMED",
      claimedBy: uid,
      claimedEmail: email,
      claimedMemberId: memberId,
      claimedAt: FieldValue.serverTimestamp(),
    });
    return { memberId };
  });

  return { success: true, memberId: result.memberId };
});
