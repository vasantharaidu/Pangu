package com.example.notifications

import android.content.Context
import com.example.data.PanguFirestoreProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.security.MessageDigest

object PanguFcmTokenRegistrar {
    fun refresh(context: Context) {
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> saveToken(context, token) }
    }

    fun saveToken(context: Context, token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val tokenId = MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        PanguFirestoreProvider.getInstance(context)
            .collection("users")
            .document(uid)
            .collection("fcm_tokens")
            .document(tokenId)
            .set(
                mapOf(
                    "token" to token,
                    "platform" to "ANDROID",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }
}
