package com.example.data

import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.data.model.PanguSettlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PanguCsvTemplateImporterTest {

    private fun kolEpoch(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun expense(
        id: String,
        title: String,
        cycleId: String,
        year: Int,
        month: Int,
        day: Int,
        paidByMemberId: String,
        amountPaise: Long,
        splitType: String,
        splits: Map<String, Long>,
        notes: String = "",
        deleted: Boolean = false
    ): PanguExpense = PanguExpense(
        id = id,
        cycleId = cycleId,
        title = title,
        category = "Food & Dining",
        amountPaise = amountPaise,
        paidByMemberId = paidByMemberId,
        splitType = splitType,
        splitsPaise = splits.mapValues { it.value },
        notes = notes,
        expenseDateMillis = kolEpoch(year, month, day),
        deleted = deleted
    )

    @Test
    fun backupFileName_sanitizesGroupNameAndScope() {
        assertEquals(
            "Pangu_Team_Lunch_2026_2026-12_backup.csv",
            PanguCsvTemplateImporter.backupFileName("Team Lunch / 2026!", "2026-12")
        )
        assertEquals(
            "Pangu_Group_ALL_backup.csv",
            PanguCsvTemplateImporter.backupFileName("   ", null)
        )
    }

    @Test
    fun buildReimportableCsv_roundTripsEqualRemainderExactQuotesDuplicatesAndFiltersDeleted() {
        val members = listOf(
            GroupMember(memberId = "m_ravi", name = "Ravi", email = "ravi1@example.com", phone = "9876543210", upiId = "ravi1@upi", active = true),
            GroupMember(memberId = "m_ravi2", name = "Ravi", email = "ravi2@example.com", phone = "", upiId = "", active = true),
            GroupMember(memberId = "m_asha", name = "Asha", email = "asha@example.com", phone = "9876543211", upiId = "asha@upi", active = true)
        )
        // Non-alphabetical remainder order (m_ravi gets the +1 paisa instead of m_asha)
        val equalWithRemainder = linkedMapOf(
            "m_ravi" to 334L,
            "m_ravi2" to 333L,
            "m_asha" to 333L
        )
        val expenses = listOf(
            expense(
                id = "e1",
                title = "Tea, Snacks \"Special\"",
                cycleId = "2026-12",
                year = 2026,
                month = 12,
                day = 5,
                paidByMemberId = "m_ravi2",
                amountPaise = 1000L,
                splitType = "EQUAL",
                splits = equalWithRemainder,
                notes = "Paid at gate, extra cups"
            ),
            expense(
                id = "e2",
                title = "Dinner",
                cycleId = "2026-12",
                year = 2026,
                month = 12,
                day = 8,
                paidByMemberId = "m_asha",
                amountPaise = 25000L,
                splitType = "EXACT",
                splits = linkedMapOf("m_asha" to 10000L, "m_ravi" to 15000L),
                notes = "Split unevenly"
            ),
            expense(
                id = "e3",
                title = "Deleted Mistake",
                cycleId = "2026-12",
                year = 2026,
                month = 12,
                day = 9,
                paidByMemberId = "m_asha",
                amountPaise = 5000L,
                splitType = "EQUAL",
                splits = linkedMapOf("m_asha" to 2500L, "m_ravi" to 2500L),
                deleted = true
            ),
            expense(
                id = "e4",
                title = "November Carry",
                cycleId = "2026-11",
                year = 2026,
                month = 11,
                day = 28,
                paidByMemberId = "m_ravi",
                amountPaise = 9000L,
                splitType = "EQUAL",
                splits = linkedMapOf("m_asha" to 3000L, "m_ravi" to 3000L, "m_ravi2" to 3000L)
            )
        )
        val settlements = listOf(
            PanguSettlement(
                id = "s1",
                cycleId = "2026-12",
                fromMemberId = "m_ravi",
                toMemberId = "m_asha",
                actualPaidPaise = 5000L,
                status = "CONFIRMED",
                upiTxnId = "UTR123"
            ),
            PanguSettlement(
                id = "s2",
                cycleId = "2026-12",
                fromMemberId = "m_ravi2",
                toMemberId = "m_asha",
                actualPaidPaise = 1000L,
                status = "CANCELLED",
                upiTxnId = "UTR_CANCEL"
            )
        )

        // All-cycles export
        val csvAll = PanguCsvTemplateImporter.buildReimportableCsv(
            groupName = "Office Group",
            currency = "INR",
            cycleFilter = null,
            members = members,
            expenses = expenses,
            settlements = settlements
        )
        assertFalse(csvAll.contains("Deleted Mistake"))
        assertTrue(csvAll.contains("# SETTLEMENT | 2026-12 | Ravi -> Asha | 50.00 | CONFIRMED | UTR123"))
        assertFalse(csvAll.contains("UTR_CANCEL"))

        // Strict mode rejects missing phone & multi-cycle
        assertTrue(PanguCsvTemplateImporter.parseAndValidate(csvAll).isFailure)

        // Relaxed existing-group mode round-trips cleanly with exact paise
        val parsedAll = PanguCsvTemplateImporter.parseAndValidate(
            csvAll,
            allowMissingContacts = true,
            allowMultiCycle = true
        ).getOrThrow()
        assertEquals("Office Group", parsedAll.groupName)
        assertEquals(listOf("2026-11", "2026-12"), parsedAll.distinctCycles)
        assertEquals(3, parsedAll.expenses.size)
        assertEquals(35000L, parsedAll.totalPaise)

        // Map parsed CSV member IDs back to email/name to verify exact splits
        val csvMemberById = parsedAll.members.associateBy { it.memberId }
        val teaExp = parsedAll.expenses.first { it.title == "Tea, Snacks \"Special\"" }
        assertEquals("ravi2@example.com", teaExp.paidByEmail)
        val teaSplitsByEmail = teaExp.splitsPaise.mapKeys { (id, _) -> csvMemberById.getValue(id).email }
        assertEquals(
            mapOf("ravi1@example.com" to 334L, "ravi2@example.com" to 333L, "asha@example.com" to 333L),
            teaSplitsByEmail
        )

        val dinnerExp = parsedAll.expenses.first { it.title == "Dinner" }
        assertEquals("EXACT", dinnerExp.splitType)
        val dinnerSplitsByEmail = dinnerExp.splitsPaise.mapKeys { (id, _) -> csvMemberById.getValue(id).email }
        assertEquals(mapOf("asha@example.com" to 10000L, "ravi1@example.com" to 15000L), dinnerSplitsByEmail)

        // Single-cycle export filters to December only
        val csvDec = PanguCsvTemplateImporter.buildReimportableCsv(
            groupName = "Office Group",
            currency = "INR",
            cycleFilter = "2026-12",
            members = members,
            expenses = expenses,
            settlements = settlements
        )
        val parsedDec = PanguCsvTemplateImporter.parseAndValidate(
            csvDec,
            allowMissingContacts = true,
            allowMultiCycle = false
        ).getOrThrow()
        assertEquals(listOf("2026-12"), parsedDec.distinctCycles)
        assertEquals(2, parsedDec.expenses.size)
        assertEquals(26000L, parsedDec.totalPaise)
        assertFalse(csvDec.contains("November Carry"))
    }
}
