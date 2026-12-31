package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.deletePanguAccount
import com.example.auth.signOutPangu
import com.example.data.PanguFirestoreProvider
import com.example.data.PanguPreferencesRepository
import com.example.data.PanguRepository
import com.example.ui.components.CreateGroupDialog
import com.example.ui.components.InviteGroupDialog
import com.example.ui.components.JoinGroupDialog
import com.example.ui.components.SecureInviteClaimDialog
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateListOf
import com.example.ui.components.PanguCard
import com.example.ui.components.PanguQuickNavBar
import com.example.ui.screens.ActivityTabScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DeveloperDiagnosticsScreen
import com.example.ui.screens.GroupDetailScreen
import com.example.ui.screens.GroupsTabScreen
import com.example.ui.screens.HomeTabScreen
import com.example.ui.screens.ProfileSection
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.theme.LiquidDockItem
import com.example.ui.theme.LiquidGlassBackdrop
import com.example.ui.theme.LiquidGlassBottomDock
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.LocalPanguTheme
import com.example.ui.theme.PanguTheme
import com.example.ui.viewmodel.PanguMainViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.PanguDeepLink
import com.example.util.PanguIntentHelper
import com.example.update.PlayUpdateUiState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.worker.OverdueReminderWorker
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private data class PanguNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val BOTTOM_TABS = listOf(
    PanguNavTab("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    PanguNavTab("Groups", Icons.Rounded.Groups, Icons.Outlined.Groups),
    PanguNavTab("Activity", Icons.Rounded.History, Icons.Outlined.History),
    PanguNavTab("Profile", Icons.Rounded.Person, Icons.Outlined.Person)
)

@Composable
fun PanguAppRoot(
    playUpdateState: PlayUpdateUiState = PlayUpdateUiState.Idle,
    isGitHubUpdateChannel: Boolean = false,
    pendingGroupId: String? = null,
    pendingInviteToken: String? = null,
    openUpdateScreenTrigger: Boolean = false,
    quickAddTrigger: Boolean = false,
    onUpdateScreenTriggerHandled: () -> Unit = {},
    onQuickAddTriggerHandled: () -> Unit = {},
    onGroupLinkHandled: () -> Unit = {},
    onCheckPlayUpdate: () -> Unit = {},
    onStartPlayUpdate: () -> Unit = {},
    onCompletePlayUpdate: () -> Unit = {},
    onOpenPlayStore: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefsRepo = remember(context) { PanguPreferencesRepository(context) }
    val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.PanguUserPreferences()
    )
    val systemIsDark = androidx.compose.foundation.isSystemInDarkTheme()
    val effectiveTheme = com.example.ui.theme.resolveAdaptiveTheme(
        selectedTheme = prefs.theme,
        themeMode = prefs.themeMode,
        systemIsDark = systemIsDark
    )
    val splashPrefs = remember(context) {
        context.getSharedPreferences("pangu_splash_gate", android.content.Context.MODE_PRIVATE)
    }
    val hasInitialDeepLink = !pendingGroupId.isNullOrBlank() ||
        !pendingInviteToken.isNullOrBlank() ||
        quickAddTrigger ||
        openUpdateScreenTrigger
    val shouldShowForInstallOrUpdate = remember(splashPrefs) {
        splashPrefs.getInt("last_seen_splash_version_code", -1) < com.example.BuildConfig.VERSION_CODE
    }
    var showLaunchSplash by remember { mutableStateOf(!hasInitialDeepLink && shouldShowForInstallOrUpdate) }
    var replaySplashWithDebug by remember { mutableStateOf(false) }

    LaunchedEffect(pendingGroupId, pendingInviteToken, quickAddTrigger, openUpdateScreenTrigger) {
        if (!pendingGroupId.isNullOrBlank() || !pendingInviteToken.isNullOrBlank() || quickAddTrigger || openUpdateScreenTrigger) {
            showLaunchSplash = false
        }
    }

    val firebaseReady = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty() ||
            runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)
    }

    PanguTheme(
        theme = effectiveTheme,
        layoutPreset = prefs.layoutPreset,
        useDynamicColor = prefs.useDynamicColor
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        LiquidGlassBackdrop {
            if (!firebaseReady) {
                FirebaseConfigMissingScreen()
            } else {
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = { signedInUser -> currentUser = signedInUser }
                    )
                } else {
                    val uid = user.uid
                    key(uid) {
                        AuthenticatedPanguShell(
                            currentUserId = uid,
                            userDisplayName = user.displayName ?: "Member",
                            userEmail = com.example.data.resolveUserEmail(
                                primaryEmail = user.email,
                                providerEmails = user.providerData.map { it.email }
                            ),
                            playUpdateState = playUpdateState,
                            isGitHubUpdateChannel = isGitHubUpdateChannel,
                            pendingGroupId = pendingGroupId,
                            pendingInviteToken = pendingInviteToken,
                            openUpdateScreenTrigger = openUpdateScreenTrigger,
                            quickAddTrigger = quickAddTrigger,
                            onUpdateScreenTriggerHandled = onUpdateScreenTriggerHandled,
                            onQuickAddTriggerHandled = onQuickAddTriggerHandled,
                            onGroupLinkHandled = onGroupLinkHandled,
                            onCheckPlayUpdate = onCheckPlayUpdate,
                            onStartPlayUpdate = onStartPlayUpdate,
                            onCompletePlayUpdate = onCompletePlayUpdate,
                            onOpenPlayStore = onOpenPlayStore,
                            onReplayStartupSplash = {
                                replaySplashWithDebug = true
                                showLaunchSplash = true
                            }
                        )
                    }
                }
            }
        }
        if (showLaunchSplash) {
            com.example.ui.screens.StartupSplashScreen(
                onComplete = {
                    if (!replaySplashWithDebug) {
                        splashPrefs.edit()
                            .putInt("last_seen_splash_version_code", com.example.BuildConfig.VERSION_CODE)
                            .apply()
                    }
                    showLaunchSplash = false
                    replaySplashWithDebug = false
                },
                showDebugControls = replaySplashWithDebug
            )
        }
        }
    }
}

