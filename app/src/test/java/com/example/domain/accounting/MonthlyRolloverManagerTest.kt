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
    fun `separates regular current-month spend from late entries and pending settlements`() {
        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "e_reg",
                cycleId = "2026-12",
                amountPaise = 120_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 60_000L, "bob" to 60_000L),
                isLateEntry = false
            ),
            ExpenseLedgerEntry(
                id = "e_late",
                cycleId = "2026-12",
                amountPaise = 40_000L,
                paidByMemberId = "bob",
                splitsPaise = mapOf("alice" to 20_000L, "bob" to 20_000L),
                isLateEntry = true
            )
        )
        val adjustments = listOf(
            LedgerAdjustmentEntry(
                id = "adj_late",
                cycleId = "2026-12",
                originalCycleId = "2026-11",
                type = "LATE_EXPENSE",
                memberDeltasPaise = mapOf("bob" to 20_000L, "alice" to -20_000L),
                idempotencyKey = "late:e_late"
            )
        )
        val settlements = listOf(
            SettlementLedgerEntry(
                id = "s_conf",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 40_000L,
                actualPaidPaise = 15_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "TXN-CONF"
            ),
            SettlementLedgerEntry(
                id = "s_pend_1",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 25_000L,
                actualPaidPaise = 25_000L,
                status = SettlementStatus.PENDING_CONFIRMATION,
                upiTxnId = "TXN-PEND"
            ),
            SettlementLedgerEntry(
                id = "s_pend_dup",
                cycleId = "2026-12",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 25_000L,
                actualPaidPaise = 25_000L,
                status = SettlementStatus.PENDING_CONFIRMATION,
                upiTxnId = "txn-pend"
            )
        )

        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = mapOf("alice" to 10_000L, "bob" to -10_000L),
            expenses = expenses,
            settlements = settlements,
            adjustments = adjustments
        )

        assertEquals(120_000L, summary.regularSpendPaise)
        assertEquals(40_000L, summary.lateSpendPaise)
        assertEquals(160_000L, summary.totalSpendPaise)
        assertEquals(15_000L, summary.totalConfirmedSettlementsPaise)
        assertEquals(25_000L, summary.totalPendingSettlementsPaise)

        summary.breakdowns.values.forEach { b ->
            val recomputed = b.openingPaise + b.paidInMonthPaise - b.shareInMonthPaise +
                b.settlementsPaidPaise - b.settlementsReceivedPaise + b.adjustmentsPaise
            assertEquals(recomputed, b.closingPaise)
        }
    }

    @Test
    fun `computeExpectedOpeningBalances chains carry-forward across closed cycles`() {
        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "e_oct",
                cycleId = "2026-10",
                amountPaise = 100_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 50_000L, "bob" to 50_000L)
            ),
            ExpenseLedgerEntry(
                id = "e_nov",
                cycleId = "2026-11",
                amountPaise = 60_000L,
                paidByMemberId = "bob",
                splitsPaise = mapOf("alice" to 30_000L, "bob" to 30_000L)
            )
        )
        val settlements = listOf(
            SettlementLedgerEntry(
                id = "s_oct",
                cycleId = "2026-10",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 50_000L,
                actualPaidPaise = 20_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "TXN-OCT-1"
            )
        )
        // Oct closing: alice = +30000, bob = -30000
        // Nov closing: alice = +30000 - 30000 = 0, bob = -30000 + 30000 = 0
        val expectedDecOpening = MonthlyRolloverManager.computeExpectedOpeningBalances(
            targetCycleId = "2026-12",
            closedCycles = listOf("2026-10", "2026-11"),
            storedOpeningsByCycle = mapOf("2026-10" to emptyMap(), "2026-11" to mapOf("alice" to 99_999L, "bob" to -99_999L)),
            memberIds = listOf("alice", "bob"),
            expenses = expenses,
            settlements = settlements
        )
        assertTrue(expectedDecOpening.isEmpty())
    }

    @Test
    fun `hasActiveCycleEntries allows revert when deleted late expense adjustments net to zero`() {
        val cancelledLateExpense = ExpenseLedgerEntry(
            id = "e_late_deleted",
            cycleId = "2027-01",
            amountPaise = 50_000L,
            paidByMemberId = "alice",
            splitsPaise = mapOf("alice" to 25_000L, "bob" to 25_000L),
            deleted = true,
            isLateEntry = true
        )
        val cancellingAdjustments = listOf(
            LedgerAdjustmentEntry(
                id = "adj_late",
                cycleId = "2027-01",
                originalCycleId = "2026-12",
                type = "LATE_EXPENSE",
                memberDeltasPaise = mapOf("alice" to 25_000L, "bob" to -25_000L),
                idempotencyKey = "late:e_late_deleted"
            ),
            LedgerAdjustmentEntry(
                id = "adj_rev",
                cycleId = "2027-01",
                originalCycleId = "2026-12",
                type = "EXPENSE_REVERSAL",
                memberDeltasPaise = mapOf("alice" to -25_000L, "bob" to 25_000L),
                idempotencyKey = "late:e_late_deleted:rev"
            )
        )
        assertFalse(
            MonthlyRolloverManager.hasActiveCycleEntries(
                cycleId = "2027-01",
                expenses = listOf(cancelledLateExpense),
                settlements = emptyList(),
                adjustments = cancellingAdjustments
            )
        )

        // Single unreversed EXPENSE_REVERSAL (e.g. reversing a closed Dec expense into Jan) MUST block revert
        assertTrue(
            MonthlyRolloverManager.hasActiveCycleEntries(
                cycleId = "2027-01",
                expenses = emptyList(),
                settlements = emptyList(),
                adjustments = listOf(cancellingAdjustments.last())
            )
        )
    }

    @Test
    fun `deleting a closed-cycle expense posts reversal in active cycle and zeroes carried balance`() {
        val wrongDecExpense = ExpenseLedgerEntry(
            id = "e_wrong_dec",
            cycleId = "2026-12",
            amountPaise = 100_000L,
            paidByMemberId = "alice",
            splitsPaise = mapOf("alice" to 50_000L, "bob" to 50_000L),
            deleted = false
        )
        val decSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = listOf(wrongDecExpense),
            settlements = emptyList()
        )
        assertEquals(mapOf("alice" to 50_000L, "bob" to -50_000L), decSummary.carryForwardBalancesPaise)

        val janReversal = LedgerAdjustmentEntry(
            id = "rev_del_e_wrong_dec",
            cycleId = "2027-01",
            originalCycleId = "2026-12",
            type = "EXPENSE_REVERSAL",
            memberDeltasPaise = mapOf("alice" to -50_000L, "bob" to 50_000L),
            idempotencyKey = "late-expense-delete:e_wrong_dec"
        )
        val janSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2027-01",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = decSummary.carryForwardBalancesPaise,
            expenses = listOf(wrongDecExpense),
            settlements = emptyList(),
            adjustments = listOf(janReversal)
        )
        assertEquals(0L, janSummary.closingBalancesPaise["alice"])
        assertEquals(0L, janSummary.closingBalancesPaise["bob"])
        assertTrue(janSummary.carryForwardBalancesPaise.isEmpty())
    }

    @Test
    fun `countActiveCycleEntries reports exact active expense settlement and net adjustment counts`() {
        val expenses = listOf(
            ExpenseLedgerEntry(
                id = "e1",
                cycleId = "2027-01",
                amountPaise = 20_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 10_000L, "bob" to 10_000L),
                deleted = false
            ),
            ExpenseLedgerEntry(
                id = "e_deleted",
                cycleId = "2027-01",
                amountPaise = 5_000L,
                paidByMemberId = "alice",
                splitsPaise = mapOf("alice" to 2_500L, "bob" to 2_500L),
                deleted = true
            )
        )
        val settlements = listOf(
            SettlementLedgerEntry(
                id = "s1",
                cycleId = "2027-01",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 10_000L,
                actualPaidPaise = 10_000L,
                status = SettlementStatus.CONFIRMED,
                upiTxnId = "TXN-1"
            ),
            SettlementLedgerEntry(
                id = "s_cancelled",
                cycleId = "2027-01",
                fromMemberId = "bob",
                toMemberId = "alice",
                expectedAmountPaise = 5_000L,
                actualPaidPaise = 5_000L,
                status = SettlementStatus.CANCELLED,
                upiTxnId = "TXN-CANCEL"
            )
        )
        val adjustments = listOf(
            LedgerAdjustmentEntry(
                id = "adj1",
                cycleId = "2027-01",
                originalCycleId = "2026-12",
                type = "EXPENSE_REVERSAL",
                memberDeltasPaise = mapOf("alice" to -30_000L, "bob" to 30_000L),
                idempotencyKey = "rev:dec:1"
            )
        )
        val counts = MonthlyRolloverManager.countActiveCycleEntries(
            cycleId = "2027-01",
            expenses = expenses,
            settlements = settlements,
            adjustments = adjustments
        )
        assertEquals(1, counts.expenseCount)
        assertEquals(1, counts.settlementCount)
        assertEquals(1, counts.netAdjustmentCount)
        assertEquals(3, counts.totalCount)
    }

    @Test
    fun `computeExpectedOpeningBalances recovers multi-month reversal chain cleanly into Feb`() {
        val decExp = ExpenseLedgerEntry(
            id = "e_dec_wrong",
            cycleId = "2026-12",
            amountPaise = 300_000L,
            paidByMemberId = "alice",
            splitsPaise = mapOf("alice" to 150_000L, "bob" to 150_000L)
        )
        val janReversal = LedgerAdjustmentEntry(
            id = "adj_jan_rev",
            cycleId = "2027-01",
            originalCycleId = "2026-12",
            type = "EXPENSE_REVERSAL",
            memberDeltasPaise = mapOf("alice" to -150_000L, "bob" to 150_000L),
            idempotencyKey = "rev:e_dec_wrong"
        )
        val expectedFebOpening = MonthlyRolloverManager.computeExpectedOpeningBalances(
            targetCycleId = "2027-02",
            closedCycles = listOf("2026-12", "2027-01"),
            storedOpeningsByCycle = emptyMap(),
            memberIds = listOf("alice", "bob"),
            expenses = listOf(decExp),
            settlements = emptyList(),
            adjustments = listOf(janReversal)
        )
        assertTrue(expectedFebOpening.isEmpty())
    }

    @Test
    fun `isFinalExpenseReversal distinguishes in-place edit from permanent delete or cross-cycle reversal`() {
        assertFalse(
            MonthlyRolloverManager.isFinalExpenseReversal(
                expenseId = "exp1",
                expenseCycleId = "2027-01",
                reversalId = "adj_edit_rev",
                reversalCycleId = "2027-01",
                reversalIdempotencyKey = "late-expense-reversal:exp1:aud1",
                sameSourceHasLateExpense = true
            )
        )
        assertTrue(
            MonthlyRolloverManager.isFinalExpenseReversal(
                expenseId = "exp1",
                expenseCycleId = "2026-12",
                reversalId = "adj_rev_closed",
                reversalCycleId = "2027-01",
                reversalIdempotencyKey = "late-expense-reversal:exp1:aud2",
                sameSourceHasLateExpense = true
            )
        )
        assertTrue(
            MonthlyRolloverManager.isFinalExpenseReversal(
                expenseId = "exp1",
                expenseCycleId = "2027-01",
                reversalId = "rev_del_exp1",
                reversalCycleId = "2027-01",
                reversalIdempotencyKey = "late-expense-delete:exp1:aud3",
                sameSourceHasLateExpense = true
            )
        )
    }

    @Test
    fun `moving EXPENSE_REVERSAL alongside target LATE_EXPENSE on revert nets to zero cleanly`() {
        val lateExp = ExpenseLedgerEntry(
            id = "e_late_jan",
            cycleId = "2027-01",
            amountPaise = 300_000L,
            paidByMemberId = "alice",
            splitsPaise = mapOf("alice" to 150_000L, "bob" to 150_000L),
            deleted = true,
            isLateEntry = true
        )
        val adjustments = listOf(
            LedgerAdjustmentEntry(
                id = "adj_late_jan",
                cycleId = "2027-01",
                originalCycleId = "2026-12",
                type = "LATE_EXPENSE",
                memberDeltasPaise = mapOf("alice" to 150_000L, "bob" to -150_000L),
                idempotencyKey = "late-expense:e_late_jan"
            ),
            LedgerAdjustmentEntry(
                id = "rev_del_e_late_jan",
                cycleId = "2027-01",
                originalCycleId = "2026-12",
                type = "EXPENSE_REVERSAL",
                memberDeltasPaise = mapOf("alice" to -150_000L, "bob" to 150_000L),
                idempotencyKey = "late-expense-delete:e_late_jan:aud"
            )
        )
        val summary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2027-01",
            memberIds = listOf("alice", "bob"),
            openingBalancesPaise = emptyMap(),
            expenses = listOf(lateExp),
            settlements = emptyList(),
            adjustments = adjustments
        )
        assertEquals(0L, summary.closingBalancesPaise["alice"])
        assertEquals(0L, summary.closingBalancesPaise["bob"])
        assertFalse(MonthlyRolloverManager.hasActiveCycleEntries("2027-01", listOf(lateExp), emptyList(), adjustments))
    }

    @Test
    fun `planRevertAdjustments deletes orphaned adjustments of already-deleted late expenses instead of leaking into targetCycle`() {
        val decisions = MonthlyRolloverManager.planRevertAdjustments(
            fromActiveCycleId = "2027-01",
            targetCycleId = "2026-12",
            preRevertExpenses = listOf(
                MonthlyRolloverManager.RevertExpenseSnapshot(
                    id = "exp_test_del",
                    cycleId = "2027-01",
                    originalCycleId = "2026-12",
                    deleted = true
                )
            ),
            migratedExpenseIds = emptySet(),
            adjustments = listOf(
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_orphan_late",
                    cycleId = "2027-01",
                    type = "LATE_EXPENSE",
                    sourceExpenseId = "exp_test_del",
                    memberDeltasPaise = mapOf("alice" to 250_000L, "bob" to -250_000L),
                    idempotencyKey = "late-expense:exp_test_del"
                )
            )
        )
        assertEquals(1, decisions.size)
        assertEquals(MonthlyRolloverManager.RevertAdjustmentDisposition.DELETE_ADJUSTMENT, decisions.first().disposition)
        assertFalse(decisions.first().markSourceExpenseDeleted)
    }

    @Test
    fun `planRevertAdjustments never marks active edited late expenses deleted and folds returned-home adjustments`() {
        val homeDecisions = MonthlyRolloverManager.planRevertAdjustments(
            fromActiveCycleId = "2027-01",
            targetCycleId = "2026-12",
            preRevertExpenses = listOf(
                MonthlyRolloverManager.RevertExpenseSnapshot(
                    id = "exp_edited_late",
                    cycleId = "2027-01",
                    originalCycleId = "2026-12",
                    deleted = false
                )
            ),
            migratedExpenseIds = setOf("exp_edited_late"),
            adjustments = listOf(
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_orig_late",
                    cycleId = "2027-01",
                    type = "LATE_EXPENSE",
                    sourceExpenseId = "exp_edited_late",
                    memberDeltasPaise = mapOf("alice" to 10_000L, "bob" to -10_000L),
                    idempotencyKey = "late-expense:exp_edited_late"
                ),
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_edit_rev",
                    cycleId = "2027-01",
                    type = "EXPENSE_REVERSAL",
                    sourceExpenseId = "exp_edited_late",
                    memberDeltasPaise = mapOf("alice" to -10_000L, "bob" to 10_000L),
                    idempotencyKey = "late-expense-reversal:exp_edited_late:aud1"
                ),
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_edit_new",
                    cycleId = "2027-01",
                    type = "LATE_EXPENSE",
                    sourceExpenseId = "exp_edited_late",
                    memberDeltasPaise = mapOf("alice" to 15_000L, "bob" to -15_000L),
                    idempotencyKey = "late-expense-revision:exp_edited_late:aud1"
                )
            )
        ).associateBy { it.adjustmentId }

        assertEquals(3, homeDecisions.size)
        homeDecisions.values.forEach { d ->
            assertEquals(MonthlyRolloverManager.RevertAdjustmentDisposition.DELETE_ADJUSTMENT, d.disposition)
            assertFalse(d.markSourceExpenseDeleted)
        }

        // If the expense belongs to an even earlier cycle (Nov 2026), keep adjustments moved to Dec 2026 and never delete expense
        val priorMonthDecisions = MonthlyRolloverManager.planRevertAdjustments(
            fromActiveCycleId = "2027-01",
            targetCycleId = "2026-12",
            preRevertExpenses = listOf(
                MonthlyRolloverManager.RevertExpenseSnapshot(
                    id = "exp_nov_late",
                    cycleId = "2027-01",
                    originalCycleId = "2026-11",
                    deleted = false
                )
            ),
            migratedExpenseIds = setOf("exp_nov_late"),
            adjustments = listOf(
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_nov_rev",
                    cycleId = "2027-01",
                    type = "EXPENSE_REVERSAL",
                    sourceExpenseId = "exp_nov_late",
                    memberDeltasPaise = mapOf("alice" to -10_000L, "bob" to 10_000L),
                    idempotencyKey = "late-expense-reversal:exp_nov_late:aud1"
                ),
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_nov_new",
                    cycleId = "2027-01",
                    type = "LATE_EXPENSE",
                    sourceExpenseId = "exp_nov_late",
                    memberDeltasPaise = mapOf("alice" to 15_000L, "bob" to -15_000L),
                    idempotencyKey = "late-expense-revision:exp_nov_late:aud1"
                )
            )
        )
        assertTrue(priorMonthDecisions.all {
            it.disposition == MonthlyRolloverManager.RevertAdjustmentDisposition.MOVE_TO_TARGET && !it.markSourceExpenseDeleted
        })
    }

    @Test
    fun `planRevertAdjustments preserves reversal when deleted expense has uncancelled adjustment in targetCycle`() {
        val decisions = MonthlyRolloverManager.planRevertAdjustments(
            fromActiveCycleId = "2027-01",
            targetCycleId = "2026-12",
            preRevertExpenses = listOf(
                MonthlyRolloverManager.RevertExpenseSnapshot(
                    id = "exp_dec_late",
                    cycleId = "2026-12",
                    originalCycleId = "2026-11",
                    deleted = true
                )
            ),
            migratedExpenseIds = emptySet(),
            adjustments = listOf(
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "adj_dec_late",
                    cycleId = "2026-12",
                    type = "LATE_EXPENSE",
                    sourceExpenseId = "exp_dec_late",
                    memberDeltasPaise = mapOf("alice" to 50_000L, "bob" to -50_000L),
                    idempotencyKey = "late-expense:exp_dec_late"
                ),
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = "rev_jan_del",
                    cycleId = "2027-01",
                    type = "EXPENSE_REVERSAL",
                    sourceExpenseId = "exp_dec_late",
                    memberDeltasPaise = mapOf("alice" to -50_000L, "bob" to 50_000L),
                    idempotencyKey = "late-expense-delete:exp_dec_late:aud"
                )
            )
        )
        assertEquals(1, decisions.size)
        assertEquals("rev_jan_del", decisions.first().adjustmentId)
        assertEquals(MonthlyRolloverManager.RevertAdjustmentDisposition.MOVE_TO_TARGET, decisions.first().disposition)
    }
}
