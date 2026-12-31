const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const { serverTimestamp, writeBatch } = require("firebase/firestore");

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
    activeMemberIds: memberUids,
    memberEmails: [],
    memberIdentityByEmail: {},
    archived: false,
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

test("FCM tokens can only be registered by their owning user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceToken = aliceDb.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("device_1");

  await assertSucceeds(aliceToken.set({
    token: "f".repeat(80),
    platform: "ANDROID",
    updatedAt: serverTimestamp(),
  }));

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("device_2").set({
      token: "g".repeat(80),
      platform: "ANDROID",
      updatedAt: serverTimestamp(),
    })
  );

  await assertFails(aliceToken.update({
    token: "h".repeat(80),
    updatedAt: pastDate(1000),
  }));
});

test("Groups enforce memberUids query alignment and block outsiders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").set(validGroupPayload())
  );

  // Released v1.0.23 clients may still create groups without the new optional identity fields.
  const legacyPayload = validGroupPayload();
  delete legacyPayload.activeMemberIds;
  delete legacyPayload.memberEmails;
  delete legacyPayload.memberIdentityByEmail;
  delete legacyPayload.archived;
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_legacy_create").set(legacyPayload)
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

// Reusable group-link join regression coverage.
test("Verified email matching an existing manual member cannot create a duplicate public-join member", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, {
    name: "Charlie",
    email: "manual@example.com",
    email_verified: true,
  }).firestore();
  const group = validGroupPayload();
  group.members.manual_member = {
    memberId: "manual_member",
    name: "Charlie",
    phone: "9876500000",
    email: "manual@example.com",
    upiId: "",
    uid: "",
    active: true,
  };
  group.activeMemberIds.push("manual_member");
  group.memberEmails = ["manual@example.com"];
  group.memberIdentityByEmail = {
    "manual@example.com": { memberId: "manual_member", uid: "" },
  };
  group.memberBalancesPaise.manual_member = 0;
  const groupRef = aliceDb.collection("groups").doc("grp_public_join_existing_email");
  await assertSucceeds(groupRef.set(group));

  // The matching verified email can read and must preserve the existing Member ID.
  await assertSucceeds(charlieDb.collection("groups").doc("grp_public_join_existing_email").get());
  await assertFails(charlieDb.collection("groups").doc("grp_public_join_existing_email").update({
    "members.mem_duplicate": {
      memberId: "mem_duplicate",
      name: "Charlie Duplicate",
      phone: "",
      email: "",
      upiId: "",
      uid: CHARLIE_UID,
      active: true,
    },
    memberUids: [...group.memberUids, CHARLIE_UID],
    activeMemberIds: [...group.activeMemberIds, "mem_duplicate"],
    "memberBalancesPaise.mem_duplicate": 0,
    lastJoinedMemberId: "mem_duplicate",
    updatedAt: pastDate(),
  }));
});

test("Anyone with a permanent group link can join without reading private group data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, {
    name: "Charlie New",
    email: "charlie@example.com",
  }).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_public_join");
  await assertSucceeds(groupRef.set(validGroupPayload()));

  // The invitee cannot read the private group document before joining.
  await assertFails(charlieDb.collection("groups").doc("grp_public_join").get());

  // A link holder can add only their own new member record. No Cloud Function or
  // read of the existing roster is required.
  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_public_join").update({
      "members.mem_c0000001": {
        memberId: "mem_c0000001",
        name: "Charlie New",
        phone: "",
        email: "",
        upiId: "",
        uid: CHARLIE_UID,
        active: true,
      },
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      activeMemberIds: [ALICE_UID, BOB_UID, "mem_c0000001"],
      "memberBalancesPaise.mem_c0000001": 0,
      lastJoinedMemberId: "mem_c0000001",
      updatedAt: pastDate(),
    })
  );

  // After joining, normal member access applies.
  await assertSucceeds(charlieDb.collection("groups").doc("grp_public_join").get());
  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_public_join")
      .collection("expenses").get()
  );
});

test("Public group-link join cannot alter existing members or balances", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_public_join_tamper");
  const group = validGroupPayload();
  await assertSucceeds(groupRef.set(group));

  await assertFails(
    charlieDb.collection("groups").doc("grp_public_join_tamper").update({
      "members.mem_c0000002": {
        memberId: "mem_c0000002",
        name: "Charlie",
        phone: "",
        email: "",
        upiId: "",
        uid: CHARLIE_UID,
        active: true,
      },
      members: {
        ...group.members,
        mem_c0000002: {
          memberId: "mem_c0000002",
          name: "Charlie",
          phone: "",
          email: "",
          upiId: "",
          uid: CHARLIE_UID,
          active: true,
        },
        [ALICE_UID]: { ...group.members[ALICE_UID], name: "Hijacked" },
      },
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      activeMemberIds: [ALICE_UID, BOB_UID, "mem_c0000002"],
      memberBalancesPaise: { ...group.memberBalancesPaise, mem_c0000002: 0 },
      lastJoinedMemberId: "mem_c0000002",
      updatedAt: pastDate(),
    })
  );
});

test("Public group-link join rejects reuse of an existing active member ID", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const group = validGroupPayload();
  // Simulate a legacy/inconsistent roster where an ID is already listed as active.
  group.activeMemberIds.push("mem_c0000003");
  const groupRef = aliceDb.collection("groups").doc("grp_public_join_duplicate_id");
  await assertSucceeds(groupRef.set(group));

  await assertFails(
    charlieDb.collection("groups").doc("grp_public_join_duplicate_id").update({
      "members.mem_c0000003": {
        memberId: "mem_c0000003",
        name: "Charlie",
        phone: "",
        email: "",
        upiId: "",
        uid: CHARLIE_UID,
        active: true,
      },
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      activeMemberIds: [...group.activeMemberIds, "mem_c0000003"],
      "memberBalancesPaise.mem_c0000003": 0,
      lastJoinedMemberId: "mem_c0000003",
      updatedAt: pastDate(),
    })
  );
});

test("Legacy groups without archived field remain readable to their members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const legacyGroup = validGroupPayload();
  delete legacyGroup.archived;

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("groups").doc("grp_legacy_archived_missing").set(legacyGroup);
  });

  // Older groups did not always store the optional archived field.
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_legacy_archived_missing").collection("audit_logs").get()
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_legacy_archived_missing").collection("settlements").get()
  );

  // Missing archived must not grant access to non-members.
  await assertFails(
    charlieDb.collection("groups").doc("grp_legacy_archived_missing").collection("audit_logs").get()
  );
});

test("A group can be archived only when exactly one active member remains", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_many").set(validGroupPayload())
  );
  await assertFails(
    aliceDb.collection("groups").doc("grp_many").update({
      activeMemberIds: [ALICE_UID],
      archived: true,
      archivedAt: pastDate(),
      archivedBy: ALICE_UID,
      updatedAt: pastDate(),
    })
  );

  const singleMemberGroup = validGroupPayload([ALICE_UID]);
  delete singleMemberGroup.members[BOB_UID];
  delete singleMemberGroup.memberBalancesPaise[BOB_UID];
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_single").set(singleMemberGroup)
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_single").update({
      activeMemberIds: [ALICE_UID],
      archived: true,
      archivedAt: pastDate(),
      archivedBy: ALICE_UID,
      updatedAt: pastDate(),
    })
  );
  await assertFails(aliceDb.collection("groups").doc("grp_single").delete());
});

test("Every active group member can add, edit, and remove roster members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_roster_equal");
  const group = validGroupPayload();
  await assertSucceeds(groupRef.set(group));

  // Bob is not a group creator/admin, but has the same roster permissions as Alice.
  const manualId = "manual_member_2";
  const membersAfterAdd = {
    ...group.members,
    [manualId]: {
      memberId: manualId,
      name: "Meena",
      phone: "9876501111",
      email: "meena@example.com",
      upiId: "meena@upi",
      uid: "",
      active: true,
    },
  };
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_roster_equal").update({
      members: membersAfterAdd,
      activeMemberIds: [...group.activeMemberIds, manualId],
      memberEmails: ["meena@example.com"],
      memberIdentityByEmail: {
        "meena@example.com": { memberId: manualId, uid: "" },
      },
      memberBalancesPaise: { ...group.memberBalancesPaise, [manualId]: 0 },
      updatedAt: pastDate(),
    })
  );

  // Alice can edit a manually added member created by another member.
  await assertSucceeds(
    groupRef.update({
      members: {
        ...membersAfterAdd,
        [manualId]: { ...membersAfterAdd[manualId], name: "Meena R" },
      },
      updatedAt: pastDate(),
    })
  );

  // Bob can mark the zero-balance member inactive; historical member data remains.
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_roster_equal").update({
      members: {
        ...membersAfterAdd,
        [manualId]: { ...membersAfterAdd[manualId], active: false, removedBy: BOB_UID, removalReason: "Duplicate entry" },
      },
      activeMemberIds: group.activeMemberIds,
      memberEmails: [],
      memberIdentityByEmail: {},
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    testEnv.authenticatedContext(CHARLIE_UID).firestore()
      .collection("groups").doc("grp_roster_equal").update({ name: "Outsider edit", updatedAt: pastDate() })
  );
});

