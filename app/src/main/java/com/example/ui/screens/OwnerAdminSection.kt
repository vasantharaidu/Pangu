package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.ui.components.PanguCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.panguCreditBg
import com.example.ui.theme.panguCreditFg
import com.example.ui.theme.panguDeficitBg
import com.example.ui.theme.panguDeficitFg
import com.example.ui.theme.panguWarningBg
import com.example.ui.theme.panguWarningFg
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerAdminSection(
    requests: List<PremiumRequest>,
    users: List<UserProfile>,
    isBusy: Boolean,
    onReviewRequest: (targetUserId: String, status: String, approveDays: Int?, isFounder: Boolean, adminNote: String) -> Unit,
    onUpdateUserPlan: (targetUserId: String, tier: String, isFounder: Boolean, days: Int?) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf("REQUESTS") } // REQUESTS | USERS
    var manualQuery by remember { mutableStateOf("") }

    val pendingCount = remember(requests) { requests.count { it.status == "PENDING" } }
    val proCount = remember(users) { users.count { it.planTier == "PREMIUM" || it.isFounder } }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanguCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Owner Access Console",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Testing mode: Billing is off. Approve or revoke Premium manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OwnerStatChip("Pending", pendingCount.toString(), Modifier.weight(1f))
                OwnerStatChip("Pro / Founder", proCount.toString(), Modifier.weight(1f))
                OwnerStatChip("Total Users", users.size.toString(), Modifier.weight(1f))
            }
        }

        // Quick manual grant by email or UID
        PanguCard {
            Text(
                "Quick Grant by Email or UID",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = manualQuery,
                onValueChange = { manualQuery = it },
                label = { Text("User email or UID") },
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
                Spacer(Modifier.height(6.dp))
                Text(
                    "Found: ${matchedUser.displayName} (${matchedUser.email})",
                    style = MaterialTheme.typography.labelMedium,
                    color = panguCreditFg(),
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val uid = matchedUser.userId.ifBlank { matchedUser.id }
                    Button(
                        enabled = !isBusy && uid.isNotBlank(),
                        onClick = { onUpdateUserPlan(uid, "PREMIUM", false, 90); manualQuery = "" }
                    ) {
                        Text("Grant 90d Pro")
                    }
                    OutlinedButton(
                        enabled = !isBusy && uid.isNotBlank(),
                        onClick = { onUpdateUserPlan(uid, "PREMIUM", true, null); manualQuery = "" }
                    ) {
                        Text("Grant Founder")
                    }
                }
            } else if (manualQuery.trim().length >= 3) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "No matching signed-in user profile found yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = filterTab == "REQUESTS",
                onClick = { filterTab = "REQUESTS" },
                label = { Text("Requests ($pendingCount)") },
                modifier = Modifier.testTag("owner_tab_requests")
            )
            FilterChip(
                selected = filterTab == "USERS",
                onClick = { filterTab = "USERS" },
                label = { Text("All Users (${users.size})") },
                modifier = Modifier.testTag("owner_tab_users")
            )
        }

        if (filterTab == "REQUESTS") {
            if (requests.isEmpty()) {
                PanguCard {
                    Text(
                        "No premium access requests yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    PanguCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    req.displayName.ifBlank { "Member" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    req.email,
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
                                    req.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (req.note.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "\"${req.note}\"",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                enabled = !isBusy && targetUid.isNotBlank(),
                                onClick = {
                                    onReviewRequest(targetUid, "APPROVED", 90, false, "Approved 90-day beta access")
                                },
                                modifier = Modifier.testTag("approve_90d_$targetUid")
                            ) {
                                Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("90d Pro")
                            }
                            OutlinedButton(
                                enabled = !isBusy && targetUid.isNotBlank(),
                                onClick = {
                                    onReviewRequest(targetUid, "APPROVED", null, true, "Lifetime Founder granted")
                                },
                                modifier = Modifier.testTag("approve_founder_$targetUid")
                            ) {
                                Icon(Icons.Filled.Star, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Founder")
                            }
                            if (req.status == "PENDING") {
                                OutlinedButton(
                                    enabled = !isBusy && targetUid.isNotBlank(),
                                    onClick = {
                                        onReviewRequest(targetUid, "REJECTED", null, false, "Not approved right now")
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                                ) {
                                    Icon(Icons.Filled.Close, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reject")
                                }
                            } else if (req.status == "APPROVED") {
                                OutlinedButton(
                                    enabled = !isBusy && targetUid.isNotBlank(),
                                    onClick = {
                                        onReviewRequest(targetUid, "REVOKED", null, false, "Reverted to Free plan")
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                                ) {
                                    Icon(Icons.Filled.Block, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revoke")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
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
                val badgeText = when {
                    isFounder -> "FOUNDER"
                    isPro -> "PRO"
                    else -> "FREE"
                }
                val expiryText = user.planExpiresAt?.toDate()?.let { dateFormat.format(it) }
                PanguCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        UserAvatar(
                            photoDataUrl = user.photoDataUrl,
                            displayName = user.displayName,
                            size = 40.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                user.displayName.ifBlank { "Pangu Member" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (expiryText != null && isPro && !isFounder) {
                                Text(
                                    "Expires $expiryText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isPro) panguCreditBg() else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (isPro) {
                                    Icon(Icons.Filled.WorkspacePremium, null, modifier = Modifier.size(12.dp), tint = panguCreditFg())
                                }
                                Text(
                                    badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isPro) panguCreditFg() else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBusy && uid.isNotBlank(),
                            onClick = { onUpdateUserPlan(uid, "PREMIUM", false, 90) }
                        ) { Text("90d Pro") }
                        OutlinedButton(
                            enabled = !isBusy && uid.isNotBlank(),
                            onClick = { onUpdateUserPlan(uid, "PREMIUM", true, null) }
                        ) { Text("Founder") }
                        if (isPro) {
                            OutlinedButton(
                                enabled = !isBusy && uid.isNotBlank(),
                                onClick = { onUpdateUserPlan(uid, "FREE", false, null) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = panguDeficitFg())
                            ) { Text("Set Free") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
