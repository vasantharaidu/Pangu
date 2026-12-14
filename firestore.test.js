const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CHARLIE_UID = "charlie_uid_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validGroupPayload(memberUids = [ALICE_UID, BOB_UID], createdBy = ALICE_UID) {
  const now = pastDate(10000);
  return {
    name: "Adyar Flatmates",
    description: "Monthly rent, groceries & EB bill",
    currency: "INR",
    createdBy,
    memberUids,
    members: {
      [ALICE_UID]: { memberId: ALICE_UID, name: "Ananya", phone: "9876543210", upiId: "ananya@upi", uid: ALICE_UID, active: true },
      [BOB_UID]: { memberId: BOB_UID, name: "Karthik", phone: "9876501234", upiId: "karthik@okhdfcbank", uid: BOB_UID, active: true },
    },
    activeCycleId: "2026-12",
    closedCycles: [],
    processedTransactions: [],
    openingBalancesByCycle: { "2026-12": {} },
    memberBalancesPaise: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("groups").get());
  await assertFails(
    unauthDb.collection("groups").doc("grp_1").set(validGroupPayload())
  );
});

test("User profile enforces strict PII isolation and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ananya",
      email: "ananya@example.com",
      phone: "+91 98765 43210",
      upiId: "ananya@upi",
      notificationsEnabled: true,
      quietStartHour: 22,
      quietEndHour: 8,
      selectedTheme: "PEACOCK_TEAL",
      selectedLayout: "CLASSIC_LEDGER",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user PII read/write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ upiId: "hijack@upi", updatedAt: pastDate() })
  );

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      upiId: "ananya.new@oksbi",
      updatedAt: pastDate(1000),
    })
  );

  // Tampered future timestamp fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      upiId: "future@upi",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Groups enforce memberUids query alignment and block outsiders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").set(validGroupPayload())
  );

  // Aligned client query succeeds for members
  await assertSucceeds(
    aliceDb.collection("groups").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("groups").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Unfiltered list query rejected
  await assertFails(aliceDb.collection("groups").get());

  // Outsider cannot read or modify group
  await assertFails(charlieDb.collection("groups").doc("grp_adyar").get());
  await assertFails(
    charlieDb.collection("groups").doc("grp_adyar").update({
      name: "Hijacked",
      updatedAt: pastDate(),
    })
  );

  // Shadow update with ghost field rejected
  await assertFails(
    aliceDb.collection("groups").doc("grp_adyar").update({
      isVerified: true,
      updatedAt: pastDate(),
    })
  );
});

test("Group roster updates allow additions but reject changes to existing member identity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_roster_guard");
  const payload = validGroupPayload();
  await assertSucceeds(groupRef.set(payload));

  const addedMember = {
    memberId: "mem_new_001",
    name: "Meera",
    phone: "9876500000",
    upiId: "meera@upi",
    uid: "",
    active: true,
  };
  await assertSucceeds(groupRef.update({
    members: { ...payload.members, mem_new_001: addedMember },
    memberBalancesPaise: { ...payload.memberBalancesPaise, mem_new_001: 0 },
    updatedAt: pastDate(1000),
  }));

  const afterAddition = { ...payload.members, mem_new_001: addedMember };
  await assertFails(groupRef.update({
    members: {
      ...afterAddition,
      [BOB_UID]: { ...payload.members[BOB_UID], upiId: "attacker@upi" },
    },
    updatedAt: pastDate(500),
  }));

  // A non-admin member is subject to the same identity protection.
  await assertFails(bobDb.collection("groups").doc("grp_roster_guard").update({
    members: {
      ...afterAddition,
      [ALICE_UID]: { ...payload.members[ALICE_UID], name: "Impersonated" },
    },
    updatedAt: pastDate(400),
  }));

  // Removing an existing member through the roster path is also rejected.
  const { [BOB_UID]: removedBob, ...withoutBob } = afterAddition;
  await assertFails(groupRef.update({
    members: withoutBob,
    updatedAt: pastDate(300),
  }));
});

