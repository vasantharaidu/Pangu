package com.example.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Exact Long integer-paise formatting and parsing utilities (`100L == ₹1.00`).
 * Never uses floating-point math for currency arithmetic.
 */
object PaiseFormatter {

    const val PAISE_PER_RUPEE: Long = 100L

    /**
     * Formats exact paise using Indian numbering system grouping (e.g., `12345678L` -> `"₹1,23,456.78"`).
     */
    fun formatInr(paise: Long, showPlusSign: Boolean = false): String {
        val negative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / PAISE_PER_RUPEE
        val remPaise = absPaise % PAISE_PER_RUPEE
        val groupedRupees = formatIndianGrouping(rupees)
        val paiseStr = remPaise.toString().padStart(2, '0')
        val prefix = when {
            negative -> "-₹"
            showPlusSign && paise > 0L -> "+₹"
            else -> "₹"
        }
        return "$prefix$groupedRupees.$paiseStr"
    }

    /**
     * Formats exact paise as plain decimal rupees for UPI `am=` parameter (e.g., `15050L` -> `"150.50"`).
     */
    fun formatUpiDecimal(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / PAISE_PER_RUPEE
        val remPaise = absPaise % PAISE_PER_RUPEE
        return "$rupees.${remPaise.toString().padStart(2, '0')}"
    }

    /**
     * Formats paise for editable rupee text input (e.g., `12500L` -> `"125.00"`).
     */
    fun toEditableRupees(paise: Long): String = formatUpiDecimal(paise)

    /**
     * Parses a user-entered rupee string (e.g., `"1,250.50"`, `"₹499"`, `"99.5"`) into exact `Long` paise.
     * Uses `BigDecimal` strictly for decimal string conversion without IEEE-754 binary float drift.
     * Returns null if invalid or negative.
     */
    fun parseRupeesToPaise(rawInput: String): Long? {
        val cleaned = rawInput.trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd < BigDecimal.ZERO) return null
            val scaled = bd.multiply(BigDecimal(PAISE_PER_RUPEE))
                .setScale(0, RoundingMode.HALF_UP)
            scaled.longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Splits `totalPaise` evenly across `memberIds`, distributing the exact 1-paise remainder
     * deterministically so `sum(splits.values) == totalPaise` always holds.
     */
    fun splitEqually(totalPaise: Long, memberIds: List<String>): Map<String, Long> {
        require(totalPaise > 0L) { "Amount must be positive" }
        require(memberIds.isNotEmpty()) { "At least one member required" }
        val sorted = memberIds.distinct().sorted()
        val count = sorted.size.toLong()
        val baseShare = totalPaise / count
        val remainder = (totalPaise % count).toInt()
        return buildMap {
            sorted.forEachIndexed { idx, memberId ->
                put(memberId, baseShare + if (idx < remainder) 1L else 0L)
            }
        }
    }

    /**
     * Splits an amount using exact decimal percentages. Percentages must total exactly 100.
     * Fractional paise are distributed by largest remainder so the final shares always sum
     * to the original integer-paise amount.
     */
    fun splitByPercentages(
        totalPaise: Long,
        percentages: Map<String, BigDecimal>
    ): Map<String, Long> {
        require(totalPaise > 0L) { "Amount must be positive" }
        require(percentages.isNotEmpty()) { "At least one member required" }
        val normalized = percentages.filterValues { it > BigDecimal.ZERO }.toSortedMap()
        require(normalized.size == percentages.size) { "Percentages must be positive" }
        val totalPercent = normalized.values.fold(BigDecimal.ZERO, BigDecimal::add)
        require(totalPercent.compareTo(BigDecimal("100")) == 0) {
            "Member percentages must total exactly 100.00%"
        }

        data class Share(val memberId: String, val basePaise: Long, val remainder: BigDecimal)
        val hundred = BigDecimal("100")
        val shares = normalized.map { (memberId, percent) ->
            val exact = BigDecimal.valueOf(totalPaise).multiply(percent).divide(hundred, 12, RoundingMode.DOWN)
            val base = exact.setScale(0, RoundingMode.DOWN).longValueExact()
            Share(memberId, base, exact.subtract(BigDecimal.valueOf(base)))
        }
        val remaining = totalPaise - shares.sumOf { it.basePaise }
        require(remaining >= 0L && remaining <= shares.size.toLong()) {
            "Percentage rounding remainder is outside the expected range."
        }
        val remainderRecipients = shares.sortedWith(
            compareByDescending<Share> { it.remainder }.thenBy { it.memberId }
        ).take(remaining.toInt()).map { it.memberId }.toSet()

        return shares.associate { share ->
            share.memberId to (share.basePaise + if (share.memberId in remainderRecipients) 1L else 0L)
        }
    }

    private fun formatIndianGrouping(rupees: Long): String {
        val s = rupees.toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        val remaining = s.dropLast(3)
        val groupedPrefix = buildString {
            var idx = remaining.length
            while (idx > 0) {
                val start = (idx - 2).coerceAtLeast(0)
                if (isNotEmpty()) insert(0, ',')
                insert(0, remaining.substring(start, idx))
                idx = start
            }
        }
        return "$groupedPrefix,$lastThree"
    }
}
