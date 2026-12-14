package com.example.data

import android.content.Context
import com.example.data.model.ActivityAuditLog
import com.example.data.model.AuditActionType
import com.example.data.model.GroupMember
import com.example.data.model.MemberDocumentMigrationReport
import com.example.data.model.GroupMessage
import com.example.data.model.PanguExpense
import com.example.data.model.PanguGroup
import com.example.data.model.PanguSettlement
import com.example.data.model.UserProfile
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.SettlementEngine
import com.example.domain.accounting.SettlementStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.security.SecureRandom

/**
 * Cloud Firestore repository for Pangu (பங்கு).
 * Uses `R.string.firestore_database_id` exclusively, enforces memberUids query alignment,
 * wraps every accounting mutation in a Firestore transaction updating ledger balances and
 * appending an immutable `ActivityAuditLog`.
 */
class PanguRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(PanguFirestoreProvider.getInstance(context))

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentActorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Member"

    // --- User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile read." }
        val path = "users/$uid"
        val listenerKey = "profile:$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = if (snap.exists()) 1 else 0,
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.GET, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "Pangu Member" }.take(80),
                    "email" to email.ifBlank { "member@pangu.app" }.take(160),
                    "phone" to "",
                    "upiId" to "",
                    "notificationsEnabled" to true,
                    "quietStartHour" to 22,
                    "quietEndHour" to 8,
                    "selectedTheme" to "PEACOCK_TEAL",
                    "selectedLayout" to "CLASSIC_LEDGER",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        phone: String,
        upiId: String,
        notificationsEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int,
        selectedTheme: String,
        selectedLayout: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
        return try {
            val cleanName = displayName.trim().ifBlank { "Pangu Member" }.take(80)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val email = auth.currentUser?.email?.ifBlank { "member@pangu.app" } ?: "member@pangu.app"
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "email" to email.take(160),
                        "phone" to phone.trim().take(20),
                        "upiId" to upiId.trim().take(120),
                        "notificationsEnabled" to notificationsEnabled,
                        "quietStartHour" to quietStartHour.coerceIn(0, 23),
                        "quietEndHour" to quietEndHour.coerceIn(0, 23),
                        "selectedTheme" to selectedTheme.take(40),
                        "selectedLayout" to selectedLayout.take(40),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "phone" to phone.trim().take(20),
                        "upiId" to upiId.trim().take(120),
                        "notificationsEnabled" to notificationsEnabled,
                        "quietStartHour" to quietStartHour.coerceIn(0, 23),
                        "quietEndHour" to quietEndHour.coerceIn(0, 23),
                        "selectedTheme" to selectedTheme.take(40),
                        "selectedLayout" to selectedLayout.take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Groups ---

    fun observeGroups(userId: String): Flow<List<PanguGroup>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user group list." }
        val listenerKey = "groups:$uid"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, "groups") }
                .map { snapshot ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = "groups",
                        documentCount = snapshot.size(),
                        fromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                    snapshot.toObjects(PanguGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, "groups", error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, "groups")
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    suspend fun getGroupsOnce(userId: String): List<PanguGroup> {
        val snapshot = db.collection("groups")
            .whereArrayContains("memberUids", userId)
            .get()
            .await()
        return snapshot.toObjects(PanguGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    fun observeGroup(groupId: String): Flow<PanguGroup?> = flow {
        val uid = requireUserId()
        val path = "groups/$groupId"
        val listenerKey = "group:$groupId"
        emitAll(
            db.collection("groups").document(groupId)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = if (snap.exists()) 1 else 0,
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    if (snap.exists()) {
                        snap.toObject(PanguGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.GET, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeExpenses(groupId: String, userId: String): Flow<List<PanguExpense>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/expenses"
        val listenerKey = "expenses:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("expenses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = snap.size(),
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    snap.toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeSettlements(groupId: String, userId: String): Flow<List<PanguSettlement>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/settlements"
        val listenerKey = "settlements:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("settlements")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = snap.size(),
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    snap.toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeMessages(groupId: String, userId: String): Flow<List<GroupMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/messages"
        val listenerKey = "messages:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = snap.size(),
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    snap.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeGroupAuditLogs(groupId: String, userId: String): Flow<List<ActivityAuditLog>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/audit_logs"
        val listenerKey = "audit_logs:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("audit_logs")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .onStart { PanguDiagnosticsTracker.onListenerStarted(listenerKey, path) }
                .map { snap ->
                    PanguDiagnosticsTracker.onListenerSnapshot(
                        key = listenerKey,
                        path = path,
                        documentCount = snap.size(),
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites()
                    )
                    snap.toObjects(ActivityAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.timestamp ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error.message ?: "Error")
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    /**
     * Combines audit logs across all active groups for the global Activity tab.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllAuditLogs(userId: String): Flow<List<Pair<PanguGroup, ActivityAuditLog>>> =
        observeGroups(userId).flatMapLatest { groups ->
            if (groups.isEmpty()) {
                flowOf(emptyList())
            } else {
                val perGroupFlows = groups.map { group ->
                    observeGroupAuditLogs(group.id, userId).map { logs ->
                        logs.map { log -> group to log }
                    }
                }
                combine(perGroupFlows) { arrays ->
                    arrays.flatMap { it }
                        .sortedByDescending { (_, log) -> log.timestamp ?: Timestamp(0, 0) }
                }
            }
        }

    /**
     * Combines all pending settlements across all groups for the Home dashboard alert strip.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllPendingSettlements(userId: String): Flow<List<Pair<PanguGroup, PanguSettlement>>> =
        observeGroups(userId).flatMapLatest { groups ->
            if (groups.isEmpty()) {
                flowOf(emptyList())
            } else {
                val perGroupFlows = groups.map { group ->
                    observeSettlements(group.id, userId).map { settlements ->
                        settlements
                            .filter { it.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION }
                            .map { group to it }
                    }
                }
                combine(perGroupFlows) { arrays ->
                    arrays.flatMap { it }
                        .sortedByDescending { (_, s) -> s.createdAt ?: Timestamp(0, 0) }
                }
            }
        }

    // --- Group Creation & Member Management ---

    suspend fun createGroup(
        name: String,
        description: String,
        selfUpiId: String,
        selfPhone: String,
        additionalMembers: List<GroupMember>,
        initialCycleId: String = MonthlyRolloverManager.currentCycleId()
    ): Result<String> {
        var docPath = "groups"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "Group name must be 1-80 characters." }

            val groupRef = db.collection("groups").document()
            docPath = groupRef.path

            val selfMember = GroupMember(
                memberId = uid,
                name = currentActorName(),
                phone = selfPhone.trim(),
                upiId = selfUpiId.trim(),
                uid = uid,
                active = true
            )

            val membersMap = linkedMapOf<String, Map<String, Any>>()
            membersMap[selfMember.memberId] = selfMember.toMap()
            val balancesMap = linkedMapOf<String, Long>()
            balancesMap[selfMember.memberId] = 0L

            additionalMembers.forEach { m ->
                val cleanId = m.memberId.ifBlank { "mem_${UUID.randomUUID().toString().take(8)}" }
                val cleanMember = m.copy(memberId = cleanId, name = m.name.trim().ifBlank { "Member" })
                membersMap[cleanId] = cleanMember.toMap()
                balancesMap[cleanId] = 0L
            }

            val payload = mapOf(
                "name" to cleanName,
                "description" to description.trim().take(240),
                "currency" to "INR",
                "createdBy" to uid,
                "memberUids" to listOf(uid),
                "members" to membersMap,
                "activeCycleId" to initialCycleId,
                "closedCycles" to emptyList<String>(),
                "processedTransactions" to emptyList<String>(),
                "openingBalancesByCycle" to mapOf(initialCycleId to emptyMap<String, Long>()),
                "memberBalancesPaise" to balancesMap,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            groupRef.set(payload).await()
            Result.success(groupRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Copies legacy embedded member records into groups/{groupId}/members/{memberId}.
     *
     * Dry-run is the default. Existing documents are never overwritten: exact matches are
     * counted as already migrated and mismatches are returned as conflicts for manual review.
     * The operation preserves IDs and does not change group balances or accounting records.
     */
    suspend fun backfillGroupMemberDocuments(
        groupId: String,
        dryRun: Boolean = true
    ): Result<MemberDocumentMigrationReport> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            val groupSnapshot = groupRef.get().await()
            check(groupSnapshot.exists()) { "Group not found." }

            @Suppress("UNCHECKED_CAST")
            val legacyMembers = groupSnapshot.get("members") as? Map<String, Map<String, Any>>
                ?: emptyMap()
            check(legacyMembers.isNotEmpty()) { "No legacy member records found." }
            check(legacyMembers.size <= 50) { "Group exceeds the supported 50-member migration limit." }

            val memberCollection = groupRef.collection("members")
            val missing = mutableListOf<Pair<String, Map<String, Any>>>()
            val conflicts = mutableListOf<String>()
            var alreadyMigrated = 0

            for ((memberId, legacyData) in legacyMembers) {
                if (memberId.isBlank() || !memberId.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) {
                    conflicts += "$memberId: invalid member document ID"
                    continue
                }
                val existingSnapshot = memberCollection.document(memberId).get().await()
                if (!existingSnapshot.exists()) {
                    missing += memberId to legacyData
                } else if (existingSnapshot.data == legacyData) {
                    alreadyMigrated++
                } else {
                    conflicts += "$memberId: existing document differs from legacy record"
                }
            }

            if (!dryRun && conflicts.isEmpty() && missing.isNotEmpty()) {
                val batch = db.batch()
                missing.forEach { (memberId, memberData) ->
                    batch.set(memberCollection.document(memberId), memberData)
                }
                batch.commit().await()
            }

            Result.success(
                MemberDocumentMigrationReport(
                    groupId = groupId,
                    dryRun = dryRun,
                    totalLegacyMembers = legacyMembers.size,
                    createdOrReadyToCreate = missing.size,
                    alreadyMigrated = alreadyMigrated,
                    conflicts = conflicts
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    /**
     * Returns the active reusable invitation token for a group, creating one when absent.
     * The token is a high-entropy random Firestore document ID and can be revoked by a member.
     */
    suspend fun getOrCreateGroupInvitation(groupId: String): Result<String> {
        val groupRef = db.collection("groups").document(groupId)
        val invitations = groupRef.collection("invitations")
        return try {
            requireUserId()
            val existing = invitations.whereEqualTo("active", true).limit(1).get().await()
            val reusable = existing.documents.firstOrNull()
            if (reusable != null) {
                Result.success(reusable.id)
            } else {
                val randomBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
                val token = android.util.Base64.encodeToString(randomBytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
                invitations.document(token).set(
                    mapOf(
                        "groupId" to groupId,
                        "createdBy" to requireUserId(),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "expiresAt" to null
                    )
                ).await()
                Result.success(token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    /**
     * Joins through a reusable invitation using one atomic batch:
     * create the authenticated user's join request and add their UID/member/balance fields.
     */
    suspend fun joinGroupByInvitation(groupId: String, token: String): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google before joining a group."))
        val groupRef = db.collection("groups").document(groupId)
        return try {
            user.reload().await()
            user.getIdToken(true).await()
            check(user.isEmailVerified && !user.email.isNullOrBlank()) {
                "A verified Google email is required to join a group."
            }
            val uid = user.uid
            val email = user.email.orEmpty()
            val profile = db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java)
            val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@").ifBlank { "Member" }
            val member = GroupMember(
                memberId = uid,
                name = displayName.take(60),
                phone = profile?.phone.orEmpty().take(20),
                upiId = profile?.upiId.orEmpty().take(120),
                uid = uid,
                active = true,
                email = email
            )
            val joinRequest = groupRef.collection("joinRequests").document(uid)
            val invitation = groupRef.collection("invitations").document(token)
            val invitationSnapshot = invitation.get().await()
            check(invitationSnapshot.exists() && invitationSnapshot.getBoolean("active") == true) {
                "This group invitation is invalid or has been revoked."
            }
            val currentGroup = groupRef.get().await()
            check(currentGroup.exists()) { "This group no longer exists." }
            val existingUids = currentGroup.get("memberUids") as? List<*> ?: emptyList<Any>()
            check(uid !in existingUids) { "You are already a member of this group." }

            val batch = db.batch()
            batch.set(
                joinRequest,
                mapOf(
                    "uid" to uid,
                    "groupId" to groupId,
                    "inviteId" to token,
                    "displayName" to member.name,
                    "email" to email,
                    "phone" to member.phone,
                    "upiId" to member.upiId
                )
            )
            batch.update(
                groupRef,
                FieldPath.of("memberUids"), FieldValue.arrayUnion(uid),
                FieldPath.of("members", uid), member.toMap(),
                FieldPath.of("memberBalancesPaise", uid), 0L,
                FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun revokeGroupInvitation(groupId: String, token: String): Result<Unit> {
        val inviteRef = db.collection("groups").document(groupId)
            .collection("invitations").document(token)
        return try {
            requireUserId()
            inviteRef.update("active", false).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, inviteRef.path)
            Result.failure(e)
        }
    }

    /**
     * Reads the canonical group roster while remaining compatible with both storage layouts.
     *
     * The embedded roster remains the source of truth during migration. Member documents,
     * when present, must exactly match their embedded counterpart; incomplete migration falls
     * back to the embedded records so no existing member disappears from the UI.
     */
    suspend fun getGroupMembersOnce(groupId: String): Result<List<GroupMember>> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            val groupSnapshot = groupRef.get().await()
            check(groupSnapshot.exists()) { "Group not found." }

            @Suppress("UNCHECKED_CAST")
            val legacyMembers = groupSnapshot.get("members") as? Map<String, Map<String, Any>>
                ?: emptyMap()
            check(legacyMembers.size <= 50) { "Group exceeds the supported 50-member limit." }

            val memberSnapshots = groupRef.collection("members").get().await()
            val documentMembers = memberSnapshots.documents.associate { snapshot ->
                snapshot.id to (snapshot.data ?: emptyMap<String, Any>())
            }

            val unexpectedIds = documentMembers.keys - legacyMembers.keys
            check(unexpectedIds.isEmpty()) {
                "Member document(s) exist outside the legacy roster: ${unexpectedIds.joinToString()}."
            }

            for ((memberId, documentData) in documentMembers) {
                check(documentData == legacyMembers[memberId]) {
                    "Member document '$memberId' differs from the group roster. Refresh or contact support."
                }
            }

            Result.success(
                legacyMembers.entries
                    .map { (memberId, data) -> GroupMember.fromRawMap(memberId, data) }
                    .sortedBy { it.name.lowercase() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun addGroupMember(
        groupId: String,
        name: String,
        phone: String,
        upiId: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 60) { "Member name required." }
            val newMemberId = "mem_${UUID.randomUUID().toString().take(8)}"

            db.runTransaction { tx ->
                val groupSnap = tx.get(groupRef)
                val group = groupSnap.toObject(PanguGroup::class.java)
                    ?: throw IllegalStateException("Group not found")
                val updatedMembers = group.members.toMutableMap()
                updatedMembers[newMemberId] = GroupMember(
                    memberId = newMemberId,
                    name = cleanName,
                    phone = phone.trim().take(20),
                    upiId = upiId.trim().take(120),
                    uid = "",
                    active = true
                ).toMap()

                val updatedBalances = group.parsedMemberBalances().toMutableMap()
                updatedBalances.putIfAbsent(newMemberId, 0L)

                tx.update(
                    groupRef,
                    mapOf(
                        "members" to updatedMembers,
                        "memberBalancesPaise" to updatedBalances,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    // --- Transactional Expense Creation, All-Member Correction & Soft-Delete ---

    suspend fun createExpense(
        groupId: String,
        title: String,
        category: String,
        amountPaise: Long,
        paidByMemberId: String,
        splitType: String,
        splitsPaise: Map<String, Long>,
        notes: String
    ): Result<String> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) { "Title must be 1-120 characters." }
            require(amountPaise > 0L) { "Amount must be greater than ₹0.00." }
            require(splitsPaise.values.sum() == amountPaise) { "Split shares must equal total amount." }

            val expenseRef = groupRef.collection("expenses").document()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val writeId = PanguDiagnosticsTracker.recordWriteStart("TX_CREATE_EXPENSE", "${groupRef.path}/expenses")
            try {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val cycleId = group.activeCycleId
                    val memberNames = group.memberNamesMap()
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()

                    updatedBalances[paidByMemberId] = (updatedBalances[paidByMemberId] ?: 0L) + amountPaise
                    splitsPaise.forEach { (mId, share) ->
                        updatedBalances[mId] = (updatedBalances[mId] ?: 0L) - share
                    }
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense creation." }

                    val expensePayload = mapOf(
                        "groupId" to groupId,
                        "cycleId" to cycleId,
                        "title" to cleanTitle,
                        "category" to category.take(40),
                        "amountPaise" to amountPaise,
                        "paidByMemberId" to paidByMemberId,
                        "splitType" to splitType,
                        "splitsPaise" to splitsPaise,
                        "notes" to notes.trim().take(300),
                        "deleted" to false,
                        "createdBy" to uid,
                        "updatedBy" to uid,
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )

                    val afterState = mapOf(
                        "title" to cleanTitle,
                        "amount" to PaiseFormatter.formatInr(amountPaise),
                        "category" to category,
                        "paidBy" to (memberNames[paidByMemberId] ?: paidByMemberId),
                        "splitType" to splitType,
                        "cycleId" to cycleId
                    )

                    val auditPayload = buildAuditPayload(
                        groupId = groupId,
                        cycleId = cycleId,
                        actionType = AuditActionType.EXPENSE_CREATED,
                        targetId = expenseRef.id,
                        targetLabel = cleanTitle,
                        actorId = uid,
                        actorName = actorName,
                        reason = "Added expense in ${MonthlyRolloverManager.formatCycleLabel(cycleId)}",
                        beforeState = emptyMap(),
                        afterState = afterState,
                        memberUids = group.memberUids
                    )

                    val chatPayload = mapOf(
                        "groupId" to groupId,
                        "cycleId" to cycleId,
                        "type" to "EXPENSE_UPDATE",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to "Added \"$cleanTitle\" (${PaiseFormatter.formatInr(amountPaise)}) paid by ${memberNames[paidByMemberId] ?: paidByMemberId}",
                        "metadata" to mapOf("expenseId" to expenseRef.id, "amount" to PaiseFormatter.formatInr(amountPaise)),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )

                    tx.set(expenseRef, expensePayload)
                    tx.update(
                        groupRef,
                        mapOf(
                            "memberBalancesPaise" to updatedBalances,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(auditRef, auditPayload)
                    tx.set(msgRef, chatPayload)
                }.await()
                PanguDiagnosticsTracker.recordWriteResult(writeId, true, cleanTitle)
            } catch (e: Exception) {
                PanguDiagnosticsTracker.recordWriteResult(writeId, false, e.message ?: "Failed")
                throw e
            }

            Result.success(expenseRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${groupRef.path}/expenses")
            Result.failure(e)
        }
    }

    /**
     * All-member correction of any expense in the group with atomic ledger adjustment and Before -> After audit log.
     */
    suspend fun correctExpense(
        groupId: String,
        expenseId: String,
        newTitle: String,
        newCategory: String,
        newAmountPaise: Long,
        newPaidByMemberId: String,
        newSplitType: String,
        newSplitsPaise: Map<String, Long>,
        newNotes: String,
        correctionReason: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val expenseRef = groupRef.collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanTitle = newTitle.trim()
            val cleanReason = correctionReason.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) { "Title must be 1-120 characters." }
            require(cleanReason.isNotEmpty() && cleanReason.length <= 300) { "Correction reason is required for the audit log." }
            require(newAmountPaise > 0L) { "Amount must be greater than ₹0.00." }
            require(newSplitsPaise.values.sum() == newAmountPaise) { "Split shares must equal total amount." }

            val auditRef = groupRef.collection("audit_logs").document()

            trackWrite("TX_CORRECT_EXPENSE", expenseRef.path, cleanTitle) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val existingExpense = tx.get(expenseRef).toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Expense not found")
                require(!existingExpense.deleted) { "Cannot correct a deleted expense." }

                val memberNames = group.memberNamesMap()
                val updatedBalances = group.parsedMemberBalances().toMutableMap()

                // Adjust live balances if the expense belongs to the currently active cycle
                if (existingExpense.cycleId == group.activeCycleId) {
                    // Reverse old
                    updatedBalances[existingExpense.paidByMemberId] =
                        (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                    existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                        updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                    }
                    // Apply new
                    updatedBalances[newPaidByMemberId] =
                        (updatedBalances[newPaidByMemberId] ?: 0L) + newAmountPaise
                    newSplitsPaise.forEach { (mId, share) ->
                        updatedBalances[mId] = (updatedBalances[mId] ?: 0L) - share
                    }
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense correction." }
                }

                val beforeState = mapOf(
                    "title" to existingExpense.title,
                    "amount" to PaiseFormatter.formatInr(existingExpense.amountPaise),
                    "category" to existingExpense.category,
                    "paidBy" to (memberNames[existingExpense.paidByMemberId] ?: existingExpense.paidByMemberId),
                    "splitType" to existingExpense.splitType
                )
                val afterState = mapOf(
                    "title" to cleanTitle,
                    "amount" to PaiseFormatter.formatInr(newAmountPaise),
                    "category" to newCategory,
                    "paidBy" to (memberNames[newPaidByMemberId] ?: newPaidByMemberId),
                    "splitType" to newSplitType
                )

                tx.update(
                    expenseRef,
                    mapOf(
                        "title" to cleanTitle,
                        "category" to newCategory.take(40),
                        "amountPaise" to newAmountPaise,
                        "paidByMemberId" to newPaidByMemberId,
                        "splitType" to newSplitType,
                        "splitsPaise" to newSplitsPaise,
                        "notes" to newNotes.trim().take(300),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    groupRef,
                    mapOf(
                        "memberBalancesPaise" to updatedBalances,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = existingExpense.cycleId,
                        actionType = AuditActionType.EXPENSE_CORRECTED,
                        targetId = expenseId,
                        targetLabel = cleanTitle,
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = beforeState,
                        afterState = afterState,
                        memberUids = group.memberUids
                    )
                )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, expenseRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(
        groupId: String,
        expenseId: String,
        reason: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val expenseRef = groupRef.collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanReason = reason.trim().ifBlank { "Removed expense entry" }.take(300)
            val auditRef = groupRef.collection("audit_logs").document()

            trackWrite("TX_DELETE_EXPENSE", expenseRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val existingExpense = tx.get(expenseRef).toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Expense not found")
                if (existingExpense.deleted) return@runTransaction

                val memberNames = group.memberNamesMap()
                val updatedBalances = group.parsedMemberBalances().toMutableMap()
                if (existingExpense.cycleId == group.activeCycleId) {
                    updatedBalances[existingExpense.paidByMemberId] =
                        (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                    existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                        updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                    }
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense delete." }
                }

                tx.update(
                    expenseRef,
                    mapOf(
                        "deleted" to true,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    groupRef,
                    mapOf(
                        "memberBalancesPaise" to updatedBalances,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = existingExpense.cycleId,
                        actionType = AuditActionType.EXPENSE_DELETED,
                        targetId = expenseId,
                        targetLabel = existingExpense.title,
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = mapOf(
                            "title" to existingExpense.title,
                            "amount" to PaiseFormatter.formatInr(existingExpense.amountPaise),
                            "paidBy" to (memberNames[existingExpense.paidByMemberId] ?: existingExpense.paidByMemberId),
                            "status" to "ACTIVE"
                        ),
                        afterState = mapOf(
                            "title" to existingExpense.title,
                            "amount" to "₹0.00",
                            "status" to "DELETED"
                        ),
                        memberUids = group.memberUids
                    )
                )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, expenseRef.path)
            Result.failure(e)
        }
    }

    // --- Variable UPI Settlements & Duplicate Guard ---

    /**
     * Initiates a variable UPI or manual settlement in `PENDING_CONFIRMATION` state.
     * NEVER credits balances or marks `CONFIRMED` merely because `upi://pay` was opened.
     */
    suspend fun initiatePendingSettlement(
        groupId: String,
        fromMemberId: String,
        toMemberId: String,
        expectedAmountPaise: Long,
        actualPaidPaise: Long,
        paymentMethod: String,
        upiId: String,
        upiTxnId: String,
        note: String
    ): Result<String> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            require(actualPaidPaise > 0L) { "Actual paid amount must be greater than ₹0.00." }
            val variance = SettlementEngine.computeSettlementVariance(expectedAmountPaise, actualPaidPaise)
            val cleanTxnId = upiTxnId.trim().ifBlank { "PGU-${System.currentTimeMillis()}" }.take(120)

            val settlementRef = groupRef.collection("settlements").document()
            val auditRef = groupRef.collection("audit_logs").document()

            trackWrite("TX_INIT_SETTLEMENT", settlementRef.path, cleanTxnId) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                require(!SettlementEngine.isDuplicateTransaction(cleanTxnId, group.processedTransactions)) {
                    "Duplicate transaction ID '$cleanTxnId' already processed."
                }
                val memberNames = group.memberNamesMap()
                val fromName = memberNames[fromMemberId] ?: fromMemberId
                val toName = memberNames[toMemberId] ?: toMemberId

                val payload = mapOf(
                    "groupId" to groupId,
                    "cycleId" to group.activeCycleId,
                    "fromMemberId" to fromMemberId,
                    "toMemberId" to toMemberId,
                    "expectedAmountPaise" to expectedAmountPaise,
                    "actualPaidPaise" to actualPaidPaise,
                    "variancePaise" to variance.variancePaise,
                    "varianceType" to variance.varianceType.name,
                    "status" to SettlementStatus.PENDING_CONFIRMATION.name,
                    "paymentMethod" to paymentMethod,
                    "upiId" to upiId.trim().take(120),
                    "upiTxnId" to cleanTxnId,
                    "note" to note.trim().take(240),
                    "initiatedBy" to uid,
                    "memberUids" to group.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                tx.set(settlementRef, payload)
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = group.activeCycleId,
                        actionType = AuditActionType.SETTLEMENT_INITIATED,
                        targetId = settlementRef.id,
                        targetLabel = "$fromName → $toName",
                        actorId = uid,
                        actorName = actorName,
                        reason = if (paymentMethod == "UPI") "UPI intent launched (awaiting confirmation)" else "Manual settlement logged (awaiting confirmation)",
                        beforeState = mapOf("status" to "NONE"),
                        afterState = mapOf(
                            "status" to SettlementStatus.PENDING_CONFIRMATION.name,
                            "expected" to PaiseFormatter.formatInr(expectedAmountPaise),
                            "actualPaid" to PaiseFormatter.formatInr(actualPaidPaise),
                            "variance" to variance.varianceType.name,
                            "upiTxnId" to cleanTxnId
                        ),
                        memberUids = group.memberUids
                    )
                )
                }.await()
            }

            Result.success(settlementRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${groupRef.path}/settlements")
            Result.failure(e)
        }
    }

    /**
     * Atomically transitions a `PENDING_CONFIRMATION` settlement to `CONFIRMED`,
     * preventing duplicate credit via `group.processedTransactions` + `upiTxnId`,
     * updating ledger balances, and appending immutable audit + chat records.
     */
    suspend fun confirmSettlement(
        groupId: String,
        settlementId: String,
        confirmedActualPaidPaise: Long? = null,
        confirmationNote: String = ""
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val settlementRef = groupRef.collection("settlements").document(settlementId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            trackWrite("TX_CONFIRM_SETTLEMENT", settlementRef.path, settlementId) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                val settlement = tx.get(settlementRef).toObject(PanguSettlement::class.java)
                    ?: throw IllegalStateException("Settlement not found")

                require(settlement.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION) {
                    "Settlement is already ${settlement.status}."
                }
                require(!SettlementEngine.isDuplicateTransaction(settlement.upiTxnId, group.processedTransactions)) {
                    "Transaction ${settlement.upiTxnId} was already credited."
                }

                val finalPaid = confirmedActualPaidPaise ?: settlement.actualPaidPaise
                require(finalPaid > 0L) { "Confirmed amount must be positive." }
                val variance = SettlementEngine.computeSettlementVariance(settlement.expectedAmountPaise, finalPaid)

                val updatedBalances = group.parsedMemberBalances().toMutableMap()
                if (settlement.cycleId == group.activeCycleId) {
                    updatedBalances[settlement.fromMemberId] =
                        (updatedBalances[settlement.fromMemberId] ?: 0L) + finalPaid
                    updatedBalances[settlement.toMemberId] =
                        (updatedBalances[settlement.toMemberId] ?: 0L) - finalPaid
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed during settlement confirmation." }
                }

                val updatedProcessed = (group.processedTransactions + settlement.upiTxnId).distinct()
                val memberNames = group.memberNamesMap()
                val fromName = memberNames[settlement.fromMemberId] ?: settlement.fromMemberId
                val toName = memberNames[settlement.toMemberId] ?: settlement.toMemberId
                val finalNote = confirmationNote.trim().ifBlank { settlement.note }.take(240)

                tx.update(
                    settlementRef,
                    mapOf(
                        "status" to SettlementStatus.CONFIRMED.name,
                        "confirmedBy" to uid,
                        "actualPaidPaise" to finalPaid,
                        "variancePaise" to variance.variancePaise,
                        "varianceType" to variance.varianceType.name,
                        "note" to finalNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    groupRef,
                    mapOf(
                        "memberBalancesPaise" to updatedBalances,
                        "processedTransactions" to updatedProcessed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = settlement.cycleId,
                        actionType = AuditActionType.SETTLEMENT_CONFIRMED,
                        targetId = settlementId,
                        targetLabel = "$fromName → $toName",
                        actorId = uid,
                        actorName = actorName,
                        reason = finalNote.ifBlank { "Confirmed settlement receipt (${variance.varianceType.name})" },
                        beforeState = mapOf(
                            "status" to settlement.status,
                            "actualPaid" to PaiseFormatter.formatInr(settlement.actualPaidPaise),
                            "variance" to settlement.varianceType
                        ),
                        afterState = mapOf(
                            "status" to SettlementStatus.CONFIRMED.name,
                            "actualPaid" to PaiseFormatter.formatInr(finalPaid),
                            "variance" to variance.varianceType.name,
                            "upiTxnId" to settlement.upiTxnId
                        ),
                        memberUids = group.memberUids
                    )
                )
                tx.set(
                    msgRef,
                    mapOf(
                        "groupId" to groupId,
                        "cycleId" to settlement.cycleId,
                        "type" to "SETTLEMENT_UPDATE",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to "Confirmed ${PaiseFormatter.formatInr(finalPaid)} from $fromName to $toName — ${variance.previewBannerText}",
                        "metadata" to mapOf(
                            "settlementId" to settlementId,
                            "varianceType" to variance.varianceType.name,
                            "upiTxnId" to settlement.upiTxnId
                        ),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                }.await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, settlementRef.path)
            Result.failure(e)
        }
    }

    /**
     * All-member correction of an existing settlement's paid amount or note.
     */
    suspend fun correctSettlement(
        groupId: String,
        settlementId: String,
        newActualPaidPaise: Long,
        reason: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val settlementRef = groupRef.collection("settlements").document(settlementId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanReason = reason.trim()
            require(cleanReason.isNotEmpty() && cleanReason.length <= 300) { "Reason is required." }
            require(newActualPaidPaise > 0L) { "Amount must be positive." }
            val auditRef = groupRef.collection("audit_logs").document()

            trackWrite("TX_CORRECT_SETTLEMENT", settlementRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                val settlement = tx.get(settlementRef).toObject(PanguSettlement::class.java)
                    ?: throw IllegalStateException("Settlement not found")
                require(settlement.parsedStatus() != SettlementStatus.CANCELLED) { "Cannot edit a cancelled settlement." }

                val variance = SettlementEngine.computeSettlementVariance(settlement.expectedAmountPaise, newActualPaidPaise)
                val updatedBalances = group.parsedMemberBalances().toMutableMap()

                if (settlement.parsedStatus() == SettlementStatus.CONFIRMED && settlement.cycleId == group.activeCycleId) {
                    val delta = newActualPaidPaise - settlement.actualPaidPaise
                    updatedBalances[settlement.fromMemberId] = (updatedBalances[settlement.fromMemberId] ?: 0L) + delta
                    updatedBalances[settlement.toMemberId] = (updatedBalances[settlement.toMemberId] ?: 0L) - delta
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after settlement correction." }
                }

                val memberNames = group.memberNamesMap()
                val label = "${memberNames[settlement.fromMemberId] ?: settlement.fromMemberId} → ${memberNames[settlement.toMemberId] ?: settlement.toMemberId}"

                tx.update(
                    settlementRef,
                    mapOf(
                        "actualPaidPaise" to newActualPaidPaise,
                        "variancePaise" to variance.variancePaise,
                        "varianceType" to variance.varianceType.name,
                        "note" to cleanReason.take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    groupRef,
                    mapOf(
                        "memberBalancesPaise" to updatedBalances,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = settlement.cycleId,
                        actionType = AuditActionType.SETTLEMENT_UPDATED,
                        targetId = settlementId,
                        targetLabel = label,
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = mapOf(
                            "actualPaid" to PaiseFormatter.formatInr(settlement.actualPaidPaise),
                            "variance" to settlement.varianceType,
                            "status" to settlement.status
                        ),
                        afterState = mapOf(
                            "actualPaid" to PaiseFormatter.formatInr(newActualPaidPaise),
                            "variance" to variance.varianceType.name,
                            "status" to settlement.status
                        ),
                        memberUids = group.memberUids
                    )
                )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, settlementRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingSettlement(
        groupId: String,
        settlementId: String,
        reason: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val settlementRef = groupRef.collection("settlements").document(settlementId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanReason = reason.trim().ifBlank { "Cancelled pending UPI settlement" }.take(240)
            val auditRef = groupRef.collection("audit_logs").document()

            trackWrite("TX_CANCEL_SETTLEMENT", settlementRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                val settlement = tx.get(settlementRef).toObject(PanguSettlement::class.java)
                    ?: throw IllegalStateException("Settlement not found")
                require(settlement.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION) {
                    "Only pending settlements can be cancelled."
                }
                val memberNames = group.memberNamesMap()
                val label = "${memberNames[settlement.fromMemberId] ?: settlement.fromMemberId} → ${memberNames[settlement.toMemberId] ?: settlement.toMemberId}"

                tx.update(
                    settlementRef,
                    mapOf(
                        "status" to SettlementStatus.CANCELLED.name,
                        "note" to cleanReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = settlement.cycleId,
                        actionType = AuditActionType.SETTLEMENT_UPDATED,
                        targetId = settlementId,
                        targetLabel = label,
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = mapOf("status" to SettlementStatus.PENDING_CONFIRMATION.name),
                        afterState = mapOf("status" to SettlementStatus.CANCELLED.name),
                        memberUids = group.memberUids
                    )
                )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, settlementRef.path)
            Result.failure(e)
        }
    }

    // --- Monthly Accounting Carry-Forward Rollover (Atomic Transaction) ---

    suspend fun closeMonthAndCarryForward(
        groupId: String,
        cycleId: String,
        expenses: List<PanguExpense>,
        settlements: List<PanguSettlement>,
        isAutoRollover: Boolean = false
    ): Result<MonthlyCycleSummary> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val computedSummary = trackWrite("TX_MONTHLY_ROLLOVER", groupRef.path, cycleId) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                require(group.activeCycleId == cycleId) {
                    "Cycle $cycleId is no longer the active cycle (${group.activeCycleId})."
                }
                require(cycleId !in group.closedCycles) { "Cycle $cycleId is already closed." }

                val memberIds = group.members.keys
                val openingBalances = group.parsedOpeningBalances(cycleId)

                val summary = MonthlyRolloverManager.computeCycleSummary(
                    cycleId = cycleId,
                    memberIds = memberIds,
                    openingBalancesPaise = openingBalances,
                    expenses = expenses.map { it.toLedgerEntry() },
                    settlements = settlements.map { it.toLedgerEntry() }
                )

                val memberNames = group.memberNamesMap()
                val updatedOpeningsByCycle = group.openingBalancesByCycle
                    .mapValues { (_, map) -> map.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L } }
                    .toMutableMap()
                updatedOpeningsByCycle[summary.nextCycleId] = summary.carryForwardBalancesPaise

                val updatedClosedCycles = (group.closedCycles + cycleId).distinct()
                val carryForwardBody = MonthlyRolloverManager.buildCarryForwardSummaryBody(summary, memberNames)

                val beforeState = buildMap {
                    put("activeCycleId", cycleId)
                    put("openingSum", PaiseFormatter.formatInr(summary.openingZeroSumPaise))
                    put("totalSpend", PaiseFormatter.formatInr(summary.totalSpendPaise))
                }
                val afterState = buildMap {
                    put("activeCycleId", summary.nextCycleId)
                    put("closedCycle", cycleId)
                    put("closingSum", PaiseFormatter.formatInr(summary.closingZeroSumPaise))
                    summary.carryForwardBalancesPaise.forEach { (mId, bal) ->
                        val name = memberNames[mId] ?: mId
                        put("carry_$name", PaiseFormatter.formatInr(bal, showPlusSign = true))
                    }
                }

                tx.update(
                    groupRef,
                    mapOf(
                        "activeCycleId" to summary.nextCycleId,
                        "closedCycles" to updatedClosedCycles,
                        "openingBalancesByCycle" to updatedOpeningsByCycle,
                        "memberBalancesPaise" to summary.closingBalancesPaise,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    msgRef,
                    mapOf(
                        "groupId" to groupId,
                        "cycleId" to summary.nextCycleId,
                        "type" to "CARRY_FORWARD",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to carryForwardBody,
                        "metadata" to mapOf(
                            "fromCycle" to cycleId,
                            "toCycle" to summary.nextCycleId,
                            "carriedMembers" to summary.carryForwardBalancesPaise.size.toString(),
                            "zeroSum" to "₹0.00"
                        ),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    buildAuditPayload(
                        groupId = groupId,
                        cycleId = cycleId,
                        actionType = AuditActionType.MONTHLY_ROLLOVER,
                        targetId = cycleId,
                        targetLabel = "${MonthlyRolloverManager.formatCycleLabel(cycleId)} → ${MonthlyRolloverManager.formatCycleLabel(summary.nextCycleId)}",
                        actorId = uid,
                        actorName = actorName,
                        reason = if (isAutoRollover) {
                            "Automatic month-end rollover on new calendar cycle"
                        } else {
                            "Manual Close Month & Carry Forward executed"
                        },
                        beforeState = beforeState,
                        afterState = afterState,
                        memberUids = group.memberUids
                    )
                )
                summary
                }.await()
            }

            Result.success(computedSummary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    // --- Group Chat ---

    suspend fun sendChatMessage(
        groupId: String,
        body: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanBody = body.trim()
            require(cleanBody.isNotEmpty() && cleanBody.length <= 1500) { "Message cannot be empty." }

            val group = groupRef.get().await().toObject(PanguGroup::class.java)
                ?: throw IllegalStateException("Group not found")
            val msgRef = groupRef.collection("messages").document()
            msgRef.set(
                mapOf(
                    "groupId" to groupId,
                    "cycleId" to group.activeCycleId,
                    "type" to "TEXT",
                    "senderId" to uid,
                    "senderName" to actorName,
                    "body" to cleanBody,
                    "memberUids" to group.memberUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${groupRef.path}/messages")
            Result.failure(e)
        }
    }

    private fun buildAuditPayload(
        groupId: String,
        cycleId: String,
        actionType: String,
        targetId: String,
        targetLabel: String,
        actorId: String,
        actorName: String,
        reason: String,
        beforeState: Map<String, String>,
        afterState: Map<String, String>,
        memberUids: List<String>
    ): Map<String, Any> = mapOf(
        "groupId" to groupId,
        "cycleId" to cycleId,
        "actionType" to actionType,
        "targetId" to targetId.take(128),
        "targetLabel" to targetLabel.take(160),
        "actorId" to actorId,
        "actorName" to actorName.take(80),
        "reason" to reason.take(300),
        "beforeState" to beforeState,
        "afterState" to afterState,
        "memberUids" to memberUids,
        "timestamp" to FieldValue.serverTimestamp()
    )

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private suspend fun <T> trackWrite(
        operation: String,
        path: String,
        successDetail: String = "",
        block: suspend () -> T
    ): T {
        val writeId = PanguDiagnosticsTracker.recordWriteStart(operation, path)
        return try {
            val result = block()
            PanguDiagnosticsTracker.recordWriteResult(writeId, true, successDetail)
            result
        } catch (e: Exception) {
            PanguDiagnosticsTracker.recordWriteResult(writeId, false, e.message ?: "Failed")
            throw e
        }
    }
}
