# Pangu Web (iPhone / iPad PWA)

This is the browser version of Pangu. It is designed to run in Safari on iPhone/iPad and in desktop browsers. It is a Progressive Web App (PWA), so iPhone users can use Safari's **Share → Add to Home Screen** option.

## Architecture

- Firebase Authentication: same Firebase project and Google identity used by Pangu Android.
- Cloud Firestore: same named Firestore database used by Android; no data migration.
- Hosting: built files are emitted to `public/app/`, which keeps the existing invite landing page at `/` unchanged.
- No Supabase migration, paid API, SMS sign-in, push notification or server function is required for these PWA milestones.

## First milestone included

- Google sign-in using Firebase Authentication popup flow with browser-local session persistence.
- Live group list from the existing `groups` collection.
- Personal payable/receivable reminders calculated from the signed-in member's group balances.
- Group member overview and latest expense list.\n- Add and correct expenses in the currently open accounting month, including equal or custom paise-accurate splits.\n- Expense changes run in a Firestore transaction that updates the expense, group balances, immutable audit log and group activity message together.
- Responsive Liquid Glass-inspired layout and PWA shell.

This PWA branch is still a test build. Expense creation and correction support the currently open month and backdated late entries. A backdated expense retains its original expense date and originalCycleId while being posted to the currently open cycle, so it updates current outstanding balances without rewriting a closed cycle. Future-dated expenses are rejected. Settlements, member management, detailed reports, exports and group administration remain future milestones. Expense writes reuse the existing Firestore schema and security rules; they update the expense, group balances, immutable audit log and group activity message atomically. Do not merge or deploy this branch to production until the web workflow and test-account writes have been validated.

## Firebase Web app setup

1. In Firebase Console, open the existing project `gen-lang-client-0094084672`.
2. In **Project settings → Your apps**, register a Web app (this only registers a client; it does not create another database).
3. Copy the Web app's public configuration into a local `web/.env` file, using `.env.example` as the template.
4. In **Authentication → Settings → Authorized domains**, add the final web hosting domain.
5. Never put a Firebase service-account JSON, private key, Admin SDK credential or other server secret in `web/.env` or browser code.

The Web app must use the same Firestore database ID:
`ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd`.

## Local development

```sh
cd web
npm install
npm run dev
```

For a production build:

```sh
npm run build
```

Vite outputs the static app to `public/app/`.

## iPhone / iPad installation

After the web app is hosted over HTTPS:

1. Open the Pangu web URL ending in `/app/` in Safari.
2. Tap **Share**.
3. Choose **Add to Home Screen**.
4. Open Pangu from the new Home Screen icon.

## Free-only deployment rule

The repository already has a manual Firebase Hosting workflow. This branch does not run it and does not deploy anything. Before deployment, confirm the hosting project remains on a no-cost plan and within free quotas. If Firebase asks to enable billing, upgrade to Blaze, attach a billing account, or enable any paid service, stop and do not proceed. No production deployment is authorized by this PR.
