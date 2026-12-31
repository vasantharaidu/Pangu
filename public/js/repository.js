import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
  deleteUser,
  onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  getDocFromServer,
  getDocsFromServer,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  onSnapshot,
  runTransaction,
  writeBatch,
  Timestamp,
  serverTimestamp,
  arrayUnion,
  FieldPath
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";

import { FIREBASE_CONFIG, FIRESTORE_DATABASE_ID, PANGU_CREATOR_EMAIL } from "./firebase-config.js";
import {
  formatInr,
  currentCycleId,
  cycleIdFromEpochMillis,
  nextCycleId,
  compareCycles,
  formatCycleLabel,
  computeSettlementVariance,
  computeCycleSummary,
  buildCarryForwardSummaryBody,
  expenseMemberDeltas,
  simplifyDebts,
  countActiveCycleEntries,
  computeExpectedOpeningBalances,
  isFinalExpenseReversal,
  planRevertAdjustments
} from "./accounting.js";
import { normalizeEmail, isMissingOrPlaceholderEmail, isValidGroupId } from "./dom.js";

const app = initializeApp(FIREBASE_CONFIG);
export const auth = getAuth(app);
export const db = getFirestore(app, FIRESTORE_DATABASE_ID);

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

function randomHex8() {
  const bytes = new Uint8Array(4);
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < 4; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function newMemberId() {
  return `mem_${randomHex8()}`;
}

function resolveUserEmail(user) {
  if (!user) return "";
  const candidates = [
    user.email,
    ...(user.providerData || []).map((p) => p?.email)
  ];
  return candidates
    .map((v) => String(v || "").trim())
    .find((v) => v && v.toLowerCase() !== "member@pangu.app" && v.includes("@")) || "";
}

function actorName(user = auth.currentUser) {
  return user?.displayName?.trim()
    || resolveUserEmail(user).split("@")[0]
    || "Member";
}

function normalizePhoneDigits(raw) {
  const digits = String(raw || "").replace(/\D+/g, "");
  return digits.length === 12 && digits.startsWith("91") ? digits.slice(2) : digits;
}

export function parsedMembers(group) {
  const map = group?.members || {};
  return Object.entries(map).map(([id, raw]) => ({
    memberId: raw?.memberId || id,
    name: raw?.name || "Member",
    phone: raw?.phone || "",
    email: raw?.email || "",
    upiId: raw?.upiId || "",
    uid: raw?.uid || "",
    active: raw?.active !== false,
    removedBy: raw?.removedBy || "",
    removalReason: raw?.removalReason || "",
    photoDataUrl: raw?.photoDataUrl || ""
  })).sort((a, b) => a.name.localeCompare(b.name));
}

export function memberNamesMap(group) {
  const out = {};
  parsedMembers(group).forEach((m) => { out[m.memberId] = m.name; });
  return out;
}

export function parsedBalances(group) {
  const out = {};
  Object.entries(group?.memberBalancesPaise || {}).forEach(([k, v]) => {
    out[k] = Math.round(Number(v) || 0);
  });
  return out;
}

function memberToMap(m) {
  return {
    memberId: m.memberId,
    name: m.name,
    phone: m.phone || "",
    email: m.email || "",
    upiId: m.upiId || "",
    uid: m.uid || "",
    active: m.active !== false,
    photoDataUrl: m.photoDataUrl || ""
  };
}

function buildMemberIdentityIndex(membersObj) {
  const index = {};
  Object.entries(membersObj || {}).forEach(([memberId, raw]) => {
    if (raw?.active === false) return;
    const email = normalizeEmail(raw?.email).slice(0, 160);
    if (email) {
      index[email] = { memberId, uid: raw?.uid || "" };
    }
  });
  return index;
}

function validateMemberContacts(membersObj, email, phone, excludeId = null, allowBlankEmail = false) {
  const cleanEmail = normalizeEmail(email);
  const cleanPhone = normalizePhoneDigits(phone);
  if (!cleanPhone) throw new Error("Mobile number is required.");
  if (!allowBlankEmail || cleanEmail) {
    if (!cleanEmail) throw new Error("Both email address and mobile number are required.");
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) throw new Error("Enter a valid email address.");
  }
  if (cleanPhone.length < 10 || cleanPhone.length > 13) throw new Error("Enter a valid mobile number.");
  Object.entries(membersObj || {}).forEach(([id, raw]) => {
    if (id === excludeId || raw?.active === false) return;
    if (cleanEmail && raw?.email && normalizeEmail(raw.email) === cleanEmail) {
      throw new Error(`This email address already belongs to ${raw.name || "another member"}.`);
    }
    if (raw?.phone && normalizePhoneDigits(raw.phone) === cleanPhone) {
      throw new Error(`This mobile number already belongs to ${raw.name || "another member"}.`);
    }
  });
}

function buildAuditPayload({ groupId, cycleId, actionType, targetId, targetLabel, actorId, actorNameStr, reason, beforeState, afterState, memberUids }) {
  return {
    groupId,
    cycleId,
    actionType,
    targetId: String(targetId).slice(0, 128),
    targetLabel: String(targetLabel).slice(0, 160),
    actorId,
    actorName: String(actorNameStr || "Member").slice(0, 80),
    reason: String(reason || "").slice(0, 300),
    beforeState: beforeState || {},
    afterState: afterState || {},
    memberUids,
    timestamp: serverTimestamp()
  };
}

// --- Auth ---

export function subscribeAuth(callback) {
  getRedirectResult(auth).catch(() => {});
  return onAuthStateChanged(auth, callback);
}

export async function signInWithGoogle() {
  try {
    return await signInWithPopup(auth, googleProvider);
  } catch (err) {
    if (err?.code === "auth/popup-blocked" || err?.code === "auth/operation-not-supported-in-this-environment") {
      return await signInWithRedirect(auth, googleProvider);
    }
    throw err;
  }
}

export async function signOutPangu() {
  await signOut(auth);
}

export async function deletePanguAccount() {
  const user = auth.currentUser;
  if (!user) throw new Error("No signed-in user found.");
  try {
    await deleteDoc(doc(db, "users", user.uid));
  } catch {}
  try {
    await deleteUser(user);
  } catch (err) {
    if (err?.code === "auth/requires-recent-login") {
      throw new Error("For security, please sign out, sign back in with Google, and then try Delete Account again.");
    }
    throw err;
  }
}

// --- User Profile ---

export async function ensureUserProfile(user) {
  if (!user) return;
  const ref = doc(db, "users", user.uid);
  const snap = await getDoc(ref);
  const email = resolveUserEmail(user).slice(0, 160);
  if (!snap.exists()) {
    await setDoc(ref, {
      userId: user.uid,
      displayName: (user.displayName || "Pangu Member").slice(0, 80),
      email: email || "member@pangu.app",
      phone: "",
      upiId: "",
      notificationsEnabled: true,
      quietStartHour: 22,
      quietEndHour: 8,
      selectedTheme: localStorage.getItem("pangu_theme") || "LIQUID_GLASS",
      selectedLayout: localStorage.getItem("pangu_layout") || "PILL_MODERN",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else if (email && snap.data()?.email !== email) {
    await updateDoc(ref, { email, updatedAt: serverTimestamp() });
  }
}

export function observeUserProfile(uid, onData, onError) {
  return onSnapshot(
    doc(db, "users", uid),
    (snap) => onData(snap.exists() ? snap.data() : null),
    onError
  );
}

export async function updateUserProfile(uid, patch) {
  const ref = doc(db, "users", uid);
  const payload = { updatedAt: serverTimestamp() };
  if (patch.displayName !== undefined) payload.displayName = String(patch.displayName).trim().slice(0, 80) || "Pangu Member";
  if (patch.phone !== undefined) payload.phone = String(patch.phone).trim().slice(0, 20);
  if (patch.upiId !== undefined) payload.upiId = String(patch.upiId).trim().slice(0, 120);
  if (patch.selectedTheme !== undefined) payload.selectedTheme = String(patch.selectedTheme).slice(0, 40);
  if (patch.selectedLayout !== undefined) payload.selectedLayout = String(patch.selectedLayout).slice(0, 40);
  if (patch.photoDataUrl !== undefined) {
    const clean = String(patch.photoDataUrl || "").trim();
    if (clean && (clean.length > 20000 || !/^data:image\/(jpeg|png|webp);base64,/.test(clean))) {
      throw new Error("Photo must be a small JPEG/PNG image.");
    }
    payload.photoDataUrl = clean;
  }
  const snap = await getDoc(ref);
  if (snap.exists()) {
    await updateDoc(ref, payload);
  } else {
    const user = auth.currentUser;
    const email = resolveUserEmail(user).slice(0, 160);
    await setDoc(ref, {
      userId: uid,
      displayName: payload.displayName || (user?.displayName || "Pangu Member").slice(0, 80),
      email: email || "member@pangu.app",
      phone: payload.phone || "",
      upiId: payload.upiId || "",
      notificationsEnabled: true,
      quietStartHour: 22,
      quietEndHour: 8,
      selectedTheme: payload.selectedTheme || localStorage.getItem("pangu_theme") || "LIQUID_GLASS",
      selectedLayout: payload.selectedLayout || localStorage.getItem("pangu_layout") || "PILL_MODERN",
      createdAt: serverTimestamp(),
      ...payload
    });
  }
  if (patch.photoDataUrl !== undefined) {
    await syncMemberPhotoAcrossGroups(uid, payload.photoDataUrl).catch(() => {});
  }
}

function isValidAvatarUrl(value) {
  const clean = String(value || "").trim();
  if (!clean) return true;
  return clean.length <= 20000 && /^data:image\/(jpeg|png|webp);base64,/.test(clean);
}

async function syncMemberPhotoForGroupDoc(groupId, uid, cleanPhoto) {
  const groupRef = doc(db, "groups", groupId);
  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) return;
    const group = snap.data();
    if (group?.archived) return;
    const membersObj = structuredClone(group.members || {});
    const matchEntry = Object.entries(membersObj).find(([, raw]) => raw?.uid === uid);
    if (!matchEntry) return;
    const [memberId, raw] = matchEntry;
    if (String(raw?.photoDataUrl || "").trim() === cleanPhoto) return;
    membersObj[memberId] = { ...raw, photoDataUrl: cleanPhoto };
    tx.update(groupRef, {
      members: membersObj,
      updatedAt: serverTimestamp()
    });
  });
}

export async function syncMemberPhotoAcrossGroups(uid, photoDataUrl) {
  const clean = String(photoDataUrl || "").trim();
  if (!uid || !isValidAvatarUrl(clean)) return;
  const q = query(collection(db, "groups"), where("memberUids", "array-contains", uid));
  const snap = await getDocs(q);
  for (const d of snap.docs) {
    try {
      await syncMemberPhotoForGroupDoc(d.id, uid, clean);
    } catch {}
  }
}

export async function syncMemberPhotoInGroup(groupId, photoDataUrl) {
  const uid = auth.currentUser?.uid;
  const clean = String(photoDataUrl || "").trim();
  if (!uid || !groupId || !isValidAvatarUrl(clean)) return;
  try {
    await syncMemberPhotoForGroupDoc(groupId, uid, clean);
  } catch {}
}

export async function updateGroupPhoto(groupId, photoDataUrl) {
  const clean = String(photoDataUrl || "").trim();
  if (clean && (clean.length > 20000 || !/^data:image\/(jpeg|png|webp);base64,/.test(clean))) {
    throw new Error("Group photo must be a small JPEG/PNG image.");
  }
  await updateDoc(doc(db, "groups", groupId), {
    photoDataUrl: clean,
    updatedAt: serverTimestamp()
  });
}

const ALLOWED_CURRENCIES = new Set(["INR", "USD", "EUR", "GBP", "AED", "SGD", "MYR", "SAR", "QAR", "JPY", "AUD", "CAD"]);

export async function updateGroupCurrency(groupId, currencyCode) {
  const code = String(currencyCode || "INR").trim().toUpperCase();
  if (!ALLOWED_CURRENCIES.has(code)) {
    throw new Error("Unsupported currency code.");
  }
  await updateDoc(doc(db, "groups", groupId), {
    currency: code,
    updatedAt: serverTimestamp()
  });
}

// --- Premium Requests & Owner Admin (Testing Mode) ---

export const PANGU_OWNER_EMAIL = "vasantharaidu@gmail.com";

export function isAppOwnerEmail(email) {
  return String(email || "").trim().toLowerCase() === PANGU_OWNER_EMAIL;
}

export function observeMyPremiumRequest(uid, onData, onError) {
  return onSnapshot(
    doc(db, "premium_requests", uid),
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : null),
    onError
  );
}

export async function submitPremiumRequest({ displayName, email, note }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Sign in required.");
  const ref = doc(db, "premium_requests", user.uid);
  const safeName = String(displayName || user.displayName || "Pangu Member").trim().slice(0, 80) || "Pangu Member";
  const safeEmail = String(email || resolveUserEmail(user) || "member@pangu.app").trim().slice(0, 160);
  const safeNote = String(note || "").trim().slice(0, 300);
  const snap = await getDoc(ref);
  if (!snap.exists()) {
    await setDoc(ref, {
      userId: user.uid,
      displayName: safeName,
      email: safeEmail,
      note: safeNote,
      status: "PENDING",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    await updateDoc(ref, {
      displayName: safeName,
      email: safeEmail,
      note: safeNote,
      status: "PENDING",
      updatedAt: serverTimestamp()
    });
  }
}

export function observeAllPremiumRequests(onData, onError) {
  const user = auth.currentUser;
  if (!user || !isAppOwnerEmail(resolveUserEmail(user))) {
    onData([]);
    return () => {};
  }
  const rank = { PENDING: 0, APPROVED: 1, REJECTED: 2, REVOKED: 3 };
  return onSnapshot(
    collection(db, "premium_requests"),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (rank[a.status] ?? 4) - (rank[b.status] ?? 4) ||
          ((b.updatedAt?.toMillis?.() || 0) - (a.updatedAt?.toMillis?.() || 0)));
      onData(items);
    },
    onError
  );
}

export function observeAllUsersForOwner(onData, onError) {
  const user = auth.currentUser;
  if (!user || !isAppOwnerEmail(resolveUserEmail(user))) {
    onData([]);
    return () => {};
  }
  return onSnapshot(
    collection(db, "users"),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => String(a.displayName || "").localeCompare(String(b.displayName || "")));
      onData(items);
    },
    onError
  );
}

