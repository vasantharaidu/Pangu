package com.example.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify

/**
 * Comprehensive JUnit + Mockito test suite verifying MonthlyRolloverManager
 * exact Long-paise accounting, zero-sum double-entry invariants, year-boundary rollovers,
 * pending settlement exclusion, and audit callback verification.
 */
class MonthlyRolloverManagerTest {

    interface RolloverAuditSink {
        fun onCarryForwardPublished(
            fromCycleId: String,
            toCycleId: String,
            carryForwardPaise: Map<String, Long>,
            summaryBody: String
        )
    }


    @Test
    fun `late expense adjustment is posted to open month without changing original month`() {
        val adjustment = LedgerAdjustmentEntry(
            id = "adj_late_nov_expense_1",
            cycleId = "2026-12",
            originalCycleId = "2026-11",
            type = "LATE_EXPENSE",
            memberDeltasPaise = mapOf("alice" to 75_000L, "bob" to -75_000L),
            idempotencyKey = "late-expense:expense-1:revision-1"
        )
        val lateExpense = ExpenseLedgerEntry(
            id = "expense-1", cycleId = "2026-12", amountPaise = 150_000L,
            paidByMemberId = "alice", splitsPaise = mapOf("alice" to 75_000L, "bob" to 75_000L),
            isLateEntry = true
        )
        val decSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = listOf(lateExpense),
            settlements = emptyList(),
            adjustments = listOf(adjustment)
        )
        assertEquals(150_000L, decSummary.totalSpendPaise)
        assertEquals(75_000L, decSummary.closingBalancesPaise["alice"])
        assertEquals(-75_000L, decSummary.closingBalancesPaise["bob"])
        assertEquals(75_000L, decSummary.totalAdjustmentsPaise)
        assertEquals(0L, decSummary.closingZeroSumPaise)