test("Group roster updates cannot remove the final active member", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const group = validGroupPayload([ALICE_UID]);
  delete group.members[BOB_UID];
  delete group.memberBalancesPaise[BOB_UID];
  const groupRef = aliceDb.collection("groups").doc("grp_last_active");
  await assertSucceeds(groupRef.set(group));

  await assertFails(groupRef.update({
    members: {
      [ALICE_UID]: { ...group.members[ALICE_UID], active: false },
    },
    memberUids: [],
    activeMemberIds: [],
    memberEmails: [],
    memberIdentityByEmail: {},
    updatedAt: pastDate(),
  }));
});

test("Verified mixed-case login email can claim a legacy lowercase manual member", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedDb = testEnv.authenticatedContext("manual_uid_mixed_case", {
    email: "Manual@Example.com",
    email_verified: true,
  }).firestore();

  const group = validGroupPayload();
  group.members.manual_member_case = {
    memberId: "manual_member_case",
    name: "Manual Member",
    email: "manual@example.com",
    phone: "9876500000",
    uid: "",
    active: true,
  };
  group.activeMemberIds.push("manual_member_case");
  // Legacy/manual edits may have stored only the normalized lowercase key.
  // A verified mixed-case Firebase email must still be able to discover the group.
  group.memberEmails = ["manual@example.com"];
  group.memberIdentityByEmail = {
    "manual@example.com": { memberId: "manual_member_case", uid: "" },
  };
  group.memberBalancesPaise.manual_member_case = 0;

  await assertSucceeds(aliceDb.collection("groups").doc("grp_claim_mixed_case").set(group));
  await assertSucceeds(verifiedDb.collection("groups").doc("grp_claim_mixed_case").get());

  await assertSucceeds(verifiedDb.collection("groups").doc("grp_claim_mixed_case").update({
    members: {
      ...group.members,
      manual_member_case: { ...group.members.manual_member_case, uid: "manual_uid_mixed_case" },
    },
    memberUids: [...group.memberUids, "manual_uid_mixed_case"],
    memberEmails: ["manual@example.com"],
    memberIdentityByEmail: {
      "manual@example.com": { memberId: "manual_member_case", uid: "manual_uid_mixed_case" },
    },
    updatedAt: pastDate(),
  }));
});

