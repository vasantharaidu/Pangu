package com.example.domain.accounting

import kotlin.math.abs

/**
 * Supported group currencies stored on `/groups/{groupId}.currency`.
 * All amounts remain stored as exact `Long` integer minor units (100 minor units per major unit)
 * to preserve zero-drift double-entry accounting across every group currency.
 */
enum class PanguCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val useIndianGrouping: Boolean = false
) {
    INR("INR", "₹", "Indian Rupee", useIndianGrouping = true),
    USD("USD", "$", "US Dollar"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "British Pound"),
    AED("AED", "د.إ", "UAE Dirham"),
    SGD("SGD", "S$", "Singapore Dollar"),
    MYR("MYR", "RM", "Malaysian Ringgit"),
    SAR("SAR", "﷼", "Saudi Riyal"),
    QAR("QAR", "QR", "Qatari Riyal"),
    JPY("JPY", "¥", "Japanese Yen"),
    AUD("AUD", "A$", "Australian Dollar"),
    CAD("CAD", "C$", "Canadian Dollar");

    companion object {
        val supportedCodes: Set<String> = entries.map { it.code }.toSet()

        fun fromCode(code: String?): PanguCurrency =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: INR

        fun format(minorUnits: Long, currencyCode: String?, showPlusSign: Boolean = false): String {
            val currency = fromCode(currencyCode)
            if (currency == INR) return PaiseFormatter.formatInr(minorUnits, showPlusSign)

            val negative = minorUnits < 0L
            val absMinor = abs(minorUnits)
            val major = absMinor / PaiseFormatter.PAISE_PER_RUPEE
            val rem = absMinor % PaiseFormatter.PAISE_PER_RUPEE
            val grouped = formatStandardGrouping(major)
            val prefix = when {
                negative -> "-${currency.symbol}"
                showPlusSign && minorUnits > 0L -> "+${currency.symbol}"
                else -> currency.symbol
            }
            return "$prefix$grouped.${rem.toString().padStart(2, '0')}"
        }

        private fun formatStandardGrouping(value: Long): String {
            val s = value.toString()
            if (s.length <= 3) return s
            val sb = StringBuilder()
            var count = 0
            for (i in s.length - 1 downTo 0) {
                if (count > 0 && count % 3 == 0) sb.append(',')
                sb.append(s[i])
                count++
            }
            return sb.reverse().toString()
        }
    }
}

val LocalGroupCurrency = androidx.compose.runtime.staticCompositionLocalOf { "INR" }

@androidx.compose.runtime.Composable
fun rememberCurrencyFormatter(): (Long, Boolean) -> String {
    val code = LocalGroupCurrency.current
    return androidx.compose.runtime.remember(code) {
        { amount, showPlus -> PanguCurrency.format(amount, code, showPlus) }
    }
}

