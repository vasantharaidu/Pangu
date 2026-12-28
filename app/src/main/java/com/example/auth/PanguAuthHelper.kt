package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Unwraps ContextWrapper (e.g., Compose AlertDialog / ModalBottomSheet ContextThemeWrapper) to host Activity.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Resolves the Firebase-generated `default_web_client_id` string resource without failing
 * compilation in CI environments where `app/google-services.json` is not committed.
 */
@Suppress("DiscouragedApi")
private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

/**
 * Silent auto sign-in using GetGoogleIdOption (one credential option per GetCredentialRequest).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    Firebase.auth.currentUser?.let { existingUser ->
        onAuthSuccess(existingUser)
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            PanguDebugLog.record("AUTO_SIGN_IN", "Credential request started")
            val cred = credentialManager.getCredential(activity, request).credential
            PanguDebugLog.record("AUTO_SIGN_IN", "Credential received: " + cred.type)
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val signedInUser = authResult.user
                    ?: throw IllegalStateException("Firebase sign-in completed without a user")
                onAuthSuccess(signedInUser)
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PanguDebugLog.record("AUTO_SIGN_IN_ERROR", e.javaClass.simpleName + ": " + (e.message ?: "no message"))
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption (one credential option per request).
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    onAuthProgress: (String) -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: google-services.json not bundled in this build")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            PanguDebugLog.record("GOOGLE_SIGN_IN", "Interactive sign-in started")
            onAuthProgress("Opening Google account picker…")
            PanguDebugLog.record("GOOGLE_SIGN_IN", "Opening Credential Manager account picker")
            val cred = credentialManager.getCredential(activity, request).credential
            PanguDebugLog.record("GOOGLE_SIGN_IN", "Credential received: " + cred.type)
            onAuthProgress("Google credential received: " + cred.type)
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                PanguDebugLog.record("GOOGLE_SIGN_IN", "Google ID token credential parsed; token value omitted")
                onAuthProgress("Google ID token received; contacting Firebase…")
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                PanguDebugLog.record("FIREBASE_AUTH", "signInWithCredential request started; credential value omitted")
                onAuthProgress("Firebase sign-in request started…")
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val signedInUser = authResult.user
                    ?: throw IllegalStateException("Firebase sign-in completed without a user")
                PanguDebugLog.record("FIREBASE_AUTH", "Firebase sign-in succeeded")
                onAuthProgress("Firebase accepted sign-in; opening Pangu…")
                onAuthSuccess(signedInUser)
            } else {
                onAuthError("Unexpected credential type received: " + cred.type)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            PanguDebugLog.record("GOOGLE_SIGN_IN_CANCELLED", e.javaClass.simpleName + ": " + (e.message ?: "no message"))
            onAuthCancelled()
            onAuthProgress(
                "Credential cancellation: ${e.javaClass.simpleName}; " +
                    (e.message ?: "no additional detail")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            PanguDebugLog.record("GOOGLE_SIGN_IN_ERROR", e.javaClass.simpleName + ": " + (e.message ?: "no message"))
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

/**
 * Fast sign-out: signs out of Firebase immediately for instant UI response,
 * then clears CredentialManager state asynchronously in the background.
 */
fun signOutPangu(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    val appContext = context.applicationContext
    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        withContext(NonCancellable) {
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(1500L) {
                    com.example.notifications.PanguFcmTokenRegistrar.deleteCurrentToken(appContext)
                }
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
            try {
                kotlinx.coroutines.withTimeoutOrNull(1500L) {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
            } catch (e: Exception) {
                Log.w("Auth", "Background credential clear skipped: ${e.message}")
            }
        }
    }
}

/**
 * Permanently deletes the current user's Firestore profile document and Firebase Auth login.
 * Handles recent-login requirement gracefully without wiping group ledger records.
 */
fun deletePanguAccount(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onResult: (Result<Unit>) -> Unit
) {
    scope.launch {
        val user = Firebase.auth.currentUser
        if (user == null) {
            onResult(Result.failure(IllegalStateException("No signed-in user found.")))
            return@launch
        }
        try {
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(1500L) {
                    com.example.notifications.PanguFcmTokenRegistrar.deleteCurrentToken(context)
                }
            }
            val db = com.example.data.PanguFirestoreProvider.getInstance(context)
            runCatching {
                db.collection("users").document(user.uid).delete().await()
            }
            user.delete().await()
            withContext(NonCancellable) {
                runCatching {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
                Firebase.auth.signOut()
            }
            onResult(Result.success(Unit))
        } catch (e: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
            onResult(
                Result.failure(
                    IllegalStateException("For security, please sign out, sign back in with Google, and then tap Delete Account again.")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Account deletion failed", e)
            onResult(Result.failure(IllegalStateException(e.localizedMessage ?: "Could not delete account. Please try again.")))
        }
    }
}