test("Verified email can claim a manually added member without changing its member ID", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedDb = testEnv.authenticatedContext("manual_uid_001", {
    email: "manual@example.com",
    email_verified: true,
  }).firestore();
  const unverifiedDb = testEnv.authenticatedContext("unverified_uid_001", {
    email: "manual@example.com",
    email_verified: false,
  }).firestore();

  const group = validGroupPayload();
  group.members.manual_member_1 = {
    memberId: "manual_member_1",
    name: "Manual Member",
    email: "manual@example.com",
    phone: "9876500000",
    uid: "",
    active: true,
  };
  group.activeMemberIds.push("manual_member_1");
  group.memberEmails = ["manual@example.com"];
  group.memberIdentityByEmail = {
    "manual@example.com": { memberId: "manual_member_1", uid: "" },
  };
  group.memberBalancesPaise.manual_member_1 = 0;

  await assertSucceeds(aliceDb.collection("groups").doc("grp_claim").set(group));
  await assertSucceeds(
    verifiedDb.collection("groups").where("memberEmails", "array-contains", "manual@example.com").get()
  );
  await assertSucceeds(verifiedDb.collection("groups").doc("grp_claim").get());
  await assertFails(unverifiedDb.collection("groups").doc("grp_claim").get());

  const claimed = { ...group.members.manual_member_1, uid: "manual_uid_001" };
  await assertSucceeds(
    verifiedDb.collection("groups").doc("grp_claim").update({
      members: { ...group.members, manual_member_1: claimed },
      memberUids: [...group.memberUids, "manual_uid_001"],
      memberEmails: ["manual@example.com"],
      memberIdentityByEmail: {
        "manual@example.com": { memberId: "manual_member_1", uid: "manual_uid_001" },
      },
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    verifiedDb.collection("groups").doc("grp_claim").collection("expenses").get()
  );
});

test("Multi-member expense edits require peer confirmation while solo/approved edits and audit logs work properly", async () => {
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

  // Bob CANNOT edit Alice's expense directly without a pending approval request!
  await assertFails(
    bobDb.collection("groups").doc("grp_adyar").collection("expenses").doc("exp_1").update({
      amountPaise: 150000,
      splitsPaise: { [ALICE_UID]: 75000, [BOB_UID]: 75000 },
      updatedBy: BOB_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Bob submits a pending change request instead (leaves expense untouched until confirmed).
  const bobReqRef = bobDb.collection("groups").doc("grp_adyar").collection("expense_change_requests").doc("req_1");
  await assertSucceeds(
    bobReqRef.set({
      groupId: "grp_adyar",
      expenseId: "exp_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: BOB_UID,
      requestedByMemberId: BOB_UID,
      requestedByName: "Karthik",
      reason: "Included ₹300 coconut oil from same bill",
      originalPaidByMemberId: ALICE_UID,
      originalPaidByUid: ALICE_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Milk & Vegetables",
      beforeCategory: "Groceries",
      beforeAmountPaise: 120000,
      beforePaidByMemberId: ALICE_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 60000, [BOB_UID]: 60000 },
      beforeNotes: "Koyambedu market",
      proposedTitle: "Milk & Vegetables",
      proposedCategory: "Groceries",
      proposedAmountPaise: 150000,
      proposedPaidByMemberId: ALICE_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 75000, [BOB_UID]: 75000 },
      proposedNotes: "Koyambedu market",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Alice (original payer & admin, != requester Bob) approves and applies atomically!
  const approveBatch = writeBatch(aliceDb);
  const aliceGroupRef = aliceDb.collection("groups").doc("grp_adyar");
  approveBatch.update(aliceGroupRef.collection("expense_change_requests").doc("req_1"), {
    status: "APPROVED",
    reviewedByUid: ALICE_UID,
    reviewedByName: "Ananya",
    reviewNote: "Confirmed receipt",
    reviewedAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  approveBatch.update(aliceGroupRef.collection("expenses").doc("exp_1"), {
    title: "Milk & Vegetables",
    category: "Groceries",
    amountPaise: 150000,
    paidByMemberId: ALICE_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 75000, [BOB_UID]: 75000 },
    notes: "Koyambedu market",
    deleted: false,
    lastChangeRequestId: "req_1",
    updatedBy: ALICE_UID,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(approveBatch.commit());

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

  // A confirmed settlement is permanently immutable, including amount corrections.
  await assertFails(
    aliceDb.collection("groups").doc("grp_adyar").collection("settlements").doc("stl_1").update({
      actualPaidPaise: 30000,
      variancePaise: -20000,
      varianceType: "DEFICIT",
      updatedAt: pastDate(700),
    })
  );
  await assertFails(
    aliceDb.collection("groups").doc("grp_adyar").collection("settlements").doc("stl_1").delete()
  );

  // Add an expense in the month before it is closed.
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_adyar").collection("expenses").doc("exp_closed_month").set({
      groupId: "grp_adyar",
      cycleId: "2026-12",
      title: "November grocery receipt",
      category: "Groceries",
      amountPaise: 150000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 75000, [BOB_UID]: 75000 },
      notes: "Entered on time",
      deleted: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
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

  // A settled-month expense cannot be edited in place.
  const closedExpenseRef = aliceDb.collection("groups").doc("grp_adyar").collection("expenses").doc("exp_closed_month");
  await assertFails(closedExpenseRef.update({
    amountPaise: 160000,
    updatedBy: ALICE_UID,
    updatedAt: pastDate(400),
  }));
  // Closed-period expenses are strictly immutable and cannot be moved or altered in place;
  // late corrections/entries must be appended as new docs + adjustments in the active cycle.
  await assertFails(closedExpenseRef.update({
    cycleId: "2027-01",
    originalCycleId: "2026-12",
    expenseDateMillis: new Date("2026-12-05T12:00:00Z").getTime(),
    isLateEntry: true,
    amountPaise: 160000,
    splitsPaise: { [ALICE_UID]: 80000, [BOB_UID]: 80000 },
    updatedBy: ALICE_UID,
    updatedAt: pastDate(300),
  }));

  // A separate late-expense adjustment can be appended to the open cycle.
  const adjustmentRef = aliceDb.collection("groups").doc("grp_adyar").collection("adjustments").doc("adj_late_nov_1");
  await assertSucceeds(adjustmentRef.set({
    groupId: "grp_adyar",
    cycleId: "2027-01",
    originalCycleId: "2026-12",
    type: "LATE_EXPENSE",
    sourceExpenseId: "exp_nov_20",
    amountPaise: 150000,
    memberDeltasPaise: { [ALICE_UID]: 75000, [BOB_UID]: -75000 },
    idempotencyKey: "late-expense:exp_nov_20:rev1",
    reason: "Expense entered after monthly settlement",
    createdBy: ALICE_UID,
    memberUids: [ALICE_UID, BOB_UID],
    createdAt: pastDate(600),
  }));
  await assertFails(adjustmentRef.update({ amountPaise: 100000 }));
  await assertFails(adjustmentRef.delete());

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

test("Public group-link join captures verified login email and blocks spoofed emails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, {
    email: "Charlie@Example.com",
    email_verified: true,
  }).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_public_join_email");
  await assertSucceeds(groupRef.set(validGroupPayload()));

  // Spoofed email rejected.
  await assertFails(
    charlieDb.collection("groups").doc("grp_public_join_email").update({
      "members.mem_e0000001": {
        memberId: "mem_e0000001",
        name: "Charlie",
        phone: "",
        email: "spoof@example.com",
        upiId: "",
        uid: CHARLIE_UID,
        active: true,
      },
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      activeMemberIds: [ALICE_UID, BOB_UID, "mem_e0000001"],
      memberEmails: ["spoof@example.com"],
      memberIdentityByEmail: {
        "spoof@example.com": { memberId: "mem_e0000001", uid: CHARLIE_UID },
      },
      "memberBalancesPaise.mem_e0000001": 0,
      lastJoinedMemberId: "mem_e0000001",
      updatedAt: pastDate(),
    })
  );

  // Matching verified login email succeeds and populates the identity index.
  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_public_join_email").update({
      "members.mem_e0000001": {
        memberId: "mem_e0000001",
        name: "Charlie",
        phone: "",
        email: "Charlie@Example.com",
        upiId: "",
        uid: CHARLIE_UID,
        active: true,
      },
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      activeMemberIds: [ALICE_UID, BOB_UID, "mem_e0000001"],
      memberEmails: ["charlie@example.com"],
      memberIdentityByEmail: {
        "charlie@example.com": { memberId: "mem_e0000001", uid: CHARLIE_UID },
      },
      "memberBalancesPaise.mem_e0000001": 0,
      lastJoinedMemberId: "mem_e0000001",
      updatedAt: pastDate(),
    })
  );
});

test("Self-left member can reactivate original record and cannot create a duplicate; kicked member cannot self-rejoin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const groupRef = aliceDb.collection("groups").doc("grp_self_rejoin");
  const group = validGroupPayload();
  await assertSucceeds(groupRef.set(group));

  // Bob leaves voluntarily (removedBy == BOB_UID), so leftMemberByUid records Bob.
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_self_rejoin").update({
      members: {
        ...group.members,
        [BOB_UID]: { ...group.members[BOB_UID], active: false, removedBy: BOB_UID, removalReason: "Left group" },
      },
      memberUids: [ALICE_UID],
      activeMemberIds: [ALICE_UID],
      memberEmails: [],
      memberIdentityByEmail: {},
      leftMemberByUid: { [BOB_UID]: BOB_UID },
      updatedAt: pastDate(2000),
    })
  );

  // Self-left Bob cannot join as a brand-new duplicate member.
  await assertFails(
    bobDb.collection("groups").doc("grp_self_rejoin").update({
      "members.mem_b0000009": {
        memberId: "mem_b0000009",
        name: "Bob Dup",
        phone: "",
        email: "",
        upiId: "",
        uid: BOB_UID,
        active: true,
      },
      memberUids: [ALICE_UID, BOB_UID],
      activeMemberIds: [ALICE_UID, "mem_b0000009"],
      "memberBalancesPaise.mem_b0000009": 0,
      lastJoinedMemberId: "mem_b0000009",
      updatedAt: pastDate(1500),
    })
  );

  // Self-left Bob can read and reactivate his original member record.
  await assertSucceeds(bobDb.collection("groups").doc("grp_self_rejoin").get());
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_self_rejoin").update({
      members: {
        ...group.members,
        [BOB_UID]: {
          ...group.members[BOB_UID],
          email: "bob@example.com",
          active: true,
          removedBy: BOB_UID,
          removalReason: "Left group",
          restoredBy: BOB_UID,
        },
      },
      memberUids: [ALICE_UID, BOB_UID],
      activeMemberIds: [ALICE_UID, BOB_UID],
      memberEmails: ["bob@example.com"],
      memberIdentityByEmail: {
        "bob@example.com": { memberId: BOB_UID, uid: BOB_UID },
      },
      leftMemberByUid: {},
      updatedAt: pastDate(1000),
    })
  );

  // Alice removes Bob (not self-leave): Bob cannot read or rejoin on his own.
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_self_rejoin").update({
      members: {
        ...group.members,
        [BOB_UID]: { ...group.members[BOB_UID], active: false, removedBy: ALICE_UID, removalReason: "Removed" },
      },
      memberUids: [ALICE_UID],
      activeMemberIds: [ALICE_UID],
      memberEmails: [],
      memberIdentityByEmail: {},
      leftMemberByUid: {},
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("groups").doc("grp_self_rejoin").get());
});

test("Sole remaining invited member (mem_... ID) can archive the group while non-members cannot", async () => {
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memberId = "mem_8d339629";

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("groups").doc("grp_archive_invited").set({
      ...validGroupPayload(),
      createdBy: ALICE_UID,
      memberUids: [CHARLIE_UID],
      activeMemberIds: [memberId],
      memberEmails: ["charlie@example.com"],
      memberIdentityByEmail: {
        "charlie@example.com": { memberId, uid: CHARLIE_UID },
      },
      members: {
        [ALICE_UID]: {
          memberId: ALICE_UID,
          name: "Alice",
          phone: "",
          email: "alice@example.com",
          upiId: "",
          uid: ALICE_UID,
          active: false,
          removedBy: ALICE_UID,
        },
        [memberId]: {
          memberId,
          name: "Charlie",
          phone: "",
          email: "charlie@example.com",
          upiId: "",
          uid: CHARLIE_UID,
          active: true,
        },
      },
      memberBalancesPaise: { [ALICE_UID]: 0, [memberId]: 0 },
    });
  });

  await assertFails(
    outsiderDb.collection("groups").doc("grp_archive_invited").update({
      archived: true,
      archivedAt: pastDate(500),
      archivedBy: ALICE_UID,
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_archive_invited").update({
      archived: true,
      archivedAt: pastDate(500),
      archivedBy: CHARLIE_UID,
      updatedAt: pastDate(500),
    })
  );
});

test("Anonymous feedback allows PII-free submissions and restricts reads/deletes to verified owner", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ownerDb = testEnv.authenticatedContext("owner_uid_001", {
    email: "vasantharaidu@gmail.com",
    email_verified: true,
  }).firestore();

  const validFeedback = {
    category: "Good",
    message: "Tea Master animation and faster sign out feel great!",
    rating: 5,
    platform: "ANDROID",
    appVersion: "1.0.47",
    createdAt: serverTimestamp(),
  };

  // Unauthenticated submission blocked.
  await assertFails(unauthDb.collection("anonymous_feedback").doc("fb_unauth").set(validFeedback));

  // Signed-in valid anonymous feedback succeeds.
  await assertSucceeds(aliceDb.collection("anonymous_feedback").doc("fb_1").set(validFeedback));

  // Any PII field (userId / email / displayName) must be rejected.
  await assertFails(aliceDb.collection("anonymous_feedback").doc("fb_pii_1").set({
    ...validFeedback,
    email: "alice@example.com",
  }));
  await assertFails(aliceDb.collection("anonymous_feedback").doc("fb_pii_2").set({
    ...validFeedback,
    userId: ALICE_UID,
  }));

  // Regular signed-in users cannot read, list, update, or delete feedback.
  await assertFails(aliceDb.collection("anonymous_feedback").doc("fb_1").get());
  await assertFails(aliceDb.collection("anonymous_feedback").get());
  await assertFails(aliceDb.collection("anonymous_feedback").doc("fb_1").update({ message: "Edited" }));
  await assertFails(aliceDb.collection("anonymous_feedback").doc("fb_1").delete());

  // Verified app owner can read, list, and delete anonymous feedback (but not edit).
  await assertSucceeds(ownerDb.collection("anonymous_feedback").doc("fb_1").get());
  await assertSucceeds(ownerDb.collection("anonymous_feedback").get());
  await assertFails(ownerDb.collection("anonymous_feedback").doc("fb_1").update({ message: "Tamper" }));
  await assertSucceeds(ownerDb.collection("anonymous_feedback").doc("fb_1").delete());
});

