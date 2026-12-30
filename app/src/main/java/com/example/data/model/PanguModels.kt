package com.example.data.model

import androidx.annotation.Keep
import com.example.domain.accounting.ExpenseLedgerEntry
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.SettlementLedgerEntry
import com.example.domain.accounting.SettlementStatus
import com.example.domain.accounting.SettlementVarianceType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val upiId: String = "",
    val photoDataUrl: String = "",
    val notificationsEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8,
    val selectedTheme: String = "PEACOCK_TEAL",
    val selectedLayout: String = "CLASSIC_LEDGER",
    // Read-only subscription fields — written ONLY by verified app owner / Admin SDK during testing.
    val planTier: String = "FREE",
    val planStatus: String = "ACTIVE",
    val planSource: String = "",
    val isFounder: Boolean = false,
    val planStartsAt: Timestamp? = null,
    val planExpiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasPremiumAccess(billingEnforced: Boolean = BILLING_ENFORCED): Boolean {
        if (!billingEnforced) return true
        if (isFounder || planStatus == "LIFETIME") return true
        if (planTier != "PREMIUM") return false
        val now = System.currentTimeMillis()
        val startsMs = planStartsAt?.toDate()?.time
        if (startsMs != null && now < startsMs) return false
        val expiresMs = planExpiresAt?.toDate()?.time ?: return false
        return (planStatus == "ACTIVE" || planStatus == "GRACE_PERIOD") &&
            expiresMs > now
    }

    /** Returns whole days until expiry (negative if already expired), or null for Free/Lifetime. */
    fun daysUntilPlanExpiry(nowMs: Long = System.currentTimeMillis()): Int? {
        if (isFounder || planStatus == "LIFETIME" || planTier != "PREMIUM") return null
        val expiresMs = planExpiresAt?.toDate()?.time ?: return null
        val diff = expiresMs - nowMs
        return kotlin.math.ceil(diff / 86_400_000.0).toInt()
    }

    companion object {
        // Flipped true only when Google Play Billing / Razorpay server verification launches.
        const val BILLING_ENFORCED = false
        const val PREMIUM_PRICE_LABEL = "₹99 / 3 months"
        const val OWNER_EMAIL = "vasantharaidu@gmail.com"
        fun isOwnerEmail(email: String?): Boolean =
            !email.isNullOrBlank() && email.trim().equals(OWNER_EMAIL, ignoreCase = true)
    }
}

@Keep
@IgnoreExtraProperties
data class PremiumRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val note: String = "",
    val status: String = "PENDING", // PENDING | APPROVED | REJECTED | REVOKED
    val adminNote: String = "",
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupMember(
    val memberId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val upiId: String = "",
    val uid: String = "",
    val active: Boolean = true,
    val photoDataUrl: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "memberId" to memberId,
        "name" to name,
        "phone" to phone,
        "email" to email,
        "upiId" to upiId,
        "uid" to uid,
        "active" to active,
        "photoDataUrl" to photoDataUrl
    )

    companion object {
        fun fromRawMap(memberId: String, raw: Map<*, *>?): GroupMember {
            if (raw == null) return GroupMember(memberId = memberId, name = memberId)
            return GroupMember(
                memberId = (raw["memberId"] as? String)?.ifBlank { memberId } ?: memberId,
                name = (raw["name"] as? String)?.ifBlank { memberId } ?: memberId,
                phone = raw["phone"] as? String ?: "",
                email = raw["email"] as? String ?: "",
                upiId = raw["upiId"] as? String ?: "",
                uid = raw["uid"] as? String ?: "",
                active = raw["active"] as? Boolean ?: true,
                photoDataUrl = raw["photoDataUrl"] as? String ?: ""
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class RolloverRevertRequest(
    val targetCycleId: String = "",
    val fromActiveCycleId: String = "",
    val reason: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val requestedAtMillis: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "targetCycleId" to targetCycleId,
        "fromActiveCycleId" to fromActiveCycleId,
        "reason" to reason,
        "requestedByUid" to requestedByUid,
        "requestedByName" to requestedByName,
        "requestedAtMillis" to requestedAtMillis
    )
}

@Keep
@IgnoreExtraProperties
data class PanguGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoDataUrl: String = "",
    val currency: String = "INR",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val activeMemberIds: List<String> = emptyList(),
    val memberEmails: List<String> = emptyList(),
    val memberIdentityByEmail: Map<String, Map<String, Any>> = emptyMap(),
    val leftMemberByUid: Map<String, String> = emptyMap(),
    val archived: Boolean = false,
    val members: Map<String, Map<String, Any>> = emptyMap(),
    val activeCycleId: String = MonthlyRolloverManager.currentCycleId(),
    val closedCycles: List<String> = emptyList(),
    val processedTransactions: List<String> = emptyList(),
    val openingBalancesByCycle: Map<String, Map<String, Any>> = emptyMap(),
    val memberBalancesPaise: Map<String, Any> = emptyMap(),
    val pendingRolloverRevert: RolloverRevertRequest? = null,
    val autoRolloverPausedCycle: String? = null,
    val ownerArchiveReason: String? = null,
    val resetCount: Int = 0,
    val lastResetBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedMembers(): List<GroupMember> =
        members.entries
            .map { (key, map) -> GroupMember.fromRawMap(key, map) }
            .sortedBy { it.name.lowercase() }

    fun memberNamesMap(): Map<String, String> =
        parsedMembers().associate { it.memberId to it.name }

    fun parsedMemberBalances(): Map<String, Long> =
        memberBalancesPaise.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L }

    fun parsedOpeningBalances(cycleId: String): Map<String, Long> {
        val raw = openingBalancesByCycle[cycleId] ?: return emptyMap()
        return raw.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L }
    }
}

