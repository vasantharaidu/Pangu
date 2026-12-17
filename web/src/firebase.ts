import { initializeApp, getApps } from "firebase/app";
import {
  GoogleAuthProvider,
  getAuth,
  browserLocalPersistence,
  setPersistence,
} from "firebase/auth";
import { getFirestore } from "firebase/firestore";

// Firebase Web client configuration. These values are intended to be present in
// browser applications; never put service-account credentials in this file.
const env = import.meta.env;
const firebaseConfig = {
  apiKey: env.VITE_FIREBASE_API_KEY || "AIzaSyDwN3aWmS1uh3P236kokWBfkr9gq-b9J34",
  authDomain:
    env.VITE_FIREBASE_AUTH_DOMAIN ||
    "gen-lang-client-0094084672.firebaseapp.com",
  projectId: env.VITE_FIREBASE_PROJECT_ID || "gen-lang-client-0094084672",
  appId:
    env.VITE_FIREBASE_APP_ID ||
    "1:522563862826:web:996bc0b7d6d03b9e0b1e53",
};

export const firebaseConfigReady = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId
);

const app = getApps()[0] ?? initializeApp(firebaseConfig);

export const auth = getAuth(app);
export const db = getFirestore(
  app,
  env.VITE_FIRESTORE_DATABASE_ID ||
    "ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd"
);
export const googleProvider = new GoogleAuthProvider();

void setPersistence(auth, browserLocalPersistence);

export const firebaseSetupHint =
  "Firebase Web is configured. If sign-in is blocked, check that your hosting domain is listed in Firebase Authentication's authorized domains.";
