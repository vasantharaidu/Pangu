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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PanguGroup
import com.example.data.model.PanguSettlement
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.SettlementEngine
import com.example.ui.components.PanguCard
import com.example.ui.theme.LiquidGlassPill
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguAmountText
import com.example.ui.theme.PanguCreditGreen
import com.example.ui.theme.PanguCreditGreenContainer
import com.example.ui.theme.PanguDeficitCoral
import com.example.ui.theme.PanguDeficitCoralContainer
import com.example.ui.theme.PanguWarningAmber
import com.example.ui.theme.PanguWarningAmberContainer
import com.example.ui.viewmodel.UiState

private data class SelfReminderItem(
    val groupId: String,
    val groupName: String,
    val cycleId: String,
    val otherMemberId: String,
    val otherMemberName: String,
    val amountPaise: Long,
    val isReceivable: Boolean
)

@Composable
fun HomeTabScreen(
    currentUserId: String,
    userDisplayName: String,
    groupsState: UiState<List<PanguGroup>>,
    pendingSettlementsState: UiState<List<Pair<PanguGroup, PanguSettlement>>>,
    onOpenGroup: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onConfirmPendingSettlement: (groupId: String, settlementId: String) -> Unit
) {
    val layout = LocalPanguLayout.current
    val theme = LocalPanguTheme.current
    val isGlass = layout.isGlassStyle || theme.isGlassTheme
    val currentCycle = remember { MonthlyRolloverManager.currentCycleId() }

    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    val pendingList = (pendingSettlementsState as? UiState.Success)?.data.orEmpty()
    // These reminders are derived from the signed-in member's own position in each group.
    // They are rendered only in this account's Home screen and are never sent to other members.
    val selfReminders = buildList {
        groups.forEach { group ->
            val self = group.parsedMembers().firstOrNull { it.active && it.uid == currentUserId }
                ?: return@forEach
            val names = group.memberNamesMap()
            val debts = runCatching {
                SettlementEngine.simplifyDebts(group.parsedMemberBalances())
            }.getOrDefault(emptyList())
            debts.forEach { debt ->
                when (self.memberId) {
                    debt.fromMemberId -> add(
                        SelfReminderItem(
                            groupId = group.id,
                            groupName = group.name,
                            cycleId = group.activeCycleId,
                            otherMemberId = debt.toMemberId,
                            otherMemberName = names[debt.toMemberId] ?: "Member",
                            amountPaise = debt.amountPaise,
                            isReceivable = false
                        )
                    )
                    debt.toMemberId -> add(
                        SelfReminderItem(
                            groupId = group.id,
                            groupName = group.name,
                            cycleId = group.activeCycleId,
                            otherMemberId = debt.fromMemberId,
                            otherMemberName = names[debt.fromMemberId] ?: "Member",
                            amountPaise = debt.amountPaise,
                            isReceivable = true
                        )
                    )
                }
            }
        }
    }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
        }

        // Hero Net Balance Card (luminous refractive glass card)
        item {
            val heroShape = RoundedCornerShape(layout.cardCornerRadius + 4.dp)
            val heroPrimary = MaterialTheme.colorScheme.primary
            val heroSecondary = MaterialTheme.colorScheme.secondary
            val heroGradient = if (isGlass) {
                Brush.linearGradient(
                    colors = listOf(
                        heroPrimary.copy(alpha = 0.92f),
                        heroSecondary.copy(alpha = 0.84f),
                        heroPrimary.copy(alpha = 0.78f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        heroPrimary,
                        heroPrimary.copy(alpha = 0.84f)
                    )
                )
            }
            val heroBorder = if (isGlass) {
                BorderStroke(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.80f),
                            Color.White.copy(alpha = 0.25f),
                            Color.White.copy(alpha = 0.55f)
                        )
                    )
                )
            } else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isGlass) {
                            Modifier.shadow(
                                elevation = 16.dp,
                                shape = heroShape,
                                ambientColor = heroPrimary.copy(alpha = 0.36f),
                                spotColor = heroPrimary.copy(alpha = 0.36f)
                            )
                        } else Modifier
                    )
                    .clip(heroShape)
                    .background(heroGradient)
                    .drawBehind {
                        if (isGlass) {
                            // Top-left luminous caustic specular highlight
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                                    center = Offset(size.width * 0.16f, size.height * 0.08f),
                                    radius = size.width * 0.58f
                                ),
                                radius = size.width * 0.58f,
                                center = Offset(size.width * 0.16f, size.height * 0.08f)
                            )
                            // Bottom-right subtle refraction highlight
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x3893E6FF), Color.Transparent),
                                    center = Offset(size.width * 0.88f, size.height * 0.92f),
                                    radius = size.width * 0.45f
                                ),
                                radius = size.width * 0.45f,
                                center = Offset(size.width * 0.88f, size.height * 0.92f)
                            )
                        }
                    }
                    .then(
                        if (heroBorder != null) Modifier.border(heroBorder, heroShape) else Modifier
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "NET LEDGER POSITION (INR)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.84f)
                    )
                    PanguAmountText(
                        text = PaiseFormatter.formatInr(netPositionPaise, showPlusSign = true),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val subPillBorder = if (isGlass) {
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.32f))
                        } else null
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = if (isGlass) 0.18f else 0.14f),
                            border = subPillBorder,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "You are owed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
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
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = if (isGlass) 0.18f else 0.14f),
                            border = subPillBorder,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "You owe",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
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

        // Private, self-only in-app reminders. This list is backed by the live group balance stream.
        if (selfReminders.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Your reminders",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Private to your account • updates automatically when balances change",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(
                selfReminders,
                key = { reminder -> "${reminder.groupId}_${reminder.otherMemberId}_${reminder.isReceivable}" }
            ) { reminder ->
                val tint = if (reminder.isReceivable) PanguCreditGreen else PanguDeficitCoral
                val container = if (reminder.isReceivable) PanguCreditGreenContainer else PanguDeficitCoralContainer
                PanguCard(
                    containerColor = container.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self_reminder_${reminder.groupId}_${reminder.otherMemberId}"),
                    onClick = { onOpenGroup(reminder.groupId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reminder.groupName + " • " + MonthlyRolloverManager.formatCycleLabel(reminder.cycleId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (reminder.isReceivable) "Receive from ${reminder.otherMemberName}" else "Pay to ${reminder.otherMemberName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        PanguAmountText(
                            text = PaiseFormatter.formatInr(reminder.amountPaise),
                            style = MaterialTheme.typography.titleMedium,
                            color = tint,
                            fontWeight = FontWeight.Bold
                        )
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
                    containerColor = PanguWarningAmberContainer.copy(alpha = 0.45f),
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
                                    tint = PanguWarningAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${group.name} • PENDING_CONFIRMATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PanguWarningAmber,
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
                        EmptyGroupsCard(onCreateGroupClick = onCreateGroupClick)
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
    onCreateGroupClick: () -> Unit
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
                    FilledTonalButton(
                        onClick = onCreateGroupClick,
                        modifier = Modifier.testTag("groups_create_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create")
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
                        EmptyGroupsCard(onCreateGroupClick = onCreateGroupClick)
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
        myBalance > 0L -> Triple(PanguCreditGreenContainer, PanguCreditGreen, "Owed to you")
        myBalance < 0L -> Triple(PanguDeficitCoralContainer, PanguDeficitCoral, "You owe")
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
            Surface(
                shape = RoundedCornerShape(17.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isGlass) 0.82f else 1f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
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
                        text = PaiseFormatter.formatInr(myBalance, showPlusSign = true),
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
private fun EmptyGroupsCard(onCreateGroupClick: () -> Unit) {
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
            Button(
                onClick = onCreateGroupClick,
                modifier = Modifier.testTag("empty_create_group_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Create First Group")
            }
        }
    }
}