@Keep
@IgnoreExtraProperties
data class PanguExpense(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val cycleId: String = "",
    val originalCycleId: String = "",
    val expenseDateMillis: Long? = null,
    @get:PropertyName("isLateEntry")
    @set:PropertyName("isLateEntry")
    var isLateEntry: Boolean = false,
    val title: String = "",
    val category: String = "Groceries",
    val amountPaise: Long = 0L,
    val paidByMemberId: String = "",
    val splitType: String = "EQUAL",
    val splitsPaise: Map<String, Any> = emptyMap(),
    val notes: String = "",
    val deleted: Boolean = false,
    val lastChangeRequestId: String = "",
    val createdBy: String = "",
    val updatedBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSplitsPaise(): Map<String, Long> =
        splitsPaise.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L }

    fun toLedgerEntry(): ExpenseLedgerEntry = ExpenseLedgerEntry(
        id = id,
        cycleId = cycleId,
        amountPaise = amountPaise,
        paidByMemberId = paidByMemberId,
        splitsPaise = parsedSplitsPaise(),
        deleted = deleted,
        isLateEntry = isLateEntry ||
            (originalCycleId.isNotBlank() && cycleId.isNotBlank() && originalCycleId != cycleId)
    )
}

@Keep
@IgnoreExtraProperties
data class PanguSettlement(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val cycleId: String = "",
    val fromMemberId: String = "",
    val toMemberId: String = "",
    val expectedAmountPaise: Long = 0L,
    val actualPaidPaise: Long = 0L,
    val variancePaise: Long = 0L,
    val varianceType: String = SettlementVarianceType.EXACT.name,
    val status: String = SettlementStatus.PENDING_CONFIRMATION.name,
    val paymentMethod: String = "UPI",
    val upiId: String = "",
    val upiTxnId: String = "",
    val note: String = "",
    val initiatedBy: String = "",
    val confirmedBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): SettlementStatus = SettlementStatus.fromNameOrDefault(status)
    fun parsedVarianceType(): SettlementVarianceType = SettlementVarianceType.fromNameOrDefault(varianceType)

    fun toLedgerEntry(): SettlementLedgerEntry = SettlementLedgerEntry(
        id = id,
        cycleId = cycleId,
        fromMemberId = fromMemberId,
        toMemberId = toMemberId,
        expectedAmountPaise = expectedAmountPaise,
        actualPaidPaise = actualPaidPaise,
        status = parsedStatus(),
        upiTxnId = upiTxnId
    )
}

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val cycleId: String = "",
    val type: String = "TEXT",
    val senderId: String = "",
    val senderName: String = "",
    val body: String = "",
    val metadata: Map<String, Any> = emptyMap(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityAuditLog(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val cycleId: String = "",
    val actionType: String = "",
    val targetId: String = "",
    val targetLabel: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val reason: String = "",
    val beforeState: Map<String, String> = emptyMap(),
    val afterState: Map<String, String> = emptyMap(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val timestamp: Timestamp? = null
)

/**
 * Immutable, append-only accounting adjustment. The cycleId is the open cycle receiving the
 * delta; originalCycleId records the month the source transaction belongs to.
 */
@Keep
@IgnoreExtraProperties
data class PanguLedgerAdjustment(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val cycleId: String = "",
    val originalCycleId: String = "",
    val type: String = "",
    val sourceExpenseId: String = "",
    val sourceSettlementId: String = "",
    val sourceChangeRequestId: String = "",
    val amountPaise: Long = 0L,
    val memberDeltasPaise: Map<String, Any> = emptyMap(),
    val idempotencyKey: String = "",
    val reason: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedMemberDeltasPaise(): Map<String, Long> =
        memberDeltasPaise.mapValues { (_, value) -> (value as? Number)?.toLong() ?: 0L }

    fun toLedgerEntry() = com.example.domain.accounting.LedgerAdjustmentEntry(
        id = id,
        cycleId = cycleId,
        originalCycleId = originalCycleId,
        type = type,
        memberDeltasPaise = parsedMemberDeltasPaise(),
        idempotencyKey = idempotencyKey
    )
}

@Keep
@IgnoreExtraProperties
data class PanguExpenseChangeRequest(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val expenseId: String = "",
    val changeType: String = "EDIT",
    val status: String = "PENDING",
    val cycleId: String = "",
    @get:PropertyName("isFromClosedCycle")
    @set:PropertyName("isFromClosedCycle")
    var isFromClosedCycle: Boolean = false,
    val requestedByUid: String = "",
    val requestedByMemberId: String = "",
    val requestedByName: String = "",
    val reason: String = "",
    val originalPaidByMemberId: String = "",
    val originalPaidByUid: String = "",
    val groupAdminUid: String = "",
    val beforeTitle: String = "",
    val beforeCategory: String = "",
    val beforeAmountPaise: Long = 0L,
    val beforePaidByMemberId: String = "",
    val beforeSplitType: String = "EQUAL",
    val beforeSplitsPaise: Map<String, Any> = emptyMap(),
    val beforeNotes: String = "",
    val proposedTitle: String = "",
    val proposedCategory: String = "",
    val proposedAmountPaise: Long = 0L,
    val proposedPaidByMemberId: String = "",
    val proposedSplitType: String = "EQUAL",
    val proposedSplitsPaise: Map<String, Any> = emptyMap(),
    val proposedNotes: String = "",
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewNote: String = "",
    val reviewedAt: Timestamp? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedBeforeSplitsPaise(): Map<String, Long> =
        beforeSplitsPaise.mapValues { (_, value) -> (value as? Number)?.toLong() ?: 0L }

    fun parsedProposedSplitsPaise(): Map<String, Long> =
        proposedSplitsPaise.mapValues { (_, value) -> (value as? Number)?.toLong() ?: 0L }
}

object AuditActionType {
    const val EXPENSE_CREATED = "EXPENSE_CREATED"
    const val EXPENSE_CORRECTED = "EXPENSE_CORRECTED"
    const val EXPENSE_DELETED = "EXPENSE_DELETED"
    const val EXPENSE_CHANGE_REQUESTED = "EXPENSE_CHANGE_REQUESTED"
    const val EXPENSE_CHANGE_APPROVED = "EXPENSE_CHANGE_APPROVED"
    const val EXPENSE_CHANGE_REJECTED = "EXPENSE_CHANGE_REJECTED"
    const val EXPENSE_CHANGE_CANCELLED = "EXPENSE_CHANGE_CANCELLED"
    const val SETTLEMENT_INITIATED = "SETTLEMENT_INITIATED"
    const val SETTLEMENT_CONFIRMED = "SETTLEMENT_CONFIRMED"
    const val SETTLEMENT_UPDATED = "SETTLEMENT_UPDATED"
    const val MONTHLY_ROLLOVER = "MONTHLY_ROLLOVER"
    const val MONTHLY_ROLLOVER_REVERTED = "MONTHLY_ROLLOVER_REVERTED"
    const val GROUP_RESET = "GROUP_RESET"
}

val EXPENSE_CATEGORIES = listOf(
    "Groceries",
    "Rent & Utilities",
    "Dining & Chai",
    "Travel & Auto",
    "Bills & Wi-Fi",
    "Shopping",
    "General"
)