test("Reusable group invitation allows verified members to join and rejects invalid tokens", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "ananya@example.com",
    email_verified: true,
    name: "Ananya",
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "karthik@example.com",
    email_verified: true,
    name: "Karthik",
  }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, {
    email: "charlie@example.com",
    email_verified: true,
    name: "Charlie",
  }).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_invite_reusable");
  const fullPayload = validGroupPayload([ALICE_UID], ALICE_UID);
  const payload = {
    ...fullPayload,
    members: { [ALICE_UID]: fullPayload.members[ALICE_UID] },
    memberBalancesPaise: { [ALICE_UID]: 0 },
  };
  await assertSucceeds(groupRef.set(payload));

  const inviteId = "invite_secret_token_001";
  await assertSucceeds(groupRef.collection("invitations").doc(inviteId).set({
    groupId: "grp_invite_reusable",
    createdBy: ALICE_UID,
    active: true,
    createdAt: pastDate(1000),
    expiresAt: null,
  }));

  let currentGroup = payload;
  async function join(db, uid, displayName, email) {
    const ref = db.collection("groups").doc("grp_invite_reusable");
    const joinRef = ref.collection("joinRequests").doc(uid);
    const group = currentGroup;
    const member = {
      memberId: uid,
      name: displayName,
      email,
      phone: "",
      upiId: "",
      uid,
      active: true,
    };
    const batch = db.batch();
    batch.set(joinRef, {
      uid,
      groupId: "grp_invite_reusable",
      inviteId,
      displayName,
      email,
      phone: "",
      upiId: "",
    });
    batch.update(ref, {
      memberUids: [...group.memberUids, uid],
      members: { ...group.members, [uid]: member },
      memberBalancesPaise: { ...group.memberBalancesPaise, [uid]: 0 },
      updatedAt: new Date(),
    });
    await assertSucceeds(batch.commit());
    currentGroup = {
      ...group,
      memberUids: [...group.memberUids, uid],
      members: { ...group.members, [uid]: member },
      memberBalancesPaise: { ...group.memberBalancesPaise, [uid]: 0 },
    };
  }

  // The same link is reusable for more than one authenticated invitee.
  await join(bobDb, BOB_UID, "Karthik", "karthik@example.com");
  await join(charlieDb, CHARLIE_UID, "Charlie", "charlie@example.com");

  // An unauthenticated user cannot read the invitation.
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("groups").doc("grp_invite_reusable")
    .collection("invitations").doc(inviteId).get());

  // Revoke the link: a further join request is rejected.
  await assertSucceeds(groupRef.collection("invitations").doc(inviteId).update({ active: false }));
  const outsiderDb = testEnv.authenticatedContext("outsider_uid", {
    email: "outsider@example.com",
    email_verified: true,
    name: "Outsider",
  }).firestore();
  const invalidJoin = outsiderDb.collection("groups").doc("grp_invite_reusable")
    .collection("joinRequests").doc("outsider_uid");
  await assertFails(invalidJoin.set({
    uid: "outsider_uid",
    groupId: "grp_invite_reusable",
    inviteId,
    displayName: "Outsider",
    email: "outsider@example.com",
    phone: "",
    upiId: "",
  }));
});

test("Invitation join cannot forge a different email or join without a verified email", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, {
    email: "charlie@example.com",
    email_verified: false,
    name: "Charlie",
  }).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_invite_unverified");
  await assertSucceeds(groupRef.set(validGroupPayload([ALICE_UID], ALICE_UID)));
  await assertSucceeds(groupRef.collection("invitations").doc("invite_secret_002").set({
    groupId: "grp_invite_unverified",
    createdBy: ALICE_UID,
    active: true,
    createdAt: pastDate(1000),
    expiresAt: null,
  }));
  await assertFails(groupRef.collection("joinRequests").doc(CHARLIE_UID).set({
    uid: CHARLIE_UID,
    groupId: "grp_invite_unverified",
    inviteId: "invite_secret_002",
    displayName: "Charlie",
    email: "forged@example.com",
    phone: "",
    upiId: "",
  }));
  await assertFails(charlieDb.collection("groups").doc("grp_invite_unverified")
    .collection("joinRequests").doc(CHARLIE_UID).set({
      uid: CHARLIE_UID,
      groupId: "grp_invite_unverified",
      inviteId: "invite_secret_002",
      displayName: "Charlie",
      email: "charlie@example.com",
      phone: "",
      upiId: "",
    }));
});

test("All active group members can create & correct expenses; audit logs are strictly immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_adyar");
  await assertSucceeds(groupRef.set(validGroupPayload()));

  const created = pastDate(8000);
  // Alice creates expense
  await assertSucceeds(
    groupRef.collection("expenses").doc("exp_1").set({
      groupId: "grp_adyar",
      cycleId: "2026-12",
      title: "Milk & Vegetables",
      category: "Groceries",
      amountPaise: 120000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 60000, [BOB_UID]: 60000 },
      notes: "Koyambedu market",
      deleted: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob (another active member) corrects Alice's expense!
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_adyar").collection("expenses").doc("exp_1").update({
      amountPaise: 150000,
      splitsPaise: { [ALICE_UID]: 75000, [BOB_UID]: 75000 },
      updatedBy: BOB_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Bob appends immutable audit log with Before -> After diff
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_adyar").collection("audit_logs").doc("log_1").set({
      groupId: "grp_adyar",
      cycleId: "2026-12",
      actionType: "EXPENSE_CORRECTED",
      targetId: "exp_1",
      targetLabel: "Milk & Vegetables",
      actorId: BOB_UID,
      actorName: "Karthik",
      reason: "Included ₹300 coconut oil from same bill",
      beforeState: { amount: "₹1,200.00" },
      afterState: { amount: "₹1,500.00" },
      memberUids: [ALICE_UID, BOB_UID],
      timestamp: pastDate(1000),
    })
  );

  // Audit logs MUST be strictly immutable (no update, no delete by anyone)
  await assertFails(
    bobDb.collection("groups").doc("grp_adyar").collection("audit_logs").doc("log_1").update({
      reason: "Tampered reason",
    })
  );
  await assertFails(
    aliceDb.collection("groups").doc("grp_adyar").collection("audit_logs").doc("log_1").delete()
  );

  // Aligned list query on subcollections succeeds
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_adyar").collection("audit_logs")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
});

