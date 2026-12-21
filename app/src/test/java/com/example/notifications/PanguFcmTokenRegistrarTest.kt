package com.example.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PanguFcmTokenRegistrarTest {
    @Test
    fun detectsTooManyRegistrationsInCauseChain() {
        assertTrue(isTooManyRegistrationsError(IOException("TOO_MANY_REGISTRATIONS")))
        assertTrue(
            isTooManyRegistrationsError(
                IllegalStateException(
                    "Token fetch failed",
                    IOException("java.io.IOException: too_many_registrations")
                )
            )
        )
        assertFalse(isTooManyRegistrationsError(IOException("SERVICE_NOT_AVAILABLE")))
        assertFalse(isTooManyRegistrationsError(null))
    }

    @Test
    fun skipsRefreshDuringBackoffOrThrottleWindowForSameUser() {
        val nowMs = 100_000_000L
        assertTrue(
            shouldSkipTokenRefresh(
                nowMs = nowMs,
                backoffUntilMs = nowMs + 60_000L,
                lastRefreshMs = 0L,
                lastUid = "uid-1",
                currentUid = "uid-2"
            )
        )
        assertTrue(
            shouldSkipTokenRefresh(
                nowMs = nowMs,
                backoffUntilMs = 0L,
                lastRefreshMs = nowMs - 60_000L,
                lastUid = "uid-1",
                currentUid = "uid-1"
            )
        )
        assertFalse(
            shouldSkipTokenRefresh(
                nowMs = nowMs,
                backoffUntilMs = 0L,
                lastRefreshMs = nowMs - 60_000L,
                lastUid = "uid-1",
                currentUid = "uid-2"
            )
        )
        assertFalse(
            shouldSkipTokenRefresh(
                nowMs = nowMs,
                backoffUntilMs = nowMs - 1L,
                lastRefreshMs = nowMs - PanguFcmTokenRegistrar.REFRESH_THROTTLE_MS,
                lastUid = "uid-1",
                currentUid = "uid-1"
            )
        )
    }

    @Test
    fun deduplicatesIdenticalTokenSyncWithinWindow() {
        val nowMs = 100_000_000L
        assertTrue(
            shouldSkipTokenSync(
                nowMs = nowMs,
                lastSyncedMs = nowMs - 60_000L,
                lastUid = "uid-1",
                lastTokenId = "hash-a",
                currentUid = "uid-1",
                currentTokenId = "hash-a"
            )
        )
        assertFalse(
            shouldSkipTokenSync(
                nowMs = nowMs,
                lastSyncedMs = nowMs - 60_000L,
                lastUid = "uid-1",
                lastTokenId = "hash-a",
                currentUid = "uid-1",
                currentTokenId = "hash-b"
            )
        )
        assertFalse(
            shouldSkipTokenSync(
                nowMs = nowMs,
                lastSyncedMs = nowMs - PanguFcmTokenRegistrar.SYNC_DEDUP_WINDOW_MS,
                lastUid = "uid-1",
                lastTokenId = "hash-a",
                currentUid = "uid-1",
                currentTokenId = "hash-a"
            )
        )
    }
}
