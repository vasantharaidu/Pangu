package com.example.data

import com.example.data.model.GroupMember
import java.util.Calendar
import java.util.TimeZone

/**
 * Unified CSV template generator, RFC-4180 parser, validator, and Firestore importer.
 * One file holds group metadata, members (mandatory email + phone), and expenses (EQUAL or EXACT splits).
 *
 * Schema:
 * ROW_TYPE,GROUP_NAME,NAME_OR_TITLE,EMAIL_OR_CATEGORY,PHONE_OR_DATE,UPI_OR_PAID_BY,AMOUNT_INR,SPLIT_TYPE,PARTICIPANTS_OR_SHARES,NOTES
 */
object PanguCsvTemplateImporter {

    const val HEADER =
        "ROW_TYPE,GROUP_NAME,NAME_OR_TITLE,EMAIL_OR_CATEGORY,PHONE_OR_DATE,UPI_OR_PAID_BY,AMOUNT_INR,SPLIT_TYPE,PARTICIPANTS_OR_SHARES,NOTES"

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    data class ParsedExpense(
        val rowNumber: Int,
        val title: String,
        val category: String,
        val dateIso: String,
        val cycleId: String,
        val epochMillis: Long,
        val paidByMemberId: String,
        val amountPaise: Long,
        val splitType: String,
        val splitsPaise: Map<String, Long>,
        val notes: String
    )

    data class ParsedImport(
        val groupName: String,
        val cycleId: String,
        val members: List<GroupMember>,
        val expenses: List<ParsedExpense>
    ) {
        val totalPaise: Long get() = expenses.sumOf { it.amountPaise }
    }

