package com.example.auth

import android.os.Build
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Small in-memory diagnostic buffer for support exports.
 * Never pass ID tokens, access tokens, passwords, email addresses, or full user objects here.
 */
object PanguDebugLog {
    private const val TAG = "PanguDiagnostics"
    private const val MAX_ENTRIES = 500
    private val entries = CopyOnWriteArrayList<String>()
    private val formatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
    }

    @Synchronized
    fun record(event: String, detail: String = "") {
        val safeEvent = sanitize(event).take(120)
        val safeDetail = sanitize(detail).take(700)
        val line = "${formatter.get()?.format(Date())} | $safeEvent" +
            if (safeDetail.isBlank()) "" else " | $safeDetail"
        entries.add(line)
        while (entries.size > MAX_ENTRIES) entries.removeAt(0)
        Log.d(TAG, line)
    }

    fun exportText(): String {
        val header = listOf(
            "Pangu diagnostic export",
            "Package: com.aistudio.pangu.kmxqvr",
            "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Note: This is Pangu's in-app diagnostic buffer, not the complete Android system log.",
            "Sensitive credentials and tokens must never be included.",
            "------------------------------------------------------------"
        ).joinToString("\n")
        return header + "\n" + entries.joinToString("\n")
    }

    private fun sanitize(value: String): String {
        return value
            .replace(Regex("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}"), "[redacted-email]")
            .replace(Regex("(?i)Bearer\\s+[^\\s,;]+"), "Bearer [redacted]")
            .replace(Regex("\\beyJ[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{10,}(?:\\.[A-Za-z0-9_-]+)?\\b"), "[redacted-token]")
            .replace(Regex("(?i)(id.?token|access.?token|refresh.?token|password)\\s*[:=]\\s*[^,;\\s]+"), "$1=[redacted]")
    }
}
