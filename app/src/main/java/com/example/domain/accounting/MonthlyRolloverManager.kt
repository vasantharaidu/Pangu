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
    val closingZeroSumPaise: Long,
    val regularSpendPaise: Long = totalSpendPaise,
    val lateSpendPaise: Long = 0L,
    val totalPendingSettlementsPaise: Long = 0L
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

    data class ActiveCycleEntryCounts(
        val expenseCount: Int,
        val settlementCount: Int,
        val netAdjustmentCount: Int
    ) {
        val totalCount: Int get() = expenseCount + settlementCount + netAdjustmentCount
        val hasEntries: Boolean get() = totalCount > 0
    }

    fun countActiveCycleEntries(
        cycleId: String,
        expenses: List<ExpenseLedgerEntry>,
        settlements: List<SettlementLedgerEntry>,
        adjustments: List<LedgerAdjustmentEntry>
    ): ActiveCycleEntryCounts {
        val expenseCount = expenses.count { !it.deleted && it.cycleId == cycleId }
        val settlementCount = settlements.count { it.status != SettlementStatus.CANCELLED && it.cycleId == cycleId }
        val cycleAdj = adjustments.filter { it.cycleId == cycleId }
        val netDeltasByMember = mutableMapOf<String, Long>()
        cycleAdj.forEach { adj ->
            adj.memberDeltasPaise.forEach { (memberId, delta) ->
                netDeltasByMember[memberId] = (netDeltasByMember[memberId] ?: 0L) + delta
            }
        }
        val netAdjustmentCount = if (netDeltasByMember.values.any { it != 0L }) cycleAdj.size else 0
        return ActiveCycleEntryCounts(
            expenseCount = expenseCount,
            settlementCount = settlementCount,
            netAdjustmentCount = netAdjustmentCount
        )
    }

    /**
     * Returns true when `cycleId` has any non-deleted expense, non-cancelled settlement, or
     * adjustments whose net member deltas are non-zero. Cleanly cancelled late-entry pairs
     * (`LATE_EXPENSE` + `EXPENSE_REVERSAL` summing to 0 per member) do not block month-close revert.
     */
    fun hasActiveCycleEntries(
        cycleId: String,
        expenses: List<ExpenseLedgerEntry>,
        settlements: List<SettlementLedgerEntry>,
        adjustments: List<LedgerAdjustmentEntry>
    ): Boolean {
        return countActiveCycleEntries(cycleId, expenses, settlements, adjustments).totalCount > 0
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
        val pendingSettlements = settlements.filter {
            it.cycleId == cycleId && it.status == SettlementStatus.PENDING_CONFIRMATION
        }

        val paidMap = mutableMapOf<String, Long>()
        val shareMap = mutableMapOf<String, Long>()
        var regularSpend = 0L
        var lateSpend = 0L

        for (expense in cycleExpenses) {
            val splitSum = expense.splitsPaise.values.sum()
            require(splitSum == expense.amountPaise) {
                "Expense ${expense.id} split sum ($splitSum) does not match amountPaise (${expense.amountPaise})"
            }
            allMemberIds.add(expense.paidByMemberId)
            allMemberIds.addAll(expense.splitsPaise.keys)

            if (!expense.isLateEntry) {
                regularSpend += expense.amountPaise
                paidMap[expense.paidByMemberId] = (paidMap[expense.paidByMemberId] ?: 0L) + expense.amountPaise
                expense.splitsPaise.forEach { (memberId, share) ->
                    shareMap[memberId] = (shareMap[memberId] ?: 0L) + share
                }
            } else {
                lateSpend += expense.amountPaise
            }
        }
        val totalSpend = regularSpend + lateSpend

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

        var totalPendingSettlements = 0L
        val seenPendingTxnIds = mutableSetOf<String>()
        for (settlement in pendingSettlements) {
            val txnKey = settlement.upiTxnId.trim().lowercase(Locale.US)
            if (txnKey.isNotEmpty() && !seenPendingTxnIds.add(txnKey)) {
                continue
            }
            totalPendingSettlements += settlement.actualPaidPaise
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
            closingZeroSumPaise = closingSum,
            regularSpendPaise = regularSpend,
            lateSpendPaise = lateSpend,
            totalPendingSettlementsPaise = totalPendingSettlements
        )
    }

    /**
     * Reconstructs expected opening balances for `targetCycleId` by chaining forward from the
     * earliest known cycle's opening balance across all strictly earlier closed cycles.
     * Used to detect carry-forward drift if a historical cycle was edited out-of-band.
     */
    fun computeExpectedOpeningBalances(
        targetCycleId: String,
        closedCycles: Collection<String>,
        storedOpeningsByCycle: Map<String, Map<String, Long>>,
        memberIds: Collection<String>,
        expenses: List<ExpenseLedgerEntry>,
        settlements: List<SettlementLedgerEntry>,
        adjustments: List<LedgerAdjustmentEntry> = emptyList()
    ): Map<String, Long> {
        val relevantClosed = closedCycles
            .filter { CYCLE_REGEX.matches(it) && compareCycles(it, targetCycleId) < 0 }
            .distinct()
            .sortedWith { a, b -> compareCycles(a, b) }
        if (relevantClosed.isEmpty()) {
            return storedOpeningsByCycle[targetCycleId]?.filterValues { it != 0L }.orEmpty()
        }

        var carry = storedOpeningsByCycle[relevantClosed.first()]?.filterValues { it != 0L }.orEmpty()
        for (cycle in relevantClosed) {
            val summary = computeCycleSummary(
                cycleId = cycle,
                memberIds = memberIds,
                openingBalancesPaise = carry,
                expenses = expenses,
                settlements = settlements,
                adjustments = adjustments
            )
            carry = summary.carryForwardBalancesPaise
        }
        return carry
    }

    /**
     * Returns true when an `EXPENSE_REVERSAL` permanently removes an expense's effect (deletion
     * or cross-cycle closing correction) vs. an intermediate in-place edit that is paired with a
     * replacement `LATE_EXPENSE` adjustment in the same cycle.
     */
    fun isFinalExpenseReversal(
        expenseId: String,
        expenseCycleId: String,
        reversalId: String,
        reversalCycleId: String,
        reversalIdempotencyKey: String,
        sameSourceHasLateExpense: Boolean
    ): Boolean {
        if (reversalId == "rev_del_$expenseId") return true
        if (reversalIdempotencyKey.startsWith("late-expense-delete:") ||
            reversalIdempotencyKey.startsWith("late-expense-reconcile-delete:")
        ) return true
        if (reversalCycleId != expenseCycleId) return true
        return !sameSourceHasLateExpense
    }

    enum class RevertAdjustmentDisposition {
        DELETE_ADJUSTMENT,
        MOVE_TO_TARGET
    }

    data class RevertAdjustmentDecision(
        val adjustmentId: String,
        val disposition: RevertAdjustmentDisposition,
        val markSourceExpenseDeleted: Boolean = false
    )

    data class RevertExpenseSnapshot(
        val id: String,
        val cycleId: String,
        val originalCycleId: String,
        val deleted: Boolean
    )

    data class RevertAdjustmentSnapshot(
        val id: String,
        val cycleId: String,
        val type: String,
        val sourceExpenseId: String,
        val memberDeltasPaise: Map<String, Long>,
        val idempotencyKey: String = ""
    )

    /**
     * Pure planner for Step 3 of `executeRevertCloseMonthTransaction`:
     * - Active expenses just migrated from `fromActiveCycleId` to `targetCycleId` (`migratedExpenseIds`)
     *   are NEVER marked deleted; if they returned to their `originalCycleId`, their `fromActive`
     *   `LATE_EXPENSE` / `EXPENSE_REVERSAL` adjustments are deleted so only the expense itself counts.
     * - Already-deleted expenses (`preExp.deleted == true`) without any remaining non-zero external
     *   adjustment in earlier cycles (`targetCycleId` or prior) have their orphaned/cancelled adjustments
     *   deleted instead of leaking into `targetCycleId`.
     * - Reversals for active non-deleted expenses sitting in `targetCycleId` mark the expense
     *   deleted and fold/pair cleanly with any `targetCycleId` `LATE_EXPENSE` adjustment.
     */
    fun planRevertAdjustments(
        fromActiveCycleId: String,
        targetCycleId: String,
        preRevertExpenses: Collection<RevertExpenseSnapshot>,
        migratedExpenseIds: Set<String>,
        adjustments: Collection<RevertAdjustmentSnapshot>
    ): List<RevertAdjustmentDecision> {
        val preExpenseById = preRevertExpenses.associateBy { it.id }
        val targetCycleLateSourceIds = adjustments
            .filter { it.cycleId == targetCycleId && it.type == "LATE_EXPENSE" && it.sourceExpenseId.isNotBlank() }
            .map { it.sourceExpenseId }
            .toSet()

        val externalDeltasBySource = mutableMapOf<String, MutableMap<String, Long>>()
        adjustments
            .filter { it.cycleId != fromActiveCycleId && it.sourceExpenseId.isNotBlank() }
            .forEach { adj ->
                val map = externalDeltasBySource.getOrPut(adj.sourceExpenseId) { mutableMapOf() }
                adj.memberDeltasPaise.forEach { (memberId, delta) ->
                    map[memberId] = (map[memberId] ?: 0L) + delta
                }
            }
        val externalNetNonZeroSourceIds = externalDeltasBySource
            .filterValues { deltas -> deltas.values.any { it != 0L } }
            .keys

        val fromActiveSameSourceHasLate = adjustments
            .filter { it.cycleId == fromActiveCycleId && it.type == "LATE_EXPENSE" && it.sourceExpenseId.isNotBlank() }
            .map { it.sourceExpenseId }
            .toSet()

        return adjustments
            .filter { it.cycleId == fromActiveCycleId }
            .map { adj ->
                val srcId = adj.sourceExpenseId
                val preExp = if (srcId.isNotBlank()) preExpenseById[srcId] else null

                when {
                    // 1) Active expense migrated from `fromActive` back into `targetCycle`
                    srcId.isNotBlank() && srcId in migratedExpenseIds && preExp != null -> {
                        val isReturnedHomeExpenseAdj = preExp.originalCycleId == targetCycleId &&
                            (adj.type == "LATE_EXPENSE" || adj.type == "EXPENSE_REVERSAL")
                        RevertAdjustmentDecision(
                            adjustmentId = adj.id,
                            disposition = if (isReturnedHomeExpenseAdj && srcId !in externalNetNonZeroSourceIds) {
                                RevertAdjustmentDisposition.DELETE_ADJUSTMENT
                            } else {
                                RevertAdjustmentDisposition.MOVE_TO_TARGET
                            },
                            markSourceExpenseDeleted = false
                        )
                    }
                    // 2) Already-deleted expense: delete orphaned/cancelled adjustments unless an external cycle holds an uncancelled net delta
                    preExp != null && preExp.deleted -> {
                        val keepForExternalOffset = srcId in externalNetNonZeroSourceIds
                        RevertAdjustmentDecision(
                            adjustmentId = adj.id,
                            disposition = if (keepForExternalOffset) {
                                RevertAdjustmentDisposition.MOVE_TO_TARGET
                            } else {
                                RevertAdjustmentDisposition.DELETE_ADJUSTMENT
                            },
                            markSourceExpenseDeleted = false
                        )
                    }
                    // 3) Permanent reversal in `fromActive` of an active expense whose home is `targetCycle`
                    adj.type == "EXPENSE_REVERSAL" && preExp != null && preExp.cycleId == targetCycleId -> {
                        val isFinal = isFinalExpenseReversal(
                            expenseId = preExp.id,
                            expenseCycleId = preExp.cycleId,
                            reversalId = adj.id,
                            reversalCycleId = adj.cycleId,
                            reversalIdempotencyKey = adj.idempotencyKey,
                            sameSourceHasLateExpense = srcId in fromActiveSameSourceHasLate
                        )
                        val keepPairedInTarget = srcId in targetCycleLateSourceIds || srcId in externalNetNonZeroSourceIds
                        RevertAdjustmentDecision(
                            adjustmentId = adj.id,
                            disposition = if (keepPairedInTarget || !isFinal) {
                                RevertAdjustmentDisposition.MOVE_TO_TARGET
                            } else {
                                RevertAdjustmentDisposition.DELETE_ADJUSTMENT
                            },
                            markSourceExpenseDeleted = isFinal
                        )
                    }
                    // 4) Adjustments from even earlier closed cycles (< targetCycle) or settlement corrections
                    else -> RevertAdjustmentDecision(
                        adjustmentId = adj.id,
                        disposition = RevertAdjustmentDisposition.MOVE_TO_TARGET,
                        markSourceExpenseDeleted = false
                    )
                }
            }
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
