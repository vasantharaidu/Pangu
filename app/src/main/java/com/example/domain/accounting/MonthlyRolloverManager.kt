package com.example.domain.accounting

import java.util.Calendar
import java.util.Locale

/**
 * Append-only balance delta applied to the cycle in which it is recorded.
 * Positive values are credits; negative values are payables. Deltas must net to zero.
 */
data class LedgerAdjustmentEntry(
    val id: String,
    val cycleId: String,
    val originalCycleId: String,
    val type: String,
    val memberDeltasPaise: Map<String, Long>,
    val idempotencyKey: String
)

data class MemberMonthlyBreakdown(
    val memberId: String,
    val openingPaise: Long,
    val paidInMonthPaise: Long,
    val shareInMonthPaise: Long,
    val settlementsPaidPaise: Long,
    val settlementsReceivedPaise: Long,
    val adjustmentsPaise: Long = 0L,
    val closingPaise: Long
)

data class MonthlyCycleSummary(
    val cycleId: String,
    val nextCycleId: String,
    val breakdowns: Map<String, MemberMonthlyBreakdown>,
    val openingBalancesPaise: Map<String, Long>,
    val closingBalancesPaise: Map<String, Long>,
    val carryForwardBalancesPaise: Map<String, Long>,
    val totalSpendPaise: Long,
    val totalConfirmedSettlementsPaise: Long,
    val totalAdjustmentsPaise: Long = 0L,
    val openingZeroSumPaise: Long,
    val closingZeroSumPaise: Long
)

/**
 * Monthly Accounting Carry-Forward Engine (`YYYY-MM` cycles).
 *
 * Enforces the canonical double-entry balance formula:
 * `closingPaise = openingPaise + paidInMonthPaise - shareInMonthPaise + settlementsPaidPaise - settlementsReceivedPaise`
 * and double-entry zero-sum invariants:
 * `sum(openingBalancesPaise) == 0L` and `sum(closingBalancesPaise) == 0L`.
 */
object MonthlyRolloverManager {

    private val CYCLE_REGEX = Regex("^(\\d{4})-(0[1-9]|1[0-2])$")

    private val MONTH_ABBR = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun cycleIdFromEpochMillis(epochMillis: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return currentCycleId(calendar)
    }

