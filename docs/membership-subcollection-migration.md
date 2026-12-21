# Pangu Membership Subcollection Migration

Status: in-progress compatibility implementation; no production schema or data changes.

## Implementation progress (2026-12-21)

- Added the explicit `membershipSchemaVersion` marker (`1` = embedded,
  `2` = subcollection) and a repository `GroupMembershipSnapshot` resolver.
- Group Details and its ViewModel now consume the resolved roster. Ledger
  balances remain sourced from the existing group document; member IDs are
  preserved and historical embedded IDs are included in cycle calculations.
- Home balance summaries and the local overdue-reminder worker now consume
  resolved membership snapshots. The reminder worker remains device-local;
  this does not send remote notifications.
- These are dual-read compatibility changes only. No Android membership
  create/edit/remove/rejoin path writes the subcollection yet, and no group
  has been marked migrated.
- Firestore emulator tests compile after removing an orphaned invite-rule
  fragment. The current suite still has one known failure:
  the legacy permanent-link join updates the large group document and exceeds
  Firestore's 1,000-expression evaluation limit. The remaining 17 tests pass
  in the observed run. Do not weaken the rule or mark this rollout ready;
  finish the coordinated subcollection join path and its security tests.
- Android compilation has not yet been confirmed by a completed CI run.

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


## Android dependency classification (repository and UI review)

### Discovery and group access
- `PanguRepository.observeGroups()` and `getGroupsOnce()` discover groups
  using group-document `memberUids` and `memberEmails` array indexes.
  A membership subcollection alone will not make a group discoverable through
  these existing queries.
- `observeGroup()` reads the group document and emits a `PanguGroup`.
  The current model has no migration/schema marker and no resolved roster
  abstraction.
- `PanguGroup.parsedMembers()` and `parsedMemberBalances()` read only the
  embedded maps.

### Ledger and reporting
- `PanguMainViewModel` passes `group.members.keys` into cycle summaries and
  carry-forward calculations. It compares cached `memberBalancesPaise` with
  ledger-derived closing balances.
- `GroupDetailScreen` derives active members, member lookup maps, report
  recipients, and report member names from `parsedMembers()`.
- `HomeAndGroupsTabs` resolves the signed-in member ID and balance and shows
  active member counts from the embedded roster.
- Expense, settlement, adjustment, rollover, and report code uses stable
  Member IDs. The migration must preserve those IDs and cannot substitute
  Firebase UIDs for ledger member IDs.

### Membership mutations
- `claimInvitedGroup()` links a matching manual roster record or appends a
  new record and updates several embedded indexes in the group document.
- `backfillAndLinkVerifiedMember()` links verified accounts to existing
  manual members and rebuilds the embedded identity indexes.
- `addGroupMember()`, `updateGroupMember()`, `removeGroupMember()`,
  and voluntary exit/archive logic all transact against the embedded map.
- Removal computes balances from expense, settlement, and adjustment ledgers
  and rejects pending settlement confirmations. This ledger guard must remain
  authoritative after migration; a cached member-document balance is not a
  replacement for it.

### Reminder delivery
- `OverdueReminderWorker` resolves the current user's Member ID, member
  display names, and debt recipients from the embedded roster and cached
  balance map. It must be updated together with any migrated group detail
  and balance provider. Reminder recipient selection must not silently omit
  members or notify a different identity.

### Safe dual-read design proposal (not implemented)
1. Add an explicit group schema marker, for example
   `membershipSchemaVersion: 2`, only after that group's membership documents
   have been verified. Absence of the marker means legacy embedded roster.
2. Introduce a repository-level resolved-membership snapshot that returns
   members keyed by the existing stable Member ID. For legacy groups it reads
   the embedded map; for migrated groups it reads the members subcollection.
   UI and ledger code should consume this snapshot instead of independently
   calling `parsedMembers()`.
3. Keep balances and all financial ledgers unchanged in the first migration
   phase. Membership documents are the source of roster identity/status;
   expense/settlement/adjustment ledgers remain the source of financial truth.
   Do not move balance maps until a separately tested ledger design exists.
