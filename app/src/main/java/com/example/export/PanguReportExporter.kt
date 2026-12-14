package com.example.export

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.model.PanguExpense
import com.example.data.model.PanguLedgerAdjustment
import com.example.data.model.PanguSettlement
import com.example.domain.accounting.PaiseFormatter
import com.example.ui.viewmodel.GroupDetailState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Free on-device exports. CSV is UTF-8 with BOM and opens directly in Excel.
 * PDF is generated with Android PdfDocument; no paid service or server is required.
 */
object PanguReportExporter {

    fun exportExcelCsv(context: Context, detail: GroupDetailState): Uri {
        val csv = buildCsv(detail)
        return saveToDownloads(
            context = context,
            fileName = fileBaseName(detail) + ".csv",
            mimeType = "text/csv",
            bytes = ("\uFEFF" + csv).toByteArray(Charsets.UTF_8)
        )
    }

    fun exportExcelXlsx(context: Context, detail: GroupDetailState): Uri {
        val bytes = buildXlsx(buildRows(detail))
        return saveToDownloads(
            context = context,
            fileName = fileBaseName(detail) + ".xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            bytes = bytes
        )
    }

    fun exportPdf(context: Context, detail: GroupDetailState): Uri {
        val document = PdfDocument()
        val paint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 9f
            isAntiAlias = true
        }
        val titlePaint = Paint(paint).apply {
            textSize = 15f
            isFakeBoldText = true
        }
        val lines = buildReportLines(detail)
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val lineHeight = 15f
        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        )
        var y = 48f

        fun nextPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            y = 48f
        }

        page.canvas.drawText("Pangu Financial Report", margin, y, titlePaint)
        y += 24f
        page.canvas.drawText(
            "${detail.group.name} • ${detail.viewingCycleId}",
            margin,
            y,
            paint
        )
        y += 24f

        lines.forEach { line ->
            val wrapped = wrapLine(line, 92)
            wrapped.forEach { part ->
                if (y > pageHeight - margin) nextPage()
                page.canvas.drawText(part, margin, y, paint)
                y += lineHeight
            }
        }
        document.finishPage(page)

        val output = java.io.ByteArrayOutputStream()
        document.writeTo(output)
        document.close()
        return saveToDownloads(
            context = context,
            fileName = fileBaseName(detail) + ".pdf",
            mimeType = "application/pdf",
            bytes = output.toByteArray()
        )
    }

    internal fun buildCsv(detail: GroupDetailState): String =
        buildRows(detail).joinToString("\n") { row -> row.joinToString(",") { csvEscape(it) } }

    private fun buildRows(detail: GroupDetailState): List<List<String>> =
        buildList {
            add(listOf("Pangu Financial Report"))
            add(listOf("Group", detail.group.name))
            add(listOf("Cycle", detail.viewingCycleId))
            add(emptyList())
            add(listOf(
                "Member", "Opening Balance (Paise)", "Paid (Paise)", "Actual Share (Paise)",
                "Settlements Paid (Paise)", "Settlements Received (Paise)",
                "Adjustments (Paise)", "Amount Owed (Paise)", "Amount Receivable (Paise)",
                "Outstanding (Paise)", "Closing Balance (Paise)"
            ))
            val names = detail.group.memberNamesMap()
            detail.cycleSummary.breakdowns.values.forEach { row ->
                add(listOf(
                    names[row.memberId] ?: row.memberId,
                    row.openingPaise.toString(),
                    row.paidInMonthPaise.toString(),
                    row.shareInMonthPaise.toString(),
                    row.settlementsPaidPaise.toString(),
                    row.settlementsReceivedPaise.toString(),
                    row.adjustmentsPaise.toString(),
                    if (row.closingPaise < 0L) (-row.closingPaise).toString() else "0",
                    if (row.closingPaise > 0L) row.closingPaise.toString() else "0",
                    kotlin.math.abs(row.closingPaise).toString(),
                    row.closingPaise.toString()
                ))
            }
            add(emptyList())
            add(listOf("CATEGORY SUMMARY"))
            add(listOf("Category", "Total Spend (Paise)"))
            detail.cycleExpenses.filter { !it.deleted && !it.isLateEntry }
                .groupBy { it.category }
                .mapValues { (_, expenses) -> expenses.sumOf { it.amountPaise } }
                .toSortedMap()
                .forEach { (category, total) -> add(listOf(category, total.toString())) }
            add(emptyList())
            add(listOf("EXPENSE TRANSACTIONS"))
            add(listOf("Expense ID", "Date", "Original Month", "Description", "Category", "Paid By", "Amount (Paise)", "Late Entry", "Split Type", "Split Details"))
            detail.cycleExpenses.filterNot { it.deleted }.forEach { expense ->
                add(expenseRow(expense, names))
            }
            add(emptyList())
            add(listOf("SETTLEMENTS"))
            add(listOf("Settlement ID", "From", "To", "Expected (Paise)", "Paid (Paise)", "Status", "UPI Transaction ID"))
            detail.cycleSettlements.forEach { settlement ->
                add(settlementRow(settlement, names))
            }
            add(emptyList())
            add(listOf("CARRY-FORWARD / CORRECTION ADJUSTMENTS"))
            add(listOf("Adjustment ID", "Type", "Original Month", "Posted Month", "Amount (Paise)", "Member Deltas", "Reason", "Idempotency Key"))
            detail.cycleAdjustments.forEach { adjustment ->
                add(adjustmentRow(adjustment))
            }
            add(emptyList())
            add(listOf("AUDIT LOG"))
            add(listOf("Timestamp", "Action", "Actor", "Target", "Reason", "Before", "After"))
            detail.auditLogs.filter { it.cycleId == detail.viewingCycleId }.forEach { log ->
                add(listOf(
                    log.timestamp?.toDate()?.let(::formatDateTime).orEmpty(),
                    log.actionType,
                    log.actorName,
                    log.targetLabel,
                    log.reason,
                    log.beforeState.entries.joinToString("; ") { "${it.key}=${it.value}" },
                    log.afterState.entries.joinToString("; ") { "${it.key}=${it.value}" }
                ))
            }
        }

    internal fun buildXlsx(rows: List<List<String>>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.writeEntry("[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
            """.trimIndent())
            zip.writeEntry("_rels/.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
            """.trimIndent())
            zip.writeEntry("xl/workbook.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="Pangu Report" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
            """.trimIndent())
            zip.writeEntry("xl/_rels/workbook.xml.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>
            """.trimIndent())
            zip.writeEntry("xl/worksheets/sheet1.xml", buildWorksheetXml(rows))
        }
        return output.toByteArray()
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rowIndex, row ->
            val rowNumber = rowIndex + 1
            append("<row r=\"$rowNumber\">")
            row.forEachIndexed { columnIndex, value ->
                val cell = columnName(columnIndex + 1) + rowNumber
                if (value.matches(Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?"))) {
                    append("<c r=\"$cell\"><v>$value</v></c>")
                } else {
                    append("<c r=\"$cell\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    append(xmlEscape(value))
                    append("</t></is></c>")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun ZipOutputStream.writeEntry(path: String, content: String) {
        putNextEntry(ZipEntry(path))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun columnName(index: Int): String {
        var value = index
        val result = StringBuilder()
        while (value > 0) {
            value--
            result.append(('A'.code + (value % 26)).toChar())
            value /= 26
        }
        return result.reverse().toString()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun buildReportLines(detail: GroupDetailState): List<String> = buildList {
        add("MONTHLY MEMBER BALANCES")
        detail.cycleSummary.breakdowns.values.forEach { row ->
            val owed = if (row.closingPaise < 0L) -row.closingPaise else 0L
            val receivable = if (row.closingPaise > 0L) row.closingPaise else 0L
            add("${detail.group.memberNamesMap()[row.memberId] ?: row.memberId}: opening ${PaiseFormatter.formatInr(row.openingPaise)}, paid ${PaiseFormatter.formatInr(row.paidInMonthPaise)}, actual share ${PaiseFormatter.formatInr(row.shareInMonthPaise)}, settlements paid ${PaiseFormatter.formatInr(row.settlementsPaidPaise)}, received ${PaiseFormatter.formatInr(row.settlementsReceivedPaise)}, adjustments ${PaiseFormatter.formatInr(row.adjustmentsPaise)}, owed ${PaiseFormatter.formatInr(owed)}, receivable ${PaiseFormatter.formatInr(receivable)}, closing ${PaiseFormatter.formatInr(row.closingPaise)}")
        }
        add("")
        add("CATEGORY SUMMARY")
        detail.cycleExpenses.filter { !it.deleted && !it.isLateEntry }
            .groupBy { it.category }
            .mapValues { (_, expenses) -> expenses.sumOf { it.amountPaise } }
            .toSortedMap()
            .forEach { (category, total) -> add("$category: ${PaiseFormatter.formatInr(total)}") }
        add("")
        add("EXPENSE TRANSACTIONS")
        detail.cycleExpenses.filterNot { it.deleted }.forEach { expense ->
            add("${expense.title} | ${expense.category} | ${PaiseFormatter.formatInr(expense.amountPaise)} | paid by ${detail.group.memberNamesMap()[expense.paidByMemberId] ?: expense.paidByMemberId} | original month ${expense.originalCycleId.ifBlank { expense.cycleId }}${if (expense.isLateEntry) " | LATE ENTRY" else ""}")
        }
        add("")
        add("SETTLEMENTS")
        detail.cycleSettlements.forEach { settlement ->
            add("${detail.group.memberNamesMap()[settlement.fromMemberId] ?: settlement.fromMemberId} -> ${detail.group.memberNamesMap()[settlement.toMemberId] ?: settlement.toMemberId}: ${PaiseFormatter.formatInr(settlement.actualPaidPaise)} (${settlement.status})")
        }
        add("")
        add("ADJUSTMENTS")
        detail.cycleAdjustments.forEach { adjustment ->
            add("${adjustment.type} | ${adjustment.originalCycleId} -> ${adjustment.cycleId} | ${PaiseFormatter.formatInr(adjustment.amountPaise)} | ${adjustment.reason}")
        }
        add("")
        add("AUDIT LOG")
        detail.auditLogs.filter { it.cycleId == detail.viewingCycleId }.forEach { log ->
            add("${log.timestamp?.toDate()?.let(::formatDateTime).orEmpty()} | ${log.actionType} | ${log.actorName} | ${log.targetLabel} | ${log.reason}")
            if (log.beforeState.isNotEmpty()) add("  Before: ${log.beforeState}")
            if (log.afterState.isNotEmpty()) add("  After: ${log.afterState}")
        }
    }

    private fun expenseRow(expense: PanguExpense, names: Map<String, String>) = listOf(
        expense.id,
        expense.expenseDateMillis?.let { formatDate(Date(it)) } ?: expense.createdAt?.toDate()?.let(::formatDate).orEmpty(),
        expense.originalCycleId.ifBlank { expense.cycleId },
        expense.title,
        expense.category,
        names[expense.paidByMemberId] ?: expense.paidByMemberId,
        expense.amountPaise.toString(),
        expense.isLateEntry.toString(),
        expense.splitType,
        expense.parsedSplitsPaise().entries.joinToString("; ") { (id, amount) -> "${names[id] ?: id}=${amount}" }
    )

    private fun settlementRow(settlement: PanguSettlement, names: Map<String, String>) = listOf(
        settlement.id,
        names[settlement.fromMemberId] ?: settlement.fromMemberId,
        names[settlement.toMemberId] ?: settlement.toMemberId,
        settlement.expectedAmountPaise.toString(),
        settlement.actualPaidPaise.toString(),
        settlement.status,
        settlement.upiTxnId
    )

    private fun adjustmentRow(adjustment: PanguLedgerAdjustment) = listOf(
        adjustment.id,
        adjustment.type,
        adjustment.originalCycleId,
        adjustment.cycleId,
        adjustment.amountPaise.toString(),
        adjustment.parsedMemberDeltasPaise().entries.joinToString("; ") { "${it.key}=${it.value}" },
        adjustment.reason,
        adjustment.idempotencyKey
    )

    @SuppressLint("NewApi")
    private fun saveToDownloads(context: Context, fileName: String, mimeType: String, bytes: ByteArray): Uri {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Downloads export requires Android 10 or newer."
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Pangu")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to create export in Downloads.")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Unable to open export output stream.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun fileBaseName(detail: GroupDetailState): String {
        val safeGroup = detail.group.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "Group" }
        return "Pangu_${safeGroup}_${detail.viewingCycleId}"
    }

    private fun csvEscape(value: String): String =
        "\"${value.replace("\"", "\"\"")}\""

    private fun formatDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

    private fun formatDateTime(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(date)

    private fun wrapLine(value: String, maxLength: Int): List<String> {
        if (value.length <= maxLength) return listOf(value)
        return value.chunked(maxLength)
    }
}
