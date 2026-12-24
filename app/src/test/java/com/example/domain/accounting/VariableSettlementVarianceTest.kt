package com.example.domain.accounting

import com.example.util.PanguIntentHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify

/**
 * Comprehensive JUnit + Mockito test suite for variable UPI settlement variance math
 * (Exact / Deficit / Excess), exact Long paise formatting/parsing, duplicate transaction
 * protection, pairwise debt simplification, and +91 Indian WhatsApp phone normalization.
 */
class VariableSettlementVarianceTest {

    interface SettlementLedgerGateway {
        fun creditConfirmedSettlement(upiTxnId: String, actualPaidPaise: Long)
    }

    @Test
    fun `exact settlement variance produces zero remaining and exact banner text`() {
        val result = SettlementEngine.computeSettlementVariance(
            expectedAmountPaise = 125_050L, // ₹1,250.50
            actualPaidPaise = 125_050L
        )
        assertEquals(0L, result.variancePaise)
        assertEquals(SettlementVarianceType.EXACT, result.varianceType)
        assertEquals("Exact Settlement (₹0.00 remaining)", result.previewBannerText)
    }

    @Test
    fun `deficit settlement variance computes exact negative paise and carry-forward banner`() {
        val result = SettlementEngine.computeSettlementVariance(
            expectedAmountPaise = 150_000L, // ₹1,500.00
            actualPaidPaise = 100_075L      // ₹1,000.75
        )
        assertEquals(-49_925L, result.variancePaise)
        assertEquals(SettlementVarianceType.DEFICIT, result.varianceType)
        assertEquals(
            "Deficit of ₹499.25 — carries forward as payable to next month",
            result.previewBannerText
        )
    }

    @Test
    fun `excess settlement variance computes exact positive paise and advance credit banner`() {
        val result = SettlementEngine.computeSettlementVariance(
            expectedAmountPaise = 42_500L, // ₹425.00
            actualPaidPaise = 50_000L      // ₹500.00
        )
        assertEquals(7_500L, result.variancePaise)
        assertEquals(SettlementVarianceType.EXCESS, result.varianceType)
        assertEquals(
            "Excess of +₹75.00 — carries forward as advance credit to next month",
            result.previewBannerText
        )
    }

    @Test
    fun `paise formatter and parser avoid floating point precision errors`() {
        // Classic IEEE-754 traps: 19.99, 0.1 + 0.2, 123456.78
        assertEquals(1_999L, PaiseFormatter.parseRupeesToPaise("19.99"))
        assertEquals(30L, PaiseFormatter.parseRupeesToPaise("0.30"))
        assertEquals(12_345_678L, PaiseFormatter.parseRupeesToPaise("₹1,23,456.78"))
        assertEquals("₹1,23,456.78", PaiseFormatter.formatInr(12_345_678L))
        assertEquals("+₹1,23,456.78", PaiseFormatter.formatInr(12_345_678L, showPlusSign = true))
        assertEquals("-₹500.05", PaiseFormatter.formatInr(-50_005L))
        assertEquals("1250.50", PaiseFormatter.formatUpiDecimal(125_050L))
        assertNull(PaiseFormatter.parseRupeesToPaise("-10.00"))
        assertNull(PaiseFormatter.parseRupeesToPaise("abc"))
    }

    @Test
    fun `debt simplification produces minimal exact transfers preserving zero-sum`() {
        val balances = mapOf(
            "ananya" to 120_000L,  // +₹1,200.00
            "karthik" to -70_000L, // -₹700.00
            "priya" to -50_000L    // -₹500.00
        )
        val debts = SettlementEngine.simplifyDebts(balances)
        assertEquals(2, debts.size)
        assertEquals(PairwiseDebt("karthik", "ananya", 70_000L), debts[0])
        assertEquals(PairwiseDebt("priya", "ananya", 50_000L), debts[1])
        assertEquals(120_000L, debts.sumOf { it.amountPaise })
    }

    @Test
    fun `debt simplification cancels exact 1-to-1 pairs before greedy splitting`() {
        val balances = mapOf(
            "creditorA" to 50_000L,
            "creditorB" to 40_000L,
            "debtorX" to -40_000L,
            "debtorY" to -30_000L,
            "debtorZ" to -20_000L
        )
        val debts = SettlementEngine.simplifyDebts(balances)
        assertEquals(3, debts.size)
        assertEquals(PairwiseDebt("debtorX", "creditorB", 40_000L), debts[0])
        assertEquals(PairwiseDebt("debtorY", "creditorA", 30_000L), debts[1])
        assertEquals(PairwiseDebt("debtorZ", "creditorA", 20_000L), debts[2])
        assertEquals(90_000L, debts.sumOf { it.amountPaise })
    }

    @Test
    fun `mockito verifies duplicate upiTxnId blocks double-crediting settlements`() {
        val gateway = mock(SettlementLedgerGateway::class.java)
        val processed = mutableSetOf("PGU-998877")

        // First attempt with new txn ID succeeds
        val newTxn = "PGU-112233"
        assertFalse(SettlementEngine.isDuplicateTransaction(newTxn, processed))
        if (!SettlementEngine.isDuplicateTransaction(newTxn, processed)) {
            processed.add(newTxn)
            gateway.creditConfirmedSettlement(newTxn, 50_000L)
        }

        // Replay attempt (case-insensitive) is blocked!
        val replayTxn = "pgu-112233"
        assertTrue(SettlementEngine.isDuplicateTransaction(replayTxn, processed))
        if (!SettlementEngine.isDuplicateTransaction(replayTxn, processed)) {
            gateway.creditConfirmedSettlement(replayTxn, 50_000L)
        }

        verify(gateway, times(1)).creditConfirmedSettlement("PGU-112233", 50_000L)
        verify(gateway, never()).creditConfirmedSettlement("pgu-112233", 50_000L)
    }

    @Test
    fun `indian phone normalization formats +91 numbers and builds structured WhatsApp nudge`() {
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("9876543210"))
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("+91 98765-43210"))
        assertEquals("919876543210", PanguIntentHelper.normalizeIndianPhone("09876543210"))
        assertEquals("+91 98765 43210", PanguIntentHelper.formatDisplayIndianPhone("9876543210"))
        assertNull(PanguIntentHelper.normalizeIndianPhone("12345"))

        val text = PanguIntentHelper.buildWhatsAppReminderText(
            groupName = "Adyar Flatmates",
            cycleId = "2026-12",
            debtorName = "Karthik",
            receiverName = "Ananya",
            carriedForwardPaise = -20_000L,
            currentMonthDeltaPaise = -30_000L,
            netPayablePaise = 50_000L,
            receiverUpiId = "ananya@oksbi"
        )
        assertTrue(text.contains("Adyar Flatmates"))
        assertTrue(text.contains("Dec 2026 (2026-12)"))
        assertTrue(text.contains("-₹200.00"))
        assertTrue(text.contains("₹500.00"))
        assertTrue(text.contains("ananya@oksbi"))
    }
}
