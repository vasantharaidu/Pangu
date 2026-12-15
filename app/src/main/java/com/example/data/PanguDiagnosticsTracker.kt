package com.example.data

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ListenerTelemetry(
    val key: String,
    val path: String,
    val active: Boolean,
    val documentCount: Int,
    val fromCache: Boolean,
    val hasPendingWrites: Boolean,
    val lastUpdatedEpochMs: Long,
    val lastError: String? = null
)

data class WriteTelemetryEvent(
    val id: Long,
    val operation: String,
    val path: String,
    val status: String, // "IN_FLIGHT", "COMMITTED", "FAILED"
    val timestampMs: Long,
    val detail: String = ""
)

data class DiagnosticsSnapshot(
    val listeners: Map<String, ListenerTelemetry> = emptyMap(),
    val inFlightWrites: Int = 0,
    val recentWrites: List<WriteTelemetryEvent> = emptyList(),
    val networkSimulatedOffline: Boolean = false
) {
    val activeListenerCount: Int get() = listeners.values.count { it.active }
    val pendingWriteListenerCount: Int get() = listeners.values.count { it.active && it.hasPendingWrites }
}

/**
 * Live runtime diagnostics collector monitoring active Firestore snapshot listeners,
 * cache/pending-write metadata, and in-flight mutations for the Developer Diagnostics screen.
 */
object PanguDiagnosticsTracker {
    private val _state = MutableStateFlow(DiagnosticsSnapshot())
    val state: StateFlow<DiagnosticsSnapshot> = _state.asStateFlow()

    private var nextEventId = 1L

    fun onListenerStarted(key: String, path: String) {
        val now = System.currentTimeMillis()
        _state.update { current ->
            val updated = current.listeners.toMutableMap()
            updated[key] = ListenerTelemetry(
                key = key,
                path = path,
                active = true,
                documentCount = updated[key]?.documentCount ?: 0,
                fromCache = false,
                hasPendingWrites = false,
                lastUpdatedEpochMs = now,
                lastError = null
            )
            current.copy(listeners = updated)
        }
    }

    fun onListenerSnapshot(
        key: String,
        path: String,
        documentCount: Int,
        fromCache: Boolean,
        hasPendingWrites: Boolean
    ) {
        val now = System.currentTimeMillis()
        _state.update { current ->
            val updated = current.listeners.toMutableMap()
            updated[key] = ListenerTelemetry(
                key = key,
                path = path,
                active = true,
                documentCount = documentCount,
                fromCache = fromCache,
                hasPendingWrites = hasPendingWrites,
                lastUpdatedEpochMs = now,
                lastError = null
            )
            current.copy(listeners = updated)
        }
    }

    fun onListenerError(key: String, path: String, error: Throwable) {
        val now = System.currentTimeMillis()
        val firestoreCode = (error as? FirebaseFirestoreException)?.code?.name
        val rootCause = generateSequence(error) { it.cause }.last()
        val summary = buildString {
            append(error.javaClass.simpleName)
            if (!firestoreCode.isNullOrBlank()) append(" | FirestoreCode=").append(firestoreCode)
            append(" | message=").append(error.message ?: "No message")
            if (rootCause !== error) {
                append(" | rootCause=").append(rootCause.javaClass.simpleName)
                rootCause.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            }
        }.take(1200)
        _state.update { current ->
            val updated = current.listeners.toMutableMap()
            val prev = updated[key]
            updated[key] = ListenerTelemetry(
                key = key,
                path = path,
                active = false,
                documentCount = prev?.documentCount ?: 0,
                fromCache = prev?.fromCache ?: false,
                hasPendingWrites = prev?.hasPendingWrites ?: false,
                lastUpdatedEpochMs = now,
                lastError = summary
            )
            current.copy(listeners = updated)
        }
    }

    fun onListenerClosed(key: String) {
        _state.update { current ->
            val prev = current.listeners[key] ?: return@update current
            val updated = current.listeners.toMutableMap()
            updated[key] = prev.copy(active = false, lastUpdatedEpochMs = System.currentTimeMillis())
            current.copy(listeners = updated)
        }
    }

    fun recordWriteStart(operation: String, path: String): Long {
        val id = synchronized(this) { nextEventId++ }
        val event = WriteTelemetryEvent(
            id = id,
            operation = operation,
            path = path,
            status = "IN_FLIGHT",
            timestampMs = System.currentTimeMillis()
        )
        _state.update { current ->
            current.copy(
                inFlightWrites = current.inFlightWrites + 1,
                recentWrites = (listOf(event) + current.recentWrites).take(25)
            )
        }
        return id
    }

    fun recordWriteResult(eventId: Long, success: Boolean, detail: String = "") {
        _state.update { current ->
            val updatedList = current.recentWrites.map { evt ->
                if (evt.id == eventId) {
                    evt.copy(
                        status = if (success) "COMMITTED" else "FAILED",
                        timestampMs = System.currentTimeMillis(),
                        detail = detail
                    )
                } else evt
            }
            current.copy(
                inFlightWrites = (current.inFlightWrites - 1).coerceAtLeast(0),
                recentWrites = updatedList
            )
        }
    }

    fun setNetworkOfflineFlag(offline: Boolean) {
        _state.update { it.copy(networkSimulatedOffline = offline) }
    }
}
