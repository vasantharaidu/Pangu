import { initializeApp, getApps } from "firebase/app";
import {
  GoogleAuthProvider,
  getAuth,
  browserLocalPersistence,
  setPersistence,
} from "firebase/auth";
import { getFirestore } from "firebase/firestore";

const env = import.meta.env;
export const firebaseConfigReady = Boolean(
  env.VITE_FIREBASE_API_KEY && env.VITE_FIREBASE_PROJECT_ID && env.VITE_FIREBASE_APP_ID
);

const app = firebaseConfigReady
  ? (getApps()[0] ?? initializeApp({
      apiKey: env.VITE_FIREBASE_API_KEY,
      authDomain: env.VITE_FIREBASE_AUTH_DOMAIN,
      projectId: env.VITE_FIREBASE_PROJECT_ID,
      appId: env.VITE_FIREBASE_APP_ID,
    }))
  : null;

export const auth = app ? getAuth(app) : null;
export const db = app
  ? getFirestore(app, env.VITE_FIRESTORE_DATABASE_ID || "(default)")
  : null;
export const googleProvider = new GoogleAuthProvider();

if (auth) {
  void setPersistence(auth, browserLocalPersistence);
}

export const firebaseSetupHint =
  "Add the Firebase Web app settings to web/.env before signing in. No service-account key belongs in this app.";
