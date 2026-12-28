# Supabase Edge Function — Pangu settlement reminder POC

This is an undeployed, disabled-by-default proof of concept. It does not move Pangu data or authentication to Supabase.

## Architecture
- Firebase Authentication remains the identity provider.
- Firestore remains the Pangu database.
- Firebase Cloud Messaging remains the Android push transport.
- Supabase Edge Function is the optional trusted HTTP sender for settlement reminders.
- Android calls `https://<project>.supabase.co/functions/v1/notify-group-message` with the public `apikey` header and the signed-in Firebase ID token in `Authorization: Bearer ...`.
- The function independently verifies the Firebase ID token (rejecting anonymous sessions), checks that the caller is an active non-archived member of that specific group and authored the stored reminder, recomputes unsettled members, loads their FCM tokens, and sends notifications.
- The sender is excluded. Recipients are derived strictly from current outstanding balances and active linked group accounts, never caller-supplied UIDs, topics, titles, or bodies.
- CORS is restricted to `https://ourpangu.web.app`, stale/unregistered FCM tokens are automatically removed, and `reminderDispatches` is explicitly locked (`allow read, write: if false`) in `firestore.rules`.
- A create-only Firestore dispatch record prevents duplicate or replayed dispatches for the same reminder message.
- On Android, sign-out and account deletion remove the device's FCM token from Firestore so a previous account never receives alerts on a shared device.

## Required Supabase Function secrets
Set these only in the Supabase project secret store after explicit deployment approval:
- FIREBASE_PROJECT_ID = gen-lang-client-0094084672
- FIRESTORE_DATABASE_ID = ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd
- FIREBASE_SERVICE_ACCOUNT_JSON = service-account JSON with only the required Firestore document read/create/update and FCM send permissions.

Never put service-account JSON/private keys in Git, Android, public variables, or client requests. Do not use the Supabase service_role key for this function. Use a dedicated Firebase service account with least-privilege IAM permissions.

## Free-plan constraints and safety
- Supabase Free currently has invocation and compute limits; check current official pricing and pause policy before rollout.
- This implementation conservatively caps each reminder at 20 linked recipients and 20 device tokens. It rejects Firestore token pagination before dispatch.
- The function is not yet approved for production: it needs integration testing against a separate Firebase test project, load/CPU measurements, rate limiting, and a review of IAM permissions.
- The current Firebase Cloud Function `notifyGroupMembers` is also present in the repository. Never enable both senders for the same message, or duplicate notifications may occur.
- No Supabase deployment, secrets, Firebase IAM changes, enabling of the Android endpoint, billing changes, or production data changes are part of this branch.

## Deploy (do not run without explicit approval)
After a separate test project is ready and the user explicitly approves deployment:
```sh
supabase functions deploy notify-group-message --project-ref zeipzwpjvnkncbkijjdl
supabase secrets set --project-ref zeipzwpjvnkncbkijjdl FIREBASE_PROJECT_ID=... FIRESTORE_DATABASE_ID=... FIREBASE_SERVICE_ACCOUNT_JSON='...'
```
The Android client is wired in source but remains disabled by default. Configure `PANGU_SUPABASE_URL` and `PANGU_SUPABASE_PUBLISHABLE_KEY` in the ignored `.env` file (the public values are already documented in `.env.example`), then set `PANGU_SUPABASE_REMINDERS_ENABLED=true` only after the function and server secrets have been deployed and tested. The publishable key is public app configuration, not an authentication secret. The function validates the Firebase ID token itself because `verify_jwt = false` is required for the new `sb_publishable_...` key format. Keep the existing Firebase Cloud Function disabled if this function is selected as the sender.

## Local checks
```sh
deno test --allow-env --allow-net supabase/functions/notify-group-message/index_test.ts
deno check supabase/functions/notify-group-message/index.ts
```
