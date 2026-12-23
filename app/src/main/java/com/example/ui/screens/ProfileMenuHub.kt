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
        version = "v1.0.46",
        tag = "FIX",
        items = listOf(
            "Added Early Close Notice when closing a cycle before the calendar month ends",
            "Unblocked Revert Close Month when deleted late entries net out to zero",
            "Fixed Monthly Wrap to scope to the selected cycle with exact category percentages and regular/late/reversal breakdown",
            "Added Reversed badges on closed-cycle expenses and automatic + manual Sync Stored Balances"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.45",
        tag = "NEW",
        items = listOf(
            "Two-person Revert Close Month with mandatory reason, auto-rollover pause & zero-sum verification",
            "Currency-aware worldwide festivals across all 12 currencies with Christmas bells, stars, Santa sleigh & reindeer",
            "Chai, Snacks & Share animated update showcase (pure Compose Canvas — 0 KB raster bloat, APK under 20 MB)"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.44",
        tag = "FIX",
        items = listOf(
            "Fixed Web PWA startup SyntaxError that prevented ourpangu.web.app from opening",
            "Network-first Service Worker & no-cache JS/CSS headers to prevent stale module mismatches",
            "Non-blocking auth boot and preserved Follow Phone theme mode on reload"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.43",
        tag = "NEW",
        items = listOf(
            "Overhauled Owner Admin console fixing overlapping cards with a clean KPI grid, approval workflow, From/To Premium date pickers & Theme Engine panel",
            "Automatic Premium expiry notifications (7 days, 1 day & expired) plus in-app renewal warning banner",
            "Dynamic Seasonal & Heroic Theme Engine with symbol-only Doomsday (arc reactor + Mjolnir), Christmas, New Year, Pongal & Diwali artwork and ambient overlays",
            "Fixed Theme Pack screen shift on selection and added live Preview-Before-Confirm dialog with sound, voice & FX testing"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.42",
        tag = "FIX",
        items = listOf(
            "Fixed immediate startup crash from v1.0.41 caused by loading the adaptive launcher icon inside the new animated launch splash & System Upgrade screen",
            "Added extra R8 keep rules for background update checks and the home screen balance widget"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.41",
        tag = "UPDATE",
        items = listOf(
            "Full-screen System Upgrade UI with rotating concentric rings, size/date chips, 3-step tracker & auto update notifications",
            "Per-group currency setup across 12 currencies (INR, USD, EUR, GBP, AED, SGD, MYR, SAR, QAR, JPY, AUD, CAD)",
            "Animated Monthly Wrap summary card per group cycle with category bars & one-tap share",
            "Lightweight native Home Screen balance widget with quick-add shortcut",
            "Adaptive phone theme sync (Follow Phone auto Light/Dark + Android 12+ Material You wallpaper toggle + 1-tap Use Default)",
            "Animated cold-launch splash & 6 new Theme Packs (20 total, zero raster bloat)"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.40",
        tag = "SIZE",
        items = listOf(
            "Major app size slim-down — compressed pack banners & release code/resource shrinking with all features intact",
            "Dark theme font & card contrast fixed across Liquid Glass, Heroic & Classic themes",
            "ON/OFF chime & voice cues when toggling Sound Effects, Voice Acknowledgements or Celebration FX",
            "Profile & Group pictures using zero-permission photo picker with fast offline/online sync",
            "Per-Group theme & layout style overrides — customize each group's look independently",
            "Testing-mode Request Premium flow & Owner Admin Console for manual approvals/revokes"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.39",
        tag = "HUB",
        items = listOf(
            "Clean 9-item Profile menu hub — tap each item to open its focused screen",
            "14 one-tap Theme Packs incl. Neon Arcade, Temple Silk, Madras Coffee, Monsoon Aurora, Solar Sunset & Emerald Zen",
            "New offline Retro 8-Bit & Temple Bell synth chimes + diamond & pixel celebration FX",
            "4 Voice Styles (Warm Buddy, Commander, Hype Spark, Zen Calm) across English, Tanglish, Tamil, Hinglish & Hindi",
            "Persistent auto-update banner showing newer version & release notes across Android and Web PWA",
            "Added Delete Account with strict confirmation"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.38",
        tag = "PACKS",
        items = listOf(
            "6 Heroic Avengers-inspired palettes, 3 tactical layouts & custom 16:9 pack banners",
            "Sound effects, offline voice acknowledgements (\"Expense added — thank you!\") & celebration overlays",
            "Free vs Pro (₹99 / 3 months) roadmap card with early-access unlock"
        )
    ),
    ReleaseNoteEntry(
        version = "v1.0.37",
        tag = "FIX",
        items = listOf(
            "Fixed group listing permissions so every created and joined group syncs smoothly",
            "Solo-creator Delete Group option on Android and Web PWA",
            "Scan UPI QR directly inside Add Expense (camera, gallery & paste)"
        )
    )
)

@Composable
fun WhatsNewSectionContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