export async function reviewPremiumRequest(
  targetUserId,
  status,
  { approveDays = 90, isFounder = false, adminNote = "", startsAtMs = null, expiresAtMs = null } = {}
) {
  const user = auth.currentUser;
  if (!user || !isAppOwnerEmail(resolveUserEmail(user))) {
    throw new Error("Owner access required.");
  }
  const batch = writeBatch(db);
  batch.update(doc(db, "premium_requests", targetUserId), {
    status,
    adminNote: String(adminNote || "").trim().slice(0, 300),
    reviewedAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  if (status === "APPROVED") {
    const startMs = isFounder ? null : (typeof startsAtMs === "number" ? startsAtMs : Date.now());
    const expiresAt = isFounder
      ? null
      : typeof expiresAtMs === "number"
        ? Timestamp.fromMillis(expiresAtMs)
        : approveDays == null
          ? null
          : Timestamp.fromMillis((startMs || Date.now()) + approveDays * 86400000);
    batch.update(doc(db, "users", targetUserId), {
      planTier: "PREMIUM",
      planStatus: isFounder || !expiresAt ? "LIFETIME" : "ACTIVE",
      planSource: isFounder ? "OWNER_FOUNDER" : "OWNER_BETA",
      isFounder: Boolean(isFounder),
      planStartsAt: startMs != null ? Timestamp.fromMillis(startMs) : null,
      planExpiresAt: expiresAt,
      updatedAt: serverTimestamp()
    });
  } else if (status === "REVOKED") {
    batch.update(doc(db, "users", targetUserId), {
      planTier: "FREE",
      planStatus: "ACTIVE",
      planSource: "OWNER_REVOKED",
      isFounder: false,
      planStartsAt: null,
      planExpiresAt: null,
      updatedAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function updateUserPlanByOwner(
  targetUserId,
  { tier, isFounder = false, days = 90, startsAtMs = null, expiresAtMs = null }
) {
  const user = auth.currentUser;
  if (!user || !isAppOwnerEmail(resolveUserEmail(user))) {
    throw new Error("Owner access required.");
  }
  const isPro = tier === "PREMIUM";
  const startMs = !isPro || isFounder ? null : (typeof startsAtMs === "number" ? startsAtMs : Date.now());
  const expiresAt = !isPro || isFounder
    ? null
    : typeof expiresAtMs === "number"
      ? Timestamp.fromMillis(expiresAtMs)
      : days == null
        ? null
        : Timestamp.fromMillis((startMs || Date.now()) + days * 86400000);
  await updateDoc(doc(db, "users", targetUserId), {
    planTier: tier,
    planStatus: !isPro ? "ACTIVE" : (isFounder || !expiresAt ? "LIFETIME" : "ACTIVE"),
    planSource: !isPro ? "OWNER_REVOKED" : (isFounder ? "OWNER_FOUNDER" : "OWNER_BETA"),
    isFounder: isPro && Boolean(isFounder),
    planStartsAt: startMs != null ? Timestamp.fromMillis(startMs) : null,
    planExpiresAt: expiresAt,
    updatedAt: serverTimestamp()
  });
}

// --- Groups ---

export function observeGroups(uid, onData, onError) {
  const q = query(collection(db, "groups"), where("memberUids", "array-contains", uid));
  return onSnapshot(q, (snap) => {
    const groups = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .filter((g) => !g.archived)
      .sort((a, b) => (b.updatedAt?.toMillis?.() || b.createdAt?.toMillis?.() || 0) - (a.updatedAt?.toMillis?.() || a.createdAt?.toMillis?.() || 0));
    onData(groups);
  }, onError);
}

export function observeSubcollection(groupId, name, onData, onError) {
  return onSnapshot(
    collection(db, "groups", groupId, name),
    (snap) => {
      const items = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      onData(items);
    },
    onError
  );
}

export async function createGroup({ name, description = "", selfPhone = "", selfUpiId = "", additionalMembers = [], initialCycleId = null, currency = "INR" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Please sign in first.");
  const cleanName = String(name || "").trim();
  if (!cleanName || cleanName.length > 80) throw new Error("Group name must be 1–80 characters.");
  const cleanCurrency = ALLOWED_CURRENCIES.has(String(currency || "").trim().toUpperCase())
    ? String(currency).trim().toUpperCase()
    : "INR";

  const groupRef = doc(collection(db, "groups"));
  const initialCycle = initialCycleId || currentCycleId();
  const membersMap = {};
  const balancesMap = {};

  let creatorPhoto = "";
  try {
    const userSnap = await getDoc(doc(db, "users", user.uid));
    const candidate = String(userSnap.data()?.photoDataUrl || "").trim();
    if (candidate && isValidAvatarUrl(candidate)) creatorPhoto = candidate;
  } catch {}

  membersMap[user.uid] = memberToMap({
    memberId: user.uid,
    name: actorName(user),
    phone: String(selfPhone).trim().slice(0, 20),
    upiId: String(selfUpiId).trim().slice(0, 120),
    email: normalizeEmail(resolveUserEmail(user)).slice(0, 160),
    uid: user.uid,
    active: true,
    photoDataUrl: creatorPhoto
  });
  balancesMap[user.uid] = 0;

  for (const m of additionalMembers) {
    validateMemberContacts(membersMap, m.email, m.phone, null, true);
    const id = newMemberId();
    membersMap[id] = memberToMap({
      memberId: id,
      name: String(m.name || "Member").trim().slice(0, 80) || "Member",
      phone: String(m.phone || "").trim().slice(0, 20),
      email: normalizeEmail(m.email).slice(0, 160),
      upiId: String(m.upiId || "").trim().slice(0, 120),
      uid: "",
      active: true
    });
    balancesMap[id] = 0;
  }

  const identityIndex = buildMemberIdentityIndex(membersMap);
  await setDoc(groupRef, {
    name: cleanName,
    description: String(description).trim().slice(0, 240),
    currency: cleanCurrency,
    createdBy: user.uid,
    memberUids: [user.uid],
    activeMemberIds: Object.keys(membersMap),
    memberEmails: Object.keys(identityIndex).sort(),
    memberIdentityByEmail: identityIndex,
    archived: false,
    members: membersMap,
    activeCycleId: initialCycle,
    closedCycles: [],
    processedTransactions: [],
    openingBalancesByCycle: { [initialCycle]: {} },
    memberBalancesPaise: balancesMap,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return groupRef.id;
}

export async function getGroupById(groupId) {
  const snap = await getDoc(doc(db, "groups", groupId));
  if (!snap.exists()) return null;
  return { id: snap.id, ...snap.data() };
}

export async function claimInvitedGroup(groupId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Sign in with Google before joining a group.");
  if (!isValidGroupId(groupId)) throw new Error("Invalid group ID or invite link.");

  const uid = user.uid;
  const authEmail = resolveUserEmail(user);
  const exactAuthEmail = user.emailVerified ? authEmail.slice(0, 160) : "";
  const email = normalizeEmail(exactAuthEmail);
  const groupRef = doc(db, "groups", groupId);

  let handled = false;
  try {
    handled = await runTransaction(db, async (tx) => {
      const snap = await tx.get(groupRef);
      if (!snap.exists()) return false;
      const group = snap.data();
      const updatedMembers = structuredClone(group.members || {});

      if ((group.memberUids || []).includes(uid)) {
        const own = parsedMembers(group).find((m) => m.active && m.uid === uid);
        if (own && isMissingOrPlaceholderEmail(own.email) && authEmail) {
          updatedMembers[own.memberId] = { ...updatedMembers[own.memberId], email: authEmail.slice(0, 160) };
          const idx = buildMemberIdentityIndex(updatedMembers);
          tx.update(groupRef, {
            members: updatedMembers,
            memberEmails: Object.keys(idx).sort(),
            memberIdentityByEmail: idx,
            updatedAt: serverTimestamp()
          });
        }
        return true;
      }

      const selfLeftId = group.leftMemberByUid?.[uid];
      if (selfLeftId && updatedMembers[selfLeftId]?.uid === uid && updatedMembers[selfLeftId]?.active === false && updatedMembers[selfLeftId]?.removedBy === uid) {
        const rawLeft = { ...updatedMembers[selfLeftId], active: true, restoredAt: serverTimestamp(), restoredBy: uid };
        if (isMissingOrPlaceholderEmail(rawLeft.email) && exactAuthEmail) rawLeft.email = exactAuthEmail;
        updatedMembers[selfLeftId] = rawLeft;
        const leftMap = { ...(group.leftMemberByUid || {}) };
        delete leftMap[uid];
        const idx = buildMemberIdentityIndex(updatedMembers);
        tx.update(groupRef, {
          members: updatedMembers,
          memberUids: [...new Set([...(group.memberUids || []), uid])],
          activeMemberIds: [...new Set([...(group.activeMemberIds || []), selfLeftId])],
          memberEmails: Object.keys(idx).sort(),
          memberIdentityByEmail: idx,
          leftMemberByUid: leftMap,
          updatedAt: serverTimestamp()
        });
        return true;
      }

      if (!email) return false;
      const matches = parsedMembers(group).filter((m) => m.active && normalizeEmail(m.email) === email);
      if (matches.length !== 1) return false;
      const target = matches[0];
      if (target.uid && target.uid !== uid) {
        throw new Error("This email is already linked to another Pangu account.");
      }
      updatedMembers[target.memberId] = { ...updatedMembers[target.memberId], uid, email: exactAuthEmail };
      const idx = buildMemberIdentityIndex(updatedMembers);
      tx.update(groupRef, {
        members: updatedMembers,
        memberUids: [...new Set([...(group.memberUids || []), uid])],
        memberEmails: Object.keys(idx).sort(),
        memberIdentityByEmail: idx,
        updatedAt: serverTimestamp()
      });
      return true;
    });
  } catch (err) {
    if (err?.code !== "permission-denied") throw err;
  }
  if (handled) return true;

  // Public-link join matching isPublicGroupJoin() in firestore.rules
  const memberId = newMemberId();
  const displayName = (user.displayName?.trim() || authEmail.split("@")[0] || "Pangu Member").slice(0, 80);
  const newMember = memberToMap({
    memberId,
    name: displayName,
    phone: "",
    upiId: "",
    email: exactAuthEmail,
    uid,
    active: true
  });

  if (exactAuthEmail && email) {
    await updateDoc(
      groupRef,
      new FieldPath("members", memberId), newMember,
      new FieldPath("memberUids"), arrayUnion(uid),
      new FieldPath("activeMemberIds"), arrayUnion(memberId),
      new FieldPath("memberEmails"), arrayUnion(email),
      new FieldPath("memberIdentityByEmail", email), { memberId, uid },
      new FieldPath("memberBalancesPaise", memberId), 0,
      new FieldPath("lastJoinedMemberId"), memberId,
      new FieldPath("updatedAt"), serverTimestamp()
    );
  } else {
    await updateDoc(
      groupRef,
      new FieldPath("members", memberId), newMember,
      new FieldPath("memberUids"), arrayUnion(uid),
      new FieldPath("activeMemberIds"), arrayUnion(memberId),
      new FieldPath("memberBalancesPaise", memberId), 0,
      new FieldPath("lastJoinedMemberId"), memberId,
      new FieldPath("updatedAt"), serverTimestamp()
    );
  }
  return true;
}

// --- Members ---

export async function addGroupMember(groupId, { name, phone, email, upiId = "" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanName = String(name || "").trim().slice(0, 60);
  if (!cleanName) throw new Error("Member name is required.");
  const cleanEmail = normalizeEmail(email).slice(0, 160);
  const cleanPhoneDigits = normalizePhoneDigits(phone);
  const groupRef = doc(db, "groups", groupId);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const membersObj = structuredClone(group.members || {});
    validateMemberContacts(membersObj, email, phone);

    const inactiveMatch = parsedMembers(group).find((m) =>
      !m.active && (
        (m.email && normalizeEmail(m.email) === cleanEmail) ||
        (m.phone && normalizePhoneDigits(m.phone) === cleanPhoneDigits)
      )
    );

    const balances = { ...parsedBalances(group) };
    const memberUids = new Set(group.memberUids || []);
    const activeIds = new Set(parsedMembers(group).filter((m) => m.active).map((m) => m.memberId));
    const leftMap = { ...(group.leftMemberByUid || {}) };

    if (inactiveMatch) {
      membersObj[inactiveMatch.memberId] = {
        ...membersObj[inactiveMatch.memberId],
        memberId: inactiveMatch.memberId,
        name: cleanName,
        phone: String(phone).trim().slice(0, 20),
        email: cleanEmail,
        upiId: String(upiId).trim().slice(0, 120),
        active: true,
        restoredAt: serverTimestamp(),
        restoredBy: user.uid
      };
      activeIds.add(inactiveMatch.memberId);
      if (inactiveMatch.uid) {
        memberUids.add(inactiveMatch.uid);
        delete leftMap[inactiveMatch.uid];
      }
      if (balances[inactiveMatch.memberId] === undefined) balances[inactiveMatch.memberId] = 0;
    } else {
      const id = newMemberId();
      membersObj[id] = memberToMap({
        memberId: id,
        name: cleanName,
        phone: String(phone).trim().slice(0, 20),
        email: cleanEmail,
        upiId: String(upiId).trim().slice(0, 120),
        uid: "",
        active: true
      });
      activeIds.add(id);
      balances[id] = 0;
    }

    const idx = buildMemberIdentityIndex(membersObj);
    const payload = {
      members: membersObj,
      memberUids: [...memberUids],
      activeMemberIds: [...activeIds],
      memberEmails: Object.keys(idx).sort(),
      memberIdentityByEmail: idx,
      memberBalancesPaise: balances,
      updatedAt: serverTimestamp()
    };
    if (JSON.stringify(leftMap) !== JSON.stringify(group.leftMemberByUid || {})) {
      payload.leftMemberByUid = leftMap;
    }
    tx.update(groupRef, payload);
  });
}

export async function updateGroupMember(groupId, memberId, { name, phone, email, upiId = "" }) {
  const cleanName = String(name || "").trim().slice(0, 60);
  if (!cleanName) throw new Error("Member name is required.");
  const groupRef = doc(db, "groups", groupId);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const membersObj = structuredClone(group.members || {});
    if (!membersObj[memberId]) throw new Error("Member not found.");
    if (membersObj[memberId].active === false) throw new Error("Removed members cannot be edited.");
    validateMemberContacts(membersObj, email, phone, memberId);
    membersObj[memberId] = {
      ...membersObj[memberId],
      name: cleanName,
      phone: String(phone).trim().slice(0, 20),
      email: normalizeEmail(email).slice(0, 160),
      upiId: String(upiId).trim().slice(0, 120)
    };
    const idx = buildMemberIdentityIndex(membersObj);
    tx.update(groupRef, {
      members: membersObj,
      memberEmails: Object.keys(idx).sort(),
      memberIdentityByEmail: idx,
      updatedAt: serverTimestamp()
    });
  });
}

export async function restoreGroupMember(groupId, memberId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const membersObj = structuredClone(group.members || {});
    const target = membersObj[memberId];
    if (!target) throw new Error("Member not found.");
    if (target.active !== false) throw new Error("Member is already active.");

    const emailKey = normalizeEmail(target.email);
    const phoneKey = normalizePhoneDigits(target.phone);
    parsedMembers(group).forEach((other) => {
      if (other.memberId !== memberId && other.active) {
        if (emailKey && normalizeEmail(other.email) === emailKey) {
          throw new Error(`Cannot restore: email already belongs to ${other.name}.`);
        }
        if (phoneKey && normalizePhoneDigits(other.phone) === phoneKey) {
          throw new Error(`Cannot restore: mobile number already belongs to ${other.name}.`);
        }
      }
    });

    membersObj[memberId] = { ...target, active: true, restoredAt: serverTimestamp(), restoredBy: user.uid };
    const memberUids = target.uid ? [...new Set([...(group.memberUids || []), target.uid])] : (group.memberUids || []);
    const activeIds = Object.keys(membersObj).filter((k) => membersObj[k]?.active !== false);
    const leftMap = { ...(group.leftMemberByUid || {}) };
    if (target.uid) delete leftMap[target.uid];
    const idx = buildMemberIdentityIndex(membersObj);
    const payload = {
      members: membersObj,
      memberUids,
      activeMemberIds: activeIds,
      memberEmails: Object.keys(idx).sort(),
      memberIdentityByEmail: idx,
      updatedAt: serverTimestamp()
    };
    if (JSON.stringify(leftMap) !== JSON.stringify(group.leftMemberByUid || {})) {
      payload.leftMemberByUid = leftMap;
    }
    tx.update(groupRef, payload);
  });
}

export async function removeGroupMember(groupId, memberId, reason) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "").trim().slice(0, 240);
  if (!cleanReason) throw new Error("Please enter a reason.");
  const groupRef = doc(db, "groups", groupId);

  const pendingSnap = await getDocs(
    query(collection(db, "groups", groupId, "settlements"), where("status", "==", "PENDING_CONFIRMATION"))
  );
  const hasPending = pendingSnap.docs.some((d) => {
    const data = d.data();
    return data.fromMemberId === memberId || data.toMemberId === memberId;
  });
  if (hasPending) throw new Error("Cannot remove: a settlement is awaiting confirmation for this member.");

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const membersObj = structuredClone(group.members || {});
    const target = membersObj[memberId];
    if (!target || target.active === false) throw new Error("Member is not active.");
    if (parsedMembers(group).filter((m) => m.active).length <= 1) {
      throw new Error("The last active member cannot be removed. Delete the group instead.");
    }
    const bal = parsedBalances(group)[memberId] || 0;
    if (bal !== 0) {
      throw new Error(`Settle ${target.name}'s balance (${formatInr(bal)}) first.`);
    }
    const remainingUids = (group.memberUids || []).filter((u) => u !== target.uid);
    if (remainingUids.length === 0) {
      throw new Error("Invite or link another signed-in member before leaving this group, so someone can still manage it.");
    }

    membersObj[memberId] = {
      ...target,
      active: false,
      removedAt: serverTimestamp(),
      removedBy: user.uid,
      removalReason: cleanReason
    };
    const leftMap = { ...(group.leftMemberByUid || {}) };
    if (target.uid) {
      if (target.uid === user.uid) leftMap[target.uid] = memberId;
      else delete leftMap[target.uid];
    }
    const idx = buildMemberIdentityIndex(membersObj);
    const activeIds = Object.keys(membersObj).filter((k) => membersObj[k]?.active !== false);
    const payload = {
      members: membersObj,
      memberUids: remainingUids,
      activeMemberIds: activeIds,
      memberEmails: Object.keys(idx).sort(),
      memberIdentityByEmail: idx,
      updatedAt: serverTimestamp()
    };
    if (JSON.stringify(leftMap) !== JSON.stringify(group.leftMemberByUid || {})) {
      payload.leftMemberByUid = leftMap;
    }
    tx.update(groupRef, payload);
  });
}

