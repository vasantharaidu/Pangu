package com.example.export

import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.data.model.PanguGroup
import com.example.domain.accounting.MemberMonthlyBreakdown
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.PairwiseDebt
import com.example.ui.viewmodel.GroupDetailState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class PanguGroupEmailReportTest {

    private fun sampleDetail(): GroupDetailState {
        val members = mapOf(
            "m1" to GroupMember(memberId = "m1", name = "Asha", email = "asha@example.com", upiId = "asha@upi", active = true),
            "m2" to GroupMember(memberId = "m2", name = "Ravi", email = "ravi@example.com", upiId = "ravi@upi", active = true)
        )
        val group = PanguGroup(
            id = "g1",
            name = "Team / Lunch",
            currency = "INR",
            activeCycleId = "2026-12",
            members = members.mapValues { (_, m) ->
                mapOf(
                    "memberId" to m.memberId,
                    "name" to m.name,
                    "email" to m.email,
                    "upiId" to m.upiId,
                    "active" to m.active
                )
            }
        )
        val expenses = listOf(
            PanguExpense(
                id = "e1",
                cycleId = "2026-12",
                title = "Biryani Feast",
                category = "Food & Dining",
                amountPaise = 100000L,
                paidByMemberId = "m1",
                splitType = "EQUAL",
                splitsPaise = mapOf("m1" to 50000L, "m2" to 50000L),
                expenseDateMillis = 1764916200000L,
                deleted = false
            ),
            PanguExpense(
                id = "e2",
                cycleId = "2026-12",
                title = "Deleted Duplicate",
                category = "Other",
                amountPaise = 99900L,
                paidByMemberId = "m2",
                splitType = "EQUAL",
                splitsPaise = mapOf("m1" to 49950L, "m2" to 49950L),
                deleted = true
            )
        )
        val summary = MonthlyCycleSummary(
            cycleId = "2026-12",
            nextCycleId = "2027-01",
            openingBalancesPaise = mapOf("m1" to 0L, "m2" to 0L),
            closingBalancesPaise = mapOf("m1" to 50000L, "m2" to -50000L),
            carryForwardBalancesPaise = mapOf("m1" to 50000L, "m2" to -50000L),
            breakdowns = mapOf(
                "m1" to MemberMonthlyBreakdown(
                    memberId = "m1",
                    openingPaise = 0L,
                    paidInMonthPaise = 100000L,
                    shareInMonthPaise = 50000L,
                    settlementsPaidPaise = 0L,
                    settlementsReceivedPaise = 0L,
                    adjustmentsPaise = 0L,
                    closingPaise = 50000L
                ),
                "m2" to MemberMonthlyBreakdown(
                    memberId = "m2",
                    openingPaise = 0L,
                    paidInMonthPaise = 0L,
                    shareInMonthPaise = 50000L,
                    settlementsPaidPaise = 0L,
                    settlementsReceivedPaise = 0L,
                    adjustmentsPaise = 0L,
                    closingPaise = -50000L
                )
            ),
            totalSpendPaise = 100000L,
            regularSpendPaise = 100000L,
            lateSpendPaise = 0L,
            totalConfirmedSettlementsPaise = 0L,
            totalPendingSettlementsPaise = 0L,
            openingZeroSumPaise = 0L,
            closingZeroSumPaise = 0L
        )
        return GroupDetailState(
            group = group,
            viewingCycleId = "2026-12",
            availableCycles = listOf("2026-12"),
            expenses = expenses,
            cycleExpenses = expenses,
            settlements = emptyList(),
            cycleSettlements = emptyList(),
            adjustments = emptyList(),
            cycleAdjustments = emptyList(),
            messages = emptyList(),
            auditLogs = emptyList(),
            cycleSummary = summary,
            simplifiedDebts = listOf(PairwiseDebt(fromMemberId = "m2", toMemberId = "m1", amountPaise = 50000L)),
            autoRolloverPending = false
        )
    }

    @Test
    fun buildGroupEmailBody_containsCurrentMonthDataSettlementSuggestionsUpiAndAttachments() {
        val detail = sampleDetail()
        val subject = PanguReportExporter.buildGroupEmailSubject(detail)
        val body = PanguReportExporter.buildGroupEmailBody(detail, Date(1765000000000L))

        assertEquals("Pangu Monthly Report — Team / Lunch (Dec 2026)", subject)
        assertTrue(body.contains("QUICK SUMMARY (Dec 2026)"))
        assertTrue(body.contains("₹1,000.00"))
        assertTrue(body.contains("SUGGESTED SETTLEMENTS (Who Pays Whom)"))
        assertTrue(body.contains("Ravi  →  Asha : ₹500.00"))
        assertTrue(body.contains("UPI ID: asha@upi"))
        assertTrue(body.contains("Asha — Gets back ₹500.00"))
        assertTrue(body.contains("Ravi — Owes ₹500.00"))
        assertTrue(body.contains("Biryani Feast"))
        assertFalse(body.contains("Deleted Duplicate"))
        assertTrue(body.contains("Monthly Wrap Card (PNG"))
        assertTrue(body.contains("Excel Workbook (.xlsx)"))
        assertTrue(body.contains("Statement PDF (.pdf"))
        assertFalse(body.contains("ACTIVITY / AUDIT HISTORY"))
    }

    @Test
    fun wrapCardData_andFileName_matchSummaryAndSanitize() {
        val detail = sampleDetail()
        val data = MonthlyWrapImageGenerator.buildWrapCardData(
            groupName = detail.group.name,
            currencyCode = detail.group.currency,
            cycleId = detail.viewingCycleId,
            expenses = detail.cycleExpenses,
            members = detail.group.parsedMembers(),
            cycleSummary = detail.cycleSummary,
            simplifiedDebts = detail.simplifiedDebts
        )

        assertEquals(1, data.expenseCount)
        assertEquals(100000L, data.totalSpendPaise)
        assertEquals("Food & Dining", data.topCategory?.name)
        assertEquals(100, data.topCategory?.percent)
        assertEquals("Asha", data.topPayerName)
        assertEquals("Biryani Feast", data.biggestExpenseTitle)
        assertEquals(1, data.suggestedTransfers.size)
        assertEquals("Ravi", data.suggestedTransfers.first().fromName)
        assertEquals("Asha", data.suggestedTransfers.first().toName)
        assertEquals(50000L, data.suggestedTransfers.first().amountPaise)
        assertEquals("Pangu_Team_Lunch_2026-12_Wrap.png", MonthlyWrapImageGenerator.wrapFileName("Team / Lunch", "2026-12"))
    }
}
