package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.NotificationsActive
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ViewQuilt
import com.example.util.PanguIntentHelper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.PanguUserPreferences
import com.example.data.model.ActivityAuditLog
import com.example.update.PlayUpdateUiState
import com.example.data.model.AuditActionType
import com.example.data.model.PanguGroup
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.ui.components.AuditLogDiffCard
import com.example.ui.components.PanguCard
import com.example.ui.components.PanguPlanCard
import com.example.ui.components.ThemePacksCard
import com.example.ui.components.UserAvatar
import com.example.util.ImageCompressor
import com.example.ui.theme.LocalPanguLayout
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import com.example.ui.theme.PanguThemePack
import com.example.ui.theme.panguPressScale
import com.example.ui.viewmodel.UiState
import com.example.worker.OverdueReminderWorker

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityTabScreen(
    auditLogsState: UiState<List<Pair<PanguGroup, ActivityAuditLog>>>,
    userDisplayName: String = "Member",
    userPhotoDataUrl: String? = null,
    userEmail: String = "",
    onOpenProfile: () -> Unit = {}
) {
    val layout = LocalPanguLayout.current
    var activeFilter by remember { mutableStateOf("ALL") }

    val allLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
    val filteredLogs = remember(allLogs, activeFilter) {
        when (activeFilter) {
            "CORRECTIONS" -> allLogs.filter {
                it.second.actionType in setOf(
                    AuditActionType.EXPENSE_CORRECTED,
                    AuditActionType.EXPENSE_DELETED,
                    AuditActionType.SETTLEMENT_UPDATED
                )
            }
            "SETTLEMENTS" -> allLogs.filter {
                it.second.actionType in setOf(
                    AuditActionType.SETTLEMENT_INITIATED,
                    AuditActionType.SETTLEMENT_CONFIRMED,
                    AuditActionType.SETTLEMENT_UPDATED
                )
            }
            "ROLLOVERS" -> allLogs.filter {
                it.second.actionType in setOf(
                    AuditActionType.MONTHLY_ROLLOVER,
                    AuditActionType.MONTHLY_ROLLOVER_REVERTED
                )
            }
            else -> allLogs
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(layout.itemSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audit Activity",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Immutable ledger trail — tap any card for Before → After diff",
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
                    modifier = Modifier.testTag("activity_profile_corner_button")
                )
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "All (${allLogs.size})",
                    "CORRECTIONS" to "Corrections",
                    "SETTLEMENTS" to "Settlements",
                    "ROLLOVERS" to "Rollovers"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = activeFilter == key,
                        onClick = { activeFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        when (auditLogsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                PanguCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                    Text(auditLogsState.message, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            is UiState.Success -> {
                if (filteredLogs.isEmpty()) {
                    item {
                        PanguCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HistoryEdu,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "No audit events yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Every expense creation, member correction, UPI settlement, and monthly rollover writes an immutable diff here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredLogs, key = { (g, l) -> "${g.id}_${l.id}" }) { (group, log) ->
                        AuditLogDiffCard(log = log, groupName = group.name)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileTabScreen(
    userProfile: UserProfile?,
    fallbackName: String,
    fallbackEmail: String,
    preferences: PanguUserPreferences,
    onSaveProfile: (displayName: String, phone: String, upiId: String) -> Unit,
    onSelectTheme: (PanguColorTheme) -> Unit,
    onSelectLayout: (PanguLayoutPreset) -> Unit,
    onApplyThemePack: (PanguThemePack) -> Unit = { pack ->
        onSelectTheme(pack.theme)
        onSelectLayout(pack.layout)
    },
    onTogglePackSounds: (Boolean) -> Unit = {},
    onTogglePackVoice: (Boolean) -> Unit = {},
    onTogglePackEffects: (Boolean) -> Unit = {},
    onSelectVoiceLanguage: (String) -> Unit = {},
    onSelectVoiceStyle: (String) -> Unit = {},
    onPreviewPack: (PanguThemePack) -> Unit = {},
    onUpdateReminders: (enabled: Boolean, quietEnabled: Boolean, quietStart: Int, quietEnd: Int) -> Unit,
    onRunReminderTestNow: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    playUpdateState: PlayUpdateUiState = PlayUpdateUiState.Idle,
    isGitHubUpdateChannel: Boolean = false,
    onCheckPlayUpdate: () -> Unit = {},
    onStartPlayUpdate: () -> Unit = {},
    onCompletePlayUpdate: () -> Unit = {},
    onOpenPlayStore: () -> Unit = {},
    csvImportProgress: Pair<Int, Int>? = null,
    onImportCsv: (csvText: String, fallbackName: String) -> Unit = { _, _ -> },
    myPremiumRequest: PremiumRequest? = null,
    isOwner: Boolean = false,
    ownerRequests: List<PremiumRequest> = emptyList(),
    ownerUsers: List<UserProfile> = emptyList(),
    isBusy: Boolean = false,
    onUpdateUserPhoto: (String) -> Unit = {},
    onRequestPremium: (String) -> Unit = {},
    onReviewPremiumRequest: (
        targetUserId: String,
        status: String,
        approveDays: Int?,
        isFounder: Boolean,
        adminNote: String,
        startsAtMs: Long?,
        expiresAtMs: Long?
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateUserPlanByOwner: (
        targetUserId: String,
        tier: String,
        isFounder: Boolean,
        days: Int?,
        startsAtMs: Long?,
        expiresAtMs: Long?
    ) -> Unit = { _, _, _, _, _, _ -> },
    seasonalConfig: com.example.ui.theme.SeasonalAdminConfig = com.example.ui.theme.SeasonalAdminConfig(),
    onUpdateSeasonalConfig: (com.example.ui.theme.SeasonalAdminConfig) -> Unit = {},
    onSelectThemeMode: (com.example.ui.theme.PanguThemeMode) -> Unit = {},
    onToggleDynamicColor: (Boolean) -> Unit = {},
    onResetDefaultTheme: () -> Unit = {},
    onReplayStartupSplash: () -> Unit = {},
    onOpenSystemUpgrade: () -> Unit = {},
    onSubmitAnonymousFeedback: (
        category: String,
        message: String,
        rating: Int?,
        onDone: (Result<Unit>) -> Unit
    ) -> Unit = { _, _, _, onDone -> onDone(Result.success(Unit)) },
    onSignOut: () -> Unit,
    onDeleteAccount: (onResult: (Result<Unit>) -> Unit) -> Unit = { it(Result.failure(IllegalStateException("Unavailable"))) }
) {
    val context = LocalContext.current
    val layout = LocalPanguLayout.current
    val scope = rememberCoroutineScope()
    val processPickedPhotoUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch {
                val res = ImageCompressor.compressUriToDataUrl(context, uri)
                res.onSuccess { dataUrl ->
                    onUpdateUserPhoto(dataUrl)
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Could not load photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = processPickedPhotoUri
    )
    val getContentPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = processPickedPhotoUri
    )
    val launchProfilePhotoPicker: () -> Unit = {
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            runCatching { getContentPhotoLauncher.launch("image/*") }
                .onFailure {
                    Toast.makeText(context, "Unable to open photo picker on this device.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    var nameInput by remember(userProfile?.displayName, fallbackName) {
        mutableStateOf(userProfile?.displayName?.ifBlank { fallbackName } ?: fallbackName)
    }
    var phoneInput by remember(userProfile?.phone) { mutableStateOf(userProfile?.phone.orEmpty()) }
    var upiInput by remember(userProfile?.upiId) { mutableStateOf(userProfile?.upiId.orEmpty()) }

    var remindersEnabled by remember(preferences.remindersEnabled) { mutableStateOf(preferences.remindersEnabled) }
    var quietEnabled by remember(preferences.quietHoursEnabled) { mutableStateOf(preferences.quietHoursEnabled) }
    var quietStart by remember(preferences.quietStartHour) { mutableIntStateOf(preferences.quietStartHour) }
    var quietEnd by remember(preferences.quietEndHour) { mutableIntStateOf(preferences.quietEndHour) }
    var feedbackCategory by remember { mutableStateOf("Good") }
    var feedbackRating by remember { mutableIntStateOf(5) }
    var feedbackText by remember { mutableStateOf("") }
    var feedbackSubmitting by remember { mutableStateOf(false) }
    var showFeedbackThanksDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            OverdueReminderWorker.schedulePeriodic(context, true)
        }
    }

    var activeSection by remember { mutableStateOf(ProfileSection.MENU) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = activeSection != ProfileSection.MENU) {
        activeSection = ProfileSection.MENU
    }

    val planLabel = when {
        isOwner -> "OWNER · FULL ACCESS"
        userProfile?.isFounder == true -> "FOUNDER"
        userProfile?.hasPremiumAccess(billingEnforced = true) == true -> "PRO ACTIVE"
        myPremiumRequest?.status == "PENDING" -> "PENDING PRO"
        !UserProfile.BILLING_ENFORCED -> "EARLY ACCESS"
        else -> "FREE PLAN"
    }
    val pendingRequestsCount = remember(ownerRequests) { ownerRequests.count { it.status == "PENDING" } }
    val hasUpdateBadge = when (playUpdateState) {
        is PlayUpdateUiState.UpdateAvailable -> "NEW"
        is PlayUpdateUiState.DownloadedReadyToInstall -> "READY"
        else -> null
    }

    if (showDeleteDialog) {
        DeleteAccountConfirmDialog(
            deleting = deletingAccount,
            errorMessage = deleteError,
            onDismiss = {
                if (!deletingAccount) {
                    showDeleteDialog = false
                    deleteError = null
                }
            },
            onConfirmDelete = {
                deletingAccount = true
                deleteError = null
                onDeleteAccount { result ->
                    deletingAccount = false
                    result.onSuccess {
                        showDeleteDialog = false
                    }.onFailure { err ->
                        deleteError = err.message ?: "Could not delete account."
                    }
                }
            }
        )
    }
    if (showFeedbackThanksDialog) {
        AlertDialog(
            onDismissRequest = { showFeedbackThanksDialog = false },
            title = { Text("Thank You for Your Feedback!") },
            text = {
                Text(
                    "Sent anonymously — zero email, name, or user ID attached.\n\nIf you'd like a personal reply or follow-up, please write separately to ${PanguIntentHelper.CREATOR_FEEDBACK_EMAIL}."
                )
            },
            confirmButton = {
                Button(onClick = { showFeedbackThanksDialog = false }) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("Creator Email", PanguIntentHelper.CREATOR_FEEDBACK_EMAIL)
                        )
                        Toast.makeText(context, "Email copied!", Toast.LENGTH_SHORT).show()
                        showFeedbackThanksDialog = false
                    }
                ) {
                    Text("Copy Email")
                }
            }
        )
    }

    val profileListState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(
        state = profileListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeSection == ProfileSection.MENU) {
            item {
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            item {
                ProfileMenuHeader(
                    displayName = userProfile?.displayName?.ifBlank { fallbackName } ?: fallbackName,
                    email = fallbackEmail.ifBlank { userProfile?.email.orEmpty() },
                    planLabel = planLabel,
                    photoDataUrl = userProfile?.photoDataUrl,
                    onAvatarClick = launchProfilePhotoPicker
                )
            }
            if (isOwner) {
                item {
                    ProfileMenuRow(
                        icon = Icons.Rounded.AdminPanelSettings,
                        title = "Owner Admin Console",
                        subtitle = "Approve, grant or revoke Premium requests",
                        badgeText = if (pendingRequestsCount > 0) "$pendingRequestsCount" else "OWNER",
                        testTag = "profile_menu_owner_admin",
                        onClick = { activeSection = ProfileSection.OWNER_ADMIN }
                    )
                }
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.Person,
                    title = "Personal Info",
                    subtitle = "Photo, name, email, mobile, UPI ID & Pangu Plan",
                    testTag = "profile_menu_personal_info",
                    onClick = { activeSection = ProfileSection.PERSONAL_INFO }
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Theme Packs",
                    subtitle = "${PanguThemePack.entries.size} packs, voices, sound FX, themes & layouts",
                    testTag = "profile_menu_theme_packs",
                    onClick = { activeSection = ProfileSection.THEME_PACKS }
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.Settings,
                    title = "Settings",
                    subtitle = "Reminders, quiet hours, share app, CSV & credits",
                    testTag = "profile_menu_settings",
                    onClick = { activeSection = ProfileSection.SETTINGS }
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.BugReport,
                    title = "Developer Diagnostics",
                    subtitle = "Firestore listeners, offline queue & reminders",
                    testTag = "open_developer_diagnostics_button",
                    onClick = onOpenDiagnostics
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "Update",
                    subtitle = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    badgeText = hasUpdateBadge,
                    testTag = "profile_menu_update",
                    onClick = { activeSection = ProfileSection.UPDATE }
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.NewReleases,
                    title = "What's New",
                    subtitle = "Latest features, theme packs & fixes",
                    testTag = "profile_menu_whats_new",
                    onClick = { activeSection = ProfileSection.WHATS_NEW }
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.Email,
                    title = "Feedback",
                    subtitle = "Report bugs or share ideas with Vasantharaidu",
                    testTag = "profile_menu_feedback",
                    onClick = { activeSection = ProfileSection.FEEDBACK }
                )
            }
            item {
                Spacer(Modifier.height(4.dp))
                ProfileMenuRow(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    title = "Sign Out",
                    subtitle = "Sign out of your Google account on this device",
                    testTag = "sign_out_button",
                    onClick = onSignOut
                )
            }
            item {
                ProfileMenuRow(
                    icon = Icons.Rounded.DeleteForever,
                    title = "Delete Account",
                    subtitle = "Permanently remove your login and profile data",
                    testTag = "delete_account_button",
                    destructive = true,
                    onClick = {
                        deleteError = null
                        showDeleteDialog = true
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        } else {
            item {
                ProfileSubPageHeader(
                    title = activeSection.title,
                    subtitle = activeSection.subtitle,
                    onBack = { activeSection = ProfileSection.MENU }
                )
            }
        }

        // Identity & UPI Details
        if (activeSection == ProfileSection.PERSONAL_INFO) item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        UserAvatar(
                            photoDataUrl = userProfile?.photoDataUrl,
                            displayName = userProfile?.displayName?.ifBlank { fallbackName } ?: fallbackName,
                            email = fallbackEmail.ifBlank { userProfile?.email.orEmpty() },
                            size = 64.dp,
                            showCameraBadge = true,
                            onClick = launchProfilePhotoPicker,
                            testTag = "personal_info_avatar"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Profile Picture",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Email color monogram by default — or upload any photo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = launchProfilePhotoPicker,
                                    modifier = Modifier.testTag("change_profile_photo_button")
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (userProfile?.photoDataUrl.isNullOrBlank()) "Add Photo" else "Change")
                                }
                                if (!userProfile?.photoDataUrl.isNullOrBlank()) {
                                    TextButton(
                                        onClick = { onUpdateUserPhoto("") },
                                        modifier = Modifier.testTag("remove_profile_photo_button")
                                    ) {
                                        Text("Use Email Default")
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "UPI & Contact Details",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = fallbackEmail.ifBlank { userProfile?.email.orEmpty() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Indian Mobile (+91)") },
                        placeholder = { Text("98765 43210") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = upiInput,
                        onValueChange = { upiInput = it },
                        label = { Text("Your UPI ID (for receiving settlements)") },
                        placeholder = { Text("yourname@okaxis") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_upi_input")
                    )
                    Button(
                        onClick = { onSaveProfile(nameInput, phoneInput, upiInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_profile_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Profile & UPI ID")
                    }
                }
            }
        }

        // Read-only Plan Tier Status (Free vs ₹99 / 3 months Pro roadmap + Testing request)
        if (activeSection == ProfileSection.PERSONAL_INFO) item {
            PanguPlanCard(
                userProfile = userProfile,
                myRequest = myPremiumRequest,
                isOwner = isOwner,
                onRequestPremium = onRequestPremium
            )
        }

        // Verified Owner Admin Console (only visible & functional for vasantharaidu@gmail.com)
        if (activeSection == ProfileSection.OWNER_ADMIN && isOwner) item(key = "profile_owner_admin") {
            OwnerAdminSection(
                requests = ownerRequests,
                users = ownerUsers,
                isBusy = isBusy,
                seasonalConfig = seasonalConfig,
                onUpdateSeasonalConfig = onUpdateSeasonalConfig,
                onReviewRequest = onReviewPremiumRequest,
                onUpdateUserPlan = onUpdateUserPlanByOwner
            )
        }

        // Default Theme Settings (Follow Phone Light/Dark + Material You + 1-Tap Reset — KISS: Theme Packs only)
        if (activeSection == ProfileSection.THEME_PACKS) item(key = "profile_default_theme_settings") {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Default Theme Settings",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Automatically adapts to your phone's Light / Dark mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onResetDefaultTheme,
                            modifier = Modifier.testTag("reset_default_theme_button")
                        ) {
                            Text("Use Default")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.ui.theme.PanguThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.testTag("theme_mode_${mode.name}")
                            )
                        }
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Match Phone Wallpaper",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Material You dynamic colors (Android 12+)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.useDynamicColor,
                                onCheckedChange = onToggleDynamicColor,
                                colors = com.example.ui.theme.panguSwitchColors(),
                                modifier = Modifier.testTag("dynamic_color_switch")
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onReplayStartupSplash)
                            .testTag("replay_startup_animation_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replay Startup Animation",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Preview the 6-scene tea shop to UPI intro with controls",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Curated 1-Tap Theme Packs (Artwork + Colors + Font + Layout + FX + Sound + Voice)
        if (activeSection == ProfileSection.THEME_PACKS) item(key = "profile_theme_packs") {
            ThemePacksCard(
                currentTheme = preferences.theme,
                currentLayout = preferences.layoutPreset,
                packSoundsEnabled = preferences.packSoundsEnabled,
                packVoiceEnabled = preferences.packVoiceEnabled,
                packEffectsEnabled = preferences.packEffectsEnabled,
                packVoiceLanguage = preferences.packVoiceLanguage,
                packVoiceStyle = preferences.packVoiceStyle,
                onTogglePackSounds = onTogglePackSounds,
                onTogglePackVoice = onTogglePackVoice,
                onTogglePackEffects = onTogglePackEffects,
                onSelectVoiceLanguage = onSelectVoiceLanguage,
                onSelectVoiceStyle = onSelectVoiceStyle,
                onPreviewPack = onPreviewPack,
                onApplyPack = onApplyThemePack
            )
        }

        // 24-Theme PanguTheme System (Animated Glass + Classic + Heroic Palettes)
        if (activeSection == ProfileSection.THEME_PACKS) item(key = "profile_theme_swatches") {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Pangu Themes (${PanguColorTheme.entries.size} Palettes)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PanguColorTheme.entries.forEach { theme ->
                            val selected = theme == preferences.theme
                            val swatchInteraction = remember { MutableInteractionSource() }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .panguPressScale(swatchInteraction, pressedScale = 0.94f)
                                    .clickable(
                                        interactionSource = swatchInteraction,
                                        indication = androidx.compose.material3.ripple(bounded = true),
                                        onClick = { onSelectTheme(theme) }
                                    )
                                    .testTag("theme_swatch_${theme.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(theme.swatchPrimary, theme.swatchAccent)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = selected,
                                            enter = scaleIn() + fadeIn(),
                                            exit = scaleOut() + fadeOut()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = theme.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (theme.isGlassTheme) {
                                                Spacer(Modifier.width(5.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(99.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "Glass",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = theme.tamilSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 12-Layout Font & Design System with live samples
        if (activeSection == ProfileSection.THEME_PACKS) item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ViewQuilt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Layouts & Fonts (${PanguLayoutPreset.entries.size} Styles)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    PanguLayoutPreset.entries.forEach { preset ->
                        val selected = preset == preferences.layoutPreset
                        val optionInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .panguPressScale(optionInteraction, pressedScale = 0.97f)
                                .clickable(
                                    interactionSource = optionInteraction,
                                    indication = androidx.compose.material3.ripple(bounded = true),
                                    onClick = { onSelectLayout(preset) }
                                )
                                .testTag("layout_option_${preset.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${preset.fontLabel} · ${preset.description}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = selected,
                                        enter = scaleIn() + fadeIn(),
                                        exit = scaleOut() + fadeOut()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected layout",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                // Live mini sample preview rendered in this layout's actual font, radius & border
                                val sampleBorderColor = when (preset) {
                                    PanguLayoutPreset.STARK_HUD -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    PanguLayoutPreset.COMIC_PANEL -> MaterialTheme.colorScheme.onSurface
                                    PanguLayoutPreset.COMMAND_GRID -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(preset.cardCornerRadius.coerceAtMost(22.dp)),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = preset.cardElevation,
                                    shadowElevation = preset.cardElevation.coerceAtMost(4.dp),
                                    border = BorderStroke(preset.borderWidth, sampleBorderColor),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Weekend Trip",
                                                fontFamily = preset.displayFontFamily(),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = preset.fontLabel,
                                                fontFamily = preset.bodyFontFamily(),
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "₹2,450.00",
                                            fontFamily = preset.displayFontFamily(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = MaterialTheme.typography.titleSmall.fontSize,
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Periodic Auto-Reminder Worker & Quiet Hours
        if (activeSection == ProfileSection.SETTINGS) item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Auto-Reminders & Quiet Hours",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Periodic Overdue Balance Checks", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Runs via WorkManager with 1-tap WhatsApp action",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = remindersEnabled,
                            onCheckedChange = { checked ->
                                remindersEnabled = checked
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                OverdueReminderWorker.schedulePeriodic(context, checked)
                                onUpdateReminders(checked, quietEnabled, quietStart, quietEnd)
                            },
                            colors = com.example.ui.theme.panguSwitchColors(),
                            modifier = Modifier.testTag("toggle_auto_reminders")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Quiet Hours (${quietStart}:00 – ${quietEnd}:00)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Silence overdue nudges during night hours",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = quietEnabled,
                            onCheckedChange = { checked ->
                                quietEnabled = checked
                                onUpdateReminders(remindersEnabled, checked, quietStart, quietEnd)
                            },
                            colors = com.example.ui.theme.panguSwitchColors()
                        )
                    }
                    if (quietEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(21 to 7, 22 to 8, 23 to 9).forEach { (start, end) ->
                                FilterChip(
                                    selected = quietStart == start && quietEnd == end,
                                    onClick = {
                                        quietStart = start
                                        quietEnd = end
                                        onUpdateReminders(remindersEnabled, true, start, end)
                                    },
                                    label = { Text("${start}:00–${end}:00") }
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onRunReminderTestNow()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_reminder_worker_button")
                    ) {
                        Text("Check Overdue Balances & Send Reminder Now")
                    }
                }
            }
        }

        // Share Pangu App Card
        if (activeSection == ProfileSection.SETTINGS) item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Share Pangu App",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Share latest Pangu v${com.example.BuildConfig.VERSION_NAME} APK file directly",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val openIntent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(PanguIntentHelper.APP_WEB_URL)
                                )
                                runCatching { context.startActivity(openIntent) }
                                    .onFailure {
                                        Toast.makeText(context, "Could not open PWA link.", Toast.LENGTH_SHORT).show()
                                    }
                            }
                            .testTag("pwa_url_link_row")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = "iPhone & Web PWA Link (Free)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = PanguIntentHelper.APP_WEB_URL,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    var sharingApk by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (sharingApk) return@Button
                                sharingApk = true
                                scope.launch {
                                    val apkUri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        PanguIntentHelper.prepareLatestApkUri(context)
                                    }
                                    sharingApk = false
                                    if (!PanguIntentHelper.launchShareApk(context, apkUri)) {
                                        Toast.makeText(context, "Could not open share sheet.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !sharingApk,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_app_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (sharingApk) "Preparing…" else "Share APK")
                        }
                        OutlinedButton(
                            onClick = {
                                if (sharingApk) return@OutlinedButton
                                sharingApk = true
                                scope.launch {
                                    val apkUri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        PanguIntentHelper.prepareLatestApkUri(context)
                                    }
                                    sharingApk = false
                                    if (!PanguIntentHelper.launchShareApkWhatsApp(context, apkUri)) {
                                        Toast.makeText(context, "WhatsApp is unavailable.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !sharingApk,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_app_whatsapp_button")
                        ) {
                            Text("WhatsApp")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Pangu iOS / Web Link", PanguIntentHelper.APP_WEB_URL)
                                )
                                Toast.makeText(context, "iOS / Web link copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_pwa_link_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy iOS Link")
                        }
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Pangu App Links", PanguIntentHelper.buildAppShareMessage())
                                )
                                Toast.makeText(context, "All app links copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_app_link_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy All Links")
                        }
                    }
                }
            }
        }

        // Google Play / GitHub In-App Updates Card
        if (activeSection == ProfileSection.UPDATE) item {
            PanguCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val sourceLabel = if (isGitHubUpdateChannel) "GitHub Releases" else "Google Play"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isGitHubUpdateChannel) "App Updates (In-App)" else "App Updates (Google Play)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • $sourceLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    when (playUpdateState) {
                        is PlayUpdateUiState.Idle -> {
                            Text(
                                text = if (isGitHubUpdateChannel) {
                                    "Checks for new releases and downloads & installs the signed Pangu APK right inside the app — no manual downloads."
                                } else {
                                    "Updates install seamlessly in-app via Google Play while keeping all groups and sign-in intact."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is PlayUpdateUiState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Checking $sourceLabel…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is PlayUpdateUiState.UpToDate -> {
                            Text(
                                text = "Pangu is up to date (v${BuildConfig.VERSION_NAME}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        is PlayUpdateUiState.UpdateAvailable -> {
                            val label = playUpdateState.versionLabel?.let { "v$it" }
                                ?: "build ${playUpdateState.availableVersionCode}"
                            Text(
                                text = "New version ($label) is ready to install via $sourceLabel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        is PlayUpdateUiState.Downloading -> {
                            val hasTotal = playUpdateState.totalBytesToDownload > 0L
                            val progress = if (hasTotal) {
                                (playUpdateState.bytesDownloaded.toFloat() / playUpdateState.totalBytesToDownload.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (hasTotal) {
                                        "Downloading update (${(progress * 100).toInt()}%)…"
                                    } else {
                                        "Downloading update…"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (hasTotal) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        is PlayUpdateUiState.DownloadedReadyToInstall -> {
                            Text(
                                text = if (isGitHubUpdateChannel) {
                                    "Update downloaded! Tap Install Update to finish."
                                } else {
                                    "Update downloaded! Restart Pangu to complete installation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        is PlayUpdateUiState.InfoMessage -> {
                            Text(
                                text = playUpdateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (playUpdateState) {
                            is PlayUpdateUiState.DownloadedReadyToInstall -> {
                                Button(
                                    onClick = onCompletePlayUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("play_update_install_button")
                                ) {
                                    Text(if (isGitHubUpdateChannel) "Install Update" else "Restart & Install")
                                }
                            }
                            is PlayUpdateUiState.UpdateAvailable -> {
                                Button(
                                    onClick = onStartPlayUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("play_update_start_button")
                                ) {
                                    Text("Update Now")
                                }
                            }
                            else -> {
                                OutlinedButton(
                                    onClick = onCheckPlayUpdate,
                                    enabled = playUpdateState !is PlayUpdateUiState.Checking &&
                                        playUpdateState !is PlayUpdateUiState.Downloading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("play_update_check_button")
                                ) {
                                    Text("Check for Updates")
                                }
                            }
                        }
                        TextButton(
                            onClick = onOpenSystemUpgrade,
                            modifier = Modifier.testTag("open_system_upgrade_button")
                        ) {
                            Text("Upgrade View")
                        }
                        TextButton(
                            onClick = onOpenPlayStore,
                            modifier = Modifier.testTag("open_play_store_button")
                        ) {
                            Text(if (isGitHubUpdateChannel) "Releases" else "Play Store")
                        }
                    }
                }
            }
        }

        // Reusable CSV Template Import/Export
        if (activeSection == ProfileSection.SETTINGS) item {
            var pendingCsvContent by remember { mutableStateOf<String?>(null) }
            val saveCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                val content = pendingCsvContent
                pendingCsvContent = null
                if (uri != null && content != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write("\uFEFF".toByteArray(Charsets.UTF_8))
                            out.write(content.toByteArray(Charsets.UTF_8))
                        }
                    }.onSuccess {
                        Toast.makeText(context, "CSV template saved!", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Could not save CSV template.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            val openCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.onSuccess { text ->
                        if (!text.isNullOrBlank()) {
                            onImportCsv(text, "Imported Group")
                        } else {
                            Toast.makeText(context, "Selected CSV file is empty.", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        Toast.makeText(context, "Could not read CSV file.", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            PanguCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("csv_import_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Dataset,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "CSV Template & Bulk Import",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Fill group, members (email + phone) & expenses (EQUAL or EXACT)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Download a template to edit in Excel or Google Sheets, fill real emails/phones and custom EXACT splits (e.g. Name:50.00;Name:70.00), then import it as a synced group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (csvImportProgress != null) {
                        val (done, total) = csvImportProgress
                        LinearProgressIndicator(
                            progress = { if (total > 0) done.toFloat() / total.toFloat() else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Importing $done / $total transactions…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pendingCsvContent = com.example.data.PanguCsvTemplateImporter.buildBlankTemplateCsv()
                                    saveCsvLauncher.launch("pangu_import_template.csv")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("download_blank_csv_button")
                            ) {
                                Text("Blank CSV")
                            }
                            Button(
                                onClick = {
                                    openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_csv_template_button")
                            ) {
                                Text("Import CSV")
                            }
                        }
                    }
                }
            }
        }

        // What's New Changelog
        if (activeSection == ProfileSection.WHATS_NEW) item {
            WhatsNewSectionContent()
        }

        // Anonymous Feedback (Zero identity stored; separate email note if user wants a reply)
        if (activeSection == ProfileSection.FEEDBACK) item {
            PanguCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Anonymous Feedback",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Submitted anonymously — zero email, name, or UID stored",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Good", "Feature Idea", "Bug", "Other").forEach { option ->
                            FilterChip(
                                selected = feedbackCategory == option,
                                onClick = { feedbackCategory = option },
                                label = { Text(option) },
                                leadingIcon = if (feedbackCategory == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Rating:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        (1..5).forEach { star ->
                            IconButton(onClick = { feedbackRating = star }) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "$star stars",
                                    tint = if (star <= feedbackRating) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = feedbackText,
                        onValueChange = { feedbackText = it },
                        label = { Text("Your feedback") },
                        placeholder = { Text("Share what's working well, a bug, or an idea…") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_feedback_input")
                    )
                    Button(
                        onClick = {
                            if (feedbackSubmitting || feedbackText.isBlank()) return@Button
                            feedbackSubmitting = true
                            onSubmitAnonymousFeedback(feedbackCategory, feedbackText.trim(), feedbackRating) { res ->
                                feedbackSubmitting = false
                                res.onSuccess {
                                    feedbackText = ""
                                    showFeedbackThanksDialog = true
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Could not submit feedback.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = !feedbackSubmitting && feedbackText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_send_feedback_button")
                    ) {
                        if (feedbackSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (feedbackSubmitting) "Submitting…" else "Submit Anonymously")
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Need a reply? Write separately to ${PanguIntentHelper.CREATOR_FEEDBACK_EMAIL}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("Creator Email", PanguIntentHelper.CREATOR_FEEDBACK_EMAIL)
                                    )
                                    Toast.makeText(context, "Email copied!", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("Copy Email")
                            }
                        }
                    }
                }
            }
        }

        // Credits (shown inside Settings)
        if (activeSection == ProfileSection.SETTINGS) item {
            PanguCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("credits_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Credits",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    CreditEntry(label = "Creator", value = "Vasantharaidu")
                    CreditEntry(label = "Name Courtesy", value = "Karthikeyan Ramamurthy")
                    CreditEntry(label = "Testing Courtesy", value = "Kishore Kumar")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Inspirations",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Narayana Sunder J  •  Nagarajan Vairaperumal  •  Sai Kapil  •  Peer Mohamed",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CreditEntry(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