4. Preserve group discovery with a deliberate strategy: either maintain a
   minimal group-level UID/email discovery index as part of a secure atomic
   membership operation, or add a collection-group membership query with
   matching rules and indexes. Do not assume a subcollection create makes the
   group appear in the current `memberUids` query.
5. Update all consumers in one compatibility release before enabling writes
   to migrated groups: Home/Groups, Group Detail, reports, member management,
   cycle summary member IDs, reminders, and any notification workers.
6. Make migration idempotent and verify each member document against the
   embedded roster before setting the schema marker. Keep the embedded roster
   as a rollback/read-compatibility copy during the transition.
7. Only then replace public join with own-document creation/reactivation and
   add rules for safe removal/exit. Keep pending settlement and ledger-derived
   zero-balance checks in place.

### Recommended implementation order
- First add model/schema-marker and repository-level resolved-membership
  types without changing behavior.
- Add emulator tests for legacy fallback, migrated reads, duplicate IDs,
  cross-group isolation, and incomplete migration behavior.
- Add Android unit tests for stable Member ID preservation and cycle/report
  parity across both roster representations.
- Refactor read consumers to the repository abstraction while all groups
  remain legacy.
- Implement a dry-run-only migration validator, then an explicitly gated
  backfill after separate approval.
- Implement migrated membership mutations and permanent-link join only after
  all read consumers and CI are green.

No Android source, production rules, data, APK, version, or release was
changed as part of this dependency review.

## Follow-up validation update (2026-12-21)

- Android CI was previously restricted to pushes on `main`, pull requests
  targeting `main`, and manual dispatch. The workflow now also runs on
  pushes to `feature/**` branches so Kotlin/unit/lint/debug-APK validation
  is available before merging this migration branch.
- The first feature-branch Android CI run was queued for commit
  `78ae3eb4512deaa60468c29ab447200828cf4207` (run
  `50746163352`) at the time of this update. Its result is not yet known.
- The latest Firestore emulator run on the preceding migration commit
  completed with 17/18 tests passing. The one failing case is the public
  permanent-link join, which exhausts the 1,000-expression rules evaluation
  budget at the legacy group update rule. This confirms the blocker described
  above; it is not a reason to weaken validation.
- No migrated group is enabled, no membership write has moved to the
  subcollection, and no production rules/data/deployment or app version has
  changed. Version 1.0.25 remains unchanged.


## Follow-up call-path and CI verification (2026-12-21, latest review)

### Actual invite call path

The Android UI has two distinct paths:

- Secure links containing `groupId` and `inviteToken` are handled in
  `PanguAppRoot.kt` and call
  `PanguMainViewModel.claimSecureGroupInvite()`, which invokes the Firebase
  callable `claimGroupInvite` in `asia-south1`.
- Legacy group-only links call `claimInvitedGroup(groupId)`, which performs
  the legacy client-side roster update.

The group detail invite action calls
`createSecureGroupInvite(groupId)`, which invokes the
`createGroupInvite` callable and creates a SHA-256-hashed invitation document.

### Confirmed secure-function blocker

Inspection of the complete `functions/index.js` implementation confirms
that `claimGroupInvite` still reads `groups/{groupId}.members`, constructs
a replacement embedded roster, and updates the parent group document fields
`members`, `memberUids`, `activeMemberIds`, `memberEmails`,
`memberIdentityByEmail`, and `memberBalancesPaise`.

Therefore, the secure-token UI path is **not yet migrated** and does not avoid
the large parent-document rules evaluation. The callable also currently
reactivates an email-matched removed member by changing the embedded roster;
that behavior must be reimplemented against the same stable
`groups/{groupId}/members/{memberId}` record with verified identity checks.

Do not treat the secure-token flow as the migration solution until the
callable or a free client-side transaction writes the membership subcollection
and the group-discovery/read model is updated coherently.

### Current CI status

- Android workflow run `50797908439` completed successfully: unit tests,
  lint, debug APK build, signing fingerprint reporting, and artifact upload
  all passed.