    fun currentCycleId(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun nextCycleId(cycleId: String): String {
        val (year, month) = parseCycleId(cycleId)
        return if (month == 12) {
            String.format(Locale.US, "%04d-%02d", year + 1, 1)
        } else {
            String.format(Locale.US, "%04d-%02d", year, month + 1)
        }
    }

    fun previousCycleId(cycleId: String): String {
        val (year, month) = parseCycleId(cycleId)
        return if (month == 1) {
            String.format(Locale.US, "%04d-%02d", year - 1, 12)
        } else {
            String.format(Locale.US, "%04d-%02d", year, month - 1)
        }
    }

    fun formatCycleLabel(cycleId: String): String {
        val match = CYCLE_REGEX.matchEntire(cycleId) ?: return cycleId
        val year = match.groupValues[1]
        val monthIndex = match.groupValues[2].toInt() - 1
        return "${MONTH_ABBR[monthIndex]} $year"
    }

    /**
     * Returns true when the active cycle is strictly behind the current calendar month and has not been closed yet,
     * triggering automatic month-end rollover upon opening the group.
     */
    fun shouldAutoRollover(
        activeCycleId: String,
        currentCalendarCycleId: String,
        closedCycles: Collection<String>
    ): Boolean {
        if (activeCycleId in closedCycles) return false
        return compareCycles(activeCycleId, currentCalendarCycleId) < 0
    }

    fun compareCycles(a: String, b: String): Int {
        val (ay, am) = parseCycleId(a)
        val (by, bm) = parseCycleId(b)
        return if (ay != by) ay.compareTo(by) else am.compareTo(bm)
    }

    /**
     * Computes full member-level monthly ledger breakdown and non-zero carry-forward opening balances
     * for `nextCycleId`. Strictly excludes `PENDING_CONFIRMATION` and `CANCELLED` settlements and deleted expenses.
     */
    fun computeCycleSummary(
        cycleId: String,
        memberIds: Collection<String>,
        openingBalancesPaise: Map<String, Long>,
        expenses: List<ExpenseLedgerEntry>,
        settlements: List<SettlementLedgerEntry>,
        adjustments: List<LedgerAdjustmentEntry> = emptyList()
    ): MonthlyCycleSummary {
        parseCycleId(cycleId) // validate format

        val allMemberIds = (memberIds + openingBalancesPaise.keys).toSortedSet()
        val normalizedOpening = allMemberIds.associateWith { openingBalancesPaise[it] ?: 0L }
        val openingSum = normalizedOpening.values.sum()
        require(openingSum == 0L) {
            "Opening balances must satisfy zero-sum invariant (sum=$openingSum for cycle $cycleId)"
        }

        val cycleExpenses = expenses.filter { !it.deleted && it.cycleId == cycleId }
        val confirmedSettlements = settlements.filter {
            it.cycleId == cycleId && it.status == SettlementStatus.CONFIRMED
        }

        val paidMap = mutableMapOf<String, Long>()
        val shareMap = mutableMapOf<String, Long>()
        var totalSpend = 0L

        for (expense in cycleExpenses) {
            val splitSum = expense.splitsPaise.values.sum()
            require(splitSum == expense.amountPaise) {
                "Expense ${expense.id} split sum ($splitSum) does not match amountPaise (${expense.amountPaise})"
            }
            allMemberIds.add(expense.paidByMemberId)
            allMemberIds.addAll(expense.splitsPaise.keys)

            totalSpend += expense.amountPaise
            if (!expense.isLateEntry) {
                paidMap[expense.paidByMemberId] = (paidMap[expense.paidByMemberId] ?: 0L) + expense.amountPaise
                expense.splitsPaise.forEach { (memberId, share) ->
                    shareMap[memberId] = (shareMap[memberId] ?: 0L) + share
                }
            }
        }

        // Append-only corrections and late-entry effects are applied in the cycle they
        // were posted, never by rewriting a previously closed cycle.
        val allAdjustmentKeys = adjustments.map { it.idempotencyKey }
        require(allAdjustmentKeys.all { it.isNotBlank() } && allAdjustmentKeys.distinct().size == allAdjustmentKeys.size) {
            "Ledger adjustment idempotency keys must be globally unique."
        }
        val cycleAdjustments = adjustments.filter { it.cycleId == cycleId }
        val adjustmentMap = mutableMapOf<String, Long>()
        var totalAdjustments = 0L
        for (adjustment in cycleAdjustments) {
            require(adjustment.idempotencyKey.isNotBlank()) {
                "Adjustment ${adjustment.id} must have an idempotency key"
            }
            require(adjustment.memberDeltasPaise.isNotEmpty()) {
                "Adjustment ${adjustment.id} must contain member balance deltas"
            }
            val adjustmentSum = adjustment.memberDeltasPaise.values.sum()
            require(adjustmentSum == 0L) {
                "Adjustment ${adjustment.id} violates zero-sum invariant (sum=$adjustmentSum)"
            }
            adjustment.memberDeltasPaise.forEach { (memberId, delta) ->
                allMemberIds.add(memberId)
                adjustmentMap[memberId] = (adjustmentMap[memberId] ?: 0L) + delta
            }
            totalAdjustments += adjustment.memberDeltasPaise.values.sumOf { kotlin.math.abs(it) } / 2L
        }

        val settlementsPaidMap = mutableMapOf<String, Long>()
        val settlementsReceivedMap = mutableMapOf<String, Long>()
        var totalConfirmedSettlements = 0L

        // Deduplicate confirmed settlements defensively by upiTxnId as well
        val seenTxnIds = mutableSetOf<String>()
        for (settlement in confirmedSettlements) {
            val txnKey = settlement.upiTxnId.trim().lowercase(Locale.US)
            if (txnKey.isNotEmpty() && !seenTxnIds.add(txnKey)) {
                continue
            }
            allMemberIds.add(settlement.fromMemberId)
            allMemberIds.add(settlement.toMemberId)

            settlementsPaidMap[settlement.fromMemberId] =
                (settlementsPaidMap[settlement.fromMemberId] ?: 0L) + settlement.actualPaidPaise
            settlementsReceivedMap[settlement.toMemberId] =
                (settlementsReceivedMap[settlement.toMemberId] ?: 0L) + settlement.actualPaidPaise
            totalConfirmedSettlements += settlement.actualPaidPaise
        }

        val breakdowns = linkedMapOf<String, MemberMonthlyBreakdown>()
        val closingBalances = linkedMapOf<String, Long>()

        for (memberId in allMemberIds) {
            val opening = normalizedOpening[memberId] ?: 0L
            val paid = paidMap[memberId] ?: 0L
            val share = shareMap[memberId] ?: 0L
            val sPaid = settlementsPaidMap[memberId] ?: 0L
            val sReceived = settlementsReceivedMap[memberId] ?: 0L
            val adjustment = adjustmentMap[memberId] ?: 0L
            val closing = opening + paid - share + sPaid - sReceived + adjustment

            breakdowns[memberId] = MemberMonthlyBreakdown(
                memberId = memberId,
                openingPaise = opening,
                paidInMonthPaise = paid,
                shareInMonthPaise = share,
                settlementsPaidPaise = sPaid,
                settlementsReceivedPaise = sReceived,
                adjustmentsPaise = adjustment,
                closingPaise = closing
            )
            closingBalances[memberId] = closing
        }

        val closingSum = closingBalances.values.sum()
        check(closingSum == 0L) {
            "Double-entry zero-sum invariant violated at cycle close $cycleId: sum=$closingSum"
        }

        val carryForward = closingBalances.filterValues { it != 0L }
        check(carryForward.values.sum() == 0L) {
            "Non-zero carry-forward map violated zero-sum invariant"
        }

        return MonthlyCycleSummary(
            cycleId = cycleId,
            nextCycleId = nextCycleId(cycleId),
            breakdowns = breakdowns,
            openingBalancesPaise = normalizedOpening,
            closingBalancesPaise = closingBalances,
            carryForwardBalancesPaise = carryForward,
            totalSpendPaise = totalSpend,
            totalConfirmedSettlementsPaise = totalConfirmedSettlements,
            totalAdjustmentsPaise = totalAdjustments,
            openingZeroSumPaise = openingSum,
            closingZeroSumPaise = closingSum
        )
    }

    /**
     * Rebuilds chronological per-member balances from source transactions.
     *
     * Late expenses are attributed to originalCycleId, not their posting cycle. Their
     * LATE_EXPENSE / EXPENSE_REVERSAL adjustments are intentionally ignored here because
     * the source expense document already contains its current effective state (including
     * edits/deletions). Settlement corrections remain append-only and are attributed to
     * the original settlement month.
     *
     * The first available cycle uses its persisted opening balance; every later cycle opens
     * with the immediately preceding recalculated close. This is a pure calculation and
     * never mutates stored settlements or historical records.
     */
    fun computeCascadedCycleSummaries(
        cycleIds: Collection<String>,
        memberIds: Collection<String>,
        openingBalancesByCycle: Map<String, Map<String, Long>>,
        expenses: List<ExpenseLedgerEntry>,
        settlements: List<SettlementLedgerEntry>,
        adjustments: List<LedgerAdjustmentEntry> = emptyList()
    ): Map<String, MonthlyCycleSummary> {
        val orderedCycles = cycleIds.distinct().sortedWith(Comparator { left, right -> compareCycles(left, right) })
        if (orderedCycles.isEmpty()) return emptyMap()
        orderedCycles.forEach { parseCycleId(it) }

        val allMembers = (memberIds +
            expenses.flatMap { listOf(it.paidByMemberId) + it.splitsPaise.keys } +
            settlements.flatMap { listOf(it.fromMemberId, it.toMemberId) } +
            adjustments.flatMap { it.memberDeltasPaise.keys }).filter { it.isNotBlank() }.toSet()

        var opening = openingBalancesByCycle[orderedCycles.first()].orEmpty()
        val summaries = linkedMapOf<String, MonthlyCycleSummary>()

        for (cycle in orderedCycles) {
            val cycleExpenses = expenses.filter { !it.deleted &&
                (it.originalCycleId.ifBlank { it.cycleId } == cycle)
            }.map { it.copy(cycleId = cycle, isLateEntry = false) }

            val historicalSettlementCorrections = adjustments
                .filter { it.type == "SETTLEMENT_CORRECTION" &&
                    (it.originalCycleId.ifBlank { it.cycleId } == cycle)
                }
                .map { it.copy(cycleId = cycle) }

            val summary = computeCycleSummary(
                cycleId = cycle,
                memberIds = allMembers,
                openingBalancesPaise = opening,
                expenses = cycleExpenses,
                settlements = settlements,
                adjustments = historicalSettlementCorrections
            )
            summaries[cycle] = summary
            opening = summary.carryForwardBalancesPaise
        }
        return summaries
    }

    /**
     * Generates a human-readable CARRY_FORWARD summary message for Group Chat and Activity cards.
     */
    fun buildCarryForwardSummaryBody(
        summary: MonthlyCycleSummary,
        memberNames: Map<String, String>
    ): String {
        val fromLabel = formatCycleLabel(summary.cycleId)
        val toLabel = formatCycleLabel(summary.nextCycleId)
        if (summary.carryForwardBalancesPaise.isEmpty()) {
            return "Month $fromLabel closed cleanly (₹0.00 carried forward to $toLabel). All members settled!"
        }
        val lines = summary.carryForwardBalancesPaise.entries
            .sortedByDescending { it.value }
            .joinToString("\n") { (memberId, paise) ->
                val name = memberNames[memberId] ?: memberId
                val role = if (paise > 0L) "advance credit" else "payable deficit"
                "• $name: ${PaiseFormatter.formatInr(paise, showPlusSign = true)} ($role)"
            }
        return "Month $fromLabel closed → carried forward to $toLabel:\n$lines\nZero-Sum Verified (Σ = ₹0.00)"
    }

    private fun parseCycleId(cycleId: String): Pair<Int, Int> {
        val match = CYCLE_REGEX.matchEntire(cycleId)
            ?: throw IllegalArgumentException("Invalid cycleId '$cycleId'. Expected YYYY-MM.")
        return match.groupValues[1].toInt() to match.groupValues[2].toInt()
    }
}
