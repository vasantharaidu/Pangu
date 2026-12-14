# Group member document migration — implementation plan

## Status
Planning only. This document does not change Firestore data, deployed rules, or the Android app.

## Why this migration is needed
The current `groups/{groupId}` document stores the complete `members` map, `memberUids`, and group balances together. Roster edits therefore rewrite a shared document containing other members' details. Invitation joins need stronger, independently enforceable checks for each member record.

## Compatibility constraints
- Preserve all existing group IDs and member IDs.
- Preserve historical expenses, settlements, audit logs, cycle data, and balances.
- Keep the current 50-member maximum.
- Keep existing signed-in sessions and Google authentication unchanged.
- Do not deploy rules or write to the production Firebase project as part of branch work.
- Do not add Cloud Functions, paid services, or billing changes.
- Do not match an account to a manually entered member using phone number or UPI ID alone.

## Target document shape
- Existing `groups/{groupId}` remains the group and accounting aggregate.
- New `groups/{groupId}/members/{memberId}` documents hold one member record each.
- The document ID is the existing `memberId`; registered members retain their Firebase UID-based ID.
- A member document contains `memberId`, `name`, `phone`, `upiId`, `uid`, `active`, and migration metadata where needed.
- `memberUids` remains on the group document for existing group-list queries and access checks.
- `memberBalancesPaise` and `openingBalancesByCycle` remain on the group document in this phase. They are accounting data keyed by stable member ID and are not migrated with profile records.
- The embedded `members` map remains during the compatibility period. It is not removed until every reader/writer and every existing group is verified against the subcollection.

## Staged rollout
1. **Schema and rules tests:** add emulator fixtures for legacy groups and member documents. Prove active members can read member documents, outsiders cannot, and writes cannot overwrite a different member's identity or UID. Keep current rules behavior unchanged until the tests establish the intended contracts.
2. **Backfill utility:** implement an idempotent, dry-run-first migration that copies each embedded member to a subcollection document using the same member ID. It must never overwrite an existing member document blindly. Conflicts are reported for review. No automatic phone/UPI matching.
3. **Dual-read compatibility:** add repository support to read member documents and fall back to the embedded map for groups not yet migrated. Verify sorting, display names, IDs, and balance calculations remain identical.
4. **Controlled dual-write:** after tests, write roster changes atomically to the group and the corresponding member documents. Existing group data remains readable by the current app version.
5. **Invitation claim flow:** only after member-document access and roster invariants are enforced, add reusable invitation claims. A claim must not grant group access unless token validity, expiry/revocation, capacity, and duplicate-membership checks pass atomically.
6. **Retirement:** remove embedded-map dependence only in a later, separately tested migration after all groups and clients are compatible.

## Required invariants
- A group has 1–50 active member UIDs and at most 50 member records.
- A member document ID equals its `memberId` field.
- A registered member's `uid` and member ID remain stable.
- A user cannot create a second membership for the same UID in one group.
- A join cannot replace or modify any existing member document.
- An inactive member cannot read or mutate group data.
- A non-member cannot read the group or member subcollection before joining.
- Invitation tokens are not queryable/listable by invitees; invalid, expired, revoked, or group-mismatched tokens fail closed.
- A successful join is atomic with the membership record and group access roster update.
- Every accounting operation continues to use the same stable member IDs and unchanged balance maps.

## Validation before any production rollout
- Existing Firestore emulator suite remains green.
- New tests cover legacy-only groups, partially migrated groups, already-migrated groups, idempotent backfill, conflicts, duplicate UIDs, tampered member IDs, outsider access, and the 50-member boundary.
- Android unit tests and lint/build pass.
- No production rules deployment or live-data migration occurs without an explicit user-visible approval step.