test("Revert close month allows owner direct revert & non-requester member revert while migrating active entries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("groups").doc("grp_revert_flow").set({
      ...validGroupPayload([ALICE_UID, BOB_UID], ALICE_UID),
      activeCycleId: "2027-01",
      closedCycles: ["2026-12"],
      openingBalancesByCycle: { "2026-12": {}, "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000 } },
      memberBalancesPaise: { [ALICE_UID]: 15000, [BOB_UID]: -15000 },
    });
    await adminDb.collection("groups").doc("grp_revert_flow").collection("expenses").doc("exp_jan_1").set({
      groupId: "grp_revert_flow",
      cycleId: "2027-01",
      title: "Jan Snacks",
      category: "Food & Dining",
      amountPaise: 20000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 10000, [BOB_UID]: 10000 },
      deleted: false,
      originalCycleId: "2027-01",
      expenseDateMillis: now.getTime(),
      isLateEntry: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  // Non-owner Bob cannot revert without a pending request from Alice, nor approve his own request.
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_revert_flow").update({
      pendingRolloverRevert: {
        targetCycleId: "2026-12",
        fromActiveCycleId: "2027-01",
        reason: "Closed Dec by mistake",
        requestedByUid: BOB_UID,
        requestedByName: "Karthik",
        requestedAtMillis: Date.now(),
      },
      updatedAt: pastDate(1000),
    })
  );

  // Self-approval by non-owner Bob fails.
  const bobSelfBatch = writeBatch(bobDb);
  bobSelfBatch.update(bobDb.collection("groups").doc("grp_revert_flow"), {
    activeCycleId: "2026-12",
    closedCycles: [],
    openingBalancesByCycle: { "2026-12": {} },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2026-12",
    memberBalancesPaise: { [ALICE_UID]: 15000, [BOB_UID]: -15000 },
    updatedAt: pastDate(500),
  });
  await assertFails(bobSelfBatch.commit());

  // Owner Alice can directly revert & migrate active-cycle expense back to reopened Dec 2026.
  const aliceRevertBatch = writeBatch(aliceDb);
  aliceRevertBatch.update(aliceDb.collection("groups").doc("grp_revert_flow").collection("expenses").doc("exp_jan_1"), {
    cycleId: "2026-12",
    isLateEntry: false,
    updatedBy: ALICE_UID,
    updatedAt: pastDate(400),
  });
  aliceRevertBatch.update(aliceDb.collection("groups").doc("grp_revert_flow"), {
    activeCycleId: "2026-12",
    closedCycles: [],
    openingBalancesByCycle: { "2026-12": {} },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2026-12",
    memberBalancesPaise: { [ALICE_UID]: 15000, [BOB_UID]: -15000 },
    updatedAt: pastDate(400),
  });
  await assertSucceeds(aliceRevertBatch.commit());
});