- Firestore rules workflow still has the known public permanent-link join
  expression-budget failure. The Android build passing does not validate the
  invite security path.
- Cloudflare Pages preview failure remains separate from Android compilation
  and does not indicate a production deployment.
- No production rules/functions deployment, data backfill, PR merge, release,
  or version bump was performed. Version 1.0.25 / code 25 remains unchanged.

### Required next implementation boundary

Before changing the callable or Android join path, complete a single reviewed
design for all of the following: membership subcollection writes; normalized
per-group email uniqueness; same-Member-ID reactivation; membership-based
group discovery; roster reads for every Android and notification consumer;
and ledger-derived balance/pending-settlement guards for removal and exit.
A partial change that only moves the callable write would make new members
invisible to existing group queries or break ledger/report consumers.


## Atomic identity and group-discovery design (review proposal)

The call-path review confirms that the current callable is not a safe migration endpoint: it updates the parent group roster and its large indexes. The replacement must avoid all roster/index writes to `groups/{groupId}`.

### Canonical documents

1. `groups/{groupId}/members/{memberId}` — canonical member identity and active status. The document ID remains the existing stable `mem_...` ID.
2. `groups/{groupId}/memberEmailIndex/{normalizedEmail}` — one identity reservation per normalized email per group. Fields: `groupId`, `normalizedEmail`, `memberId`, `uid`, `active`, `createdAt`, `updatedAt`. Email is normalized with trim + lowercase before use. Email addresses contain no slash, so the normalized email can be a Firestore document ID; validate length and format in rules.
3. `users/{uid}/groups/{groupId}` — signed-in user's group-discovery pointer. Fields: `groupId`, `memberId`, `active`, `updatedAt`. The app queries only the authenticated user's subcollection, then loads the referenced group documents.

The email index is per-group, not global: the same verified email may join multiple groups. The user-group pointer is per UID and group. Do not put the full roster, balances, or email map back into either index.

### New join: one atomic client batch

After refreshing Firebase Auth and requiring `email_verified == true`, the client validates the invitation token and prepares three writes in one Firestore batch:
- create the member document with the caller's UID and verified email;
- create the email-index document (create-only, never overwrite an existing identity);
- create the user-group discovery pointer.

Firestore rules must validate the three documents together with `getAfter/existsAfter`: the member create must prove that the matching email-index and user-group pointer exist after the batch; each index create must prove that its matching member exists after the batch. The member rule also verifies the active, unexpired invitation document and that the invite belongs to this group. This makes a duplicate email race fail at the create-only email-index path rather than silently creating a second member. The group parent document is read for archive/metadata checks but is not updated.

The current secure invite token is stored by SHA-256 hash. The Android client must hash the raw token before addressing the invitation document; never store the raw token in Firestore. Do not trust a caller-supplied email or UID.

### Reopen, rejoin, and changed email

- Existing active email index + same UID + same Member ID: idempotently open the existing group; do not create another membership.
- Existing active email index + different UID: reject and require the explicit account-merge process; never take over the member by name or phone.
- Inactive email index + same UID: atomically set the existing member, email index, and user-group pointer active again. Keep the original Member ID and all ledger references.
- Inactive email index + different UID: reject; do not transfer identity automatically.
- A verified account using a genuinely different email creates a new member identity and new Member ID. Do not overwrite the old member email or rewrite historical ledger references. Any merge remains an explicit, separately confirmed operation.

### Removal and exit

Removal/exit is a coordinated transaction or batch that marks the member, email index, and user-group pointer inactive. Before committing, retain the existing authoritative checks: no `PENDING_CONFIRMATION` settlement involving the member and ledger-derived closing balance exactly zero. A pending payment is not settled. Do not delete any of the three records or financial history. The rules must prevent a member from changing another member's status; if peer removal remains available to all active members, authorize it using group membership plus the existing ledger/pending-settlement guard, not a new admin role.

### Group and roster reads

