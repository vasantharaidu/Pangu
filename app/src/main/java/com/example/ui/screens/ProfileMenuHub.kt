package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.PanguCard
import com.example.ui.components.UserAvatar

enum class ProfileSection(val title: String, val subtitle: String) {
    MENU("Profile & Studio", "Manage your account, packs, settings & updates"),
    PERSONAL_INFO("Personal Info", "Name, email, mobile, UPI ID & plan"),
    OWNER_ADMIN("Owner Admin", "Approve, grant or revoke Premium access requests"),
    THEME_PACKS("Theme Packs", "Default mode, packs, palettes & layouts"),
    SETTINGS("Settings", "Reminders, share links, CSV import & credits"),
    UPDATE("Update", "Current version & automatic update check"),
    WHATS_NEW("What's New", "Latest 4 releases (full archive in changelog/)"),
    FEEDBACK("Feedback", "Send anonymous feedback or bug reports")
}

@Composable
fun ProfileMenuHeader(
    displayName: String,
    email: String,
    planLabel: String,
    photoDataUrl: String? = null,
    onAvatarClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    PanguCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UserAvatar(
                photoDataUrl = photoDataUrl,
                displayName = displayName,
                email = email,
                size = 56.dp,
                showCameraBadge = onAvatarClick != null,
                onClick = onAvatarClick,
                testTag = "profile_header_avatar"
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = displayName.ifBlank { "Member" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (email.isNotBlank()) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = planLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    badgeText: String? = null,
    destructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val containerTint = if (destructive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerTint,
        border = BorderStroke(
            width = 1.dp,
            color = if (destructive) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = if (destructive) MaterialTheme.colorScheme.error.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ProfileSubPageHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("profile_subpage_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Profile menu",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class ReleaseNoteEntry(
    val version: String,
    val tag: String,
    val items: List<String>
)

private val WHATS_NEW_ENTRIES = listOf(
    ReleaseNoteEntry(
        version = "v1.0.49",
        tag = "NEW",
        items = listOf(
            "6-scene Pangu (பங்கு) warm frosted Liquid Glass startup splash with Skip, progress bar, and Replay Startup Animation in Profile → Theme Packs",
            "Animated Release Changelog Video (v1.0.44 → v1.0.49) with synthesized ambient BGM inside What's New",
            "Android notifications for Group Chat messages, Added Expenses & Removed Expenses with direct deep-links",
            "Share APK directly via FileProvider (Share APK & WhatsApp) without exposing links",
            "Re-importable backup CSV export, clearer Group Email reports with Monthly Wrap PNG card, plain \"Pangu\" app name & webpage group view fix"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.48",
        tag = "NEW",
        items = listOf(
            "Group Owner can reset any group to ₹0.00 (either archive old & start fresh or erase ledger completely with double-confirm)",
            "Unblocked Revert Close Month even when the active month has entries — supports direct Owner revert, active member confirmation, and one-tap owner/member email notice",
            "Monthly Wrap now captures close-cycle reversals, carry-forward opening balances, confirmed settlements, and one-tap carry-forward reconciliation",
            "Theme-aware transaction popups (Added/Updated/Removed) with snowfall/bells/Santa/stars FX, tactile button animations & natural Jarvis/Thor/Hulk/Madras/Santa voices"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.47",
        tag = "NEW",
        items = listOf(
            "Animated South Indian Tea Master pouring meter-tea & nearby friends chatting upgrade scene (with a hidden 5-tap Easter egg!)",
            "Fixed theme-apply override so Theme Packs (incl. Stormbreaker) disable Match Phone Wallpaper and harmonize all switch colors",
            "KISS cleanup: removed duplicate theme controls from Settings, tucked Sound & FX into a toggle, and simplified Diagnostics",
            "Anonymous Feedback with instant thank-you note, faster Sign Out, and email-based default avatar + reliable Photo Picker DP"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.46",
        tag = "FIX",
        items = listOf(
            "Added Early Close Notice when closing a cycle before the calendar month ends",
            "Unblocked Revert Close Month when deleted late entries net out to zero",
            "Fixed Monthly Wrap to scope to the selected cycle with exact category percentages and regular/late/reversal breakdown",
            "Added Reversed badges on closed-cycle expenses and automatic + manual Sync Stored Balances"
        )
    )
)

@Composable
fun WhatsNewSectionContent(modifier: Modifier = Modifier) {
    var showChangelogVideo by remember { mutableStateOf(false) }
    var videoStartIndex by remember { mutableStateOf(0) }

    if (showChangelogVideo) {
        ChangelogVideoDialog(
            initialChapterIndex = videoStartIndex,
            onDismiss = { showChangelogVideo = false }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ChangelogVideoBannerCard(
            onPlayFullReel = {
                videoStartIndex = 0
                showChangelogVideo = true
            },
            onPlayLatestUpgrade = {
                videoStartIndex = (DEFAULT_CHANGELOG_CHAPTERS.lastIndex).coerceAtLeast(0)
                showChangelogVideo = true
            }
        )
        WHATS_NEW_ENTRIES.forEachIndexed { idx, entry ->
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = entry.version,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (idx == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = entry.tag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    entry.items.forEach { bullet ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        PanguCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Full Version Archive (v1.0.0 – v1.0.49)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Earlier release notes are archived in the project changelog/README.md folder so this screen stays concise.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun DeleteAccountConfirmDialog(
    deleting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    var confirmText by remember { mutableStateOf("") }
    val confirmed = confirmText.trim().equals("DELETE", ignoreCase = true)

    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Delete Account Permanently?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "This permanently removes your Pangu login and personal profile (name, phone, UPI ID). Shared group accounting history stays intact so other members' balances remain accurate.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = { confirmText = it },
                    label = { Text("Type DELETE to confirm") },
                    singleLine = true,
                    enabled = !deleting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_account_confirm_input")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = confirmed && !deleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_delete_account_button")
            ) {
                if (deleting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (deleting) "Deleting…" else "Delete Forever")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting) {
                Text("Cancel")
            }
        }
    )
}