test("Revert close month full batch: owner direct revert & non-owner member approval migrate adjustments, legacy/stale expenses, settlements, chat & audit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@example.com", email_verified: true }).firestore();
  const now = pastDate(8000);

  const seedFullGroup = async (groupId, includeMultipleEntries = false) => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const adminDb = context.firestore();
      await adminDb.collection("groups").doc(groupId).set({
        ...validGroupPayload([ALICE_UID, BOB_UID, CHARLIE_UID], ALICE_UID),
        activeCycleId: "2027-02",
        closedCycles: ["2026-12", "2027-01"],
        openingBalancesByCycle: {
          "2026-12": {},
          "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000, [CHARLIE_UID]: 0 },
          "2027-02": { [ALICE_UID]: 10000, [BOB_UID]: -10000, [CHARLIE_UID]: 0 },
        },
        memberBalancesPaise: { [ALICE_UID]: -90000, [BOB_UID]: 90000, [CHARLIE_UID]: 0 },
      });
      // Reversal adjustment from Dec 2026 living in Feb 2027 (matches screenshot 2212026)
      await adminDb.collection("groups").doc(groupId).collection("adjustments").doc("adj_dec_rev").set({
        groupId,
        cycleId: "2027-02",
        originalCycleId: "2026-12",
        type: "EXPENSE_REVERSAL",
        sourceExpenseId: "exp_dec_deleted",
        amountPaise: -300000,
        memberDeltasPaise: { [ALICE_UID]: -100000, [BOB_UID]: 200000, [CHARLIE_UID]: -100000 },
        idempotencyKey: "rev_exp_dec_deleted_2027-02",
        reason: "Reverse deleted expense: Test",
        createdBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        createdAt: now,
      });
      // Legacy expense in 2027-02 missing originalCycleId/expenseDateMillis & missing Charlie in memberUids
      await adminDb.collection("groups").doc(groupId).collection("expenses").doc("exp_feb_legacy").set({
        groupId,
        cycleId: "2027-02",
        title: "Feb Chai Legacy",
        category: "Food & Dining",
        amountPaise: 6000,
        paidByMemberId: ALICE_UID,
        splitType: "EQUAL",
        splitsPaise: { [ALICE_UID]: 3000, [BOB_UID]: 3000 },
        deleted: false,
        isLateEntry: false,
        createdBy: ALICE_UID,
        updatedBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: now,
        updatedAt: now,
      });
      if (includeMultipleEntries) {
        for (let i = 1; i <= 15; i++) {
          await adminDb.collection("groups").doc(groupId).collection("expenses").doc(`exp_feb_${i}`).set({
            groupId,
            cycleId: "2027-02",
            title: `Feb Item ${i}`,
            category: "Groceries",
            amountPaise: 3000,
            paidByMemberId: ALICE_UID,
            splitType: "EQUAL",
            splitsPaise: { [ALICE_UID]: 1500, [BOB_UID]: 1500 },
            deleted: false,
            originalCycleId: "2027-02",
            expenseDateMillis: now.getTime(),
            isLateEntry: false,
            createdBy: ALICE_UID,
            updatedBy: ALICE_UID,
            memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
            createdAt: now,
            updatedAt: now,
          });
        }
      }
      await adminDb.collection("groups").doc(groupId).collection("settlements").doc("stl_feb_1").set({
        groupId,
        cycleId: "2027-02",
        fromMemberId: BOB_UID,
        toMemberId: ALICE_UID,
        expectedAmountPaise: 5000,
        actualPaidPaise: 5000,
        variancePaise: 0,
        varianceType: "EXACT",
        status: "CONFIRMED",
        paymentMethod: "MANUAL",
        upiTxnId: "MANUAL123456",
        initiatedBy: BOB_UID,
        confirmedBy: BOB_UID,
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        createdAt: now,
        updatedAt: now,
      });
    });
  };

  // Case A: Group Owner Alice directly reverts full batch (15 expenses + 1 legacy + 1 settlement + 1 adjustment + group + msg + audit)
  await seedFullGroup("grp_revert_owner_full", true);
  const ownerBatch = writeBatch(aliceDb);
  const ownerGrpRef = aliceDb.collection("groups").doc("grp_revert_owner_full");
  ownerBatch.update(ownerGrpRef.collection("adjustments").doc("adj_dec_rev"), { cycleId: "2027-01" });
  ownerBatch.update(ownerGrpRef.collection("expenses").doc("exp_feb_legacy"), {
    cycleId: "2027-01",
    updatedBy: ALICE_UID,
    updatedAt: serverTimestamp(),
  });
  for (let i = 1; i <= 15; i++) {
    ownerBatch.update(ownerGrpRef.collection("expenses").doc(`exp_feb_${i}`), {
      cycleId: "2027-01",
      isLateEntry: true,
      updatedBy: ALICE_UID,
      updatedAt: serverTimestamp(),
    });
  }
  ownerBatch.update(ownerGrpRef.collection("settlements").doc("stl_feb_1"), {
    cycleId: "2027-01",
    updatedAt: serverTimestamp(),
  });
  ownerBatch.update(ownerGrpRef, {
    activeCycleId: "2027-01",
    closedCycles: ["2026-12"],
    openingBalancesByCycle: {
      "2026-12": {},
      "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000, [CHARLIE_UID]: 0 },
    },
    memberBalancesPaise: { [ALICE_UID]: -90000, [BOB_UID]: 90000, [CHARLIE_UID]: 0 },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2027-01",
    updatedAt: serverTimestamp(),
  });
  ownerBatch.set(ownerGrpRef.collection("messages").doc("msg_revert_1"), {
    groupId: "grp_revert_owner_full",
    cycleId: "2027-01",
    type: "CARRY_FORWARD",
    senderId: ALICE_UID,
    senderName: "Alice",
    body: "Month close reverted: Feb 2027 → Jan 2027",
    metadata: { revertedFromCycle: "2027-02", reopenedCycle: "2027-01" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: serverTimestamp(),
  });
  ownerBatch.set(ownerGrpRef.collection("audit_logs").doc("audit_revert_1"), {
    groupId: "grp_revert_owner_full",
    cycleId: "2027-01",
    actionType: "MONTHLY_ROLLOVER_REVERTED",
    targetId: "2027-01",
    targetLabel: "Feb 2027 ↩ Jan 2027",
    actorId: ALICE_UID,
    actorName: "Alice",
    reason: "Reverted by Owner Alice: Wrong close",
    beforeState: { activeCycleId: "2027-02", closedCycle: "2027-01" },
    afterState: { activeCycleId: "2027-01", approvedBy: "Alice" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    timestamp: serverTimestamp(),
  });
  await assertSucceeds(ownerBatch.commit());

  // Case B: Non-owner Bob requests revert -> Non-owner member Charlie (with stale exp_feb_legacy.memberUids) approves!
  await seedFullGroup("grp_revert_member_approve", false);
  const reqBatch = writeBatch(bobDb);
  const memberGrpRefBob = bobDb.collection("groups").doc("grp_revert_member_approve");
  reqBatch.update(memberGrpRefBob, {
    pendingRolloverRevert: {
      targetCycleId: "2027-01",
      fromActiveCycleId: "2027-02",
      reason: "Need to edit Jan 2027 entries",
      requestedByUid: BOB_UID,
      requestedByName: "Bob",
      requestedAtMillis: Date.now(),
    },
    updatedAt: serverTimestamp(),
  });
  reqBatch.set(memberGrpRefBob.collection("messages").doc("msg_req_1"), {
    groupId: "grp_revert_member_approve",
    cycleId: "2027-02",
    type: "CARRY_FORWARD",
    senderId: BOB_UID,
    senderName: "Bob",
    body: "Revert Close Month requested by Bob",
    metadata: { revertRequestTarget: "2027-01", revertRequestFrom: "2027-02", requestedBy: "Bob" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: serverTimestamp(),
  });
  await assertSucceeds(reqBatch.commit());

  const charlieBatch = writeBatch(charlieDb);
  const memberGrpRefCharlie = charlieDb.collection("groups").doc("grp_revert_member_approve");
  charlieBatch.update(memberGrpRefCharlie.collection("adjustments").doc("adj_dec_rev"), { cycleId: "2027-01" });
  charlieBatch.update(memberGrpRefCharlie.collection("expenses").doc("exp_feb_legacy"), {
    cycleId: "2027-01",
    updatedBy: CHARLIE_UID,
    updatedAt: serverTimestamp(),
  });
  charlieBatch.update(memberGrpRefCharlie.collection("settlements").doc("stl_feb_1"), {
    cycleId: "2027-01",
    updatedAt: serverTimestamp(),
  });
  charlieBatch.update(memberGrpRefCharlie, {
    activeCycleId: "2027-01",
    closedCycles: ["2026-12"],
    openingBalancesByCycle: {
      "2026-12": {},
      "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000, [CHARLIE_UID]: 0 },
    },
    memberBalancesPaise: { [ALICE_UID]: -90000, [BOB_UID]: 90000, [CHARLIE_UID]: 0 },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2027-01",
    updatedAt: serverTimestamp(),
  });
  charlieBatch.set(memberGrpRefCharlie.collection("messages").doc("msg_revert_2"), {
    groupId: "grp_revert_member_approve",
    cycleId: "2027-01",
    type: "CARRY_FORWARD",
    senderId: CHARLIE_UID,
    senderName: "Charlie",
    body: "Month close reverted by Bob & Charlie",
    metadata: { revertedFromCycle: "2027-02", reopenedCycle: "2027-01" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: serverTimestamp(),
  });
  charlieBatch.set(memberGrpRefCharlie.collection("audit_logs").doc("audit_revert_2"), {
    groupId: "grp_revert_member_approve",
    cycleId: "2027-01",
    actionType: "MONTHLY_ROLLOVER_REVERTED",
    targetId: "2027-01",
    targetLabel: "Feb 2027 ↩ Jan 2027",
    actorId: CHARLIE_UID,
    actorName: "Charlie",
    reason: "Reverted by Bob & Charlie: Need to edit Jan 2027 entries",
    beforeState: { activeCycleId: "2027-02", closedCycle: "2027-01" },
    afterState: { activeCycleId: "2027-01", approvedBy: "Charlie" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    timestamp: serverTimestamp(),
  });
  await assertSucceeds(charlieBatch.commit());

  // Case C: Non-owner Bob requests revert -> Group Owner Alice approves (including folding LATE_EXPENSE adjustment)!
  await seedFullGroup("grp_revert_owner_approves", false);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("groups").doc("grp_revert_owner_approves").collection("adjustments").doc("adj_late_jan").set({
      groupId: "grp_revert_owner_approves",
      cycleId: "2027-02",
      originalCycleId: "2027-01",
      type: "LATE_EXPENSE",
      sourceExpenseId: "exp_feb_legacy",
      amountPaise: 6000,
      memberDeltasPaise: { [ALICE_UID]: 3000, [BOB_UID]: -3000 },
      idempotencyKey: "late_exp_feb_legacy_2027-01",
      reason: "Late entry from Jan 2027",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: now,
    });
  });
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_revert_owner_approves").update({
      pendingRolloverRevert: {
        targetCycleId: "2027-01",
        fromActiveCycleId: "2027-02",
        reason: "Bob requests revert for Jan",
        requestedByUid: BOB_UID,
        requestedByName: "Bob",
        requestedAtMillis: Date.now(),
      },
      updatedAt: serverTimestamp(),
    })
  );
  const ownerApproveBatch = writeBatch(aliceDb);
  const oaGrpRef = aliceDb.collection("groups").doc("grp_revert_owner_approves");
  ownerApproveBatch.delete(oaGrpRef.collection("adjustments").doc("adj_late_jan"));
  ownerApproveBatch.update(oaGrpRef.collection("adjustments").doc("adj_dec_rev"), { cycleId: "2027-01" });
  ownerApproveBatch.update(oaGrpRef, {
    activeCycleId: "2027-01",
    closedCycles: ["2026-12"],
    openingBalancesByCycle: {
      "2026-12": {},
      "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000, [CHARLIE_UID]: 0 },
    },
    memberBalancesPaise: { [ALICE_UID]: -90000, [BOB_UID]: 90000, [CHARLIE_UID]: 0 },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2027-01",
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(ownerApproveBatch.commit());

  // Case D: Owner Alice sends request to members -> Non-owner Bob approves!
  await seedFullGroup("grp_revert_owner_reqs_member_approves", false);
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_revert_owner_reqs_member_approves").update({
      pendingRolloverRevert: {
        targetCycleId: "2027-01",
        fromActiveCycleId: "2027-02",
        reason: "Owner asks member to double check & confirm",
        requestedByUid: ALICE_UID,
        requestedByName: "Alice",
        requestedAtMillis: Date.now(),
      },
      updatedAt: serverTimestamp(),
    })
  );
  const bobApproveBatch = writeBatch(bobDb);
  const baGrpRef = bobDb.collection("groups").doc("grp_revert_owner_reqs_member_approves");
  bobApproveBatch.update(baGrpRef.collection("adjustments").doc("adj_dec_rev"), { cycleId: "2027-01" });
  bobApproveBatch.update(baGrpRef, {
    activeCycleId: "2027-01",
    closedCycles: ["2026-12"],
    openingBalancesByCycle: {
      "2026-12": {},
      "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000, [CHARLIE_UID]: 0 },
    },
    memberBalancesPaise: { [ALICE_UID]: -90000, [BOB_UID]: 90000, [CHARLIE_UID]: 0 },
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: "2027-01",
    updatedAt: serverTimestamp(),
  });
  bobApproveBatch.set(baGrpRef.collection("audit_logs").doc("audit_ba_1"), {
    groupId: "grp_revert_owner_reqs_member_approves",
    cycleId: "2027-01",
    actionType: "MONTHLY_ROLLOVER_REVERTED",
    targetId: "2027-01",
    targetLabel: "Feb 2027 ↩ Jan 2027",
    actorId: BOB_UID,
    actorName: "Bob",
    reason: "Reverted by Alice & Bob",
    beforeState: { activeCycleId: "2027-02", closedCycle: "2027-01" },
    afterState: { activeCycleId: "2027-01", approvedBy: "Bob" },
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    timestamp: serverTimestamp(),
  });
  await assertSucceeds(bobApproveBatch.commit());
});

