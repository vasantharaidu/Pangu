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
 * Optional client for the Pangu Cloudflare reminder Worker.
 *
 * Dispatch is deliberately disabled unless a valid HTTPS endpoint is explicitly supplied
 * through the PANGU_REMINDER_WORKER_URL Gradle property or environment variable.
 * Never put service-account credentials in the Android app; the client sends only the
 * signed-in user's short-lived Firebase ID token.
 */
class PanguSettlementReminderDispatcher(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val endpoint: String = BuildConfig.PANGU_REMINDER_WORKER_URL
) {
    enum class Status { DISABLED, SENT, FAILED }

    data class DispatchResult(
        val status: Status,
        val httpCode: Int? = null,
        val detail: String
    )

    suspend fun dispatch(groupId: String, messageId: String): DispatchResult {
        if (endpoint.isBlank()) {
            return DispatchResult(Status.DISABLED, detail = "Push notifications are not configured.")
        }
        if (!isAllowedEndpoint(endpoint)) {
            return DispatchResult(Status.FAILED, detail = "Reminder service endpoint must be a valid HTTPS URL.")
        }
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
                        instanceFollowRedirects = false
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        doOutput = true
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
                    if (code in 200..299) {
                        DispatchResult(Status.SENT, code, "Reminder push request accepted.")
                    } else {
                        DispatchResult(Status.FAILED, code, "Reminder push request was rejected (HTTP $code).")
                    }
                } finally {
                    connection?.disconnect()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DispatchResult(Status.FAILED, detail = "Unable to contact the reminder service.")
        }
    }

    private fun isAllowedEndpoint(value: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.fragment == null
    } catch (_: Exception) {
        false
    }

    private companion object {
        val DOCUMENT_ID = Regex("^[A-Za-z0-9_-]{1,150}$")
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
    }
}
