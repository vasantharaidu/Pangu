package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PanguEmailResolutionTest {
    @Test
    fun prefersPrimaryNonPlaceholderEmail() {
        assertEquals(
            "vasanth@example.com",
            resolveUserEmail(" vasanth@example.com ", listOf("backup@example.com"))
        )
    }

    @Test
    fun fallsBackToProviderEmailWhenPrimaryMissingOrPlaceholder() {
        assertEquals(
            "google.user@gmail.com",
            resolveUserEmail("", listOf(null, "  ", "google.user@gmail.com"))
        )
        assertEquals(
            "google.user@gmail.com",
            resolveUserEmail("member@pangu.app", listOf("google.user@gmail.com"))
        )
    }

    @Test
    fun returnsEmptyWhenNoRealEmailExists() {
        assertEquals("", resolveUserEmail("member@pangu.app", listOf("", "invalid")))
        assertEquals("", resolveUserEmail(null, emptyList()))
    }
}