export async function archiveGroup(groupId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const groupSnap = await getDoc(groupRef);
  if (!groupSnap.exists()) throw new Error("Group not found.");
  const existingGroup = groupSnap.data();
  const isSoloCreator =
    existingGroup.createdBy === user.uid &&
    Array.isArray(existingGroup.memberUids) &&
    existingGroup.memberUids.length === 1 &&
    existingGroup.memberUids.includes(user.uid);

  if (isSoloCreator) {
    await runTransaction(db, async (tx) => {
      const snap = await tx.get(groupRef);
      if (!snap.exists()) throw new Error("Group not found.");
      const g = snap.data();
      if (g.createdBy !== user.uid || !Array.isArray(g.memberUids) || g.memberUids.length !== 1 || !g.memberUids.includes(user.uid)) {
        throw new Error("Only the sole signed-in creator can remove this group.");
      }
      tx.update(groupRef, {
        archived: true,
        archivedAt: serverTimestamp(),
        archivedBy: user.uid,
        updatedAt: serverTimestamp()
      });
    });
    return;
  }

  const pending = await getDocs(
    query(collection(db, "groups", groupId, "settlements"), where("status", "==", "PENDING_CONFIRMATION"))
  );
  if (!pending.empty) throw new Error("Resolve pending settlements before deleting this group.");

  // Sync activeMemberIds if needed for legacy groups
  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const active = parsedMembers(group).filter((m) => m.active);
    if (active.length !== 1 || active[0].uid !== user.uid) {
      throw new Error("Only the sole remaining signed-in member can delete this group.");
    }
    const activeIds = active.map((m) => m.memberId);
    if (JSON.stringify(group.activeMemberIds || []) !== JSON.stringify(activeIds)) {
      tx.update(groupRef, { activeMemberIds: activeIds, updatedAt: serverTimestamp() });
    }
  });

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const active = parsedMembers(group).filter((m) => m.active);
    if (active.length !== 1 || (group.activeMemberIds || []).length !== 1 || active[0].uid !== user.uid) {
      throw new Error("Only the sole remaining signed-in member can delete this group.");
    }
    if (!Object.values(parsedBalances(group)).every((v) => v === 0)) {
      throw new Error("Settle all outstanding balances before deleting this group.");
    }
    tx.update(groupRef, {
      archived: true,
      archivedAt: serverTimestamp(),
      archivedBy: user.uid,
      updatedAt: serverTimestamp()
    });
  });
}

// --- Expenses ---

export async function createExpense(groupId, { title, category, amountPaise, paidByMemberId, splitType, splitsPaise, notes = "", expenseDateMillis }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanTitle = String(title || "").trim().slice(0, 120);
  if (!cleanTitle) throw new Error("Expense title is required.");
  const splitSum = Object.values(splitsPaise || {}).reduce((a, b) => a + b, 0);
  if (amountPaise <= 0 || splitSum !== amountPaise) throw new Error("Split shares must equal total amount.");

  const groupRef = doc(db, "groups", groupId);
  const expRef = doc(collection(db, "groups", groupId, "expenses"));
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const adjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const dateMs = Number(expenseDateMillis) || Date.now();
  const actor = actorName(user);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const originalCycleId = cycleIdFromEpochMillis(dateMs);
    if (compareCycles(originalCycleId, group.activeCycleId) > 0) {
      throw new Error("Expense date cannot be in a future month.");
    }
    const isLateEntry = originalCycleId !== group.activeCycleId;
    if (isLateEntry && !(group.closedCycles || []).includes(originalCycleId)) {
      throw new Error("Close the original month before adding a late expense.");
    }
    const cycleId = group.activeCycleId;
    const names = memberNamesMap(group);
    const balances = { ...parsedBalances(group) };
    const deltas = expenseMemberDeltas(amountPaise, paidByMemberId, splitsPaise);
    Object.entries(deltas).forEach(([m, d]) => { balances[m] = (balances[m] || 0) + d; });
    if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) {
      throw new Error("Zero-sum invariant failed.");
    }

    tx.set(expRef, {
      groupId,
      cycleId,
      originalCycleId,
      expenseDateMillis: dateMs,
      isLateEntry,
      title: cleanTitle,
      category: String(category || "Other").slice(0, 40),
      amountPaise,
      paidByMemberId,
      splitType,
      splitsPaise,
      notes: String(notes || "").trim().slice(0, 300),
      deleted: false,
      createdBy: user.uid,
      updatedBy: user.uid,
      memberUids: group.memberUids,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    if (isLateEntry) {
      tx.set(adjRef, {
        groupId,
        cycleId,
        originalCycleId,
        type: "LATE_EXPENSE",
        sourceExpenseId: expRef.id,
        amountPaise,
        memberDeltasPaise: deltas,
        idempotencyKey: `late-expense:${expRef.id}`,
        reason: `Expense dated ${formatCycleLabel(originalCycleId)} entered after settlement`,
        createdBy: user.uid,
        memberUids: group.memberUids,
        createdAt: serverTimestamp()
      });
    }

    tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
    tx.set(auditRef, buildAuditPayload({
      groupId,
      cycleId,
      actionType: "EXPENSE_CREATED",
      targetId: expRef.id,
      targetLabel: cleanTitle,
      actorId: user.uid,
      actorNameStr: actor,
      reason: `Added expense in ${formatCycleLabel(cycleId)}`,
      beforeState: {},
      afterState: {
        title: cleanTitle,
        amount: formatInr(amountPaise),
        category: String(category || "Other"),
        paidBy: names[paidByMemberId] || paidByMemberId,
        splitType
      },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId,
      cycleId,
      type: isLateEntry ? "LATE_EXPENSE_ADJUSTMENT" : "EXPENSE_UPDATE",
      senderId: user.uid,
      senderName: actor,
      body: isLateEntry
        ? `Late expense "${cleanTitle}" (${formatInr(amountPaise)}) from ${formatCycleLabel(originalCycleId)} was carried into ${formatCycleLabel(cycleId)}.`
        : `Added "${cleanTitle}" (${formatInr(amountPaise)}) paid by ${names[paidByMemberId] || paidByMemberId}`,
      metadata: { expenseId: expRef.id, amount: formatInr(amountPaise), isLateEntry },
      memberUids: group.memberUids,
      createdAt: serverTimestamp()
    });
  });
}

