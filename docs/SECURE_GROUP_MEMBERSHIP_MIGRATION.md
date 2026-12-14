# Secure Group-Member Record Migration

Status: design only; no production data, deployed rules, or release APK changed.

## Goals

- Keep the existing `vasantharaidu/Pangu` repository as the single source of truth for the app, tests, and distribution workflow. Use feature branches; do not create or depend on a second app repository.
- Preserve every existing group ID, member ID, expense, settlement, balance, and audit record.
- Keep the current Spark plan and the existing 50-member limit. No billing-plan changes.
- Make group invitation reusable by multiple people, revocable, and expiry-aware, with rules-enforced access.
- Do not expose group details to an invitee before the invitee has joined.

## Proposed data shape

Keep `groups/{groupId}` as the group/ledger aggregate for backward compatibility. Add a `groups/{groupId}/members/{memberId}` document for each member record. The document ID is the existing `memberId`, not a newly generated ID. Fields: `groupId`, `memberId`, `name`, `phone`, `upiId`, `uid`, `active`, `createdAt`, `updatedAt`.

- Signed-in members use their Firebase UID as the stable member ID where that is already the current convention.
- Existing manually added members keep their current `mem_...` IDs and empty UID until the member explicitly claims/links the record through an authenticated flow. Never match solely on phone or UPI ID.
- Existing embedded `groups/{groupId}.members` data remains during a compatibility period. It is not deleted or rewritten destructively.
- App reads can prefer the subcollection when migration is complete for that group, with a safe legacy fallback. Writes dual-write transactionally during the transition.
- Migration is idempotent: create only missing member documents; never overwrite an existing member document or alter the embedded source record.

## Security model

- Group member records are readable only by active group members.
- Existing member records are immutable to other members. A user may update only their own linked profile fields, with UID/member-ID binding enforced by rules.
- Manual placeholder member creation is a distinct operation; it cannot overwrite an existing member ID.
- Invitation documents are not client-readable/listable. Rules may inspect them internally with `get()`.
- Joining requires a valid, unexpired, non-revoked invitation and an atomic claim + group membership update validated with `getAfter()`.
- A claim cannot be replayed by the same UID to create duplicate membership; a reusable invitation can still be claimed by different UIDs until revoked/expired or the group reaches 50 members.
- Existing group access, ledger, audit-log, and profile-isolation rules remain default-deny.

## Rollout sequence

1. Add emulator tests for member-document access, legacy-record preservation, migration idempotency, and roster tampering.
2. Add member subcollection rules and migration/dual-write code on this feature branch only.
3. Run Firestore emulator tests and Android unit/lint/build CI.
4. Add invitation claim rules and tests only after the member-record model is proven.
5. Add app UI, reusable share link, QR, and app-share action.
6. Review the full diff and CI before proposing any production deployment. No production Firestore rules deployment or APK release is implicit in this work.

## Explicit safety boundaries

No Firebase Blaze upgrade, paid hosting, Cloud Functions, production rules deployment, production data migration, or release publication without the user's explicit approval.