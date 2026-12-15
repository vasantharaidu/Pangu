package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Installs App Check before app components access Firestore or other Firebase services.
 *
 * Debug builds use the Firebase App Check debug provider so locally installed test APKs
 * can be explicitly allow-listed. Release builds use Play Integrity.
 */
class PanguApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        runCatching {
            FirebaseApp.initializeApp(this)
            val appCheck = FirebaseAppCheck.getInstance()
            val providerFactory = if (BuildConfig.DEBUG) {
                DebugAppCheckProviderFactory.getInstance()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            appCheck.installAppCheckProviderFactory(providerFactory)
            Log.i(
                TAG,
                if (BuildConfig.DEBUG) {
                    "Firebase App Check initialized with DEBUG provider. Register the emitted debug token in Firebase Console."
                } else {
                    "Firebase App Check initialized with Play Integrity provider."
                }
            )
        }.onFailure { error ->
            Log.e(TAG, "Firebase App Check initialization failed.", error)
        }
    }

    private companion object {
        const val TAG = "PanguAppCheck"
    }
}
