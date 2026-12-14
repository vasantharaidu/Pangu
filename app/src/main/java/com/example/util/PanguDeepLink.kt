package com.example.util

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Parses Pangu group links without granting membership. The signed-in account must already
 * belong to the group; Firestore remains the authority for access.
 */
object PanguDeepLink {
    private val validGroupId = Regex("^[A-Za-z0-9_-]{1,128}$")

    fun groupIdFrom(rawLink: String?): String? {
        if (rawLink.isNullOrBlank()) return null
        val uri = runCatching { URI(rawLink) }.getOrNull() ?: return null
        if (!uri.scheme.equals("pangu", ignoreCase = true) ||
            !uri.host.equals("join", ignoreCase = true)
        ) return null

        val query = uri.rawQuery ?: return null
        val parameters = query.split("&").mapNotNull { part ->
            val separator = part.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val key = runCatching {
                URLDecoder.decode(part.substring(0, separator), StandardCharsets.UTF_8.name())
            }.getOrNull() ?: return@mapNotNull null
            val value = runCatching {
                URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8.name())
            }.getOrNull() ?: return@mapNotNull null
            key to value
        }.toMap()

        return parameters["groupId"]
            ?.trim()
            ?.takeIf(validGroupId::matches)
    }
}
