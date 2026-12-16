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

## Cloudflare Workers Free-plan constraints

The current Cloudflare Workers Free plan documents 100,000 incoming requests per day,
10 ms CPU time per invocation, and 50 outgoing subrequests per invocation. Limits are
account-wide where specified and can change; check the official limits page before rollout:
https://developers.cloudflare.com/workers/platform/limits/

This Worker performs one FCM HTTP v1 request per device token and reads token subcollections
per recipient. To keep a cold invocation below the 50-subrequest ceiling, the prototype now
fails closed before dispatch when there are more than 20 unsettled recipients or more than
20 registered device tokens in total. Within those caps, the expected worst-case outbound
request count is 46: up to two authentication requests, two Firestore document reads, 20
recipient token-list reads, one dispatch claim, 20 FCM sends, and one completion update. The
Worker also rejects any token-list response with a `nextPageToken` before creating the dispatch
claim or sending notifications; later Firestore pages are not silently ignored.
These are deliberate safety caps, not a guarantee of delivery for larger groups. Oversized
groups receive no push from this Worker and must continue to use the in-app group message.
The Worker remains **not ready for production** until bounded multi-invocation dispatch,
recovery, and realistic integration tests are implemented.

Firebase public signing keys and the short-lived Google OAuth access token are now cached
in the Worker isolate when Cloudflare reuses it. This is a best-effort optimization only:
isolates can be restarted, and cold invocations still perform authentication work. It does
not increase the Free-plan CPU or subrequest limits. Cloudflare Free also allows only 10 ms
CPU per invocation; cryptographic token verification/signing can be CPU-intensive, so cold
and warm CPU usage must be measured on a deployed test Worker before any rollout. The current
code is not certified to stay within that CPU ceiling.

No paid Cloudflare plan, paid add-on, or usage-based product should be enabled for this project.
Before connecting Android, redesign dispatch into bounded batches that stay within Free-plan
limits, test with realistic group sizes and multiple device tokens, and verify the Worker
CPU/subrequest metrics. If a safe design cannot fit those limits, keep push reminders disabled
rather than incur charges.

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
3. Implement safe continuation/pagination for larger groups and device-token collections, plus cleanup of invalid tokens. The current POC detects additional Firestore token pages and fails closed before sending; current hard caps intentionally skip oversized dispatches rather than risk exceeding the Free subrequest limit.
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
