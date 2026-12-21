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

The Android client now contains configurable calls for the invitation endpoints and the existing reminder endpoint, but the Worker URL defaults to blank. No Cloudflare account, Worker, secrets, Firebase IAM permissions, or production configuration have been changed. Do not connect the Android client until a separate test project and deployed Worker have passed the integration checks.

The existing Firebase Functions source also contains `notifyGroupMembers` for the same group-message event. **Do not enable both dispatch paths for the same message**, or members may receive duplicate notifications. Choose one sender before production rollout.

## Required Worker configuration

Set these as Cloudflare Worker variables/secrets only after explicit deployment approval:

- `FIREBASE_PROJECT_ID`: Firebase project ID.
- `FIREBASE_WEB_API_KEY`: a Firebase Web API key (public client configuration; not a private service-account secret). It must allow the Identity Toolkit API and must not be restricted to Android app-origin traffic, because the Worker calls the Auth REST endpoint server-to-server. If the key in `google-services.json` is Android-restricted, create a separate API key restricted to the Identity Toolkit API only.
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
2. Improve dispatch recovery and reporting. If an exception interrupts sending after the create-only claim, the Worker now attempts to mark the record `NEEDS_REVIEW` with a bounded error reason. It never retries automatically because FCM may already have accepted some sends before the interruption. If Firestore is also unavailable, the record can remain `DISPATCH_STARTED`; both states must be reviewed manually. A true per-device resumable workflow is still required before production.
3. Implement safe continuation/pagination for larger groups and device-token collections, plus cleanup of invalid tokens. The current POC detects additional Firestore token pages and fails closed before sending; current hard caps intentionally skip oversized dispatches rather than risk exceeding the Free subrequest limit.
4. Add a robust allowlist for the Worker route and strict request-size limits.
5. Add integration tests against Firebase emulators or a dedicated test project.
6. Confirm FCM Android notification channel behavior and app notification permissions.
7. Decide whether the Worker replaces the existing Cloud Function or remains a fallback. Never run both for one message.
8. Configure Cloudflare secrets and deploy only after explicit approval.

## Delivery semantics

- The dispatch claim is created only after the group, message, active membership, outstanding balances, recipients, and notification tokens have been validated.
- A second request for the same message returns HTTP 409 and does not send again.
- The claim is fail-closed. If sending or completion throws after the claim is created, the Worker attempts to set status `NEEDS_REVIEW` and store a short recovery reason. This does not mean no notifications were sent: FCM may have accepted some requests before the interruption. If Firestore is unavailable, the record may remain `DISPATCH_STARTED`. Neither state is automatically retried; an operator must inspect delivery evidence before deciding what to do.
- The Worker still remains an undeployed proof of concept. This change does not connect Android, configure secrets, or enable any production notification sender.

## Local checks

The pure settlement debt simplifier is covered by Node's built-in test runner:

`npm test`

No deployment command is included in this POC.


## Secure group invitation API

The same Worker now exposes two additional HTTPS endpoints:

### Create an invitation

`POST /create-group-invite`

Headers:
- `Authorization: Bearer <Firebase ID token>`
- `Content-Type: application/json`

Body:
```json
{ "groupId": "group-document-id" }
```

The Worker validates the Firebase ID token through Firebase Identity Toolkit, checks that the caller is an active member of the group, creates a 32-byte random invitation token, stores only its SHA-256 hash at `groups/{groupId}/invitations/{tokenHash}`, and returns a seven-day link hosted at `https://pangu-72k.pages.dev/join`.

### Claim an invitation

`POST /claim-group-invite`

Headers:
- `Authorization: Bearer <Firebase ID token>`
- `Content-Type: application/json`

Body:
```json
{
  "groupId": "group-document-id",
  "inviteToken": "raw-token-from-the-invite-link",
  "name": "Member name",
  "phone": "Verified mobile number"
}
```

The Worker validates the Firebase ID token through Firebase Identity Toolkit and requires a verified Firebase email. Existing manual member records are linked by normalized verified email. If a previously removed member returns with the same verified email, the Worker reactivates the original Member ID to preserve ledger history. A genuinely new member requires a Firebase-verified phone number matching the supplied phone. The group document and invitation document are claimed in one Firestore REST commit with update-time preconditions, so concurrent claims fail closed. Raw tokens are never written to Firestore.

### Required secrets and app setting

Configure the project ID, database ID, and Web API key as Worker variables; configure the service-account JSON as a **Worker secret**. Never put the service-account JSON in Android BuildConfig values or Git files:

- `FIREBASE_PROJECT_ID` = the ID of a **separate Firebase test project** (not `gen-lang-client-0094084672`, which is the current Pangu project)
- `FIRESTORE_DATABASE_ID` = the database ID created inside that isolated test project
- `FIREBASE_SERVICE_ACCOUNT_JSON` = a dedicated service-account JSON key with only the Firestore document permissions and FCM send permission required by this Worker.

**Do not attach the current Pangu production Firebase project or its service-account key to `pangu-api-test`.** The Android app currently uses the production Firebase project, so pointing a test Worker at it could write real group memberships and invitation records. Keep the test Worker unconfigured until an isolated Firebase test project and test-only credentials are available. The automated tests use mocked Firebase/Firestore responses and do not need live credentials.

Use a dedicated service account in that isolated test project with least privilege: Firestore document access (for example `roles/datastore.user`, or a narrower custom role) and FCM send access (`roles/firebasecloudmessaging.admin`, or a custom role limited to `cloudmessaging.messages.create`). Do not use an owner/editor key. Never paste the private key into chat or commit it to the repository. Store it only through Cloudflare's secret input. Rotate and revoke the key if it is ever exposed.

After deploying the Worker, copy its actual test `workers.dev` HTTPS base URL into a local, ignored `.env` file as `PANGU_API_WORKER_URL` only for a separate test build. Do not set this value in a production APK yet. The Android app uses that base URL for `/create-group-invite` and `/claim-group-invite`. The setting is intentionally blank by default; the existing Supabase reminder configuration is separate. Do not put a guessed Workers subdomain into the APK.

### Free-plan qualification

The current Workers Free plan documents 10 ms CPU per invocation and 50 outgoing subrequests per request. This API performs Firebase token verification and service-account authentication, including cryptographic operations. The code is designed to avoid paid products, but it is **not yet proven to remain below the Free CPU ceiling**. Measure cold and warm invocation CPU on a dedicated test Worker before any production use. If it consistently exceeds 10 ms, stop; do not upgrade or enable billing without explicit approval.

### Test and release status

- Unit tests cover request validation, route isolation, and Firestore timestamp decoding.
- A successful Pages deployment only publishes the static invite landing page; it does not deploy this Worker.
- The Worker must be deployed separately from `cloudflare-worker/wrangler.toml`. Its default name is deliberately `pangu-api-test`; do not rename it to `pangu-api` or connect a production domain until test sign-off. Do not configure production Firebase credentials or test against live group data.
- The Android API URL must remain blank until the Worker is deployed and tested.
- Do not merge, deploy, configure secrets, change Firebase IAM, enable billing, or modify production data without explicit approval.
