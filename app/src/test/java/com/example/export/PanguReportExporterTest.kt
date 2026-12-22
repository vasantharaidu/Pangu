package com.example.export

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanguReportExporterTest {

    @Test
    fun postedExpenseTotalsIncludeLateEntriesButExcludeDeletedExpenses() {
        val expenses = listOf(
            com.example.data.model.PanguExpense(amountPaise = 10_000L),
            com.example.data.model.PanguExpense(amountPaise = 5_000L, isLateEntry = true),
            com.example.data.model.PanguExpense(amountPaise = 99_000L, deleted = true)
        )
        assertEquals(15_000L, PanguReportExporter.postedExpenseTotalPaise(expenses))
        assertEquals(5_000L, PanguReportExporter.lateExpenseTotalPaise(expenses))
    }

    @Test
    fun createsExcelWorkbookWithNumericCellsAndEscapedText() {
        val bytes = PanguReportExporter.buildXlsx(
            listOf(
                listOf("Member", "Closing Balance (Paise)"),
                listOf("A&B", "12500")
            )
        )
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet.contains("A&amp;B"))
        assertTrue(sheet.contains("<c r=\"B2\"><v>12500</v></c>"))
    }

    @Test
    fun csvAndXlsxExcludePendingSettlementsAndShowExactReconciliation() {
        val group = com.example.data.model.PanguGroup(
            id = "g1",
            name = "Flat 402",
            activeCycleId = "2026-12",
            closedCycles = listOf("2026-11"),
            members = mapOf(
                "m1" to mapOf("name" to "Ananya", "active" to true),
                "m2" to mapOf("name" to "Karthik", "active" to true)
            ),
            openingBalancesByCycle = mapOf(
                "2026-12" to mapOf("m1" to 10_000L, "m2" to -10_000L)
            )
        )
        val regularExpense = com.example.data.model.PanguExpense(
            id = "e1",
            cycleId = "2026-12",
            originalCycleId = "2026-12",
            title = "Groceries",
            category = "Food",
            amountPaise = 20_005L, // ₹200.05
            paidByMemberId = "m1",
            splitsPaise = mapOf("m1" to 10_003L, "m2" to 10_002L),
            isLateEntry = false
        )
        val lateExpense = com.example.data.model.PanguExpense(
            id = "e2",
            cycleId = "2026-12",
            originalCycleId = "2026-11",
            title = "Late EB Bill",
            category = "Utilities",
            amountPaise = 5_000L,
            paidByMemberId = "m2",
            splitsPaise = mapOf("m1" to 2_500L, "m2" to 2_500L),
            isLateEntry = true
        )
        val lateAdj = com.example.data.model.PanguLedgerAdjustment(
            id = "adj1",
            cycleId = "2026-12",
            originalCycleId = "2026-11",
            type = "LATE_EXPENSE",
            sourceExpenseId = "e2",
            amountPaise = 5_000L,
            memberDeltasPaise = mapOf("m1" to -2_500L, "m2" to 2_500L),
            idempotencyKey = "late:e2",
            reason = "Late November EB bill"
        )
        val settlements = listOf(
            com.example.data.model.PanguSettlement(
                id = "s1",
                cycleId = "2026-12",
                fromMemberId = "m2",
                toMemberId = "m1",
                expectedAmountPaise = 10_000L,
                actualPaidPaise = 7_550L,
                status = "CONFIRMED",
                upiTxnId = "TXN-1"
            ),
            com.example.data.model.PanguSettlement(
                id = "s2",
                cycleId = "2026-12",
                fromMemberId = "m2",
                toMemberId = "m1",
                expectedAmountPaise = 5_000L,
                actualPaidPaise = 5_000L,
                status = "PENDING_CONFIRMATION",
                upiTxnId = "TXN-2"
            ),
            com.example.data.model.PanguSettlement(
                id = "s3",
                cycleId = "2026-12",
                fromMemberId = "m2",
                toMemberId = "m1",
                expectedAmountPaise = 3_000L,
                actualPaidPaise = 3_000L,
                status = "CANCELLED",
                upiTxnId = "TXN-3"
            )
        )
        val summary = com.example.domain.accounting.MonthlyRolloverManager.computeCycleSummary(
            cycleId = "2026-12",
            memberIds = listOf("m1", "m2"),
            openingBalancesPaise = mapOf("m1" to 10_000L, "m2" to -10_000L),
            expenses = listOf(regularExpense.toLedgerEntry(), lateExpense.toLedgerEntry()),
            settlements = settlements.map { it.toLedgerEntry() },
            adjustments = listOf(lateAdj.toLedgerEntry())
        )
        val detail = com.example.ui.viewmodel.GroupDetailState(
            group = group,
            viewingCycleId = "2026-12",
            availableCycles = listOf("2026-12", "2026-11"),
            expenses = listOf(regularExpense, lateExpense),
            cycleExpenses = listOf(regularExpense, lateExpense),
            settlements = settlements,
            cycleSettlements = settlements,
            adjustments = listOf(lateAdj),
            cycleAdjustments = listOf(lateAdj),
            messages = emptyList(),
            auditLogs = emptyList(),
            cycleSummary = summary,
            simplifiedDebts = emptyList(),
            autoRolloverPending = false
        )

        val groupWithUpi = group.copy(
            members = mapOf(
                "m1" to mapOf("name" to "Ananya", "active" to true, "upiId" to "ananya@upi"),
                "m2" to mapOf("name" to "Karthik", "active" to true, "upiId" to "karthik@upi")
            )
        )
        val detailWithUpi = detail.copy(group = groupWithUpi)

        val csv = PanguReportExporter.buildCsv(detailWithUpi)
        assertTrue(csv.contains("\"Confirmed settlements (Paise)\",\"7550\""))
        assertTrue(csv.contains("\"Pending settlements excluded (Paise)\",\"5000\""))
        assertTrue(csv.contains("\"Late Expense Impact (Paise)\""))
        assertTrue(csv.contains("Ananya=-2500; Karthik=2500"))
        assertTrue(csv.contains("\"WHO PAYS WHOM (SUGGESTED SETTLEMENTS)\""))
        assertTrue(csv.contains("\"Karthik\",\"Ananya\",\"9952\",\"ananya@upi\""))

        val xlsxBytes = PanguReportExporter.buildXlsx(detailWithUpi)
        val sheets = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                sheets[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        val ledgerXml = sheets["xl/worksheets/sheet1.xml"].orEmpty()
        val summaryXml = sheets["xl/worksheets/sheet2.xml"].orEmpty()
        val adjustmentsXml = sheets["xl/worksheets/sheet8.xml"].orEmpty()
        val whoPaysWhomXml = sheets["xl/worksheets/sheet10.xml"].orEmpty()
        val workbookXml = sheets["xl/workbook.xml"].orEmpty()

        // Exact BigDecimal value and confirmed-only settlement total (75.50, NOT 155.50!)
        assertTrue(ledgerXml.contains("<v>75.50</v>"))
        assertTrue(ledgerXml.contains("<v>200.05</v>"))
        assertTrue(summaryXml.contains("<v>75.50</v>"))
        assertTrue(summaryXml.contains("<v>50.00</v>"))
        // Display names instead of raw IDs in Adjustments sheet
        assertTrue(adjustmentsXml.contains("Ananya=-₹25.00; Karthik=+₹25.00"))
        // Numeric balance impact cell on Expense Ledger (not inlineStr text)
        assertTrue(ledgerXml.contains("<v>100.02</v>"))
        assertTrue(ledgerXml.contains("<v>-100.02</v>"))
        // Who Pays Whom in Ledger, Summary, and dedicated sheet 10
        assertTrue(workbookXml.contains("name=\"Who Pays Whom\""))
        assertTrue(ledgerXml.contains("WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"))
        assertTrue(summaryXml.contains("WHO PAYS WHOM (SUGGESTED SETTLEMENTS)"))
        assertTrue(whoPaysWhomXml.contains("<v>99.52</v>"))
        assertTrue(whoPaysWhomXml.contains("ananya@upi"))
    }
}