export async function correctExpense(groupId, expenseId, { title, category, amountPaise, paidByMemberId, splitType, splitsPaise, notes = "", reason }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanTitle = String(title || "").trim().slice(0, 120);
  const cleanCategory = String(category || "Other").slice(0, 40);
  const cleanNotes = String(notes || "").trim().slice(0, 300);
  const cleanReason = String(reason || "").trim().slice(0, 300);
  if (!cleanTitle || !cleanReason) throw new Error("Title and correction reason are required.");
  if (Object.values(splitsPaise || {}).reduce((a, b) => a + b, 0) !== amountPaise) {
    throw new Error("Split shares must equal total amount.");
  }

  const groupRef = doc(db, "groups", groupId);
  const expRef = doc(db, "groups", groupId, "expenses", expenseId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const requestRef = doc(collection(db, "groups", groupId, "expense_change_requests"));
  const replacementRef = doc(collection(db, "groups", groupId, "expenses"));
  const revAdjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const repAdjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const actor = String(actorName(user) || "Member").slice(0, 80);

  const [adjSnap, existingPendingSnap] = await Promise.all([
    getDocs(query(collection(db, "groups", groupId, "adjustments"), where("sourceExpenseId", "==", expenseId))),
    getDocs(query(collection(db, "groups", groupId, "expense_change_requests"), where("expenseId", "==", expenseId), where("status", "==", "PENDING")))
  ]);
  const existingExpenseAdjs = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const hasLateAdj = existingExpenseAdjs.some((a) => a.type === "LATE_EXPENSE");

  const applied = await runTransaction(db, async (tx) => {
    const groupSnap = await tx.get(groupRef);
    const expSnap = await tx.get(expRef);
    if (!groupSnap.exists() || !expSnap.exists()) throw new Error("Expense or group not found.");
    const group = groupSnap.data();
    const existing = { id: expSnap.id, ...expSnap.data() };
    if (existing.deleted) throw new Error("Cannot correct a deleted expense.");
    const isClosed = (group.closedCycles || []).includes(existing.cycleId);
    const hasFinalReversal = existingExpenseAdjs.some((a) => isFinalExpenseReversal(existing, a, existingExpenseAdjs));
    if (isClosed && hasFinalReversal) {
      throw new Error("This closed-month expense already has a reversal adjustment. Edit the replacement entry instead.");
    }

    const originalCycleId = existing.originalCycleId || existing.cycleId;
    const isCrossCycle = Boolean(originalCycleId && originalCycleId !== existing.cycleId);
    const needsLateAdj = Boolean(existing.isLateEntry || isClosed || isCrossCycle || hasLateAdj);
    const postedCycleId = needsLateAdj ? group.activeCycleId : existing.cycleId;
    const names = memberNamesMap(group);
    const memberUids = Array.isArray(group.memberUids) ? group.memberUids : [];
    const requiresApproval = memberUids.length > 1;

    if (requiresApproval) {
      if (!existingPendingSnap.empty) {
        throw new Error("A change request is already pending for this expense. Confirm or cancel it first.");
      }
      const membersList = parsedMembers(group);
      const requesterMember = membersList.find((m) => m.uid === user.uid);
      const payerMember = membersList.find((m) => m.memberId === existing.paidByMemberId);
      tx.set(requestRef, {
        groupId,
        expenseId,
        changeType: "EDIT",
        status: "PENDING",
        cycleId: postedCycleId,
        isFromClosedCycle: isClosed,
        requestedByUid: user.uid,
        requestedByMemberId: requesterMember?.memberId || user.uid,
        requestedByName: actor,
        reason: cleanReason,
        originalPaidByMemberId: existing.paidByMemberId,
        originalPaidByUid: payerMember?.uid || "",
        groupAdminUid: group.createdBy || "",
        beforeTitle: existing.title || "",
        beforeCategory: existing.category || "Other",
        beforeAmountPaise: existing.amountPaise,
        beforePaidByMemberId: existing.paidByMemberId,
        beforeSplitType: existing.splitType || "EQUAL",
        beforeSplitsPaise: existing.splitsPaise || {},
        beforeNotes: existing.notes || "",
        proposedTitle: cleanTitle,
        proposedCategory: cleanCategory,
        proposedAmountPaise: amountPaise,
        proposedPaidByMemberId: paidByMemberId,
        proposedSplitType: splitType,
        proposedSplitsPaise: splitsPaise,
        proposedNotes: cleanNotes,
        reviewedByUid: "",
        reviewedByName: "",
        reviewNote: "",
        memberUids: group.memberUids,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      tx.set(auditRef, buildAuditPayload({
        groupId,
        cycleId: postedCycleId,
        actionType: "EXPENSE_CHANGE_REQUESTED",
        targetId: requestRef.id,
        targetLabel: `${cleanTitle} (Edit Request)`,
        actorId: user.uid,
        actorNameStr: actor,
        reason: cleanReason,
        beforeState: {
          title: existing.title,
          amount: formatInr(existing.amountPaise),
          paidBy: names[existing.paidByMemberId] || existing.paidByMemberId,
          status: "PENDING_CONFIRMATION"
        },
        afterState: {
          title: cleanTitle,
          amount: formatInr(amountPaise),
          paidBy: names[paidByMemberId] || paidByMemberId,
          status: "AWAITING_CONFIRMATION"
        },
        memberUids: group.memberUids
      }));
      return false;
    }

    const balances = { ...parsedBalances(group) };
    if (postedCycleId === group.activeCycleId) {
      balances[existing.paidByMemberId] = (balances[existing.paidByMemberId] || 0) - existing.amountPaise;
      Object.entries(existing.splitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) + s; });
      balances[paidByMemberId] = (balances[paidByMemberId] || 0) + amountPaise;
      Object.entries(splitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) - s; });
      if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) {
        throw new Error("Zero-sum invariant failed after correction.");
      }
    }

    const targetId = isClosed ? replacementRef.id : expenseId;
    if (isClosed) {
      tx.set(replacementRef, {
        groupId, cycleId: postedCycleId, originalCycleId,
        expenseDateMillis: existing.expenseDateMillis || Date.now(),
        isLateEntry: true,
        title: cleanTitle, category: cleanCategory,
        amountPaise, paidByMemberId, splitType, splitsPaise,
        notes: cleanNotes,
        deleted: false, createdBy: user.uid, updatedBy: user.uid,
        memberUids: group.memberUids,
        createdAt: serverTimestamp(), updatedAt: serverTimestamp()
      });
    } else {
      tx.update(expRef, {
        cycleId: postedCycleId, originalCycleId,
        expenseDateMillis: existing.expenseDateMillis || Date.now(),
        isLateEntry: needsLateAdj,
        title: cleanTitle, category: cleanCategory,
        amountPaise, paidByMemberId, splitType, splitsPaise,
        notes: cleanNotes,
        updatedBy: user.uid, updatedAt: serverTimestamp()
      });
    }

    if (needsLateAdj) {
      const oldD = expenseMemberDeltas(existing.amountPaise, existing.paidByMemberId, existing.splitsPaise || {});
      const revD = {};
      Object.entries(oldD).forEach(([k, v]) => { revD[k] = -v; });
      const newD = expenseMemberDeltas(amountPaise, paidByMemberId, splitsPaise);
      tx.set(revAdjRef, {
        groupId, cycleId: postedCycleId, originalCycleId, type: "EXPENSE_REVERSAL",
        sourceExpenseId: expenseId, amountPaise: -existing.amountPaise,
        memberDeltasPaise: revD, idempotencyKey: `late-expense-reversal:${expenseId}:${auditRef.id}`,
        reason: `Reverse previous values: ${cleanReason}`, createdBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
      tx.set(repAdjRef, {
        groupId, cycleId: postedCycleId, originalCycleId, type: "LATE_EXPENSE",
        sourceExpenseId: targetId, amountPaise,
        memberDeltasPaise: newD, idempotencyKey: `late-expense-revision:${targetId}:${auditRef.id}`,
        reason: `Replacement values: ${cleanReason}`, createdBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
    }

    tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: postedCycleId, actionType: "EXPENSE_CORRECTED",
      targetId, targetLabel: cleanTitle, actorId: user.uid, actorNameStr: actor, reason: cleanReason,
      beforeState: { title: existing.title, amount: formatInr(existing.amountPaise), paidBy: names[existing.paidByMemberId] || existing.paidByMemberId },
      afterState: { title: cleanTitle, amount: formatInr(amountPaise), paidBy: names[paidByMemberId] || paidByMemberId },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: postedCycleId,
      type: needsLateAdj ? "LATE_EXPENSE_ADJUSTMENT" : "EXPENSE_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `Expense "${cleanTitle}" corrected: ${formatInr(existing.amountPaise)} → ${formatInr(amountPaise)}.`,
      metadata: { expenseId: targetId, action: "CORRECTED" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
    return true;
  });
  return { applied, requestId: applied ? null : requestRef.id };
}

export async function deleteExpense(groupId, expenseId, reason = "Removed expense entry") {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "Removed expense entry").trim().slice(0, 300) || "Removed expense entry";
  const groupRef = doc(db, "groups", groupId);
  const expRef = doc(db, "groups", groupId, "expenses", expenseId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const requestRef = doc(collection(db, "groups", groupId, "expense_change_requests"));
  const revAdjRef = doc(db, "groups", groupId, "adjustments", `rev_del_${expenseId}`);
  const actor = String(actorName(user) || "Member").slice(0, 80);

  const [adjSnap, existingPendingSnap] = await Promise.all([
    getDocs(query(collection(db, "groups", groupId, "adjustments"), where("sourceExpenseId", "==", expenseId))),
    getDocs(query(collection(db, "groups", groupId, "expense_change_requests"), where("expenseId", "==", expenseId), where("status", "==", "PENDING")))
  ]);
  const existingExpenseAdjs = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const hasLateAdj = existingExpenseAdjs.some((a) => a.type === "LATE_EXPENSE");

  const applied = await runTransaction(db, async (tx) => {
    const groupSnap = await tx.get(groupRef);
    const expSnap = await tx.get(expRef);
    const revSnap = await tx.get(revAdjRef);
    if (!groupSnap.exists() || !expSnap.exists()) throw new Error("Expense not found.");
    const group = groupSnap.data();
    const existing = { id: expSnap.id, ...expSnap.data() };
    if (existing.deleted) return true;
    const isClosed = (group.closedCycles || []).includes(existing.cycleId);
    const hasFinalReversal = existingExpenseAdjs.some((a) => isFinalExpenseReversal(existing, a, existingExpenseAdjs));
    if (revSnap.exists() || (isClosed && hasFinalReversal)) throw new Error("This closed-month expense was already reversed.");
    const originalCycleId = existing.originalCycleId || existing.cycleId;
    const isCrossCycle = Boolean(originalCycleId && originalCycleId !== existing.cycleId);
    const needsLateAdj = Boolean(existing.isLateEntry || isClosed || isCrossCycle || hasLateAdj);
    const postedCycleId = needsLateAdj ? group.activeCycleId : existing.cycleId;
    const names = memberNamesMap(group);
    const memberUids = Array.isArray(group.memberUids) ? group.memberUids : [];
    const requiresApproval = memberUids.length > 1;

    if (requiresApproval) {
      if (!existingPendingSnap.empty) {
        throw new Error("A change request is already pending for this expense. Confirm or cancel it first.");
      }
      const membersList = parsedMembers(group);
      const requesterMember = membersList.find((m) => m.uid === user.uid);
      const payerMember = membersList.find((m) => m.memberId === existing.paidByMemberId);
      tx.set(requestRef, {
        groupId,
        expenseId,
        changeType: "DELETE",
        status: "PENDING",
        cycleId: postedCycleId,
        isFromClosedCycle: isClosed,
        requestedByUid: user.uid,
        requestedByMemberId: requesterMember?.memberId || user.uid,
        requestedByName: actor,
        reason: cleanReason,
        originalPaidByMemberId: existing.paidByMemberId,
        originalPaidByUid: payerMember?.uid || "",
        groupAdminUid: group.createdBy || "",
        beforeTitle: existing.title || "",
        beforeCategory: existing.category || "Other",
        beforeAmountPaise: existing.amountPaise,
        beforePaidByMemberId: existing.paidByMemberId,
        beforeSplitType: existing.splitType || "EQUAL",
        beforeSplitsPaise: existing.splitsPaise || {},
        beforeNotes: existing.notes || "",
        proposedTitle: existing.title || "",
        proposedCategory: existing.category || "Other",
        proposedAmountPaise: existing.amountPaise,
        proposedPaidByMemberId: existing.paidByMemberId,
        proposedSplitType: existing.splitType || "EQUAL",
        proposedSplitsPaise: existing.splitsPaise || {},
        proposedNotes: existing.notes || "",
        reviewedByUid: "",
        reviewedByName: "",
        reviewNote: "",
        memberUids: group.memberUids,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      tx.set(auditRef, buildAuditPayload({
        groupId,
        cycleId: postedCycleId,
        actionType: "EXPENSE_CHANGE_REQUESTED",
        targetId: requestRef.id,
        targetLabel: `${existing.title} (Delete Request)`,
        actorId: user.uid,
        actorNameStr: actor,
        reason: cleanReason,
        beforeState: {
          title: existing.title,
          amount: formatInr(existing.amountPaise),
          paidBy: names[existing.paidByMemberId] || existing.paidByMemberId,
          status: "ACTIVE"
        },
        afterState: {
          status: "DELETE_AWAITING_CONFIRMATION"
        },
        memberUids: group.memberUids
      }));
      return false;
    }

    const balances = { ...parsedBalances(group) };
    if (postedCycleId === group.activeCycleId) {
      balances[existing.paidByMemberId] = (balances[existing.paidByMemberId] || 0) - existing.amountPaise;
      Object.entries(existing.splitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) + s; });
      if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) throw new Error("Zero-sum invariant failed.");
    }

    if (needsLateAdj) {
      const oldD = expenseMemberDeltas(existing.amountPaise, existing.paidByMemberId, existing.splitsPaise || {});
      const revD = {};
      Object.entries(oldD).forEach(([k, v]) => { revD[k] = -v; });
      tx.set(revAdjRef, {
        groupId, cycleId: postedCycleId, originalCycleId, type: "EXPENSE_REVERSAL",
        sourceExpenseId: expenseId, amountPaise: -existing.amountPaise,
        memberDeltasPaise: revD, idempotencyKey: `late-expense-delete:${expenseId}:${auditRef.id}`,
        reason: `Reverse deleted expense: ${cleanReason}`, createdBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
    }
    if (!isClosed) {
      tx.update(expRef, {
        deleted: true, updatedBy: user.uid, updatedAt: serverTimestamp(),
        cycleId: postedCycleId, originalCycleId,
        expenseDateMillis: existing.expenseDateMillis || Date.now(),
        isLateEntry: needsLateAdj
      });
    }
    tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: postedCycleId, actionType: "EXPENSE_DELETED",
      targetId: expenseId, targetLabel: existing.title, actorId: user.uid, actorNameStr: actor, reason: cleanReason,
      beforeState: { title: existing.title, amount: formatInr(existing.amountPaise), paidBy: names[existing.paidByMemberId] || existing.paidByMemberId, status: "ACTIVE" },
      afterState: { title: existing.title, amount: "₹0.00", status: "DELETED" },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: postedCycleId,
      type: needsLateAdj ? "LATE_EXPENSE_ADJUSTMENT" : "EXPENSE_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `Expense "${existing.title}" (${formatInr(existing.amountPaise)}) was ${isClosed ? "reversed" : "removed"}.`,
      metadata: { expenseId, action: "DELETED" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
    return true;
  });
  return { applied, requestId: applied ? null : requestRef.id };
}

export async function reviewExpenseChangeRequest(groupId, requestId, { approve, reviewNote = "" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const actor = String(actorName(user) || "Member").slice(0, 80);
  const cleanNote = String(reviewNote || "").trim().slice(0, 300);

  const groupRef = doc(db, "groups", groupId);
  const requestRef = doc(db, "groups", groupId, "expense_change_requests", requestId);
  const isAppOwner = Boolean(
    user.emailVerified && String(user.email || "").toLowerCase() === PANGU_CREATOR_EMAIL.toLowerCase()
  );
  const [preReqSnap, preGroupSnap] = await Promise.all([getDoc(requestRef), getDoc(groupRef)]);
  if (!preReqSnap.exists()) throw new Error("Change request not found.");
  const preReq = preReqSnap.data();
  const preGroup = preGroupSnap.exists() ? preGroupSnap.data() : {};
  if (preReq.status !== "PENDING") throw new Error("This change request was already processed.");
  if (preReq.requestedByUid === user.uid && preGroup.createdBy !== user.uid && !isAppOwner) {
    throw new Error("You cannot review your own change request. Original payer, group admin, or another member must confirm it.");
  }

  const expRef = doc(db, "groups", groupId, "expenses", preReq.expenseId);
  const revDelRef = doc(db, "groups", groupId, "adjustments", `rev_del_${preReq.expenseId}`);
  const revEditRef = doc(collection(db, "groups", groupId, "adjustments"));
  const repExpRef = doc(collection(db, "groups", groupId, "expenses"));
  const repAdjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));

  const existingExpenseAdjs = approve
    ? (await getDocs(query(collection(db, "groups", groupId, "adjustments"), where("sourceExpenseId", "==", preReq.expenseId))))
        .docs.map((d) => ({ id: d.id, ...d.data() }))
    : [];

  await runTransaction(db, async (tx) => {
    const groupSnap = await tx.get(groupRef);
    const reqSnap = await tx.get(requestRef);
    const expSnap = await tx.get(expRef);
    const revDelSnap = approve ? await tx.get(revDelRef) : null;
    if (!groupSnap.exists() || !reqSnap.exists()) throw new Error("Group or change request not found.");
    const group = groupSnap.data();
    const req = reqSnap.data();
    if (req.status !== "PENDING") throw new Error("This change request was already processed.");
    if (req.requestedByUid === user.uid && group.createdBy !== user.uid && !isAppOwner) {
      throw new Error("You cannot review your own change request.");
    }
    const names = memberNamesMap(group);

    if (!approve) {
      tx.update(requestRef, {
        status: "REJECTED",
        reviewedByUid: user.uid,
        reviewedByName: actor,
        reviewNote: cleanNote,
        reviewedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
        memberUids: group.memberUids
      });
      tx.set(auditRef, buildAuditPayload({
        groupId,
        cycleId: req.cycleId || group.activeCycleId,
        actionType: "EXPENSE_CHANGE_REJECTED",
        targetId: requestId,
        targetLabel: req.beforeTitle || "Expense change",
        actorId: user.uid,
        actorNameStr: actor,
        reason: cleanNote || `Rejected ${req.changeType.toLowerCase()} request by ${req.requestedByName}`,
        beforeState: { status: "PENDING", requestedBy: req.requestedByName, changeType: req.changeType },
        afterState: { status: "REJECTED", reviewedBy: actor },
        memberUids: group.memberUids
      }));
      tx.set(msgRef, {
        groupId,
        cycleId: req.cycleId || group.activeCycleId,
        type: "EXPENSE_UPDATE",
        senderId: user.uid,
        senderName: actor,
        body: `${actor} rejected ${req.requestedByName}'s ${req.changeType.toLowerCase()} request for "${req.beforeTitle}". Original expense unchanged.`,
        metadata: { requestId, expenseId: req.expenseId, action: "CHANGE_REJECTED" },
        memberUids: group.memberUids,
        createdAt: serverTimestamp()
      });
      return;
    }

    if (!expSnap.exists()) throw new Error("Original expense not found.");
    const existing = { id: expSnap.id, ...expSnap.data() };
    if (existing.deleted) throw new Error("Expense was already deleted.");
    const isClosed = (group.closedCycles || []).includes(existing.cycleId);
    const hasLateAdj = existingExpenseAdjs.some((a) => a.type === "LATE_EXPENSE");
    const hasFinalReversal = existingExpenseAdjs.some((a) => isFinalExpenseReversal(existing, a, existingExpenseAdjs));
    if (revDelSnap?.exists() || (isClosed && hasFinalReversal)) {
      throw new Error("This closed-month expense already has a final reversal adjustment.");
    }
    const originalCycleId = existing.originalCycleId || existing.cycleId;
    const isCrossCycle = Boolean(originalCycleId && originalCycleId !== existing.cycleId);
    const needsLateAdj = Boolean(existing.isLateEntry || isClosed || isCrossCycle || hasLateAdj);
    const postedCycleId = needsLateAdj ? group.activeCycleId : existing.cycleId;
    const balances = { ...parsedBalances(group) };

    if (req.changeType === "DELETE") {
      if (postedCycleId === group.activeCycleId) {
        balances[existing.paidByMemberId] = (balances[existing.paidByMemberId] || 0) - existing.amountPaise;
        Object.entries(existing.splitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) + s; });
        if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) throw new Error("Zero-sum invariant failed.");
      }
      if (needsLateAdj) {
        const oldD = expenseMemberDeltas(existing.amountPaise, existing.paidByMemberId, existing.splitsPaise || {});
        const revD = {};
        Object.entries(oldD).forEach(([k, v]) => { revD[k] = -v; });
        tx.set(revDelRef, {
          groupId, cycleId: postedCycleId, originalCycleId, type: "EXPENSE_REVERSAL",
          sourceExpenseId: req.expenseId, sourceChangeRequestId: requestId, amountPaise: -existing.amountPaise,
          memberDeltasPaise: revD, idempotencyKey: `late-expense-delete:${req.expenseId}:${auditRef.id}`,
          reason: `Confirmed delete (${req.requestedByName}): ${req.reason}`, createdBy: user.uid,
          memberUids: group.memberUids, createdAt: serverTimestamp()
        });
      }
      if (!isClosed) {
        tx.update(expRef, {
          deleted: true, lastChangeRequestId: requestId, updatedBy: user.uid, updatedAt: serverTimestamp(),
          cycleId: postedCycleId, originalCycleId,
          expenseDateMillis: existing.expenseDateMillis || Date.now(),
          isLateEntry: needsLateAdj
        });
      }
      tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
      tx.update(requestRef, {
        status: "APPROVED", reviewedByUid: user.uid, reviewedByName: actor, reviewNote: cleanNote,
        reviewedAt: serverTimestamp(), updatedAt: serverTimestamp(), memberUids: group.memberUids
      });
      tx.set(auditRef, buildAuditPayload({
        groupId, cycleId: postedCycleId, actionType: "EXPENSE_CHANGE_APPROVED",
        targetId: req.expenseId, targetLabel: existing.title, actorId: user.uid, actorNameStr: actor,
        reason: `Confirmed delete requested by ${req.requestedByName}: ${req.reason}${cleanNote ? ` (${cleanNote})` : ""}`.slice(0, 300),
        beforeState: { title: existing.title, amount: formatInr(existing.amountPaise), paidBy: names[existing.paidByMemberId] || existing.paidByMemberId, status: "ACTIVE" },
        afterState: { title: existing.title, amount: "₹0.00", status: "DELETED", confirmedBy: actor },
        memberUids: group.memberUids
      }));
      tx.set(msgRef, {
        groupId, cycleId: postedCycleId,
        type: needsLateAdj ? "LATE_EXPENSE_ADJUSTMENT" : "EXPENSE_UPDATE",
        senderId: user.uid, senderName: actor,
        body: `Expense "${existing.title}" (${formatInr(existing.amountPaise)}) was ${isClosed ? "reversed" : "removed"} (requested by ${req.requestedByName}, confirmed by ${actor}).`,
        metadata: { expenseId: req.expenseId, requestId, action: "DELETED" },
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
      return;
    }

    // EDIT approval
    if (postedCycleId === group.activeCycleId) {
      balances[existing.paidByMemberId] = (balances[existing.paidByMemberId] || 0) - existing.amountPaise;
      Object.entries(existing.splitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) + s; });
      balances[req.proposedPaidByMemberId] = (balances[req.proposedPaidByMemberId] || 0) + req.proposedAmountPaise;
      Object.entries(req.proposedSplitsPaise || {}).forEach(([m, s]) => { balances[m] = (balances[m] || 0) - s; });
      if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) throw new Error("Zero-sum invariant failed.");
    }

    const targetId = isClosed ? repExpRef.id : req.expenseId;
    if (isClosed) {
      tx.set(repExpRef, {
        groupId, cycleId: postedCycleId, originalCycleId,
        expenseDateMillis: existing.expenseDateMillis || Date.now(),
        isLateEntry: true,
        title: req.proposedTitle, category: req.proposedCategory,
        amountPaise: req.proposedAmountPaise, paidByMemberId: req.proposedPaidByMemberId,
        splitType: req.proposedSplitType, splitsPaise: req.proposedSplitsPaise,
        notes: req.proposedNotes || "", lastChangeRequestId: requestId,
        deleted: false, createdBy: user.uid, updatedBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp(), updatedAt: serverTimestamp()
      });
    } else {
      tx.update(expRef, {
        cycleId: postedCycleId, originalCycleId,
        expenseDateMillis: existing.expenseDateMillis || Date.now(),
        isLateEntry: needsLateAdj,
        title: req.proposedTitle, category: req.proposedCategory,
        amountPaise: req.proposedAmountPaise, paidByMemberId: req.proposedPaidByMemberId,
        splitType: req.proposedSplitType, splitsPaise: req.proposedSplitsPaise,
        notes: req.proposedNotes || "", lastChangeRequestId: requestId,
        updatedBy: user.uid, updatedAt: serverTimestamp()
      });
    }

    if (needsLateAdj) {
      const oldD = expenseMemberDeltas(existing.amountPaise, existing.paidByMemberId, existing.splitsPaise || {});
      const revD = {};
      Object.entries(oldD).forEach(([k, v]) => { revD[k] = -v; });
      const newD = expenseMemberDeltas(req.proposedAmountPaise, req.proposedPaidByMemberId, req.proposedSplitsPaise || {});
      tx.set(revEditRef, {
        groupId, cycleId: postedCycleId, originalCycleId, type: "EXPENSE_REVERSAL",
        sourceExpenseId: req.expenseId, sourceChangeRequestId: requestId, amountPaise: -existing.amountPaise,
        memberDeltasPaise: revD, idempotencyKey: `late-expense-reversal:${req.expenseId}:${auditRef.id}`,
        reason: `Reverse previous values (${req.requestedByName}): ${req.reason}`, createdBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
      tx.set(repAdjRef, {
        groupId, cycleId: postedCycleId, originalCycleId, type: "LATE_EXPENSE",
        sourceExpenseId: targetId, sourceChangeRequestId: requestId, amountPaise: req.proposedAmountPaise,
        memberDeltasPaise: newD, idempotencyKey: `late-expense-revision:${targetId}:${auditRef.id}`,
        reason: `Confirmed edit (${req.requestedByName}): ${req.reason}`, createdBy: user.uid,
        memberUids: group.memberUids, createdAt: serverTimestamp()
      });
    }

    tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
    tx.update(requestRef, {
      status: "APPROVED", reviewedByUid: user.uid, reviewedByName: actor, reviewNote: cleanNote,
      reviewedAt: serverTimestamp(), updatedAt: serverTimestamp(), memberUids: group.memberUids
    });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: postedCycleId, actionType: "EXPENSE_CHANGE_APPROVED",
      targetId, targetLabel: req.proposedTitle, actorId: user.uid, actorNameStr: actor,
      reason: `Confirmed edit requested by ${req.requestedByName}: ${req.reason}${cleanNote ? ` (${cleanNote})` : ""}`.slice(0, 300),
      beforeState: { title: existing.title, amount: formatInr(existing.amountPaise), paidBy: names[existing.paidByMemberId] || existing.paidByMemberId },
      afterState: { title: req.proposedTitle, amount: formatInr(req.proposedAmountPaise), paidBy: names[req.proposedPaidByMemberId] || req.proposedPaidByMemberId, confirmedBy: actor },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: postedCycleId,
      type: needsLateAdj ? "LATE_EXPENSE_ADJUSTMENT" : "EXPENSE_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `Expense "${req.proposedTitle}" updated: ${formatInr(existing.amountPaise)} → ${formatInr(req.proposedAmountPaise)} (requested by ${req.requestedByName}, confirmed by ${actor}).`,
      metadata: { expenseId: targetId, requestId, action: "CORRECTED" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
  });
}

export async function cancelExpenseChangeRequest(groupId, requestId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const actor = String(actorName(user) || "Member").slice(0, 80);
  const groupRef = doc(db, "groups", groupId);
  const requestRef = doc(db, "groups", groupId, "expense_change_requests", requestId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));

  await runTransaction(db, async (tx) => {
    const groupSnap = await tx.get(groupRef);
    const reqSnap = await tx.get(requestRef);
    if (!groupSnap.exists() || !reqSnap.exists()) throw new Error("Change request not found.");
    const group = groupSnap.data();
    const req = reqSnap.data();
    if (req.status !== "PENDING") throw new Error("Only pending requests can be cancelled.");
    if (req.requestedByUid !== user.uid) throw new Error("Only the requester can cancel this change request.");

    tx.update(requestRef, {
      status: "CANCELLED",
      reviewedByUid: user.uid,
      reviewedByName: actor,
      reviewNote: "Cancelled by requester",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
      memberUids: group.memberUids
    });
    tx.set(auditRef, buildAuditPayload({
      groupId,
      cycleId: req.cycleId || group.activeCycleId,
      actionType: "EXPENSE_CHANGE_CANCELLED",
      targetId: requestId,
      targetLabel: req.beforeTitle || "Expense change",
      actorId: user.uid,
      actorNameStr: actor,
      reason: "Cancelled pending change request",
      beforeState: { status: "PENDING", changeType: req.changeType },
      afterState: { status: "CANCELLED" },
      memberUids: group.memberUids
    }));
  });
}

export async function reconcileOrphanedLateExpenseReversal(groupId, expenseId, reason = "Reconcile missing reversal for deleted late expense") {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "Reconcile missing reversal for deleted late expense").trim().slice(0, 300);
  const groupRef = doc(db, "groups", groupId);
  const expRef = doc(db, "groups", groupId, "expenses", expenseId);
  const defaultRevAdjRef = doc(db, "groups", groupId, "adjustments", `rev_del_${expenseId}`);
  const fallbackRevAdjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  const [expAllSnap, stlAllSnap, adjAllSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments"))
  ]);
  const allExpenses = expAllSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const allSettlements = stlAllSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const allAdjustments = adjAllSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  const allSourceAdjs = allAdjustments.filter((a) => a.sourceExpenseId === expenseId);
  const lateAdjustments = allSourceAdjs.filter((a) => a.type === "LATE_EXPENSE");
  if (lateAdjustments.length === 0) throw new Error("No late-expense adjustment found for this expense.");

  const netDeltas = {};
  for (const adj of allSourceAdjs) {
    Object.entries(adj.memberDeltasPaise || {}).forEach(([k, v]) => {
      netDeltas[k] = (netDeltas[k] || 0) + Math.round(Number(v) || 0);
    });
  }
  const revDeltas = {};
  Object.entries(netDeltas).forEach(([k, v]) => {
    if (v !== 0) revDeltas[k] = -v;
  });
  if (Object.keys(revDeltas).length === 0) return;
  if (Object.values(revDeltas).reduce((a, b) => a + b, 0) !== 0) {
    throw new Error("Reversal adjustment violates zero-sum invariant.");
  }

  const latestLateAdj = lateAdjustments[lateAdjustments.length - 1];
  const absAmount = Math.max(1, Math.abs(Object.values(revDeltas).filter((v) => v > 0).reduce((a, b) => a + b, 0)));

  await runTransaction(db, async (tx) => {
    const groupSnap = await tx.get(groupRef);
    const expSnap = await tx.get(expRef);
    const defaultRevSnap = await tx.get(defaultRevAdjRef);
    if (!groupSnap.exists() || !expSnap.exists()) throw new Error("Expense not found.");
    const group = groupSnap.data();
    const expense = expSnap.data();
    if (!expense.deleted) throw new Error("Only deleted late-entry expenses can be reconciled here.");

    const useFallbackDoc = defaultRevSnap.exists();
    const targetRevRef = useFallbackDoc ? fallbackRevAdjRef : defaultRevAdjRef;
    const closedSet = new Set(group.closedCycles || []);
    const targetCycleId = closedSet.has(latestLateAdj.cycleId)
      ? group.activeCycleId
      : (latestLateAdj.cycleId || group.activeCycleId);
    const origCycle = latestLateAdj.originalCycleId || expense.originalCycleId || targetCycleId;
    const idempotencyKey = useFallbackDoc
      ? `late-expense-reconcile-delete:${expenseId}:${auditRef.id}`
      : `late-expense-reconcile-delete:${expenseId}`;
    const syntheticRev = {
      id: targetRevRef.id,
      cycleId: targetCycleId,
      originalCycleId: origCycle,
      type: "EXPENSE_REVERSAL",
      sourceExpenseId: expenseId,
      memberDeltasPaise: revDeltas,
      idempotencyKey
    };
    const nextAllAdjustments = [...allAdjustments, syntheticRev];
    const memberIds = Object.keys(group.members || {});
    const expectedActiveOpening = computeExpectedOpeningBalances({
      targetCycleId: group.activeCycleId,
      closedCycles: group.closedCycles || [],
      storedOpeningsByCycle: group.openingBalancesByCycle || {},
      memberIds,
      expenses: allExpenses,
      settlements: allSettlements,
      adjustments: nextAllAdjustments
    });
    const nextOpenings = { ...(group.openingBalancesByCycle || {}), [group.activeCycleId]: expectedActiveOpening };
    const activeSummary = computeCycleSummary({
      cycleId: group.activeCycleId,
      memberIds,
      openingBalancesPaise: expectedActiveOpening,
      expenses: allExpenses,
      settlements: allSettlements,
      adjustments: nextAllAdjustments
    });

    tx.set(targetRevRef, {
      groupId,
      cycleId: targetCycleId,
      originalCycleId: origCycle,
      type: "EXPENSE_REVERSAL",
      sourceExpenseId: expenseId,
      amountPaise: -absAmount,
      memberDeltasPaise: revDeltas,
      idempotencyKey,
      reason: `Reverse previously deleted late expense "${expense.title}" from ${formatCycleLabel(origCycle)}`.slice(0, 300),
      createdBy: user.uid,
      memberUids: group.memberUids,
      createdAt: serverTimestamp()
    });
    tx.update(groupRef, {
      openingBalancesByCycle: nextOpenings,
      memberBalancesPaise: activeSummary.closingBalancesPaise,
      updatedAt: serverTimestamp()
    });
    tx.set(auditRef, buildAuditPayload({
      groupId,
      cycleId: targetCycleId,
      actionType: "EXPENSE_DELETED",
      targetId: expenseId,
      targetLabel: `Reconciled reversal: ${expense.title}`,
      actorId: user.uid,
      actorNameStr: actor,
      reason: cleanReason,
      beforeState: { sourceExpenseId: expenseId, unreversedLateAdjustmentPaise: String(absAmount) },
      afterState: { reversalAdjustmentId: targetRevRef.id, reversalAmountPaise: String(-absAmount) },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId,
      cycleId: targetCycleId,
      type: "LATE_EXPENSE_ADJUSTMENT",
      senderId: user.uid,
      senderName: actor,
      body: `Reconciled missing reversal for deleted late expense "${expense.title}" (${formatInr(absAmount)}). Balances are now synced.`,
      metadata: { expenseId, reversalAdjustmentId: targetRevRef.id, originalCycleId: origCycle },
      memberUids: group.memberUids,
      createdAt: serverTimestamp()
    });
  });
}

export async function reconcileGroupBalances(groupId) {
  return await reconcileCarryForwardAndBalances(groupId);
}

function computeExpectedOpeningBalancesChain({
  targetCycleId,
  closedCycles = [],
  storedOpeningsByCycle = {},
  memberIds = [],
  expenses = [],
  settlements = [],
  adjustments = []
}) {
  const sortedClosed = [...new Set(closedCycles || [])].sort((a, b) => compareCycles(a, b));
  if (sortedClosed.length === 0) {
    const raw = storedOpeningsByCycle?.[targetCycleId] || {};
    return Object.fromEntries(Object.entries(raw).filter(([, v]) => Math.round(Number(v) || 0) !== 0));
  }
  const rebuilt = {};
  const firstCycle = sortedClosed[0];
  let carry = Object.fromEntries(
    Object.entries(storedOpeningsByCycle?.[firstCycle] || {})
      .map(([k, v]) => [k, Math.round(Number(v) || 0)])
      .filter(([, v]) => v !== 0)
  );
  rebuilt[firstCycle] = carry;
  for (const cycle of sortedClosed) {
    const summary = computeCycleSummary({
      cycleId: cycle,
      memberIds,
      openingBalancesPaise: carry,
      expenses,
      settlements,
      adjustments
    });
    carry = summary.carryForwardBalancesPaise;
    rebuilt[nextCycleId(cycle)] = carry;
  }
  return rebuilt[targetCycleId] || {};
}

export async function reconcileCarryForwardAndBalances(groupId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const [expSnap, setSnap, adjSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments"))
  ]);
  const expenses = expSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const settlements = setSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const adjustments = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const memberIds = Object.keys(group.members || {});
    const sortedClosed = [...new Set(group.closedCycles || [])].sort((a, b) => compareCycles(a, b));
    const storedOpenings = {};
    Object.entries(group.openingBalancesByCycle || {}).forEach(([cycle, map]) => {
      const clean = {};
      Object.entries(map || {}).forEach(([k, v]) => {
        const val = Math.round(Number(v) || 0);
        if (val !== 0) clean[k] = val;
      });
      storedOpenings[cycle] = clean;
    });

    const rebuiltOpenings = {};
    if (sortedClosed.length > 0) {
      let carry = storedOpenings[sortedClosed[0]] || {};
      rebuiltOpenings[sortedClosed[0]] = carry;
      for (const cycle of sortedClosed) {
        const summary = computeCycleSummary({
          cycleId: cycle,
          memberIds,
          openingBalancesPaise: carry,
          expenses,
          settlements,
          adjustments
        });
        carry = summary.carryForwardBalancesPaise;
        rebuiltOpenings[nextCycleId(cycle)] = carry;
      }
      rebuiltOpenings[group.activeCycleId] = computeExpectedOpeningBalancesChain({
        targetCycleId: group.activeCycleId,
        closedCycles: sortedClosed,
        storedOpeningsByCycle: storedOpenings,
        memberIds,
        expenses,
        settlements,
        adjustments
      });
    } else {
      rebuiltOpenings[group.activeCycleId] = storedOpenings[group.activeCycleId] || {};
    }

    const activeSummary = computeCycleSummary({
      cycleId: group.activeCycleId,
      memberIds,
      openingBalancesPaise: rebuiltOpenings[group.activeCycleId] || {},
      expenses,
      settlements,
      adjustments
    });

    const norm = (obj) => Object.entries(obj || {})
      .filter(([, v]) => Math.round(Number(v) || 0) !== 0)
      .sort(([a], [b]) => a.localeCompare(b));
    const normMapOfMaps = (outer) => Object.entries(outer || {})
      .map(([k, inner]) => [k, norm(inner)])
      .filter(([, entries]) => entries.length > 0)
      .sort(([a], [b]) => a.localeCompare(b));

    const balancesMatch = JSON.stringify(norm(parsedBalances(group))) === JSON.stringify(norm(activeSummary.closingBalancesPaise));
    const openingsMatch = JSON.stringify(normMapOfMaps(storedOpenings)) === JSON.stringify(normMapOfMaps(rebuiltOpenings));
    if (balancesMatch && openingsMatch) return false;

    tx.update(groupRef, {
      openingBalancesByCycle: rebuiltOpenings,
      memberBalancesPaise: activeSummary.closingBalancesPaise,
      updatedAt: serverTimestamp()
    });
    return true;
  });
}

