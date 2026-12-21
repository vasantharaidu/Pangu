package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanguDeepLinkTest {
    @Test
    fun parsesGroupIdFromPanguJoinLink() {
        assertEquals("abc_123-XYZ", PanguDeepLink.groupIdFrom("pangu://join?groupId=abc_123-XYZ"))
    }

    @Test
    fun parsesGroupIdFromVerifiedHttpsJoinLink() {
        assertEquals(
            "abc_123-XYZ",
            PanguDeepLink.groupIdFrom("https://gen-lang-client-0094084672.web.app/join?groupId=abc_123-XYZ")
        )
        assertEquals(
            "abc_123-XYZ",
            PanguDeepLink.groupIdFrom("https://gen-lang-client-0094084672.web.app/join/?groupId=abc_123-XYZ")
        )
    }

    @Test
    fun parsesSecureInviteTokenFromHttpsLink() {
        val invite = PanguDeepLink.inviteFrom(
            "https://gen-lang-client-0094084672.web.app/join?groupId=abc_123&inviteToken=ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmno_123456"
        )
        assertEquals("abc_123", invite?.groupId)
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmno_123456", invite?.inviteToken)
    }

    @Test
    fun preservesLegacyLinksWithoutInviteToken() {
        val invite = PanguDeepLink.inviteFrom("pangu://join?groupId=abc_123")
        assertEquals("abc_123", invite?.groupId)
        assertNull(invite?.inviteToken)
    }

    @Test
    fun rejectsMalformedInviteTokenWithoutRejectingGroupLink() {
        val invite = PanguDeepLink.inviteFrom(
            "pangu://join?groupId=abc_123&inviteToken=short"
        )
        assertEquals("abc_123", invite?.groupId)
        assertNull(invite?.inviteToken)
    }

    @Test
    fun acceptsEncodedGroupId() {
        assertEquals("group_123", PanguDeepLink.groupIdFrom("pangu://join?groupId=group_123"))
    }

    @Test
    fun rejectsOtherSchemesAndHosts() {
        assertNull(PanguDeepLink.groupIdFrom("https://example.com/join?groupId=abc"))
        assertNull(PanguDeepLink.groupIdFrom("https://gen-lang-client-0094084672.web.app/other?groupId=abc"))
        assertNull(PanguDeepLink.groupIdFrom("pangu://other?groupId=abc"))
    }

    @Test
    fun rejectsMissingOrMalformedGroupIds() {
        assertNull(PanguDeepLink.groupIdFrom("pangu://join"))
        assertNull(PanguDeepLink.groupIdFrom("pangu://join?groupId=../private"))
    }

    @Test
    fun parsesManualJoinInputFromMessageOrRawId() {
        val fromMessage = PanguDeepLink.parseJoinInput(
            "Join my Pangu group! https://gen-lang-client-0094084672.web.app/join?groupId=trip_2026&inviteToken=ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmno_123456."
        )
        assertEquals("trip_2026", fromMessage?.groupId)
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmno_123456", fromMessage?.inviteToken)

        val fromRawId = PanguDeepLink.parseJoinInput("  velachery_flat-01  ")
        assertEquals("velachery_flat-01", fromRawId?.groupId)
        assertNull(fromRawId?.inviteToken)

        assertNull(PanguDeepLink.parseJoinInput("https://example.com/not-pangu?groupId=abc"))
        assertNull(PanguDeepLink.parseJoinInput("   "))
    }
}
