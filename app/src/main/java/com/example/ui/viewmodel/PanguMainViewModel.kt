package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PanguPreferencesRepository
import com.example.data.PanguRepository
import com.example.data.PanguUserPreferences
import com.example.data.model.ActivityAuditLog
import com.example.data.model.GroupMember
import com.example.data.model.GroupMessage
import com.example.data.model.PanguExpense
import com.example.data.model.PanguExpenseChangeRequest
import com.example.data.model.PanguGroup
import com.example.data.model.PanguLedgerAdjustment
import com.example.data.model.PanguSettlement
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PairwiseDebt
import com.example.domain.accounting.SettlementEngine
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.util.PanguSoundEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GroupDetailState(
    val group: PanguGroup,
    val viewingCycleId: String,
    val availableCycles: List<String>,
    val expenses: List<PanguExpense>,
    val cycleExpenses: List<PanguExpense>,
    val settlements: List<PanguSettlement>,
    val cycleSettlements: List<PanguSettlement>,
    val adjustments: List<PanguLedgerAdjustment>,
    val cycleAdjustments: List<PanguLedgerAdjustment>,
    val messages: List<GroupMessage>,
    val auditLogs: List<ActivityAuditLog>,
    val cycleSummary: MonthlyCycleSummary,
    val simplifiedDebts: List<PairwiseDebt>,
    val autoRolloverPending: Boolean,
    val hasCarryForwardDrift: Boolean = false,
    val expectedOpeningBalancesPaise: Map<String, Long> = emptyMap(),
    val hasBalanceMismatch: Boolean = false,
    val orphanedLateAdjustments: List<Pair<PanguExpense, PanguLedgerAdjustment>> = emptyList(),
    val expenseChangeRequests: List<PanguExpenseChangeRequest> = emptyList()
)

data class PanguActionFeedback(
    val event: PanguSoundEvent,
    val label: String,
    val subtitle: String = ""
)

