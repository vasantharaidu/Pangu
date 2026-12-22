package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanguIntentHelperTest {
    @Test
    fun inviteMessageRoundTripsThroughJoinParser() {
        val groupId = "grp_velachery-2026"
        val inviteLink = "https://gen-lang-client-0094084672.web.app/join?groupId=$groupId"
        val message = PanguIntentHelper.buildGroupInviteMessage("Velachery Flat", inviteLink)

        assertTrue(message.contains("Velachery Flat"))
        assertTrue(message.contains(inviteLink))
        assertTrue(message.contains("Groups → Join"))

        val parsed = PanguDeepLink.parseJoinInput(message)
        assertEquals(groupId, parsed?.groupId)
        assertNull(parsed?.inviteToken)
    }

    @Test
    fun normalizesIndianPhoneNumbers() {
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("9876543210"))
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("+91 98765-43210"))
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("09876543210"))
        assertNull(PanguIntentHelper.normalizeIndianPhone("12345"))
    }
}
