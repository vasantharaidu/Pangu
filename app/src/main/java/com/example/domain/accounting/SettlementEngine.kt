package com.example.domain.accounting

import kotlin.math.abs

enum class SettlementVarianceType {
    EXACT,
    DEFICIT,
    EXCESS;

    companion object {
        fun fromNameOrDefault(raw: String?): SettlementVarianceType =
            entries.firstOrNull { it.name == raw } ?: EXACT
    }
}

enum class SettlementStatus {
    PENDING_CONFIRMATION,
    CONFIRMED,
    CANCELLED;

    companion object {
        fun fromNameOrDefault(raw: String?): SettlementStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_CONFIRMATION
    }
}

data class SettlementVariance(
    val expectedAmountPaise: Long,
    val actualPaidPaise: Long,
    val variancePaise: Long,
    val varianceType: SettlementVarianceType,
    val previewBannerText: String
)

data class PairwiseDebt(
    val fromMemberId: String,
    val toMemberId: String,
    val amountPaise: Long
)

data class ExpenseLedgerEntry(
    val id: String,
    val cycleId: String,
    val amountPaise: Long,
    val paidByMemberId: String,
    val splitsPaise: Map<String, Long>,
    val deleted: Boolean = false,
    val isLateEntry: Boolean = false
)

data class SettlementLedgerEntry(
    val id: String,
    val cycleId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val expectedAmountPaise: Long,
    val actualPaidPaise: Long,
    val status: SettlementStatus,
    val upiTxnId: String
)

/**
 * Pure deterministic accounting engine for variable UPI settlements, excess/deficit handling,
 * and min-cash-flow pairwise debt simplification using exact Long integer paise.
 */
object SettlementEngine {

    /**
     * Computes live excess/deficit variance and exact preview banner copy for variable UPI settlements.
     */
    fun computeSettlementVariance(
        expectedAmountPaise: Long,
        actualPaidPaise: Long
    ): SettlementVariance {
        require(expectedAmountPaise > 0L) { "Expected settlement amount must be positive" }
        require(actualPaidPaise >= 0L) { "Actual paid amount cannot be negative" }

        val variancePaise = actualPaidPaise - expectedAmountPaise
        return when {
            variancePaise == 0L -> SettlementVariance(
                expectedAmountPaise = expectedAmountPaise,
                actualPaidPaise = actualPaidPaise,
                variancePaise = 0L,
                varianceType = SettlementVarianceType.EXACT,
                previewBannerText = "Exact Settlement (₹0.00 remaining)"
            )
            variancePaise < 0L -> {
                val deficitAbs = abs(variancePaise)
                SettlementVariance(
                    expectedAmountPaise = expectedAmountPaise,
                    actualPaidPaise = actualPaidPaise,
                    variancePaise = variancePaise,
                    varianceType = SettlementVarianceType.DEFICIT,
                    previewBannerText = "Deficit of ${PaiseFormatter.formatInr(deficitAbs)} — carries forward as payable to next month"
                )
            }
            else -> {
                SettlementVariance(
                    expectedAmountPaise = expectedAmountPaise,
                    actualPaidPaise = actualPaidPaise,
                    variancePaise = variancePaise,
                    varianceType = SettlementVarianceType.EXCESS,
                    previewBannerText = "Excess of ${PaiseFormatter.formatInr(variancePaise, showPlusSign = true)} — carries forward as advance credit to next month"
                )
            }
        }
    }

    /**
     * Checks idempotency guard against duplicate settlement credit using `processedTransactions`.
     */
    fun isDuplicateTransaction(
        upiTxnId: String,
        processedTransactions: Collection<String>
    ): Boolean {
        val normalized = upiTxnId.trim()
        if (normalized.isEmpty()) return false
        return processedTransactions.any { it.equals(normalized, ignoreCase = true) }
    }

    /**
     * Simplifies member net balances (`> 0L` creditor, `< 0L` debtor) into minimal pairwise transfers.
     * Invariant: `sum(netBalancesPaise.values) == 0L`.
     */
    fun simplifyDebts(netBalancesPaise: Map<String, Long>): List<PairwiseDebt> {
        val totalSum = netBalancesPaise.values.sum()
        require(totalSum == 0L) {
            "Double-entry zero-sum invariant violated before debt simplification: sum=$totalSum"
        }

        val debtors = netBalancesPaise
            .filterValues { it < 0L }
            .map { (id, bal) -> MutableBalance(id, -bal) }
            .sortedWith(compareByDescending<MutableBalance> { it.amountPaise }.thenBy { it.memberId })
            .toMutableList()

        val creditors = netBalancesPaise
            .filterValues { it > 0L }
            .map { (id, bal) -> MutableBalance(id, bal) }
            .sortedWith(compareByDescending<MutableBalance> { it.amountPaise }.thenBy { it.memberId })
            .toMutableList()

        val transfers = mutableListOf<PairwiseDebt>()

        // Cancel exact 1:1 creditor/debtor pairs first (largest amount DESC, memberId ASC)
        // so matching amounts aren't fragmented unnecessarily by larger balances.
        for (debtor in debtors) {
            if (debtor.amountPaise <= 0L) continue
            val exactCreditor = creditors.firstOrNull { it.amountPaise == debtor.amountPaise }
            if (exactCreditor != null) {
                val amount = debtor.amountPaise
                transfers += PairwiseDebt(
                    fromMemberId = debtor.memberId,
                    toMemberId = exactCreditor.memberId,
                    amountPaise = amount
                )
                debtor.amountPaise = 0L
                exactCreditor.amountPaise = 0L
            }
        }

        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val debtor = debtors[dIdx]
            if (debtor.amountPaise == 0L) {
                dIdx++
                continue
            }
            val creditor = creditors[cIdx]
            if (creditor.amountPaise == 0L) {
                cIdx++
                continue
            }
            val transferAmount = minOf(debtor.amountPaise, creditor.amountPaise)
            if (transferAmount > 0L) {
                transfers += PairwiseDebt(
                    fromMemberId = debtor.memberId,
                    toMemberId = creditor.memberId,
                    amountPaise = transferAmount
                )
                debtor.amountPaise -= transferAmount
                creditor.amountPaise -= transferAmount
            }
            if (debtor.amountPaise == 0L) dIdx++
            if (creditor.amountPaise == 0L) cIdx++
        }

        return transfers
    }

    private data class MutableBalance(
        val memberId: String,
        var amountPaise: Long
    )
}
