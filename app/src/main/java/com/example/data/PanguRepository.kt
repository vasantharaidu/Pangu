package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.model.ActivityAuditLog
import com.example.data.model.AuditActionType
import com.example.data.model.GroupMember
import com.example.data.model.GroupMessage
import com.example.data.model.PanguExpense
import com.example.data.model.PanguExpenseChangeRequest
import com.example.data.model.PanguGroup
import com.example.data.model.PanguLedgerAdjustment
import com.example.data.model.PanguSettlement
import com.example.data.model.PremiumRequest
import com.example.data.model.UserProfile
import com.example.notifications.PanguSettlementReminderDispatcher
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PaiseFormatter
import com.example.domain.accounting.SettlementEngine
import com.example.data.model.RolloverRevertRequest
import com.example.domain.accounting.SettlementStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import java.util.concurrent.ConcurrentHashMap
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
import org.json.JSONObject
import java.util.UUID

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

    private val attemptedBackfills = ConcurrentHashMap.newKeySet<String>()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun resolveAuthEmail(user: FirebaseUser?): String =
        resolveUserEmail(
            primaryEmail = user?.email,
            providerEmails = user?.providerData?.map { it.email }.orEmpty()
        )

    private fun currentActorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: resolveAuthEmail(auth.currentUser).takeIf { it.isNotBlank() }?.substringBefore("@")
            ?: "Member"

    private fun expenseMemberDeltas(
        amountPaise: Long,
        paidByMemberId: String,
        splitsPaise: Map<String, Long>
    ): Map<String, Long> {
        val deltas = mutableMapOf<String, Long>()
        deltas[paidByMemberId] = (deltas[paidByMemberId] ?: 0L) + amountPaise
        splitsPaise.forEach { (memberId, share) ->
            deltas[memberId] = (deltas[memberId] ?: 0L) - share
        }
        val normalized = deltas.filterValues { it != 0L }
        require(normalized.values.sum() == 0L) { "Expense adjustment must satisfy zero-sum invariant." }
        return normalized
    }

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
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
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
            val resolvedEmail = resolveUserEmail(
                primaryEmail = email,
                providerEmails = listOf(resolveAuthEmail(auth.currentUser))
            ).takeIf { it.isNotBlank() }?.take(160)
            val loginEmail = resolvedEmail
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "Pangu Member" }.take(80),
                    "email" to (loginEmail ?: "member@pangu.app"),
                    "phone" to "",
                    "upiId" to "",
                    "notificationsEnabled" to true,
                    "quietStartHour" to 22,
                    "quietEndHour" to 8,
                    "selectedTheme" to "LIQUID_GLASS",
                    "selectedLayout" to "PILL_MODERN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (loginEmail != null && snap.getString("email") != loginEmail) {
                // Firebase Authentication is the source of truth for the signed-in
                // account email. Sync only this user's own profile; never replace it
                // with the placeholder used by older app versions.
                docRef.update(
                    mapOf(
                        "email" to loginEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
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
                val email = resolveAuthEmail(auth.currentUser).ifBlank { "member@pangu.app" }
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

    suspend fun updateUserPhoto(photoDataUrl: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val clean = photoDataUrl.trim()
        if (clean.isNotEmpty()) {
            val validPrefix = clean.startsWith("data:image/jpeg;base64,") ||
                clean.startsWith("data:image/png;base64,") ||
                clean.startsWith("data:image/webp;base64,")
            if (!validPrefix || clean.length > 20_000) {
                return Result.failure(IllegalArgumentException("Photo must be a small JPEG/PNG image."))
            }
        }
        val docRef = db.collection("users").document(uid)
        return try {
            trackWrite("updateUserPhoto", docRef.path) {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    val email = resolveAuthEmail(user).ifBlank { "member@pangu.app" }.take(160)
                    val displayName = user.displayName?.ifBlank { "Pangu Member" }?.take(80) ?: "Pangu Member"
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to displayName,
                            "email" to email,
                            "phone" to "",
                            "upiId" to "",
                            "photoDataUrl" to clean,
                            "notificationsEnabled" to true,
                            "quietStartHour" to 22,
                            "quietEndHour" to 8,
                            "selectedTheme" to "LIQUID_GLASS",
                            "selectedLayout" to "PILL_MODERN",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.update(
                        mapOf(
                            "photoDataUrl" to clean,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            // Best-effort sync of the updated profile photo into every group where this user belongs.
            syncMemberPhotoAcrossGroups(uid, clean)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun isValidAvatarDataUrl(clean: String): Boolean {
        if (clean.isEmpty()) return true
        val validPrefix = clean.startsWith("data:image/jpeg;base64,") ||
            clean.startsWith("data:image/png;base64,") ||
            clean.startsWith("data:image/webp;base64,")
        return validPrefix && clean.length <= 20_000
    }

    private suspend fun syncMemberPhotoAcrossGroups(uid: String, photoDataUrl: String) {
        val clean = photoDataUrl.trim()
        if (!isValidAvatarDataUrl(clean)) return
        runCatching {
            val snap = db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            snap.documents.forEach { doc ->
                syncMemberPhotoForDoc(doc.id, uid, clean)
            }
        }
    }

    suspend fun syncMemberPhotoInGroup(groupId: String, photoDataUrl: String) {
        val uid = auth.currentUser?.uid ?: return
        val clean = photoDataUrl.trim()
        if (!isValidAvatarDataUrl(clean)) return
        runCatching {
            syncMemberPhotoForDoc(groupId, uid, clean)
        }
    }

    private suspend fun syncMemberPhotoForDoc(groupId: String, uid: String, cleanPhoto: String) {
        val groupRef = db.collection("groups").document(groupId)
        db.runTransaction { tx ->
            val group = tx.get(groupRef).toObject(PanguGroup::class.java) ?: return@runTransaction
            if (group.archived) return@runTransaction
            val matchingEntry = group.members.entries.firstOrNull { (_, raw) ->
                (raw["uid"] as? String) == uid
            } ?: return@runTransaction
            val currentPhoto = (matchingEntry.value["photoDataUrl"] as? String)?.trim().orEmpty()
            if (currentPhoto == cleanPhoto) return@runTransaction
            val updatedMembers = group.members.toMutableMap()
            val updatedMember = matchingEntry.value.toMutableMap()
            updatedMember["photoDataUrl"] = cleanPhoto
            updatedMembers[matchingEntry.key] = updatedMember
            tx.update(
                groupRef,
                mapOf(
                    "members" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
    }

    /**
     * Submits genuinely anonymous feedback: stores NO userId, email, or displayName.
     */
    suspend fun submitAnonymousFeedback(
        category: String,
        message: String,
        rating: Int? = null,
        appVersion: String
    ): Result<Unit> {
        requireUserId()
        val allowed = setOf("Bug", "Feature Idea", "Good", "Other")
        val cleanCategory = if (category in allowed) category else "Other"
        val cleanMessage = message.trim().take(1000)
        if (cleanMessage.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter your feedback first."))
        }
        val docRef = db.collection("anonymous_feedback").document(UUID.randomUUID().toString())
        val payload = mutableMapOf<String, Any>(
            "category" to cleanCategory,
            "message" to cleanMessage,
            "platform" to "ANDROID",
            "appVersion" to appVersion.ifBlank { "1.0.62" }.take(40),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (rating != null && rating in 1..5) {
            payload["rating"] = rating
        }
        return try {
            trackWrite("submitAnonymousFeedback", docRef.path) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupPhoto(groupId: String, photoDataUrl: String): Result<Unit> {
        requireUserId()
        val clean = photoDataUrl.trim()
        if (clean.isNotEmpty()) {
            val validPrefix = clean.startsWith("data:image/jpeg;base64,") ||
                clean.startsWith("data:image/png;base64,") ||
                clean.startsWith("data:image/webp;base64,")
            if (!validPrefix || clean.length > 20_000) {
                return Result.failure(IllegalArgumentException("Group photo must be a small JPEG/PNG image."))
            }
        }
        val docRef = db.collection("groups").document(groupId)
        return try {
            trackWrite("updateGroupPhoto", docRef.path) {
                docRef.update(
                    mapOf(
                        "photoDataUrl" to clean,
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

    // --- Premium Requests & Owner Admin (Testing / Owner-Approval Flow) ---

    fun observeMyPremiumRequest(userId: String): Flow<PremiumRequest?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user premium request read." }
        emitAll(
            db.collection("premium_requests").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PremiumRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
        )
    }

    suspend fun submitPremiumRequest(
        displayName: String,
        email: String,
        note: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("premium_requests").document(uid)
        return try {
            val safeName = displayName.trim().ifBlank { "Pangu Member" }.take(80)
            val safeEmail = resolveUserEmail(email, listOf(resolveAuthEmail(auth.currentUser)))
                .ifBlank { "member@pangu.app" }
                .take(160)
            val safeNote = note.trim().take(300)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "note" to safeNote,
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "note" to safeNote,
                        "status" to "PENDING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeAllPremiumRequests(): Flow<List<PremiumRequest>> = flow {
        val user = auth.currentUser ?: run { emit(emptyList()); return@flow }
        if (!UserProfile.isOwnerEmail(resolveAuthEmail(user))) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("premium_requests")
                .snapshots()
                .map { qs ->
                    qs.documents.mapNotNull { doc ->
                        doc.toObject(PremiumRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.sortedWith(
                        compareBy<PremiumRequest> {
                            when (it.status) {
                                "PENDING" -> 0
                                "APPROVED" -> 1
                                "REJECTED" -> 2
                                else -> 3
                            }
                        }.thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    )
                }
        )
    }

    fun observeAllUsersForOwner(): Flow<List<UserProfile>> = flow {
        val user = auth.currentUser ?: run { emit(emptyList()); return@flow }
        if (!UserProfile.isOwnerEmail(resolveAuthEmail(user))) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users")
                .snapshots()
                .map { qs ->
                    qs.documents.mapNotNull { doc ->
                        doc.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.sortedBy { it.displayName.lowercase() }
                }
        )
    }

    suspend fun reviewPremiumRequest(
        targetUserId: String,
        status: String,
        approveDays: Int? = 90,
        isFounder: Boolean = false,
        adminNote: String = "",
        startsAt: Timestamp? = null,
        customExpiresAt: Timestamp? = null
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!UserProfile.isOwnerEmail(resolveAuthEmail(user))) {
            return Result.failure(SecurityException("Owner access required."))
        }
        return try {
            val reqRef = db.collection("premium_requests").document(targetUserId)
            val userRef = db.collection("users").document(targetUserId)
            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to status,
                    "adminNote" to adminNote.trim().take(300),
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            when (status) {
                "APPROVED" -> {
                    val effectiveStart = if (isFounder) null else (startsAt ?: Timestamp.now())
                    val expiresAt = when {
                        isFounder -> null
                        customExpiresAt != null -> customExpiresAt
                        approveDays == null -> null
                        else -> Timestamp(
                            java.util.Date(
                                (effectiveStart?.toDate()?.time ?: System.currentTimeMillis()) +
                                    approveDays.toLong() * 86_400_000L
                            )
                        )
                    }
                    batch.update(
                        userRef,
                        mapOf(
                            "planTier" to "PREMIUM",
                            "planStatus" to if (isFounder || expiresAt == null) "LIFETIME" else "ACTIVE",
                            "planSource" to if (isFounder) "OWNER_FOUNDER" else "OWNER_BETA",
                            "isFounder" to isFounder,
                            "planStartsAt" to effectiveStart,
                            "planExpiresAt" to expiresAt,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                "REVOKED" -> {
                    batch.update(
                        userRef,
                        mapOf(
                            "planTier" to "FREE",
                            "planStatus" to "ACTIVE",
                            "planSource" to "OWNER_REVOKED",
                            "isFounder" to false,
                            "planStartsAt" to null,
                            "planExpiresAt" to null,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "premium_requests/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun updateUserPlanByOwner(
        targetUserId: String,
        tier: String,
        status: String,
        isFounder: Boolean,
        expiresAt: Timestamp?,
        startsAt: Timestamp? = null
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!UserProfile.isOwnerEmail(resolveAuthEmail(user))) {
            return Result.failure(SecurityException("Owner access required."))
        }
        val userRef = db.collection("users").document(targetUserId)
        return try {
            val source = when {
                tier != "PREMIUM" -> "OWNER_REVOKED"
                isFounder -> "OWNER_FOUNDER"
                else -> "OWNER_BETA"
            }
            userRef.update(
                mapOf(
                    "planTier" to tier,
                    "planStatus" to status,
                    "planSource" to source,
                    "isFounder" to isFounder,
                    "planStartsAt" to if (tier != "PREMIUM" || isFounder) null else startsAt,
                    "planExpiresAt" to expiresAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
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
                    val groups = snapshot.toObjects(PanguGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filterNot { it.archived }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

                    // Linking is a separate, best-effort operation: never let a denied
                    // roster claim prevent Home, Groups, or Activity from loading.
                    val currentUser = auth.currentUser
                    val authEmail = currentUser?.let(::resolveAuthEmail)
                        ?.let(::normalizeMemberEmail)
                        .orEmpty()
                    val isVerified = currentUser?.isEmailVerified == true
                    if (authEmail.isNotBlank()) {
                        groups.forEach { group ->
                            val members = group.parsedMembers()
                            val hasMatchingManualMember = isVerified && members.any { member ->
                                member.active && member.uid.isBlank() &&
                                    normalizeMemberEmail(member.email) == authEmail
                            }
                            val ownMemberMissingEmail = members.any { member ->
                                member.active && member.uid == uid &&
                                    isMissingOrPlaceholderEmail(member.email)
                            }
                            if (hasMatchingManualMember || ownMemberMissingEmail) {
                                val key = "${group.id}:$uid:$authEmail:$isVerified"
                                if (attemptedBackfills.add(key)) {
                                    runCatching {
                                        backfillAndLinkVerifiedMember(group.id, uid, authEmail)
                                    }.onFailure { error ->
                                        attemptedBackfills.remove(key)
                                        Log.w("PanguRepository", "Member email backfill deferred for group ${group.id}: ${error.message}")
                                    }
                                }
                            }
                        }
                    }
                    groups
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, "groups", error)
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, "groups")
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    suspend fun getGroupsOnce(userId: String): List<PanguGroup> {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user group list." }
        val snapshot = db.collection("groups")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
        return snapshot.toObjects(PanguGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .filterNot { it.archived }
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
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
                    logStreamErrorIfAuthenticated(error, uid, OperationType.GET, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    /**
     * Forces a fresh fetch from Cloud Firestore servers (bypassing offline disk cache)
     * so persistent local cache and active snapshot listeners immediately match Web/other devices.
     */
    suspend fun syncGroupFromServer(groupId: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            groupRef.get(Source.SERVER).await()
            groupRef.collection("expenses").get(Source.SERVER).await()
            groupRef.collection("settlements").get(Source.SERVER).await()
            groupRef.collection("adjustments").get(Source.SERVER).await()
            groupRef.collection("messages").get(Source.SERVER).await()
            groupRef.collection("audit_logs").get(Source.SERVER).await()
            groupRef.collection("expense_change_requests").get(Source.SERVER).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PanguRepository", "Server sync skipped/failed for group $groupId: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Forces a fresh fetch of the signed-in user's profile and group list from Cloud Firestore
     * servers so pull-to-refresh updates the home, groups, activity, and profile screens.
     */
    suspend fun syncGroupsFromServer(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).get(Source.SERVER).await()
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .get(Source.SERVER)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PanguRepository", "Server groups refresh skipped/failed: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeExpenses(groupId: String, userId: String): Flow<List<PanguExpense>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/expenses"
        val listenerKey = "expenses:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("expenses")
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
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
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
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeAdjustments(groupId: String, userId: String): Flow<List<PanguLedgerAdjustment>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/adjustments"
        val listenerKey = "adjustments:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("adjustments")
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
                    snap.toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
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
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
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
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
                .onCompletion { PanguDiagnosticsTracker.onListenerClosed(listenerKey) }
        )
    }

    fun observeExpenseChangeRequests(groupId: String, userId: String): Flow<List<PanguExpenseChangeRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups/$groupId/expense_change_requests"
        val listenerKey = "expense_change_requests:$groupId"
        emitAll(
            db.collection("groups").document(groupId).collection("expense_change_requests")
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
                    snap.toObjects(PanguExpenseChangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    PanguDiagnosticsTracker.onListenerError(listenerKey, path, error)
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
                    observeGroupAuditLogs(group.id, userId)
                        .map { logs -> logs.map { log -> group to log } }
                        .catch { emit(emptyList()) }
                }
                combine(perGroupFlows) { arrays ->
                    arrays.flatMap { it }
                        .sortedByDescending { (_, log) -> log.timestamp ?: Timestamp(0, 0) }
                }
            }
        }

    /**
     * Combines chat messages across all groups so incoming remote messages can trigger
     * real-time Android notifications and in-app alerts.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllMessages(userId: String): Flow<List<Pair<PanguGroup, GroupMessage>>> =
        observeGroups(userId).flatMapLatest { groups ->
            if (groups.isEmpty()) {
                flowOf(emptyList())
            } else {
                val perGroupFlows = groups.map { group ->
                    observeMessages(group.id, userId)
                        .map { msgs -> msgs.map { msg -> group to msg } }
                        .catch { emit(emptyList()) }
                }
                combine(perGroupFlows) { arrays ->
                    arrays.flatMap { it }
                        .sortedByDescending { (_, msg) -> msg.createdAt ?: Timestamp(0, 0) }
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
                    observeSettlements(group.id, userId)
                        .map { settlements ->
                            settlements
                                .filter { it.parsedStatus() == SettlementStatus.PENDING_CONFIRMATION }
                                .map { group to it }
                        }
                        .catch { emit(emptyList()) }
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
        initialCycleId: String = MonthlyRolloverManager.currentCycleId(),
        currency: String = "INR"
    ): Result<String> {
        var docPath = "groups"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "Group name must be 1-80 characters." }

            val groupRef = db.collection("groups").document()
            docPath = groupRef.path

            val creatorPhoto = runCatching {
                db.collection("users").document(uid).get().await().getString("photoDataUrl").orEmpty().trim()
            }.getOrDefault("").takeIf { isValidAvatarDataUrl(it) }.orEmpty()

            val selfMember = GroupMember(
                memberId = uid,
                name = currentActorName(),
                phone = selfPhone.trim(),
                upiId = selfUpiId.trim(),
                email = normalizeMemberEmail(resolveAuthEmail(auth.currentUser)),
                uid = uid,
                active = true,
                photoDataUrl = creatorPhoto
            )

            val membersMap = linkedMapOf<String, Map<String, Any>>()
            membersMap[selfMember.memberId] = selfMember.toMap()
            val balancesMap = linkedMapOf<String, Long>()
            balancesMap[selfMember.memberId] = 0L

            additionalMembers.forEach { m ->
                validateMemberContacts(membersMap, m.email, m.phone, allowBlankEmail = true)
                val cleanId = m.memberId.ifBlank { "mem_${UUID.randomUUID().toString().take(8)}" }
                val cleanMember = m.copy(memberId = cleanId, name = m.name.trim().ifBlank { "Member" }, phone = m.phone.trim(), email = normalizeMemberEmail(m.email), upiId = m.upiId.trim())
                membersMap[cleanId] = cleanMember.toMap()
                balancesMap[cleanId] = 0L
            }

            val payload = mapOf(
                "name" to cleanName,
                "description" to description.trim().take(240),
                "currency" to com.example.domain.accounting.PanguCurrency.fromCode(currency).code,
                "createdBy" to uid,
                "memberUids" to listOf(uid),
                "activeMemberIds" to membersMap.keys.toList(),
                "memberEmails" to buildMemberIdentityIndex(membersMap).keys.sorted(),
                "memberIdentityByEmail" to buildMemberIdentityIndex(membersMap),
                "archived" to false,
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

    suspend fun updateGroupCurrency(groupId: String, currencyCode: String): Result<Unit> {
        val safeCode = com.example.domain.accounting.PanguCurrency.fromCode(currencyCode).code
        val docRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "currency" to safeCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun normalizeMemberEmail(value: String): String = value.trim().lowercase()

    private fun isMissingOrPlaceholderEmail(value: String): Boolean {
        val clean = normalizeMemberEmail(value)
        return clean.isBlank() || clean == "member@pangu.app"
    }

    private fun buildMemberIdentityIndex(members: Map<String, Map<String, Any>>): Map<String, Map<String, Any>> =
        buildMap {
            members.forEach { (memberId, raw) ->
                val member = GroupMember.fromRawMap(memberId, raw)
                val enteredEmail = member.email.trim().take(160)
                val normalizedEmail = normalizeMemberEmail(enteredEmail)
                if (member.active && normalizedEmail.isNotBlank()) {
                    val identity = mapOf("memberId" to memberId, "uid" to member.uid)
                    // Store one canonical lowercase key per active member. Firestore
                    // rules normalize verified auth emails before lookup, so a second
                    // exact-case alias is redundant and can exceed the 50-member index limit.
                    put(normalizedEmail, identity)
                }
            }
        }

    /**
     * Claims the invited manual-member record using the currently signed-in, verified email.
     * This direct group lookup is required because invited users are not in memberUids yet,
     * so observeGroups() cannot discover the group before the claim.
     */
    /**
     * Permanent, reusable group link. The random Firestore document ID is the join key;
     * joining is performed with a narrowly-scoped Firestore update, not Cloud Functions.
     */
    suspend fun createSecureGroupInvite(groupId: String): Result<String> {
        if (auth.currentUser == null) {
            return Result.failure(IllegalStateException("Sign in before sharing a group."))
        }
        if (groupId.isBlank() || !groupId.matches(Regex("^[A-Za-z0-9_-]{1,128}$"))) {
            return Result.failure(IllegalArgumentException("Invalid group."))
        }
        return Result.success(
            "https://gen-lang-client-0094084672.web.app/join?groupId=$groupId"
        )
    }

    suspend fun claimSecureGroupInvite(
        groupId: String,
        inviteToken: String,
        name: String,
        phone: String
    ): Result<String> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in before accepting an invite."))
        return try {
            user.reload().await()
            if (!user.isEmailVerified || user.email.isNullOrBlank()) {
                throw IllegalStateException("Verify your email address before accepting this invitation.")
            }
            user.getIdToken(true).await()
            val response = FirebaseFunctions.getInstance("asia-south1")
                .getHttpsCallable("claimGroupInvite")
                .call(mapOf(
                    "groupId" to groupId,
                    "inviteToken" to inviteToken,
                    "name" to name.trim(),
                    "phone" to phone.trim()
                ))
                .await()
            val payload = response.data as? Map<*, *>
                ?: throw IllegalStateException("The invite service returned an invalid response.")
            val memberId = payload["memberId"] as? String
                ?: throw IllegalStateException("The invite service did not confirm group membership.")
            Result.success(memberId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun claimInvitedGroup(groupId: String): Result<Boolean> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in before joining a group."))
        if (groupId.isBlank() || !groupId.matches(Regex("^[A-Za-z0-9_-]{1,128}$"))) {
            return Result.failure(IllegalArgumentException("Invalid group link."))
        }
        val uid = user.uid
        val groupRef = db.collection("groups").document(groupId)
        return try {
            // Refresh Firebase Auth state best-effort so cached token lag doesn't break valid joins,
            // while avoiding hard failures during transient network blips.
            runCatching { user.reload().await() }
            val refreshedUser = auth.currentUser ?: user
            runCatching { refreshedUser.getIdToken(true).await() }

            val authEmail = resolveAuthEmail(refreshedUser)
            val exactAuthEmail = if (refreshedUser.isEmailVerified) {
                authEmail.take(160)
            } else ""
            val email = normalizeMemberEmail(exactAuthEmail)

            // 1. Try linking an existing manual member by verified email OR reactivating a
            // self-left member record so the original Member ID and history are preserved.
            var linkedOrRestored = false
            try {
                linkedOrRestored = db.runTransaction { tx ->
                    val snapshot = tx.get(groupRef)
                    val group = snapshot.toObject(PanguGroup::class.java)
                        ?: return@runTransaction false
                    val updatedMembers = group.members.toMutableMap()

                    // Already an active member — backfill email if missing/placeholder and return success.
                    if (uid in group.memberUids) {
                        val ownMember = group.parsedMembers().firstOrNull { it.active && it.uid == uid }
                        val ownEmailToWrite = authEmail.take(160)
                        if (ownMember != null && isMissingOrPlaceholderEmail(ownMember.email) && ownEmailToWrite.isNotBlank()) {
                            val rawOwn = updatedMembers[ownMember.memberId]?.toMutableMap()
                            if (rawOwn != null) {
                                rawOwn["email"] = ownEmailToWrite
                                updatedMembers[ownMember.memberId] = rawOwn
                                val identityIndex = buildMemberIdentityIndex(updatedMembers)
                                tx.update(groupRef, mapOf(
                                    "members" to updatedMembers,
                                    "memberEmails" to identityIndex.keys.sorted(),
                                    "memberIdentityByEmail" to identityIndex,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ))
                            }
                        }
                        return@runTransaction true
                    }

                    // Self-left member rejoining via the group link — reactivate original Member ID.
                    val selfLeftMemberId = group.leftMemberByUid[uid]
                    if (!selfLeftMemberId.isNullOrBlank()) {
                        val rawLeft = updatedMembers[selfLeftMemberId]?.toMutableMap()
                        val leftMember = rawLeft?.let { GroupMember.fromRawMap(selfLeftMemberId, it) }
                        if (rawLeft != null && leftMember != null &&
                            !leftMember.active &&
                            leftMember.uid == uid &&
                            rawLeft["removedBy"] as? String == uid
                        ) {
                            rawLeft["active"] = true
                            rawLeft["restoredAt"] = FieldValue.serverTimestamp()
                            rawLeft["restoredBy"] = uid
                            if (isMissingOrPlaceholderEmail(leftMember.email) && exactAuthEmail.isNotBlank()) {
                                rawLeft["email"] = exactAuthEmail
                            }
                            updatedMembers[selfLeftMemberId] = rawLeft
                            val updatedLeftMap = group.leftMemberByUid.toMutableMap().apply { remove(uid) }
                            val identityIndex = buildMemberIdentityIndex(updatedMembers)
                            tx.update(groupRef, mapOf(
                                "members" to updatedMembers,
                                "memberUids" to (group.memberUids + uid).distinct(),
                                "activeMemberIds" to (group.activeMemberIds + selfLeftMemberId).distinct(),
                                "memberEmails" to identityIndex.keys.sorted(),
                                "memberIdentityByEmail" to identityIndex,
                                "leftMemberByUid" to updatedLeftMap,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ))
                            return@runTransaction true
                        }
                    }

                    // Pre-existing manual member matching verified email.
                    if (email.isBlank()) return@runTransaction false
                    val matches = group.parsedMembers().filter {
                        it.active && normalizeMemberEmail(it.email) == email
                    }
                    if (matches.size != 1) return@runTransaction false
                    val target = matches.single()
                    if (target.uid.isNotBlank() && target.uid != uid) {
                        throw IllegalStateException("This email is already linked to another Pangu account.")
                    }
                    val raw = updatedMembers[target.memberId]?.toMutableMap()
                        ?: return@runTransaction false
                    raw["uid"] = uid
                    raw["email"] = exactAuthEmail
                    updatedMembers[target.memberId] = raw
                    val identityIndex = buildMemberIdentityIndex(updatedMembers)
                    tx.update(groupRef, mapOf(
                        "members" to updatedMembers,
                        "memberUids" to (group.memberUids + uid).distinct(),
                        "memberEmails" to identityIndex.keys.sorted(),
                        "memberIdentityByEmail" to identityIndex,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                    true
                }.await()
            } catch (error: FirebaseFirestoreException) {
                if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    throw error
                }
            }
            if (linkedOrRestored) return Result.success(true)

            // 2. Public-link join for a new member (no group read required).
            // Capture the user's verified login email immediately when available.
            val memberId = "mem_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val displayName = refreshedUser.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: authEmail.takeIf { it.isNotBlank() }?.substringBefore("@")
                ?: "Pangu Member"
            val newMemberMap = GroupMember(
                memberId = memberId,
                name = displayName.take(80),
                email = exactAuthEmail,
                uid = uid,
                active = true
            ).toMap()

            if (exactAuthEmail.isNotBlank() && email.isNotBlank()) {
                groupRef.update(
                    FieldPath.of("members", memberId), newMemberMap,
                    FieldPath.of("memberUids"), FieldValue.arrayUnion(uid),
                    FieldPath.of("activeMemberIds"), FieldValue.arrayUnion(memberId),
                    FieldPath.of("memberEmails"), FieldValue.arrayUnion(email),
                    FieldPath.of("memberIdentityByEmail", email), mapOf("memberId" to memberId, "uid" to uid),
                    FieldPath.of("memberBalancesPaise", memberId), 0L,
                    FieldPath.of("lastJoinedMemberId"), memberId,
                    FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                ).await()
            } else {
                groupRef.update(
                    FieldPath.of("members", memberId), newMemberMap,
                    FieldPath.of("memberUids"), FieldValue.arrayUnion(uid),
                    FieldPath.of("activeMemberIds"), FieldValue.arrayUnion(memberId),
                    FieldPath.of("memberBalancesPaise", memberId), 0L,
                    FieldPath.of("lastJoinedMemberId"), memberId,
                    FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                ).await()
            }
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    private suspend fun backfillAndLinkVerifiedMember(groupId: String, uid: String, email: String) {
        val cleanEmail = normalizeMemberEmail(email)
        if (cleanEmail.isBlank()) return
        val groupRef = db.collection("groups").document(groupId)
        db.runTransaction { tx ->
            val group = tx.get(groupRef).toObject(PanguGroup::class.java) ?: return@runTransaction
            val updatedMembers = group.members.toMutableMap()
            val canLink = auth.currentUser?.isEmailVerified == true
            val ownMember = group.parsedMembers().firstOrNull { it.active && it.uid == uid }
            val hasManualEmailCollision = group.parsedMembers().any {
                it.active && it.uid.isBlank() && normalizeMemberEmail(it.email) == cleanEmail
            }
            var ownEmailBackfilled = false
            if (ownMember != null && isMissingOrPlaceholderEmail(ownMember.email) && !hasManualEmailCollision) {
                val ownRaw = updatedMembers[ownMember.memberId]?.toMutableMap()
                if (ownRaw != null) {
                    ownRaw["email"] = cleanEmail
                    updatedMembers[ownMember.memberId] = ownRaw
                    ownEmailBackfilled = true
                }
            }
            val target = group.parsedMembers().singleOrNull {
                it.active && normalizeMemberEmail(it.email) == cleanEmail
            }
            var linked = false
            if (canLink && target != null && target.uid.isBlank() &&
                group.parsedMembers().none { it.active && it.uid == uid && it.memberId != target.memberId }
            ) {
                val raw = updatedMembers[target.memberId]?.toMutableMap()
                if (raw != null) {
                    raw["uid"] = uid
                    updatedMembers[target.memberId] = raw
                    linked = true
                }
            }
            val identityIndex = buildMemberIdentityIndex(updatedMembers)
            val memberEmails = identityIndex.keys.sorted()
            val memberUids = if (linked) (group.memberUids + uid).distinct() else group.memberUids
            if (ownEmailBackfilled ||
                group.memberEmails != memberEmails ||
                group.memberIdentityByEmail != identityIndex ||
                (linked && memberUids != group.memberUids)
            ) {
                tx.update(groupRef, mapOf(
                    "members" to updatedMembers,
                    "memberUids" to memberUids,
                    "memberEmails" to memberEmails,
                    "memberIdentityByEmail" to identityIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
        }.await()
    }

    private fun normalizeMemberPhone(value: String): String {
        val digits = value.filter { it.isDigit() }
        return if (digits.length == 12 && digits.startsWith("91")) digits.drop(2) else digits
    }

    private fun validateMemberContacts(
        members: Map<String, Map<String, Any>>,
        email: String,
        phone: String,
        excludeId: String? = null,
        allowBlankEmail: Boolean = false
    ) {
        val cleanEmail = normalizeMemberEmail(email)
        val cleanPhone = normalizeMemberPhone(phone)
        require(cleanPhone.isNotBlank()) { "Mobile number is required." }
        if (!allowBlankEmail || cleanEmail.isNotBlank()) {
            require(cleanEmail.isNotBlank()) { "Both email address and mobile number are required." }
            require(cleanEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) { "Enter a valid email address." }
        }
        require(cleanPhone.length in 10..13) { "Enter a valid mobile number." }
        members.forEach { (id, raw) ->
            if (id == excludeId) return@forEach
            val other = GroupMember.fromRawMap(id, raw)
            if (!other.active) return@forEach
            require(cleanEmail.isBlank() || other.email.isBlank() || normalizeMemberEmail(other.email) != cleanEmail) { "This email address already belongs to ${other.name}." }
            require(other.phone.isBlank() || normalizeMemberPhone(other.phone) != cleanPhone) { "This mobile number already belongs to ${other.name}." }
        }
    }

    suspend fun addGroupMember(groupId: String, name: String, phone: String, email: String, upiId: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val actorUid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 60) { "Member name required." }
            val cleanEmail = normalizeMemberEmail(email).take(160)
            val cleanPhoneDigits = normalizeMemberPhone(phone)
            val newMemberId = "mem_${UUID.randomUUID().toString().take(8)}"
            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java) ?: throw IllegalStateException("Group not found")
                validateMemberContacts(group.members, email, phone)

                // If an inactive (left/removed) member matches this email or phone, restore their
                // original Member ID and history instead of creating a duplicate member record.
                val inactiveMatch = group.parsedMembers().firstOrNull { member ->
                    !member.active && (
                        (member.email.isNotBlank() && normalizeMemberEmail(member.email) == cleanEmail) ||
                            (member.phone.isNotBlank() && normalizeMemberPhone(member.phone) == cleanPhoneDigits)
                        )
                }

                val updatedMembers = group.members.toMutableMap()
                val balances = group.parsedMemberBalances().toMutableMap()
                val updatedLeftMap = group.leftMemberByUid.toMutableMap()
                val updatedMemberUids = group.memberUids.toMutableSet()
                val activeIds = group.parsedMembers().filter { it.active }.map { it.memberId }.toMutableSet()

                if (inactiveMatch != null) {
                    val raw = updatedMembers[inactiveMatch.memberId]?.toMutableMap() ?: mutableMapOf()
                    raw["memberId"] = inactiveMatch.memberId
                    raw["name"] = cleanName
                    raw["phone"] = phone.trim().take(20)
                    raw["email"] = cleanEmail
                    raw["upiId"] = upiId.trim().take(120)
                    raw["active"] = true
                    raw["restoredAt"] = FieldValue.serverTimestamp()
                    raw["restoredBy"] = actorUid
                    updatedMembers[inactiveMatch.memberId] = raw
                    activeIds.add(inactiveMatch.memberId)
                    if (inactiveMatch.uid.isNotBlank()) {
                        updatedMemberUids.add(inactiveMatch.uid)
                        updatedLeftMap.remove(inactiveMatch.uid)
                    }
                    balances.putIfAbsent(inactiveMatch.memberId, 0L)
                } else {
                    updatedMembers[newMemberId] = GroupMember(
                        memberId = newMemberId,
                        name = cleanName,
                        phone = phone.trim().take(20),
                        email = cleanEmail,
                        upiId = upiId.trim().take(120),
                        uid = "",
                        active = true
                    ).toMap()
                    activeIds.add(newMemberId)
                    balances.putIfAbsent(newMemberId, 0L)
                }

                val identityIndex = buildMemberIdentityIndex(updatedMembers)
                val updatePayload = mutableMapOf<String, Any>(
                    "members" to updatedMembers,
                    "memberUids" to updatedMemberUids.toList(),
                    "activeMemberIds" to activeIds.toList(),
                    "memberEmails" to identityIndex.keys.sorted(),
                    "memberIdentityByEmail" to identityIndex,
                    "memberBalancesPaise" to balances,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (updatedLeftMap != group.leftMemberByUid) {
                    updatePayload["leftMemberByUid"] = updatedLeftMap
                }
                tx.update(groupRef, updatePayload)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    /**
     * Owner-only: Archives a multi-member or single-member group with an audit reason and creates a
     * fresh clean copy at ₹0.00 on the current calendar cycle preserving active members and currency.
     */
    suspend fun ownerArchiveAndCreateFreshGroup(
        groupId: String,
        reason: String
    ): Result<String> {
        val cleanReason = reason.trim().take(240)
        if (cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a reason to archive and start fresh."))
        }
        val oldGroupRef = db.collection("groups").document(groupId)
        val newGroupRef = db.collection("groups").document()
        return try {
            val uid = requireUserId()
            val newId = trackWrite("TX_OWNER_ARCHIVE_FRESH", oldGroupRef.path, newGroupRef.id) {
                db.runTransaction { tx ->
                    val oldGroup = tx.get(oldGroupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    require(oldGroup.createdBy == uid && uid in oldGroup.memberUids) {
                        "Only the group owner can archive and recreate this group."
                    }

                    val activeMembers = oldGroup.parsedMembers().filter { it.active }
                    val newMembersMap = linkedMapOf<String, Map<String, Any>>()
                    val newBalancesMap = linkedMapOf<String, Long>()
                    activeMembers.forEach { member ->
                        newMembersMap[member.memberId] = member.toMap()
                        newBalancesMap[member.memberId] = 0L
                    }
                    val identityIndex = buildMemberIdentityIndex(newMembersMap)
                    val activeIds = newMembersMap.keys.toList()
                    val linkedUids = activeMembers.mapNotNull { it.uid.takeIf(String::isNotBlank) }
                        .plus(uid)
                        .distinct()
                    val currentCycle = MonthlyRolloverManager.currentCycleId()
                    val currency = com.example.domain.accounting.PanguCurrency.fromCode(oldGroup.currency).code

                    tx.update(
                        oldGroupRef,
                        mapOf(
                            "archived" to true,
                            "archivedAt" to FieldValue.serverTimestamp(),
                            "archivedBy" to uid,
                            "ownerArchiveReason" to cleanReason,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val freshPayload = mapOf(
                        "name" to oldGroup.name.trim().ifBlank { "New Group" }.take(80),
                        "description" to oldGroup.description.trim().take(240),
                        "currency" to currency,
                        "createdBy" to uid,
                        "memberUids" to linkedUids,
                        "activeMemberIds" to activeIds,
                        "memberEmails" to identityIndex.keys.sorted(),
                        "memberIdentityByEmail" to identityIndex,
                        "archived" to false,
                        "members" to newMembersMap,
                        "activeCycleId" to currentCycle,
                        "closedCycles" to emptyList<String>(),
                        "processedTransactions" to emptyList<String>(),
                        "openingBalancesByCycle" to mapOf(currentCycle to emptyMap<String, Long>()),
                        "memberBalancesPaise" to newBalancesMap,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(newGroupRef, freshPayload)
                    newGroupRef.id
                }.await()
            }
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, oldGroupRef.path)
            Result.failure(e)
        }
    }

    /**
     * Owner-only: Erases all ledger entries (expenses, settlements, adjustments, messages) inside
     * the existing group and resets all cycles and member balances cleanly to ₹0.00 while logging a
     * permanent GROUP_RESET audit entry.
     */
    suspend fun ownerResetGroupFresh(
        groupId: String,
        reason: String
    ): Result<Unit> {
        val cleanReason = reason.trim().take(300)
        if (cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a reason to reset this group."))
        }
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Owner" }
            val preGroup = groupRef.get(Source.SERVER).await().toObject(PanguGroup::class.java)
                ?: throw IllegalStateException("Group not found.")
            require(preGroup.createdBy == uid && uid in preGroup.memberUids) {
                "Only the group owner can reset this group."
            }

            val expRefs = groupRef.collection("expenses").get(Source.SERVER).await().documents.map { it.reference }
            val setRefs = groupRef.collection("settlements").get(Source.SERVER).await().documents.map { it.reference }
            val adjRefs = groupRef.collection("adjustments").get(Source.SERVER).await().documents.map { it.reference }
            val msgRefs = groupRef.collection("messages").get(Source.SERVER).await().documents.map { it.reference }
            val reqRefs = groupRef.collection("expense_change_requests").get(Source.SERVER).await().documents.map { it.reference }
            val allDeleteRefs = expRefs + setRefs + adjRefs + msgRefs + reqRefs

            // Chunk deletes safely under Firestore 500 writes/batch limit if needed.
            val chunked = allDeleteRefs.chunked(400)
            if (chunked.size > 1) {
                for (chunk in chunked.dropLast(1)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it) }
                    batch.commit().await()
                }
            }
            val finalDeleteChunk = chunked.lastOrNull().orEmpty()
            val resetAuditRef = groupRef.collection("audit_logs").document()
            val resetMsgRef = groupRef.collection("messages").document()
            val currentCycle = MonthlyRolloverManager.currentCycleId()

            trackWrite("TX_OWNER_RESET_GROUP", groupRef.path, uid) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    require(group.createdBy == uid && uid in group.memberUids) {
                        "Only the group owner can reset this group."
                    }

                    finalDeleteChunk.forEach { tx.delete(it) }

                    val zeroBalances = group.members.keys.associateWith { 0L }
                    val nextResetCount = group.resetCount + 1
                    tx.update(
                        groupRef,
                        mapOf(
                            "activeCycleId" to currentCycle,
                            "closedCycles" to emptyList<String>(),
                            "processedTransactions" to emptyList<String>(),
                            "openingBalancesByCycle" to emptyMap<String, Any>(),
                            "memberBalancesPaise" to zeroBalances,
                            "pendingRolloverRevert" to null,
                            "autoRolloverPausedCycle" to null,
                            "resetCount" to nextResetCount,
                            "lastResetAt" to FieldValue.serverTimestamp(),
                            "lastResetBy" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        resetAuditRef,
                        buildAuditPayload(
                            groupId = groupId,
                            cycleId = currentCycle,
                            actionType = AuditActionType.GROUP_RESET,
                            targetId = groupId,
                            targetLabel = "${group.name} • Reset #$nextResetCount",
                            actorId = uid,
                            actorName = actorName,
                            reason = cleanReason,
                            beforeState = mapOf(
                                "activeCycleId" to group.activeCycleId,
                                "closedCycles" to group.closedCycles.size.toString(),
                                "deletedDocs" to allDeleteRefs.size.toString()
                            ),
                            afterState = mapOf(
                                "activeCycleId" to currentCycle,
                                "closedCycles" to "0",
                                "balances" to "₹0.00"
                            ),
                            memberUids = group.memberUids
                        )
                    )
                    tx.set(
                        resetMsgRef,
                        mapOf(
                            "groupId" to groupId,
                            "cycleId" to currentCycle,
                            "type" to "CARRY_FORWARD",
                            "senderId" to uid,
                            "senderName" to actorName,
                            "body" to "Group reset to ₹0.00 by owner $actorName (Reset #$nextResetCount). Cleared ${expRefs.size} expense(s), ${setRefs.size} settlement(s), ${adjRefs.size} adjustment(s). Reason: $cleanReason",
                            "metadata" to mapOf(
                                "resetCount" to nextResetCount.toString(),
                                "clearedDocs" to allDeleteRefs.size.toString()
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
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun restoreGroupMember(groupId: String, memberId: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val actorUid = requireUserId()
            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                    ?: throw IllegalStateException("Group not found")
                val rawMember = group.members[memberId]
                    ?: throw IllegalArgumentException("Member not found.")
                val member = GroupMember.fromRawMap(memberId, rawMember)
                require(!member.active) { "${member.name} is already active in this group." }

                // Prevent duplicate active contacts before restoring.
                val emailKey = normalizeMemberEmail(member.email)
                val phoneKey = normalizeMemberPhone(member.phone)
                group.parsedMembers().forEach { other ->
                    if (other.memberId != memberId && other.active) {
                        require(emailKey.isBlank() || normalizeMemberEmail(other.email) != emailKey) {
                            "Cannot restore: email already belongs to active member ${other.name}."
                        }
                        require(phoneKey.isBlank() || normalizeMemberPhone(other.phone) != phoneKey) {
                            "Cannot restore: mobile number already belongs to active member ${other.name}."
                        }
                    }
                }

                val updatedMember = rawMember.toMutableMap()
                updatedMember["active"] = true
                updatedMember["restoredAt"] = FieldValue.serverTimestamp()
                updatedMember["restoredBy"] = actorUid
                val updatedMembers = group.members.toMutableMap()
                updatedMembers[memberId] = updatedMember
                val updatedUids = if (member.uid.isNotBlank()) (group.memberUids + member.uid).distinct() else group.memberUids
                val updatedActiveIds = updatedMembers.filterValues { (it["active"] as? Boolean) != false }.keys.toList()
                val updatedLeftMap = if (member.uid.isNotBlank()) {
                    group.leftMemberByUid.toMutableMap().apply { remove(member.uid) }
                } else group.leftMemberByUid
                val identityIndex = buildMemberIdentityIndex(updatedMembers)

                val payload = mutableMapOf<String, Any>(
                    "members" to updatedMembers,
                    "memberUids" to updatedUids,
                    "activeMemberIds" to updatedActiveIds,
                    "memberEmails" to identityIndex.keys.sorted(),
                    "memberIdentityByEmail" to identityIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (updatedLeftMap != group.leftMemberByUid) {
                    payload["leftMemberByUid"] = updatedLeftMap
                }
                tx.update(groupRef, payload)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupMember(groupId: String, memberId: String, name: String, phone: String, email: String, upiId: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotBlank() && cleanName.length <= 60) { "Member name required." }
            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java) ?: throw IllegalStateException("Group not found")
                val raw = group.members[memberId] ?: throw IllegalArgumentException("Member not found.")
                val existing = GroupMember.fromRawMap(memberId, raw)
                require(existing.active) { "Removed members cannot be edited." }
                // Every active group member has equal member-management permissions; no group admin role.
                validateMemberContacts(group.members, email, phone, memberId)
                val updated = existing.copy(name = cleanName, phone = phone.trim().take(20), email = normalizeMemberEmail(email).take(160), upiId = upiId.trim().take(120))
                val members = group.members.toMutableMap()
                members[memberId] = updated.toMap()
                val identityIndex = buildMemberIdentityIndex(members)
                tx.update(groupRef, mapOf(
                    "members" to members,
                    "memberEmails" to identityIndex.keys.sorted(),
                    "memberIdentityByEmail" to identityIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(groupId: String, memberId: String, reason: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(240)
            require(cleanReason.isNotBlank()) { "Please enter a reason for removing this member." }

            val pendingSettlements = groupRef.collection("settlements")
                .whereEqualTo("status", "PENDING_CONFIRMATION")
                .get()
                .await()
            val hasPendingSettlement = pendingSettlements.documents.any { doc ->
                doc.getString("fromMemberId") == memberId || doc.getString("toMemberId") == memberId
            }
            require(!hasPendingSettlement) {
                "Cannot remove this member: a settlement is still awaiting confirmation."
            }

            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                    ?: throw IllegalStateException("Group not found")
                val rawMember = group.members[memberId]
                    ?: throw IllegalArgumentException("Member not found.")
                val member = GroupMember.fromRawMap(memberId, rawMember)
                require(member.active) { "This member is already removed." }
                require(memberId in group.members) { "Member not found." }
                require(group.parsedMembers().count { it.active } > 1) {
                    "The last active member cannot be removed. Archive the group instead."
                }
                val balance = group.parsedMemberBalances()[memberId] ?: 0L
                require(balance == 0L) {
                    "Cannot remove ${member.name}: settle their outstanding balance first (${PaiseFormatter.formatInr(balance)})."
                }

                val updatedMember = rawMember.toMutableMap()
                updatedMember["active"] = false
                updatedMember["removedAt"] = FieldValue.serverTimestamp()
                updatedMember["removedBy"] = uid
                updatedMember["removalReason"] = cleanReason
                val updatedMembers = group.members.toMutableMap()
                updatedMembers[memberId] = updatedMember
                val remainingMemberUids = group.memberUids.filterNot { it == member.uid }
                require(remainingMemberUids.isNotEmpty()) {
                    "Invite or link another signed-in member before leaving this group, so someone can still manage it."
                }
                val updatedLeftMap = group.leftMemberByUid.toMutableMap()
                if (member.uid.isNotBlank()) {
                    if (member.uid == uid) {
                        // Record self-left member so they can rejoin via the group invite link.
                        updatedLeftMap[member.uid] = memberId
                    } else {
                        // Ensure members removed by someone else cannot silently self-rejoin.
                        updatedLeftMap.remove(member.uid)
                    }
                }
                val identityIndex = buildMemberIdentityIndex(updatedMembers)
                val payload = mutableMapOf<String, Any>(
                    "members" to updatedMembers,
                    "memberUids" to remainingMemberUids,
                    "activeMemberIds" to updatedMembers.filterValues { (it["active"] as? Boolean) != false }.keys.toList(),
                    "memberEmails" to identityIndex.keys.sorted(),
                    "memberIdentityByEmail" to identityIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (updatedLeftMap != group.leftMemberByUid) {
                    payload["leftMemberByUid"] = updatedLeftMap
                }
                tx.update(groupRef, payload)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun archiveGroup(groupId: String): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val pending = groupRef.collection("settlements")
                .whereEqualTo("status", "PENDING_CONFIRMATION").get().await()
            val snapshotGroup = groupRef.get().await().toObject(PanguGroup::class.java)
                ?: throw IllegalStateException("Group not found.")
            val isSoloCreatorGroup = snapshotGroup.createdBy == uid &&
                snapshotGroup.memberUids.size == 1 &&
                uid in snapshotGroup.memberUids

            if (isSoloCreatorGroup) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    require(group.createdBy == uid && group.memberUids.size == 1 && uid in group.memberUids) {
                        "Only the sole signed-in creator can remove this group."
                    }
                    tx.update(groupRef, mapOf(
                        "archived" to true,
                        "archivedAt" to FieldValue.serverTimestamp(),
                        "archivedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }.await()
                return Result.success(Unit)
            }

            require(pending.isEmpty) { "Resolve pending settlements before deleting this group." }

            // Backfill activeMemberIds for groups created by older app versions.
            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                    ?: throw IllegalStateException("Group not found.")
                val active = group.parsedMembers().filter { it.active }
                require(active.size == 1) { "A group can be deleted only when one active member remains." }
                require(active.single().uid == uid) { "Only the remaining signed-in member can delete this group." }
                val activeIds = active.map { it.memberId }
                if (group.activeMemberIds != activeIds) {
                    tx.update(groupRef, mapOf(
                        "activeMemberIds" to activeIds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
            }.await()

            db.runTransaction { tx ->
                val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                    ?: throw IllegalStateException("Group not found.")
                val active = group.parsedMembers().filter { it.active }
                require(active.size == 1 && group.activeMemberIds.size == 1) {
                    "A group can be deleted only when one active member remains."
                }
                require(active.single().uid == uid && uid in group.memberUids) {
                    "Only the remaining signed-in member can delete this group."
                }
                require(group.parsedMemberBalances().values.all { it == 0L }) {
                    "Settle all outstanding balances before deleting this group."
                }
                tx.update(groupRef, mapOf(
                    "archived" to true,
                    "archivedAt" to FieldValue.serverTimestamp(),
                    "archivedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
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
        notes: String,
        expenseDateMillis: Long? = null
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
            val adjustmentAuditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()
            val adjustmentRef = groupRef.collection("adjustments").document()
            val selectedExpenseDate = expenseDateMillis ?: System.currentTimeMillis()

            val writeId = PanguDiagnosticsTracker.recordWriteStart("TX_CREATE_EXPENSE", "${groupRef.path}/expenses")
            try {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val originalCycleId = MonthlyRolloverManager.cycleIdFromEpochMillis(selectedExpenseDate)
                    val cycleComparison = MonthlyRolloverManager.compareCycles(originalCycleId, group.activeCycleId)
                    require(cycleComparison <= 0) { "Expense date cannot be in a future accounting month." }
                    val isLateEntry = originalCycleId != group.activeCycleId
                    require(!isLateEntry || originalCycleId in group.closedCycles) {
                        "Close the original month before adding a late expense."
                    }
                    val cycleId = group.activeCycleId
                    val memberNames = group.memberNamesMap()
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()
                    val memberDeltas = mutableMapOf<String, Long>()
                    memberDeltas[paidByMemberId] = (memberDeltas[paidByMemberId] ?: 0L) + amountPaise
                    splitsPaise.forEach { (mId, share) ->
                        memberDeltas[mId] = (memberDeltas[mId] ?: 0L) - share
                    }
                    memberDeltas.filterValues { it != 0L }.forEach { (mId, delta) ->
                        updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + delta
                    }
                    check(memberDeltas.values.sum() == 0L) { "Expense adjustment must satisfy zero-sum invariant." }
                    check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense creation." }

                    val expensePayload = mapOf(
                        "groupId" to groupId,
                        "cycleId" to cycleId,
                        "originalCycleId" to originalCycleId,
                        "expenseDateMillis" to selectedExpenseDate,
                        "isLateEntry" to isLateEntry,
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
                        "cycleId" to cycleId,
                        "originalCycleId" to originalCycleId,
                        "expenseDateMillis" to selectedExpenseDate.toString(),
                        "isLateEntry" to isLateEntry.toString()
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
                        "type" to if (isLateEntry) "LATE_EXPENSE_ADJUSTMENT" else "EXPENSE_UPDATE",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to if (isLateEntry) {
                            "Late expense \"$cleanTitle\" (${PaiseFormatter.formatInr(amountPaise)}) from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)} was carried into ${MonthlyRolloverManager.formatCycleLabel(cycleId)}."
                        } else {
                            "Added \"$cleanTitle\" (${PaiseFormatter.formatInr(amountPaise)}) paid by ${memberNames[paidByMemberId] ?: paidByMemberId}"
                        },
                        "metadata" to mapOf(
                            "expenseId" to expenseRef.id,
                            "amount" to PaiseFormatter.formatInr(amountPaise),
                            "originalCycleId" to originalCycleId,
                            "postedCycleId" to cycleId,
                            "isLateEntry" to isLateEntry
                        ),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )

                    tx.set(expenseRef, expensePayload)
                    if (isLateEntry) {
                        tx.set(adjustmentRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to cycleId,
                            "originalCycleId" to originalCycleId,
                            "type" to "LATE_EXPENSE",
                            "sourceExpenseId" to expenseRef.id,
                            "amountPaise" to amountPaise,
                            "memberDeltasPaise" to memberDeltas,
                            "idempotencyKey" to "late-expense:${expenseRef.id}",
                            "reason" to "Expense dated ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)} entered after settlement",
                            "createdBy" to uid,
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                        tx.set(adjustmentAuditRef, buildAuditPayload(
                            groupId = groupId,
                            cycleId = cycleId,
                            actionType = AuditActionType.EXPENSE_CREATED,
                            targetId = adjustmentRef.id,
                            targetLabel = "Late expense adjustment: $cleanTitle",
                            actorId = uid,
                            actorName = actorName,
                            reason = "Late entry from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)}; posted to ${MonthlyRolloverManager.formatCycleLabel(cycleId)}",
                            beforeState = emptyMap(),
                            afterState = mapOf(
                                "sourceExpenseId" to expenseRef.id,
                                "originalCycleId" to originalCycleId,
                                "postedCycleId" to cycleId,
                                "amountPaise" to amountPaise.toString(),
                                "memberDeltasPaise" to memberDeltas.entries.joinToString { "${it.key}:${it.value}" }
                            ),
                            memberUids = group.memberUids
                        ))
                    }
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
     * Edits an expense: in a solo group (<= 1 UID) applies immediately; in a multi-member group (> 1 UID)
     * creates a pending confirmation request without altering expenses, memberBalancesPaise, or adjustments.
     * Returns `true` when applied directly, or `false` when queued for peer confirmation.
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
    ): Result<Boolean> {
        val groupRef = db.collection("groups").document(groupId)
        val expenseRef = groupRef.collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Member" }
            val cleanTitle = newTitle.trim()
            val cleanCategory = newCategory.trim().take(40)
            val cleanNotes = newNotes.trim().take(300)
            val cleanReason = correctionReason.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) { "Title must be 1-120 characters." }
            require(cleanCategory.isNotEmpty()) { "Category is required." }
            require(cleanReason.isNotEmpty() && cleanReason.length <= 300) { "Correction reason is required for the audit log." }
            require(newAmountPaise > 0L) { "Amount must be greater than ₹0.00." }
            require(newSplitsPaise.values.sum() == newAmountPaise) { "Split shares must equal total amount." }

            val existingPending = groupRef.collection("expense_change_requests")
                .whereEqualTo("expenseId", expenseId)
                .whereEqualTo("status", "PENDING")
                .get()
                .await()
            require(existingPending.isEmpty) {
                "This expense already has a pending change awaiting confirmation."
            }

            val requestRef = groupRef.collection("expense_change_requests").document()
            val auditRef = groupRef.collection("audit_logs").document()
            val replacementExpenseRef = groupRef.collection("expenses").document()
            val reversalAdjustmentRef = groupRef.collection("adjustments").document()
            val replacementAdjustmentRef = groupRef.collection("adjustments").document()
            val adjustmentMessageRef = groupRef.collection("messages").document()
            val expenseMessageRef = groupRef.collection("messages").document()
            val existingExpenseAdjustments = groupRef.collection("adjustments")
                .whereEqualTo("sourceExpenseId", expenseId)
                .get()
                .await()
                .toObjects(PanguLedgerAdjustment::class.java)
            val hasLateExpenseAdjustment = existingExpenseAdjustments.any { it.type == "LATE_EXPENSE" }

            var appliedDirectly = false
            trackWrite("TX_CORRECT_EXPENSE", expenseRef.path, cleanTitle) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val expenseSnap = tx.get(expenseRef)
                    val existingExpense = expenseSnap.toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Expense not found")
                    require(!existingExpense.deleted) { "Cannot correct a deleted expense." }
                    val isFromClosedCycle = existingExpense.cycleId in group.closedCycles
                    val originalCycleId = existingExpense.originalCycleId.ifBlank { existingExpense.cycleId }
                    val rawIsLateEntry = expenseSnap.getBoolean("isLateEntry") == true || existingExpense.isLateEntry
                    val isCrossCycleLate = originalCycleId.isNotBlank() && originalCycleId != existingExpense.cycleId
                    val needsLateAdjustment = rawIsLateEntry || isFromClosedCycle || isCrossCycleLate || hasLateExpenseAdjustment
                    val hasFinalReversal = existingExpenseAdjustments.any {
                        it.type == "EXPENSE_REVERSAL" && MonthlyRolloverManager.isFinalExpenseReversal(
                            expenseId = existingExpense.id,
                            expenseCycleId = existingExpense.cycleId,
                            reversalId = it.id,
                            reversalCycleId = it.cycleId,
                            reversalIdempotencyKey = it.idempotencyKey,
                            sameSourceHasLateExpense = hasLateExpenseAdjustment
                        )
                    }
                    require(
                        existingExpense.cycleId == group.activeCycleId ||
                            isFromClosedCycle ||
                            needsLateAdjustment
                    ) { "Expense is not part of an open or settled accounting cycle." }
                    require(!(isFromClosedCycle && hasFinalReversal)) {
                        "This closed-month expense already has a reversal adjustment in the active cycle. Edit the replacement late-entry expense instead."
                    }

                    val memberNames = group.memberNamesMap()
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
                        "category" to cleanCategory,
                        "paidBy" to (memberNames[newPaidByMemberId] ?: newPaidByMemberId),
                        "splitType" to newSplitType
                    )

                    if (group.memberUids.size > 1) {
                        val parsedMembers = group.parsedMembers()
                        val requesterMemberId = parsedMembers.firstOrNull { it.uid == uid }?.memberId ?: uid
                        val originalPaidByUid = parsedMembers
                            .firstOrNull { it.memberId == existingExpense.paidByMemberId }
                            ?.uid
                            .orEmpty()
                        tx.set(
                            requestRef,
                            mapOf(
                                "groupId" to groupId,
                                "expenseId" to expenseId,
                                "changeType" to "EDIT",
                                "status" to "PENDING",
                                "cycleId" to existingExpense.cycleId,
                                "isFromClosedCycle" to isFromClosedCycle,
                                "requestedByUid" to uid,
                                "requestedByMemberId" to requesterMemberId,
                                "requestedByName" to actorName,
                                "reason" to cleanReason,
                                "originalPaidByMemberId" to existingExpense.paidByMemberId,
                                "originalPaidByUid" to originalPaidByUid,
                                "groupAdminUid" to group.createdBy.ifBlank { uid },
                                "beforeTitle" to existingExpense.title,
                                "beforeCategory" to existingExpense.category,
                                "beforeAmountPaise" to existingExpense.amountPaise,
                                "beforePaidByMemberId" to existingExpense.paidByMemberId,
                                "beforeSplitType" to existingExpense.splitType,
                                "beforeSplitsPaise" to existingExpense.parsedSplitsPaise(),
                                "beforeNotes" to existingExpense.notes,
                                "proposedTitle" to cleanTitle,
                                "proposedCategory" to cleanCategory,
                                "proposedAmountPaise" to newAmountPaise,
                                "proposedPaidByMemberId" to newPaidByMemberId,
                                "proposedSplitType" to newSplitType,
                                "proposedSplitsPaise" to newSplitsPaise,
                                "proposedNotes" to cleanNotes,
                                "reviewedByUid" to "",
                                "reviewedByName" to "",
                                "reviewNote" to "",
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            auditRef,
                            buildAuditPayload(
                                groupId = groupId,
                                cycleId = group.activeCycleId,
                                actionType = AuditActionType.EXPENSE_CHANGE_REQUESTED,
                                targetId = expenseId,
                                targetLabel = "$cleanTitle (Edit Pending)",
                                actorId = uid,
                                actorName = actorName,
                                reason = cleanReason,
                                beforeState = beforeState,
                                afterState = afterState + ("status" to "PENDING"),
                                memberUids = group.memberUids
                            )
                        )
                        appliedDirectly = false
                        return@runTransaction
                    }

                    // Solo group (1 UID): apply directly without peer confirmation
                    val postedCycleId = if (needsLateAdjustment) group.activeCycleId else existingExpense.cycleId
                    val expenseDateMillis = existingExpense.expenseDateMillis
                        ?: existingExpense.createdAt?.toDate()?.time
                        ?: System.currentTimeMillis()
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()
                    if (postedCycleId == group.activeCycleId) {
                        updatedBalances[existingExpense.paidByMemberId] =
                            (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                        existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                            updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                        }
                        updatedBalances[newPaidByMemberId] =
                            (updatedBalances[newPaidByMemberId] ?: 0L) + newAmountPaise
                        newSplitsPaise.forEach { (mId, share) ->
                            updatedBalances[mId] = (updatedBalances[mId] ?: 0L) - share
                        }
                        check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense correction." }
                    }

                    val targetExpenseId = if (isFromClosedCycle) replacementExpenseRef.id else expenseId
                    if (isFromClosedCycle) {
                        tx.set(
                            replacementExpenseRef,
                            mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "expenseDateMillis" to expenseDateMillis,
                                "isLateEntry" to true,
                                "title" to cleanTitle,
                                "category" to cleanCategory,
                                "amountPaise" to newAmountPaise,
                                "paidByMemberId" to newPaidByMemberId,
                                "splitType" to newSplitType,
                                "splitsPaise" to newSplitsPaise,
                                "notes" to cleanNotes,
                                "deleted" to false,
                                "createdBy" to uid,
                                "updatedBy" to uid,
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.update(
                            expenseRef,
                            mapOf(
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "expenseDateMillis" to expenseDateMillis,
                                "isLateEntry" to needsLateAdjustment,
                                "title" to cleanTitle,
                                "category" to cleanCategory,
                                "amountPaise" to newAmountPaise,
                                "paidByMemberId" to newPaidByMemberId,
                                "splitType" to newSplitType,
                                "splitsPaise" to newSplitsPaise,
                                "notes" to cleanNotes,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    if (needsLateAdjustment) {
                        val oldDeltas = expenseMemberDeltas(
                            existingExpense.amountPaise,
                            existingExpense.paidByMemberId,
                            existingExpense.parsedSplitsPaise()
                        )
                        val newDeltas = expenseMemberDeltas(
                            newAmountPaise,
                            newPaidByMemberId,
                            newSplitsPaise
                        )
                        tx.set(reversalAdjustmentRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "originalCycleId" to originalCycleId,
                            "type" to "EXPENSE_REVERSAL",
                            "sourceExpenseId" to expenseId,
                            "amountPaise" to -existingExpense.amountPaise,
                            "memberDeltasPaise" to oldDeltas.mapValues { -it.value },
                            "idempotencyKey" to "late-expense-reversal:$expenseId:${auditRef.id}",
                            "reason" to "Reverse previous expense values from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)}: $cleanReason",
                            "createdBy" to uid,
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                        tx.set(replacementAdjustmentRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "originalCycleId" to originalCycleId,
                            "type" to "LATE_EXPENSE",
                            "sourceExpenseId" to targetExpenseId,
                            "amountPaise" to newAmountPaise,
                            "memberDeltasPaise" to newDeltas,
                            "idempotencyKey" to "late-expense-revision:$targetExpenseId:${auditRef.id}",
                            "reason" to "Replacement values after correction: $cleanReason",
                            "createdBy" to uid,
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                        tx.set(adjustmentMessageRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "type" to "LATE_EXPENSE_ADJUSTMENT",
                            "senderId" to uid,
                            "senderName" to actorName,
                            "body" to "Expense \"${existingExpense.title}\" from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)} was corrected (${PaiseFormatter.formatInr(existingExpense.amountPaise)} → ${PaiseFormatter.formatInr(newAmountPaise)}). Prior month remains unchanged; reversal & replacement posted to ${MonthlyRolloverManager.formatCycleLabel(postedCycleId)}.",
                            "metadata" to mapOf(
                                "expenseId" to targetExpenseId,
                                "originalExpenseId" to expenseId,
                                "reversalAdjustmentId" to reversalAdjustmentRef.id,
                                "replacementAdjustmentId" to replacementAdjustmentRef.id,
                                "originalCycleId" to originalCycleId
                            ),
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                    } else {
                        tx.set(expenseMessageRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "type" to "EXPENSE_UPDATE",
                            "senderId" to uid,
                            "senderName" to actorName,
                            "body" to "Expense \"$cleanTitle\" was corrected: ${PaiseFormatter.formatInr(existingExpense.amountPaise)} → ${PaiseFormatter.formatInr(newAmountPaise)}.",
                            "metadata" to mapOf("expenseId" to expenseId, "action" to "CORRECTED"),
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                    }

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
                            cycleId = postedCycleId,
                            actionType = AuditActionType.EXPENSE_CORRECTED,
                            targetId = targetExpenseId,
                            targetLabel = cleanTitle,
                            actorId = uid,
                            actorName = actorName,
                            reason = cleanReason,
                            beforeState = beforeState,
                            afterState = afterState,
                            memberUids = group.memberUids
                        )
                    )
                    appliedDirectly = true
                }.await()
            }
            Result.success(appliedDirectly)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, expenseRef.path)
            Result.failure(e)
        }
    }

    /**
     * Deletes an expense: in a solo group (<= 1 UID) applies immediately; in a multi-member group (> 1 UID)
     * creates a pending confirmation request without altering expenses, memberBalancesPaise, or adjustments.
     * Returns `true` when applied directly, or `false` when queued for peer confirmation.
     */
    suspend fun deleteExpense(
        groupId: String,
        expenseId: String,
        reason: String
    ): Result<Boolean> {
        val groupRef = db.collection("groups").document(groupId)
        val expenseRef = groupRef.collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Member" }
            val cleanReason = reason.trim().ifBlank { "Removed expense entry" }.take(300)

            val existingPending = groupRef.collection("expense_change_requests")
                .whereEqualTo("expenseId", expenseId)
                .whereEqualTo("status", "PENDING")
                .get()
                .await()
            require(existingPending.isEmpty) {
                "This expense already has a pending change awaiting confirmation."
            }

            val requestRef = groupRef.collection("expense_change_requests").document()
            val auditRef = groupRef.collection("audit_logs").document()
            val reversalAdjustmentRef = groupRef.collection("adjustments").document("rev_del_$expenseId")
            val adjustmentMessageRef = groupRef.collection("messages").document()
            val existingExpenseAdjustments = groupRef.collection("adjustments")
                .whereEqualTo("sourceExpenseId", expenseId)
                .get()
                .await()
                .toObjects(PanguLedgerAdjustment::class.java)
            val hasLateExpenseAdjustment = existingExpenseAdjustments.any { it.type == "LATE_EXPENSE" }

            var appliedDirectly = false
            trackWrite("TX_DELETE_EXPENSE", expenseRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val expenseSnap = tx.get(expenseRef)
                    val existingExpense = expenseSnap.toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Expense not found")
                    val reversalSnap = tx.get(reversalAdjustmentRef)
                    if (existingExpense.deleted) {
                        appliedDirectly = true
                        return@runTransaction
                    }
                    val isFromClosedCycle = existingExpense.cycleId in group.closedCycles
                    val originalCycleId = existingExpense.originalCycleId.ifBlank { existingExpense.cycleId }
                    val rawIsLateEntry = expenseSnap.getBoolean("isLateEntry") == true || existingExpense.isLateEntry
                    val isCrossCycleLate = originalCycleId.isNotBlank() && originalCycleId != existingExpense.cycleId
                    val needsLateAdjustment = rawIsLateEntry || isFromClosedCycle || isCrossCycleLate || hasLateExpenseAdjustment
                    val hasFinalReversal = existingExpenseAdjustments.any {
                        it.type == "EXPENSE_REVERSAL" && MonthlyRolloverManager.isFinalExpenseReversal(
                            expenseId = existingExpense.id,
                            expenseCycleId = existingExpense.cycleId,
                            reversalId = it.id,
                            reversalCycleId = it.cycleId,
                            reversalIdempotencyKey = it.idempotencyKey,
                            sameSourceHasLateExpense = hasLateExpenseAdjustment
                        )
                    }
                    require(
                        existingExpense.cycleId == group.activeCycleId ||
                            isFromClosedCycle ||
                            needsLateAdjustment
                    ) { "Expense is not part of an open or settled accounting cycle." }
                    require(!(reversalSnap.exists() || (isFromClosedCycle && hasFinalReversal))) {
                        "This closed-month expense has already been reversed in the active cycle."
                    }

                    val memberNames = group.memberNamesMap()
                    if (group.memberUids.size > 1) {
                        val parsedMembers = group.parsedMembers()
                        val requesterMemberId = parsedMembers.firstOrNull { it.uid == uid }?.memberId ?: uid
                        val originalPaidByUid = parsedMembers
                            .firstOrNull { it.memberId == existingExpense.paidByMemberId }
                            ?.uid
                            .orEmpty()
                        val splits = existingExpense.parsedSplitsPaise()
                        tx.set(
                            requestRef,
                            mapOf(
                                "groupId" to groupId,
                                "expenseId" to expenseId,
                                "changeType" to "DELETE",
                                "status" to "PENDING",
                                "cycleId" to existingExpense.cycleId,
                                "isFromClosedCycle" to isFromClosedCycle,
                                "requestedByUid" to uid,
                                "requestedByMemberId" to requesterMemberId,
                                "requestedByName" to actorName,
                                "reason" to cleanReason,
                                "originalPaidByMemberId" to existingExpense.paidByMemberId,
                                "originalPaidByUid" to originalPaidByUid,
                                "groupAdminUid" to group.createdBy.ifBlank { uid },
                                "beforeTitle" to existingExpense.title,
                                "beforeCategory" to existingExpense.category,
                                "beforeAmountPaise" to existingExpense.amountPaise,
                                "beforePaidByMemberId" to existingExpense.paidByMemberId,
                                "beforeSplitType" to existingExpense.splitType,
                                "beforeSplitsPaise" to splits,
                                "beforeNotes" to existingExpense.notes,
                                "proposedTitle" to existingExpense.title,
                                "proposedCategory" to existingExpense.category,
                                "proposedAmountPaise" to existingExpense.amountPaise,
                                "proposedPaidByMemberId" to existingExpense.paidByMemberId,
                                "proposedSplitType" to existingExpense.splitType,
                                "proposedSplitsPaise" to splits,
                                "proposedNotes" to existingExpense.notes,
                                "reviewedByUid" to "",
                                "reviewedByName" to "",
                                "reviewNote" to "",
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            auditRef,
                            buildAuditPayload(
                                groupId = groupId,
                                cycleId = group.activeCycleId,
                                actionType = AuditActionType.EXPENSE_CHANGE_REQUESTED,
                                targetId = expenseId,
                                targetLabel = "${existingExpense.title} (Delete Pending)",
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
                                    "action" to "DELETE",
                                    "status" to "PENDING"
                                ),
                                memberUids = group.memberUids
                            )
                        )
                        appliedDirectly = false
                        return@runTransaction
                    }

                    // Solo group (1 UID): apply directly without peer confirmation
                    val postedCycleId = if (needsLateAdjustment) group.activeCycleId else existingExpense.cycleId
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()
                    if (postedCycleId == group.activeCycleId) {
                        updatedBalances[existingExpense.paidByMemberId] =
                            (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                        existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                            updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                        }
                        check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense delete." }
                    }

                    if (needsLateAdjustment) {
                        val oldDeltas = expenseMemberDeltas(
                            existingExpense.amountPaise,
                            existingExpense.paidByMemberId,
                            existingExpense.parsedSplitsPaise()
                        )
                        tx.set(reversalAdjustmentRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "originalCycleId" to originalCycleId,
                            "type" to "EXPENSE_REVERSAL",
                            "sourceExpenseId" to expenseId,
                            "amountPaise" to -existingExpense.amountPaise,
                            "memberDeltasPaise" to oldDeltas.mapValues { -it.value },
                            "idempotencyKey" to "late-expense-delete:$expenseId:${auditRef.id}",
                            "reason" to "Reverse deleted expense from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)}: $cleanReason",
                            "createdBy" to uid,
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                        tx.set(adjustmentMessageRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to postedCycleId,
                            "type" to "LATE_EXPENSE_ADJUSTMENT",
                            "senderId" to uid,
                            "senderName" to actorName,
                            "body" to "Expense \"${existingExpense.title}\" (${PaiseFormatter.formatInr(existingExpense.amountPaise)}) from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)} was reversed in ${MonthlyRolloverManager.formatCycleLabel(postedCycleId)}. Prior month remains unchanged.",
                            "metadata" to mapOf(
                                "expenseId" to expenseId,
                                "reversalAdjustmentId" to reversalAdjustmentRef.id,
                                "originalCycleId" to originalCycleId
                            ),
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                    } else {
                        tx.set(adjustmentMessageRef, mapOf(
                            "groupId" to groupId,
                            "cycleId" to existingExpense.cycleId,
                            "type" to "EXPENSE_UPDATE",
                            "senderId" to uid,
                            "senderName" to actorName,
                            "body" to "Expense \"${existingExpense.title}\" (${PaiseFormatter.formatInr(existingExpense.amountPaise)}) was removed.",
                            "metadata" to mapOf("expenseId" to expenseId, "action" to "DELETED"),
                            "memberUids" to group.memberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                    }

                    if (!isFromClosedCycle) {
                        tx.update(
                            expenseRef,
                            mapOf(
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "expenseDateMillis" to (existingExpense.expenseDateMillis
                                    ?: existingExpense.createdAt?.toDate()?.time
                                    ?: System.currentTimeMillis()),
                                "isLateEntry" to needsLateAdjustment,
                                "deleted" to true,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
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
                            cycleId = postedCycleId,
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
                    appliedDirectly = true
                }.await()
            }
            Result.success(appliedDirectly)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, expenseRef.path)
            Result.failure(e)
        }
    }

    /**
     * Option A: Original payer, group admin, or any other active linked member apart from the requester
     * confirms (`approve = true`) or rejects (`approve = false`) a pending expense change request.
     * Approval applies the proposed change, updates balances/adjustments, and marks APPROVED atomically.
     */
    suspend fun reviewExpenseChangeRequest(
        groupId: String,
        requestId: String,
        approve: Boolean,
        reviewNote: String = ""
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val requestRef = groupRef.collection("expense_change_requests").document(requestId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Member" }
            val cleanNote = reviewNote.trim().take(300)

            val isAppOwner = UserProfile.isOwnerEmail(resolveAuthEmail(auth.currentUser))
            val preReq = requestRef.get().await().toObject(PanguExpenseChangeRequest::class.java)
                ?: throw IllegalStateException("Change request not found.")
            val preGroup = groupRef.get().await().toObject(PanguGroup::class.java)
                ?: throw IllegalStateException("Group not found.")
            require(preReq.status == "PENDING") { "This request has already been processed." }
            require(preReq.requestedByUid != uid || preGroup.createdBy == uid || isAppOwner) {
                "You cannot review your own change request. Another member, the original payer, or the group admin must review it."
            }

            val expenseRef = groupRef.collection("expenses").document(preReq.expenseId)
            val reversalDelRef = groupRef.collection("adjustments").document("rev_del_${preReq.expenseId}")
            val reversalEditRef = groupRef.collection("adjustments").document()
            val replacementExpenseRef = groupRef.collection("expenses").document()
            val replacementAdjRef = groupRef.collection("adjustments").document()
            val messageRef = groupRef.collection("messages").document()
            val auditRef = groupRef.collection("audit_logs").document()

            val existingExpenseAdjustments = if (approve) {
                groupRef.collection("adjustments")
                    .whereEqualTo("sourceExpenseId", preReq.expenseId)
                    .get()
                    .await()
                    .toObjects(PanguLedgerAdjustment::class.java)
            } else {
                emptyList()
            }
            val hasLateExpenseAdjustment = existingExpenseAdjustments.any { it.type == "LATE_EXPENSE" }

            trackWrite("TX_REVIEW_EXPENSE_CHANGE", requestRef.path, if (approve) "APPROVED" else "REJECTED") {
                db.runTransaction { tx ->
                    val req = tx.get(requestRef).toObject(PanguExpenseChangeRequest::class.java)
                        ?: throw IllegalStateException("Change request not found.")
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    require(req.status == "PENDING") { "This request has already been processed." }
                    require(req.requestedByUid != uid || group.createdBy == uid || isAppOwner) {
                        "You cannot review your own change request."
                    }

                    val memberNames = group.memberNamesMap()

                    if (!approve) {
                        tx.update(
                            requestRef,
                            mapOf(
                                "status" to "REJECTED",
                                "reviewedByUid" to uid,
                                "reviewedByName" to actorName,
                                "reviewNote" to cleanNote,
                                "reviewedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                                "memberUids" to group.memberUids
                            )
                        )
                        tx.set(
                            auditRef,
                            buildAuditPayload(
                                groupId = groupId,
                                cycleId = group.activeCycleId,
                                actionType = AuditActionType.EXPENSE_CHANGE_REJECTED,
                                targetId = req.expenseId,
                                targetLabel = "${req.beforeTitle} (${if (req.changeType == "DELETE") "Delete" else "Edit"} Rejected)",
                                actorId = uid,
                                actorName = actorName,
                                reason = cleanNote.ifBlank { "Rejected change requested by ${req.requestedByName}" },
                                beforeState = mapOf(
                                    "title" to req.beforeTitle,
                                    "amount" to PaiseFormatter.formatInr(req.beforeAmountPaise),
                                    "requestedBy" to req.requestedByName
                                ),
                                afterState = mapOf(
                                    "status" to "REJECTED",
                                    "reviewedBy" to actorName
                                ),
                                memberUids = group.memberUids
                            )
                        )
                        return@runTransaction
                    }

                    val expenseSnap = tx.get(expenseRef)
                    val existingExpense = expenseSnap.toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Target expense not found.")
                    require(!existingExpense.deleted) { "Cannot apply change to an already-deleted expense." }
                    val reversalDelSnap = if (req.changeType == "DELETE") tx.get(reversalDelRef) else null

                    val isFromClosedCycle = existingExpense.cycleId in group.closedCycles
                    val originalCycleId = existingExpense.originalCycleId.ifBlank { existingExpense.cycleId }
                    val rawIsLateEntry = expenseSnap.getBoolean("isLateEntry") == true || existingExpense.isLateEntry
                    val isCrossCycleLate = originalCycleId.isNotBlank() && originalCycleId != existingExpense.cycleId
                    val needsLateAdjustment = rawIsLateEntry || isFromClosedCycle || isCrossCycleLate || hasLateExpenseAdjustment
                    val hasFinalReversal = existingExpenseAdjustments.any {
                        it.type == "EXPENSE_REVERSAL" && MonthlyRolloverManager.isFinalExpenseReversal(
                            expenseId = existingExpense.id,
                            expenseCycleId = existingExpense.cycleId,
                            reversalId = it.id,
                            reversalCycleId = it.cycleId,
                            reversalIdempotencyKey = it.idempotencyKey,
                            sameSourceHasLateExpense = hasLateExpenseAdjustment
                        )
                    }
                    require(
                        existingExpense.cycleId == group.activeCycleId ||
                            isFromClosedCycle ||
                            needsLateAdjustment
                    ) { "Expense is not part of an open or settled accounting cycle." }
                    if (req.changeType == "DELETE") {
                        require(!(reversalDelSnap?.exists() == true || (isFromClosedCycle && hasFinalReversal))) {
                            "This closed-month expense has already been reversed in the active cycle."
                        }
                    } else {
                        require(!(isFromClosedCycle && hasFinalReversal)) {
                            "This closed-month expense already has a reversal adjustment in the active cycle."
                        }
                    }

                    val postedCycleId = if (needsLateAdjustment) group.activeCycleId else existingExpense.cycleId
                    val expenseDateMillis = existingExpense.expenseDateMillis
                        ?: existingExpense.createdAt?.toDate()?.time
                        ?: System.currentTimeMillis()
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()

                    tx.update(
                        requestRef,
                        mapOf(
                            "status" to "APPROVED",
                            "reviewedByUid" to uid,
                            "reviewedByName" to actorName,
                            "reviewNote" to cleanNote,
                            "reviewedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "memberUids" to group.memberUids
                        )
                    )

                    if (req.changeType == "DELETE") {
                        if (postedCycleId == group.activeCycleId) {
                            updatedBalances[existingExpense.paidByMemberId] =
                                (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                            existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                                updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                            }
                            check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense delete approval." }
                        }

                        if (needsLateAdjustment) {
                            val oldDeltas = expenseMemberDeltas(
                                existingExpense.amountPaise,
                                existingExpense.paidByMemberId,
                                existingExpense.parsedSplitsPaise()
                            )
                            tx.set(reversalDelRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "type" to "EXPENSE_REVERSAL",
                                "sourceExpenseId" to req.expenseId,
                                "sourceChangeRequestId" to requestId,
                                "amountPaise" to -existingExpense.amountPaise,
                                "memberDeltasPaise" to oldDeltas.mapValues { -it.value },
                                "idempotencyKey" to "late-expense-delete:${req.expenseId}:${auditRef.id}",
                                "reason" to "Reverse deleted expense from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)}: ${req.reason}",
                                "createdBy" to uid,
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                            tx.set(messageRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "type" to "LATE_EXPENSE_ADJUSTMENT",
                                "senderId" to uid,
                                "senderName" to actorName,
                                "body" to "Confirmed removal of \"${existingExpense.title}\" (${PaiseFormatter.formatInr(existingExpense.amountPaise)}) requested by ${req.requestedByName}. Reversed in ${MonthlyRolloverManager.formatCycleLabel(postedCycleId)}.",
                                "metadata" to mapOf(
                                    "expenseId" to req.expenseId,
                                    "reversalAdjustmentId" to reversalDelRef.id,
                                    "originalCycleId" to originalCycleId
                                ),
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                        } else {
                            tx.set(messageRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to existingExpense.cycleId,
                                "type" to "EXPENSE_UPDATE",
                                "senderId" to uid,
                                "senderName" to actorName,
                                "body" to "Confirmed removal of \"${existingExpense.title}\" (${PaiseFormatter.formatInr(existingExpense.amountPaise)}) requested by ${req.requestedByName}.",
                                "metadata" to mapOf("expenseId" to req.expenseId, "action" to "DELETED"),
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                        }

                        if (!isFromClosedCycle) {
                            tx.update(
                                expenseRef,
                                mapOf(
                                    "cycleId" to postedCycleId,
                                    "originalCycleId" to originalCycleId,
                                    "expenseDateMillis" to expenseDateMillis,
                                    "isLateEntry" to needsLateAdjustment,
                                    "deleted" to true,
                                    "lastChangeRequestId" to requestId,
                                    "updatedBy" to uid,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }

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
                                cycleId = postedCycleId,
                                actionType = AuditActionType.EXPENSE_CHANGE_APPROVED,
                                targetId = req.expenseId,
                                targetLabel = "${existingExpense.title} (Delete Confirmed)",
                                actorId = uid,
                                actorName = actorName,
                                reason = req.reason,
                                beforeState = mapOf(
                                    "title" to existingExpense.title,
                                    "amount" to PaiseFormatter.formatInr(existingExpense.amountPaise),
                                    "paidBy" to (memberNames[existingExpense.paidByMemberId] ?: existingExpense.paidByMemberId),
                                    "requestedBy" to req.requestedByName
                                ),
                                afterState = mapOf(
                                    "title" to existingExpense.title,
                                    "amount" to "₹0.00",
                                    "status" to "DELETED",
                                    "confirmedBy" to actorName
                                ),
                                memberUids = group.memberUids
                            )
                        )
                    } else {
                        val proposedSplits = req.parsedProposedSplitsPaise()
                        if (postedCycleId == group.activeCycleId) {
                            updatedBalances[existingExpense.paidByMemberId] =
                                (updatedBalances[existingExpense.paidByMemberId] ?: 0L) - existingExpense.amountPaise
                            existingExpense.parsedSplitsPaise().forEach { (mId, share) ->
                                updatedBalances[mId] = (updatedBalances[mId] ?: 0L) + share
                            }
                            updatedBalances[req.proposedPaidByMemberId] =
                                (updatedBalances[req.proposedPaidByMemberId] ?: 0L) + req.proposedAmountPaise
                            proposedSplits.forEach { (mId, share) ->
                                updatedBalances[mId] = (updatedBalances[mId] ?: 0L) - share
                            }
                            check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed after expense edit approval." }
                        }

                        val targetExpenseId = if (isFromClosedCycle) replacementExpenseRef.id else req.expenseId
                        if (isFromClosedCycle) {
                            tx.set(
                                replacementExpenseRef,
                                mapOf(
                                    "groupId" to groupId,
                                    "cycleId" to postedCycleId,
                                    "originalCycleId" to originalCycleId,
                                    "expenseDateMillis" to expenseDateMillis,
                                    "isLateEntry" to true,
                                    "lastChangeRequestId" to requestId,
                                    "title" to req.proposedTitle,
                                    "category" to req.proposedCategory,
                                    "amountPaise" to req.proposedAmountPaise,
                                    "paidByMemberId" to req.proposedPaidByMemberId,
                                    "splitType" to req.proposedSplitType,
                                    "splitsPaise" to proposedSplits,
                                    "notes" to req.proposedNotes,
                                    "deleted" to false,
                                    "createdBy" to uid,
                                    "updatedBy" to uid,
                                    "memberUids" to group.memberUids,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            tx.update(
                                expenseRef,
                                mapOf(
                                    "cycleId" to postedCycleId,
                                    "originalCycleId" to originalCycleId,
                                    "expenseDateMillis" to expenseDateMillis,
                                    "isLateEntry" to needsLateAdjustment,
                                    "lastChangeRequestId" to requestId,
                                    "title" to req.proposedTitle,
                                    "category" to req.proposedCategory,
                                    "amountPaise" to req.proposedAmountPaise,
                                    "paidByMemberId" to req.proposedPaidByMemberId,
                                    "splitType" to req.proposedSplitType,
                                    "splitsPaise" to proposedSplits,
                                    "notes" to req.proposedNotes,
                                    "deleted" to false,
                                    "updatedBy" to uid,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }

                        if (needsLateAdjustment) {
                            val oldDeltas = expenseMemberDeltas(
                                existingExpense.amountPaise,
                                existingExpense.paidByMemberId,
                                existingExpense.parsedSplitsPaise()
                            )
                            val newDeltas = expenseMemberDeltas(
                                req.proposedAmountPaise,
                                req.proposedPaidByMemberId,
                                proposedSplits
                            )
                            tx.set(reversalEditRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "type" to "EXPENSE_REVERSAL",
                                "sourceExpenseId" to req.expenseId,
                                "sourceChangeRequestId" to requestId,
                                "amountPaise" to -existingExpense.amountPaise,
                                "memberDeltasPaise" to oldDeltas.mapValues { -it.value },
                                "idempotencyKey" to "late-expense-reversal:${req.expenseId}:${auditRef.id}",
                                "reason" to "Reverse previous expense values from ${MonthlyRolloverManager.formatCycleLabel(originalCycleId)}: ${req.reason}",
                                "createdBy" to uid,
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                            tx.set(replacementAdjRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "originalCycleId" to originalCycleId,
                                "type" to "LATE_EXPENSE",
                                "sourceExpenseId" to targetExpenseId,
                                "sourceChangeRequestId" to requestId,
                                "amountPaise" to req.proposedAmountPaise,
                                "memberDeltasPaise" to newDeltas,
                                "idempotencyKey" to "late-expense-revision:$targetExpenseId:${auditRef.id}",
                                "reason" to "Replacement values after confirmed edit: ${req.reason}",
                                "createdBy" to uid,
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                            tx.set(messageRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "type" to "LATE_EXPENSE_ADJUSTMENT",
                                "senderId" to uid,
                                "senderName" to actorName,
                                "body" to "Confirmed edit by ${req.requestedByName} to \"${req.proposedTitle}\" (${PaiseFormatter.formatInr(existingExpense.amountPaise)} → ${PaiseFormatter.formatInr(req.proposedAmountPaise)}). Posted to ${MonthlyRolloverManager.formatCycleLabel(postedCycleId)}.",
                                "metadata" to mapOf(
                                    "expenseId" to targetExpenseId,
                                    "originalExpenseId" to req.expenseId,
                                    "reversalAdjustmentId" to reversalEditRef.id,
                                    "replacementAdjustmentId" to replacementAdjRef.id,
                                    "originalCycleId" to originalCycleId
                                ),
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                        } else {
                            tx.set(messageRef, mapOf(
                                "groupId" to groupId,
                                "cycleId" to postedCycleId,
                                "type" to "EXPENSE_UPDATE",
                                "senderId" to uid,
                                "senderName" to actorName,
                                "body" to "Confirmed edit by ${req.requestedByName} to \"${req.proposedTitle}\": ${PaiseFormatter.formatInr(existingExpense.amountPaise)} → ${PaiseFormatter.formatInr(req.proposedAmountPaise)}.",
                                "metadata" to mapOf("expenseId" to req.expenseId, "action" to "CORRECTED"),
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            ))
                        }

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
                                cycleId = postedCycleId,
                                actionType = AuditActionType.EXPENSE_CHANGE_APPROVED,
                                targetId = targetExpenseId,
                                targetLabel = "${req.proposedTitle} (Edit Confirmed)",
                                actorId = uid,
                                actorName = actorName,
                                reason = req.reason,
                                beforeState = mapOf(
                                    "title" to existingExpense.title,
                                    "amount" to PaiseFormatter.formatInr(existingExpense.amountPaise),
                                    "paidBy" to (memberNames[existingExpense.paidByMemberId] ?: existingExpense.paidByMemberId),
                                    "requestedBy" to req.requestedByName
                                ),
                                afterState = mapOf(
                                    "title" to req.proposedTitle,
                                    "amount" to PaiseFormatter.formatInr(req.proposedAmountPaise),
                                    "paidBy" to (memberNames[req.proposedPaidByMemberId] ?: req.proposedPaidByMemberId),
                                    "confirmedBy" to actorName
                                ),
                                memberUids = group.memberUids
                            )
                        )
                    }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, requestRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelExpenseChangeRequest(
        groupId: String,
        requestId: String
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val requestRef = groupRef.collection("expense_change_requests").document(requestId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Member" }
            val auditRef = groupRef.collection("audit_logs").document()
            trackWrite("TX_CANCEL_EXPENSE_CHANGE", requestRef.path, "CANCELLED") {
                db.runTransaction { tx ->
                    val req = tx.get(requestRef).toObject(PanguExpenseChangeRequest::class.java)
                        ?: throw IllegalStateException("Change request not found.")
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    require(req.status == "PENDING") { "Only pending requests can be cancelled." }
                    require(req.requestedByUid == uid) { "Only the requester can cancel this change request." }
                    tx.update(
                        requestRef,
                        mapOf(
                            "status" to "CANCELLED",
                            "reviewedByUid" to uid,
                            "reviewedByName" to actorName,
                            "reviewNote" to "Cancelled by requester",
                            "reviewedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "memberUids" to group.memberUids
                        )
                    )
                    tx.set(
                        auditRef,
                        buildAuditPayload(
                            groupId = groupId,
                            cycleId = group.activeCycleId,
                            actionType = AuditActionType.EXPENSE_CHANGE_CANCELLED,
                            targetId = req.expenseId,
                            targetLabel = "${req.beforeTitle} (Request Cancelled)",
                            actorId = uid,
                            actorName = actorName,
                            reason = "Cancelled pending ${req.changeType.lowercase()} request",
                            beforeState = mapOf("title" to req.beforeTitle, "status" to "PENDING"),
                            afterState = mapOf("title" to req.beforeTitle, "status" to "CANCELLED"),
                            memberUids = group.memberUids
                        )
                    )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, requestRef.path)
            Result.failure(e)
        }
    }

    /**
     * Repairs a previously deleted late-entry expense whose LATE_EXPENSE adjustment was never reversed
     * (due to the legacy isLateEntry deserialization bug). Posts an idempotent EXPENSE_REVERSAL and
     * resyncs `memberBalancesPaise` to the exact recomputed active-cycle closing balance.
     */
    suspend fun reconcileOrphanedLateExpenseReversal(
        groupId: String,
        expenseId: String,
        reason: String = "Reconcile missing reversal for deleted late expense"
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        val expenseRef = groupRef.collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val cleanReason = reason.trim().ifBlank { "Reconcile missing reversal for deleted late expense" }.take(300)
            val defaultReversalRef = groupRef.collection("adjustments").document("rev_del_$expenseId")
            val fallbackReversalRef = groupRef.collection("adjustments").document()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val allSourceAdjs = freshAdjustments.filter { it.sourceExpenseId == expenseId }
            val lateAdjustments = allSourceAdjs.filter { it.type == "LATE_EXPENSE" }
            require(lateAdjustments.isNotEmpty()) { "No late-expense adjustment found for this expense." }

            val netDeltas = mutableMapOf<String, Long>()
            allSourceAdjs.forEach { adj ->
                adj.parsedMemberDeltasPaise().forEach { (mId, delta) ->
                    netDeltas[mId] = (netDeltas[mId] ?: 0L) + delta
                }
            }
            val reversedDeltas = netDeltas
                .mapValues { -it.value }
                .filterValues { it != 0L }
            if (reversedDeltas.isEmpty()) return Result.success(Unit)
            check(reversedDeltas.values.sum() == 0L) { "Reversal adjustment violates zero-sum invariant." }

            val latestLateAdj = lateAdjustments.last()
            val netAmountPaise = kotlin.math.abs(reversedDeltas.values.filter { it > 0L }.sum()).coerceAtLeast(1L)

            trackWrite("TX_RECONCILE_LATE_REVERSAL", defaultReversalRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val expense = tx.get(expenseRef).toObject(PanguExpense::class.java)
                        ?: throw IllegalStateException("Expense not found")
                    val defaultSnap = tx.get(defaultReversalRef)
                    require(expense.deleted) { "Only deleted late-entry expenses can be reconciled here." }

                    val useFallbackDoc = defaultSnap.exists()
                    val targetAdjustmentRef = if (useFallbackDoc) fallbackReversalRef else defaultReversalRef
                    val targetCycleId = if (latestLateAdj.cycleId in group.closedCycles) {
                        group.activeCycleId
                    } else {
                        latestLateAdj.cycleId.ifBlank { group.activeCycleId }
                    }
                    val origCycle = latestLateAdj.originalCycleId
                        .ifBlank { expense.originalCycleId }
                        .ifBlank { targetCycleId }
                    val idempotencyKey = if (useFallbackDoc) {
                        "late-expense-reconcile-delete:$expenseId:${auditRef.id}"
                    } else {
                        "late-expense-reconcile-delete:$expenseId"
                    }
                    val syntheticReversal = com.example.domain.accounting.LedgerAdjustmentEntry(
                        id = targetAdjustmentRef.id,
                        cycleId = targetCycleId,
                        originalCycleId = origCycle,
                        type = "EXPENSE_REVERSAL",
                        memberDeltasPaise = reversedDeltas,
                        idempotencyKey = idempotencyKey
                    )
                    val allLedgerExpenses = freshExpenses.map { it.toLedgerEntry() }
                    val allLedgerSettlements = freshSettlements.map { it.toLedgerEntry() }
                    val allLedgerAdjustments = freshAdjustments.map { it.toLedgerEntry() } + syntheticReversal
                    val storedOpenings = group.openingBalancesByCycle.mapValues { (cycle, _) ->
                        group.parsedOpeningBalances(cycle)
                    }
                    val expectedActiveOpening = MonthlyRolloverManager.computeExpectedOpeningBalances(
                        targetCycleId = group.activeCycleId,
                        closedCycles = group.closedCycles,
                        storedOpeningsByCycle = storedOpenings,
                        memberIds = group.members.keys,
                        expenses = allLedgerExpenses,
                        settlements = allLedgerSettlements,
                        adjustments = allLedgerAdjustments
                    )
                    val updatedOpeningsByCycle = storedOpenings
                        .mapValues { (_, map) -> map.filterValues { it != 0L } }
                        .toMutableMap()
                    updatedOpeningsByCycle[group.activeCycleId] = expectedActiveOpening

                    val activeSummary = MonthlyRolloverManager.computeCycleSummary(
                        cycleId = group.activeCycleId,
                        memberIds = group.members.keys,
                        openingBalancesPaise = expectedActiveOpening,
                        expenses = allLedgerExpenses,
                        settlements = allLedgerSettlements,
                        adjustments = allLedgerAdjustments
                    )
                    tx.set(targetAdjustmentRef, mapOf(
                        "groupId" to groupId,
                        "cycleId" to targetCycleId,
                        "originalCycleId" to origCycle,
                        "type" to "EXPENSE_REVERSAL",
                        "sourceExpenseId" to expenseId,
                        "amountPaise" to -netAmountPaise,
                        "memberDeltasPaise" to reversedDeltas,
                        "idempotencyKey" to idempotencyKey,
                        "reason" to "Reverse previously deleted late expense \"${expense.title}\" from ${MonthlyRolloverManager.formatCycleLabel(origCycle)}".take(300),
                        "createdBy" to uid,
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
                    tx.update(groupRef, mapOf(
                        "openingBalancesByCycle" to updatedOpeningsByCycle,
                        "memberBalancesPaise" to activeSummary.closingBalancesPaise,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                    tx.set(auditRef, buildAuditPayload(
                        groupId = groupId,
                        cycleId = targetCycleId,
                        actionType = AuditActionType.EXPENSE_DELETED,
                        targetId = expenseId,
                        targetLabel = "Reconciled reversal: ${expense.title}",
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = mapOf(
                            "sourceExpenseId" to expenseId,
                            "unreversedLateAdjustmentPaise" to netAmountPaise.toString()
                        ),
                        afterState = mapOf(
                            "reversalAdjustmentId" to targetAdjustmentRef.id,
                            "reversalAmountPaise" to (-netAmountPaise).toString(),
                            "memberDeltasPaise" to reversedDeltas.entries.joinToString { "${it.key}:${it.value}" }
                        ),
                        memberUids = group.memberUids
                    ))
                    tx.set(msgRef, mapOf(
                        "groupId" to groupId,
                        "cycleId" to targetCycleId,
                        "type" to "LATE_EXPENSE_ADJUSTMENT",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to "Reconciled missing reversal for deleted late expense \"${expense.title}\" (${PaiseFormatter.formatInr(netAmountPaise)}). Balances are now synced.",
                        "metadata" to mapOf(
                            "expenseId" to expenseId,
                            "reversalAdjustmentId" to targetAdjustmentRef.id,
                            "originalCycleId" to origCycle
                        ),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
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

    /**
     * Recomputes the group's carry-forward chain and active-cycle double-entry closing balances from server ledger collections
     * and atomically updates `openingBalancesByCycle` and `memberBalancesPaise` when stored summary balances have drifted.
     */
    suspend fun reconcileGroupBalances(groupId: String): Result<Boolean> =
        reconcileCarryForwardAndBalances(groupId)

    /**
     * Reconstructs the carry-forward chain across every closed cycle -> active cycle and heals both
     * `openingBalancesByCycle` and `memberBalancesPaise` atomically.
     */
    suspend fun reconcileCarryForwardAndBalances(groupId: String): Result<Boolean> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            requireUserId()
            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val ledgerExpenses = freshExpenses.map { it.toLedgerEntry() }
            val ledgerSettlements = freshSettlements.map { it.toLedgerEntry() }
            val ledgerAdjustments = freshAdjustments.map { it.toLedgerEntry() }

            val changed = trackWrite("TX_RECONCILE_CARRY_FORWARD", groupRef.path, "openingBalancesByCycle") {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")

                    val sortedClosed = group.closedCycles
                        .distinct()
                        .sortedWith { a, b -> MonthlyRolloverManager.compareCycles(a, b) }
                    val storedOpenings = group.openingBalancesByCycle.mapValues { (cycle, _) ->
                        group.parsedOpeningBalances(cycle)
                    }
                    val rebuiltOpenings = linkedMapOf<String, Map<String, Long>>()
                    if (sortedClosed.isNotEmpty()) {
                        var carry = storedOpenings[sortedClosed.first()]?.filterValues { it != 0L }.orEmpty()
                        rebuiltOpenings[sortedClosed.first()] = carry
                        for (cycle in sortedClosed) {
                            val summary = MonthlyRolloverManager.computeCycleSummary(
                                cycleId = cycle,
                                memberIds = group.members.keys,
                                openingBalancesPaise = carry,
                                expenses = ledgerExpenses,
                                settlements = ledgerSettlements,
                                adjustments = ledgerAdjustments
                            )
                            carry = summary.carryForwardBalancesPaise
                            rebuiltOpenings[summary.nextCycleId] = carry
                        }
                        rebuiltOpenings[group.activeCycleId] = MonthlyRolloverManager.computeExpectedOpeningBalances(
                            targetCycleId = group.activeCycleId,
                            closedCycles = sortedClosed,
                            storedOpeningsByCycle = storedOpenings,
                            memberIds = group.members.keys,
                            expenses = ledgerExpenses,
                            settlements = ledgerSettlements,
                            adjustments = ledgerAdjustments
                        )
                    } else {
                        rebuiltOpenings[group.activeCycleId] = storedOpenings[group.activeCycleId]?.filterValues { it != 0L }.orEmpty()
                    }

                    val activeOpening = rebuiltOpenings[group.activeCycleId].orEmpty()
                    val activeSummary = MonthlyRolloverManager.computeCycleSummary(
                        cycleId = group.activeCycleId,
                        memberIds = group.members.keys,
                        openingBalancesPaise = activeOpening,
                        expenses = ledgerExpenses,
                        settlements = ledgerSettlements,
                        adjustments = ledgerAdjustments
                    )

                    val storedNonZero = group.parsedMemberBalances().filterValues { it != 0L }
                    val computedNonZero = activeSummary.closingBalancesPaise.filterValues { it != 0L }
                    val cleanStoredOpenings = storedOpenings.mapValues { (_, m) -> m.filterValues { it != 0L } }
                    val cleanRebuiltOpenings = rebuiltOpenings.mapValues { (_, m) -> m.filterValues { it != 0L } }

                    if (storedNonZero == computedNonZero && cleanStoredOpenings == cleanRebuiltOpenings) {
                        false
                    } else {
                        tx.update(
                            groupRef,
                            mapOf(
                                "openingBalancesByCycle" to rebuiltOpenings,
                                "memberBalancesPaise" to activeSummary.closingBalancesPaise,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }.await()
            }
            Result.success(changed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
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
            val msgRef = groupRef.collection("messages").document()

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
                tx.set(msgRef, mapOf(
                    "groupId" to groupId,
                    "cycleId" to group.activeCycleId,
                    "type" to "SETTLEMENT_UPDATE",
                    "senderId" to uid,
                    "senderName" to actorName,
                    "body" to "$fromName initiated a settlement of ${PaiseFormatter.formatInr(actualPaidPaise)} to $toName. Awaiting confirmation.",
                    "metadata" to mapOf("settlementId" to settlementRef.id, "status" to "PENDING_CONFIRMATION"),
                    "memberUids" to group.memberUids,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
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

                require(settlement.cycleId == group.activeCycleId && settlement.cycleId !in group.closedCycles) {
                    "This pending settlement is from a closed month (${MonthlyRolloverManager.formatCycleLabel(settlement.cycleId)}). Cancel it and record/confirm the payment in ${MonthlyRolloverManager.formatCycleLabel(group.activeCycleId)} to keep carry-forward balances accurate."
                }
                val updatedBalances = group.parsedMemberBalances().toMutableMap()
                updatedBalances[settlement.fromMemberId] =
                    (updatedBalances[settlement.fromMemberId] ?: 0L) + finalPaid
                updatedBalances[settlement.toMemberId] =
                    (updatedBalances[settlement.toMemberId] ?: 0L) - finalPaid
                check(updatedBalances.values.sum() == 0L) { "Zero-sum invariant failed during settlement confirmation." }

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
    /**
     * Append-only correction for a confirmed settlement.
     * The original settlement document is never updated. The delta is posted to the
     * active cycle when its original cycle is closed, otherwise to its original cycle.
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
            val adjustmentRef = groupRef.collection("adjustments").document()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            trackWrite("TX_CORRECT_SETTLEMENT_APPEND_ADJUSTMENT", settlementRef.path, cleanReason) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                    val settlement = tx.get(settlementRef).toObject(PanguSettlement::class.java)
                        ?: throw IllegalStateException("Settlement not found")
                    require(settlement.parsedStatus() == SettlementStatus.CONFIRMED) {
                        "Only confirmed settlements can be corrected. Confirm pending payments first."
                    }
                    require(settlement.fromMemberId != settlement.toMemberId) {
                        "Settlement payer and recipient must be different."
                    }

                    val delta = newActualPaidPaise - settlement.actualPaidPaise
                    require(delta != 0L) { "The corrected amount is unchanged." }
                    val targetCycleId = if (settlement.cycleId in group.closedCycles) {
                        group.activeCycleId
                    } else settlement.cycleId
                    val signedDeltas = mapOf(
                        settlement.fromMemberId to delta,
                        settlement.toMemberId to -delta
                    )
                    check(signedDeltas.values.sum() == 0L) { "Adjustment must be zero-sum." }

                    // Read-only update to current aggregate balances. Historical settlement remains untouched.
                    val updatedBalances = group.parsedMemberBalances().toMutableMap()
                    if (targetCycleId == group.activeCycleId) {
                        updatedBalances[settlement.fromMemberId] =
                            (updatedBalances[settlement.fromMemberId] ?: 0L) + delta
                        updatedBalances[settlement.toMemberId] =
                            (updatedBalances[settlement.toMemberId] ?: 0L) - delta
                        check(updatedBalances.values.sum() == 0L) {
                            "Zero-sum invariant failed after settlement adjustment."
                        }
                    }

                    tx.set(adjustmentRef, mapOf(
                        "groupId" to groupId,
                        "cycleId" to targetCycleId,
                        "originalCycleId" to settlement.cycleId,
                        "type" to "SETTLEMENT_CORRECTION",
                        "sourceSettlementId" to settlementId,
                        "amountPaise" to delta,
                        "memberDeltasPaise" to signedDeltas,
                        "idempotencyKey" to "settlement-correction:$settlementId:${adjustmentRef.id}",
                        "reason" to cleanReason,
                        "createdBy" to uid,
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
                    if (targetCycleId == group.activeCycleId) {
                        tx.update(groupRef, mapOf(
                            "memberBalancesPaise" to updatedBalances,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ))
                    }
                    tx.set(auditRef, buildAuditPayload(
                        groupId = groupId,
                        cycleId = targetCycleId,
                        actionType = AuditActionType.SETTLEMENT_UPDATED,
                        targetId = settlementId,
                        targetLabel = "Settlement correction",
                        actorId = uid,
                        actorName = actorName,
                        reason = cleanReason,
                        beforeState = mapOf(
                            "originalCycleId" to settlement.cycleId,
                            "actualPaidPaise" to settlement.actualPaidPaise.toString()
                        ),
                        afterState = mapOf(
                            "adjustmentPaise" to delta.toString(),
                            "newEffectivePaidPaise" to newActualPaidPaise.toString(),
                            "postedCycleId" to targetCycleId
                        ),
                        memberUids = group.memberUids
                    ))
                    tx.set(msgRef, mapOf(
                        "groupId" to groupId,
                        "cycleId" to targetCycleId,
                        "type" to "SETTLEMENT_ADJUSTMENT",
                        "senderId" to uid,
                        "senderName" to actorName,
                        "body" to "A settlement correction of ${PaiseFormatter.formatInr(kotlin.math.abs(delta))} was posted as a separate adjustment. Original settlement remains unchanged.",
                        "metadata" to mapOf("settlementId" to settlementId, "adjustmentId" to adjustmentRef.id),
                        "memberUids" to group.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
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
            val msgRef = groupRef.collection("messages").document()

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
                tx.set(msgRef, mapOf(
                    "groupId" to groupId,
                    "cycleId" to settlement.cycleId,
                    "type" to "SETTLEMENT_UPDATE",
                    "senderId" to uid,
                    "senderName" to actorName,
                    "body" to "Pending settlement from ${memberNames[settlement.fromMemberId] ?: settlement.fromMemberId} to ${memberNames[settlement.toMemberId] ?: settlement.toMemberId} was cancelled.",
                    "metadata" to mapOf("settlementId" to settlementId, "status" to "CANCELLED"),
                    "memberUids" to group.memberUids,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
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
        adjustments: List<PanguLedgerAdjustment> = emptyList(),
        isAutoRollover: Boolean = false
    ): Result<MonthlyCycleSummary> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val ledgerExpenses = freshExpenses.map { it.toLedgerEntry() }
            val ledgerSettlements = freshSettlements.map { it.toLedgerEntry() }
            val ledgerAdjustments = freshAdjustments.map { it.toLedgerEntry() }

            val computedSummary = trackWrite("TX_MONTHLY_ROLLOVER", groupRef.path, cycleId) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found")
                require(group.activeCycleId == cycleId) {
                    "Cycle $cycleId is no longer the active cycle (${group.activeCycleId})."
                }
                require(cycleId !in group.closedCycles) { "Cycle $cycleId is already closed." }

                val memberIds = group.members.keys
                val storedOpenings = group.openingBalancesByCycle.mapValues { (c, _) ->
                    group.parsedOpeningBalances(c)
                }
                val openingBalances = if (group.closedCycles.isNotEmpty()) {
                    MonthlyRolloverManager.computeExpectedOpeningBalances(
                        targetCycleId = cycleId,
                        closedCycles = group.closedCycles,
                        storedOpeningsByCycle = storedOpenings,
                        memberIds = memberIds,
                        expenses = ledgerExpenses,
                        settlements = ledgerSettlements,
                        adjustments = ledgerAdjustments
                    )
                } else {
                    group.parsedOpeningBalances(cycleId)
                }

                val summary = MonthlyRolloverManager.computeCycleSummary(
                    cycleId = cycleId,
                    memberIds = memberIds,
                    openingBalancesPaise = openingBalances,
                    expenses = ledgerExpenses,
                    settlements = ledgerSettlements,
                    adjustments = ledgerAdjustments
                )

                val nextSummary = MonthlyRolloverManager.computeCycleSummary(
                    cycleId = summary.nextCycleId,
                    memberIds = memberIds,
                    openingBalancesPaise = summary.carryForwardBalancesPaise,
                    expenses = ledgerExpenses,
                    settlements = ledgerSettlements,
                    adjustments = ledgerAdjustments
                )

                val memberNames = group.memberNamesMap()
                val updatedOpeningsByCycle = storedOpenings
                    .mapValues { (_, map) -> map.filterValues { it != 0L } }
                    .toMutableMap()
                updatedOpeningsByCycle[cycleId] = openingBalances.filterValues { it != 0L }
                updatedOpeningsByCycle[summary.nextCycleId] = summary.carryForwardBalancesPaise

                val updatedClosedCycles = (group.closedCycles + cycleId).distinct()
                val carryForwardBody = MonthlyRolloverManager.buildCarryForwardSummaryBody(summary, memberNames)

                val beforeState = buildMap {
                    put("activeCycleId", cycleId)
                    put("openingSum", PaiseFormatter.formatInr(summary.openingZeroSumPaise))
                    put("regularSpend", PaiseFormatter.formatInr(summary.regularSpendPaise))
                    put("lateSpend", PaiseFormatter.formatInr(summary.lateSpendPaise))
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
                        "memberBalancesPaise" to nextSummary.closingBalancesPaise,
                        "pendingRolloverRevert" to null,
                        "autoRolloverPausedCycle" to null,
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

    // --- Reversible Close Month (Owner Direct / Owner Approval / 2-Member Approval) ---

    suspend fun requestRevertCloseMonth(
        groupId: String,
        targetCycleId: String,
        reason: String,
        directOwnerRevert: Boolean = false
    ): Result<Boolean> {
        val trimmedReason = reason.trim().take(300)
        if (trimmedReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a reason to revert this closed month."))
        }
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName().take(80).ifBlank { "Member" }
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val executedImmediately = trackWrite("TX_REQUEST_ROLLOVER_REVERT", groupRef.path, targetCycleId) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    val latestClosed = group.closedCycles.lastOrNull()
                    require(latestClosed == targetCycleId) {
                        "Only the most recently closed month can be reverted."
                    }
                    val activeLinkedCount = group.parsedMembers().count { it.active && it.uid.isNotBlank() }
                    val isOwner = group.createdBy == uid
                    val canExecuteImmediately = activeLinkedCount <= 1 || (directOwnerRevert && isOwner)

                    if (canExecuteImmediately) {
                        val syntheticReq = RolloverRevertRequest(
                            targetCycleId = targetCycleId,
                            fromActiveCycleId = group.activeCycleId,
                            reason = trimmedReason,
                            requestedByUid = uid,
                            requestedByName = actorName,
                            requestedAtMillis = System.currentTimeMillis()
                        )
                        executeRevertCloseMonthTransaction(
                            tx = tx,
                            groupRef = groupRef,
                            group = group,
                            req = syntheticReq,
                            approverUid = uid,
                            approverName = actorName,
                            freshExpenses = freshExpenses,
                            freshSettlements = freshSettlements,
                            freshAdjustments = freshAdjustments,
                            auditRef = auditRef,
                            msgRef = msgRef
                        )
                        true
                    } else {
                        val fromActive = group.activeCycleId
                        val request = RolloverRevertRequest(
                            targetCycleId = targetCycleId,
                            fromActiveCycleId = fromActive,
                            reason = trimmedReason,
                            requestedByUid = uid,
                            requestedByName = actorName,
                            requestedAtMillis = System.currentTimeMillis()
                        )
                        tx.update(
                            groupRef,
                            mapOf(
                                "pendingRolloverRevert" to request.toMap(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val fromLabel = MonthlyRolloverManager.formatCycleLabel(fromActive)
                        val targetLabel = MonthlyRolloverManager.formatCycleLabel(targetCycleId)
                        tx.set(
                            msgRef,
                            mapOf(
                                "groupId" to groupId,
                                "cycleId" to fromActive,
                                "type" to "CARRY_FORWARD",
                                "senderId" to uid,
                                "senderName" to actorName,
                                "body" to "Revert Close Month requested by $actorName: $fromLabel ↩ $targetLabel. Reason: \"$trimmedReason\". Owner or another active member can approve to reopen $targetLabel.",
                                "metadata" to mapOf(
                                    "revertRequestTarget" to targetCycleId,
                                    "revertRequestFrom" to fromActive,
                                    "requestedBy" to actorName
                                ),
                                "memberUids" to group.memberUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        false
                    }
                }.await()
            }
            Result.success(executedImmediately)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelOrRejectRevertCloseMonth(
        groupId: String,
        isReject: Boolean
    ): Result<Unit> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            trackWrite(
                if (isReject) "TX_REJECT_ROLLOVER_REVERT" else "TX_CANCEL_ROLLOVER_REVERT",
                groupRef.path,
                uid
            ) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    if (group.pendingRolloverRevert != null) {
                        tx.update(
                            groupRef,
                            mapOf(
                                "pendingRolloverRevert" to null,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun approveRevertCloseMonth(groupId: String): Result<String> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val approverName = currentActorName().take(80).ifBlank { "Member" }
            val auditRef = groupRef.collection("audit_logs").document()
            val msgRef = groupRef.collection("messages").document()

            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val reopenedCycle = trackWrite("TX_APPROVE_ROLLOVER_REVERT", groupRef.path, uid) {
                db.runTransaction { tx ->
                    val group = tx.get(groupRef).toObject(PanguGroup::class.java)
                        ?: throw IllegalStateException("Group not found.")
                    val req = group.pendingRolloverRevert
                        ?: throw IllegalStateException("No pending revert request found.")
                    val activeLinkedCount = group.parsedMembers().count { it.active && it.uid.isNotBlank() }
                    val isOwner = group.createdBy == uid
                    require(isOwner || activeLinkedCount <= 1 || req.requestedByUid != uid) {
                        "Approval required from the group owner or another active member."
                    }
                    executeRevertCloseMonthTransaction(
                        tx = tx,
                        groupRef = groupRef,
                        group = group,
                        req = req,
                        approverUid = uid,
                        approverName = approverName,
                        freshExpenses = freshExpenses,
                        freshSettlements = freshSettlements,
                        freshAdjustments = freshAdjustments,
                        auditRef = auditRef,
                        msgRef = msgRef
                    )
                }.await()
            }
            Result.success(reopenedCycle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, groupRef.path)
            Result.failure(e)
        }
    }

    private fun executeRevertCloseMonthTransaction(
        tx: Transaction,
        groupRef: DocumentReference,
        group: PanguGroup,
        req: RolloverRevertRequest,
        approverUid: String,
        approverName: String,
        freshExpenses: List<PanguExpense>,
        freshSettlements: List<PanguSettlement>,
        freshAdjustments: List<PanguLedgerAdjustment>,
        auditRef: DocumentReference,
        msgRef: DocumentReference
    ): String {
        val latestClosed = group.closedCycles.lastOrNull()
        require(latestClosed == req.targetCycleId && group.activeCycleId == req.fromActiveCycleId) {
            "Cycle state changed since this request was created. Please cancel and retry."
        }
        val fromActive = req.fromActiveCycleId
        val targetCycle = req.targetCycleId

        val updatedExpenseById = freshExpenses.associateBy { it.id }.toMutableMap()
        val migratedExpenseIds = mutableSetOf<String>()
        var migratedExpensesCount = 0
        var migratedSettlementsCount = 0
        var migratedAdjustmentsCount = 0
        var foldedReversalsCount = 0

        // 1) Migrate active-cycle expenses back into reopened targetCycle
        freshExpenses.filter { !it.deleted && it.cycleId == fromActive }.forEach { exp ->
            val hasLateMeta = exp.originalCycleId.isNotBlank() && (exp.expenseDateMillis ?: 0L) > 0L
            val staysLate = hasLateMeta && exp.originalCycleId != targetCycle
            val expensePatch = mutableMapOf<String, Any>(
                "cycleId" to targetCycle,
                "updatedBy" to approverUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hasLateMeta) {
                expensePatch["isLateEntry"] = staysLate
            }
            tx.update(
                groupRef.collection("expenses").document(exp.id),
                expensePatch
            )
            updatedExpenseById[exp.id] = exp.copy(cycleId = targetCycle, isLateEntry = staysLate)
            migratedExpenseIds.add(exp.id)
            migratedExpensesCount++
        }

        // 2) Migrate active-cycle settlements back into reopened targetCycle
        val updatedSettlements = freshSettlements.map { stl ->
            if (stl.cycleId == fromActive) {
                tx.update(
                    groupRef.collection("settlements").document(stl.id),
                    mapOf(
                        "cycleId" to targetCycle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                migratedSettlementsCount++
                stl.copy(cycleId = targetCycle)
            } else {
                stl
            }
        }

        // 3) Migrate or fold active-cycle adjustments & close-cycle reversals cleanly
        val adjustmentDecisions = MonthlyRolloverManager.planRevertAdjustments(
            fromActiveCycleId = fromActive,
            targetCycleId = targetCycle,
            preRevertExpenses = freshExpenses.map { exp ->
                MonthlyRolloverManager.RevertExpenseSnapshot(
                    id = exp.id,
                    cycleId = exp.cycleId,
                    originalCycleId = exp.originalCycleId,
                    deleted = exp.deleted
                )
            },
            migratedExpenseIds = migratedExpenseIds,
            adjustments = freshAdjustments.map { adj ->
                MonthlyRolloverManager.RevertAdjustmentSnapshot(
                    id = adj.id,
                    cycleId = adj.cycleId,
                    type = adj.type,
                    sourceExpenseId = adj.sourceExpenseId,
                    memberDeltasPaise = adj.parsedMemberDeltasPaise(),
                    idempotencyKey = adj.idempotencyKey
                )
            }
        ).associateBy { it.adjustmentId }

        val updatedAdjustments = mutableListOf<PanguLedgerAdjustment>()
        val deletedExpenseIdsMarked = mutableSetOf<String>()
        freshAdjustments.forEach { adj ->
            if (adj.cycleId != fromActive) {
                updatedAdjustments.add(adj)
                return@forEach
            }
            val adjRef = groupRef.collection("adjustments").document(adj.id)
            val decision = adjustmentDecisions[adj.id]
            val srcExp = adj.sourceExpenseId.takeIf { it.isNotBlank() }?.let { updatedExpenseById[it] }
            if (decision?.markSourceExpenseDeleted == true && srcExp != null &&
                !srcExp.deleted && deletedExpenseIdsMarked.add(srcExp.id)
            ) {
                tx.update(
                    groupRef.collection("expenses").document(srcExp.id),
                    mapOf(
                        "deleted" to true,
                        "updatedBy" to approverUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                updatedExpenseById[srcExp.id] = srcExp.copy(deleted = true)
            }
            if (decision?.disposition == MonthlyRolloverManager.RevertAdjustmentDisposition.DELETE_ADJUSTMENT) {
                tx.delete(adjRef)
                foldedReversalsCount++
            } else {
                tx.update(adjRef, mapOf("cycleId" to targetCycle))
                updatedAdjustments.add(adj.copy(cycleId = targetCycle))
                migratedAdjustmentsCount++
            }
        }

        val finalExpensesList = updatedExpenseById.values.map { it.toLedgerEntry() }
        val finalSettlementsList = updatedSettlements.map { it.toLedgerEntry() }
        val finalAdjustmentsList = updatedAdjustments.map { it.toLedgerEntry() }

        val updatedClosedCycles = group.closedCycles.dropLast(1)
        val storedOpenings = group.openingBalancesByCycle.mapValues { (cycle, _) ->
            group.parsedOpeningBalances(cycle)
        }
        val targetOpening = if (updatedClosedCycles.isNotEmpty()) {
            MonthlyRolloverManager.computeExpectedOpeningBalances(
                targetCycleId = targetCycle,
                closedCycles = updatedClosedCycles,
                storedOpeningsByCycle = storedOpenings,
                memberIds = group.members.keys,
                expenses = finalExpensesList,
                settlements = finalSettlementsList,
                adjustments = finalAdjustmentsList
            )
        } else {
            group.parsedOpeningBalances(targetCycle).filterValues { it != 0L }
        }

        val reopenedSummary = MonthlyRolloverManager.computeCycleSummary(
            cycleId = targetCycle,
            memberIds = group.members.keys,
            openingBalancesPaise = targetOpening,
            expenses = finalExpensesList,
            settlements = finalSettlementsList,
            adjustments = finalAdjustmentsList
        )

        val updatedOpeningsByCycle = storedOpenings
            .mapValues { (_, map) -> map.filterValues { it != 0L } }
            .toMutableMap()
        updatedOpeningsByCycle[targetCycle] = targetOpening
        updatedOpeningsByCycle.remove(fromActive)

        val fromLabel = MonthlyRolloverManager.formatCycleLabel(fromActive)
        val targetLabel = MonthlyRolloverManager.formatCycleLabel(targetCycle)
        val currencyCode = group.currency.ifBlank { "INR" }
        val migratedNote = buildString {
            val parts = mutableListOf<String>()
            if (migratedExpensesCount > 0) parts += "$migratedExpensesCount expense(s)"
            if (migratedSettlementsCount > 0) parts += "$migratedSettlementsCount settlement(s)"
            if (migratedAdjustmentsCount > 0) parts += "$migratedAdjustmentsCount adjustment(s)"
            if (foldedReversalsCount > 0) parts += "$foldedReversalsCount folded reversal(s)"
            if (parts.isNotEmpty()) append(" Moved/folded ${parts.joinToString(", ")} into $targetLabel.")
        }

        tx.update(
            groupRef,
            mapOf(
                "activeCycleId" to targetCycle,
                "closedCycles" to updatedClosedCycles,
                "openingBalancesByCycle" to updatedOpeningsByCycle,
                "memberBalancesPaise" to reopenedSummary.closingBalancesPaise,
                "pendingRolloverRevert" to null,
                "autoRolloverPausedCycle" to targetCycle,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        tx.set(
            msgRef,
            mapOf(
                "groupId" to group.id,
                "cycleId" to targetCycle,
                "type" to "CARRY_FORWARD",
                "senderId" to approverUid,
                "senderName" to approverName,
                "body" to "Month close reverted: $fromLabel → $targetLabel (Requested by ${req.requestedByName}, confirmed by $approverName). Reason: ${req.reason}.$migratedNote Auto-rollover paused until you manually close $targetLabel again.",
                "metadata" to mapOf(
                    "revertedFromCycle" to fromActive,
                    "reopenedCycle" to targetCycle,
                    "requestedBy" to req.requestedByName,
                    "approvedBy" to approverName,
                    "migratedCount" to (migratedExpensesCount + migratedSettlementsCount + migratedAdjustmentsCount + foldedReversalsCount).toString()
                ),
                "memberUids" to group.memberUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        tx.set(
            auditRef,
            buildAuditPayload(
                groupId = group.id,
                cycleId = targetCycle,
                actionType = AuditActionType.MONTHLY_ROLLOVER_REVERTED,
                targetId = targetCycle,
                targetLabel = "$fromLabel ↩ $targetLabel",
                actorId = approverUid,
                actorName = approverName,
                reason = "Reverted by ${req.requestedByName} & $approverName: ${req.reason}".take(300),
                beforeState = mapOf(
                    "activeCycleId" to fromActive,
                    "closedCycle" to targetCycle,
                    "requestedBy" to req.requestedByName
                ),
                afterState = mapOf(
                    "activeCycleId" to targetCycle,
                    "reopenedSum" to com.example.domain.accounting.PanguCurrency.format(
                        reopenedSummary.closingZeroSumPaise,
                        currencyCode
                    ),
                    "migratedEntries" to (migratedExpensesCount + migratedSettlementsCount + migratedAdjustmentsCount).toString(),
                    "foldedReversals" to foldedReversalsCount.toString(),
                    "approvedBy" to approverName
                ),
                memberUids = group.memberUids
            )
        )
        return targetCycle
    }

    // --- Group Chat ---

    private val settlementReminderDispatcher = PanguSettlementReminderDispatcher(auth)

    private suspend fun requestSettlementPush(groupId: String, messageId: String): Boolean {
        val result = settlementReminderDispatcher.dispatch(groupId, messageId)
        if (result.status != PanguSettlementReminderDispatcher.Status.SENT) {
            Log.w("PanguRepository", "Settlement reminder push was not sent: ${result.detail}")
        }
        return result.status == PanguSettlementReminderDispatcher.Status.SENT
    }

    /**
     * Posts a group settlement reminder. The message targets only active members who
     * participate in an outstanding simplified debt; settled members are excluded from
     * the FCM recipient UID list. The reminder body shows each unsettled member's own
     * payable and receivable totals.
     */
    suspend fun sendSettlementReminder(groupId: String): Result<Pair<Int, Boolean>> {
        val groupRef = db.collection("groups").document(groupId)
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()
            val group = groupRef.get().await().toObject(PanguGroup::class.java)
                ?: throw IllegalStateException("Group not found")
            require(uid in group.memberUids) { "Only active group members can send a settlement reminder." }

            val activeMembers = group.parsedMembers().filter { it.active }
            val freshExpenses = runCatching {
                groupRef.collection("expenses").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("expenses").get().await() }
                .toObjects(PanguExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshSettlements = runCatching {
                groupRef.collection("settlements").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("settlements").get().await() }
                .toObjects(PanguSettlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val freshAdjustments = runCatching {
                groupRef.collection("adjustments").get(Source.SERVER).await()
            }.getOrElse { groupRef.collection("adjustments").get().await() }
                .toObjects(PanguLedgerAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val ledgerExpenses = freshExpenses.map { it.toLedgerEntry() }
            val ledgerSettlements = freshSettlements.map { it.toLedgerEntry() }
            val ledgerAdjustments = freshAdjustments.map { it.toLedgerEntry() }
            val storedOpenings = group.openingBalancesByCycle.mapValues { (cycle, _) ->
                group.parsedOpeningBalances(cycle)
            }
            val expectedOpening = MonthlyRolloverManager.computeExpectedOpeningBalances(
                targetCycleId = group.activeCycleId,
                closedCycles = group.closedCycles,
                storedOpeningsByCycle = storedOpenings,
                memberIds = group.members.keys,
                expenses = ledgerExpenses,
                settlements = ledgerSettlements,
                adjustments = ledgerAdjustments
            )
            val activeSummary = MonthlyRolloverManager.computeCycleSummary(
                cycleId = group.activeCycleId,
                memberIds = group.members.keys,
                openingBalancesPaise = expectedOpening,
                expenses = ledgerExpenses,
                settlements = ledgerSettlements,
                adjustments = ledgerAdjustments
            )
            val debts = SettlementEngine.simplifyDebts(activeSummary.closingBalancesPaise)
            require(debts.isNotEmpty()) { "Everyone in this group is settled. No reminder is needed." }

            val unsettledIds = debts.flatMap { listOf(it.fromMemberId, it.toMemberId) }.toSet()
            val unsettledMembers = activeMembers.filter { it.memberId in unsettledIds }
            require(unsettledMembers.isNotEmpty()) { "No active unsettled members were found." }

            val lines = unsettledMembers.map { member ->
                val payable = debts.filter { it.fromMemberId == member.memberId }.sumOf { it.amountPaise }
                val receivable = debts.filter { it.toMemberId == member.memberId }.sumOf { it.amountPaise }
                val payText = PaiseFormatter.formatInr(payable)
                val receiveText = PaiseFormatter.formatInr(receivable)
                "${member.name}: Pay $payText • Receive $receiveText"
            }
            val header = "SETTLEMENT REMINDER • ${group.name} • ${group.activeCycleId}\n"
            val fullBody = header + lines.joinToString("\n")
            val cleanBody = if (fullBody.length <= 1500) {
                fullBody
            } else {
                val included = mutableListOf<String>()
                var used = header.length
                for (line in lines) {
                    val extra = line.length + if (included.isEmpty()) 0 else 1
                    if (used + extra + 45 > 1500) break
                    included += line
                    used += extra
                }
                val omitted = lines.size - included.size
                header + included.joinToString("\n") +
                    "\n…and $omitted more unsettled members. Open the group for the full balance details."
            }

            // Include the sender for Firestore's sender-membership validation. The
            // notification trigger excludes senderId and therefore pushes only to
            // other unsettled members with registered FCM tokens.
            val recipientUids = (unsettledMembers.map { it.uid }.filter { it.isNotBlank() } + uid).distinct()
            val msgRef = groupRef.collection("messages").document()
            msgRef.set(
                mapOf(
                    "groupId" to groupId,
                    "cycleId" to group.activeCycleId,
                    "type" to "TEXT",
                    "senderId" to uid,
                    "senderName" to actorName,
                    "body" to cleanBody,
                    "memberUids" to recipientUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val pushAccepted = requestSettlementPush(groupId, msgRef.id)
            Result.success(unsettledMembers.size to pushAccepted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${groupRef.path}/messages")
            Result.failure(e)
        }
    }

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

internal fun resolveUserEmail(
    primaryEmail: String?,
    providerEmails: List<String?> = emptyList()
): String {
    val candidates = sequenceOf(primaryEmail) + providerEmails.asSequence()
    return candidates
        .mapNotNull { it?.trim() }
        .firstOrNull { value ->
            value.isNotBlank() &&
                !value.equals("member@pangu.app", ignoreCase = true) &&
                value.contains("@")
        }
        .orEmpty()
}
