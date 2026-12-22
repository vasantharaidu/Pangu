package com.example.util

import com.example.domain.accounting.PaiseFormatter
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Parsed payload from an Indian NPCI UPI QR code (`upi://pay?...`).
 */
data class ParsedUpiPayment(
    val upiId: String,
    val payeeName: String = "",
    val amountPaise: Long? = null,
    val transactionNote: String = "",
    val transactionRef: String = "",
    val currency: String = "INR"
) {
    val isInr: Boolean
        get() = currency.isBlank() || currency.equals("INR", ignoreCase = true)

    fun suggestedTitle(): String {
        val cleanNote = transactionNote.trim()
        val cleanName = payeeName.trim()
        return when {
            cleanNote.isNotBlank() && !cleanNote.equals("NA", ignoreCase = true) -> cleanNote.take(80)
            cleanName.isNotBlank() -> cleanName.take(80)
            else -> "UPI: ${upiId.take(60)}"
        }
    }

    fun suggestedNotes(): String {
        val parts = mutableListOf<String>()
        if (upiId.isNotBlank()) parts += "UPI: $upiId"
        if (payeeName.isNotBlank() && suggestedTitle() != payeeName.trim()) {
            parts += "Payee: $payeeName"
        }
        if (transactionRef.isNotBlank()) parts += "Ref: $transactionRef"
        return parts.joinToString(" • ").take(240)
    }

    fun suggestedCategory(fallback: String = "Groceries"): String {
        val text = "${payeeName} ${transactionNote} ${upiId}".lowercase()
        return when {
            listOf("tea", "coffee", "cafe", "hotel", "restaurant", "biryani", "food", "snack", "bakery", "juice", "swiggy", "zomato", "pizza", "burger", "tiffin", "mess", "canteen").any { it in text } -> "Food & Dining"
            listOf("mart", "grocery", "groceries", "supermarket", "vegetable", "veggie", "milk", "dairy", "nilgiris", "bigbasket", "blinkit", "zepto", "instamart", "kirana", "provision").any { it in text } -> "Groceries"
            listOf("petrol", "diesel", "fuel", "uber", "ola", "rapido", "auto", "cab", "taxi", "metro", "bus", "train", "irctc", "parking", "toll").any { it in text } -> "Transport"
            listOf("eb", "tneb", "electric", "water", "gas", "cylinder", "wifi", "broadband", "jio", "airtel", "vi", "bsnl", "recharge", "bill", "utility").any { it in text } -> "Utilities"
            listOf("rent", "lease", "pg", "hostel", "maintenance", "flat").any { it in text } -> "Rent"
            listOf("movie", "cinema", "pvr", "inox", "bookmyshow", "ticket", "game", "netflix", "hotstar").any { it in text } -> "Entertainment"
            listOf("pharmacy", "medical", "apollo", "hospital", "clinic", "medplus", "doctor", "medicine").any { it in text } -> "Health"
            else -> fallback
        }
    }
}

/**
 * Pure Kotlin NPCI UPI QR parser (no Android Uri dependency so it runs cleanly in JVM unit tests).
 * Strictly accepts only `upi://pay?...` URIs or valid standalone VPA strings (`name@handle`).
 */
object UpiQrParser {
    private val VPA_REGEX = Regex("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z][a-zA-Z0-9.-]{1,32}$")
    private val EMBEDDED_UPI_REGEX = Regex("upi://pay\\?[^\\s\"'<>]+", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): ParsedUpiPayment? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val candidate = when {
            trimmed.startsWith("upi://pay", ignoreCase = true) -> trimmed
            else -> EMBEDDED_UPI_REGEX.find(trimmed)?.value
        }

        if (candidate != null) {
            return parseUpiPayUri(candidate)
        }

        if (VPA_REGEX.matches(trimmed)) {
            return ParsedUpiPayment(upiId = trimmed.lowercase())
        }

        return null
    }

    private fun parseUpiPayUri(rawUri: String): ParsedUpiPayment? {
        val schemeIdx = rawUri.indexOf("://")
        if (schemeIdx < 0) return null
        val scheme = rawUri.substring(0, schemeIdx).lowercase()
        if (scheme != "upi") return null

        val afterScheme = rawUri.substring(schemeIdx + 3)
        val qIdx = afterScheme.indexOf('?')
        val authority = (if (qIdx >= 0) afterScheme.substring(0, qIdx) else afterScheme)
            .substringBefore('#')
            .substringBefore('/')
            .lowercase()
        if (authority != "pay") return null

        if (qIdx < 0) return null
        val queryString = afterScheme.substring(qIdx + 1).substringBefore('#')
        val params = linkedMapOf<String, String>()
        queryString.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val eqIdx = pair.indexOf('=')
            val rawKey = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val rawVal = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
            val key = decodeQueryComponent(rawKey).trim().lowercase()
            val value = decodeQueryComponent(rawVal).trim()
            if (key.isNotEmpty() && value.isNotEmpty() && !params.containsKey(key)) {
                params[key] = value
            }
        }

        val pa = params["pa"].orEmpty().trim()
        if (!VPA_REGEX.matches(pa)) return null

        val pn = params["pn"].orEmpty().trim()
        val tn = params["tn"].orEmpty().trim()
        val tr = params["tr"].orEmpty().trim()
        val cu = params["cu"].orEmpty().ifBlank { "INR" }.uppercase()
        val rawAmount = params["am"].orEmpty().replace(",", "").trim()
        val parsedAmountPaise = rawAmount
            .takeIf { it.isNotEmpty() }
            ?.let { PaiseFormatter.parseRupeesToPaise(it) }
            ?.takeIf { it > 0L }

        return ParsedUpiPayment(
            upiId = pa,
            payeeName = pn,
            amountPaise = parsedAmountPaise,
            transactionNote = tn,
            transactionRef = tr,
            currency = cu
        )
    }

    private fun decodeQueryComponent(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%20"), StandardCharsets.UTF_8.name())
    } catch (_: Exception) {
        value
    }
}