For schema-v2 groups, `observeGroups(uid)` must discover groups from `users/{uid}/groups`, then load each referenced group. Group read authorization must recognize the caller's active user-group pointer for migrated groups while retaining the embedded-member checks for schema-v1 groups. Member roster reads are allowed to active group members; self-service edits remain limited to the caller's own profile fields. Home, Group Detail, reports, reminders, and notification recipient selection must use the resolved roster. Financial balances and all expense/settlement/adjustment ledgers remain unchanged in this first phase.

### Rollout constraints and required tests

- Keep schema-v1 behavior unchanged. Do not set `membershipSchemaVersion = 2` until a dry-run backfill verifies every legacy Member ID, normalized email uniqueness, UID, active flag, and ledger reference.
- Keep the old embedded fields as a rollback copy during the compatibility window, but never dual-write them from the new join path.
- Add emulator tests for atomic three-document creation, duplicate-email races, same-UID idempotent join, same-UID reactivation, different-UID takeover rejection, changed-email new identity, missing/expired/wrong-group invite, forged discovery pointer, cross-group reads, and removal/exit blocked by pending settlement or nonzero ledger balance.
- Add Android tests for group discovery, member-ID stability, and report/balance parity for legacy and migrated groups.
- The existing `claimGroupInvite` callable must not be considered migrated until its roster write is removed or the app no longer calls it. Prefer the free client batch for ordinary membership creation; do not introduce a new paid function dependency.
- This is a design proposal only. No Android join path, production data, rules deployment, function deployment, PR merge, release, or version change is authorized by this document.


## Verified Android invite call-path audit (2026-12-21)

The Android call-site inspection identifies an additional blocker that must be addressed before implementation:

- The group detail UI calls `viewModel.createSecureGroupInvite(groupId)`.
- In the current repository implementation, `createSecureGroupInvite()` only returns a URL containing `groupId`; it does not call the existing `createGroupInvite` callable and does not include an `inviteToken`.
- Therefore, the shared link normally enters the legacy group-only deep-link path in `PanguAppRoot.kt`, which calls `claimInvitedGroup(groupId)` and updates the parent group document.
- The token-based deep-link path calls `claimSecureGroupInvite()`, which invokes the `claimGroupInvite` callable. That callable also currently reads and rewrites the embedded `group.members` roster and related parent indexes. It is not a subcollection join implementation.
- The backend already has a separate `createGroupInvite` callable that generates a random token, stores only its SHA-256 hash under `groups/{groupId}/invitations/{hash}`, and returns a link containing the raw token. However, the current Android share-link method does not invoke it.

### Required safe cutover sequence

1. Implement the new callable-free membership transaction/batch and rules for member + email-index + user-group pointer, with tested create-only uniqueness and reactivation semantics.
2. Add migration-aware group discovery and roster reads before enabling schema version 2.
3. Replace the legacy direct group-only join call and the old `claimGroupInvite` parent-roster writer with the new subcollection join operation. Keep old links supported only for schema-v1 groups, or show a clear migration-required message; never let a migrated group's join fall back to the large parent update.
4. Change invite creation to actually call the existing `createGroupInvite` endpoint and share the returned token-bearing link. This endpoint is already deployed code only if separately deployed; this repository edit alone does not deploy it.
5. Run emulator tests and Android CI for both legacy and migrated groups. Do not mark schema version 2 until a complete verified backfill and all consumers are ready.

### Current verification snapshot

- PR #65 remains draft/open and unmerged at `eff4cedd0069d3d6140b7634dd5f59f8a8377624`.
- Latest Firestore Rules Tests run `50799054701` failed: the same legacy permanent-link update at `firestore.rules:371` exceeded the 1,000-expression evaluation limit. The other observed tests passed.
- No completed Android CI run was found for this commit.
- Cloudflare Pages preview reported a build failure. This is a preview build and does not establish a production deployment.
- No production data, rules, functions, app release, or version were changed.

This audit is evidence for implementation planning; it is not a claim that the invite flow has been fixed.


## Candidate rules review (2026-12-21)

A later candidate `firestore.rules` was reviewed against the migration design. It is not yet accepted as the branch implementation and must not be deployed. The review found these blockers:

