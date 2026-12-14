# Pangu Firebase Cloud Functions

This code sends Firebase Cloud Messaging notifications when a group activity message is created.
The message itself is written by the existing Android repository, so notifications cover expenses,
settlements, late-expense adjustments, corrections, and monthly carry-forward messages.

## Configuration

The function targets the named Firestore database used by the Android app:

`ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd`

Override it with `FIRESTORE_DATABASE_ID` if the Firebase project uses a different database ID.

## Install and validate locally

```bash
cd functions
npm install
npm run lint
```

Run the Firebase emulator from the repository root after configuring the Firebase project and
emulator credentials. Do not point emulator tests at production data.

## Deployment and billing

Deploying Cloud Functions requires a Firebase project with Cloud Functions enabled. Firebase may
require the Blaze billing plan for deployment and runtime usage. This repository change does not
deploy functions, change the Firebase plan, or enable billing. Obtain approval before deployment.