test("Group owner can reset group fresh to zero while non-owner cannot, and owner can archive multi-member group with reason", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("groups").doc("grp_owner_reset").set({
      ...validGroupPayload([ALICE_UID, BOB_UID], ALICE_UID),
      activeCycleId: "2027-01",
      closedCycles: ["2026-12"],
      openingBalancesByCycle: { "2026-12": {}, "2027-01": { [ALICE_UID]: 5000, [BOB_UID]: -5000 } },
      memberBalancesPaise: { [ALICE_UID]: 5000, [BOB_UID]: -5000 },
    });
    await adminDb.collection("groups").doc("grp_owner_reset").collection("expenses").doc("exp_reset_1").set({
      groupId: "grp_owner_reset",
      cycleId: "2027-01",
      title: "Old Tea",
      category: "Food & Dining",
      amountPaise: 10000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 5000, [BOB_UID]: 5000 },
      deleted: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("groups").doc("grp_owner_reset").collection("expense_change_requests").doc("req_reset_1").set({
      groupId: "grp_owner_reset",
      expenseId: "exp_reset_1",
      changeType: "DELETE",
      status: "PENDING",
      cycleId: "2027-01",
      isFromClosedCycle: false,
      requestedByUid: BOB_UID,
      requestedByMemberId: BOB_UID,
      requestedByName: "Bob",
      reason: "Test delete",
      originalPaidByMemberId: ALICE_UID,
      originalPaidByUid: ALICE_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Old Tea",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 10000,
      beforePaidByMemberId: ALICE_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 5000, [BOB_UID]: 5000 },
      beforeNotes: "",
      proposedTitle: "Old Tea",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 10000,
      proposedPaidByMemberId: ALICE_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 5000, [BOB_UID]: 5000 },
      proposedNotes: "",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("groups").doc("grp_owner_archive").set({
      ...validGroupPayload([ALICE_UID, BOB_UID], ALICE_UID),
    });
  });

  // Non-owner Bob cannot reset group or archive multi-member group.
  const bobResetBatch = writeBatch(bobDb);
  bobResetBatch.delete(bobDb.collection("groups").doc("grp_owner_reset").collection("expenses").doc("exp_reset_1"));
  bobResetBatch.delete(bobDb.collection("groups").doc("grp_owner_reset").collection("expense_change_requests").doc("req_reset_1"));
  bobResetBatch.update(bobDb.collection("groups").doc("grp_owner_reset"), {
    activeCycleId: "2027-01",
    closedCycles: [],
    openingBalancesByCycle: {},
    memberBalancesPaise: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    processedTransactions: [],
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: null,
    resetCount: 1,
    lastResetAt: serverTimestamp(),
    lastResetBy: BOB_UID,
    updatedAt: serverTimestamp(),
  });
  await assertFails(bobResetBatch.commit());
  await assertFails(
    bobDb.collection("groups").doc("grp_owner_archive").update({
      archived: true,
      archivedAt: serverTimestamp(),
      archivedBy: BOB_UID,
      ownerArchiveReason: "Trying to archive",
      updatedAt: serverTimestamp(),
    })
  );

  // Owner Alice resets same group to ₹0.00 and deletes ledger subcollection docs in the same batch.
  const aliceResetBatch = writeBatch(aliceDb);
  aliceResetBatch.delete(aliceDb.collection("groups").doc("grp_owner_reset").collection("expenses").doc("exp_reset_1"));
  aliceResetBatch.delete(aliceDb.collection("groups").doc("grp_owner_reset").collection("expense_change_requests").doc("req_reset_1"));
  aliceResetBatch.update(aliceDb.collection("groups").doc("grp_owner_reset"), {
    activeCycleId: "2027-01",
    closedCycles: [],
    openingBalancesByCycle: {},
    memberBalancesPaise: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    processedTransactions: [],
    pendingRolloverRevert: null,
    autoRolloverPausedCycle: null,
    resetCount: 1,
    lastResetAt: serverTimestamp(),
    lastResetBy: ALICE_UID,
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(aliceResetBatch.commit());

  // Owner Alice archives multi-member group with explicit reason, preserving activeMemberIds.
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_owner_archive").update({
      archived: true,
      archivedAt: serverTimestamp(),
      archivedBy: ALICE_UID,
      ownerArchiveReason: "Starting fresh ledger for New Year",
      updatedAt: serverTimestamp(),
    })
  );
});

