package com.example.util

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Parses Pangu group invitations without granting membership. Firestore/Callable Functions
 * remain authoritative for membership and one-time token validation.
 */
object PanguDeepLink {
    data class GroupInvite(val groupId: String, val inviteToken: String?)

    private val validGroupId = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val validInviteToken = Regex("^[A-Za-z0-9_-]{40,50}$")
    private val embeddedInviteLink = Regex("""(?:https://(?:gen-lang-client-0094084672|ourpangu)\.web\.app/join/?|pangu://join)\?[^\s]+""", RegexOption.IGNORE_CASE)
    private val APP_LINK_HOSTS = setOf("gen-lang-client-0094084672.web.app", "ourpangu.web.app")

    fun inviteFrom(rawLink: String?): GroupInvite? {
        if (rawLink.isNullOrBlank()) return null
        val uri = runCatching { URI(rawLink) }.getOrNull() ?: return null
        val isCustomLink = uri.scheme.equals("pangu", ignoreCase = true) &&
            uri.host.equals("join", ignoreCase = true)
        val isHttpsAppLink = uri.scheme.equals("https", ignoreCase = true) &&
            APP_LINK_HOSTS.any { it.equals(uri.host, ignoreCase = true) } &&
            (uri.path == "/join" || uri.path == "/join/")
        if (!isCustomLink && !isHttpsAppLink) return null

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

        val groupId = parameters["groupId"]?.trim()?.takeIf(validGroupId::matches)
            ?: return null
        val token = parameters["inviteToken"]?.trim()?.takeIf(validInviteToken::matches)
        return GroupInvite(groupId, token)
    }

    /**
     * Parses manual user input from the in-app "Join Group" dialog: accepts a direct invite link,
     * a pasted share message containing a Pangu invite link, or a raw group ID.
     */
    fun parseJoinInput(rawInput: String?): GroupInvite? {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        inviteFrom(trimmed)?.let { return it }
        val embedded = embeddedInviteLink.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']')
        if (embedded != null) {
            inviteFrom(embedded)?.let { return it }
        }
        return trimmed.takeIf(validGroupId::matches)?.let { GroupInvite(it, null) }
    }

    fun groupIdFrom(rawLink: String?): String? = inviteFrom(rawLink)?.groupId

    fun inviteTokenFrom(rawLink: String?): String? = inviteFrom(rawLink)?.inviteToken

    fun isQuickAdd(rawLink: String?): Boolean {
        if (rawLink.isNullOrBlank()) return false
        val uri = runCatching { URI(rawLink) }.getOrNull() ?: return false
        return uri.scheme.equals("pangu", ignoreCase = true) &&
            uri.host.equals("quick-add", ignoreCase = true)
    }
}