test("Variable UPI settlements enforce PENDING_CONFIRMATION first and variance math", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(aliceDb.collection("groups").doc("grp_adyar").set(validGroupPayload()));

  const created = pastDate(5000);
  // UPI settlement CANNOT be created directly as CONFIRMED
  await assertFails(
    bobDb.collection("groups").doc("grp_adyar").collection("settlements").doc("stl_bad").set({
      groupId: "grp_adyar",
      cycleId: "2026-12",
      fromMemberId: BOB_UID,
      toMemberId: ALICE_UID,
      expectedAmountPaise: 50000,
      actualPaidPaise: 50000,
      variancePaise: 0,
      varianceType: "EXACT",
      status: "CONFIRMED",
      paymentMethod: "UPI",
      upiId: "ananya@upi",
      upiTxnId: "PGU-TEST-001",
      note: "Attempted direct confirm",
      initiatedBy: BOB_UID,
      confirmedBy: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // UPI settlement with DEFICIT variance in PENDING_CONFIRMATION succeeds
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_adyar").collection("settlements").doc("stl_1").set({
      groupId: "grp_adyar",
      cycleId: "2026-12",
      fromMemberId: BOB_UID,
      toMemberId: ALICE_UID,
      expectedAmountPaise: 50000,
      actualPaidPaise: 40000,
      variancePaise: -10000,
      varianceType: "DEFICIT",
      status: "PENDING_CONFIRMATION",
      paymentMethod: "UPI",
      upiId: "ananya@upi",
      upiTxnId: "PGU-TEST-002",
      note: "Paying ₹400 now, ₹100 next month",
      initiatedBy: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice confirms PENDING_CONFIRMATION -> CONFIRMED
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").collection("settlements").doc("stl_1").update({
      status: "CONFIRMED",
      confirmedBy: ALICE_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Monthly rollover update on group succeeds with CARRY_FORWARD chat card
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").update({
      activeCycleId: "2027-01",
      closedCycles: ["2026-12"],
      openingBalancesByCycle: {
        "2026-12": {},
        "2027-01": { [ALICE_UID]: 10000, [BOB_UID]: -10000 },
      },
      memberBalancesPaise: { [ALICE_UID]: 10000, [BOB_UID]: -10000 },
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").collection("messages").doc("msg_cf_1").set({
      groupId: "grp_adyar",
      cycleId: "2027-01",
      type: "CARRY_FORWARD",
      senderId: ALICE_UID,
      senderName: "Ananya",
      body: "Month Dec 2026 closed → carried forward to Jan 2027",
      metadata: { fromCycle: "2026-12", toCycle: "2027-01" },
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(500),
    })
  );
});


test("Member subcollection migration mirrors only existing records and is read-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const groupId = "grp_member_migration";
  const groupRef = aliceDb.collection("groups").doc(groupId);
  const payload = validGroupPayload();

  await assertSucceeds(groupRef.set(payload));

  const members = groupRef.collection("members");
  const aliceMember = payload.members[ALICE_UID];
  const bobMember = payload.members[BOB_UID];

  // Any current member can perform an exact, idempotent backfill of legacy records.
  await assertSucceeds(members.doc(ALICE_UID).set(aliceMember));
  await assertSucceeds(members.doc(BOB_UID).set(bobMember));
  await assertSucceeds(members.doc(ALICE_UID).get());
  await assertSucceeds(
    bobDb.collection("groups").doc(groupId).collection("members").doc(ALICE_UID).get()
  );
  await assertSucceeds(members.where("active", "==", true).get());

  // A group member cannot add a record that does not exist in the legacy roster.
  await assertFails(
    members.doc("mem_forged").set({
      memberId: "mem_forged",
      name: "Injected",
      phone: "",
      upiId: "",
      uid: "",
      active: true,
    })
  );

  // Nor can a member use a known ID to overwrite identity or payment details.
  await assertFails(
    members.doc(ALICE_UID).set({
      ...aliceMember,
      name: "Changed identity",
      upiId: "attacker@upi",
    })
  );

  // Mirrored member documents are immutable during this migration stage.
  await assertFails(members.doc(ALICE_UID).update({ name: "Changed" }));
  await assertFails(members.doc(ALICE_UID).delete());

  // An outsider cannot read or create member documents before joining.
  const outsiderMembers = charlieDb.collection("groups").doc(groupId).collection("members");
  await assertFails(outsiderMembers.doc(ALICE_UID).get());
  await assertFails(outsiderMembers.get());
  await assertFails(
    outsiderMembers.doc("mem_forged").set({
      memberId: "mem_forged",
      name: "Outsider",
      phone: "",
      upiId: "",
      uid: "",
      active: true,
    })
  );
});
