package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.data.PanguFirestoreProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

object PanguFcmTokenRegistrar {
    private const val TAG = "PanguFcmTokenRegistrar"
    private const val PREFS_NAME = "pangu_fcm_registrar"
    private const val KEY_BACKOFF_UNTIL_MS = "token_backoff_until_ms"
    private const val KEY_LAST_REFRESH_MS = "last_refresh_ms"
    private const val KEY_LAST_UID = "last_uid"
    private const val KEY_LAST_SYNCED_UID = "last_synced_uid"
    private const val KEY_LAST_TOKEN_ID = "last_token_id"
    private const val KEY_LAST_SYNCED_MS = "last_synced_ms"

    internal const val TOO_MANY_REGISTRATIONS_BACKOFF_MS = 24L * 60L * 60L * 1000L
    internal const val REFRESH_THROTTLE_MS = 6L * 60L * 60L * 1000L
    internal const val SYNC_DEDUP_WINDOW_MS = 24L * 60L * 60L * 1000L

    private val refreshInFlight = AtomicBoolean(false)

    /**
     * Manifest sets firebase_messaging_auto_init_enabled=false so FirebaseInstanceId does not
     * trigger background token syncs on every cold start (especially on devices hitting
     * TOO_MANY_REGISTRATIONS). Auto-init is enabled once a device successfully registers a token.
     */
    fun refresh(context: Context) {
        val appContext = context.applicationContext
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nowMs = System.currentTimeMillis()
        if (
            shouldSkipTokenRefresh(
                nowMs = nowMs,
                backoffUntilMs = prefs.getLong(KEY_BACKOFF_UNTIL_MS, 0L),
                lastRefreshMs = prefs.getLong(KEY_LAST_REFRESH_MS, 0L),
                lastUid = prefs.getString(KEY_LAST_UID, null),
                currentUid = uid
            )
        ) {
            return
        }

        if (!refreshInFlight.compareAndSet(false, true)) return

        try {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    val completedAtMs = System.currentTimeMillis()
                    prefs.edit()
                        .remove(KEY_BACKOFF_UNTIL_MS)
                        .putLong(KEY_LAST_REFRESH_MS, completedAtMs)
                        .putString(KEY_LAST_UID, uid)
                        .apply()
                    setAutoInitEnabledSafely(true)
                    saveToken(appContext, token)
                }
                .addOnFailureListener { error ->
                    if (isTooManyRegistrationsError(error)) {
                        setAutoInitEnabledSafely(false)
                        val backoffUntilMs = System.currentTimeMillis() + TOO_MANY_REGISTRATIONS_BACKOFF_MS
                        prefs.edit().putLong(KEY_BACKOFF_UNTIL_MS, backoffUntilMs).apply()
                        Log.w(
                            TAG,
                            "FCM registration limit reached (TOO_MANY_REGISTRATIONS); keeping auto-init off and pausing refreshes for 24h."
                        )
                    } else {
                        Log.w(TAG, "FCM token retrieval failed: ${error.message}")
                    }
                }
                .addOnCompleteListener {
                    refreshInFlight.set(false)
                }
        } catch (error: Exception) {
            refreshInFlight.set(false)
            if (isTooManyRegistrationsError(error)) {
                setAutoInitEnabledSafely(false)
                prefs.edit()
                    .putLong(KEY_BACKOFF_UNTIL_MS, System.currentTimeMillis() + TOO_MANY_REGISTRATIONS_BACKOFF_MS)
                    .apply()
            }
            Log.w(TAG, "FCM token retrieval unavailable: ${error.message}")
        }
    }

    fun saveToken(context: Context, token: String) {
        if (token.isBlank()) return
        val appContext = context.applicationContext
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val tokenId = MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val nowMs = System.currentTimeMillis()

        // Clear any prior TOO_MANY_REGISTRATIONS cooldown if Play Services delivered a valid token.
        prefs.edit().remove(KEY_BACKOFF_UNTIL_MS).apply()
        setAutoInitEnabledSafely(true)

        if (
            shouldSkipTokenSync(
                nowMs = nowMs,
                lastSyncedMs = prefs.getLong(KEY_LAST_SYNCED_MS, 0L),
                lastUid = prefs.getString(KEY_LAST_SYNCED_UID, null),
                lastTokenId = prefs.getString(KEY_LAST_TOKEN_ID, null),
                currentUid = uid,
                currentTokenId = tokenId
            )
        ) {
            return
        }

        PanguFirestoreProvider.getInstance(appContext)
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
            .addOnSuccessListener {
                prefs.edit()
                    .putString(KEY_LAST_SYNCED_UID, uid)
                    .putString(KEY_LAST_TOKEN_ID, tokenId)
                    .putLong(KEY_LAST_SYNCED_MS, System.currentTimeMillis())
                    .apply()
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Failed to persist FCM token: ${error.message}")
            }
    }

    /**
     * Removes this device's FCM token from the signed-in user's Firestore subcollection
     * before sign-out or account deletion so the device never receives alerts for a
     * previous account. Best-effort and never throws.
     */
    suspend fun deleteCurrentToken(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val tokenId = prefs.getString(KEY_LAST_TOKEN_ID, null)
        val lastUid = prefs.getString(KEY_LAST_SYNCED_UID, null)

        if (!uid.isNullOrBlank() && !tokenId.isNullOrBlank() && (lastUid.isNullOrBlank() || lastUid == uid)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val task = PanguFirestoreProvider.getInstance(appContext)
                        .collection("users")
                        .document(uid)
                        .collection("fcm_tokens")
                        .document(tokenId)
                        .delete()
                    com.google.android.gms.tasks.Tasks.await(task, 1500L, java.util.concurrent.TimeUnit.MILLISECONDS)
                }.onFailure { error ->
                    Log.w(TAG, "Skipped FCM token cleanup on sign-out: ${error.message}")
                }
            }
        }

        prefs.edit()
            .remove(KEY_LAST_REFRESH_MS)
            .remove(KEY_LAST_UID)
            .remove(KEY_LAST_SYNCED_UID)
            .remove(KEY_LAST_TOKEN_ID)
            .remove(KEY_LAST_SYNCED_MS)
            .apply()
    }

    private fun setAutoInitEnabledSafely(enabled: Boolean) {
        runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = enabled }
    }
}

internal fun isTooManyRegistrationsError(error: Throwable?): Boolean {
    var current = error
    var depth = 0
    while (current != null && depth < 8) {
        if (current.message?.contains("TOO_MANY_REGISTRATIONS", ignoreCase = true) == true) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}

internal fun shouldSkipTokenRefresh(
    nowMs: Long,
    backoffUntilMs: Long,
    lastRefreshMs: Long,
    lastUid: String?,
    currentUid: String
): Boolean {
    if (nowMs < backoffUntilMs) return true
    if (lastUid == currentUid && lastRefreshMs > 0L && nowMs - lastRefreshMs < PanguFcmTokenRegistrar.REFRESH_THROTTLE_MS) {
        return true
    }
    return false
}

internal fun shouldSkipTokenSync(
    nowMs: Long,
    lastSyncedMs: Long,
    lastUid: String?,
    lastTokenId: String?,
    currentUid: String,
    currentTokenId: String
): Boolean {
    if (lastUid != currentUid || lastTokenId != currentTokenId) return false
    return lastSyncedMs > 0L && nowMs - lastSyncedMs < PanguFcmTokenRegistrar.SYNC_DEDUP_WINDOW_MS
}