test("Option A pending expense changes: solo direct edits work, multi-member blocks direct/self-approval & allows any other peer (payer/admin/member)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(8000);

  // 1. Solo group allows direct active-cycle edit & soft-delete without pending approval
  const soloGrp = validGroupPayload([ALICE_UID], ALICE_UID);
  await assertSucceeds(aliceDb.collection("groups").doc("grp_solo_edit").set(soloGrp));
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_solo_edit").collection("expenses").doc("exp_solo_1").set({
      groupId: "grp_solo_edit",
      cycleId: "2026-12",
      title: "Solo Tea",
      category: "Food & Dining",
      amountPaise: 5000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 5000 },
      notes: "",
      deleted: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_solo_edit").collection("expenses").doc("exp_solo_1").update({
      title: "Solo Coffee",
      amountPaise: 6000,
      splitsPaise: { [ALICE_UID]: 6000 },
      updatedBy: ALICE_UID,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_solo_edit").collection("expenses").doc("exp_solo_1").update({
      deleted: true,
      updatedBy: ALICE_UID,
      updatedAt: pastDate(1000),
    })
  );

  // 2. 3-member group (Alice = admin, Bob = original payer, Charlie = other active member)
  const teamGrp = validGroupPayload([ALICE_UID, BOB_UID, CHARLIE_UID], ALICE_UID);
  await assertSucceeds(aliceDb.collection("groups").doc("grp_team_confirm").set(teamGrp));
  const bobPaidExp = {
    groupId: "grp_team_confirm",
    cycleId: "2026-12",
    title: "Team Dinner",
    category: "Food & Dining",
    amountPaise: 90000,
    paidByMemberId: BOB_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 30000, [BOB_UID]: 30000, [CHARLIE_UID]: 30000 },
    notes: "Original bill",
    deleted: false,
    createdBy: BOB_UID,
    updatedBy: BOB_UID,
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1").set(bobPaidExp)
  );

  // Even the original payer (Bob) or group admin (Alice) CANNOT directly update/soft-delete an expense without approval
  await assertFails(
    bobDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1").update({
      title: "Typo fix without confirmation",
      updatedBy: BOB_UID,
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    aliceDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1").update({
      deleted: true,
      updatedBy: ALICE_UID,
      updatedAt: pastDate(3000),
    })
  );

  // Bob requests a title+amount edit (even minor edits go through confirmation)
  const reqEditRef = bobDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_edit");
  await assertSucceeds(
    reqEditRef.set({
      groupId: "grp_team_confirm",
      expenseId: "exp_team_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: BOB_UID,
      requestedByMemberId: BOB_UID,
      requestedByName: "Bob",
      reason: "Corrected bill total",
      originalPaidByMemberId: BOB_UID,
      originalPaidByUid: BOB_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Team Dinner",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 90000,
      beforePaidByMemberId: BOB_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 30000, [BOB_UID]: 30000, [CHARLIE_UID]: 30000 },
      beforeNotes: "Original bill",
      proposedTitle: "Team Dinner Updated",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 120000,
      proposedPaidByMemberId: BOB_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
      proposedNotes: "Updated note",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Bob CANNOT approve his own change request
  const bobSelfApprove = writeBatch(bobDb);
  bobSelfApprove.update(reqEditRef, {
    status: "APPROVED",
    reviewedByUid: BOB_UID,
    reviewedByName: "Bob",
    reviewNote: "Self approve attempt",
    reviewedAt: pastDate(2000),
    updatedAt: pastDate(2000),
  });
  bobSelfApprove.update(bobDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1"), {
    title: "Team Dinner Updated",
    category: "Food & Dining",
    amountPaise: 120000,
    paidByMemberId: BOB_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
    notes: "Updated note",
    deleted: false,
    lastChangeRequestId: "req_team_edit",
    updatedBy: BOB_UID,
    updatedAt: pastDate(2000),
  });
  await assertFails(bobSelfApprove.commit());

  // Charlie CANNOT tamper with proposed amounts while approving Bob's request
  const charlieTamper = writeBatch(charlieDb);
  charlieTamper.update(charlieDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_edit"), {
    status: "APPROVED",
    reviewedByUid: CHARLIE_UID,
    reviewedByName: "Charlie",
    reviewNote: "Tampering amount",
    reviewedAt: pastDate(2000),
    updatedAt: pastDate(2000),
  });
  charlieTamper.update(charlieDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1"), {
    title: "Team Dinner Updated",
    category: "Food & Dining",
    amountPaise: 150000,
    paidByMemberId: BOB_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 50000, [BOB_UID]: 50000, [CHARLIE_UID]: 50000 },
    notes: "Updated note",
    deleted: false,
    lastChangeRequestId: "req_team_edit",
    updatedBy: CHARLIE_UID,
    updatedAt: pastDate(2000),
  });
  await assertFails(charlieTamper.commit());

  // Option A: Charlie (another active member apart from requester Bob) confirms the exact proposed change!
  const charlieApprove = writeBatch(charlieDb);
  charlieApprove.update(charlieDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_edit"), {
    status: "APPROVED",
    reviewedByUid: CHARLIE_UID,
    reviewedByName: "Charlie",
    reviewNote: "Looks accurate",
    reviewedAt: pastDate(1500),
    updatedAt: pastDate(1500),
  });
  charlieApprove.update(charlieDb.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_team_1"), {
    title: "Team Dinner Updated",
    category: "Food & Dining",
    amountPaise: 120000,
    paidByMemberId: BOB_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
    notes: "Updated note",
    deleted: false,
    lastChangeRequestId: "req_team_edit",
    updatedBy: CHARLIE_UID,
    updatedAt: pastDate(1500),
  });
  await assertSucceeds(charlieApprove.commit());

  // Alice requests DELETE -> Bob (original payer) REJECTS, and Alice requests again then CANCELS her own request
  const reqDel1 = aliceDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_del_1");
  await assertSucceeds(
    reqDel1.set({
      groupId: "grp_team_confirm",
      expenseId: "exp_team_1",
      changeType: "DELETE",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: ALICE_UID,
      requestedByMemberId: ALICE_UID,
      requestedByName: "Alice",
      reason: "Duplicate entry",
      originalPaidByMemberId: BOB_UID,
      originalPaidByUid: BOB_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Team Dinner Updated",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 120000,
      beforePaidByMemberId: BOB_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
      beforeNotes: "Updated note",
      proposedTitle: "Team Dinner Updated",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 120000,
      proposedPaidByMemberId: BOB_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
      proposedNotes: "Updated note",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(1200),
      updatedAt: pastDate(1200),
    })
  );
  // Charlie cannot cancel Alice's request
  await assertFails(
    charlieDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_del_1").update({
      status: "CANCELLED",
      reviewedByUid: CHARLIE_UID,
      reviewedByName: "Charlie",
      reviewNote: "Attempt cancel",
      reviewedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  // Bob rejects Alice's delete request
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_del_1").update({
      status: "REJECTED",
      reviewedByUid: BOB_UID,
      reviewedByName: "Bob",
      reviewNote: "Not a duplicate, keep it",
      reviewedAt: pastDate(900),
      updatedAt: pastDate(900),
    })
  );
  // Alice creates a second request and cancels it herself
  const reqDel2 = aliceDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_team_del_2");
  await assertSucceeds(
    reqDel2.set({
      groupId: "grp_team_confirm",
      expenseId: "exp_team_1",
      changeType: "DELETE",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: ALICE_UID,
      requestedByMemberId: ALICE_UID,
      requestedByName: "Alice",
      reason: "Accidental tap",
      originalPaidByMemberId: BOB_UID,
      originalPaidByUid: BOB_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Team Dinner Updated",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 120000,
      beforePaidByMemberId: BOB_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
      beforeNotes: "Updated note",
      proposedTitle: "Team Dinner Updated",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 120000,
      proposedPaidByMemberId: BOB_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 40000, [BOB_UID]: 40000, [CHARLIE_UID]: 40000 },
      proposedNotes: "Updated note",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(800),
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(
    reqDel2.update({
      status: "CANCELLED",
      reviewedByUid: ALICE_UID,
      reviewedByName: "Alice",
      reviewNote: "Cancelled by requester",
      reviewedAt: pastDate(700),
      updatedAt: pastDate(700),
    })
  );

  // 3. Closed-cycle EXPENSE_REVERSAL cannot be posted without an approved change request
  await assertFails(
    aliceDb.collection("groups").doc("grp_team_confirm").collection("adjustments").doc("adj_unapproved_rev").set({
      groupId: "grp_team_confirm",
      cycleId: "2026-12",
      originalCycleId: "2026-11",
      type: "EXPENSE_REVERSAL",
      sourceExpenseId: "exp_team_1",
      amountPaise: 120000,
      memberDeltasPaise: { [BOB_UID]: -80000, [ALICE_UID]: 40000, [CHARLIE_UID]: 40000 },
      idempotencyKey: "rev_unapproved_12345",
      reason: "Unauthorized reversal attempt",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(500),
    })
  );

  // 4. Closed-cycle expense edit via pending request + peer approval atomically posts EXPENSE_REVERSAL + replacement expense
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const admin = ctx.firestore();
    await admin.collection("groups").doc("grp_team_confirm").collection("expenses").doc("exp_closed_1").set({
      groupId: "grp_team_confirm",
      cycleId: "2026-11",
      title: "Nov Internet",
      category: "Utilities",
      amountPaise: 60000,
      paidByMemberId: BOB_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 20000, [BOB_UID]: 20000, [CHARLIE_UID]: 20000 },
      notes: "",
      deleted: false,
      createdBy: BOB_UID,
      updatedBy: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(9000),
      updatedAt: pastDate(9000),
    });
  });
  await assertSucceeds(
    charlieDb.collection("groups").doc("grp_team_confirm").collection("expense_change_requests").doc("req_closed_edit").set({
      groupId: "grp_team_confirm",
      expenseId: "exp_closed_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-11",
      isFromClosedCycle: true,
      requestedByUid: CHARLIE_UID,
      requestedByMemberId: CHARLIE_UID,
      requestedByName: "Charlie",
      reason: "Wrong plan amount",
      originalPaidByMemberId: BOB_UID,
      originalPaidByUid: BOB_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Nov Internet",
      beforeCategory: "Utilities",
      beforeAmountPaise: 60000,
      beforePaidByMemberId: BOB_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 20000, [BOB_UID]: 20000, [CHARLIE_UID]: 20000 },
      beforeNotes: "",
      proposedTitle: "Nov Fiber Internet",
      proposedCategory: "Utilities",
      proposedAmountPaise: 90000,
      proposedPaidByMemberId: BOB_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 30000, [BOB_UID]: 30000, [CHARLIE_UID]: 30000 },
      proposedNotes: "Upgraded plan",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );
  const aliceClosedBatch = writeBatch(aliceDb);
  const teamRef = aliceDb.collection("groups").doc("grp_team_confirm");
  aliceClosedBatch.update(teamRef.collection("expense_change_requests").doc("req_closed_edit"), {
    status: "APPROVED",
    reviewedByUid: ALICE_UID,
    reviewedByName: "Alice",
    reviewNote: "Confirmed",
    reviewedAt: pastDate(200),
    updatedAt: pastDate(200),
  });
  aliceClosedBatch.set(teamRef.collection("adjustments").doc("adj_closed_rev_1"), {
    groupId: "grp_team_confirm",
    cycleId: "2026-12",
    originalCycleId: "2026-11",
    type: "EXPENSE_REVERSAL",
    sourceExpenseId: "exp_closed_1",
    sourceChangeRequestId: "req_closed_edit",
    amountPaise: 60000,
    memberDeltasPaise: { [BOB_UID]: -40000, [ALICE_UID]: 20000, [CHARLIE_UID]: 20000 },
    idempotencyKey: "req_closed_rev_12345",
    reason: "Wrong plan amount",
    createdBy: ALICE_UID,
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: pastDate(200),
  });
  aliceClosedBatch.set(teamRef.collection("expenses").doc("exp_closed_rep_1"), {
    groupId: "grp_team_confirm",
    cycleId: "2026-12",
    originalCycleId: "2026-11",
    expenseDateMillis: Date.now() - 86400000,
    isLateEntry: true,
    lastChangeRequestId: "req_closed_edit",
    title: "Nov Fiber Internet",
    category: "Utilities",
    amountPaise: 90000,
    paidByMemberId: BOB_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 30000, [BOB_UID]: 30000, [CHARLIE_UID]: 30000 },
    notes: "Upgraded plan",
    deleted: false,
    createdBy: ALICE_UID,
    updatedBy: ALICE_UID,
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: pastDate(200),
    updatedAt: pastDate(200),
  });
  await assertSucceeds(aliceClosedBatch.commit());
});

