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
}