export async function ownerArchiveAndCreateFreshGroup(groupId, reason) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "").trim().slice(0, 240);
  if (!cleanReason) throw new Error("Please enter a reason to archive and start fresh.");

  const oldGroupRef = doc(db, "groups", groupId);
  const newGroupRef = doc(collection(db, "groups"));
  const initialCycle = currentCycleId();

  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(oldGroupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const oldGroup = snap.data();
    if (oldGroup.createdBy !== user.uid || !(oldGroup.memberUids || []).includes(user.uid)) {
      throw new Error("Only the group owner can archive and recreate this group.");
    }

    const activeMembers = parsedMembers(oldGroup).filter((m) => m.active);
    const newMembersMap = {};
    const newBalancesMap = {};
    for (const m of activeMembers) {
      newMembersMap[m.memberId] = memberToMap({
        memberId: m.memberId,
        name: m.name,
        phone: m.phone,
        email: m.email,
        upiId: m.upiId,
        uid: m.uid,
        active: true
      });
      newBalancesMap[m.memberId] = 0;
    }
    const identityIndex = buildMemberIdentityIndex(newMembersMap);
    const activeIds = Object.keys(newMembersMap);
    const linkedUids = [...new Set([
      ...activeMembers.map((m) => m.uid).filter(Boolean),
      user.uid
    ])];

    tx.update(oldGroupRef, {
      archived: true,
      archivedAt: serverTimestamp(),
      archivedBy: user.uid,
      ownerArchiveReason: cleanReason,
      updatedAt: serverTimestamp()
    });

    tx.set(newGroupRef, {
      name: String(oldGroup.name || "New Group").trim().slice(0, 80) || "New Group",
      description: String(oldGroup.description || "").trim().slice(0, 240),
      currency: String(oldGroup.currency || "INR").trim().toUpperCase() || "INR",
      createdBy: user.uid,
      memberUids: linkedUids,
      activeMemberIds: activeIds,
      memberEmails: Object.keys(identityIndex).sort(),
      memberIdentityByEmail: identityIndex,
      archived: false,
      members: newMembersMap,
      activeCycleId: initialCycle,
      closedCycles: [],
      processedTransactions: [],
      openingBalancesByCycle: { [initialCycle]: {} },
      memberBalancesPaise: newBalancesMap,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    return newGroupRef.id;
  });
}

