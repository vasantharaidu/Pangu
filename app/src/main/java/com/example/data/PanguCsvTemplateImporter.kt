package com.example.data

import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.data.model.PanguSettlement
import com.example.domain.accounting.PaiseFormatter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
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
        val paidByName: String,
        val paidByEmail: String,
        val amountPaise: Long,
        val splitType: String,
        val splitsPaise: Map<String, Long>,
        val notes: String
    )

    data class ParsedImport(
        val groupName: String,
        val cycleId: String,
        val members: List<GroupMember>,
        val expenses: List<ParsedExpense>,
        val distinctCycles: List<String> = listOf(cycleId)
    ) {
        val totalPaise: Long get() = expenses.sumOf { it.amountPaise }
    }

    private fun csvEscape(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun formatDateIsoKol(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        return sdf.format(Date(epochMillis))
    }

    private fun formatDecimalPaise(paise: Long): String = PaiseFormatter.formatUpiDecimal(paise)

    fun backupFileName(groupName: String, cycleFilter: String?): String {
        val safe = groupName.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "Group" }
        val suffix = cycleFilter?.takeIf { it.isNotBlank() } ?: "ALL"
        return "Pangu_${safe}_${suffix}_backup.csv"
    }

    /**
     * Generates a lossless, re-importable backup CSV matching `HEADER` so users can inspect or
     * correct transactions in Excel / Google Sheets and re-import them into Pangu.
     * Comment lines (`# ...`) are automatically skipped on import.
     */
    fun buildReimportableCsv(
        groupName: String,
        currency: String,
        cycleFilter: String?,
        members: List<GroupMember>,
        expenses: List<PanguExpense>,
        settlements: List<PanguSettlement> = emptyList()
    ): String {
        val cleanGroup = groupName.trim().ifBlank { "Group" }
        val cleanCycle = cycleFilter?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
        val activeExpenses = expenses
            .filter { !it.deleted && (cleanCycle == null || it.cycleId == cleanCycle) }
            .sortedBy { exp ->
                exp.expenseDateMillis?.takeIf { it > 0L } ?: exp.createdAt?.toDate()?.time ?: 0L
            }
        val activeSettlements = settlements
            .filter { it.status != "CANCELLED" && (cleanCycle == null || it.cycleId == cleanCycle) }

        val referencedMemberIds = buildSet {
            activeExpenses.forEach { exp ->
                add(exp.paidByMemberId)
                addAll(exp.parsedSplitsPaise().keys)
            }
            activeSettlements.forEach { s ->
                add(s.fromMemberId)
                add(s.toMemberId)
            }
        }
        val exportMembers = members
            .filter { it.active || it.memberId in referencedMemberIds }
            .sortedBy { it.name.lowercase(Locale.US) }
        val memberById = exportMembers.associateBy { it.memberId }
        val duplicateNames = exportMembers
            .groupingBy { normalizeMemberKey(it.name) }
            .eachCount()
            .filterValues { it > 1 }
            .keys

        fun memberToken(memberId: String): String {
            val m = memberById[memberId] ?: return memberId
            val dup = normalizeMemberKey(m.name) in duplicateNames
            return if (dup && m.email.isNotBlank()) m.email.lowercase(Locale.US) else m.name.trim().ifBlank { memberId }
        }

        val allExportMemberIds = exportMembers.map { it.memberId }.toSet()
        val missingContactCount = exportMembers.count {
            it.email.isBlank() || !EMAIL_REGEX.matches(it.email.trim().lowercase(Locale.US)) ||
                normalizePhone(it.phone).length !in 10..13
        }

        return buildString {
            appendLine("# Pangu Re-importable Backup CSV")
            appendLine("# Group: $cleanGroup | Currency: ${currency.ifBlank { "INR" }} | Scope: ${cleanCycle ?: "ALL CYCLES"} | Exported: ${formatDateIsoKol(System.currentTimeMillis())}")
            appendLine("# Expenses: ${activeExpenses.size} | Total: ${formatDecimalPaise(activeExpenses.sumOf { it.amountPaise })}")
            appendLine("# Edit titles, dates, payers, amounts, or splits in Excel/Sheets, then use Import Corrected CSV in Pangu.")
            if (missingContactCount > 0) {
                appendLine("# Note: $missingContactCount member(s) have incomplete email/phone. Importing back into the SAME group matches existing members automatically.")
            }
            appendLine(HEADER)
            exportMembers.forEach { m ->
                val row = listOf(
                    "MEMBER",
                    cleanGroup,
                    m.name.trim(),
                    m.email.trim().lowercase(Locale.US),
                    normalizePhone(m.phone),
                    m.upiId.trim(),
                    "", "", "", ""
                )
                appendLine(row.joinToString(",") { csvEscape(it) })
            }
            activeExpenses.forEach { exp ->
                val dateIso = exp.expenseDateMillis?.takeIf { it > 0L }?.let { formatDateIsoKol(it) }
                    ?: exp.createdAt?.toDate()?.time?.let { formatDateIsoKol(it) }
                    ?: if (Regex("^\\d{4}-\\d{2}$").matches(exp.cycleId)) "${exp.cycleId}-01" else formatDateIsoKol(System.currentTimeMillis())
                val splits = exp.parsedSplitsPaise().filterValues { it > 0L }
                val participantIds = splits.keys.toList()
                val matchesEqual = exp.splitType.equals("EQUAL", ignoreCase = true) &&
                    participantIds.isNotEmpty() &&
                    equalSplitsPaise(exp.amountPaise, participantIds) == splits
                val outSplitType: String
                val outShares: String
                val exportMemberIdsInOrder = exportMembers.map { it.memberId }
                val canUseAllShorthand = participantIds.toSet() == allExportMemberIds &&
                    (exp.amountPaise % participantIds.size.toLong() == 0L || participantIds == exportMemberIdsInOrder)
                if (matchesEqual) {
                    outSplitType = "EQUAL"
                    outShares = if (canUseAllShorthand) {
                        "ALL"
                    } else {
                        participantIds.joinToString(";") { memberToken(it) }
                    }
                } else {
                    outSplitType = "EXACT"
                    outShares = splits.entries.joinToString(";") { (mId, paise) ->
                        "${memberToken(mId)}:${formatDecimalPaise(paise)}"
                    }
                }
                val row = listOf(
                    "EXPENSE",
                    cleanGroup,
                    exp.title.trim(),
                    exp.category.ifBlank { "Other" }.trim(),
                    dateIso,
                    memberToken(exp.paidByMemberId),
                    formatDecimalPaise(exp.amountPaise),
                    outSplitType,
                    outShares,
                    exp.notes.trim()
                )
                appendLine(row.joinToString(",") { csvEscape(it) })
            }
            if (activeSettlements.isNotEmpty()) {
                appendLine("# --- Reference Settlement History (not re-imported as expenses) ---")
                activeSettlements.forEach { s ->
                    val fromLabel = memberById[s.fromMemberId]?.name ?: s.fromMemberId
                    val toLabel = memberById[s.toMemberId]?.name ?: s.toMemberId
                    appendLine("# SETTLEMENT | ${s.cycleId} | $fromLabel -> $toLabel | ${formatDecimalPaise(s.actualPaidPaise)} | ${s.status} | ${s.upiTxnId}")
                }
            }
        }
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

    private fun equalSplitsPaise(amountPaise: Long, participantIds: List<String>): Map<String, Long> {
        val count = participantIds.size.toLong()
        val base = amountPaise / count
        val remainder = (amountPaise % count).toInt()
        return linkedMapOf<String, Long>().apply {
            participantIds.forEachIndexed { idx, id ->
                put(id, base + if (idx < remainder) 1L else 0L)
            }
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

    fun parseAndValidate(
        csvText: String,
        fallbackGroupName: String = "Imported Group",
        allowMissingContacts: Boolean = false,
        allowMultiCycle: Boolean = false
    ): Result<ParsedImport> {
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
                    if (!allowMissingContacts) {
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
                    } else {
                        if (email.isNotBlank() && !EMAIL_REGEX.matches(email)) {
                            return Result.failure(IllegalArgumentException("Row $lineNo ($name): Invalid email address '$email'."))
                        }
                        if (email.isNotBlank() && !seenEmails.add(email)) {
                            return Result.failure(IllegalArgumentException("Row $lineNo ($name): Duplicate email address $email."))
                        }
                        if (phone.isNotBlank() && phone.length in 10..13 && !seenPhones.add(phone)) {
                            return Result.failure(IllegalArgumentException("Row $lineNo ($name): Duplicate mobile number $phone."))
                        }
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
                    if (email.isNotBlank()) memberByKey[email] = member
                }
                "EXPENSE" -> expenseRawRows.add(lineNo to cols)
                else -> return Result.failure(
                    IllegalArgumentException("Row $lineNo: ROW_TYPE must be MEMBER or EXPENSE (found '${col(0)}').")
                )
            }
        }

        if (members.isEmpty()) {
            return Result.failure(IllegalArgumentException("CSV must include at least one MEMBER row."))
        }
        if (expenseRawRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("CSV must include at least one EXPENSE row."))
        }

        val parsedExpenses = mutableListOf<ParsedExpense>()
        var sharedCycleId: String? = null
        val distinctCycles = linkedSetOf<String>()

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
            distinctCycles.add(cycleId)
            if (sharedCycleId == null) {
                sharedCycleId = cycleId
            } else if (!allowMultiCycle && sharedCycleId != cycleId) {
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
                                normalizeMemberKey(it.name) in excluded || (it.email.isNotBlank() && it.email in excluded)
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
                    equalSplitsPaise(amountPaise, participants.map { it.memberId })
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
                    paidByName = payer.name,
                    paidByEmail = payer.email,
                    amountPaise = amountPaise,
                    splitType = splitType,
                    splitsPaise = splitsPaise,
                    notes = notes
                )
            )
        }

        val sortedCycles = distinctCycles.sorted()
        return Result.success(
            ParsedImport(
                groupName = groupName,
                cycleId = sortedCycles.lastOrNull() ?: sharedCycleId!!,
                members = members,
                expenses = parsedExpenses,
                distinctCycles = sortedCycles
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

    /**
     * Imports validated CSV expenses into an existing group (e.g., right after Erase & Reset or
     * Archive & Start Fresh Copy). Matches CSV members to existing group members by email first,
     * then by name, preserving real linked UIDs and memberIds.
     */
    suspend fun importIntoExistingGroup(
        repository: PanguRepository,
        targetGroup: com.example.data.model.PanguGroup,
        parsed: ParsedImport,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<Int> {
        // Pre-validate every expense cycle against targetGroup before writing anything.
        val activeCycle = targetGroup.activeCycleId
        val closedSet = targetGroup.closedCycles.toSet()
        for (exp in parsed.expenses) {
            val cmp = com.example.domain.accounting.MonthlyRolloverManager.compareCycles(exp.cycleId, activeCycle)
            if (cmp > 0) {
                return Result.failure(
                    IllegalArgumentException("Row ${exp.rowNumber} (${exp.title}): date ${exp.dateIso} is in a future month (${exp.cycleId}) after active cycle $activeCycle.")
                )
            }
            if (cmp < 0 && exp.cycleId !in closedSet) {
                return Result.failure(
                    IllegalArgumentException("Row ${exp.rowNumber} (${exp.title}): date ${exp.dateIso} is in ${exp.cycleId}, while this group is on $activeCycle. Update dates to $activeCycle in the CSV, or import as a new group from Profile → Settings.")
                )
            }
        }

        val existingMembers = targetGroup.parsedMembers()
        val idByCsvMemberId = mutableMapOf<String, String>()
        val missingMembersToAdd = mutableListOf<GroupMember>()

        fun matchExisting(csvMember: GroupMember, list: List<GroupMember>): GroupMember? {
            val email = csvMember.email.trim().lowercase(Locale.US)
            if (email.isNotBlank()) {
                list.firstOrNull { it.email.trim().lowercase(Locale.US) == email }?.let { return it }
            }
            val nameKey = normalizeMemberKey(csvMember.name)
            return list.firstOrNull { normalizeMemberKey(it.name) == nameKey }
        }

        for (csvMember in parsed.members) {
            val matched = matchExisting(csvMember, existingMembers)
            if (matched != null) {
                idByCsvMemberId[csvMember.memberId] = matched.memberId
            } else {
                missingMembersToAdd.add(csvMember)
            }
        }

        if (missingMembersToAdd.isNotEmpty()) {
            for (newMember in missingMembersToAdd) {
                val phone = normalizePhone(newMember.phone)
                if (newMember.email.isBlank() || !EMAIL_REGEX.matches(newMember.email) || phone.length !in 10..13) {
                    return Result.failure(
                        IllegalArgumentException("Member '${newMember.name}' is not in this group and is missing a valid email/10-digit mobile number.")
                    )
                }
                val addRes = repository.addGroupMember(
                    groupId = targetGroup.id,
                    name = newMember.name,
                    phone = phone,
                    email = newMember.email,
                    upiId = newMember.upiId
                )
                if (addRes.isFailure) {
                    return Result.failure(addRes.exceptionOrNull() ?: IllegalStateException("Could not add member '${newMember.name}'."))
                }
            }
            val refreshedUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            val refreshedGroup = repository.getGroupsOnce(refreshedUser).firstOrNull { it.id == targetGroup.id }
                ?: return Result.failure(IllegalStateException("Could not refresh group members after adding new members."))
            val refreshedMembers = refreshedGroup.parsedMembers()
            for (newMember in missingMembersToAdd) {
                val matched = matchExisting(newMember, refreshedMembers)
                    ?: return Result.failure(IllegalStateException("Could not resolve newly added member '${newMember.name}'."))
                idByCsvMemberId[newMember.memberId] = matched.memberId
            }
        }

        val total = parsed.expenses.size
        parsed.expenses.forEachIndexed { idx, exp ->
            val realPaidBy = idByCsvMemberId[exp.paidByMemberId]
                ?: return Result.failure(IllegalStateException("Missing member mapping for payer on row ${exp.rowNumber} (${exp.title})."))
            val realSplits = linkedMapOf<String, Long>()
            exp.splitsPaise.forEach { (csvId, share) ->
                val realId = idByCsvMemberId[csvId]
                    ?: return Result.failure(IllegalStateException("Missing member mapping for split on row ${exp.rowNumber} (${exp.title})."))
                realSplits[realId] = (realSplits[realId] ?: 0L) + share
            }
            val res = repository.createExpense(
                groupId = targetGroup.id,
                title = exp.title,
                category = exp.category,
                amountPaise = exp.amountPaise,
                paidByMemberId = realPaidBy,
                splitType = exp.splitType,
                splitsPaise = realSplits,
                notes = exp.notes,
                expenseDateMillis = exp.epochMillis
            )
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Import failed at row ${exp.rowNumber} (${exp.title})."))
            }
            onProgress(idx + 1, total)
        }
        return Result.success(total)
    }
}