1. **No migrated-group authorization path:** group `get/list` and `isGroupMemberData()` still authorize through the legacy parent `memberUids` / `memberEmails` fields. The candidate does not consult `users/{uid}/groups/{groupId}` or the active membership subcollection. A new member can therefore create membership documents but cannot reliably discover or access the migrated group and its ledgers.
2. **No peer removal or self-exit lifecycle:** `/members/{memberId}` update is restricted to the member's own UID and makes `active` immutable. It cannot implement the agreed any-active-member removal rule or a member's own exit. It also does not atomically mark the email index and user-group pointer inactive after checking pending settlements and ledger-derived zero balance.
3. **Reactivation is impossible:** `/member_emails/{emailKey}` is create-only and permanently locked, while member documents cannot be recreated at the same path. The design requires same-UID reactivation of the original stable Member ID and must reject a different UID taking over the identity. This needs explicit active/inactive state transitions and rule-enforced ownership, not deletion/recreation.
4. **Stale legacy email access remains:** `hasVerifiedGroupEmail()` authorizes against the parent `memberEmails` array without proving that the corresponding member is active. Retained email addresses for removed members must not grant access.
5. **Invite token representation must match the backend:** the existing `createGroupInvite` callable stores a SHA-256 hash as the invitation document ID and returns the raw token in the link. The client must hash the raw token before looking up the invitation path; the membership write must prove that the stored hash corresponds to the presented token. A direct raw-token path lookup will fail. Tests must cover this exact transformation and wrong-group/expired tokens.
6. **Atomic write set is incomplete:** the candidate creates the member and `member_emails` documents but does not create the required `users/{uid}/groups/{groupId}` pointer in the same batch. Rules must validate all three records with `getAfter/existsAfter`, including exact cross-document identity consistency.
7. **Legacy expression-limit failure is not resolved by these rules alone:** the old permanent-link Android path still updates the oversized parent group roster. It must be restricted to schema-v1 groups only, while schema-v2 groups use the new membership batch. The Android invite creation and deep-link call sites must be switched together before a migrated-group join is enabled.

### Required tests before accepting candidate rules

- Schema-v1 existing-member reads and writes remain unchanged.
- Schema-v2 member can discover group and read roster/expenses/settlements through an active user-group pointer.
- Forged, inactive, or cross-group discovery pointers do not grant access.
- Raw invite token is hashed to the stored invitation ID; missing, expired, revoked, and wrong-group invitations fail.
- Member + email index + user-group pointer are created atomically; partial writes fail.
- Duplicate normalized email attempts race safely; only one identity wins.
- Same UID can rejoin by reactivating the original Member ID; a different UID cannot take over the email.
- Any active member can remove another member only after pending settlements are absent and ledger-derived closing balance is zero; self-exit has the same financial guards.
- Removed users lose group access even when legacy email arrays retain historical addresses.
- The existing 18-test emulator suite, including the 1,000-expression regression case, passes.

This review is documentation only. No candidate rules, Android join path, production data, Firebase deployment, PR merge, app release, or version change was made.


## Latest branch recheck (2026-12-21, commit f66b94e)

The current Android repository implementation was re-read at the invite call sites:

- `createSecureGroupInvite(groupId)` currently returns only a URL containing `groupId`; it does not call `createGroupInvite` and does not mint or include a raw invite token.
- `claimSecureGroupInvite(...)` calls the `claimGroupInvite` callable in `asia-south1`.
- `claimInvitedGroup(groupId)` remains a separate legacy path. It attempts to read and update the embedded parent group roster, and after the manual-member lookup it falls through to the legacy join operation.
- The backend has a separate `createGroupInvite` callable and a `claimGroupInvite` callable. The claim callable currently updates the embedded parent roster and identity indexes; it is not a membership-subcollection transaction.
- Consequently, switching only the Firestore rules would break the existing Android invite flow. Switching only invite creation to tokenized links would still route claims through a callable that writes the legacy parent document.

The branch currently contains no complete client-side atomic write of all three required records (membership document, per-group email index, and `users/{uid}/groups/{groupId}` discovery pointer). Do not enable schema-v2 groups until that transaction, its security rules, and Android group discovery are implemented and tested together.