export async function ownerResetGroupFresh(groupId, reason) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "").trim().slice(0, 300);
  if (!cleanReason) throw new Error("Please enter a reason to reset this group.");

  const groupRef = doc(db, "groups", groupId);
  const preSnap = await getDoc(groupRef);
  if (!preSnap.exists()) throw new Error("Group not found.");
  const preGroup = preSnap.data();
  if (preGroup.createdBy !== user.uid || !(preGroup.memberUids || []).includes(user.uid)) {
    throw new Error("Only the group owner can reset this group.");
  }

  const [expSnap, setSnap, adjSnap, msgSnap, reqSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments")),
    getDocs(collection(db, "groups", groupId, "messages")),
    getDocs(collection(db, "groups", groupId, "expense_change_requests"))
  ]);
  const allDeleteRefs = [
    ...expSnap.docs.map((d) => d.ref),
    ...setSnap.docs.map((d) => d.ref),
    ...adjSnap.docs.map((d) => d.ref),
    ...msgSnap.docs.map((d) => d.ref),
    ...reqSnap.docs.map((d) => d.ref)
  ];

  const chunkSize = 400;
  const chunks = [];
  for (let i = 0; i < allDeleteRefs.length; i += chunkSize) {
    chunks.push(allDeleteRefs.slice(i, i + chunkSize));
  }
  const currentCycle = currentCycleId();
  const baseZeroBalances = Object.fromEntries(Object.keys(preGroup.members || {}).map((k) => [k, 0]));
  let runningResetCount = Number.isInteger(preGroup.resetCount) ? preGroup.resetCount : 0;

  // If > 400 docs exist, intermediate batches update resetCount alongside deletes so Firestore rules pass per batch.
  if (chunks.length > 1) {
    for (let i = 0; i < chunks.length - 1; i += 1) {
      runningResetCount += 1;
      const batch = writeBatch(db);
      chunks[i].forEach((ref) => batch.delete(ref));
      batch.update(groupRef, {
        activeCycleId: currentCycle,
        closedCycles: [],
        processedTransactions: [],
        openingBalancesByCycle: {},
        memberBalancesPaise: baseZeroBalances,
        pendingRolloverRevert: null,
        autoRolloverPausedCycle: null,
        resetCount: runningResetCount,
        lastResetAt: serverTimestamp(),
        lastResetBy: user.uid,
        updatedAt: serverTimestamp()
      });
      await batch.commit();
    }
  }

  const finalDeleteChunk = chunks.length > 0 ? chunks[chunks.length - 1] : [];
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = String(actorName(user) || "Owner").slice(0, 80);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    if (group.createdBy !== user.uid || !(group.memberUids || []).includes(user.uid)) {
      throw new Error("Only the group owner can reset this group.");
    }
    finalDeleteChunk.forEach((ref) => tx.delete(ref));

    const zeroBalances = Object.fromEntries(Object.keys(group.members || {}).map((k) => [k, 0]));
    const nextResetCount = (Number.isInteger(group.resetCount) ? group.resetCount : runningResetCount) + 1;

    tx.update(groupRef, {
      activeCycleId: currentCycle,
      closedCycles: [],
      processedTransactions: [],
      openingBalancesByCycle: {},
      memberBalancesPaise: zeroBalances,
      pendingRolloverRevert: null,
      autoRolloverPausedCycle: null,
      resetCount: nextResetCount,
      lastResetAt: serverTimestamp(),
      lastResetBy: user.uid,
      updatedAt: serverTimestamp()
    });
    tx.set(auditRef, buildAuditPayload({
      groupId,
      cycleId: currentCycle,
      actionType: "GROUP_RESET",
      targetId: groupId,
      targetLabel: `${group.name} • Reset #${nextResetCount}`,
      actorId: user.uid,
      actorNameStr: actor,
      reason: cleanReason,
      beforeState: {
        activeCycleId: group.activeCycleId,
        closedCycles: String((group.closedCycles || []).length),
        deletedDocs: String(allDeleteRefs.length)
      },
      afterState: {
        activeCycleId: currentCycle,
        closedCycles: "0",
        balances: "₹0.00"
      },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId,
      cycleId: currentCycle,
      type: "CARRY_FORWARD",
      senderId: user.uid,
      senderName: actor,
      body: `Group ledger reset by owner ${actor} to a clean ₹0.00 baseline in ${formatCycleLabel(currentCycle)}. Reason: ${cleanReason}`,
      metadata: { resetCount: String(nextResetCount), cycleId: currentCycle },
      memberUids: group.memberUids,
      createdAt: serverTimestamp()
    });
  });
}

