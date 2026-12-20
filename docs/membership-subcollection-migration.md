# Pangu Membership Subcollection Migration

Status: implementation plan; no production schema or data changes.

## Goal

Move group roster records out of `groups/{groupId}` into
`groups/{groupId}/members/{memberId}` so joining a group does not rewrite a
large group document or evaluate a large roster validation expression.

## Compatibility contract

- Existing groups continue to use the embedded `members` map while migration
  is in progress.
- The embedded roster remains the source of truth until a group has been
  explicitly migrated and verified. Do not mix partial roster reads and writes.
- Financial records remain in their existing subcollections:
  `expenses`, `settlements`, `adjustments`, and `audit_logs`.
- Expense payer IDs, split keys, settlement endpoints, adjustment member
  deltas, and audit references remain stable Member IDs. Migration must not
  rewrite these references.
- A removed member document is retained with `active=false`; rejoining by
  the same verified email reactivates the same Member ID.
- Email identity is normalized for matching. Firebase UID is the authenticated
  account identity. A changed email must not silently overwrite an old identity.
- No admin role is introduced. Active members retain equal management rights.
- Removal/exit requires a zero ledger-derived balance and no settlement with
  `PENDING_CONFIRMATION` involving that member.

## Target document shape

`groups/{groupId}` retains group metadata, cycle state, and accounting
summaries. During transition it also retains the legacy embedded roster and
indexes for old clients.

`groups/{groupId}/members/{memberId}` stores:
- `memberId`, `name`, `email`, `phone`, `upiId`, `uid`
- `active`, `createdAt`, `updatedAt`
- optional removal metadata (`removedAt`, `removedBy`, `removalReason`)
- migration metadata (`schemaVersion`, `migratedAt`) where appropriate

The document ID is the stable Member ID, not the display name or email.

## Phased rollout

### Phase 0 — inventory and tests
- Inventory every reader and writer of `PanguGroup.members`,
  `memberUids`, `activeMemberIds`, `memberEmails`,
  `memberIdentityByEmail`, and `memberBalancesPaise`.
- Add emulator tests for membership-document access and denied cross-user
  writes before changing the Android call path.
- Keep the current permanent-link join behavior disabled as a rollout target
  until the new rules and app integration pass.

### Phase 1 — dual-read compatibility
- Add a membership repository that reads the subcollection when a group is
  marked migrated, otherwise reads the embedded roster.
- Do not write both representations independently. Use one transaction or
  a trusted migration operation with an explicit version marker.
- Preserve legacy clients by leaving embedded fields intact during the
  compatibility window.

### Phase 2 — backfill
- Backfill each embedded member to the matching subcollection document using
  the exact existing Member ID.
- Verify count, IDs, normalized email uniqueness, active status, UID mapping,
  and zero/nonzero balance references before marking a group migrated.
- Make the backfill idempotent. Never delete legacy fields during backfill.
- Do not run a production backfill without a reviewed dry-run report and
  explicit approval.

### Phase 3 — membership operations
- Join: create only the caller's membership document after verified-email
  checks; reject an existing active identity and reactivate a removed record
  only when the same verified identity is proven.
- Rejoin: resolve to the existing Member ID; do not create a duplicate.
- Edit/remove/exit: preserve the current ledger-derived balance and pending
  settlement guards, then update the member document and required group
  summary/indexes atomically.
- Member listing and group discovery must be updated together; a successful
  member write that is not discoverable by the signed-in user is not complete.

### Phase 4 — validation and retirement
- Test legacy and migrated groups, new joins, repeated joins, removed-member
  reactivation, duplicate email rejection, member edits/removal, pending
  settlement blocks, reports, exports, reminders, and all ledger operations.
- Compare report totals and ledger-derived balances before and after migration.
- Retire embedded-roster writes only after old-client compatibility and
  migration coverage are proven.

## Security requirements

- A user can create or update only their own membership identity.
- Verified email must come from Firebase Authentication claims, not a
  caller-supplied email field.
- A public invite link is a locator, not authorization by itself.
- Group access must be checked for every membership and ledger operation.
- A member cannot add another UID to their own membership document.
- No client may alter another member's identity, status, or balance through
  the join path.
- Avoid a broad wildcard allow rule; tests must prove cross-group and
  cross-member isolation.

## Cost and release constraints

- Prefer Firestore client transactions and security rules; do not introduce
  a paid Cloud Functions dependency for ordinary joining.
- No schema backfill, rules deployment, PR merge, app release, version bump,
  or production-data mutation is authorized by this plan.
- Keep app version 1.0.25 / version code 25 unchanged until explicit approval.

## Exit criteria

The migration is ready for review only when the Firestore emulator suite and
Android CI pass, existing group/report behavior is preserved, and the new
invite path passes verified-email, duplicate, rejoin, and authorization tests.


## CI findings and Android read-path inventory

### Permanent-link join blocker

The emulator test `Anyone with a permanent group link can join without reading private group data`
still fails because Firestore Rules evaluation reaches the 1,000-expression limit
at the group update rule (currently reported at line 371). The failure is not an
ordinary field-validation denial: the emulator reports an expression-budget
exhaustion while evaluating `isPublicGroupJoin()`.

The public join currently updates the embedded group document and validates
multiple large roster/index maps and arrays in one rules evaluation. Merely
shortening the expression or removing a check is not an acceptable fix because
it could permit an invitee to overwrite existing identities or balances.

The safe architectural resolution is to make a migrated group's join create
the caller's own `groups/{groupId}/members/{memberId}` document, without
rewriting the group roster document. That requires a coordinated app and rules
change, including an explicit migration marker and compatibility behavior.
Do not switch the Android join path to subcollection-only until all member
listing, identity resolution, balance/report, and ledger paths are proven
compatible.

### Android consumers identified for dual-read review

Repository search found member/balance consumers in:
- `PanguModels.kt` — `parsedMembers()` and `parsedMemberBalances()`.
- `PanguRepository.kt` — group creation, invite joining, member edits and
  roster/index updates.
- `HomeAndGroupsTabs.kt` — group/member presentation.
- `GroupDetailScreen.kt` — group detail and member presentation.
- `PanguMainViewModel.kt` — member/balance aggregation.
- `OverdueReminderWorker.kt` — member and balance use for reminders.
- `functions/index.js`, `cloudflare-worker/worker.js`, and
  `supabase/functions/notify-group-message/index.ts` — server/worker
  consumers of embedded group membership and balance data.

This is an inventory for the next review, not proof that these consumers are
already compatible with subcollection membership. Each consumer must be
classified as roster read, identity lookup, balance source, or notification
recipient source before dual-read implementation.

### Current validation

- Membership subcollection security test: passing after correcting the test
  to allow active group members to read roster documents.
- Permanent-link join emulator test: still failing at the expression budget.
- No production rules deployment, data backfill, PR merge, or APK release
  has been performed.