@Suppress("DiscouragedApi")
@Composable
private fun FirebaseConfigMissingScreen() {
    val context = LocalContext.current
    val hasGoogleAppId = remember(context) {
        context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0
    }
    val hasWebClientId = remember(context) {
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName) != 0
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = "Firebase configuration missing",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Firebase Config Missing in Build",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "This APK was compiled without app/google-services.json, so Firebase Authentication and Cloud Firestore could not initialize.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "To run Pangu with Google Sign-In and Cloud Sync:\n• Export the APK directly from Google AI Studio, or\n• Add GOOGLE_SERVICES_JSON_BASE64 and DEBUG_KEYSTORE_BASE64 to GitHub Actions Secrets and rebuild.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Diagnostics: pkg=${context.packageName} • google_app_id=$hasGoogleAppId • web_client_id=$hasWebClientId",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPanguShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    playUpdateState: PlayUpdateUiState,
    isGitHubUpdateChannel: Boolean,
    pendingGroupId: String?,
    pendingInviteToken: String?,
    openUpdateScreenTrigger: Boolean,
    quickAddTrigger: Boolean,
    onUpdateScreenTriggerHandled: () -> Unit,
    onQuickAddTriggerHandled: () -> Unit,
    onGroupLinkHandled: () -> Unit,
    onCheckPlayUpdate: () -> Unit,
    onStartPlayUpdate: () -> Unit,
    onCompletePlayUpdate: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onReplayStartupSplash: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: PanguMainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = PanguFirestoreProvider.getInstance(app)
                PanguMainViewModel(
                    repository = PanguRepository(db),
                    preferencesRepository = PanguPreferencesRepository(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val csvImportProgress by viewModel.csvImportProgress.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val allAuditLogsState by viewModel.allAuditLogsState.collectAsStateWithLifecycle()
    val allMessagesState by viewModel.allMessagesState.collectAsStateWithLifecycle()
    val pendingSettlementsState by viewModel.pendingSettlementsState.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val groupDetailState by viewModel.groupDetailState.collectAsStateWithLifecycle()
    val myPremiumRequest by viewModel.myPremiumRequest.collectAsStateWithLifecycle()
    val ownerRequests by viewModel.ownerPremiumRequests.collectAsStateWithLifecycle()
    val ownerUsers by viewModel.ownerAllUsers.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isOwner = remember(userEmail, userProfile?.email) {
        viewModel.isOwnerAccount || com.example.data.model.UserProfile.isOwnerEmail(userEmail)
    }

    var activeTabIndex by remember { mutableIntStateOf(0) }
    val tabHistory = remember { mutableStateListOf<Int>() }
    var activeProfileSection by remember { mutableStateOf(ProfileSection.MENU) }
    val navigateToTab: (Int) -> Unit = { target ->
        if (target != activeTabIndex) {
            tabHistory.add(activeTabIndex)
            if (tabHistory.size > 20) tabHistory.removeAt(0)
            activeTabIndex = target
        }
        if (target == 3) {
            activeProfileSection = ProfileSection.MENU
        }
    }
    val navigateBackFromMain: () -> Unit = {
        when {
            activeTabIndex == 3 && activeProfileSection != ProfileSection.MENU -> {
                activeProfileSection = ProfileSection.MENU
            }
            tabHistory.isNotEmpty() -> {
                activeTabIndex = tabHistory.removeAt(tabHistory.lastIndex)
            }
            activeTabIndex != 0 -> {
                activeTabIndex = 0
            }
        }
    }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showJoinGroupDialog by remember { mutableStateOf(false) }
    var showDiagnosticsScreen by remember { mutableStateOf(false) }
    val navigateHome: () -> Unit = {
        showDiagnosticsScreen = false
        viewModel.closeGroupDetail()
        tabHistory.clear()
        activeProfileSection = ProfileSection.MENU
        activeTabIndex = 0
    }
    var showSecureInviteDialog by remember { mutableStateOf(false) }
    var manualSecureInvite by remember { mutableStateOf<PanguDeepLink.GroupInvite?>(null) }
    var inviteDialogState by remember { mutableStateOf<Triple<String, String, String>?>(null) } // groupId, groupName, inviteLink
    var updateBannerDismissed by remember { mutableStateOf(false) }
    var showSystemUpgradeScreen by remember { mutableStateOf(false) }

    LaunchedEffect(openUpdateScreenTrigger) {
        if (openUpdateScreenTrigger) {
            showSystemUpgradeScreen = true
            onUpdateScreenTriggerHandled()
        }
    }
    LaunchedEffect(quickAddTrigger, groupsState) {
        if (quickAddTrigger) {
            val loadedGroups = (groupsState as? UiState.Success)?.data
            if (loadedGroups != null) {
                if (loadedGroups.isNotEmpty()) {
                    activeTabIndex = 1
                    viewModel.openGroup(loadedGroups.first().id)
                } else {
                    activeTabIndex = 1
                    showCreateGroupDialog = true
                }
                onQuickAddTriggerHandled()
            }
        }
    }
    LaunchedEffect(groupsState, currentUserId) {
        val loadedGroups = (groupsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val netPaise = loadedGroups.sumOf { group ->
            val myMemberId = group.parsedMembers().firstOrNull { it.active && it.uid == currentUserId }?.memberId
                ?: currentUserId
            group.parsedMemberBalances()[myMemberId] ?: 0L
        }
        runCatching {
            com.example.widget.PanguBalanceWidget.updateSnapshot(context, netPaise, loadedGroups.size)
        }
    }

    suspend fun handleInviteClaim(
        requestedGroupId: String,
        requestedToken: String?,
        fromDeepLink: Boolean
    ) {
        if (!requestedToken.isNullOrBlank()) {
            // First attempt the verified-email path without asking for mobile OTP.
            // If no existing member matches, the callable rejects this attempt and
            // the new-member flow collects a name and verified phone.
            val linkedExisting = viewModel.claimSecureGroupInvite(
                groupId = requestedGroupId,
                inviteToken = requestedToken,
                name = "",
                phone = ""
            )
            if (linkedExisting) {
                activeTabIndex = 1
                viewModel.openGroup(requestedGroupId)
                snackbarHostState.showSnackbar("Joined group!")
                manualSecureInvite = null
                if (fromDeepLink) onGroupLinkHandled()
            } else {
                manualSecureInvite = if (fromDeepLink) null else PanguDeepLink.GroupInvite(requestedGroupId, requestedToken)
                showSecureInviteDialog = true
            }
            return
        }
        val claimResult = viewModel.claimInvitedGroup(requestedGroupId)
        claimResult.onSuccess { linked ->
            if (linked) {
                activeTabIndex = 1
                viewModel.openGroup(requestedGroupId)
                snackbarHostState.showSnackbar("Joined group!")
            } else {
                snackbarHostState.showSnackbar(
                    "No unique active member record matches this account's verified email. Ask a group member to check the email saved on your member record."
                )
            }
        }.onFailure { error ->
            snackbarHostState.showSnackbar(
                error.message?.takeIf { it.isNotBlank() }
                    ?: "Unable to join this group. Please check your internet connection and try again."
            )
        }
        if (fromDeepLink) onGroupLinkHandled()
    }

    // Track the initial activity snapshot silently, then surface remote group changes
    // as in-app alerts while Pangu is open. This uses the existing Firestore stream only.
    val seenActivityIds = remember(currentUserId) { mutableSetOf<String>() }
    var activityBaselineReady by remember(currentUserId) { mutableStateOf(false) }
    val seenMessageIds = remember(currentUserId) { mutableSetOf<String>() }
    var messageBaselineReady by remember(currentUserId) { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        OverdueReminderWorker.ensureNotificationChannel(context)
        com.example.notifications.PanguActivityNotifier.ensureChannels(context)
        OverdueReminderWorker.schedulePeriodic(context, preferences.remindersEnabled)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val latestPreferences by androidx.compose.runtime.rememberUpdatedState(preferences)
    val latestGroupsState by androidx.compose.runtime.rememberUpdatedState(groupsState)
    var celebrationTrigger by remember { mutableStateOf<com.example.ui.components.CelebrationTrigger?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.soundEvents.collect { feedback ->
            val prefs = latestPreferences
            val event = feedback.event
            val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val quietNow = prefs.isWithinQuietHours(currentHour)
            val activePack = com.example.ui.theme.PanguThemePack.findMatching(prefs.theme, prefs.layoutPreset)
            val seasonalCfg = com.example.ui.theme.SeasonalAdminConfig.fromJsonString(prefs.seasonalAdminConfigJson)
            val activeCurrency = (latestGroupsState as? UiState.Success)?.data?.firstOrNull()?.currency ?: "INR"
            val seasonalTheme = com.example.ui.theme.GlobalFestivalEngine.resolveForCurrency(
                currencyCode = activeCurrency,
                date = java.util.Date(),
                config = seasonalCfg
            )
            val isChristmasNow = seasonalTheme.overlayEffect == com.example.ui.theme.SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH
            if (prefs.packSoundsEnabled && !quietNow) {
                val profile = com.example.util.PanguSoundProfile.forSelection(
                    prefs.theme,
                    prefs.layoutPreset
                )
                com.example.util.PanguSoundEngine.play(context, profile, event, isChristmasSeason = isChristmasNow)
            }
            if (prefs.packVoiceEnabled && !quietNow) {
                com.example.util.PanguVoiceEngine.speak(
                    context = context,
                    pack = activePack,
                    event = event,
                    language = com.example.util.PanguVoiceLanguage.fromCode(prefs.packVoiceLanguage),
                    style = com.example.util.PanguVoiceStyle.fromCode(prefs.packVoiceStyle),
                    detail = feedback.subtitle,
                    isChristmas = isChristmasNow
                )
            }
            if (prefs.packEffectsEnabled) {
                val badge = feedback.label.ifBlank {
                    when (event) {
                        com.example.util.PanguSoundEvent.EXPENSE_ADDED -> "Transaction Added"
                        com.example.util.PanguSoundEvent.EXPENSE_UPDATED -> "Transaction Updated"
                        com.example.util.PanguSoundEvent.EXPENSE_DELETED -> "Transaction Removed"
                        com.example.util.PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Settlement Confirmed"
                        com.example.util.PanguSoundEvent.MONTH_REVERTED -> "Cycle Reverted"
                        com.example.util.PanguSoundEvent.GROUP_RESET -> "Group Reset"
                        com.example.util.PanguSoundEvent.PACK_APPLIED -> "${activePack?.displayName ?: "Theme"} Active"
                        com.example.util.PanguSoundEvent.TOGGLE_ON -> "Sound On"
                        com.example.util.PanguSoundEvent.TOGGLE_OFF -> "Sound Off"
                    }
                }
                celebrationTrigger = com.example.ui.components.CelebrationTrigger(
                    id = System.nanoTime(),
                    event = event,
                    label = badge,
                    subtitle = feedback.subtitle,
                    theme = prefs.theme,
                    layout = prefs.layoutPreset,
                    isChristmasSeason = isChristmasNow
                )
            }
        }
    }

    LaunchedEffect(allAuditLogsState) {
        val logs = (allAuditLogsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val unseen = logs.filter { (_, log) -> log.id.isNotBlank() && log.id !in seenActivityIds }

        if (!activityBaselineReady) {
            seenActivityIds.addAll(logs.map { it.second.id }.filter { it.isNotBlank() })
            activityBaselineReady = true
            return@LaunchedEffect
        }

        seenActivityIds.addAll(unseen.map { it.second.id })
        val remoteUpdates = unseen.filter { (_, log) -> log.actorId != currentUserId }
        if (remoteUpdates.isNotEmpty()) {
            remoteUpdates.forEach { (group, log) ->
                when (log.actionType) {
                    com.example.data.model.AuditActionType.EXPENSE_CREATED -> {
                        com.example.notifications.PanguActivityNotifier.notifyExpenseAdded(
                            context = context,
                            groupId = group.id,
                            groupName = group.name,
                            actorName = log.actorName,
                            label = log.targetLabel,
                            eventId = log.targetId.ifBlank { log.id }
                        )
                    }
                    com.example.data.model.AuditActionType.EXPENSE_DELETED -> {
                        com.example.notifications.PanguActivityNotifier.notifyExpenseRemoved(
                            context = context,
                            groupId = group.id,
                            groupName = group.name,
                            actorName = log.actorName,
                            label = log.targetLabel,
                            eventId = log.targetId.ifBlank { log.id }
                        )
                    }
                    com.example.data.model.AuditActionType.EXPENSE_CHANGE_REQUESTED -> {
                        com.example.notifications.PanguActivityNotifier.notifyExpenseChangeRequested(
                            context = context,
                            groupId = group.id,
                            groupName = group.name,
                            actorName = log.actorName,
                            label = log.targetLabel,
                            eventId = log.targetId.ifBlank { log.id }
                        )
                    }
                    com.example.data.model.AuditActionType.EXPENSE_CHANGE_APPROVED -> {
                        com.example.notifications.PanguActivityNotifier.notifyExpenseChangeReviewed(
                            context = context,
                            groupId = group.id,
                            groupName = group.name,
                            actorName = log.actorName,
                            label = log.targetLabel,
                            approved = true,
                            eventId = log.targetId.ifBlank { log.id }
                        )
                    }
                    com.example.data.model.AuditActionType.EXPENSE_CHANGE_REJECTED -> {
                        com.example.notifications.PanguActivityNotifier.notifyExpenseChangeReviewed(
                            context = context,
                            groupId = group.id,
                            groupName = group.name,
                            actorName = log.actorName,
                            label = log.targetLabel,
                            approved = false,
                            eventId = log.targetId.ifBlank { log.id }
                        )
                    }
                }
            }
            val (group, latest) = remoteUpdates.first()
            val message = if (remoteUpdates.size == 1) {
                "${latest.actorName} updated ${group.name}: ${latest.targetLabel}"
            } else {
                "${remoteUpdates.size} new group updates. Latest: ${latest.actorName} • ${group.name}"
            }
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    LaunchedEffect(allMessagesState) {
        val messages = (allMessagesState as? UiState.Success)?.data ?: return@LaunchedEffect
        val unseen = messages.filter { (_, msg) -> msg.id.isNotBlank() && msg.id !in seenMessageIds }

        if (!messageBaselineReady) {
            seenMessageIds.addAll(messages.map { it.second.id }.filter { it.isNotBlank() })
            messageBaselineReady = true
            return@LaunchedEffect
        }

        seenMessageIds.addAll(unseen.map { it.second.id })
        val remoteMessages = unseen.filter { (_, msg) -> msg.senderId != currentUserId }
        if (remoteMessages.isNotEmpty()) {
            remoteMessages.forEach { (group, msg) ->
                com.example.notifications.PanguActivityNotifier.notifyChatMessage(
                    context = context,
                    groupId = group.id,
                    groupName = group.name,
                    senderName = msg.senderName,
                    body = msg.body,
                    messageId = msg.id
                )
            }
            val (group, latest) = remoteMessages.first()
            val preview = latest.body.trim().take(72)
            snackbarHostState.showSnackbar(
                "${latest.senderName} (${group.name}): $preview",
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(pendingGroupId, pendingInviteToken, currentUserId) {
        // Keep the deep link pending until the invitee has signed in.
        if (currentUserId.isNullOrBlank()) return@LaunchedEffect
        val requestedGroupId = pendingGroupId ?: return@LaunchedEffect
        handleInviteClaim(
            requestedGroupId = requestedGroupId,
            requestedToken = pendingInviteToken,
            fromDeepLink = true
        )
    }

    LaunchedEffect(playUpdateState) {
        if (playUpdateState is PlayUpdateUiState.DownloadedReadyToInstall) {
            val result = snackbarHostState.showSnackbar(
                message = if (isGitHubUpdateChannel) {
                    "Pangu update downloaded and ready to install"
                } else {
                    "Pangu update downloaded from Google Play"
                },
                actionLabel = if (isGitHubUpdateChannel) "Install" else "Restart",
                duration = SnackbarDuration.Indefinite
            )
            if (result == SnackbarResult.ActionPerformed) {
                onCompletePlayUpdate()
            }
        }
    }

    val activeTheme = LocalPanguTheme.current
    val activeLayout = LocalPanguLayout.current
    val isGlassMode = activeLayout.isGlassStyle || activeTheme.isGlassTheme
    val scaffoldContainer = if (isGlassMode) Color.Transparent else MaterialTheme.colorScheme.background

    if (showDiagnosticsScreen) {
        Scaffold(
            containerColor = scaffoldContainer,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { _ ->
            DeveloperDiagnosticsScreen(
                onBack = { showDiagnosticsScreen = false },
                onHome = { navigateHome() },
                onMessage = { viewModel.emitMessage(it) }
            )
        }
    } else if (selectedGroupId != null) {
        val currentGroupId = selectedGroupId!!
        val groupThemeOverride = preferences.groupThemeOverrides[currentGroupId]
            ?.let { com.example.ui.theme.PanguColorTheme.fromNameOrDefault(it) }
        val groupLayoutOverride = preferences.groupLayoutOverrides[currentGroupId]
            ?.let { com.example.ui.theme.PanguLayoutPreset.fromNameOrDefault(it) }
        val effectiveGroupTheme = groupThemeOverride ?: com.example.ui.theme.resolveAdaptiveTheme(
            selectedTheme = preferences.theme,
            themeMode = preferences.themeMode,
            systemIsDark = androidx.compose.foundation.isSystemInDarkTheme()
        )
        val effectiveGroupLayout = groupLayoutOverride ?: preferences.layoutPreset
        val groupIsGlass = effectiveGroupLayout.isGlassStyle || effectiveGroupTheme.isGlassTheme

        PanguTheme(
            theme = effectiveGroupTheme,
            layoutPreset = effectiveGroupLayout,
            useDynamicColor = groupThemeOverride == null && preferences.useDynamicColor
        ) {
            LiquidGlassBackdrop {
                Scaffold(
                    containerColor = if (groupIsGlass) Color.Transparent else MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { _ ->
                    when (val detailUi = groupDetailState) {
                        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(detailUi.message)
                        }
                        is UiState.Success -> {
                            val detail = detailUi.data
                            if (detail == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                GroupDetailScreen(
                                    detail = detail,
                                    currentUserId = currentUserId,
                                    isAppOwnerAccount = isOwner,
                                    onBack = { viewModel.closeGroupDetail() },
                                    onHome = { navigateHome() },
                                    onSelectCycle = { viewModel.selectCycle(it) },
                                    onTriggerAutoRollover = { viewModel.triggerAutoRolloverIfNeeded(it) },
                                    onManualCloseMonth = { viewModel.closeMonthManually(it) },
                                    onCreateExpense = { title, cat, paise, paidBy, splitType, splits, notes, expenseDateMillis ->
                                        viewModel.createExpense(detail.group.id, title, cat, paise, paidBy, splitType, splits, notes, expenseDateMillis)
                                    },
                                    onCorrectExpense = { expId, title, cat, paise, paidBy, splitType, splits, notes, reason ->
                                        viewModel.correctExpense(detail.group.id, expId, title, cat, paise, paidBy, splitType, splits, notes, reason)
                                    },
                                    onDeleteExpense = { expId, reason ->
                                        viewModel.deleteExpense(detail.group.id, expId, reason)
                                    },
                                    onApproveExpenseChangeRequest = { reqId, note ->
                                        viewModel.approveExpenseChangeRequest(detail.group.id, reqId, note)
                                    },
                                    onRejectExpenseChangeRequest = { reqId, note ->
                                        viewModel.rejectExpenseChangeRequest(detail.group.id, reqId, note)
                                    },
                                    onCancelExpenseChangeRequest = { reqId ->
                                        viewModel.cancelExpenseChangeRequest(detail.group.id, reqId)
                                    },
                                    onInitiateSettlement = { fromId, toId, expected, actual, method, upiId, txnId, note ->
                                        viewModel.initiatePendingSettlement(
                                            groupId = detail.group.id,
                                            fromMemberId = fromId,
                                            toMemberId = toId,
                                            expectedAmountPaise = expected,
                                            actualPaidPaise = actual,
                                            paymentMethod = method,
                                            upiId = upiId,
                                            upiTxnId = txnId,
                                            note = note
                                        )
                                    },
                                    onConfirmSettlement = { stlId ->
                                        viewModel.confirmSettlement(detail.group.id, stlId)
                                    },
                                    onCorrectSettlement = { stlId, newPaid, reason ->
                                        viewModel.correctSettlement(detail.group.id, stlId, newPaid, reason)
                                    },
                                    onCancelSettlement = { stlId, reason ->
                                        viewModel.cancelPendingSettlement(detail.group.id, stlId, reason)
                                    },
                                    onAddMember = { name, phone, email, upi ->
                                        viewModel.addMember(detail.group.id, name, phone, email, upi)
                                    },
                                    onUpdateMember = { memberId, name, phone, email, upi ->
                                        viewModel.updateMember(detail.group.id, memberId, name, phone, email, upi)
                                    },
                                    onRemoveMember = { memberId, reason ->
                                        viewModel.removeMember(detail.group.id, memberId, reason)
                                    },
                                    onRestoreMember = { memberId ->
                                        viewModel.restoreMember(detail.group.id, memberId)
                                    },
                                    onDeleteGroup = {
                                        viewModel.archiveGroup(detail.group.id) { viewModel.closeGroupDetail() }
                                    },
                                    onSendMessage = { body ->
                                        viewModel.sendChatMessage(detail.group.id, body)
                                    },
                                    onSendSettlementReminder = {
                                        viewModel.sendSettlementReminder(detail.group.id)
                                    },
                                    onCreateInvite = {
                                        viewModel.createSecureGroupInvite(detail.group.id) { inviteLink ->
                                            inviteDialogState = Triple(detail.group.id, detail.group.name, inviteLink)
                                        }
                                    },
                                    onSyncGroup = { viewModel.syncCurrentGroup(detail.group.id) },
                                    isRefreshing = isRefreshing,
                                    onRefreshGroup = { viewModel.refreshCurrentGroup(detail.group.id) },
                                    onReconcileOrphanedLateExpense = { expenseId, title ->
                                        viewModel.reconcileOrphanedLateExpense(detail.group.id, expenseId, title)
                                    },
                                    groupThemeOverride = groupThemeOverride,
                                    groupLayoutOverride = groupLayoutOverride,
                                    onUpdateGroupStyle = { theme, layoutPreset ->
                                        viewModel.updateGroupStyleOverride(detail.group.id, theme, layoutPreset)
                                    },
                                    onUpdateGroupCurrency = { currencyCode ->
                                        viewModel.updateGroupCurrency(detail.group.id, currencyCode)
                                    },
                                    onUpdateGroupPhoto = { dataUrl ->
                                        viewModel.updateGroupPhoto(detail.group.id, dataUrl)
                                    },
                                    currentUserPhotoDataUrl = userProfile?.photoDataUrl,
                                    onSyncMemberPhoto = { gId, photo ->
                                        viewModel.syncMemberPhotoInGroup(gId, photo)
                                    },
                                    seasonalConfig = remember(preferences.seasonalAdminConfigJson) {
                                        com.example.ui.theme.SeasonalAdminConfig.fromJsonString(preferences.seasonalAdminConfigJson)
                                    },
                                    onRequestRevertCloseMonth = { targetCycleId, reason, directOwnerRevert ->
                                        viewModel.requestRevertCloseMonth(detail.group.id, targetCycleId, reason, directOwnerRevert)
                                    },
                                    onApproveRevertCloseMonth = {
                                        viewModel.approveRevertCloseMonth(detail.group.id)
                                    },
                                    onCancelOrRejectRevertCloseMonth = { isReject ->
                                        viewModel.cancelOrRejectRevertCloseMonth(detail.group.id, isReject)
                                    },
                                    onReconcileBalances = { silent ->
                                        viewModel.reconcileGroupBalances(
                                            groupId = detail.group.id,
                                            activeCycleId = detail.group.activeCycleId,
                                            silent = silent
                                        )
                                    },
                                    onReconcileCarryForwardAndBalances = {
                                        viewModel.reconcileCarryForwardAndBalances(detail.group.id)
                                    },
                                    onOwnerArchiveAndStartFresh = { reason ->
                                        viewModel.ownerArchiveAndCreateFreshGroup(detail.group.id, reason)
                                    },
                                    onOwnerResetGroupFresh = { reason ->
                                        viewModel.ownerResetGroupFresh(detail.group.id, reason)
                                    },
                                    csvImportProgress = csvImportProgress,
                                    onImportCsvIntoGroup = { csvText ->
                                        viewModel.importCsvIntoGroup(detail.group, csvText)
                                    },
                                    onImportCsvAsNewGroup = { csvText ->
                                        viewModel.importCsvTemplate(csvText, detail.group.name)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        val dockItems = remember {
            BOTTOM_TABS.map { tab ->
                LiquidDockItem(
                    label = tab.label,
                    selectedIcon = tab.selectedIcon,
                    unselectedIcon = tab.unselectedIcon,
                    testTag = "bottom_tab_${tab.label.lowercase()}"
                )
            }
        }
        BackHandler(
            enabled = activeTabIndex != 0 && !(activeTabIndex == 3 && activeProfileSection != ProfileSection.MENU)
        ) {
            navigateBackFromMain()
        }
        Scaffold(
            containerColor = scaffoldContainer,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (isGlassMode) {
                    LiquidGlassBottomDock(
                        items = dockItems,
                        selectedIndex = activeTabIndex,
                        onSelect = navigateToTab
                    )
                } else {
                    NavigationBar {
                        BOTTOM_TABS.forEachIndexed { idx, tab ->
                            val selected = activeTabIndex == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(idx) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("bottom_tab_${tab.label.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                com.example.ui.components.PanguUpdateBanner(
                    state = playUpdateState,
                    isGitHubChannel = isGitHubUpdateChannel,
                    dismissed = updateBannerDismissed,
                    onDismiss = { updateBannerDismissed = true },
                    onStartUpdate = { showSystemUpgradeScreen = true },
                    onCompleteUpdate = onCompletePlayUpdate,
                    onOpenUpgradeScreen = { showSystemUpgradeScreen = true }
                )
                val showMainQuickNav = activeTabIndex != 0 || activeProfileSection != ProfileSection.MENU
                if (showMainQuickNav) {
                    val quickBreadcrumb = when (activeTabIndex) {
                        1 -> "Groups"
                        2 -> "Audit Activity"
                        3 -> if (activeProfileSection != ProfileSection.MENU) {
                            "Profile › ${activeProfileSection.title}"
                        } else {
                            "Profile"
                        }
                        else -> ""
                    }
                    PanguQuickNavBar(
                        breadcrumb = quickBreadcrumb,
                        onBack = navigateBackFromMain,
                        onHome = navigateHome,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { viewModel.refreshAllData() },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("main_pull_to_refresh")
                ) {
                val resolvedDisplayName = userProfile?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
                val openProfileTab = { navigateToTab(3) }
                AnimatedContent(
                    targetState = activeTabIndex,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { w ->
                            if (forward) w / 10 else -w / 10
                        }) togetherWith (fadeOut(tween(170)) + slideOutHorizontally(tween(200)) { w ->
                            if (forward) -w / 12 else w / 12
                        })
                    },
                    label = "main_tab_transition"
                ) { tabIndex ->
                    when (tabIndex) {
                    0 -> {
                        val seasonalConfig = remember(preferences.seasonalAdminConfigJson) {
                            com.example.ui.theme.SeasonalAdminConfig.fromJsonString(preferences.seasonalAdminConfigJson)
                        }
                        val primaryCurrency = (groupsState as? UiState.Success)?.data?.firstOrNull()?.currency ?: "INR"
                        val activeSeasonalTheme = remember(seasonalConfig, primaryCurrency) {
                            com.example.ui.theme.GlobalFestivalEngine.resolveForCurrency(
                                currencyCode = primaryCurrency,
                                date = java.util.Date(),
                                config = seasonalConfig
                            )
                        }
                        val expiryFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }
                        LaunchedEffect(userProfile?.planExpiresAt, userProfile?.planTier, userProfile?.isFounder) {
                            com.example.util.PremiumExpiryNotifier.checkAndNotify(context, userProfile)
                        }
                        HomeTabScreen(
                            currentUserId = currentUserId,
                            userDisplayName = resolvedDisplayName,
                            groupsState = groupsState,
                            pendingSettlementsState = pendingSettlementsState,
                            onOpenGroup = { viewModel.openGroup(it) },
                            onCreateGroupClick = { showCreateGroupDialog = true },
                            onJoinGroupClick = { showJoinGroupDialog = true },
                            onConfirmPendingSettlement = { gId, sId ->
                                viewModel.confirmSettlement(gId, sId)
                            },
                            onOpenProfile = openProfileTab,
                            userPhotoDataUrl = userProfile?.photoDataUrl,
                            userEmail = userEmail,
                            seasonalTheme = activeSeasonalTheme,
                            planDaysLeft = userProfile?.daysUntilPlanExpiry(),
                            planExpiryLabel = userProfile?.planExpiresAt?.toDate()?.let { expiryFmt.format(it) }
                        )
                    }
                    1 -> GroupsTabScreen(
                        currentUserId = currentUserId,
                        groupsState = groupsState,
                        onOpenGroup = { viewModel.openGroup(it) },
                        onCreateGroupClick = { showCreateGroupDialog = true },
                        onJoinGroupClick = { showJoinGroupDialog = true },
                        userDisplayName = resolvedDisplayName,
                        userPhotoDataUrl = userProfile?.photoDataUrl,
                        userEmail = userEmail,
                        onOpenProfile = openProfileTab
                    )
                    2 -> ActivityTabScreen(
                        auditLogsState = allAuditLogsState,
                        userDisplayName = resolvedDisplayName,
                        userPhotoDataUrl = userProfile?.photoDataUrl,
                        userEmail = userEmail,
                        onOpenProfile = openProfileTab
                    )
                    3 -> ProfileTabScreen(
                        userProfile = userProfile,
                        fallbackName = userDisplayName,
                        fallbackEmail = userEmail,
                        preferences = preferences,
                        onSaveProfile = { name, phone, upi ->
                            viewModel.saveUserProfile(name, phone, upi)
                        },
                        onSelectTheme = { viewModel.updateTheme(it) },
                        onSelectLayout = { viewModel.updateLayoutPreset(it) },
                        onApplyThemePack = { pack ->
                            viewModel.applyThemePack(pack.theme, pack.layout, pack.displayName)
                        },
                        onTogglePackSounds = { enabled ->
                            // Always play audible ON/OFF confirmation cue (OFF plays right before muting).
                            com.example.util.PanguSoundEngine.playToggle(context, enabled)
                            if (latestPreferences.packVoiceEnabled) {
                                com.example.util.PanguVoiceEngine.speakToggleCue(
                                    context = context,
                                    featureLabel = "Sound",
                                    enabled = enabled,
                                    language = com.example.util.PanguVoiceLanguage.fromCode(latestPreferences.packVoiceLanguage),
                                    style = com.example.util.PanguVoiceStyle.fromCode(latestPreferences.packVoiceStyle)
                                )
                            }
                            viewModel.updatePackSoundsEnabled(enabled)
                        },
                        onTogglePackVoice = { enabled ->
                            if (latestPreferences.packSoundsEnabled) {
                                com.example.util.PanguSoundEngine.playToggle(context, enabled)
                            }
                            com.example.util.PanguVoiceEngine.speakToggleCue(
                                context = context,
                                featureLabel = "Voice",
                                enabled = enabled,
                                language = com.example.util.PanguVoiceLanguage.fromCode(latestPreferences.packVoiceLanguage),
                                style = com.example.util.PanguVoiceStyle.fromCode(latestPreferences.packVoiceStyle)
                            )
                            viewModel.updatePackVoiceEnabled(enabled)
                        },
                        onTogglePackEffects = { enabled ->
                            com.example.util.PanguSoundEngine.playToggle(context, enabled)
                            if (latestPreferences.packVoiceEnabled) {
                                com.example.util.PanguVoiceEngine.speakToggleCue(
                                    context = context,
                                    featureLabel = "Effects",
                                    enabled = enabled,
                                    language = com.example.util.PanguVoiceLanguage.fromCode(latestPreferences.packVoiceLanguage),
                                    style = com.example.util.PanguVoiceStyle.fromCode(latestPreferences.packVoiceStyle)
                                )
                            }
                            viewModel.updatePackEffectsEnabled(enabled)
                        },
                        onSelectVoiceLanguage = { code ->
                            viewModel.updatePackVoiceLanguage(code)
                        },
                        onSelectVoiceStyle = { code ->
                            viewModel.updatePackVoiceStyle(code)
                        },
                        onPreviewPack = { pack ->
                            val seasonalCfg = com.example.ui.theme.SeasonalAdminConfig.fromJsonString(latestPreferences.seasonalAdminConfigJson)
                            val primaryCurr = (latestGroupsState as? UiState.Success)?.data?.firstOrNull()?.currency ?: "INR"
                            val isChristmasNow = com.example.ui.theme.GlobalFestivalEngine.resolveForCurrency(
                                currencyCode = primaryCurr,
                                date = java.util.Date(),
                                config = seasonalCfg
                            ).overlayEffect == com.example.ui.theme.SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH
                            com.example.util.PanguSoundEngine.play(
                                context = context,
                                profile = pack.soundProfile,
                                event = com.example.util.PanguSoundEvent.EXPENSE_ADDED,
                                isChristmasSeason = isChristmasNow
                            )
                            if (latestPreferences.packVoiceEnabled) {
                                com.example.util.PanguVoiceEngine.speak(
                                    context = context,
                                    pack = pack,
                                    event = com.example.util.PanguSoundEvent.EXPENSE_ADDED,
                                    language = com.example.util.PanguVoiceLanguage.fromCode(latestPreferences.packVoiceLanguage),
                                    style = com.example.util.PanguVoiceStyle.fromCode(latestPreferences.packVoiceStyle),
                                    isChristmas = isChristmasNow,
                                    respectRingerMode = false
                                )
                            }
                            celebrationTrigger = com.example.ui.components.CelebrationTrigger(
                                id = System.nanoTime(),
                                event = com.example.util.PanguSoundEvent.EXPENSE_ADDED,
                                label = if (pack.layout == com.example.ui.theme.PanguLayoutPreset.COMIC_PANEL) "BOOM! ADDED!" else "${pack.displayName} FX",
                                subtitle = "Theme pack voice & animation preview",
                                theme = pack.theme,
                                layout = pack.layout,
                                isChristmasSeason = isChristmasNow
                            )
                        },
                        onUpdateReminders = { enabled, quiet, start, end ->
                            viewModel.updateReminderSettings(enabled, quiet, start, end)
                        },
                        onRunReminderTestNow = {
                            OverdueReminderWorker.triggerImmediateCheck(context)
                            viewModel.emitMessage("Overdue balance check queued via WorkManager")
                        },
                        onOpenDiagnostics = {
                            showDiagnosticsScreen = true
                        },
                        onReplayStartupSplash = onReplayStartupSplash,
                        playUpdateState = playUpdateState,
                        isGitHubUpdateChannel = isGitHubUpdateChannel,
                        onCheckPlayUpdate = onCheckPlayUpdate,
                        onStartPlayUpdate = onStartPlayUpdate,
                        onCompletePlayUpdate = onCompletePlayUpdate,
                        onOpenPlayStore = onOpenPlayStore,
                        csvImportProgress = csvImportProgress,
                        onImportCsv = { csvText, fallback -> viewModel.importCsvTemplate(csvText, fallback) },
                        myPremiumRequest = myPremiumRequest,
                        isOwner = isOwner,
                        ownerRequests = ownerRequests,
                        ownerUsers = ownerUsers,
                        isBusy = isBusy,
                        onUpdateUserPhoto = { viewModel.updateUserPhoto(it) },
                        onRequestPremium = { viewModel.submitPremiumRequest(it) },
                        onReviewPremiumRequest = { uid, status, days, founder, note, startsMs, expiresMs ->
                            viewModel.reviewPremiumRequest(uid, status, days, founder, note, startsMs, expiresMs)
                        },
                        onUpdateUserPlanByOwner = { uid, tier, founder, days, startsMs, expiresMs ->
                            viewModel.updateUserPlanByOwner(uid, tier, founder, days, startsMs, expiresMs)
                        },
                        seasonalConfig = remember(preferences.seasonalAdminConfigJson) {
                            com.example.ui.theme.SeasonalAdminConfig.fromJsonString(preferences.seasonalAdminConfigJson)
                        },
                        onUpdateSeasonalConfig = { cfg ->
                            viewModel.updateSeasonalAdminConfig(cfg.toJsonString())
                        },
                        onSelectThemeMode = { viewModel.updateThemeMode(it) },
                        onToggleDynamicColor = { viewModel.updateUseDynamicColor(it) },
                        onResetDefaultTheme = { viewModel.resetToDefaultTheme() },
                        onOpenSystemUpgrade = { showSystemUpgradeScreen = true },
                        onSubmitAnonymousFeedback = { cat, msg, rating, onDone ->
                            viewModel.submitAnonymousFeedback(cat, msg, rating, onDone)
                        },
                        onSignOut = {
                            signOutPangu(context, credentialManager, scope)
                        },
                        onDeleteAccount = { onResult ->
                            deletePanguAccount(context, credentialManager, scope, onResult)
                        },
                        activeSectionOverride = activeProfileSection,
                        onActiveSectionChange = { activeProfileSection = it },
                        showSubPageBackButton = false
                    )
                    }
                }
                }
            }
        }
    }

    if (showSecureInviteDialog) {
        val activeManual = manualSecureInvite
        val inviteGroupId = activeManual?.groupId ?: pendingGroupId
        val inviteToken = activeManual?.inviteToken ?: pendingInviteToken
        val fromDeepLink = activeManual == null
        if (!inviteGroupId.isNullOrBlank() && !inviteToken.isNullOrBlank()) {
            SecureInviteClaimDialog(
                onDismiss = {
                    showSecureInviteDialog = false
                    manualSecureInvite = null
                    if (fromDeepLink) onGroupLinkHandled()
                },
                onVerified = { name, phone ->
                    scope.launch {
                        val claimed = viewModel.claimSecureGroupInvite(
                            groupId = inviteGroupId,
                            inviteToken = inviteToken,
                            name = name,
                            phone = phone
                        )
                        if (claimed) {
                            activeTabIndex = 1
                            viewModel.openGroup(inviteGroupId)
                            snackbarHostState.showSnackbar("Joined group!")
                        } else {
                            snackbarHostState.showSnackbar(
                                "This invitation could not be accepted. Check that your email is verified and the invitation is still valid."
                            )
                        }
                        showSecureInviteDialog = false
                        manualSecureInvite = null
                        if (fromDeepLink) onGroupLinkHandled()
                    }
                }
            )
        }
    }
    if (showJoinGroupDialog) {
        JoinGroupDialog(
            onDismiss = { showJoinGroupDialog = false },
            onJoin = { invite ->
                showJoinGroupDialog = false
                scope.launch {
                    handleInviteClaim(
                        requestedGroupId = invite.groupId,
                        requestedToken = invite.inviteToken,
                        fromDeepLink = false
                    )
                }
            }
        )
    }
    inviteDialogState?.let { (invGroupId, invGroupName, invLink) ->
        InviteGroupDialog(
            groupName = invGroupName,
            groupId = invGroupId,
            inviteLink = invLink,
            onDismiss = { inviteDialogState = null },
            onShare = {
                val launched = PanguIntentHelper.launchGroupInviteLink(
                    context = context,
                    groupName = invGroupName,
                    inviteLink = invLink
                )
                if (!launched) viewModel.emitMessage("No sharing app available — use Copy Link or Copy ID instead.")
            },
            onShareWhatsApp = {
                val launched = PanguIntentHelper.launchGroupInviteWhatsApp(
                    context = context,
                    groupName = invGroupName,
                    inviteLink = invLink
                )
                if (!launched) viewModel.emitMessage("WhatsApp unavailable — use Copy Link or Copy ID instead.")
            },
            onCopied = { msg -> viewModel.emitMessage(msg) }
        )
    }
    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, desc, members, cycleId, currency ->
                showCreateGroupDialog = false
                viewModel.createGroup(name, desc, members, cycleId, currency) { createdId ->
                    viewModel.openGroup(createdId)
                }
            }
        )
    }
    if (showSystemUpgradeScreen) {
        com.example.ui.components.SystemUpgradeScreen(
            state = playUpdateState,
            isGitHubChannel = isGitHubUpdateChannel,
            onDismiss = { showSystemUpgradeScreen = false },
            onStartUpdate = onStartPlayUpdate,
            onCompleteUpdate = onCompletePlayUpdate,
            onOpenBrowser = onOpenPlayStore,
            onCheckAgain = onCheckPlayUpdate
        )
    }
    com.example.ui.components.PackCelebrationOverlay(
        trigger = celebrationTrigger,
        onFinished = { finishedId ->
            if (celebrationTrigger?.id == finishedId) {
                celebrationTrigger = null
            }
        }
    )
}