// --- Settlements ---

export async function initiateSettlement(groupId, { fromMemberId, toMemberId, expectedAmountPaise, actualPaidPaise, paymentMethod = "UPI", upiId = "", upiTxnId = "", note = "" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  if (actualPaidPaise <= 0) throw new Error("Amount must be greater than ₹0.00.");
  const variance = computeSettlementVariance(expectedAmountPaise, actualPaidPaise);
  const cleanTxn = String(upiTxnId || "").trim() || `PGU-${Date.now()}`;
  const groupRef = doc(db, "groups", groupId);
  const sRef = doc(collection(db, "groups", groupId, "settlements"));
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const dup = (group.processedTransactions || []).some((t) => String(t).toLowerCase() === cleanTxn.toLowerCase());
    if (dup) throw new Error(`Duplicate transaction ID '${cleanTxn}' already processed.`);
    const names = memberNamesMap(group);

    tx.set(sRef, {
      groupId, cycleId: group.activeCycleId,
      fromMemberId, toMemberId,
      expectedAmountPaise, actualPaidPaise,
      variancePaise: variance.variancePaise,
      varianceType: variance.varianceType,
      status: "PENDING_CONFIRMATION",
      paymentMethod,
      upiId: String(upiId || "").trim().slice(0, 120),
      upiTxnId: cleanTxn.slice(0, 120),
      note: String(note || "").trim().slice(0, 240),
      initiatedBy: user.uid,
      memberUids: group.memberUids,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: group.activeCycleId, actionType: "SETTLEMENT_INITIATED",
      targetId: sRef.id, targetLabel: `${names[fromMemberId] || fromMemberId} → ${names[toMemberId] || toMemberId}`,
      actorId: user.uid, actorNameStr: actor,
      reason: paymentMethod === "UPI" ? "UPI payment initiated (awaiting confirmation)" : "Manual settlement logged (awaiting confirmation)",
      beforeState: { status: "NONE" },
      afterState: { status: "PENDING_CONFIRMATION", actualPaid: formatInr(actualPaidPaise), upiTxnId: cleanTxn },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: group.activeCycleId, type: "SETTLEMENT_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `${names[fromMemberId] || fromMemberId} initiated ${formatInr(actualPaidPaise)} to ${names[toMemberId] || toMemberId}. Awaiting confirmation.`,
      metadata: { settlementId: sRef.id, status: "PENDING_CONFIRMATION" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
  });
}

export async function confirmSettlement(groupId, settlementId, { actualPaidPaise, note = "" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const sRef = doc(db, "groups", groupId, "settlements", settlementId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  await runTransaction(db, async (tx) => {
    const gSnap = await tx.get(groupRef);
    const sSnap = await tx.get(sRef);
    if (!gSnap.exists() || !sSnap.exists()) throw new Error("Settlement not found.");
    const group = gSnap.data();
    const s = sSnap.data();
    if (s.status !== "PENDING_CONFIRMATION") throw new Error(`Settlement is already ${s.status}.`);
    if (s.cycleId !== group.activeCycleId || (group.closedCycles || []).includes(s.cycleId)) {
      throw new Error("This pending settlement belongs to a closed month. Cancel it and log in the active cycle.");
    }
    const finalPaid = actualPaidPaise || s.actualPaidPaise;
    if (finalPaid <= 0) throw new Error("Amount must be positive.");
    const variance = computeSettlementVariance(s.expectedAmountPaise, finalPaid);
    const balances = { ...parsedBalances(group) };
    balances[s.fromMemberId] = (balances[s.fromMemberId] || 0) + finalPaid;
    balances[s.toMemberId] = (balances[s.toMemberId] || 0) - finalPaid;
    if (Object.values(balances).reduce((a, b) => a + b, 0) !== 0) throw new Error("Zero-sum invariant failed.");
    const names = memberNamesMap(group);
    const processed = [...new Set([...(group.processedTransactions || []), s.upiTxnId])];

    tx.update(sRef, {
      status: "CONFIRMED", confirmedBy: user.uid,
      actualPaidPaise: finalPaid,
      variancePaise: variance.variancePaise,
      varianceType: variance.varianceType,
      note: String(note || s.note || "").trim().slice(0, 240),
      updatedAt: serverTimestamp()
    });
    tx.update(groupRef, { memberBalancesPaise: balances, processedTransactions: processed, updatedAt: serverTimestamp() });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: s.cycleId, actionType: "SETTLEMENT_CONFIRMED",
      targetId: settlementId, targetLabel: `${names[s.fromMemberId] || s.fromMemberId} → ${names[s.toMemberId] || s.toMemberId}`,
      actorId: user.uid, actorNameStr: actor, reason: note || variance.previewBannerText,
      beforeState: { status: "PENDING_CONFIRMATION", actualPaid: formatInr(s.actualPaidPaise) },
      afterState: { status: "CONFIRMED", actualPaid: formatInr(finalPaid), variance: variance.varianceType },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: s.cycleId, type: "SETTLEMENT_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `Confirmed ${formatInr(finalPaid)} from ${names[s.fromMemberId] || s.fromMemberId} to ${names[s.toMemberId] || s.toMemberId} — ${variance.previewBannerText}`,
      metadata: { settlementId, status: "CONFIRMED" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
  });
}

export async function cancelPendingSettlement(groupId, settlementId, reason = "Cancelled pending settlement") {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const sRef = doc(db, "groups", groupId, "settlements", settlementId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  await runTransaction(db, async (tx) => {
    const gSnap = await tx.get(groupRef);
    const sSnap = await tx.get(sRef);
    if (!gSnap.exists() || !sSnap.exists()) throw new Error("Settlement not found.");
    const group = gSnap.data();
    const s = sSnap.data();
    if (s.status !== "PENDING_CONFIRMATION") throw new Error("Only pending settlements can be cancelled.");
    const names = memberNamesMap(group);
    tx.update(sRef, { status: "CANCELLED", note: String(reason).slice(0, 240), updatedAt: serverTimestamp() });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: s.cycleId, actionType: "SETTLEMENT_UPDATED",
      targetId: settlementId, targetLabel: `${names[s.fromMemberId] || s.fromMemberId} → ${names[s.toMemberId] || s.toMemberId}`,
      actorId: user.uid, actorNameStr: actor, reason: String(reason).slice(0, 300),
      beforeState: { status: "PENDING_CONFIRMATION" }, afterState: { status: "CANCELLED" },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: s.cycleId, type: "SETTLEMENT_UPDATE",
      senderId: user.uid, senderName: actor,
      body: `Pending settlement from ${names[s.fromMemberId] || s.fromMemberId} to ${names[s.toMemberId] || s.toMemberId} was cancelled.`,
      metadata: { settlementId, status: "CANCELLED" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
  });
}

export async function correctSettlement(groupId, settlementId, newActualPaidPaise, reason) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "").trim().slice(0, 300);
  if (!cleanReason) throw new Error("Reason is required.");
  const groupRef = doc(db, "groups", groupId);
  const sRef = doc(db, "groups", groupId, "settlements", settlementId);
  const adjRef = doc(collection(db, "groups", groupId, "adjustments"));
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  await runTransaction(db, async (tx) => {
    const gSnap = await tx.get(groupRef);
    const sSnap = await tx.get(sRef);
    if (!gSnap.exists() || !sSnap.exists()) throw new Error("Settlement not found.");
    const group = gSnap.data();
    const s = sSnap.data();
    if (s.status !== "CONFIRMED") throw new Error("Only confirmed settlements can be corrected.");
    const delta = newActualPaidPaise - s.actualPaidPaise;
    if (delta === 0) throw new Error("Amount is unchanged.");
    const targetCycleId = (group.closedCycles || []).includes(s.cycleId) ? group.activeCycleId : s.cycleId;
    const balances = { ...parsedBalances(group) };
    if (targetCycleId === group.activeCycleId) {
      balances[s.fromMemberId] = (balances[s.fromMemberId] || 0) + delta;
      balances[s.toMemberId] = (balances[s.toMemberId] || 0) - delta;
      tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
    }
    tx.set(adjRef, {
      groupId, cycleId: targetCycleId, originalCycleId: s.cycleId,
      type: "SETTLEMENT_CORRECTION", sourceSettlementId: settlementId,
      amountPaise: delta,
      memberDeltasPaise: { [s.fromMemberId]: delta, [s.toMemberId]: -delta },
      idempotencyKey: `settlement-correction:${settlementId}:${adjRef.id}`,
      reason: cleanReason, createdBy: user.uid,
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId: targetCycleId, actionType: "SETTLEMENT_UPDATED",
      targetId: settlementId, targetLabel: "Settlement correction",
      actorId: user.uid, actorNameStr: actor, reason: cleanReason,
      beforeState: { actualPaid: formatInr(s.actualPaidPaise) },
      afterState: { newEffectivePaid: formatInr(newActualPaidPaise), delta: formatInr(delta, true) },
      memberUids: group.memberUids
    }));
    tx.set(msgRef, {
      groupId, cycleId: targetCycleId, type: "SETTLEMENT_ADJUSTMENT",
      senderId: user.uid, senderName: actor,
      body: `Settlement correction of ${formatInr(Math.abs(delta))} posted as a separate adjustment.`,
      metadata: { settlementId, adjustmentId: adjRef.id },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
  });
}

// --- Monthly Rollover ---

export async function closeMonthAndCarryForward(groupId, cycleId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = actorName(user);

  const [expSnap, setSnap, adjSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments"))
  ]);
  const expenses = expSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const settlements = setSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const adjustments = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    if (group.activeCycleId !== cycleId) throw new Error(`Active cycle is already ${group.activeCycleId}.`);
    if ((group.closedCycles || []).includes(cycleId)) throw new Error("Cycle is already closed.");

    const memberIds = Object.keys(group.members || {});
    const closedList = group.closedCycles || [];
    const openings = closedList.length > 0
      ? computeExpectedOpeningBalances({
          targetCycleId: cycleId,
          closedCycles: closedList,
          storedOpeningsByCycle: group.openingBalancesByCycle || {},
          memberIds,
          expenses,
          settlements,
          adjustments
        })
      : (group.openingBalancesByCycle?.[cycleId] || {});
    const summary = computeCycleSummary({ cycleId, memberIds, openingBalancesPaise: openings, expenses, settlements, adjustments });
    const nextSummary = computeCycleSummary({ cycleId: summary.nextCycleId, memberIds, openingBalancesPaise: summary.carryForwardBalancesPaise, expenses, settlements, adjustments });
    const names = memberNamesMap(group);
    const body = buildCarryForwardSummaryBody(summary, names);

    tx.update(groupRef, {
      activeCycleId: summary.nextCycleId,
      closedCycles: [...new Set([...closedList, cycleId])],
      openingBalancesByCycle: {
        ...(group.openingBalancesByCycle || {}),
        [cycleId]: openings,
        [summary.nextCycleId]: summary.carryForwardBalancesPaise
      },
      memberBalancesPaise: nextSummary.closingBalancesPaise,
      pendingRolloverRevert: null,
      autoRolloverPausedCycle: null,
      updatedAt: serverTimestamp()
    });
    tx.set(msgRef, {
      groupId, cycleId: summary.nextCycleId, type: "CARRY_FORWARD",
      senderId: user.uid, senderName: actor, body,
      metadata: { fromCycle: cycleId, toCycle: summary.nextCycleId, zeroSum: "₹0.00" },
      memberUids: group.memberUids, createdAt: serverTimestamp()
    });
    tx.set(auditRef, buildAuditPayload({
      groupId, cycleId, actionType: "MONTHLY_ROLLOVER",
      targetId: cycleId, targetLabel: `${formatCycleLabel(cycleId)} → ${formatCycleLabel(summary.nextCycleId)}`,
      actorId: user.uid, actorNameStr: actor,
      reason: "Manual Close Month & Carry Forward executed",
      beforeState: { activeCycleId: cycleId, totalSpend: formatInr(summary.totalSpendPaise) },
      afterState: { activeCycleId: summary.nextCycleId, closedCycle: cycleId },
      memberUids: group.memberUids
    }));
    return summary;
  });
}

// --- Owner / Two-Person Revert Close Month (Migrates Entries & Folds Reversals) ---

function executeRevertCloseMonthTransaction({
  tx,
  groupRef,
  group,
  req,
  approverUid,
  approverName,
  expenses,
  settlements,
  adjustments,
  auditRef,
  msgRef,
  user
}) {
  const closed = group.closedCycles || [];
  if (closed[closed.length - 1] !== req.targetCycleId || group.activeCycleId !== req.fromActiveCycleId) {
    throw new Error("Cycle state changed since this request was created. Please cancel and retry.");
  }
  const fromActive = req.fromActiveCycleId;
  const targetCycle = req.targetCycleId;

  const updatedExpenseById = {};
  expenses.forEach((e) => { updatedExpenseById[e.id] = { ...e }; });
  const migratedExpenseIds = new Set();
  let migratedExpensesCount = 0;
  let migratedSettlementsCount = 0;
  let migratedAdjustmentsCount = 0;
  let foldedReversalsCount = 0;

  // 1) Migrate active-cycle expenses back into reopened targetCycle
  for (const exp of expenses) {
    if (!exp.deleted && exp.cycleId === fromActive) {
      const hasLateMeta = Boolean(exp.originalCycleId && Number(exp.expenseDateMillis) > 0);
      const staysLate = hasLateMeta && exp.originalCycleId !== targetCycle;
      const patch = {
        cycleId: targetCycle,
        updatedBy: approverUid,
        updatedAt: serverTimestamp()
      };
      if (hasLateMeta) patch.isLateEntry = staysLate;
      tx.update(doc(db, "groups", groupRef.id, "expenses", exp.id), patch);
      updatedExpenseById[exp.id] = { ...exp, cycleId: targetCycle, isLateEntry: staysLate };
      migratedExpenseIds.add(exp.id);
      migratedExpensesCount += 1;
    }
  }

  // 2) Migrate active-cycle settlements back into reopened targetCycle
  const updatedSettlements = settlements.map((stl) => {
    if (stl.cycleId === fromActive) {
      tx.update(doc(db, "groups", groupRef.id, "settlements", stl.id), {
        cycleId: targetCycle,
        updatedAt: serverTimestamp()
      });
      migratedSettlementsCount += 1;
      return { ...stl, cycleId: targetCycle };
    }
    return stl;
  });

  // 3) Migrate or fold active-cycle adjustments & close-cycle reversals cleanly
  const adjustmentDecisions = planRevertAdjustments({
    fromActiveCycleId: fromActive,
    targetCycleId: targetCycle,
    preRevertExpenses: expenses,
    migratedExpenseIds,
    adjustments
  });
  const updatedAdjustments = [];
  const deletedExpenseIdsMarked = new Set();
  for (const adj of adjustments) {
    if (adj.cycleId !== fromActive) {
      updatedAdjustments.push(adj);
      continue;
    }
    const adjRef = doc(db, "groups", groupRef.id, "adjustments", adj.id);
    const decision = adjustmentDecisions[adj.id];
    const srcExp = adj.sourceExpenseId ? updatedExpenseById[adj.sourceExpenseId] : null;
    if (decision?.markSourceExpenseDeleted && srcExp && !srcExp.deleted && !deletedExpenseIdsMarked.has(srcExp.id)) {
      deletedExpenseIdsMarked.add(srcExp.id);
      tx.update(doc(db, "groups", groupRef.id, "expenses", srcExp.id), {
        deleted: true,
        updatedBy: approverUid,
        updatedAt: serverTimestamp()
      });
      updatedExpenseById[srcExp.id] = { ...srcExp, deleted: true };
    }
    if (decision?.disposition === "DELETE_ADJUSTMENT") {
      tx.delete(adjRef);
      foldedReversalsCount += 1;
    } else {
      tx.update(adjRef, { cycleId: targetCycle });
      updatedAdjustments.push({ ...adj, cycleId: targetCycle });
      migratedAdjustmentsCount += 1;
    }
  }

  const finalExpensesList = Object.values(updatedExpenseById);
  const memberIds = Object.keys(group.members || {});
  const nextClosed = closed.slice(0, -1);
  const targetOpening = nextClosed.length > 0
    ? computeExpectedOpeningBalances({
        targetCycleId: targetCycle,
        closedCycles: nextClosed,
        storedOpeningsByCycle: group.openingBalancesByCycle || {},
        memberIds,
        expenses: finalExpensesList,
        settlements: updatedSettlements,
        adjustments: updatedAdjustments
      })
    : (group.openingBalancesByCycle?.[targetCycle] || {});

  const reopenedSummary = computeCycleSummary({
    cycleId: targetCycle,
    memberIds,
    openingBalancesPaise: targetOpening,
    expenses: finalExpensesList,
    settlements: updatedSettlements,
    adjustments: updatedAdjustments
  });

  const nextOpenings = { ...(group.openingBalancesByCycle || {}), [targetCycle]: targetOpening };
  delete nextOpenings[fromActive];
  const fromLabel = formatCycleLabel(fromActive);
  const targetLabel = formatCycleLabel(targetCycle);
  const parts = [];
  if (migratedExpensesCount > 0) parts.push(`${migratedExpensesCount} expense(s)`);
  if (migratedSettlementsCount > 0) parts.push(`${migratedSettlementsCount} settlement(s)`);
  if (migratedAdjustmentsCount > 0) parts.push(`${migratedAdjustmentsCount} adjustment(s)`);
  if (foldedReversalsCount > 0) parts.push(`${foldedReversalsCount} folded reversal(s)`);
  const migratedNote = parts.length > 0 ? ` Moved/folded ${parts.join(", ")} into ${targetLabel}.` : "";

  const isDirectOwner = req.requestedByUid === approverUid && group.createdBy === approverUid;
  const approvalLabel = isDirectOwner
    ? `Owner ${approverName}`
    : req.requestedByUid === approverUid
      ? approverName
      : `Requested by ${req.requestedByName}, confirmed by ${approverName}`;

  tx.update(groupRef, {
    activeCycleId: targetCycle,
    closedCycles: nextClosed,
    openingBalancesByCycle: nextOpenings,
    memberBalancesPaise: reopenedSummary.closingBalancesPaise,
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: targetCycle,
    updatedAt: serverTimestamp()
  });
  tx.set(msgRef, {
    groupId: groupRef.id,
    cycleId: targetCycle,
    type: "CARRY_FORWARD",
    senderId: approverUid,
    senderName: approverName,
    body: `Month close reverted: ${fromLabel} → ${targetLabel} (${approvalLabel}). Reason: ${req.reason}.${migratedNote} Auto-rollover is paused until you manually close ${targetLabel} again.`,
    metadata: {
      revertedFromCycle: fromActive,
      reopenedCycle: targetCycle,
      requestedBy: req.requestedByName,
      approvedBy: approverName
    },
    memberUids: group.memberUids,
    createdAt: serverTimestamp()
  });
  tx.set(auditRef, buildAuditPayload({
    groupId: groupRef.id,
    cycleId: targetCycle,
    actionType: "MONTHLY_ROLLOVER_REVERTED",
    targetId: targetCycle,
    targetLabel: `${fromLabel} ↩ ${targetLabel}`,
    actorId: approverUid,
    actorNameStr: approverName,
    reason: `Reverted (${approvalLabel}): ${req.reason}`.slice(0, 300),
    beforeState: { activeCycleId: fromActive, closedCycle: targetCycle, requestedBy: req.requestedByName },
    afterState: { activeCycleId: targetCycle, approvedBy: approverName, autoRolloverPaused: "true", migratedNote: migratedNote.trim() || "none" },
    memberUids: group.memberUids
  }));
  return targetCycle;
}

export async function requestRevertCloseMonth(groupId, targetCycleId, reason, directOwnerRevert = false) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanReason = String(reason || "").trim().slice(0, 300);
  if (!cleanReason) throw new Error("Please enter a reason to revert this closed month.");

  const groupRef = doc(db, "groups", groupId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const actor = String(actorName(user) || "Member").slice(0, 80);

  const [expSnap, setSnap, adjSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments"))
  ]);
  const expenses = expSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const settlements = setSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const adjustments = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const closed = group.closedCycles || [];
    if (closed[closed.length - 1] !== targetCycleId) {
      throw new Error("Only the most recently closed month can be reverted.");
    }
    const fromActive = group.activeCycleId;
    const linkedCount = parsedMembers(group).filter((m) => m.active && m.uid).length;
    const isOwner = group.createdBy === user.uid;
    const canExecuteImmediately = linkedCount <= 1 || (Boolean(directOwnerRevert) && isOwner);

    if (canExecuteImmediately) {
      const syntheticReq = {
        targetCycleId,
        fromActiveCycleId: fromActive,
        reason: cleanReason,
        requestedByUid: user.uid,
        requestedByName: actor,
        requestedAtMillis: Date.now()
      };
      executeRevertCloseMonthTransaction({
        tx,
        groupRef,
        group,
        req: syntheticReq,
        approverUid: user.uid,
        approverName: actor,
        expenses,
        settlements,
        adjustments,
        auditRef,
        msgRef,
        user
      });
      return true;
    }

    const fromLabel = formatCycleLabel(fromActive);
    const targetLabel = formatCycleLabel(targetCycleId);
    tx.update(groupRef, {
      pendingRolloverRevert: {
        targetCycleId,
        fromActiveCycleId: fromActive,
        reason: cleanReason,
        requestedByUid: user.uid,
        requestedByName: actor,
        requestedAtMillis: Date.now()
      },
      updatedAt: serverTimestamp()
    });
    tx.set(msgRef, {
      groupId,
      cycleId: fromActive,
      type: "CARRY_FORWARD",
      senderId: user.uid,
      senderName: actor,
      body: `Revert Close Month requested by ${actor}: ${fromLabel} ↩ ${targetLabel}. Reason: "${cleanReason}". Owner or another active member can approve to reopen ${targetLabel}.`,
      metadata: {
        revertRequestTarget: targetCycleId,
        revertRequestFrom: fromActive,
        requestedBy: actor
      },
      memberUids: group.memberUids,
      createdAt: serverTimestamp()
    });
    return false;
  });
}