class PanguMainViewModel(
    private val repository: PanguRepository,
    private val preferencesRepository: PanguPreferencesRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    private val _selectedCycleOverride = MutableStateFlow<String?>(null)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _soundEvents = MutableSharedFlow<PanguActionFeedback>(extraBufferCapacity = 8)
    val soundEvents: SharedFlow<PanguActionFeedback> = _soundEvents.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val autoRolloverAttempted = mutableSetOf<String>()
    private val autoBalanceSyncAttempted = mutableSetOf<String>()

    val preferences: StateFlow<PanguUserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = PanguUserPreferences()
        )

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            unwrapFirestoreOrRethrow(error, "userProfile")
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val groupsState: StateFlow<UiState<List<PanguGroup>>> = repository.observeGroups(currentUserId)
        .toUiState("groups")

    val allAuditLogsState: StateFlow<UiState<List<Pair<PanguGroup, ActivityAuditLog>>>> =
        repository.observeAllAuditLogs(currentUserId)
            .toUiState("allAuditLogs")

    val allMessagesState: StateFlow<UiState<List<Pair<PanguGroup, GroupMessage>>>> =
        repository.observeAllMessages(currentUserId)
            .toUiState("allMessages")

    val pendingSettlementsState: StateFlow<UiState<List<Pair<PanguGroup, PanguSettlement>>>> =
        repository.observeAllPendingSettlements(currentUserId)
            .toUiState("pendingSettlements")

    val myPremiumRequest: StateFlow<PremiumRequest?> =
        repository.observeMyPremiumRequest(currentUserId)
            .catch { error ->
                unwrapFirestoreOrRethrow(error, "myPremiumRequest")
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    val isOwnerAccount: Boolean
        get() {
            val authUser = Firebase.auth.currentUser ?: return false
            val email = com.example.data.resolveUserEmail(
                primaryEmail = authUser.email,
                providerEmails = authUser.providerData.map { it.email }
            )
            return UserProfile.isOwnerEmail(email)
        }

    val ownerPremiumRequests: StateFlow<List<PremiumRequest>> =
        if (isOwnerAccount) {
            repository.observeAllPremiumRequests()
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "ownerPremiumRequests")
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList()
                )
        } else {
            MutableStateFlow(emptyList())
        }

    val ownerAllUsers: StateFlow<List<UserProfile>> =
        if (isOwnerAccount) {
            repository.observeAllUsersForOwner()
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "ownerAllUsers")
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList()
                )
        } else {
            MutableStateFlow(emptyList())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val groupDetailState: StateFlow<UiState<GroupDetailState?>> = _selectedGroupId
        .flatMapLatest { groupId ->
            if (groupId == null) {
                flowOf(UiState.Success(null))
            } else {
                combine(
                    repository.observeGroup(groupId),
                    repository.observeExpenses(groupId, currentUserId),
                    repository.observeSettlements(groupId, currentUserId),
                    repository.observeAdjustments(groupId, currentUserId),
                    repository.observeMessages(groupId, currentUserId),
                    repository.observeGroupAuditLogs(groupId, currentUserId),
                    repository.observeExpenseChangeRequests(groupId, currentUserId),
                    _selectedCycleOverride
                ) { array ->
                    val group = array[0] as PanguGroup?
                    @Suppress("UNCHECKED_CAST")
                    val expenses = array[1] as List<PanguExpense>
                    @Suppress("UNCHECKED_CAST")
                    val settlements = array[2] as List<PanguSettlement>
                    @Suppress("UNCHECKED_CAST")
                    val adjustments = array[3] as List<PanguLedgerAdjustment>
                    @Suppress("UNCHECKED_CAST")
                    val messages = array[4] as List<GroupMessage>
                    @Suppress("UNCHECKED_CAST")
                    val auditLogs = array[5] as List<ActivityAuditLog>
                    @Suppress("UNCHECKED_CAST")
                    val expenseChangeRequests = array[6] as List<PanguExpenseChangeRequest>
                    val cycleOverride = array[7] as String?

                    if (group == null) {
                        return@combine UiState.Success(null)
                    }

                    val availableCycles = (group.closedCycles + group.activeCycleId +
                        group.openingBalancesByCycle.keys +
                        expenses.map { it.cycleId } + settlements.map { it.cycleId } +
                        adjustments.flatMap { listOf(it.cycleId, it.originalCycleId) })
                        .filter { it.matches(Regex("^\\d{4}-\\d{2}$")) }
                        .distinct()
                        .sortedDescending()

                    val viewingCycle = cycleOverride?.takeIf { it in availableCycles }
                        ?: group.activeCycleId

                    val ledgerExpenses = expenses.map { it.toLedgerEntry() }
                    val ledgerSettlements = settlements.map { it.toLedgerEntry() }
                    val ledgerAdjustments = adjustments.map { it.toLedgerEntry() }
                    val storedOpenings = group.openingBalancesByCycle.mapValues { (cycle, _) ->
                        group.parsedOpeningBalances(cycle)
                    }
                    val openingForCycle = storedOpenings[viewingCycle].orEmpty()
                    val expectedOpening = runCatching {
                        MonthlyRolloverManager.computeExpectedOpeningBalances(
                            targetCycleId = viewingCycle,
                            closedCycles = group.closedCycles,
                            storedOpeningsByCycle = storedOpenings,
                            memberIds = group.members.keys,
                            expenses = ledgerExpenses,
                            settlements = ledgerSettlements,
                            adjustments = ledgerAdjustments
                        )
                    }.getOrElse { openingForCycle.filterValues { v -> v != 0L } }
                    val hasCarryForwardDrift =
                        expectedOpening.filterValues { it != 0L } != openingForCycle.filterValues { it != 0L }
                    val effectiveOpening = if (hasCarryForwardDrift) expectedOpening else openingForCycle
                    val summary = MonthlyRolloverManager.computeCycleSummary(
                        cycleId = viewingCycle,
                        memberIds = group.members.keys,
                        openingBalancesPaise = effectiveOpening,
                        expenses = ledgerExpenses,
                        settlements = ledgerSettlements,
                        adjustments = ledgerAdjustments
                    )
                    val hasBalanceMismatch = viewingCycle == group.activeCycleId &&
                        group.parsedMemberBalances().filterValues { it != 0L } !=
                        summary.closingBalancesPaise.filterValues { it != 0L }

                    val debts = SettlementEngine.simplifyDebts(summary.closingBalancesPaise)
                    val calendarCycle = MonthlyRolloverManager.currentCycleId()
                    val isPausedAfterRevert = group.autoRolloverPausedCycle == group.activeCycleId
                    val needsAutoRollover = !isPausedAfterRevert && MonthlyRolloverManager.shouldAutoRollover(
                        activeCycleId = group.activeCycleId,
                        currentCalendarCycleId = calendarCycle,
                        closedCycles = group.closedCycles
                    )

                    val deletedExpensesById = expenses.filter { it.deleted }.associateBy { it.id }
                    val netDeltasBySource = adjustments
                        .filter { it.sourceExpenseId.isNotBlank() }
                        .groupBy { it.sourceExpenseId }
                        .mapValues { (_, list) ->
                            val totals = mutableMapOf<String, Long>()
                            list.forEach { adj ->
                                adj.parsedMemberDeltasPaise().forEach { (mId, delta) ->
                                    totals[mId] = (totals[mId] ?: 0L) + delta
                                }
                            }
                            totals.values.any { it != 0L }
                        }
                    val orphanedLateAdjustments = adjustments
                        .filter { adj ->
                            adj.type == "LATE_EXPENSE" &&
                                adj.sourceExpenseId.isNotBlank() &&
                                adj.sourceExpenseId in deletedExpensesById &&
                                (netDeltasBySource[adj.sourceExpenseId] == true)
                        }
                        .distinctBy { it.sourceExpenseId }
                        .mapNotNull { adj -> deletedExpensesById[adj.sourceExpenseId]?.let { it to adj } }

                    val state: UiState<GroupDetailState?> = UiState.Success(
                        GroupDetailState(
                            group = group,
                            viewingCycleId = viewingCycle,
                            availableCycles = availableCycles,
                            expenses = expenses,
                            cycleExpenses = expenses.filter { !it.deleted && it.cycleId == viewingCycle },
                            settlements = settlements,
                            cycleSettlements = settlements.filter { it.cycleId == viewingCycle },
                            adjustments = adjustments,
                            cycleAdjustments = adjustments.filter { it.cycleId == viewingCycle },
                            messages = messages,
                            auditLogs = auditLogs,
                            cycleSummary = summary,
                            simplifiedDebts = debts,
                            autoRolloverPending = needsAutoRollover,
                            hasCarryForwardDrift = hasCarryForwardDrift,
                            expectedOpeningBalancesPaise = expectedOpening,
                            hasBalanceMismatch = hasBalanceMismatch,
                            orphanedLateAdjustments = orphanedLateAdjustments,
                            expenseChangeRequests = expenseChangeRequests
                        )
                    )
                    state
                }.catch { error ->
                    val root = unwrapFirestoreOrRethrow(error, "groupDetail")
                    emit(UiState.Error(root.message ?: "Unable to load group details"))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(null)
        )

    init {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null) {
            viewModelScope.launch {
                runCatching { currentUser.reload().await() }
                val freshUser = Firebase.auth.currentUser ?: currentUser
                val resolvedEmail = com.example.data.resolveUserEmail(
                    primaryEmail = freshUser.email,
                    providerEmails = freshUser.providerData.map { it.email }
                )
                repository.ensureUserProfile(
                    displayName = freshUser.displayName ?: "Pangu Member",
                    email = resolvedEmail
                )
            }
        }
    }

    fun createSecureGroupInvite(groupId: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createSecureGroupInvite(groupId)
            _isBusy.value = false
            result.onSuccess(onCreated).onFailure { error ->
                emitMessage(error.message ?: "Unable to create group invitation.")
            }
        }
    }

    suspend fun claimSecureGroupInvite(
        groupId: String,
        inviteToken: String,
        name: String,
        phone: String
    ): Boolean {
        return repository.claimSecureGroupInvite(groupId, inviteToken, name, phone)
            .onFailure { error ->
                Log.w("PanguMainViewModel", "Secure invite claim failed for group $groupId", error)
            }.isSuccess
    }

    suspend fun claimInvitedGroup(groupId: String): Result<Boolean> {
        return repository.claimInvitedGroup(groupId).onFailure { error ->
            Log.w("PanguMainViewModel", "Invite claim failed for group $groupId", error)
        }
    }

    fun openGroup(groupId: String) {
        _selectedCycleOverride.value = null
        _selectedGroupId.value = groupId
        viewModelScope.launch {
            repository.syncGroupFromServer(groupId)
        }
    }

    fun syncCurrentGroup(groupId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.syncGroupFromServer(groupId)
            _isBusy.value = false
            result.onSuccess {
                emitMessage("Synced latest balances from server")
            }.onFailure { err ->
                emitMessage("Could not sync right now: ${err.message ?: "Offline"}")
            }
        }
    }

    fun refreshAllData() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            val startedAt = System.currentTimeMillis()
            val result = repository.syncGroupsFromServer(currentUserId)
            val elapsed = System.currentTimeMillis() - startedAt
            if (elapsed < 350L) delay(350L - elapsed)
            _isRefreshing.value = false
            result.onSuccess {
                emitMessage("Refreshed latest data")
            }.onFailure {
                emitMessage("Could not refresh right now — showing saved data")
            }
        }
    }

    fun refreshCurrentGroup(groupId: String) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            val startedAt = System.currentTimeMillis()
            val result = repository.syncGroupFromServer(groupId)
            val elapsed = System.currentTimeMillis() - startedAt
            if (elapsed < 350L) delay(350L - elapsed)
            _isRefreshing.value = false
            result.onSuccess {
                emitMessage("Refreshed latest group data")
            }.onFailure {
                emitMessage("Could not refresh right now — showing saved data")
            }
        }
    }

    fun closeGroupDetail() {
        _selectedGroupId.value = null
        _selectedCycleOverride.value = null
    }

    fun selectCycle(cycleId: String) {
        _selectedCycleOverride.value = cycleId
    }

    /**
     * Automatically triggers month-end rollover when a user opens a group whose active cycle
     * belongs to a past calendar month.
     */
    fun triggerAutoRolloverIfNeeded(detail: GroupDetailState) {
        if (!detail.autoRolloverPending) return
        if (detail.group.autoRolloverPausedCycle == detail.group.activeCycleId) return
        val key = "${detail.group.id}:${detail.group.activeCycleId}"
        if (!autoRolloverAttempted.add(key)) return

        viewModelScope.launch {
            val result = repository.closeMonthAndCarryForward(
                groupId = detail.group.id,
                cycleId = detail.group.activeCycleId,
                expenses = detail.expenses,
                settlements = detail.settlements,
                adjustments = detail.adjustments,
                isAutoRollover = true
            )
            result.onSuccess { summary ->
                _selectedCycleOverride.value = summary.nextCycleId
                emitMessage(
                    "Auto-rolled ${MonthlyRolloverManager.formatCycleLabel(summary.cycleId)} → ${MonthlyRolloverManager.formatCycleLabel(summary.nextCycleId)}"
                )
            }.onFailure { err ->
                autoRolloverAttempted.remove(key)
                emitMessage(err.message ?: "Auto-rollover failed")
            }
        }
    }

    fun closeMonthManually(detail: GroupDetailState) {
        runMutation("Month closed & balances carried forward!") {
            val res = repository.closeMonthAndCarryForward(
                groupId = detail.group.id,
                cycleId = detail.group.activeCycleId,
                expenses = detail.expenses,
                settlements = detail.settlements,
                adjustments = detail.adjustments,
                isAutoRollover = false
            )
            res.onSuccess { summary ->
                _selectedCycleOverride.value = summary.nextCycleId
                autoRolloverAttempted.remove("${detail.group.id}:${detail.group.activeCycleId}")
            }
            res.map { }
        }
    }

    fun requestRevertCloseMonth(
        groupId: String,
        targetCycleId: String,
        reason: String,
        directOwnerRevert: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.requestRevertCloseMonth(
                groupId = groupId,
                targetCycleId = targetCycleId,
                reason = reason,
                directOwnerRevert = directOwnerRevert
            )
            _isBusy.value = false
            result.onSuccess { executedImmediately ->
                if (executedImmediately) {
                    _selectedCycleOverride.value = targetCycleId
                    autoRolloverAttempted.remove("$groupId:$targetCycleId")
                    _soundEvents.tryEmit(
                        PanguActionFeedback(
                            event = PanguSoundEvent.MONTH_REVERTED,
                            label = "Cycle Reverted",
                            subtitle = "${MonthlyRolloverManager.formatCycleLabel(targetCycleId)} reopened"
                        )
                    )
                    emitMessage("Month close reverted & balances restored!")
                } else {
                    emitMessage("Revert request sent — waiting for owner or another active member.")
                }
            }.onFailure { err ->
                emitMessage(err.message ?: "Operation failed")
            }
        }
    }

    fun cancelOrRejectRevertCloseMonth(groupId: String, isReject: Boolean) {
        runMutation(if (isReject) "Revert request rejected." else "Revert request cancelled.") {
            repository.cancelOrRejectRevertCloseMonth(groupId, isReject)
        }
    }

    fun approveRevertCloseMonth(groupId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.approveRevertCloseMonth(groupId)
            _isBusy.value = false
            res.onSuccess { reopenedCycle ->
                _selectedCycleOverride.value = reopenedCycle
                autoRolloverAttempted.remove("$groupId:$reopenedCycle")
                _soundEvents.tryEmit(
                    PanguActionFeedback(
                        event = PanguSoundEvent.MONTH_REVERTED,
                        label = "Cycle Reverted",
                        subtitle = "${MonthlyRolloverManager.formatCycleLabel(reopenedCycle)} reopened cleanly"
                    )
                )
                emitMessage("Month close reverted & balances restored!")
            }.onFailure { err ->
                emitMessage(err.message ?: "Operation failed")
            }
        }
    }

    fun ownerArchiveAndCreateFreshGroup(
        groupId: String,
        reason: String,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.ownerArchiveAndCreateFreshGroup(groupId, reason)
            _isBusy.value = false
            res.onSuccess { newGroupId ->
                _soundEvents.tryEmit(
                    PanguActionFeedback(
                        event = PanguSoundEvent.GROUP_RESET,
                        label = "Fresh Group Created",
                        subtitle = "Old group archived & new copy at ₹0.00"
                    )
                )
                emitMessage("Archived old group & opened fresh ₹0.00 group!")
                openGroup(newGroupId)
                onCreated(newGroupId)
            }.onFailure { err ->
                emitMessage(err.message ?: "Could not archive & recreate group")
            }
        }
    }

    fun ownerResetGroupFresh(groupId: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.ownerResetGroupFresh(groupId, reason)
            _isBusy.value = false
            res.onSuccess {
                _selectedCycleOverride.value = MonthlyRolloverManager.currentCycleId()
                autoRolloverAttempted.clear()
                autoBalanceSyncAttempted.clear()
                _soundEvents.tryEmit(
                    PanguActionFeedback(
                        event = PanguSoundEvent.GROUP_RESET,
                        label = "Group Reset Complete",
                        subtitle = "Ledger erased & balances set cleanly to ₹0.00"
                    )
                )
                emitMessage("Group erased & reset cleanly to ₹0.00!")
            }.onFailure { err ->
                emitMessage(err.message ?: "Could not reset group")
            }
        }
    }

    fun createGroup(
        name: String,
        description: String,
        additionalMembers: List<GroupMember>,
        initialCycleId: String = MonthlyRolloverManager.currentCycleId(),
        currency: String = "INR",
        onCreated: (String) -> Unit = {}
    ) {
        val profile = userProfile.value
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createGroup(
                name = name,
                description = description,
                selfUpiId = profile?.upiId.orEmpty(),
                selfPhone = profile?.phone.orEmpty(),
                additionalMembers = additionalMembers,
                initialCycleId = initialCycleId,
                currency = currency
            )
            _isBusy.value = false
            result.onSuccess { groupId ->
                emitMessage("Created group \"$name\"")
                onCreated(groupId)
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to create group")
            }
        }
    }

    fun addMember(groupId: String, name: String, phone: String, email: String, upiId: String) {
        runMutation("Added $name to group") { repository.addGroupMember(groupId, name, phone, email, upiId) }
    }

    fun updateMember(groupId: String, memberId: String, name: String, phone: String, email: String, upiId: String) {
        runMutation("Member details updated") { repository.updateGroupMember(groupId, memberId, name, phone, email, upiId) }
    }

    fun archiveGroup(groupId: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.archiveGroup(groupId)
            _isBusy.value = false
            result.onSuccess {
                emitMessage("Group deleted. Historical records are retained.")
                onSuccess()
            }.onFailure { error ->
                emitMessage(error.message ?: "Unable to delete group")
            }
        }
    }

    fun removeMember(groupId: String, memberId: String, reason: String) {
        runMutation("Member removed from group") {
            repository.removeGroupMember(groupId, memberId, reason)
        }
    }

    fun restoreMember(groupId: String, memberId: String) {
        runMutation("Member restored to group") {
            repository.restoreGroupMember(groupId, memberId)
        }
    }

    fun createExpense(
        groupId: String,
        title: String,
        category: String,
        amountPaise: Long,
        paidByMemberId: String,
        splitType: String,
        splitsPaise: Map<String, Long>,
        notes: String,
        expenseDateMillis: Long? = null
    ) {
        val currency = (groupDetailState.value as? UiState.Success)?.data?.group?.currency ?: "INR"
        val amtText = com.example.domain.accounting.PanguCurrency.format(amountPaise, currency)
        runMutation(
            successMessage = "Added expense \"$title\"",
            feedback = PanguActionFeedback(
                event = PanguSoundEvent.EXPENSE_ADDED,
                label = "Transaction Added",
                subtitle = "$title • $amtText"
            )
        ) {
            repository.createExpense(
                groupId = groupId,
                title = title,
                category = category,
                amountPaise = amountPaise,
                paidByMemberId = paidByMemberId,
                splitType = splitType,
                splitsPaise = splitsPaise,
                notes = notes,
                expenseDateMillis = expenseDateMillis
            ).map { }
        }
    }

    fun correctExpense(
        groupId: String,
        expenseId: String,
        newTitle: String,
        newCategory: String,
        newAmountPaise: Long,
        newPaidByMemberId: String,
        newSplitType: String,
        newSplitsPaise: Map<String, Long>,
        newNotes: String,
        reason: String
    ) {
        val currency = (groupDetailState.value as? UiState.Success)?.data?.group?.currency ?: "INR"
        val amtText = com.example.domain.accounting.PanguCurrency.format(newAmountPaise, currency)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.correctExpense(
                groupId = groupId,
                expenseId = expenseId,
                newTitle = newTitle,
                newCategory = newCategory,
                newAmountPaise = newAmountPaise,
                newPaidByMemberId = newPaidByMemberId,
                newSplitType = newSplitType,
                newSplitsPaise = newSplitsPaise,
                newNotes = newNotes,
                correctionReason = reason
            )
            _isBusy.value = false
            result.onSuccess { appliedDirectly ->
                if (appliedDirectly) {
                    _soundEvents.tryEmit(
                        PanguActionFeedback(
                            event = PanguSoundEvent.EXPENSE_UPDATED,
                            label = "Transaction Updated",
                            subtitle = "$newTitle • $amtText"
                        )
                    )
                    emitMessage("Correction saved to audit log")
                } else {
                    emitMessage("Edit submitted for confirmation (original payer, admin, or another member)")
                }
            }.onFailure { err ->
                emitMessage(err.message ?: "Operation failed")
            }
        }
    }

    fun deleteExpense(groupId: String, expenseId: String, reason: String) {
        val existing = (groupDetailState.value as? UiState.Success)?.data?.expenses?.firstOrNull { it.id == expenseId }
        val currency = (groupDetailState.value as? UiState.Success)?.data?.group?.currency ?: "INR"
        val detailLine = existing?.let {
            "${it.title} • ${com.example.domain.accounting.PanguCurrency.format(it.amountPaise, currency)}"
        }.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteExpense(groupId, expenseId, reason)
            _isBusy.value = false
            result.onSuccess { appliedDirectly ->
                if (appliedDirectly) {
                    _soundEvents.tryEmit(
                        PanguActionFeedback(
                            event = PanguSoundEvent.EXPENSE_DELETED,
                            label = "Transaction Removed",
                            subtitle = detailLine.ifBlank { reason }
                        )
                    )
                    emitMessage("Expense removed & logged")
                } else {
                    emitMessage("Deletion submitted for confirmation (original payer, admin, or another member)")
                }
            }.onFailure { err ->
                emitMessage(err.message ?: "Operation failed")
            }
        }
    }

    fun approveExpenseChangeRequest(
        groupId: String,
        requestId: String,
        reviewNote: String = ""
    ) {
        val req = (groupDetailState.value as? UiState.Success)?.data?.expenseChangeRequests?.firstOrNull { it.id == requestId }
        val currency = (groupDetailState.value as? UiState.Success)?.data?.group?.currency ?: "INR"
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.reviewExpenseChangeRequest(
                groupId = groupId,
                requestId = requestId,
                approve = true,
                reviewNote = reviewNote
            )
            _isBusy.value = false
            result.onSuccess {
                val isDelete = req?.changeType == "DELETE"
                val title = if (isDelete) req?.beforeTitle.orEmpty() else req?.proposedTitle.orEmpty()
                val paise = if (isDelete) (req?.beforeAmountPaise ?: 0L) else (req?.proposedAmountPaise ?: 0L)
                val subtitle = if (title.isNotBlank()) {
                    "$title • ${com.example.domain.accounting.PanguCurrency.format(paise, currency)}"
                } else {
                    "Ledger & balances updated"
                }
                _soundEvents.tryEmit(
                    PanguActionFeedback(
                        event = if (isDelete) PanguSoundEvent.EXPENSE_DELETED else PanguSoundEvent.EXPENSE_UPDATED,
                        label = if (isDelete) "Deletion Confirmed" else "Edit Confirmed",
                        subtitle = subtitle
                    )
                )
                emitMessage(if (isDelete) "Expense deletion confirmed & applied" else "Expense edit confirmed & applied")
            }.onFailure { err ->
                emitMessage(err.message ?: "Could not confirm change request")
            }
        }
    }

    fun rejectExpenseChangeRequest(
        groupId: String,
        requestId: String,
        reviewNote: String = ""
    ) {
        runMutation("Change request rejected — original expense kept unchanged") {
            repository.reviewExpenseChangeRequest(
                groupId = groupId,
                requestId = requestId,
                approve = false,
                reviewNote = reviewNote
            )
        }
    }

    fun cancelExpenseChangeRequest(groupId: String, requestId: String) {
        runMutation("Change request cancelled") {
            repository.cancelExpenseChangeRequest(groupId, requestId)
        }
    }

    fun reconcileOrphanedLateExpense(groupId: String, expenseId: String, title: String) {
        runMutation(
            successMessage = "Reversed \"$title\" & synced balances",
            feedback = PanguActionFeedback(
                event = PanguSoundEvent.EXPENSE_DELETED,
                label = "Adjustment Reversed",
                subtitle = title
            )
        ) {
            repository.reconcileOrphanedLateExpenseReversal(
                groupId = groupId,
                expenseId = expenseId,
                reason = "Posted missing reversal for deleted late expense \"$title\""
            )
        }
    }

    fun reconcileCarryForwardAndBalances(
        groupId: String,
        activeCycleId: String = "",
        silent: Boolean = false
    ) {
        val syncKey = "cf:$groupId:$activeCycleId"
        if (silent && !autoBalanceSyncAttempted.add(syncKey)) return
        viewModelScope.launch {
            if (!silent) _isBusy.value = true
            val result = repository.reconcileCarryForwardAndBalances(groupId)
            if (!silent) _isBusy.value = false
            result.onSuccess { changed ->
                if (!silent) {
                    emitMessage(
                        if (changed) "Carry-forward openings & stored balances reconciled cleanly."
                        else "Carry-forward openings & balances are already in sync."
                    )
                }
            }.onFailure { err ->
                if (silent) {
                    autoBalanceSyncAttempted.remove(syncKey)
                } else {
                    emitMessage(err.message ?: "Unable to reconcile carry-forward balances right now.")
                }
            }
        }
    }

    fun reconcileGroupBalances(groupId: String, activeCycleId: String = "", silent: Boolean = false) {
        val syncKey = "$groupId:$activeCycleId"
        if (silent && !autoBalanceSyncAttempted.add(syncKey)) return
        viewModelScope.launch {
            if (!silent) _isBusy.value = true
            val result = repository.reconcileGroupBalances(groupId)
            if (!silent) _isBusy.value = false
            result.onSuccess { changed ->
                if (!silent) {
                    emitMessage(if (changed) "Stored group balances synced to double-entry ledger." else "Balances are already in sync.")
                }
            }.onFailure { err ->
                if (silent) {
                    autoBalanceSyncAttempted.remove(syncKey)
                } else {
                    emitMessage(err.message ?: "Unable to sync balances right now.")
                }
            }
        }
    }

    fun initiatePendingSettlement(
        groupId: String,
        fromMemberId: String,
        toMemberId: String,
        expectedAmountPaise: Long,
        actualPaidPaise: Long,
        paymentMethod: String,
        upiId: String,
        upiTxnId: String,
        note: String,
        onRecorded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.initiatePendingSettlement(
                groupId = groupId,
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                expectedAmountPaise = expectedAmountPaise,
                actualPaidPaise = actualPaidPaise,
                paymentMethod = paymentMethod,
                upiId = upiId,
                upiTxnId = upiTxnId,
                note = note
            )
            _isBusy.value = false
            result.onSuccess {
                emitMessage("Settlement logged as PENDING_CONFIRMATION. Confirm once received.")
                onRecorded()
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to record settlement")
            }
        }
    }

    fun confirmSettlement(
        groupId: String,
        settlementId: String,
        confirmedActualPaidPaise: Long? = null,
        note: String = ""
    ) {
        runMutation(
            successMessage = "Settlement CONFIRMED & ledger updated!",
            feedback = PanguActionFeedback(
                event = PanguSoundEvent.SETTLEMENT_CONFIRMED,
                label = "Settlement Confirmed",
                subtitle = note.ifBlank { "Balances squared up cleanly" }
            )
        ) {
            repository.confirmSettlement(groupId, settlementId, confirmedActualPaidPaise, note)
        }
    }

    fun correctSettlement(
        groupId: String,
        settlementId: String,
        newActualPaidPaise: Long,
        reason: String
    ) {
        runMutation("Settlement updated & logged") {
            repository.correctSettlement(groupId, settlementId, newActualPaidPaise, reason)
        }
    }

    fun cancelPendingSettlement(groupId: String, settlementId: String, reason: String) {
        runMutation("Pending settlement cancelled") {
            repository.cancelPendingSettlement(groupId, settlementId, reason)
        }
    }

    fun sendChatMessage(groupId: String, body: String) {
        viewModelScope.launch {
            repository.sendChatMessage(groupId, body).onFailure { err ->
                emitMessage(err.message ?: "Failed to send message")
            }
        }
    }

    fun sendSettlementReminder(groupId: String) {
        viewModelScope.launch {
            repository.sendSettlementReminder(groupId)
                .onSuccess { (count, pushAccepted) ->
                    val status = if (pushAccepted) {
                        "Push request accepted by the notification service; device delivery is not guaranteed."
                    } else {
                        "Push notifications are not connected."
                    }
                    emitMessage("Reminder message posted for $count unsettled members. $status")
                }
                .onFailure { err -> emitMessage(err.message ?: "Failed to send settlement reminder") }
        }
    }

    private val _csvImportProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val csvImportProgress: StateFlow<Pair<Int, Int>?> = _csvImportProgress.asStateFlow()

    fun importCsvTemplate(csvText: String, fallbackGroupName: String = "Imported Group") {
        if (_csvImportProgress.value != null) return
        val parsedResult = com.example.data.PanguCsvTemplateImporter.parseAndValidate(csvText, fallbackGroupName)
        val parsed = parsedResult.getOrElse { err ->
            emitMessage(err.message ?: "Invalid CSV template")
            return
        }
        viewModelScope.launch {
            _csvImportProgress.value = 0 to parsed.expenses.size
            val result = com.example.data.PanguCsvTemplateImporter.importIntoFirestore(repository, parsed) { done, total ->
                _csvImportProgress.value = done to total
            }
            _csvImportProgress.value = null
            result.onSuccess { groupId ->
                emitMessage("Imported '${parsed.groupName}' (${parsed.expenses.size} txns · ₹${"%.2f".format(java.util.Locale.US, parsed.totalPaise / 100.0)})")
                openGroup(groupId)
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to import CSV template")
            }
        }
    }

    fun importCsvIntoGroup(group: PanguGroup, csvText: String) {
        if (_csvImportProgress.value != null) return
        val parsed = com.example.data.PanguCsvTemplateImporter.parseAndValidate(
            csvText = csvText,
            fallbackGroupName = group.name,
            allowMissingContacts = true,
            allowMultiCycle = true
        ).getOrElse { err ->
            emitMessage(err.message ?: "Invalid backup CSV")
            return
        }
        viewModelScope.launch {
            _csvImportProgress.value = 0 to parsed.expenses.size
            val result = com.example.data.PanguCsvTemplateImporter.importIntoExistingGroup(
                repository = repository,
                targetGroup = group,
                parsed = parsed
            ) { done, total ->
                _csvImportProgress.value = done to total
            }
            _csvImportProgress.value = null
            result.onSuccess { count ->
                _soundEvents.tryEmit(
                    PanguActionFeedback(
                        event = PanguSoundEvent.EXPENSE_ADDED,
                        label = "CSV Imported",
                        subtitle = "$count transaction(s) restored cleanly"
                    )
                )
                emitMessage("Imported $count corrected transaction(s) into ${group.name}!")
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to import CSV into group")
            }
        }
    }

    fun updateTheme(theme: PanguColorTheme) {
        viewModelScope.launch {
            preferencesRepository.setTheme(theme)
            syncPreferencesToProfile()
        }
    }

    fun updateLayoutPreset(layout: PanguLayoutPreset) {
        viewModelScope.launch {
            preferencesRepository.setLayoutPreset(layout)
            syncPreferencesToProfile()
        }
    }

    fun applyThemePack(theme: PanguColorTheme, layout: PanguLayoutPreset, packName: String) {
        viewModelScope.launch {
            preferencesRepository.setTheme(theme)
            preferencesRepository.setLayoutPreset(layout)
            syncPreferencesToProfile()
            _soundEvents.tryEmit(
                PanguActionFeedback(
                    event = PanguSoundEvent.PACK_APPLIED,
                    label = "${packName.uppercase()} ACTIVE",
                    subtitle = "Voice & theme animations enabled"
                )
            )
            emitMessage("Applied $packName pack")
        }
    }

    fun updateGroupStyleOverride(
        groupId: String,
        theme: PanguColorTheme?,
        layout: PanguLayoutPreset?
    ) {
        viewModelScope.launch {
            preferencesRepository.setGroupStyleOverride(groupId, theme, layout)
            emitMessage(
                if (theme == null && layout == null) "Group reset to global style"
                else "Group style updated"
            )
        }
    }

    fun updateUserPhoto(photoDataUrl: String) {
        runMutation(if (photoDataUrl.isBlank()) "Profile photo reset to email avatar" else "Profile photo updated") {
            repository.updateUserPhoto(photoDataUrl)
        }
    }

    fun submitAnonymousFeedback(
        category: String,
        message: String,
        rating: Int?,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.submitAnonymousFeedback(
                category = category,
                message = message,
                rating = rating,
                appVersion = com.example.BuildConfig.VERSION_NAME
            )
            onDone(res)
        }
    }

    fun updateGroupPhoto(groupId: String, photoDataUrl: String) {
        runMutation(if (photoDataUrl.isBlank()) "Group photo removed" else "Group photo updated") {
            repository.updateGroupPhoto(groupId, photoDataUrl)
        }
    }

    fun syncMemberPhotoInGroup(groupId: String, photoDataUrl: String) {
        viewModelScope.launch {
            repository.syncMemberPhotoInGroup(groupId, photoDataUrl)
        }
    }

    fun updateGroupCurrency(groupId: String, currencyCode: String) {
        val resolved = com.example.domain.accounting.PanguCurrency.fromCode(currencyCode)
        runMutation("Group currency set to ${resolved.code} (${resolved.symbol})") {
            repository.updateGroupCurrency(groupId, resolved.code)
        }
    }

    fun updateThemeMode(mode: com.example.ui.theme.PanguThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
            emitMessage("Theme mode: ${mode.displayName}")
        }
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setUseDynamicColor(enabled)
            emitMessage(if (enabled) "Matching phone wallpaper colors" else "Using Pangu palette colors")
        }
    }

    fun resetToDefaultTheme() {
        viewModelScope.launch {
            preferencesRepository.resetToDefaultTheme()
            syncPreferencesToProfile()
            emitMessage("Reset to Pangu Default (Follows Phone Theme)")
        }
    }

    fun submitPremiumRequest(note: String) {
        val profile = userProfile.value
        val authUser = Firebase.auth.currentUser
        val email = profile?.email?.takeIf { it.isNotBlank() && it != "member@pangu.app" }
            ?: com.example.data.resolveUserEmail(
                authUser?.email,
                authUser?.providerData?.map { it.email }.orEmpty()
            )
        val displayName = profile?.displayName?.ifBlank { authUser?.displayName ?: "Pangu Member" }
            ?: authUser?.displayName
            ?: "Pangu Member"
        runMutation("Premium request sent to owner!") {
            repository.submitPremiumRequest(displayName, email, note)
        }
    }

    fun reviewPremiumRequest(
        targetUserId: String,
        status: String,
        approveDays: Int? = 90,
        isFounder: Boolean = false,
        adminNote: String = "",
        startsAtMs: Long? = null,
        expiresAtMs: Long? = null
    ) {
        val startsTs = startsAtMs?.let { com.google.firebase.Timestamp(java.util.Date(it)) }
        val expiresTs = expiresAtMs?.let { com.google.firebase.Timestamp(java.util.Date(it)) }
        val msg = when {
            status == "APPROVED" && isFounder -> "Granted Lifetime Founder access"
            status == "APPROVED" -> "Approved Premium access"
            status == "REJECTED" -> "Request rejected"
            else -> "Access reverted to Free"
        }
        runMutation(msg) {
            repository.reviewPremiumRequest(
                targetUserId = targetUserId,
                status = status,
                approveDays = approveDays,
                isFounder = isFounder,
                adminNote = adminNote,
                startsAt = startsTs,
                customExpiresAt = expiresTs
            )
        }
    }

    fun updateUserPlanByOwner(
        targetUserId: String,
        tier: String,
        isFounder: Boolean,
        days: Int? = 90,
        startsAtMs: Long? = null,
        expiresAtMs: Long? = null
    ) {
        val effectiveStartMs = if (tier != "PREMIUM" || isFounder) null else (startsAtMs ?: System.currentTimeMillis())
        val effectiveStartTs = effectiveStartMs?.let { com.google.firebase.Timestamp(java.util.Date(it)) }
        val expiresAt = when {
            tier != "PREMIUM" || isFounder -> null
            expiresAtMs != null -> com.google.firebase.Timestamp(java.util.Date(expiresAtMs))
            days == null -> null
            else -> com.google.firebase.Timestamp(
                java.util.Date((effectiveStartMs ?: System.currentTimeMillis()) + days.toLong() * 86_400_000L)
            )
        }
        val status = when {
            tier != "PREMIUM" -> "ACTIVE"
            isFounder || expiresAt == null -> "LIFETIME"
            else -> "ACTIVE"
        }
        val msg = when {
            tier != "PREMIUM" -> "User reverted to Free plan"
            isFounder -> "Granted Lifetime Founder access"
            else -> "Updated Premium access dates"
        }
        runMutation(msg) {
            repository.updateUserPlanByOwner(targetUserId, tier, status, isFounder, expiresAt, effectiveStartTs)
        }
    }

    fun updateSeasonalAdminConfig(json: String, feedbackMessage: String = "Seasonal theme updated") {
        viewModelScope.launch {
            preferencesRepository.setSeasonalAdminConfigJson(json)
            emitMessage(feedbackMessage)
        }
    }

    fun updatePackSoundsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPackSoundsEnabled(enabled)
            emitMessage(if (enabled) "Pack sound effects enabled" else "Pack sound effects muted")
        }
    }

    fun updatePackVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPackVoiceEnabled(enabled)
            emitMessage(if (enabled) "Voice cues enabled" else "Voice cues muted")
        }
    }

    fun updatePackEffectsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPackEffectsEnabled(enabled)
            emitMessage(if (enabled) "Celebration FX enabled" else "Celebration FX turned off")
        }
    }

    fun updatePackVoiceLanguage(code: String) {
        viewModelScope.launch {
            preferencesRepository.setPackVoiceLanguage(code)
            emitMessage("Voice language updated")
        }
    }

    fun updatePackVoiceStyle(code: String) {
        viewModelScope.launch {
            preferencesRepository.setPackVoiceStyle(code)
            emitMessage("Voice style updated")
        }
    }

    fun updateReminderSettings(
        enabled: Boolean,
        quietHoursEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int
    ) {
        viewModelScope.launch {
            preferencesRepository.setReminderSettings(
                remindersEnabled = enabled,
                quietHoursEnabled = quietHoursEnabled,
                quietStartHour = quietStartHour,
                quietEndHour = quietEndHour
            )
            syncPreferencesToProfile()
            emitMessage(if (enabled) "Auto-reminders enabled" else "Auto-reminders paused")
        }
    }

    fun saveUserProfile(displayName: String, phone: String, upiId: String) {
        val prefs = preferences.value
        runMutation("Profile & UPI ID saved") {
            repository.updateUserProfile(
                displayName = displayName,
                phone = phone,
                upiId = upiId,
                notificationsEnabled = prefs.remindersEnabled,
                quietStartHour = prefs.quietStartHour,
                quietEndHour = prefs.quietEndHour,
                selectedTheme = prefs.theme.name,
                selectedLayout = prefs.layoutPreset.name
            )
        }
    }

    private suspend fun syncPreferencesToProfile() {
        val profile = userProfile.value ?: return
        val prefs = preferencesRepository.currentPreferences()
        repository.updateUserProfile(
            displayName = profile.displayName,
            phone = profile.phone,
            upiId = profile.upiId,
            notificationsEnabled = prefs.remindersEnabled,
            quietStartHour = prefs.quietStartHour,
            quietEndHour = prefs.quietEndHour,
            selectedTheme = prefs.theme.name,
            selectedLayout = prefs.layoutPreset.name
        )
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    private fun runMutation(
        successMessage: String,
        feedback: PanguActionFeedback? = null,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.onSuccess {
                if (feedback != null) _soundEvents.tryEmit(feedback)
                emitMessage(successMessage)
            }.onFailure { err ->
                emitMessage(err.message ?: "Operation failed")
            }
        }
    }

    private fun <T> Flow<T>.toUiState(streamName: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreOrRethrow(error, streamName)
                emit(UiState.Error(root.message ?: "Failed to load $streamName"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private fun unwrapFirestoreOrRethrow(error: Throwable, streamName: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error in $streamName", root)
        return root
    }

    private companion object {
        const val TAG = "PanguMainVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
