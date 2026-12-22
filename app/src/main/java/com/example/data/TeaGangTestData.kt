package com.example.data

import com.example.data.model.GroupMember
import java.util.Calendar
import java.util.TimeZone

/**
 * Exact transactions extracted from the user's "Tea Gang" ExpenseCount PDF (Dec 2026).
 * Total: 40 transactions, 7 participants, ₹3,025.00 (Paid totals match PDF to the exact rupee).
 * Note: The PDF omits custom per-person split amounts; equal splits are used on import.
 */
object TeaGangTestData {

    data class TeaGangTx(
        val paidBy: String,
        val title: String,
        val amountPaise: Long,
        val dayOfMonth: Int,
        val participants: List<String>
    )

    val PARTICIPANTS: List<String> = listOf(
        "Ega Boga",
        "KISHORE",
        "NARAYANA",
        "NAGARAJAN",
        "SAI KAPIL",
        "KARTHIKEYAN",
        "PEER MOHAMMED"
    )

    private fun allExcept(vararg excluded: String): List<String> =
        PARTICIPANTS.filterNot { it in excluded }

    val TRANSACTIONS: List<TeaGangTx> = listOf(
        // Page 1 (25 rows)
        TeaGangTx("Ega Boga", "Tea at mazzi", 11000L, 3, allExcept("PEER MOHAMMED")),
        TeaGangTx("Ega Boga", "Tea at mazzi", 8000L, 3, allExcept("NAGARAJAN", "PEER MOHAMMED")),
        TeaGangTx("Ega Boga", "snacks", 7600L, 4, listOf("Ega Boga", "KISHORE", "NARAYANA")),
        TeaGangTx("Ega Boga", "tea at mazzi", 4000L, 4, listOf("Ega Boga", "NARAYANA")),
        TeaGangTx("Ega Boga", "Tea at mazzi", 5000L, 8, listOf("Ega Boga", "KISHORE", "NARAYANA")),
        TeaGangTx("Ega Boga", "Tea at mazzi", 7000L, 15, listOf("Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN")),
        TeaGangTx("KARTHIKEYAN", "Tea", 8800L, 22, allExcept("NAGARAJAN", "PEER MOHAMMED")),
        TeaGangTx("KISHORE", "Mazi", 4500L, 1, listOf("Ega Boga", "KISHORE", "KARTHIKEYAN")),
        TeaGangTx("KISHORE", "Mazi", 12000L, 2, allExcept("PEER MOHAMMED")),
        TeaGangTx("KISHORE", "Mazi", 7500L, 2, listOf("Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN")),
        TeaGangTx("KISHORE", "Mazi", 3000L, 4, listOf("Ega Boga", "KISHORE")),
        TeaGangTx("KISHORE", "juice", 5500L, 4, listOf("KISHORE", "NAGARAJAN")),
        TeaGangTx("KISHORE", "Sundal", 6000L, 7, listOf("KISHORE", "NARAYANA")),
        TeaGangTx("KISHORE", "Mazi", 7500L, 7, listOf("Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN")),
        TeaGangTx("KISHORE", "Mazi", 9000L, 8, allExcept("NAGARAJAN", "PEER MOHAMMED")),
        TeaGangTx("KISHORE", "Samosa", 8400L, 10, listOf("KISHORE", "NAGARAJAN", "KARTHIKEYAN")),
        TeaGangTx("KISHORE", "Mazi", 3000L, 10, listOf("Ega Boga", "KISHORE")),
        TeaGangTx("KISHORE", "Tea", 9000L, 16, allExcept("SAI KAPIL", "PEER MOHAMMED")),
        TeaGangTx("KISHORE", "Tea", 12000L, 17, allExcept("NAGARAJAN", "PEER MOHAMMED")),
        TeaGangTx("KISHORE", "Tea", 3000L, 21, listOf("KISHORE", "NARAYANA")),
        TeaGangTx("NAGARAJAN", "Momos", 8000L, 2, listOf("KISHORE", "NARAYANA", "NAGARAJAN")),
        TeaGangTx("NAGARAJAN", "Tea", 11000L, 8, allExcept("PEER MOHAMMED")),
        TeaGangTx("NAGARAJAN", "P.Paal", 7000L, 8, listOf("PEER MOHAMMED", "NAGARAJAN")),
        TeaGangTx("NAGARAJAN", "Tea", 5900L, 9, listOf("KARTHIKEYAN", "KISHORE", "NAGARAJAN")),
        TeaGangTx("NAGARAJAN", "Tea", 10100L, 22, allExcept("PEER MOHAMMED")),
        // Page 2 (15 rows)
        TeaGangTx("NARAYANA", "Tea", 3000L, 2, listOf("KISHORE", "NARAYANA")),
        TeaGangTx("NARAYANA", "Mazi", 7000L, 1, listOf("Ega Boga", "KISHORE", "NARAYANA", "NAGARAJAN")),
        TeaGangTx("NARAYANA", "sundal", 9000L, 3, listOf("KISHORE", "NARAYANA")),
        TeaGangTx("NARAYANA", "Sundal", 7000L, 8, listOf("KISHORE", "NARAYANA")),
        TeaGangTx("NARAYANA", "Jayanthi tea", 7500L, 14, listOf("Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN")),
        TeaGangTx("NARAYANA", "Tea", 15800L, 21, allExcept("SAI KAPIL", "PEER MOHAMMED")),
        TeaGangTx("NARAYANA", "Tea", 7800L, 21, listOf("Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN")),
        TeaGangTx("SAI KAPIL", "Maazi", 6000L, 2, listOf("Ega Boga", "SAI KAPIL", "KARTHIKEYAN")),
        TeaGangTx("SAI KAPIL", "Maazi", 3000L, 3, listOf("Ega Boga", "SAI KAPIL")),
        TeaGangTx("SAI KAPIL", "Maazi", 4500L, 4, listOf("Ega Boga", "SAI KAPIL", "KARTHIKEYAN")),
        TeaGangTx("SAI KAPIL", "tea", 7800L, 10, allExcept("NARAYANA", "PEER MOHAMMED")),
        TeaGangTx("SAI KAPIL", "Maazi", 4500L, 11, listOf("Ega Boga", "SAI KAPIL", "KARTHIKEYAN")),
        TeaGangTx("SAI KAPIL", "SIP Lounge", 9500L, 14, allExcept("NAGARAJAN", "PEER MOHAMMED")),
        TeaGangTx("SAI KAPIL", "SIP Tea", 21300L, 15, PARTICIPANTS),
        TeaGangTx("SAI KAPIL", "Maazi", 5000L, 16, listOf("KISHORE", "SAI KAPIL", "KARTHIKEYAN"))
    )