export async function cancelOrRejectRevertCloseMonth(groupId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    if (group.pendingRolloverRevert) {
      tx.update(groupRef, {
        pendingRolloverRevert: null,
        updatedAt: serverTimestamp()
      });
    }
  });
}

export async function approveRevertCloseMonth(groupId) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const groupRef = doc(db, "groups", groupId);
  const auditRef = doc(collection(db, "groups", groupId, "audit_logs"));
  const msgRef = doc(collection(db, "groups", groupId, "messages"));
  const approver = String(actorName(user) || "Member").slice(0, 80);

  const [expSnap, setSnap, adjSnap] = await Promise.all([
    getDocs(collection(db, "groups", groupId, "expenses")),
    getDocs(collection(db, "groups", groupId, "settlements")),
    getDocs(collection(db, "groups", groupId, "adjustments"))
  ]);
  const expenses = expSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const settlements = setSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const adjustments = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  return await runTransaction(db, async (tx) => {
    const snap = await tx.get(groupRef);
    if (!snap.exists()) throw new Error("Group not found.");
    const group = snap.data();
    const req = group.pendingRolloverRevert;
    if (!req) throw new Error("No pending revert request found.");
    const linkedCount = parsedMembers(group).filter((m) => m.active && m.uid).length;
    const isOwner = group.createdBy === user.uid;
    if (!isOwner && linkedCount > 1 && req.requestedByUid === user.uid) {
      throw new Error("Approval required from the group owner or another active member.");
    }
    return executeRevertCloseMonthTransaction({
      tx,
      groupRef,
      group,
      req,
      approverUid: user.uid,
      approverName: approver,
      expenses,
      settlements,
      adjustments,
      auditRef,
      msgRef,
      user
    });
  });
}

// --- Chat & Reminders ---

export async function sendChatMessage(group, body) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const cleanBody = String(body || "").trim().slice(0, 1500);
  if (!cleanBody) throw new Error("Message cannot be empty.");
  const msgRef = doc(collection(db, "groups", group.id, "messages"));
  await setDoc(msgRef, {
    groupId: group.id,
    cycleId: group.activeCycleId,
    type: "TEXT",
    senderId: user.uid,
    senderName: actorName(user),
    body: cleanBody,
    memberUids: group.memberUids,
    createdAt: serverTimestamp()
  });
}

export async function sendSettlementReminderMessage(group, closingBalancesOverride = null) {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in.");
  const active = parsedMembers(group).filter((m) => m.active);
  let balancesToSimplify = closingBalancesOverride;
  if (!balancesToSimplify) {
    const [expSnap, setSnap, adjSnap] = await Promise.all([
      getDocs(collection(db, "groups", group.id, "expenses")),
      getDocs(collection(db, "groups", group.id, "settlements")),
      getDocs(collection(db, "groups", group.id, "adjustments"))
    ]);
    const expenses = expSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const settlements = setSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const adjustments = adjSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const memberIds = Object.keys(group.members || {});
    const expectedOpening = computeExpectedOpeningBalances({
      targetCycleId: group.activeCycleId,
      closedCycles: group.closedCycles || [],
      storedOpeningsByCycle: group.openingBalancesByCycle || {},
      memberIds,
      expenses,
      settlements,
      adjustments
    });
    const activeSummary = computeCycleSummary({
      cycleId: group.activeCycleId,
      memberIds,
      openingBalancesPaise: expectedOpening,
      expenses,
      settlements,
      adjustments
    });
    balancesToSimplify = activeSummary.closingBalancesPaise;
  }
  const debts = simplifyDebts(balancesToSimplify);
  if (debts.length === 0) throw new Error("Everyone is settled — no reminder needed.");
  const unsettledIds = new Set(debts.flatMap((d) => [d.fromMemberId, d.toMemberId]));
  const unsettled = active.filter((m) => unsettledIds.has(m.memberId));
  const lines = unsettled.map((m) => {
    const pay = debts.filter((d) => d.fromMemberId === m.memberId).reduce((a, d) => a + d.amountPaise, 0);
    const recv = debts.filter((d) => d.toMemberId === m.memberId).reduce((a, d) => a + d.amountPaise, 0);
    return `${m.name}: Pay ${formatInr(pay)} • Receive ${formatInr(recv)}`;
  });
  const body = `SETTLEMENT REMINDER • ${group.name} • ${group.activeCycleId}\n${lines.join("\n")}`.slice(0, 1500);
  await sendChatMessage(group, body);
  return unsettled.length;
}

export async function submitAnonymousFeedback({ category, message, rating = null, appVersion = "1.0.60" }) {
  const user = auth.currentUser;
  if (!user) throw new Error("Sign in first to submit feedback.");
  const cleanMsg = String(message || "").trim().slice(0, 1200);
  if (!cleanMsg) throw new Error("Please enter your feedback message.");
  const cleanCat = String(category || "General").trim().slice(0, 40) || "General";
  const data = {
    category: cleanCat,
    message: cleanMsg,
    platform: "WEB",
    appVersion: String(appVersion || "1.0.60").slice(0, 20),
    createdAt: serverTimestamp()
  };
  if (Number.isInteger(rating) && rating >= 1 && rating <= 5) {
    data.rating = rating;
  }
  await setDoc(doc(collection(db, "anonymous_feedback")), data);
}

/**
 * Forces a fresh fetch from Cloud Firestore servers (bypassing IndexedDB cache)
 * for pull-to-refresh. Active onSnapshot listeners automatically update the UI.
 */
export async function syncFromServer(uid, groupId = null) {
  if (!uid) throw new Error("Sign in first to refresh.");
  if (groupId && isValidGroupId(groupId)) {
    const gRef = doc(db, "groups", groupId);
    await Promise.all([
      getDocFromServer(gRef),
      getDocsFromServer(collection(gRef, "expenses")),
      getDocsFromServer(collection(gRef, "settlements")),
      getDocsFromServer(collection(gRef, "adjustments")),
      getDocsFromServer(collection(gRef, "messages")),
      getDocsFromServer(collection(gRef, "audit_logs"))
    ]);
    return { scope: "group" };
  }
  await Promise.all([
    getDocFromServer(doc(db, "users", uid)),
    getDocsFromServer(query(collection(db, "groups"), where("memberUids", "array-contains", uid)))
  ]);
  return { scope: "all" };
}

