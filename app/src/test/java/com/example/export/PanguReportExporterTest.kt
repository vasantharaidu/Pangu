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
}