### Latest CI observation

For head commit `f66b94e9bec9f32bae09a2fa8b8ac3606189a991`, workflow run `50801081148` was still in progress when checked. Dependency installation had completed and the Firestore emulator test step was running. No pass/fail result is claimed here.

This recheck is documentation only. No Android source, Firestore rules, Firebase data, deployment, merge, APK, or app version was changed.

## Consumer migration checkpoint — 2026-12-21

The schema-aware roster snapshot is now consumed by the home group summary cards for member counts and per-user balance lookup. The group-cycle email report now resolves member names from the same roster supplied by `GroupDetailState.members`. Both retain the legacy embedded-roster fallback only where the home overview has not yet received a snapshot. The overdue reminder worker and group detail screen already consume the resolved snapshot/member list.

This is a read-side consistency improvement only. It does not activate schema version 2, create invitation tokens, write membership subcollection documents, migrate existing group data, or change Firestore authorization. The existing invite-join implementation still writes the embedded parent roster and the rules test suite remains the release gate.


### CI verification — 2026-12-21 (latest)

- Android CI for commit `423bc945f7b820d3a0238ee87f98bb39bfbd9099` completed successfully (run 50810323864).
- Firestore Rules Tests for the same PR head completed with 17 passing and 1 failing (run 50810336462).
- The remaining failing case is `Anyone with a permanent group link can join without reading private group data`. The emulator reports the 1,000-expression evaluation ceiling in the legacy parent-group update path at the public-join authorization branch (current rules line 371).
- This confirms the Groups tab membership-snapshot call-site fix compiles. It does not validate or authorize the legacy invite flow, and it does not authorize deployment.
- Do not weaken the existing-member preservation checks or remove the failing regression test merely to obtain a green run. The invite write path must be migrated to the member subcollection and atomically validated before schema-v2 activation.


## Follow-up audit — 2026-12-21 (after expression-reuse patch)

- Commit `5d2e91845b2b24b41256d4accb9d965cc24edf18` hoisted the parent/map diff results into local rule variables in `isPublicGroupJoin()`. This did not resolve the Firestore expression budget: the new Firestore Rules run `50854641867` still fails test 6 of 18 with the 1,000-expression limit, now reported at rule line 375. Tests 1–5 and 7–18 pass (17/18 total).
- Do not keep applying cosmetic caching changes to the legacy parent-document join. The nested map diff and whole-group roster validation remain the wrong authorization boundary for public joins. The long-term correction remains moving the join operation entirely to bounded subcollection documents and removing the legacy parent-group update from the join path.
- Fresh Android call-path audit confirms the current invite UI calls `createSecureGroupInvite()`, but that method only returns a groupId-only `/join?groupId=` URL. It does not create an invitation document and does not include an invite token. The separate `createGroupInvite` callable does create a hashed invitation document and returns a token-bearing URL, but the current Android share method does not call it.
- The legacy deep-link branch in `PanguAppRoot.kt` calls `claimInvitedGroup(groupId)`, which attempts to link a manual member by updating the embedded parent roster and otherwise attempts the expensive public parent-document join. The token-bearing branch calls `claimSecureGroupInvite()`, which invokes `claimGroupInvite`; the callable still reads and rewrites the embedded `group.members` map and parent indexes. Thus neither Android join path is yet migrated to canonical `groups/{groupId}/members/{memberId}`, `memberEmailIndex`, and `users/{uid}/groups/{groupId}` documents.
- No safe partial code switch was made in this checkpoint: changing only invite creation would route users to a token flow whose callable still uses the legacy roster model; changing only claim logic would leave link creation and schema-v2 discovery incomplete. Keep PR #65 draft and do not deploy or install as a verified fix.
- Next implementation unit must be cohesive: token-bearing invite creation; atomic membership + normalized-email index + user-group pointer writes; same-UID idempotent/reactivation semantics; schema-aware parent-group access and discovery; status-only removal/exit with pending-settlement and ledger checks; Android legacy-link handling; and migration-safe tests. Preserve schema-v1 behavior until backfill and emulator coverage pass.
