# Pangu Cloudflare Worker — FCM reminder POC

This is an **undeployed proof of concept** for sending group settlement push notifications without moving Pangu away from Firebase.

## Current architecture

- Firestore remains Pangu's database.
- Firebase Authentication remains the identity provider.
- Firebase Cloud Messaging remains the Android push transport.
- Cloudflare Worker is only a potential trusted HTTP sender.
- The Worker independently verifies the Firebase ID token, reads the stored reminder and group through Firestore REST, recomputes unsettled members from `memberBalancesPaise`, loads their registered FCM tokens, and sends FCM HTTP v1 messages.
- The sender is excluded. Settled members are excluded because recipients are derived from the current outstanding balances, not from caller-supplied recipient IDs.
- Before sending, the Worker creates a Firestore dispatch record at `groups/{groupId}/reminderDispatches/{messageId}` using a create-only precondition. Repeated or concurrent requests for the same message are rejected with HTTP 409.

## Important: not connected or deployed

The Android app does not call this Worker. No Cloudflare account, Worker, secrets, Firebase IAM permissions, or production configuration were changed. Do not deploy until the proof of concept has been reviewed and tested against a separate Firebase test project.

The existing Firebase Functions source also contains `notifyGroupMembers` for the same group-message event. **Do not enable both dispatch paths for the same message**, or members may receive duplicate notifications. Choose one sender before production rollout.

## Required Worker configuration

Set these as Cloudflare Worker variables/secrets only after explicit deployment approval:

- `FIREBASE_PROJECT_ID`: Firebase project ID.
- `FIRESTORE_DATABASE_ID`: Pangu's named Firestore database ID.
- `FIREBASE_SERVICE_ACCOUNT_JSON`: secret containing a service account JSON key with the minimum required Firestore read and FCM send permissions.

Never put the service-account JSON or private key in the Android APK, source control, a public environment variable, or a client request. Prefer short-lived credentials/workload identity where supported; a long-lived service-account key is a sensitive fallback and must be tightly scoped and rotated.

## HTTP contract

`POST /notify-group-message`

Headers:
- `Authorization: Bearer <Firebase ID token>`
- `Content-Type: application/json`

Body:
```json
{
  "groupId": "group-document-id",
  "messageId": "settlement-reminder-message-id"
}
```

The message must already exist at `groups/{groupId}/messages/{messageId}`, be authored by the authenticated user, and have type `TEXT` with a body beginning `SETTLEMENT REMINDER`.

## Test and rollout gaps before production

1. Add request throttling and per-group/user rate limits.
2. Improve dispatch recovery and reporting. The current create-only claim is deliberately at-most-once: if the Worker stops after claiming but before all FCM sends finish, the same message cannot be retried automatically. Add an operator-safe recovery workflow before production.
3. Add pagination for large FCM token collections and cleanup of invalid tokens.
4. Add a robust allowlist for the Worker route and strict request-size limits.
5. Add integration tests against Firebase emulators or a dedicated test project.
6. Confirm FCM Android notification channel behavior and app notification permissions.
7. Decide whether the Worker replaces the existing Cloud Function or remains a fallback. Never run both for one message.
8. Configure Cloudflare secrets and deploy only after explicit approval.

## Delivery semantics

- The dispatch claim is created only after the group, message, active membership, outstanding balances, recipients, and notification tokens have been validated.
- A second request for the same message returns HTTP 409 and does not send again.
- The claim is fail-closed. If a Worker execution fails after the claim is created, the record remains `DISPATCH_STARTED`; this avoids duplicate pushes but may leave a partially delivered reminder. Do not automatically delete these records or retry the same message until a recovery process is implemented.
- The Worker still remains an undeployed proof of concept. This change does not connect Android, configure secrets, or enable any production notification sender.

## Local checks

The pure settlement debt simplifier is covered by Node's built-in test runner:

`npm test`

No deployment command is included in this POC.
