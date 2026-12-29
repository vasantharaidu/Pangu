package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PanguGroup
import com.example.data.model.PanguSettlement
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.ui.components.GroupAvatar
import com.example.ui.components.PanguCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LiquidGlassPill
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.panguCreditBg
import com.example.ui.theme.panguCreditFg
import com.example.ui.theme.panguDeficitBg
import com.example.ui.theme.panguDeficitFg
import com.example.ui.theme.panguWarningBg
import com.example.ui.theme.panguWarningFg
import com.example.ui.viewmodel.UiState

@Composable
fun HomeTabScreen(
    currentUserId: String,
    userDisplayName: String,
    groupsState: UiState<List<PanguGroup>>,
    pendingSettlementsState: UiState<List<Pair<PanguGroup, PanguSettlement>>>,
    onOpenGroup: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit = {},
    onConfirmPendingSettlement: (groupId: String, settlementId: String) -> Unit,
    onOpenProfile: () -> Unit = {},
    userPhotoDataUrl: String? = null,
    userEmail: String = "",
    seasonalTheme: com.example.ui.theme.SeasonalThemeSpec = com.example.ui.theme.PanguSeasonalThemes.resolveActive(),
    planDaysLeft: Int? = null,
    planExpiryLabel: String? = null
) {
    val layout = LocalPanguLayout.current
    val theme = LocalPanguTheme.current
    val isGlass = layout.isGlassStyle || theme.isGlassTheme
    val currentCycle = remember { MonthlyRolloverManager.currentCycleId() }

    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    val pendingList = (pendingSettlementsState as? UiState.Success)?.data.orEmpty()

    var totalOwedToYouPaise = 0L
    var totalYouOwePaise = 0L
    groups.forEach { g ->
        val myMemberId = g.parsedMembers().firstOrNull { it.active && it.uid == currentUserId }?.memberId
            ?: currentUserId
        val myBal = g.parsedMemberBalances()[myMemberId] ?: 0L
        if (myBal > 0L) totalOwedToYouPaise += myBal else if (myBal < 0L) totalYouOwePaise += -myBal
    }
    val netPositionPaise = totalOwedToYouPaise - totalYouOwePaise

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_pangu_tamil_logo_1797183135101),
                        contentDescription = "Pangu Tamil logo",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Pangu • பங்கு",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Vanakkam, $userDisplayName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                ProfileCornerButton(
                    displayName = userDisplayName,
                    photoDataUrl = userPhotoDataUrl,
                    email = userEmail,
                    onClick = onOpenProfile,
                    modifier = Modifier.testTag("home_profile_corner_button")
                )
            }
            val hasActiveGreeting = seasonalTheme.id != com.example.ui.theme.PanguSeasonalThemeId.DOOMSDAY ||
                seasonalTheme.festivalKey != com.example.ui.theme.PanguSeasonalThemeId.DOOMSDAY.wireKey
            if (hasActiveGreeting) {
                Spacer(Modifier.height(8.dp))
                com.example.ui.theme.SeasonalGreetingPill(
                    theme = seasonalTheme,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(6.dp))
            if (isGlass) {
                LiquidGlassPill {
                    Text(
                        text = MonthlyRolloverManager.formatCycleLabel(currentCycle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = MonthlyRolloverManager.formatCycleLabel(currentCycle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Auto Premium Expiry Alert Banner (<=7 days left or expired)
        if (planDaysLeft != null && planDaysLeft <= 7) {
            item(key = "plan_expiry_banner") {
                val isExpired = planDaysLeft <= 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isExpired) panguDeficitBg() else panguWarningBg(),
                    border = BorderStroke(1.dp, (if (isExpired) panguDeficitFg() else panguWarningFg()).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = if (isExpired) panguDeficitFg() else panguWarningFg(),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isExpired -> "Pangu Pro expired"
                                    planDaysLeft == 1 -> "Pangu Pro expires tomorrow"
                                    else -> "Pangu Pro expires in $planDaysLeft days"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isExpired) panguDeficitFg() else panguWarningFg()
                            )
                            Text(
                                text = planExpiryLabel?.let { "Plan end date: $it • Open Profile to renew" }
                                    ?: "Open Profile → Plan to request renewal.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onOpenProfile) {
                            Text("Renew")
                        }
                    }
                }
            }
        }

        // Hero Net Balance Card wrapped in Seasonal / Doomsday symbol-only artwork + readability scrim
        item(key = "hero_net_balance") {
            val heroShape = RoundedCornerShape(layout.cardCornerRadius + 4.dp)
            com.example.ui.theme.SeasonalHeroSurface(
                theme = seasonalTheme,
                shape = heroShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "NET LEDGER POSITION (INR)",
                        style = MaterialTheme.typography.labelSmall,
                        color = seasonalTheme.greetingColor.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Bold
                    )
                    PanguAmountText(
                        text = PaiseFormatter.formatInr(netPositionPaise, showPlusSign = true),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "You are owed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE2E8F0)
                                )
                                PanguAmountText(
                                    text = PaiseFormatter.formatInr(totalOwedToYouPaise),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFF6EE7B7),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "You owe",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE2E8F0)
                                )
                                PanguAmountText(
                                    text = PaiseFormatter.formatInr(totalYouOwePaise),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFFDE68A),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pending UPI Confirmations Alert Strip
        if (pendingList.isNotEmpty()) {
            item {
                Text(
                    text = "Awaiting Settlement Confirmation (${pendingList.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(pendingList.take(4), key = { (_, s) -> "pending_${s.id}" }) { (group, settlement) ->
                val names = group.memberNamesMap()
                val fromName = names[settlement.fromMemberId] ?: settlement.fromMemberId
                val toName = names[settlement.toMemberId] ?: settlement.toMemberId
                PanguCard(
                    containerColor = panguWarningBg(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = panguWarningFg(),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${group.name} • PENDING_CONFIRMATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = panguWarningFg(),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$fromName → $toName",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PanguAmountText(
                                text = "${PaiseFormatter.formatInr(settlement.actualPaidPaise)} (${settlement.varianceType})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onConfirmPendingSettlement(group.id, settlement.id) },
                            modifier = Modifier.testTag("home_confirm_settlement_${settlement.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Confirm")
                        }
                    }
                }
            }
        }

        // Active Groups Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Ledger Groups",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FilledTonalButton(
                    onClick = onCreateGroupClick,
                    modifier = Modifier.testTag("home_new_group_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Group")
                }
            }
        }

        when (groupsState) {
            is UiState.Loading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                PanguCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                    Text(
                        text = groupsState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                if (groups.isEmpty()) {
                    item {
                        EmptyGroupsCard(
                            onCreateGroupClick = onCreateGroupClick,
                            onJoinGroupClick = onJoinGroupClick
                        )
                    }
                } else {
                    items(groups, key = { it.id }) { group ->
                        GroupSummaryRowCard(
                            group = group,
                            currentUserId = currentUserId,
                            onClick = { onOpenGroup(group.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GroupsTabScreen(
    currentUserId: String,
    groupsState: UiState<List<PanguGroup>>,
    onOpenGroup: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit = {},
    userDisplayName: String = "Member",
    userPhotoDataUrl: String? = null,
    userEmail: String = "",
    onOpenProfile: () -> Unit = {}
) {
    val layout = LocalPanguLayout.current
    var searchQuery by remember { mutableStateOf("") }
    val allGroups = (groupsState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(allGroups, searchQuery) {
        if (searchQuery.isBlank()) allGroups
        else allGroups.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        item {
            val isGlass = layout.isGlassStyle || LocalPanguTheme.current.isGlassTheme
            val headerContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your groups",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${allGroups.size} collaborative INR ledgers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        ProfileCornerButton(
                            displayName = userDisplayName,
                            photoDataUrl = userPhotoDataUrl,
                            email = userEmail,
                            onClick = onOpenProfile,
                            modifier = Modifier.testTag("groups_profile_corner_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onJoinGroupClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("groups_join_button")
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Join")
                        }
                        FilledTonalButton(
                            onClick = onCreateGroupClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("groups_create_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create")
                        }
                    }
                }
            }
            if (isGlass) {
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    elevation = 5.dp,
                    contentPadding = 16.dp
                ) {
                    headerContent()
                }
            } else {
                headerContent()
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search groups…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        when (groupsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                PanguCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                    Text(groupsState.message, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            is UiState.Success -> {
                if (filtered.isEmpty()) {
                    item {
                        EmptyGroupsCard(
                            onCreateGroupClick = onCreateGroupClick,
                            onJoinGroupClick = onJoinGroupClick
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { group ->
                        GroupSummaryRowCard(
                            group = group,
                            currentUserId = currentUserId,
                            onClick = { onOpenGroup(group.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSummaryRowCard(
    group: PanguGroup,
    currentUserId: String,
    onClick: () -> Unit
) {
    val myMemberId = group.parsedMembers().firstOrNull { it.active && it.uid == currentUserId }?.memberId
        ?: currentUserId
    val myBalance = group.parsedMemberBalances()[myMemberId] ?: 0L
    val memberCount = group.parsedMembers().count { it.active }
    val hasCarryForward = group.parsedOpeningBalances(group.activeCycleId).values.any { it != 0L }
    val isGlass = LocalPanguLayout.current.isGlassStyle || LocalPanguTheme.current.isGlassTheme

    val (badgeBg, badgeFg, statusLabel) = when {
        myBalance > 0L -> Triple(panguCreditBg(), panguCreditFg(), "Owed to you")
        myBalance < 0L -> Triple(panguDeficitBg(), panguDeficitFg(), "You owe")
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Settled"
        )
    }

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GroupAvatar(
                photoDataUrl = group.photoDataUrl,
                groupName = group.name,
                size = 48.dp,
                shape = RoundedCornerShape(17.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${MonthlyRolloverManager.formatCycleLabel(group.activeCycleId)} • $memberCount members" +
                        if (hasCarryForward) " • CF Active" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeBg.copy(alpha = if (isGlass) 0.88f else 1f)
                ) {
                    PanguAmountText(
                        text = com.example.domain.accounting.PanguCurrency.format(myBalance, group.currency, showPlusSign = true),
                        style = MaterialTheme.typography.titleSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open group",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }

    if (isGlass) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("group_card_${group.id}"),
            shape = RoundedCornerShape(25.dp),
            elevation = 6.dp,
            onClick = onClick,
            contentPadding = 14.dp
        ) {
            cardContent()
        }
    } else {
        PanguCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("group_card_${group.id}"),
            onClick = onClick
        ) {
            cardContent()
        }
    }
}

@Composable
private fun EmptyGroupsCard(
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit = {}
) {
    PanguCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "Start your first Pangu ledger",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Track flatmates, trips, or office chai bills with exact paise math, UPI variance tracking, and monthly carry-forwards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onJoinGroupClick,
                    modifier = Modifier.testTag("empty_join_group_button")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Join Group")
                }
                Button(
                    onClick = onCreateGroupClick,
                    modifier = Modifier.testTag("empty_create_group_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Group")
                }
            }
        }
    }
}

@Composable
internal fun ProfileCornerButton(
    displayName: String,
    photoDataUrl: String? = null,
    email: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "Open Profile" }
    ) {
        UserAvatar(
            photoDataUrl = photoDataUrl,
            displayName = displayName,
            email = email,
            size = 38.dp
        )
    }
}
