package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Provides the provisioned named Firestore database instance (`R.string.firestore_database_id`)
 * with offline persistent cache enabled.
 */
object PanguFirestoreProvider {
    @Volatile
    private var configured = false

    fun getInstance(context: Context): FirebaseFirestore {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        if (!configured) {
            synchronized(this) {
                if (!configured) {
                    try {
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                            .build()
                        db.firestoreSettings = settings
                    } catch (e: IllegalStateException) {
                        Log.d("PanguFirestore", "Firestore settings already initialized: ${e.message}")
                    }
                    configured = true
                }
            }
        }
        return db
    }
}
