# Pangu isolated Firebase test setup

This setup is deliberately separate from the production Android app and Firebase project.

## Isolation boundaries

| Item | Production | Isolated test |
|---|---|---|
| Android application ID | `com.aistudio.pangu.kmxqvr` | `com.aistudio.pangu.kmxqvr.test` |
| Firebase project | `gen-lang-client-0094084672` | `pangu-isolated-test` |
| Android build | `debug` / production release | `isolatedTest` |
| Worker | none connected by default | `pangu-api-test` only |
| Worker URL | `PANGU_API_WORKER_URL` (blank by default) | `PANGU_TEST_API_WORKER_URL` (blank by default) |

The test package installs alongside production Pangu and cannot update or replace it. The isolated-test Gradle task refuses to run unless its own Firebase config file exists, belongs to project `pangu-isolated-test`, and contains the test package. It does not fall back to a production Firebase config.

## 1. Register the Android test app in Firebase

In Firebase Console, open project `pangu-isolated-test`:

1. Add an Android app with package name `com.aistudio.pangu.kmxqvr.test`.
2. Download its `google-services.json`.
3. Place it locally at `app/src/isolatedTest/google-services.json`. This file is gitignored and must not be committed.
4. In that Android app's Firebase settings, add the SHA-1 and SHA-256 fingerprints of the debug signing certificate used by the test APK. The CI signing report is authoritative; use the same debug keystore when building locally.
5. Enable Google as a Firebase Authentication sign-in provider. Enable Phone only if the test is exercising the new-member phone-verification branch.
6. Create a Cloud Firestore database in Native mode. Use the default database unless you intentionally create a named database. Record the exact database ID shown in Firestore settings: the default database ID is `(default)`.

Do not import production users, groups, or data. Use synthetic test accounts and test groups only. Confirm the Firebase project banner says `pangu-isolated-test` before changing settings.

## 2. Build the isolated APK

From the repository root, after adding the test-only Firebase config:

```bash
./gradlew :app:assembleIsolatedTest
```

Expected APK:

```
app/build/outputs/apk/isolatedTest/app-isolatedTest.apk
```

The launcher label includes `Pangu TEST`; Android package ID is `com.aistudio.pangu.kmxqvr.test`. The production build task and production Firebase config are not modified by this test build type.

The Worker URL remains empty until a test Worker has been deployed and validated. Do not set `PANGU_API_WORKER_URL` for this build; use only `PANGU_TEST_API_WORKER_URL` in a local ignored `.env` file after the Worker exists.

## 3. Prepare the isolated Worker (not deployed)

The Worker source is in `cloudflare-worker/`; `wrangler.toml` names it `pangu-api-test` and has no production routes. A Pages preview is not a Worker deployment.

Before any test deployment, configure a dedicated Worker against project `pangu-isolated-test` only:

- `FIREBASE_PROJECT_ID=pangu-isolated-test`
- `FIRESTORE_DATABASE_ID=(default)` (replace only if a different database ID was created)
- `FIREBASE_WEB_API_KEY`: the Web API key from this test Firebase project, enabled for Identity Toolkit API. If restrictions are used, allow the API needed by the server-side Auth REST call.
- `FIREBASE_SERVICE_ACCOUNT_JSON`: a test-project-only service account key, stored as a Cloudflare Worker secret, never in Git, Android config, or chat. Grant only the minimum Firestore document access needed by the Worker; do not use Owner or Editor.

No service-account key is needed in the Android app. Do not reuse a production service account, API key, database, or project. Do not enable billing or upgrade Cloudflare. The Worker code has not yet been proven to stay within the Workers Free CPU ceiling; record CPU use for cold and warm calls and stop if it exceeds the free limit.

Deployment and setting Cloudflare secrets are separate external actions and require explicit approval. Until then, keep the Worker undeployed and both Android Worker URL properties blank.

## 4. Reinvite regression test

After the test Worker is deployed and the isolated APK is configured:

1. Sign in using a synthetic Firebase test account.
2. Create a test group and add a manual member with a placeholder or missing email.
3. Remove that member.
4. Generate and open a fresh secure invitation.
5. Sign in as the account with the intended verified email and claim the invitation.
6. Confirm the existing member record is reactivated with its original Member ID and that historical balances/expenses remain unchanged.
7. Confirm the invite cannot be claimed a second time and expired/invalid tokens fail closed.

Use a separate synthetic test group for the genuinely new-member + verified-phone path. Never test against a production group.

## Current status

- Branch: `feature/isolated-firebase-test-app`
- Based on the unmerged secure-invites work in PR #68.
- Test build type and strict Firebase project/package guard prepared.
- Firebase Android app registration and local test config still required.
- Worker secrets and deployment not performed.
- No production app, Firebase data, billing, or Cloudflare production settings changed.