    private fun csvEscape(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    fun buildBlankTemplateCsv(): String = buildString {
        appendLine(HEADER)
        appendLine("MEMBER,My Group,Asha Kumar,asha@example.com,9876543210,asha@upi,,,,")
        appendLine("MEMBER,My Group,Ravi Menon,ravi@example.com,9876543211,ravi@upi,,,,")
        appendLine("MEMBER,My Group,Divya Nair,divya@example.com,9876543212,divya@upi,,,,")
        appendLine("EXPENSE,My Group,Lunch,Food & Dining,2026-12-05,Asha Kumar,300.00,EQUAL,ALL,Equal split across all members")
        appendLine("EXPENSE,My Group,Coffee,Food & Dining,2026-12-06,Ravi Menon,150.00,EQUAL,\"Asha Kumar;Ravi Menon\",Split between two members")
        appendLine("EXPENSE,My Group,Snacks,Food & Dining,2026-12-07,Divya Nair,200.00,EXACT,\"Asha Kumar:50.00;Ravi Menon:70.00;Divya Nair:80.00\",Custom per-person amounts must match total")
    }

    fun buildTeaGangTemplateCsv(): String = buildString {
        appendLine(HEADER)
        TeaGangTestData.buildMembers().forEach { m ->
            appendLine(
                listOf("MEMBER", "Tea Gang", m.name, m.email, m.phone, m.upiId, "", "", "", "")
                    .joinToString(",") { csvEscape(it) }
            )
        }
        TeaGangTestData.TRANSACTIONS.forEach { tx ->
            val dateIso = "2026-12-${tx.dayOfMonth.toString().padStart(2, '0')}"
            val amount = "%.2f".format(java.util.Locale.US, tx.amountPaise / 100.0)
            val participantsField = if (tx.participants.size == TeaGangTestData.PARTICIPANTS.size) {
                "ALL"
            } else {
                tx.participants.joinToString(";")
            }
            appendLine(
                listOf("EXPENSE", "Tea Gang", tx.title, "Food & Dining", dateIso, tx.paidBy, amount, "EQUAL", participantsField, "")
                    .joinToString(",") { csvEscape(it) }
            )
        }
    }

    /** RFC-4180 CSV line parser supporting quoted commas and escaped quotes. */
    fun parseCsvRows(rawText: String): List<Pair<Int, List<String>>> {
        val text = rawText.removePrefix("\uFEFF")
        val rows = mutableListOf<Pair<Int, List<String>>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var lineNumber = 1
        var rowStartLine = 1
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString().trim())
                        field.clear()
                    }
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                        row.add(field.toString().trim())
                        field.clear()
                        if (row.any { it.isNotEmpty() } && !row[0].startsWith("#")) {
                            rows.add(rowStartLine to row)
                        }
                        row = mutableListOf()
                        lineNumber++
                        rowStartLine = lineNumber
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString().trim())
            if (row.any { it.isNotEmpty() } && !row[0].startsWith("#")) {
                rows.add(rowStartLine to row)
            }
        }
        return rows
    }

    fun parseRupeesToPaise(raw: String): Long? {
        val clean = raw.trim().replace("₹", "").replace(",", "").replace("INR", "", ignoreCase = true).trim()
        if (clean.isEmpty()) return null
        val match = Regex("^(\\d+)(?:\\.(\\d{1,2}))?$").matchEntire(clean) ?: return null
        val rupees = match.groupValues[1].toLongOrNull() ?: return null
        val fracStr = match.groupValues[2].padEnd(2, '0')
        val paise = fracStr.toLongOrNull() ?: return null
        return rupees * 100L + paise
    }

    private fun parseDateToEpoch(dateIso: String): Pair<String, Long>? {
        val m = DATE_REGEX.matchEntire(dateIso.trim()) ?: return null
        val year = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        val day = m.groupValues[3].toInt()
        if (month !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            isLenient = false
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return try {
            val epoch = cal.timeInMillis
            "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}" to epoch
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun normalizePhone(raw: String): String = raw.filter { it.isDigit() }

    private fun normalizeMemberKey(raw: String): String = raw.trim().lowercase()

    fun parseAndValidate(csvText: String, fallbackGroupName: String = "Imported Group"): Result<ParsedImport> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return Result.failure(IllegalArgumentException("CSV file is empty."))

        val dataRows = if (rows.first().second.firstOrNull()?.equals("ROW_TYPE", ignoreCase = true) == true) {
            rows.drop(1)
        } else {
            rows
        }

        val members = mutableListOf<GroupMember>()
        val memberByKey = linkedMapOf<String, GroupMember>()
        val seenEmails = mutableSetOf<String>()
        val seenPhones = mutableSetOf<String>()
        var groupName = fallbackGroupName.trim().ifBlank { "Imported Group" }
        var groupNameCaptured = false

        val expenseRawRows = mutableListOf<Pair<Int, List<String>>>()

        dataRows.forEach { (lineNo, cols) ->
            fun col(i: Int) = cols.getOrNull(i)?.trim().orEmpty()
            val rowType = col(0).uppercase()
            val rowGroup = col(1)
            if (rowGroup.isNotBlank() && !groupNameCaptured) {
                groupName = rowGroup.take(80)
                groupNameCaptured = true
            }
            when (rowType) {
                "MEMBER" -> {
                    val name = col(2)
                    val email = col(3).lowercase()
                    val phone = normalizePhone(col(4))
                    val upi = col(5)
                    if (name.isBlank()) return Result.failure(IllegalArgumentException("Row $lineNo: Member name is required."))
                    if (email.isBlank() || !EMAIL_REGEX.matches(email)) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($name): Valid email address is required."))
                    }
                    if (phone.length !in 10..13) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($name): Valid 10–13 digit mobile number is required."))
                    }
                    if (!seenEmails.add(email)) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($name): Duplicate email address $email."))
                    }
                    if (!seenPhones.add(phone)) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($name): Duplicate mobile number $phone."))
                    }
                    val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "member" }
                    val memberId = "csv_${slug.take(24)}_${members.size + 1}"
                    val member = GroupMember(
                        memberId = memberId,
                        name = name.take(80),
                        email = email,
                        phone = phone,
                        upiId = upi.take(120),
                        uid = "",
                        active = true
                    )
                    members.add(member)
                    memberByKey[normalizeMemberKey(name)] = member
                    memberByKey[email] = member
                }
                "EXPENSE" -> expenseRawRows.add(lineNo to cols)
                else -> return Result.failure(
                    IllegalArgumentException("Row $lineNo: ROW_TYPE must be MEMBER or EXPENSE (found '${col(0)}').")
                )
            }
        }

        if (members.isEmpty()) {
            return Result.failure(IllegalArgumentException("CSV must include at least one MEMBER row with name, email, and mobile number."))
        }
        if (expenseRawRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("CSV must include at least one EXPENSE row."))
        }

        val parsedExpenses = mutableListOf<ParsedExpense>()
        var sharedCycleId: String? = null

        expenseRawRows.forEach { (lineNo, cols) ->
            fun col(i: Int) = cols.getOrNull(i)?.trim().orEmpty()
            val title = col(2)
            val category = col(3).ifBlank { "Other" }.take(40)
            val dateIso = col(4)
            val paidByRaw = col(5)
            val amountRaw = col(6)
            val splitType = col(7).ifBlank { "EQUAL" }.uppercase()
            val sharesRaw = col(8)
            val notes = col(9).take(300)

            if (title.isBlank()) return Result.failure(IllegalArgumentException("Row $lineNo: Expense title is required."))
            val (cycleId, epochMs) = parseDateToEpoch(dateIso)
                ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Date must be YYYY-MM-DD (found '$dateIso')."))
            if (sharedCycleId == null) {
                sharedCycleId = cycleId
            } else if (sharedCycleId != cycleId) {
                return Result.failure(
                    IllegalArgumentException("Row $lineNo ($title): All expenses in one CSV import must belong to the same month ($sharedCycleId). Found $cycleId.")
                )
            }
            val payer = memberByKey[normalizeMemberKey(paidByRaw)]
                ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Paid By '$paidByRaw' does not match any MEMBER row."))
            val amountPaise = parseRupeesToPaise(amountRaw)?.takeIf { it > 0L }
                ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Invalid positive amount '$amountRaw'."))

            val splitsPaise: Map<String, Long> = when (splitType) {
                "EQUAL" -> {
                    val participants: List<GroupMember> = when {
                        sharesRaw.isBlank() || sharesRaw.equals("ALL", ignoreCase = true) -> members
                        sharesRaw.startsWith("ALL EXCEPT ", ignoreCase = true) -> {
                            val excluded = sharesRaw.substring(11).split(";")
                                .map { normalizeMemberKey(it) }
                                .filter { it.isNotEmpty() }
                                .toSet()
                            members.filterNot {
                                normalizeMemberKey(it.name) in excluded || it.email in excluded
                            }
                        }
                        else -> {
                            val tokens = sharesRaw.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                            val resolved = mutableListOf<GroupMember>()
                            for (tok in tokens) {
                                val m = memberByKey[normalizeMemberKey(tok)]
                                    ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Unknown participant '$tok'."))
                                if (resolved.none { it.memberId == m.memberId }) resolved.add(m)
                            }
                            resolved
                        }
                    }
                    if (participants.isEmpty()) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($title): No participants resolved for EQUAL split."))
                    }
                    TeaGangTestData.equalSplitsPaise(amountPaise, participants.map { it.memberId })
                }
                "EXACT" -> {
                    val pairs = sharesRaw.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                    if (pairs.isEmpty()) {
                        return Result.failure(IllegalArgumentException("Row $lineNo ($title): EXACT split requires 'Name:Amount;Name:Amount'."))
                    }
                    val map = linkedMapOf<String, Long>()
                    for (pair in pairs) {
                        val parts = pair.split(":", limit = 2)
                        if (parts.size != 2) {
                            return Result.failure(IllegalArgumentException("Row $lineNo ($title): Invalid EXACT share '$pair' (use Name:Amount)."))
                        }
                        val m = memberByKey[normalizeMemberKey(parts[0])]
                            ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Unknown participant '${parts[0].trim()}'."))
                        val sharePaise = parseRupeesToPaise(parts[1])
                            ?: return Result.failure(IllegalArgumentException("Row $lineNo ($title): Invalid share amount '${parts[1].trim()}' for ${m.name}."))
                        map[m.memberId] = (map[m.memberId] ?: 0L) + sharePaise
                    }
                    val sum = map.values.sum()
                    if (sum != amountPaise) {
                        return Result.failure(
                            IllegalArgumentException(
                                "Row $lineNo ($title): EXACT shares sum to ₹${"%.2f".format(java.util.Locale.US, sum / 100.0)}, expected ₹${"%.2f".format(java.util.Locale.US, amountPaise / 100.0)}."
                            )
                        )
                    }
                    map
                }
                else -> return Result.failure(
                    IllegalArgumentException("Row $lineNo ($title): SPLIT_TYPE must be EQUAL or EXACT (found '$splitType').")
                )
            }

            parsedExpenses.add(
                ParsedExpense(
                    rowNumber = lineNo,
                    title = title.take(120),
                    category = category,
                    dateIso = dateIso,
                    cycleId = cycleId,
                    epochMillis = epochMs,
                    paidByMemberId = payer.memberId,
                    amountPaise = amountPaise,
                    splitType = splitType,
                    splitsPaise = splitsPaise,
                    notes = notes
                )
            )
        }

        return Result.success(
            ParsedImport(
                groupName = groupName,
                cycleId = sharedCycleId!!,
                members = members,
                expenses = parsedExpenses
            )
        )
    }

    suspend fun importIntoFirestore(
        repository: PanguRepository,
        parsed: ParsedImport,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<String> {
        val groupResult = repository.createGroup(
            name = parsed.groupName,
            description = "CSV Import (${parsed.cycleId} · ${parsed.expenses.size} txns · ₹${"%.2f".format(java.util.Locale.US, parsed.totalPaise / 100.0)})",
            selfUpiId = "",
            selfPhone = "",
            additionalMembers = parsed.members,
            initialCycleId = parsed.cycleId
        )
        val groupId = groupResult.getOrElse { return Result.failure(it) }
        val total = parsed.expenses.size
        parsed.expenses.forEachIndexed { idx, exp ->
            val res = repository.createExpense(
                groupId = groupId,
                title = exp.title,
                category = exp.category,
                amountPaise = exp.amountPaise,
                paidByMemberId = exp.paidByMemberId,
                splitType = exp.splitType,
                splitsPaise = exp.splitsPaise,
                notes = exp.notes,
                expenseDateMillis = exp.epochMillis
            )
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Import failed at row ${exp.rowNumber}"))
            }
            onProgress(idx + 1, total)
        }
        return Result.success(groupId)
    }
}
