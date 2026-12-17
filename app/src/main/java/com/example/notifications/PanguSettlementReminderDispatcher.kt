package com.example.notifications

import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Optional Pangu Supabase Edge Function client for settlement push notifications.
 *
 * Supabase's publishable key identifies this public app; the Firebase ID token identifies
 * the signed-in Pangu user. The Edge Function verifies that Firebase token itself.
 * Never place Firebase service-account JSON or Supabase secret keys in the Android app.
 */
class PanguSettlementReminderDispatcher(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val supabaseUrl: String = BuildConfig.PANGU_SUPABASE_URL,
    private val publishableKey: String = BuildConfig.PANGU_SUPABASE_PUBLISHABLE_KEY,
    private val enabled: Boolean = BuildConfig.PANGU_SUPABASE_REMINDERS_ENABLED.toBoolean()
) {
    enum class Status { DISABLED, SENT, FAILED }

    data class DispatchResult(
        val status: Status,
        val httpCode: Int? = null,
        val detail: String
    )

    suspend fun dispatch(groupId: String, messageId: String): DispatchResult {
        if (!enabled || publishableKey.isBlank() || supabaseUrl.isBlank()) {
            return DispatchResult(Status.DISABLED, detail = "Supabase push notifications are not enabled yet.")
        }
        val endpoint = supabaseFunctionEndpoint(supabaseUrl)
            ?: return DispatchResult(Status.FAILED, detail = "Supabase URL must be a valid HTTPS project URL.")
        if (!DOCUMENT_ID.matches(groupId) || !DOCUMENT_ID.matches(messageId)) {
            return DispatchResult(Status.FAILED, detail = "Invalid reminder reference.")
        }

        return try {
            val user = auth.currentUser
                ?: return DispatchResult(Status.FAILED, detail = "Sign in again to send push notifications.")
            val idToken = user.getIdToken(false).await().token
                ?: return DispatchResult(Status.FAILED, detail = "Unable to obtain Firebase authentication token.")

            withContext(Dispatchers.IO) {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        doOutput = true
                        setRequestProperty("apikey", publishableKey)
                        setRequestProperty("Authorization", "Bearer $idToken")
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        setRequestProperty("Accept", "application/json")
                    }
                    val payload = JSONObject()
                        .put("groupId", groupId)
                        .put("messageId", messageId)
                        .toString()
                    connection.outputStream.use { output ->
                        output.write(payload.toByteArray(Charsets.UTF_8))
                    }
                    val code = connection.responseCode
                    val responseStream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val responseBody = responseStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) {
                        DispatchResult(Status.FAILED, code, "Supabase rejected the reminder request (HTTP $code).")
                    } else if (hasSuccessfulDispatch(responseBody)) {
                        val sent = JSONObject(responseBody).optInt("sent", 0)
                        DispatchResult(Status.SENT, code, "Push notification accepted for $sent device(s).")
                    } else {
                        DispatchResult(Status.FAILED, code, "The reminder service did not send a push notification.")
                    }
                } finally {
                    connection?.disconnect()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DispatchResult(Status.FAILED, detail = "Unable to contact the Supabase reminder service.")
        }
    }

    private companion object {
        val DOCUMENT_ID = Regex("^[A-Za-z0-9_-]{1,150}$")
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
    }
}

/** Build the only endpoint this client is allowed to call. */
internal fun supabaseFunctionEndpoint(projectUrl: String): String? = try {
    val uri = URI(projectUrl.trim().trimEnd('/'))
    val valid = uri.scheme.equals("https", ignoreCase = true) &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.query == null &&
        uri.fragment == null &&
        (uri.path.isNullOrBlank() || uri.path == "/")
    if (valid) "${uri.toASCIIString().trimEnd('/')}/functions/v1/notify-group-message" else null
} catch (_: Exception) {
    null
}

/** A 2xx response is not success unless FCM accepted at least one device notification. */
internal fun hasSuccessfulDispatch(responseBody: String): Boolean {
    // Parse only the two primitive response fields used by the contract. This also keeps
    // the pure JVM unit test independent of Android's mocked org.json implementation.
    val sent = Regex("""\"sent\"\s*:\s*(\d+)""")
        .find(responseBody)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val skipped = Regex("""\"skipped\"\s*:\s*true""", RegexOption.IGNORE_CASE)
        .containsMatchIn(responseBody)
    return sent > 0 && !skipped
}
