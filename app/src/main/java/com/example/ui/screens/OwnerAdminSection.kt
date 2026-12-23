package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.theme.PanguSeasonalThemeId
import com.example.ui.theme.PanguSeasonalThemes
import com.example.ui.theme.SeasonalAdminConfig
import com.example.ui.theme.SeasonalDateWindow
import com.example.ui.theme.SeasonalThemeSpec
import com.example.ui.theme.panguCreditBg
import com.example.ui.theme.panguCreditFg
import com.example.ui.theme.panguDeficitBg
import com.example.ui.theme.panguDeficitFg
import com.example.ui.theme.panguWarningBg
import com.example.ui.theme.panguWarningFg
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class GrantModalTarget(
    val userId: String,
    val displayName: String,
    val email: String,
    val isFromRequest: Boolean,
    val initialFromMs: Long,
    val initialToMs: Long,
    val initialIsFounder: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerAdminSection(
    requests: List<PremiumRequest>,
    users: List<UserProfile>,
    isBusy: Boolean,
    seasonalConfig: SeasonalAdminConfig = SeasonalAdminConfig(),
    onUpdateSeasonalConfig: (SeasonalAdminConfig) -> Unit = {},
    onReviewRequest: (
        targetUserId: String,
        status: String,
        approveDays: Int?,
        isFounder: Boolean,
        adminNote: String,
        startsAtMs: Long?,
        expiresAtMs: Long?
    ) -> Unit,
    onUpdateUserPlan: (
        targetUserId: String,
        tier: String,
        isFounder: Boolean,
        days: Int?,
        startsAtMs: Long?,
        expiresAtMs: Long?
    ) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("REQUESTS") } // REQUESTS | USERS | THEMES
    var manualQuery by remember { mutableStateOf("") }
    var grantTarget by remember { mutableStateOf<GrantModalTarget?>(null) }
    var editingWindowTheme by remember { mutableStateOf<SeasonalThemeSpec?>(null) }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val pendingCount = remember(requests) { requests.count { it.status == "PENDING" } }
    val proCount = remember(users) { users.count { it.planTier == "PREMIUM" || it.isFounder } }
    val expiringSoonCount = remember(users) {
        users.count { u ->
            val d = u.daysUntilPlanExpiry()
            d != null && d in 0..7
        }
    }
    val activeSeasonalTheme = remember(seasonalConfig) {
        PanguSeasonalThemes.resolveActive(Date(), seasonalConfig)
    }

    val filteredUsers = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) users
        else users.filter {
            it.displayName.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.userId.lowercase().contains(q) ||
                it.id.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SaaS-style Command Header Card (dark obsidian glass with active seasonal artwork)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A1019),
            border = BorderStroke(1.dp, activeSeasonalTheme.accentPrimary.copy(alpha = 0.35f))
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                val headerBgRes = activeSeasonalTheme.bgRes
                if (headerBgRes != null) {
                    Image(
                        painter = painterResource(id = headerBgRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(activeSeasonalTheme.scrimTop, activeSeasonalTheme.accentPrimary.copy(alpha = 0.3f), activeSeasonalTheme.scrimBottom)
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xD9060B13),
                                    Color(0xBF09111C),
                                    Color(0xEB05090F)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(activeSeasonalTheme.accentPrimary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = activeSeasonalTheme.accentPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Owner Command Console",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF8FAFC)
                            )
                            Text(
                                text = "Testing mode · Billing off · Manual approval & expiry alerts active",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }

                    // 2x2 Glassmorphism KPI Grid (zero overlap!)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OwnerKpiTile(
                                label = "Pending",
                                value = pendingCount.toString(),
                                subLabel = if (pendingCount > 0) "Needs review" else "All clear",
                                icon = Icons.Rounded.PendingActions,
                                accent = if (pendingCount > 0) Color(0xFFF59E0B) else Color(0xFF10B981),
                                modifier = Modifier.weight(1f)
                            )
                            OwnerKpiTile(
                                label = "Pro / Founder",
                                value = proCount.toString(),
                                subLabel = if (expiringSoonCount > 0) "$expiringSoonCount expiring soon" else "Active plans",
                                icon = Icons.Rounded.WorkspacePremium,
                                accent = Color(0xFF38BDF8),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OwnerKpiTile(
                                label = "Total Users",
                                value = users.size.toString(),
                                subLabel = "Signed-in profiles",
                                icon = Icons.Rounded.Group,
                                accent = Color(0xFFA855F7),
                                modifier = Modifier.weight(1f)
                            )
                            OwnerKpiTile(
                                label = "Active Theme",
                                value = activeSeasonalTheme.badgeLabel,
                                subLabel = if (seasonalConfig.mode == "MANUAL") "Manual override" else "Auto calendar",
                                icon = Icons.Rounded.AutoAwesome,
                                accent = activeSeasonalTheme.accentPrimary,
                                modifier = Modifier.weight(1f),
                                compactValue = true
                            )
                        }
                    }
                }
            }
        }

        // Quick Grant Card (cleanly wrapped in Column)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Grant by Email or UID",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = manualQuery,
                    onValueChange = { manualQuery = it },
                    label = { Text("Exact user email or UID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_manual_grant_input")
                )
                val matchedUser = remember(manualQuery, users) {
                    val q = manualQuery.trim().lowercase()
                    if (q.length < 3) null
                    else users.firstOrNull {
                        it.email.lowercase() == q || it.userId.lowercase() == q || it.id.lowercase() == q
                    }
                }
                if (matchedUser != null) {
                    val uid = matchedUser.userId.ifBlank { matchedUser.id }
                    val now = System.currentTimeMillis()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = panguCreditBg(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Matched: ${matchedUser.displayName.ifBlank { "Member" }} (${matchedUser.email})",
                                style = MaterialTheme.typography.labelMedium,
                                color = panguCreditFg(),
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    enabled = !isBusy && uid.isNotBlank(),
                                    onClick = {
                                        grantTarget = GrantModalTarget(
                                            userId = uid,
                                            displayName = matchedUser.displayName.ifBlank { "Member" },
                                            email = matchedUser.email,
                                            isFromRequest = false,
                                            initialFromMs = matchedUser.planStartsAt?.toDate()?.time ?: now,
                                            initialToMs = matchedUser.planExpiresAt?.toDate()?.time ?: (now + 90L * 86_400_000L),
                                            initialIsFounder = matchedUser.isFounder
                                        )
                                        manualQuery = ""
                                    }
                                ) {
                                    Icon(Icons.Rounded.EditCalendar, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Set Dates & Grant")
                                }
                            }
                        }
                    }
                } else if (manualQuery.trim().length >= 3) {
                    Text(
                        text = "No matching signed-in user profile found yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Segmented Navigation Tabs
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = activeTab == "REQUESTS",
                onClick = { activeTab = "REQUESTS" },
                label = { Text("Requests ($pendingCount)") },
                modifier = Modifier.testTag("owner_tab_requests")
            )
            FilterChip(
                selected = activeTab == "USERS",
                onClick = { activeTab = "USERS" },
                label = { Text("Users (${users.size})") },
                modifier = Modifier.testTag("owner_tab_users")
            )
            FilterChip(
                selected = activeTab == "THEMES",
                onClick = { activeTab = "THEMES" },
                label = { Text("Theme Engine") },
                leadingIcon = {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.testTag("owner_tab_themes")
            )
        }

        when (activeTab) {
            "REQUESTS" -> {
                if (requests.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = panguCreditFg(),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                "No pending approval requests",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "When a user taps Request Premium, it appears here for one-tap approval.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    requests.forEach { req ->
                        val statusBg = when (req.status) {
                            "APPROVED" -> panguCreditBg()
                            "REJECTED", "REVOKED" -> panguDeficitBg()
                            else -> panguWarningBg()
                        }
                        val statusFg = when (req.status) {
                            "APPROVED" -> panguCreditFg()
                            "REJECTED", "REVOKED" -> panguDeficitFg()
                            else -> panguWarningFg()
                        }
                        val targetUid = req.userId.ifBlank { req.id }
                        val now = System.currentTimeMillis()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.displayName.ifBlank { "Member" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = req.email,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = statusBg
                                    ) {
                                        Text(
                                            text = req.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = statusFg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (req.note.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "\"${req.note}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        enabled = !isBusy && targetUid.isNotBlank(),
                                        onClick = {
                                            grantTarget = GrantModalTarget(
                                                userId = targetUid,
                                                displayName = req.displayName.ifBlank { "Member" },
                                                email = req.email,
                                                isFromRequest = true,
                                                initialFromMs = now,
                                                initialToMs = now + 90L * 86_400_000L,
                                                initialIsFounder = false
                                            )
                                        },
                                        modifier = Modifier.testTag("approve_90d_$targetUid")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Approve")
                                    }
                                    OutlinedButton(
                                        enabled = !isBusy && targetUid.isNotBlank(),
                                        onClick = {
                                            onReviewRequest(
                                                targetUid, "APPROVED", null, true,
                                                "Lifetime Founder granted", null, null
                                            )
                                        },
                                        modifier = Modifier.testTag("approve_founder_$targetUid")
                                    ) {
                                        Icon(Icons.Rounded.Star, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Founder")
                                    }
                                    if (req.status == "PENDING") {
                                        OutlinedButton(
                                            enabled = !isBusy && targetUid.isNotBlank(),
                                            onClick = {
                                                onReviewRequest(
                                                    targetUid, "REJECTED", null, false,
                                                    "Not approved right now", null, null
                                                )
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                                        ) {
                                            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reject")
                                        }
                                    } else if (req.status == "APPROVED") {
                                        OutlinedButton(
                                            enabled = !isBusy && targetUid.isNotBlank(),
                                            onClick = {
                                                onReviewRequest(
                                                    targetUid, "REVOKED", null, false,
                                                    "Reverted to Free plan", null, null
                                                )
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                                        ) {
                                            Icon(Icons.Rounded.Block, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Revoke")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "USERS" -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search users by name, email, or UID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_user_search_input")
                )
                filteredUsers.forEach { user ->
                    val uid = user.userId.ifBlank { user.id }
                    val isFounder = user.isFounder || user.planStatus == "LIFETIME"
                    val isPro = user.planTier == "PREMIUM" || isFounder
                    val daysLeft = user.daysUntilPlanExpiry()
                    val badgeText = when {
                        isFounder -> "FOUNDER"
                        isPro && daysLeft != null && daysLeft <= 0 -> "EXPIRED"
                        isPro -> "PRO"
                        else -> "FREE"
                    }
                    val badgeBg = when {
                        isFounder -> panguCreditBg()
                        isPro && daysLeft != null && daysLeft <= 0 -> panguDeficitBg()
                        isPro && daysLeft != null && daysLeft <= 7 -> panguWarningBg()
                        isPro -> panguCreditBg()
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val badgeFg = when {
                        isFounder -> panguCreditFg()
                        isPro && daysLeft != null && daysLeft <= 0 -> panguDeficitFg()
                        isPro && daysLeft != null && daysLeft <= 7 -> panguWarningFg()
                        isPro -> panguCreditFg()
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val fromText = user.planStartsAt?.toDate()?.let { dateFormat.format(it) }
                    val toText = user.planExpiresAt?.toDate()?.let { dateFormat.format(it) }
                    val now = System.currentTimeMillis()

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UserAvatar(
                                    photoDataUrl = user.photoDataUrl,
                                    displayName = user.displayName,
                                    email = user.email,
                                    size = 42.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = user.displayName.ifBlank { "Pangu Member" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = user.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = badgeBg
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (isPro) {
                                            Icon(
                                                Icons.Rounded.WorkspacePremium,
                                                null,
                                                modifier = Modifier.size(12.dp),
                                                tint = badgeFg
                                            )
                                        }
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeFg
                                        )
                                    }
                                }
                            }

                            if (isPro && !isFounder && (fromText != null || toText != null)) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "From ${fromText ?: "Active"}  →  To ${toText ?: "∞"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (daysLeft != null) {
                                            Text(
                                                text = when {
                                                    daysLeft <= 0 -> "Expired"
                                                    daysLeft == 1 -> "1d left"
                                                    else -> "${daysLeft}d left"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = badgeFg
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    enabled = !isBusy && uid.isNotBlank(),
                                    onClick = {
                                        grantTarget = GrantModalTarget(
                                            userId = uid,
                                            displayName = user.displayName.ifBlank { "Member" },
                                            email = user.email,
                                            isFromRequest = false,
                                            initialFromMs = user.planStartsAt?.toDate()?.time ?: now,
                                            initialToMs = user.planExpiresAt?.toDate()?.time ?: (now + 90L * 86_400_000L),
                                            initialIsFounder = isFounder
                                        )
                                    }
                                ) {
                                    Icon(Icons.Rounded.EditCalendar, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (isPro) "Edit Dates" else "Grant Pro")
                                }
                                OutlinedButton(
                                    enabled = !isBusy && uid.isNotBlank(),
                                    onClick = { onUpdateUserPlan(uid, "PREMIUM", true, null, null, null) }
                                ) { Text("Founder") }
                                if (isPro) {
                                    OutlinedButton(
                                        enabled = !isBusy && uid.isNotBlank(),
                                        onClick = { onUpdateUserPlan(uid, "FREE", false, null, null, null) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                                    ) { Text("Set Free") }
                                }
                            }
                        }
                    }
                }
            }

            "THEMES" -> {
                ThemeEngineControlPanel(
                    seasonalConfig = seasonalConfig,
                    activeTheme = activeSeasonalTheme,
                    onUpdateConfig = onUpdateSeasonalConfig,
                    onEditWindow = { editingWindowTheme = it }
                )
            }
        }
    }

    grantTarget?.let { target ->
        PremiumDateRangeDialog(
            target = target,
            dateFormat = dateFormat,
            onDismiss = { grantTarget = null },
            onConfirm = { fromMs, toMs, isFounder ->
                if (target.isFromRequest) {
                    val label = if (isFounder) {
                        "Lifetime Founder granted"
                    } else {
                        "Approved ${dateFormat.format(Date(fromMs))} → ${dateFormat.format(Date(toMs))}"
                    }
                    onReviewRequest(
                        target.userId,
                        "APPROVED",
                        null,
                        isFounder,
                        label,
                        if (isFounder) null else fromMs,
                        if (isFounder) null else toMs
                    )
                } else {
                    onUpdateUserPlan(
                        target.userId,
                        "PREMIUM",
                        isFounder,
                        null,
                        if (isFounder) null else fromMs,
                        if (isFounder) null else toMs
                    )
                }
                grantTarget = null
            }
        )
    }

    editingWindowTheme?.let { themeSpec ->
        val existing = seasonalConfig.customWindows[themeSpec.id] ?: themeSpec.defaultWindow
            ?: SeasonalDateWindow(1, 1, 12, 31)
        DateWindowEditorDialog(
            theme = themeSpec,
            initialWindow = existing,
            onDismiss = { editingWindowTheme = null },
            onSave = { nextWin ->
                val updated = seasonalConfig.customWindows.toMutableMap().apply {
                    put(themeSpec.id, nextWin)
                }
                onUpdateSeasonalConfig(seasonalConfig.copy(customWindows = updated))
                editingWindowTheme = null
            }
        )
    }
}

@Composable
private fun OwnerKpiTile(
    label: String,
    value: String,
    subLabel: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    compactValue: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0x18FFFFFF),
        border = BorderStroke(1.dp, Color(0x28FFFFFF))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = Color(0xFFCBD5E1),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = (if (compactValue) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge)
                    .copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFF8FAFC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                fontSize = 10.sp,
                color = Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeEngineControlPanel(
    seasonalConfig: SeasonalAdminConfig,
    activeTheme: SeasonalThemeSpec,
    onUpdateConfig: (SeasonalAdminConfig) -> Unit,
    onEditWindow: (SeasonalThemeSpec) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Theme & Seasonal Engine",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Symbol-only heroic & festive backgrounds (no faces). Currently active: ${activeTheme.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Auto vs Manual toggle chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = seasonalConfig.mode == "AUTO",
                    onClick = { onUpdateConfig(seasonalConfig.copy(mode = "AUTO")) },
                    label = { Text("Auto (Date/Region)") },
                    modifier = Modifier.testTag("owner_theme_mode_auto")
                )
                FilterChip(
                    selected = seasonalConfig.mode == "MANUAL",
                    onClick = {
                        onUpdateConfig(
                            seasonalConfig.copy(
                                mode = "MANUAL",
                                overrideThemeId = activeTheme.id
                            )
                        )
                    },
                    label = { Text("Manual Override") },
                    modifier = Modifier.testTag("owner_theme_mode_manual")
                )
            }

            // 5 Seasonal theme preview cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PanguSeasonalThemes.all.forEach { spec ->
                    val isCurrent = activeTheme.id == spec.id
                    val effectiveWindow = seasonalConfig.customWindows[spec.id] ?: spec.defaultWindow
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdateConfig(
                                    seasonalConfig.copy(
                                        mode = "MANUAL",
                                        overrideThemeId = spec.id
                                    )
                                )
                            }
                            .testTag("owner_seasonal_card_${spec.id.name}"),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0A1019),
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) spec.accentPrimary else spec.cardBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        ) {
                            val cardBgRes = spec.bgRes
                            if (cardBgRes != null) {
                                Image(
                                    painter = painterResource(id = cardBgRes),
                                    contentDescription = spec.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(spec.scrimTop, spec.accentPrimary.copy(alpha = 0.32f), spec.scrimBottom)
                                            )
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xE605080D),
                                                Color(0x9905080D),
                                                Color(0x5505080D)
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(spec.accentPrimary, CircleShape)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = spec.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = effectiveWindow?.formatLabel() ?: "Default fallback all year",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = if (isCurrent) "ACTIVE NOW" else "Tap to preview & override",
                                        color = if (isCurrent) spec.accentPrimary else Color(0xFF94A3B8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (spec.defaultWindow != null) {
                                    OutlinedButton(
                                        onClick = { onEditWindow(spec) },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) {
                                        Text("Dates", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PremiumDateRangeDialog(
    target: GrantModalTarget,
    dateFormat: SimpleDateFormat,
    onDismiss: () -> Unit,
    onConfirm: (fromMs: Long, toMs: Long, isFounder: Boolean) -> Unit
) {
    val context = LocalContext.current
    var isFounder by remember { mutableStateOf(target.initialIsFounder) }
    var fromMs by remember { mutableLongStateOf(target.initialFromMs) }
    var toMs by remember { mutableLongStateOf(target.initialToMs.coerceAtLeast(target.initialFromMs + 86_400_000L)) }

    fun pickDate(currentMs: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMs }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 12, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onPicked(chosen.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (target.isFromRequest) "Approve Premium Access" else "Set Premium Dates")
                Text(
                    text = "${target.displayName} • ${target.email}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(30 to "30d", 90 to "90d", 180 to "180d", 365 to "1 Year").forEach { (days, label) ->
                        FilterChip(
                            selected = !isFounder && ((toMs - fromMs) / 86_400_000L).toInt() in (days - 1)..(days + 1),
                            onClick = {
                                isFounder = false
                                toMs = fromMs + days.toLong() * 86_400_000L
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = isFounder,
                        onClick = { isFounder = true },
                        label = { Text("Lifetime Founder") }
                    )
                }

                if (!isFounder) {
                    OutlinedButton(
                        onClick = {
                            pickDate(fromMs) { chosen ->
                                fromMs = chosen
                                if (toMs <= fromMs) toMs = fromMs + 90L * 86_400_000L
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("From: ${dateFormat.format(Date(fromMs))}")
                    }
                    OutlinedButton(
                        onClick = {
                            pickDate(toMs) { chosen ->
                                toMs = chosen.coerceAtLeast(fromMs + 86_400_000L)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("To: ${dateFormat.format(Date(toMs))}")
                    }
                    val totalDays = ((toMs - fromMs) / 86_400_000L).coerceAtLeast(1L)
                    Text(
                        text = "Duration: $totalDays days • User automatically gets expiry alerts at 7d, 1d & expiry.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Lifetime Founder access never expires and unlocks every Premium Theme Pack & FX.",
                        style = MaterialTheme.typography.bodySmall,
                        color = panguCreditFg()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(fromMs, toMs, isFounder) }) {
                Text(if (isFounder) "Grant Founder" else "Confirm & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DateWindowEditorDialog(
    theme: SeasonalThemeSpec,
    initialWindow: SeasonalDateWindow,
    onDismiss: () -> Unit,
    onSave: (SeasonalDateWindow) -> Unit
) {
    var sm by remember { mutableIntStateOf(initialWindow.startMonth) }
    var sd by remember { mutableIntStateOf(initialWindow.startDay) }
    var em by remember { mutableIntStateOf(initialWindow.endMonth) }
    var ed by remember { mutableIntStateOf(initialWindow.endDay) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date Window: ${theme.badgeLabel}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Start (Month / Day)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sm.toString(),
                        onValueChange = { v -> v.toIntOrNull()?.let { sm = it.coerceIn(1, 12) } },
                        label = { Text("Month") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sd.toString(),
                        onValueChange = { v -> v.toIntOrNull()?.let { sd = it.coerceIn(1, 31) } },
                        label = { Text("Day") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("End (Month / Day)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = em.toString(),
                        onValueChange = { v -> v.toIntOrNull()?.let { em = it.coerceIn(1, 12) } },
                        label = { Text("Month") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ed.toString(),
                        onValueChange = { v -> v.toIntOrNull()?.let { ed = it.coerceIn(1, 31) } },
                        label = { Text("Day") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Preview: ${SeasonalDateWindow(sm, sd, em, ed).formatLabel()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(SeasonalDateWindow(sm, sd, em, ed)) }) {
                Text("Save Window")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
