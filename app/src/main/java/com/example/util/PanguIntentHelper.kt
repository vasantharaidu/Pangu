package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Helper for Indian +91 WhatsApp nudge intents (`https://wa.me/91<10digits>?text=...` with
 * `ACTION_SEND` fallback) and standard Indian UPI deep-link payments (`upi://pay?...&cu=INR`).
 */
object PanguIntentHelper {

    fun buildGroupInvitationLink(groupId: String, token: String): String =
        Uri.Builder()
            .scheme("pangu")
            .authority("join")
            .appendQueryParameter("groupId", groupId)
            .appendQueryParameter("token", token)
            .build()
            .toString()

    fun buildGroupInvitationText(groupName: String, groupId: String, token: String): String {
        val inviteLink = buildGroupInvitationLink(groupId, token)
        return "Join my Pangu group: $groupName\n\nOpen this invitation in Pangu: $inviteLink\n\nIf Pangu is not installed, install the latest version here: https://github.com/vasantharaidu/Pangu-Downloads/releases/latest, then tap this invitation link again."
    }

    fun buildAppShareText(): String =
        "Try Pangu (பங்கு), a simple group expense-sharing app.\nDownload the latest Android version: https://github.com/vasantharaidu/Pangu-Downloads/releases/latest"

    fun launchShareText(context: Context, chooserTitle: String, text: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return try {
            context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Normalizes an Indian mobile number to `"91<10digits>"` format.
     * Accepts inputs like `9876543210`, `+91 98765-43210`, `09876543210`, `919876543210`.
     * Returns null if fewer or more than 10 valid trailing Indian mobile digits exist.
     */
    fun normalizeIndianPhone(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val digitsOnly = rawPhone.filter { it.isDigit() }
        val tenDigits = when {
            digitsOnly.length == 10 -> digitsOnly
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.drop(1)
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.drop(2)
            digitsOnly.length == 13 && digitsOnly.startsWith("091") -> digitsOnly.drop(3)
            else -> return null
        }
        if (tenDigits.length != 10) return null
        return "91$tenDigits"
    }

    /**
     * Formats normalized `91XXXXXXXXXX` for clean UI display: `+91 98765 43210`.
     */
    fun formatDisplayIndianPhone(rawPhone: String?): String {
        val normalized = normalizeIndianPhone(rawPhone) ?: return rawPhone?.trim().orEmpty()
        val ten = normalized.drop(2)
        return "+91 ${ten.substring(0, 5)} ${ten.substring(5)}"
    }

    /**
     * Builds the structured Pangu WhatsApp reminder text including:
     * Group Name, Cycle Month, Carried-Forward + Current Net Balance in `₹`, and receiver's UPI ID.
     */
    fun buildWhatsAppReminderText(
        groupName: String,
        cycleId: String,
        debtorName: String,
        receiverName: String,
        carriedForwardPaise: Long,
        currentMonthDeltaPaise: Long,
        netPayablePaise: Long,
        receiverUpiId: String
    ): String {
        val cycleLabel = MonthlyRolloverManager.formatCycleLabel(cycleId)
        val cfFormatted = PaiseFormatter.formatInr(carriedForwardPaise, showPlusSign = true)
        val monthFormatted = PaiseFormatter.formatInr(currentMonthDeltaPaise, showPlusSign = true)
        val netFormatted = PaiseFormatter.formatInr(netPayablePaise)
        val upiLine = if (receiverUpiId.isNotBlank()) {
            "UPI ID: ${receiverUpiId.trim()}"
        } else {
            "UPI ID: (Ask $receiverName for UPI)"
        }

        return buildString {
            appendLine("Vanakkam $debtorName! Friendly Pangu (பங்கு) ledger nudge:")
            appendLine("Group: $groupName")
            appendLine("Cycle: $cycleLabel ($cycleId)")
            appendLine("Carried Forward: $cfFormatted")
            appendLine("Current Month: $monthFormatted")
            appendLine("Net Balance Due: $netFormatted")
            appendLine("Pay To: $receiverName")
            append(upiLine)
        }
    }

    fun buildWhatsAppUri(normalizedPhone91: String, messageText: String): Uri {
        val encoded = URLEncoder.encode(messageText, StandardCharsets.UTF_8.name())
        return Uri.parse("https://wa.me/$normalizedPhone91?text=$encoded")
    }

    /**
     * Launches WhatsApp via `https://wa.me/91<10digits>?text=...` with automatic Android
     * `ACTION_SEND` share-sheet fallback if WhatsApp or a compatible handler is unavailable.
     */
    fun launchWhatsAppReminder(
        context: Context,
        rawPhone: String?,
        messageText: String,
        newTask: Boolean = false
    ): Boolean {
        val normalized = normalizeIndianPhone(rawPhone)
        if (normalized != null) {
            val waUri = buildWhatsAppUri(normalized, messageText)
            val viewIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(viewIntent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Fall through to ACTION_SEND chooser
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, messageText)
        }
        val chooser = Intent.createChooser(shareIntent, "Send Pangu Reminder").apply {
            if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Builds the NPCI-compliant Indian UPI deep-link URI:
     * `upi://pay?pa=...&pn=...&am=...&cu=INR&tr=...&tn=...`
     */
    fun buildUpiPayUri(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        txnRef: String,
        note: String
    ): Uri {
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId.trim())
            .appendQueryParameter("pn", payeeName.trim())
            .appendQueryParameter("am", PaiseFormatter.formatUpiDecimal(amountPaise))
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tr", txnRef.trim())
            .appendQueryParameter("tn", note.trim().take(80))
        return builder.build()
    }

    /**
     * Launches a UPI payment app via Android `ACTION_VIEW`.
     * IMPORTANT: Opening this intent must NEVER automatically mark the settlement `CONFIRMED`.
     */
    fun launchUpiPayment(context: Context, upiUri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, upiUri)
        return try {
            context.startActivity(Intent.createChooser(intent, "Pay with UPI"))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
