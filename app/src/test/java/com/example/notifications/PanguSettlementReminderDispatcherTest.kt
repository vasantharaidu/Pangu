package com.example.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanguSettlementReminderDispatcherTest {
    @Test
    fun buildsOnlyTheExpectedSupabaseFunctionEndpoint() {
        assertEquals(
            "https://example.supabase.co/functions/v1/notify-group-message",
            supabaseFunctionEndpoint("https://example.supabase.co/")
        )
    }

    @Test
    fun rejectsUnsafeOrUnexpectedProjectUrls() {
        assertEquals(null, supabaseFunctionEndpoint("http://example.supabase.co"))
        assertEquals(null, supabaseFunctionEndpoint("https://user:pass@example.supabase.co"))
        assertEquals(null, supabaseFunctionEndpoint("https://example.supabase.co/other-path"))
        assertEquals(null, supabaseFunctionEndpoint("https://example.supabase.co?token=bad"))
    }

    @Test
    fun onlyTreatsActualFcmDeliveryAsSuccess() {
        assertTrue(hasSuccessfulDispatch("""{"sent":2,"failed":0,"recipients":2,"tokenCount":2}"""))
        assertFalse(hasSuccessfulDispatch("""{"sent":0,"skipped":true,"reason":"No registered notification tokens."}"""))
        assertFalse(hasSuccessfulDispatch("""{"sent":0,"failed":1}"""))
        assertFalse(hasSuccessfulDispatch("not-json"))
    }
}