    fun buildMemberId(name: String): String =
        "tg_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    fun buildMembers(): List<GroupMember> = PARTICIPANTS.mapIndexed { idx, name ->
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.')
        GroupMember(
            memberId = buildMemberId(name),
            name = name,
            phone = "900000000${idx + 1}",
            email = "$slug@teagang.example",
            upiId = "",
            uid = "",
            active = true
        )
    }

    fun equalSplitsPaise(amountPaise: Long, participantIds: List<String>): Map<String, Long> {
        val count = participantIds.size.toLong()
        val base = amountPaise / count
        val remainder = (amountPaise % count).toInt()
        return linkedMapOf<String, Long>().apply {
            participantIds.forEachIndexed { idx, id ->
                put(id, base + if (idx < remainder) 1L else 0L)
            }
        }
    }

    fun dec2026EpochMillis(dayOfMonth: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
        cal.set(2026, Calendar.DECEMBER, dayOfMonth, 12, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    suspend fun importIntoFirestore(
        repository: PanguRepository,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<String> {
        val members = buildMembers()
        val groupResult = repository.createGroup(
            name = "Tea Gang (Test Compare)",
            description = "Imported from ExpenseCount PDF (Dec 2026 · 40 txns · ₹3,025.00)",
            selfUpiId = "",
            selfPhone = "",
            additionalMembers = members,
            initialCycleId = "2026-12"
        )
        val groupId = groupResult.getOrElse { return Result.failure(it) }
        val total = TRANSACTIONS.size
        TRANSACTIONS.forEachIndexed { index, tx ->
            val paidById = buildMemberId(tx.paidBy)
            val participantIds = tx.participants.map { buildMemberId(it) }
            val splits = equalSplitsPaise(tx.amountPaise, participantIds)
            val res = repository.createExpense(
                groupId = groupId,
                title = tx.title,
                category = "Food & Dining",
                amountPaise = tx.amountPaise,
                paidByMemberId = paidById,
                splitType = "EQUAL",
                splitsPaise = splits,
                notes = "ExpenseCount PDF import (${tx.dayOfMonth} Dec 2026)",
                expenseDateMillis = dec2026EpochMillis(tx.dayOfMonth)
            )
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Import stopped at #${index + 1}"))
            }
            onProgress(index + 1, total)
        }
        return Result.success(groupId)
    }
}