        val novSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-11",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = emptyList(),
            settlements = emptyList(),
            adjustments = listOf(adjustment)
        )
        assertEquals(0L, novSummary.closingBalancesPaise["alice"])
        assertEquals(0L, novSummary.closingBalancesPaise["bob"])
    }

    @Test
    fun `duplicate adjustment idempotency keys are rejected`() {
        val adjustment = LedgerAdjustmentEntry(
            id = "adj_1",
            cycleId = "2026-12",
            originalCycleId = "2026-11",
            type = "LATE_EXPENSE",
            memberDeltasPaise = mapOf("alice" to 100L, "bob" to -100L),
            idempotencyKey = "same-key"
        )
        assertThrows(IllegalArgumentException::class.java) {
            MonthlyRolloverManager.computeCycleSummary(
                cycleId = "2026-12",
                memberIds = listOf("alice", "bob"),
                openingBalancesPaise = emptyMap(),
                expenses = emptyList(),
                settlements = emptyList(),
                adjustments = listOf(
                    adjustment,
                    adjustment.copy(id = "adj_2", cycleId = "2027-01")
                )
            )
        }
    }

    @Test
    fun `expense date resolves to original calendar month`() {
        val nov20 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 20, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals("2026-11", MonthlyRolloverManager.cycleIdFromEpochMillis(nov20.timeInMillis))
    }

    @Test
    fun `multi-member late adjustments and reversals remain zero sum`() {
        val adjustments = listOf(
            LedgerAdjustmentEntry(
                id = "late-entry",
                cycleId = "2026-12",
                originalCycleId = "2026-11",
                type = "LATE_EXPENSE",
                memberDeltasPaise = mapOf("alice" to 150_000L, "bob" to -50_000L, "cara" to -100_000L),
                idempotencyKey = "late-expense:one"
            ),
            LedgerAdjustmentEntry(
                id = "late-entry-reversal",
                cycleId = "2026-12",
                originalCycleId = "2026-11",
                type = "EXPENSE_REVERSAL",
                memberDeltasPaise = mapOf("alice" to -150_000L, "bob" to 50_000L, "cara" to 100_000L),
                idempotencyKey = "late-expense:one:reversal"
            )
        )
        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob", "cara"),
            openingBalancesPaise = emptyMap(),
            expenses = emptyList(),
            settlements = emptyList(),
            adjustments = adjustments
        )
        assertEquals(0L, summary.closingZeroSumPaise)
        assertEquals(0L, summary.closingBalancesPaise.values.sum())
        assertEquals(0L, summary.closingBalancesPaise["alice"])
        assertEquals(0L, summary.closingBalancesPaise["bob"])
        assertEquals(0L, summary.closingBalancesPaise["cara"])
    }

    @Test
    fun `cycle ID navigation handles year rollover cleanly`() {
        assertEquals("2027-01", MonthlyRolloverManager.nextCycleId("2026-12"))
        assertEquals("2026-02", MonthlyRolloverManager.nextCycleId("2026-01"))
        assertEquals("2025-12", MonthlyRolloverManager.previousCycleId("2026-01"))
        assertEquals("Dec 2026", MonthlyRolloverManager.formatCycleLabel("2026-12"))
        assertEquals("Jan 2027", MonthlyRolloverManager.formatCycleLabel("2027-01"))
    }

    @Test
    fun `shouldAutoRollover triggers only when active cycle is strictly in past and unclosed`() {
        assertTrue(
            MonthlyRolloverManager.shouldAutoRollover(
                activeCycleId = "2026-11",
                currentCalendarCycleId = "2026-12",
                closedCycles = emptyList()
            )
        )
        assertFalse(
            MonthlyRolloverManager.shouldAutoRollover(
                activeCycleId = "2026-12",
                currentCalendarCycleId = "2026-12",
                closedCycles = emptyList()
            )
        )
        assertFalse(
            MonthlyRolloverManager.shouldAutoRollover(
                activeCycleId = "2026-11",
                currentCalendarCycleId = "2026-12",
                closedCycles = listOf("2026-11")
            )
        )
    }

    @Test
    fun `closing balance formula preserves exact paise and zero-sum across non-divisible splits`() {
        // ₹100.00 split 3 ways = 3334 + 3333 + 3333 paise (zero rounding loss!)
        val split100 = PaiseFormatter.splitEqually(10_000L, listOf("alice", "bob", "charlie"))
        assertEquals(10_000L, split100.values.sum())
        assertEquals(3334L, split100["alice"])
        assertEquals(3333L, split100["bob"])
        assertEquals(3333L, split100["charlie"])

        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "e1",
                cycleId = "2026-12",
                amountPaise = 10_000L,
                paidByMemberId = "alice",
                splitsPaise = split100
            ),
            ExpenseLedgerEntry(
                id = "e2",
                cycleId = "2026-12",
                amountPaise = 45_050L, // ₹450.50
                paidByMemberId = "bob",
                splitsPaise = mapOf("alice" to 15_017L, "bob" to 15_017L, "charlie" to 15_016L)
            )
        )

        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob", "charlie"),
            openingBalancesPaise = mapOf("alice" to 25_000L, "bob" to -10_000L, "charlie" to -15_000L),
            expenses = expenses,
            settlements = emptyList()
        )

        // Verify opening & closing zero-sum invariant
        assertEquals(0L, summary.openingZeroSumPaise)
        assertEquals(0L, summary.closingZeroSumPaise)
        assertEquals(0L, summary.carryForwardBalancesPaise.values.sum())

        // Alice: +25000 (open) + 10000 (paid) - (3334 + 15017) (share) = +16649 paise
        assertEquals(16_649L, summary.closingBalancesPaise["alice"])
        // Bob: -10000 (open) + 45050 (paid) - (3333 + 15017) (share) = +16700 paise
        assertEquals(16_700L, summary.closingBalancesPaise["bob"])
        // Charlie: -15000 (open) + 0 (paid) - (3333 + 15016) (share) = -33349 paise
        assertEquals(-33_349L, summary.closingBalancesPaise["charlie"])
        assertEquals(55_050L, summary.totalSpendPaise)
    }

    @Test
    fun `pending and cancelled settlements plus deleted expenses are strictly excluded from closing balances`() {
        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "e_active",
                cycleId = "2026-12",
                amountPaise = 200_000L, // ₹2,000.00
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 100_000L, "bob" to 100_000L),
                deleted = false
            ),
            ExpenseLedgerEntry(
                id = "e_deleted",
                cycleId = "2026-12",
                amountPaise = 999_900L,
                paidByMemberId = "bob",
                splitsPaise = mapOf("alice" to 499_950L, "bob" to 499_950L),
                deleted = true
            )
        )

        val settlements = listOf(
            // Confirmed deficit settlement (Bob pays ₹800 instead of ₹1,000) -> leaves ₹200 deficit
            SettlementLedgerEntry(
                id = "s_confirmed",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 100_000L,
                actualPaidPaise = 80_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "TXN-1001"
            ),
            // Duplicate confirmed txn ID -> MUST be deduplicated defensively
            SettlementLedgerEntry(
                id = "s_duplicate",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 100_000L,
                actualPaidPaise = 80_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "txn-1001"
            ),
            // Pending UPI settlement -> MUST NOT credit balances until confirmed!
            SettlementLedgerEntry(
                id = "s_pending",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 20_000L,
                actualPaidPaise = 20_000L,
                status = SettlementStatus.PENDING_CONFIRMATION,
                upiTxnId = "TXN-PENDING-2"
            ),
            // Cancelled settlement -> MUST NOT affect balances
            SettlementLedgerEntry(
                id = "s_cancelled",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 50_000L,
                actualPaidPaise = 50_000L,
                status = SettlementStatus.CANCELLED,
                upiTxnId = "TXN-CANCEL-3"
            )
        )

        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = expenses,
            settlements = settlements
        )

        // Alice closing = 0 + 200000 - 100000 + 0 - 80000 = +20000 (+₹200.00)
        // Bob closing = 0 + 0 - 100000 + 80000 - 0 = -20000 (-₹200.00 deficit carries forward!)
        assertEquals(20_000L, summary.closingBalancesPaise["alice"])
        assertEquals(-20_000L, summary.closingBalancesPaise["bob"])
        assertEquals(80_000L, summary.totalConfirmedSettlementsPaise)
        assertEquals(0L, summary.closingZeroSumPaise)
    }

    @Test
    fun `excess settlement carries forward as advance credit into next month opening balances`() {
        // Month 1 (2026-12): Bob owes ₹500 (50000p), pays ₹650 (65000p) -> +₹150 advance credit!
        val decSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = listOf(
                ExpenseLedgerEntry(
                    id = "e1",
                    cycleId = "2026-12",
                    amountPaise = 100_000L,
                    paidByMemberId = "alice",
                    splitsPaise = mapOf("alice" to 50_000L, "bob" to 50_000L)
                )
            ),
            settlements = listOf(
                SettlementLedgerEntry(
                    id = "s1",
                    cycleId = "2026-12",
                    fromMemberId = "bob",
                    toMemberId = "alice",
                    expectedAmountPaise = 50_000L,
                    actualPaidPaise = 65_000L,
                    status = SettlementStatus.CONFIRMED,
                    upiTxnId = "TXN-EXCESS-99"
                )
            )
        )

        assertEquals(15_000L, decSummary.carryForwardBalancesPaise["bob"]) // +₹150 advance credit
        assertEquals(-15_000L, decSummary.carryForwardBalancesPaise["alice"])
        assertEquals("2027-01", decSummary.nextCycleId)

        // Month 2 (2027-01): Seed with Month 1 carry-forward and add ₹300 expense paid by Alice (split 150 each)
        val janSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2027-01",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = decSummary.carryForwardBalancesPaise,
            expenses = listOf(
                ExpenseLedgerEntry(
                    id = "e2",
                    cycleId = "2027-01",
                    amountPaise = 30_000L,
                    paidByMemberId = "alice",
                    splitsPaise = mapOf("alice" to 15_000L, "bob" to 15_000L)
                )
            ),
            settlements = emptyList()
        )

        // Bob's +₹150 advance credit exactly offsets his ₹150 Jan share -> ₹0.00 closing!
        assertEquals(0L, janSummary.closingBalancesPaise["bob"])
        assertEquals(0L, janSummary.closingBalancesPaise["alice"])
        assertTrue(janSummary.carryForwardBalancesPaise.isEmpty())
        assertEquals(0L, janSummary.closingZeroSumPaise)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `non-zero-sum opening balances throw IllegalArgumentException`() {
        MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = mapOf("alice" to 10_000L, "bob" to -9_999L), // 1 paise imbalance!
            expenses = emptyList(),
            settlements = emptyList()
        )
    }

    @Test
    fun `mockito verifies carry-forward rollover summary publication with exact zero-sum payload`() {
        val auditSink = mock(RolloverAuditSink::class.java)

        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("u1", "u2"),
            openingBalancesPaise = emptyMap(),
            expenses = listOf(
                ExpenseLedgerEntry(
                    id = "e1",
                    cycleId = "2026-12",
                    amountPaise = 75_500L,
                    paidByMemberId = "u1",
                    splitsPaise = mapOf("u1" to 37_750L, "u2" to 37_750L)
                )
            ),
            settlements = emptyList()
        )
        val body = MonthlyRolloverManager.buildCarryForwardSummaryBody(
            summary = summary,
            memberNames = mapOf("u1" to "Ananya", "u2" to "Karthik")
        )

        auditSink.onCarryForwardPublished(
            fromCycleId = summary.cycleId,
            toCycleId = summary.nextCycleId,
            carryForwardPaise = summary.carryForwardBalancesPaise,
            summaryBody = body
        )

        verify(auditSink, times(1)).onCarryForwardPublished(
            "2026-12",
            "2027-01",
            mapOf("u1" to 37_750L, "u2" to -37_750L),
            body
        )
        assertTrue(body.contains("Zero-Sum Verified (Σ = ₹0.00)"))
        assertTrue(body.contains("Ananya: +₹377.50 (advance credit)"))
        assertTrue(body.contains("Karthik: -₹377.50 (payable deficit)"))
    }

    @Test
    fun `late expense after settled month carries only revised per member residual into next month`() {
        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "nov-original",
                cycleId = "2026-11",
                amountPaise = 100_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 50_000L, "bob" to 50_000L)
            ),
            ExpenseLedgerEntry(
                id = "nov-late",
                cycleId = "2026-12",
                originalCycleId = "2026-11",
                amountPaise = 20_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 10_000L, "bob" to 10_000L),
                isLateEntry = true
            ),
            ExpenseLedgerEntry(
                id = "dec-current",
                cycleId = "2026-12",
                amountPaise = 30_000L,
                paidByMemberId = "bob",
                splitsPaise = mapOf("alice" to 15_000L, "bob" to 15_000L)
            )
        )
        val settlements = listOf(
            SettlementLedgerEntry(
                id = "nov-settlement",
                cycleId = "2026-11",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 50_000L,
                actualPaidPaise = 50_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "NOV-SETTLED"
            )
        )

        val summaries = MonthlyRolloverManager.computeCascadedCycleSummaries(
            cycleIds = listOf("2026-11", "2026-12"),
            memberIds = listOf("alice", "bob"),
            openingBalancesByCycle = emptyMap(),
            expenses = expenses,
            settlements = settlements
        )

        val november = summaries.getValue("2026-11")
        assertEquals(10_000L, november.closingBalancesPaise["alice"])
        assertEquals(-10_000L, november.closingBalancesPaise["bob"])
        assertEquals(0L, november.closingZeroSumPaise)

        val december = summaries.getValue("2026-12")
        assertEquals(-5_000L, december.closingBalancesPaise["alice"])
        assertEquals(5_000L, december.closingBalancesPaise["bob"])
        assertEquals(0L, december.closingZeroSumPaise)
        assertEquals(10_000L, december.openingBalancesPaise["alice"])
        assertEquals(-10_000L, december.openingBalancesPaise["bob"])
    }

    @Test
    fun `fully settled historical month carries zero when no late activity exists`() {
        val summary = MonthlyRolloverManager.computeCascadedCycleSummaries(
            cycleIds = listOf("2026-11", "2026-12"),
            memberIds = listOf("alice", "bob"),
            openingBalancesByCycle = emptyMap(),
            expenses = listOf(
                ExpenseLedgerEntry(
                    id = "nov-expense",
                    cycleId = "2026-11",
                    amountPaise = 100_000L,
                    paidByMemberId = "alice",
                    splitsPaise = mapOf("alice" to 50_000L, "bob" to 50_000L)
                )
            ),
            settlements = listOf(
                SettlementLedgerEntry(
                    id = "nov-paid",
                    cycleId = "2026-11",
                    fromMemberId = "bob",
                    toMemberId = "alice",
                    expectedAmountPaise = 50_000L,
                    actualPaidPaise = 50_000L,
                    status = SettlementStatus.CONFIRMED,
                    upiTxnId = "NOV-FULL"
                )
            )
        )
        assertTrue(summary.getValue("2026-11").carryForwardBalancesPaise.isEmpty())
        assertEquals(0L, summary.getValue("2026-12").openingBalancesPaise.values.sum())
    }

}
