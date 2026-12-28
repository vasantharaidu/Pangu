package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Helper for Indian +91 WhatsApp nudge intents (`https://wa.me/91<10digits>?text=...` with
 * `ACTION_SEND` fallback) and standard Indian UPI deep-link payments (`upi://pay?...&cu=INR`).
 */
object PanguIntentHelper {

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
     * Shares a group invite deep link through Android's native share sheet.
     * Access is still granted only after the recipient signs in with a verified email
     * already recorded on an active manual member entry in this group.
     */
    fun launchGroupInvite(context: Context, groupId: String, groupName: String, newTask: Boolean = false): Boolean {
        if (!groupId.matches(Regex("^[A-Za-z0-9_-]{1,128}$"))) return false
        val inviteLink = Uri.Builder()
            .scheme("https")
            .authority("gen-lang-client-0094084672.web.app")
            .appendPath("join")
            .appendQueryParameter("groupId", groupId)
            .build()
            .toString()
        val message = buildString {
            appendLine("You're invited to join the Pangu (பங்கு) group \"$groupName\".")
            appendLine()
            appendLine("Invite link: $inviteLink")
            appendLine()
            append("If you have been added as a member, install/open Pangu and sign in with the same verified email address registered by the group member.")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pangu group invite - $groupName")
            putExtra(Intent.EXTRA_TEXT, message)
            if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Invite with").apply {
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Builds shareable plain-text invitation message for WhatsApp or Android share sheet. */
    fun buildGroupInviteMessage(groupName: String, inviteLink: String): String = buildString {
        appendLine("You're invited to join the Pangu (பங்கு) group \"$groupName\".")
        appendLine()
        appendLine("Join the group using this link: $inviteLink")
        appendLine()
        append("Open the link (or paste it in Groups → Join inside Pangu) and sign in with Google.")
    }

    /** Shares a group HTTPS invitation via Android's native share sheet. */
    fun launchGroupInviteLink(
        context: Context,
        groupName: String,
        inviteLink: String,
        newTask: Boolean = false
    ): Boolean {
        val parsed = runCatching { Uri.parse(inviteLink) }.getOrNull() ?: return false
        val validPath = parsed.path == "/join" || parsed.path == "/join/"
        val validHost = parsed.host == "gen-lang-client-0094084672.web.app" || parsed.host == "ourpangu.web.app"
        if (parsed.scheme != "https" ||
            !validHost ||
            !validPath ||
            parsed.getQueryParameter("groupId").isNullOrBlank()
        ) return false

        val message = buildGroupInviteMessage(groupName, inviteLink)
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pangu group invite - $groupName")
            putExtra(Intent.EXTRA_TEXT, message)
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(intent, "Invite with").apply {
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Shares a group HTTPS invitation directly via WhatsApp / WhatsApp Business, falling back to the share sheet. */
    fun launchGroupInviteWhatsApp(
        context: Context,
        groupName: String,
        inviteLink: String,
        newTask: Boolean = false
    ): Boolean {
        val message = buildGroupInviteMessage(groupName, inviteLink)
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val directIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(pkg)
                putExtra(Intent.EXTRA_TEXT, message)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                launchContext.startActivity(directIntent)
                return true
            } catch (_: Exception) {
                // Try next WhatsApp package or share sheet fallback.
            }
        }
        val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded")).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            launchContext.startActivity(waIntent)
            true
        } catch (_: Exception) {
            launchGroupInviteLink(launchContext, groupName, inviteLink, needsNewTask)
        }
    }

    const val APP_WEB_URL = "https://ourpangu.web.app"
    const val APP_RELEASES_URL = "https://github.com/vasantharaidu/Pangu/releases/latest"

    /** Builds a shareable plain-text message with free Web/iPhone PWA and Android APK links. */
    fun buildAppShareMessage(): String = buildString {
        appendLine("Try Pangu (பங்கு) — free shared expense tracker & group ledger with exact INR paise accounting, UPI settlements, Excel/PDF reports, and real-time sync.")
        appendLine()
        appendLine("iPhone & Web (Add to Home Screen):")
        appendLine(APP_WEB_URL)
        appendLine()
        append("Android APK (free, with in-app updates):")
        append("\n")
        append(APP_RELEASES_URL)
    }

    /**
     * Copies the currently installed Pangu APK to app cache and returns a content:// URI
     * via FileProvider. Zero storage permissions required. Call from Dispatchers.IO.
     */
    fun prepareLatestApkUri(context: Context): Uri? = runCatching {
        val sourcePath = context.applicationInfo.sourceDir ?: return@runCatching null
        val sourceFile = File(sourcePath)
        if (!sourceFile.isFile || !sourceFile.canRead()) return@runCatching null

        val shareDir = File(context.cacheDir, "shared_apk").apply { mkdirs() }
        val targetName = "Pangu-v${BuildConfig.VERSION_NAME}.apk"
        shareDir.listFiles()?.forEach { old ->
            if (old.name != targetName) runCatching { old.delete() }
        }
        val targetFile = File(shareDir, targetName)
        if (!targetFile.isFile || targetFile.length() != sourceFile.length()) {
            sourceFile.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
    }.getOrNull()

    /** Returns the formatted size of the currently installed APK (e.g. "25.2 MB"), or empty if unavailable. */
    fun getInstalledApkSizeLabel(context: Context): String {
        val bytes = runCatching {
            val sourcePath = context.applicationInfo.sourceDir ?: return@runCatching 0L
            File(sourcePath).length()
        }.getOrDefault(0L)
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    /** Shares Pangu's iOS/Web app link and Android APK release link via Android's native share sheet. */
    fun launchShareReleaseLink(context: Context, newTask: Boolean = false): Boolean {
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val message = "Pangu (பங்கு) v${BuildConfig.VERSION_NAME}\n\n${buildAppShareMessage()}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Try Pangu v${BuildConfig.VERSION_NAME} (iOS, Web & Android)")
            putExtra(Intent.EXTRA_TEXT, message)
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(intent, "Share Pangu Links").apply {
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Shares the latest Pangu APK file via Android's native share sheet. */
    fun launchShareApk(context: Context, apkUri: Uri?, newTask: Boolean = false): Boolean {
        if (apkUri == null) return false
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val caption = "Pangu (பங்கு) v${BuildConfig.VERSION_NAME} — install this APK to split group expenses, settle via UPI & sync in real time."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, apkUri)
            putExtra(Intent.EXTRA_SUBJECT, "Pangu v${BuildConfig.VERSION_NAME} APK")
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("Pangu APK", apkUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(intent, "Share Pangu v${BuildConfig.VERSION_NAME} APK").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Shares the latest Pangu APK file directly via WhatsApp / WhatsApp Business, falling back to the APK chooser. */
    fun launchShareApkWhatsApp(context: Context, apkUri: Uri?, newTask: Boolean = false): Boolean {
        if (apkUri == null) return false
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val caption = "Pangu (பங்கு) v${BuildConfig.VERSION_NAME} APK — install directly on Android."
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val directIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                setPackage(pkg)
                putExtra(Intent.EXTRA_STREAM, apkUri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri("Pangu APK", apkUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                launchContext.startActivity(directIntent)
                return true
            } catch (_: Exception) {
                // Try next WhatsApp package or chooser fallback.
            }
        }
        return launchShareApk(launchContext, apkUri, needsNewTask)
    }

    /** Shares the Pangu app links through Android's native share sheet. */
    fun launchShareApp(context: Context, newTask: Boolean = false): Boolean {
        val message = buildAppShareMessage()
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pangu (பங்கு) — Free Shared Expense Tracker")
            putExtra(Intent.EXTRA_TEXT, message)
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(intent, "Share Pangu App").apply {
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Shares the Pangu app links directly via WhatsApp / WhatsApp Business, falling back to the share sheet. */
    fun launchShareAppWhatsApp(context: Context, newTask: Boolean = false): Boolean {
        val message = buildAppShareMessage()
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val directIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(pkg)
                putExtra(Intent.EXTRA_TEXT, message)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                launchContext.startActivity(directIntent)
                return true
            } catch (_: Exception) {
                // Try next WhatsApp package or browser/share fallback.
            }
        }
        val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded")).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            launchContext.startActivity(waIntent)
            true
        } catch (_: Exception) {
            launchShareApp(launchContext, needsNewTask)
        }
    }

    private tailrec fun unwrapActivity(context: Context): android.app.Activity? = when (context) {
        is android.app.Activity -> context
        is android.content.ContextWrapper -> unwrapActivity(context.baseContext)
        else -> null
    }

    /**
     * Opens the user's installed email app with a prefilled message.
     * Android owns account selection and delivery; Pangu never sends email in the background.
     */
    fun launchEmail(
        context: Context,
        recipients: List<String>,
        subject: String,
        body: String,
        newTask: Boolean = false
    ): Boolean {
        val validRecipients = recipients.map { it.trim() }
            .filter { it.matches(Regex("^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$")) }
            .distinct()
        if (validRecipients.isEmpty()) return false

        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, validRecipients.toTypedArray())
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Send with email").apply {
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Opens an email composer with multiple generated report files attached.
     * ACTION_SEND_MULTIPLE is required; ACTION_SENDTO (mailto:) ignores EXTRA_STREAM.
     * Android grants the selected email app temporary read access to each content URI.
     */
    fun launchEmailWithAttachments(
        context: Context,
        recipients: List<String>,
        subject: String,
        body: String,
        attachments: List<Uri>,
        newTask: Boolean = false
    ): Boolean {
        val validRecipients = recipients.map { it.trim() }
            .filter { it.matches(Regex("^[A-Za-z0-9.!#$%&'*+/=?^`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$")) }
            .distinct()
        if (validRecipients.isEmpty() || attachments.isEmpty()) return false

        val streams = ArrayList(attachments)
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_EMAIL, validRecipients.toTypedArray())
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, streams)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val first = attachments.first()
            clipData = ClipData.newUri(context.contentResolver, "Pangu report attachments", first)
            attachments.drop(1).forEach { clipData?.addItem(ClipData.Item(it)) }
            if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Email Pangu report").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Shares a generated PNG image (e.g., Monthly Wrap card) via Android's native share sheet. */
    fun launchShareImage(
        context: Context,
        imageUri: Uri,
        caption: String,
        chooserTitle: String = "Share image",
        newTask: Boolean = false
    ): Boolean {
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, chooserTitle, imageUri)
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Shares a generated PNG image directly into WhatsApp / WhatsApp Business, falling back to the share sheet. */
    fun launchShareImageWhatsApp(
        context: Context,
        imageUri: Uri,
        caption: String,
        chooserTitle: String = "Share Monthly Wrap",
        newTask: Boolean = false
    ): Boolean {
        val launchContext = unwrapActivity(context) ?: context
        val needsNewTask = newTask || launchContext !is android.app.Activity
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val directIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                setPackage(pkg)
                putExtra(Intent.EXTRA_STREAM, imageUri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(context.contentResolver, chooserTitle, imageUri)
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                launchContext.startActivity(directIntent)
                return true
            } catch (_: Exception) {
                // Try next WhatsApp package or system share sheet fallback.
            }
        }
        return launchShareImage(launchContext, imageUri, caption, chooserTitle, needsNewTask)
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

    const val CREATOR_FEEDBACK_EMAIL = "vasantharaidu@gmail.com"

    /**
     * Opens an email composer pre-addressed to the Pangu creator (`vasantharaidu@gmail.com`).
     * Falls back to `ACTION_SEND` chooser with EXTRA_EMAIL if no mailto handler is registered.
     */
    fun launchFeedbackEmail(
        context: Context,
        subject: String,
        body: String
    ): Boolean {
        val mailtoIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(CREATOR_FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            context.startActivity(Intent.createChooser(mailtoIntent, "Send feedback to creator"))
            return true
        } catch (_: ActivityNotFoundException) {
            // Fall through to generic ACTION_SEND
        }
        val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(CREATOR_FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return try {
            context.startActivity(Intent.createChooser(fallbackIntent, "Send feedback to creator"))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    data class ParsedPhoneMember(
        val name: String,
        val phone: String,
        val normalizedDigits: String
    )

    data class PhoneBatchParseResult(
        val members: List<ParsedPhoneMember>,
        val duplicatesSkipped: Int,
        val invalidCount: Int
    )

    private fun normalizeBulkPhoneDigits(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val normalized = when {
            digits.length == 10 -> "91$digits"
            digits.length == 11 && digits.startsWith("0") -> "91${digits.drop(1)}"
            digits.length == 12 && digits.startsWith("91") -> digits
            digits.length == 13 && digits.startsWith("091") -> digits.drop(1)
            digits.length in 10..13 -> digits
            else -> return null
        }
        return normalized
    }

    private fun formatBulkPhoneDisplay(normalizedDigits: String): String {
        return if (normalizedDigits.length == 12 && normalizedDigits.startsWith("91")) {
            val ten = normalizedDigits.drop(2)
            "+91 ${ten.substring(0, 5)} ${ten.substring(5)}"
        } else {
            "+$normalizedDigits"
        }
    }

    /**
     * Parses comma-, semicolon-, or newline-separated phone numbers (with optional names like
     * `Arun - 9876543210`, `Priya: +91 91234 56789`, `Karthik, 9988776655`, or bare numbers).
     */
    fun parsePhoneMembersInput(
        rawText: String,
        existingPhones: Collection<String> = emptyList(),
        maxAdd: Int = 49
    ): PhoneBatchParseResult {
        val seen = existingPhones.mapNotNull { normalizeBulkPhoneDigits(it) }.toMutableSet()
        val results = mutableListOf<ParsedPhoneMember>()
        var duplicates = 0
        var invalid = 0

        val phoneRegex = Regex("""(\+?\d[\d\s\-()]{8,17}\d)""")
        val chunks = rawText
            .split(Regex("[\r\n;]+"))
            .flatMap { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@flatMap emptyList()
                val phoneMatches = phoneRegex.findAll(trimmed).toList()
                if (phoneMatches.size > 1) {
                    trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                } else {
                    listOf(trimmed)
                }
            }

        for (entry in chunks) {
            if (results.size >= maxAdd) break
            val match = phoneRegex.find(entry)
            if (match == null) {
                invalid++
                continue
            }
            val normalized = normalizeBulkPhoneDigits(match.value)
            if (normalized == null) {
                invalid++
                continue
            }
            if (!seen.add(normalized)) {
                duplicates++
                continue
            }
            val rawName = entry
                .replaceFirst(match.value, "")
                .trim()
                .trimStart('-', ':', ',', '–', '—', '|', '•')
                .trimEnd('-', ':', ',', '–', '—', '|', '•')
                .trim()
            val displayName = rawName.ifBlank { "Member • ${normalized.takeLast(4)}" }.take(60)
            results.add(
                ParsedPhoneMember(
                    name = displayName,
                    phone = formatBulkPhoneDisplay(normalized),
                    normalizedDigits = normalized
                )
            )
        }
        return PhoneBatchParseResult(results, duplicates, invalid)
    }

    enum class GroupSmsTemplate(val label: String) {
        SUMMARY("Summary"),
        REMINDER("Reminder"),
        QUICK_UPDATE("Quick Note")
    }

    /**
     * Builds a friendly Tanglish Group SMS message with optional total monthly spend,
     * cycle balance lines, and selectable template style.
     */
    fun buildGroupSmsMessage(
        groupName: String,
        cycleId: String,
        summaryLines: List<String> = emptyList(),
        totalSpendLabel: String? = null,
        template: GroupSmsTemplate = GroupSmsTemplate.SUMMARY
    ): String = buildString {
        val cycleLabel = MonthlyRolloverManager.formatCycleLabel(cycleId)
        val spendLine = totalSpendLabel?.takeIf { it.isNotBlank() }?.let { "Total Spend: $it" }
        when (template) {
            GroupSmsTemplate.SUMMARY -> {
                appendLine("Vanakkam team! Pangu (பங்கு) — $groupName ($cycleLabel)")
                if (spendLine != null) appendLine(spendLine)
                appendLine()
                if (summaryLines.isNotEmpty()) {
                    summaryLines.take(8).forEach { appendLine("• $it") }
                } else {
                    appendLine("All settled (₹0.00) — super team!")
                }
            }
            GroupSmsTemplate.REMINDER -> {
                appendLine("Vanakkam machis! Friendly settlement reminder for $groupName ($cycleLabel):")
                if (spendLine != null) appendLine(spendLine)
                appendLine()
                if (summaryLines.isNotEmpty()) {
                    summaryLines.take(8).forEach { appendLine("• $it") }
                    appendLine()
                    appendLine("Please settle when free and confirm in Pangu.")
                } else {
                    appendLine("Everyone is settled up right now — nandri!")
                }
            }
            GroupSmsTemplate.QUICK_UPDATE -> {
                appendLine("Hi team — quick update on $groupName ($cycleLabel) in Pangu (பங்கு).")
                if (spendLine != null) appendLine(spendLine)
                appendLine("Check the latest expenses & splits here.")
            }
        }
        appendLine()
        append("Open on Android, iOS & Web: https://ourpangu.web.app")
    }

    fun buildGroupSmsUri(rawPhones: Collection<String>): Uri? {
        val recipients = rawPhones
            .mapNotNull { normalizeBulkPhoneDigits(it) }
            .distinct()
            .map { "+$it" }
        if (recipients.isEmpty()) return null
        return Uri.parse("smsto:${recipients.joinToString(";")}")
    }

    /**
     * Opens the user's default Messages app pre-filled with all member numbers (`smsto:`)
     * and the group message text. Requires zero SMS/Contacts permissions.
     * Falls back to Android `ACTION_SEND` share sheet if no SMS handler exists (e.g., Wi-Fi tablet).
     */
    fun launchGroupSms(
        context: Context,
        rawPhones: Collection<String>,
        messageText: String,
        newTask: Boolean = false
    ): Boolean {
        val smsUri = buildGroupSmsUri(rawPhones)
        if (smsUri != null) {
            val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                putExtra("sms_body", messageText)
                putExtra(Intent.EXTRA_TEXT, messageText)
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(smsIntent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Fall through to share sheet chooser
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, messageText)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Group Message").apply {
            if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