test("Group creator and verified app admin can approve their own pending expense change request while regular member cannot", async () => {
  const OWNER_UID = "app_owner_uid_1";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "vasantharaidu@gmail.com",
    email_verified: true,
  }).firestore();
  const now = pastDate(8000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const admin = ctx.firestore();
    await admin.collection("groups").doc("grp_priv_approve").set({
      ...validGroupPayload([ALICE_UID, CHARLIE_UID, OWNER_UID], ALICE_UID),
      activeCycleId: "2026-12",
      memberBalancesPaise: { [ALICE_UID]: 60000, [CHARLIE_UID]: -30000, [OWNER_UID]: -30000 },
    });
    await admin.collection("groups").doc("grp_priv_approve").collection("expenses").doc("exp_priv_1").set({
      groupId: "grp_priv_approve",
      cycleId: "2026-12",
      title: "Shared Snack",
      category: "Food & Dining",
      amountPaise: 90000,
      paidByMemberId: ALICE_UID,
      splitType: "EQUAL",
      splitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      notes: "",
      deleted: false,
      createdBy: ALICE_UID,
      updatedBy: ALICE_UID,
      memberUids: [ALICE_UID, CHARLIE_UID, OWNER_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Regular member Charlie submits edit and STILL cannot self-approve
  const grpCharlie = charlieDb.collection("groups").doc("grp_priv_approve");
  await assertSucceeds(
    grpCharlie.collection("expense_change_requests").doc("req_charlie_self").set({
      groupId: "grp_priv_approve",
      expenseId: "exp_priv_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: CHARLIE_UID,
      requestedByMemberId: CHARLIE_UID,
      requestedByName: "Charlie",
      reason: "Try self approve",
      originalPaidByMemberId: ALICE_UID,
      originalPaidByUid: ALICE_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Shared Snack",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 90000,
      beforePaidByMemberId: ALICE_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      beforeNotes: "",
      proposedTitle: "Shared Snack",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 60000,
      proposedPaidByMemberId: ALICE_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 20000, [CHARLIE_UID]: 20000, [OWNER_UID]: 20000 },
      proposedNotes: "Lowered",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, CHARLIE_UID, OWNER_UID],
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );
  const charlieSelfBatch = writeBatch(charlieDb);
  charlieSelfBatch.update(grpCharlie.collection("expense_change_requests").doc("req_charlie_self"), {
    status: "APPROVED",
    reviewedByUid: CHARLIE_UID,
    reviewedByName: "Charlie",
    reviewNote: "Self approve",
    reviewedAt: pastDate(4000),
    updatedAt: pastDate(4000),
  });
  charlieSelfBatch.update(grpCharlie.collection("expenses").doc("exp_priv_1"), {
    title: "Shared Snack",
    category: "Food & Dining",
    amountPaise: 60000,
    paidByMemberId: ALICE_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 20000, [CHARLIE_UID]: 20000, [OWNER_UID]: 20000 },
    notes: "Lowered",
    deleted: false,
    lastChangeRequestId: "req_charlie_self",
    updatedBy: CHARLIE_UID,
    updatedAt: pastDate(4000),
  });
  await assertFails(charlieSelfBatch.commit());

  // 2. Group creator Alice submits edit and CAN approve her own request
  const grpAlice = aliceDb.collection("groups").doc("grp_priv_approve");
  await assertSucceeds(
    grpAlice.collection("expense_change_requests").doc("req_alice_self").set({
      groupId: "grp_priv_approve",
      expenseId: "exp_priv_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: ALICE_UID,
      requestedByMemberId: ALICE_UID,
      requestedByName: "Alice",
      reason: "Creator payer update",
      originalPaidByMemberId: ALICE_UID,
      originalPaidByUid: ALICE_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Shared Snack",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 90000,
      beforePaidByMemberId: ALICE_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      beforeNotes: "",
      proposedTitle: "Shared Snack",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 90000,
      proposedPaidByMemberId: CHARLIE_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      proposedNotes: "Paid by Charlie",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, CHARLIE_UID, OWNER_UID],
      createdAt: pastDate(3500),
      updatedAt: pastDate(3500),
    })
  );
  const aliceSelfBatch = writeBatch(aliceDb);
  aliceSelfBatch.update(grpAlice.collection("expense_change_requests").doc("req_alice_self"), {
    status: "APPROVED",
    reviewedByUid: ALICE_UID,
    reviewedByName: "Alice",
    reviewNote: "Approved by group creator",
    reviewedAt: pastDate(3000),
    updatedAt: pastDate(3000),
  });
  aliceSelfBatch.update(grpAlice.collection("expenses").doc("exp_priv_1"), {
    title: "Shared Snack",
    category: "Food & Dining",
    amountPaise: 90000,
    paidByMemberId: CHARLIE_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
    notes: "Paid by Charlie",
    deleted: false,
    lastChangeRequestId: "req_alice_self",
    updatedBy: ALICE_UID,
    updatedAt: pastDate(3000),
  });
  await assertSucceeds(aliceSelfBatch.commit());

  // 3. Verified app owner (even when not group creator) submits edit and CAN approve their own request
  const grpOwner = ownerDb.collection("groups").doc("grp_priv_approve");
  await assertSucceeds(
    grpOwner.collection("expense_change_requests").doc("req_owner_self").set({
      groupId: "grp_priv_approve",
      expenseId: "exp_priv_1",
      changeType: "EDIT",
      status: "PENDING",
      cycleId: "2026-12",
      isFromClosedCycle: false,
      requestedByUid: OWNER_UID,
      requestedByMemberId: OWNER_UID,
      requestedByName: "Vasantha",
      reason: "App admin correction",
      originalPaidByMemberId: CHARLIE_UID,
      originalPaidByUid: CHARLIE_UID,
      groupAdminUid: ALICE_UID,
      beforeTitle: "Shared Snack",
      beforeCategory: "Food & Dining",
      beforeAmountPaise: 90000,
      beforePaidByMemberId: CHARLIE_UID,
      beforeSplitType: "EQUAL",
      beforeSplitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      beforeNotes: "Paid by Charlie",
      proposedTitle: "Shared Snack Verified",
      proposedCategory: "Food & Dining",
      proposedAmountPaise: 90000,
      proposedPaidByMemberId: CHARLIE_UID,
      proposedSplitType: "EQUAL",
      proposedSplitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
      proposedNotes: "Admin verified",
      reviewedByUid: "",
      reviewedByName: "",
      reviewNote: "",
      memberUids: [ALICE_UID, CHARLIE_UID, OWNER_UID],
      createdAt: pastDate(2500),
      updatedAt: pastDate(2500),
    })
  );
  const ownerSelfBatch = writeBatch(ownerDb);
  ownerSelfBatch.update(grpOwner.collection("expense_change_requests").doc("req_owner_self"), {
    status: "APPROVED",
    reviewedByUid: OWNER_UID,
    reviewedByName: "Vasantha",
    reviewNote: "Approved by app admin",
    reviewedAt: pastDate(2000),
    updatedAt: pastDate(2000),
  });
  ownerSelfBatch.update(grpOwner.collection("expenses").doc("exp_priv_1"), {
    title: "Shared Snack Verified",
    category: "Food & Dining",
    amountPaise: 90000,
    paidByMemberId: CHARLIE_UID,
    splitType: "EQUAL",
    splitsPaise: { [ALICE_UID]: 30000, [CHARLIE_UID]: 30000, [OWNER_UID]: 30000 },
    notes: "Admin verified",
    deleted: false,
    lastChangeRequestId: "req_owner_self",
    updatedBy: OWNER_UID,
    updatedAt: pastDate(2000),
  });
  await assertSucceeds(ownerSelfBatch.commit());
});



