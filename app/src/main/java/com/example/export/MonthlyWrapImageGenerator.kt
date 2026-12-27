package com.example.export

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import com.example.data.model.GroupMember
import com.example.data.model.PanguExpense
import com.example.data.model.PanguLedgerAdjustment
import com.example.domain.accounting.MonthlyCycleSummary
import com.example.domain.accounting.MonthlyRolloverManager
import com.example.domain.accounting.PanguCurrency
import com.example.domain.accounting.PairwiseDebt
import com.example.domain.accounting.SettlementEngine
import com.example.ui.viewmodel.GroupDetailState
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Generates a share-ready 1080×1350 (4:5) Monthly Wrap PNG card using Android Canvas so it can be:
 *  - Attached directly to the group email report alongside Excel (.xlsx) and PDF (.pdf)
 *  - Shared straight into WhatsApp as a rich visual image (no text wall!)
 */
object MonthlyWrapImageGenerator {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val DEFAULT_PRIMARY = 0xFF0A66FF.toInt()
    private const val DEFAULT_SECONDARY = 0xFF14B8A6.toInt()

    data class WrapCategoryRow(val name: String, val amountPaise: Long, val percent: Int)
    data class WrapMemberRow(val name: String, val balancePaise: Long)
    data class WrapTransferRow(val fromName: String, val toName: String, val amountPaise: Long)

    data class WrapCardData(
        val groupName: String,
        val currencyCode: String,
        val cycleId: String,
        val cycleLabel: String,
        val expenseCount: Int,
        val totalSpendPaise: Long,
        val regularSpendPaise: Long,
        val lateSpendPaise: Long,
        val openingVolumePaise: Long,
        val confirmedSettledPaise: Long,
        val reversalCount: Int,
        val topCategory: WrapCategoryRow?,
        val topPayerName: String?,
        val topPayerPaise: Long,
        val biggestExpenseTitle: String?,
        val biggestExpensePaise: Long,
        val categories: List<WrapCategoryRow>,
        val memberBalances: List<WrapMemberRow>,
        val suggestedTransfers: List<WrapTransferRow>,
        val primaryArgb: Int = DEFAULT_PRIMARY,
        val secondaryArgb: Int = DEFAULT_SECONDARY
    )

    fun buildWrapCardData(
        groupName: String,
        currencyCode: String,
        cycleId: String,
        expenses: List<PanguExpense>,
        members: List<GroupMember>,
        cycleSummary: MonthlyCycleSummary?,
        cycleAdjustments: List<PanguLedgerAdjustment> = emptyList(),
        allAdjustments: List<PanguLedgerAdjustment> = emptyList(),
        simplifiedDebts: List<PairwiseDebt> = emptyList(),
        primaryArgb: Int = DEFAULT_PRIMARY,
        secondaryArgb: Int = DEFAULT_SECONDARY
    ): WrapCardData {
        val activeExpenses = expenses.filter { !it.deleted && (it.cycleId.isBlank() || it.cycleId == cycleId) }
        val membersById = members.associateBy { it.memberId }
        fun nameOf(id: String): String = membersById[id]?.name?.ifBlank { id } ?: id

        val totalPaise = cycleSummary?.totalSpendPaise ?: activeExpenses.sumOf { it.amountPaise }
        val latePaise = cycleSummary?.lateSpendPaise ?: activeExpenses.filter { it.isLateEntry }.sumOf { it.amountPaise }
        val regularPaise = cycleSummary?.regularSpendPaise ?: (totalPaise - latePaise).coerceAtLeast(0L)
        val openingVolume = cycleSummary?.openingBalancesPaise?.values?.filter { it > 0L }?.sum() ?: 0L
        val confirmedSettled = cycleSummary?.totalConfirmedSettlementsPaise ?: 0L

        val mergedAdj = if (allAdjustments.isNotEmpty()) allAdjustments else cycleAdjustments
        val reversalCount = mergedAdj.count {
            (it.type == "EXPENSE_REVERSAL" || it.type == "SETTLEMENT_CORRECTION") &&
                (it.cycleId == cycleId || it.originalCycleId == cycleId)
        }

        val catRows = activeExpenses
            .groupBy { it.category.ifBlank { "General" } }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries.sortedByDescending { it.value }
            .take(4)
            .map { (cat, amt) ->
                val pct = if (totalPaise > 0L) ((amt.toDouble() * 100.0) / totalPaise.toDouble()).roundToInt() else 0
                WrapCategoryRow(cat, amt, pct)
            }

        val topPayer = activeExpenses
            .groupBy { it.paidByMemberId }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .maxByOrNull { it.value }
        val biggest = activeExpenses.maxByOrNull { it.amountPaise }

        val memberRows = cycleSummary?.closingBalancesPaise?.entries
            ?.sortedByDescending { abs(it.value) }
            ?.map { (mId, bal) -> WrapMemberRow(nameOf(mId), bal) }
            .orEmpty()

        val debts = if (simplifiedDebts.isNotEmpty()) {
            simplifiedDebts
        } else if (cycleSummary != null) {
            runCatching { SettlementEngine.simplifyDebts(cycleSummary.closingBalancesPaise) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val transferRows = debts.map { WrapTransferRow(nameOf(it.fromMemberId), nameOf(it.toMemberId), it.amountPaise) }

        return WrapCardData(
            groupName = groupName.ifBlank { "Pangu Group" },
            currencyCode = currencyCode.ifBlank { "INR" },
            cycleId = cycleId,
            cycleLabel = MonthlyRolloverManager.formatCycleLabel(cycleId),
            expenseCount = activeExpenses.size,
            totalSpendPaise = totalPaise,
            regularSpendPaise = regularPaise,
            lateSpendPaise = latePaise,
            openingVolumePaise = openingVolume,
            confirmedSettledPaise = confirmedSettled,
            reversalCount = reversalCount,
            topCategory = catRows.firstOrNull(),
            topPayerName = topPayer?.let { nameOf(it.key) },
            topPayerPaise = topPayer?.value ?: 0L,
            biggestExpenseTitle = biggest?.title,
            biggestExpensePaise = biggest?.amountPaise ?: 0L,
            categories = catRows,
            memberBalances = memberRows,
            suggestedTransfers = transferRows,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb
        )
    }

    fun exportWrapImage(
        context: Context,
        detail: GroupDetailState,
        primaryArgb: Int = DEFAULT_PRIMARY,
        secondaryArgb: Int = DEFAULT_SECONDARY
    ): Uri {
        val data = buildWrapCardData(
            groupName = detail.group.name,
            currencyCode = detail.group.currency,
            cycleId = detail.viewingCycleId,
            expenses = detail.cycleExpenses,
            members = detail.group.parsedMembers(),
            cycleSummary = detail.cycleSummary,
            cycleAdjustments = detail.cycleAdjustments,
            allAdjustments = detail.adjustments,
            simplifiedDebts = detail.simplifiedDebts,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb
        )
        return exportWrapImage(context, data)
    }

    fun exportWrapImage(context: Context, data: WrapCardData): Uri {
        val bytes = renderWrapPngBytes(data)
        val fileName = wrapFileName(data.groupName, data.cycleId)
        return saveImageToPictures(context, fileName, bytes)
    }

    fun wrapFileName(groupName: String, cycleId: String): String {
        val safeGroup = groupName.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "Group" }
        return "Pangu_${safeGroup}_${cycleId}_Wrap.png"
    }

    fun renderWrapPngBytes(data: WrapCardData): ByteArray {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            drawWrapCard(Canvas(bitmap), data)
            return ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawWrapCard(canvas: Canvas, data: WrapCardData) {
        val w = CARD_WIDTH.toFloat()
        val h = CARD_HEIGHT.toFloat()
        val pad = 56f
        val innerW = w - pad * 2f

        val bold = Typeface.create("sans-serif", Typeface.BOLD)
        val regular = Typeface.create("sans-serif", Typeface.NORMAL)

        fun fmt(paise: Long, plus: Boolean = false): String =
            PanguCurrency.format(paise, data.currencyCode, showPlusSign = plus)

        fun withAlpha(argb: Int, alpha: Int): Int =
            Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))

        fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
            val tp = TextPaint(paint)
            return TextUtils.ellipsize(text, tp, maxWidth, TextUtils.TruncateAt.END).toString()
        }

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(Color.rgb(8, 13, 24), Color.rgb(12, 19, 34), Color.rgb(9, 15, 27)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Theme radial glows
        val glowTop = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                180f, 140f, 520f,
                withAlpha(data.primaryArgb, 115), Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(180f, 140f, 520f, glowTop)

        val glowBottom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w - 140f, h - 200f, 540f,
                withAlpha(data.secondaryArgb, 95), Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w - 140f, h - 200f, 540f, glowBottom)

        // Outer editorial frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = withAlpha(data.primaryArgb, 110)
        }
        canvas.drawRoundRect(RectF(22f, 22f, w - 22f, h - 22f), 42f, 42f, framePaint)

        // Header badge + brand
        var y = 78f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.rgb(251, 191, 36), 42) }
        val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(Color.rgb(251, 191, 36), 150)
        }
        val badgeRect = RectF(pad, y, pad + 266f, y + 44f)
        canvas.drawRoundRect(badgeRect, 22f, 22f, pillPaint)
        canvas.drawRoundRect(badgeRect, 22f, 22f, pillStroke)

        val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(251, 191, 36)
            textSize = 20f
            typeface = bold
            letterSpacing = 0.08f
        }
        canvas.drawText("MONTHLY WRAP", pad + 28f, y + 30f, badgeText)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 210)
            textSize = 22f
            typeface = bold
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("PANGU • பங்கு", w - pad, y + 30f, brandPaint)

        // Group name & cycle subtitle
        y += 108f
        val groupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = bold
        }
        canvas.drawText(ellipsize(data.groupName, groupPaint, innerW), pad, y, groupPaint)

        y += 42f
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 185)
            textSize = 25f
            typeface = regular
        }
        val subtitle = "${data.cycleLabel}  •  ${data.expenseCount} expense${if (data.expenseCount == 1) "" else "s"}  •  ${data.currencyCode}"
        canvas.drawText(subtitle, pad, y, subPaint)

        // Hero Spend Card
        y += 34f
        val heroRect = RectF(pad, y, w - pad, y + 210f)
        val heroBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                heroRect.left, heroRect.top, heroRect.right, heroRect.bottom,
                intArrayOf(withAlpha(Color.WHITE, 26), withAlpha(Color.WHITE, 12)),
                null, Shader.TileMode.CLAMP
            )
        }
        val heroStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(Color.WHITE, 46)
        }
        canvas.drawRoundRect(heroRect, 30f, 30f, heroBg)
        canvas.drawRoundRect(heroRect, 30f, 30f, heroStroke)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 175)
            textSize = 20f
            typeface = bold
            letterSpacing = 0.06f
        }
        canvas.drawText("TOTAL SPEND (${data.cycleLabel.uppercase()})", pad + 34f, y + 48f, labelPaint)

        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 72f
            typeface = bold
        }
        canvas.drawText(ellipsize(fmt(data.totalSpendPaise), amountPaint, innerW - 68f), pad + 34f, y + 130f, amountPaint)

        // Mini status pills row inside hero card
        var chipX = pad + 34f
        val chipY = y + 150f
        fun drawMiniChip(text: String, textColor: Int) {
            val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 19f
                typeface = bold
            }
            val tw = cp.measureText(text)
            if (chipX + tw + 30f > w - pad - 20f) return
            val rect = RectF(chipX, chipY, chipX + tw + 26f, chipY + 36f)
            canvas.drawRoundRect(rect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(textColor, 34) })
            canvas.drawText(text, chipX + 13f, chipY + 25f, cp)
            chipX += tw + 38f
        }
        drawMiniChip("Settled: ${fmt(data.confirmedSettledPaise)}", Color.rgb(52, 211, 153))
        if (data.lateSpendPaise > 0L) {
            drawMiniChip("Late: ${fmt(data.lateSpendPaise)}", Color.rgb(251, 191, 36))
        }
        if (data.openingVolumePaise > 0L) {
            drawMiniChip("Carry-in: ${fmt(data.openingVolumePaise)}", Color.rgb(147, 197, 253))
        } else if (data.reversalCount > 0) {
            drawMiniChip("${data.reversalCount} reversal${if (data.reversalCount == 1) "" else "s"}", Color.rgb(252, 165, 165))
        }

        // 3 Highlight Tiles
        y = heroRect.bottom + 26f
        val gap = 18f
        val tileW = (innerW - gap * 2f) / 3f
        val tileH = 122f
        val tiles = listOf(
            Triple("TOP CATEGORY", data.topCategory?.name ?: "—", data.topCategory?.let { "${fmt(it.amountPaise)} (${it.percent}%)" } ?: "No expenses"),
            Triple("TOP PAYER", data.topPayerName ?: "—", if (data.topPayerPaise > 0L) fmt(data.topPayerPaise) else "—"),
            Triple("BIGGEST BILL", data.biggestExpenseTitle ?: "—", if (data.biggestExpensePaise > 0L) fmt(data.biggestExpensePaise) else "—")
        )
        tiles.forEachIndexed { i, (title, value, sub) ->
            val left = pad + i * (tileW + gap)
            val rect = RectF(left, y, left + tileW, y + tileH)
            canvas.drawRoundRect(rect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 18) })
            canvas.drawRoundRect(rect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.5f; color = withAlpha(Color.WHITE, 30)
            })
            val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 155); textSize = 16f; typeface = bold; letterSpacing = 0.04f }
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 24f; typeface = bold }
            val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(251, 191, 36); textSize = 19f; typeface = regular }
            canvas.drawText(title, left + 20f, y + 34f, tPaint)
            canvas.drawText(ellipsize(value, vPaint, tileW - 38f), left + 20f, y + 72f, vPaint)
            canvas.drawText(ellipsize(sub, sPaint, tileW - 38f), left + 20f, y + 102f, sPaint)
        }

        // Category Breakdown
        y += tileH + 38f
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 215)
            textSize = 22f
            typeface = bold
            letterSpacing = 0.04f
        }
        canvas.drawText("CATEGORY BREAKDOWN", pad, y, sectionPaint)
        y += 18f

        val barPalette = intArrayOf(
            data.primaryArgb,
            data.secondaryArgb,
            Color.rgb(52, 211, 153),
            Color.rgb(251, 191, 36)
        )
        if (data.categories.isEmpty() || data.totalSpendPaise <= 0L) {
            y += 28f
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 140); textSize = 21f }
            canvas.drawText("No expenses recorded in ${data.cycleLabel}.", pad, y, emptyPaint)
            y += 26f
        } else {
            data.categories.forEachIndexed { idx, row ->
                y += 32f
                val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 230); textSize = 21f; typeface = regular }
                val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 195); textSize = 20f; typeface = bold; textAlign = Paint.Align.RIGHT }
                canvas.drawText(ellipsize(row.name, namePaint, innerW * 0.58f), pad, y, namePaint)
                canvas.drawText("${fmt(row.amountPaise)}  (${row.percent}%)", w - pad, y, valPaint)
                y += 12f
                val trackRect = RectF(pad, y, w - pad, y + 12f)
                canvas.drawRoundRect(trackRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 30) })
                val fillFraction = (row.amountPaise.toFloat() / data.totalSpendPaise.toFloat()).coerceIn(0.03f, 1f)
                val fillRect = RectF(pad, y, pad + innerW * fillFraction, y + 12f)
                canvas.drawRoundRect(fillRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barPalette[idx % barPalette.size] })
                y += 14f
            }
        }

        // Two-column bottom card: Member Balances & Suggested Settlements
        y += 32f
        val bottomPanelTop = y
        val bottomPanelHeight = 320f
        val colGap = 20f
        val colW = (innerW - colGap) / 2f

        // Left: Member Closing Balances
        val leftCard = RectF(pad, bottomPanelTop, pad + colW, bottomPanelTop + bottomPanelHeight)
        canvas.drawRoundRect(leftCard, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 15) })
        canvas.drawRoundRect(leftCard, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f; color = withAlpha(Color.WHITE, 28)
        })
        canvas.drawText("CLOSING BALANCES", leftCard.left + 24f, leftCard.top + 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 200); textSize = 18f; typeface = bold; letterSpacing = 0.04f
        })
        var ly = leftCard.top + 76f
        val shownMembers = data.memberBalances.take(6)
        if (shownMembers.isEmpty()) {
            canvas.drawText("All members settled", leftCard.left + 24f, ly, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(52, 211, 153); textSize = 20f; typeface = bold
            })
        } else {
            shownMembers.forEach { m ->
                val np = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 225); textSize = 20f; typeface = regular }
                val balColor = when {
                    m.balancePaise > 0L -> Color.rgb(52, 211, 153)
                    m.balancePaise < 0L -> Color.rgb(248, 113, 113)
                    else -> Color.rgb(147, 197, 253)
                }
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = balColor; textSize = 20f; typeface = bold; textAlign = Paint.Align.RIGHT }
                canvas.drawText(ellipsize(m.name, np, colW * 0.56f), leftCard.left + 24f, ly, np)
                canvas.drawText(if (m.balancePaise == 0L) "Settled" else fmt(m.balancePaise, plus = true), leftCard.right - 24f, ly, bp)
                ly += 36f
            }
            if (data.memberBalances.size > 6) {
                canvas.drawText("+${data.memberBalances.size - 6} more in Excel/PDF", leftCard.left + 24f, ly + 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(Color.WHITE, 130); textSize = 17f
                })
            }
        }

        // Right: Suggested Settlements
        val rightCard = RectF(leftCard.right + colGap, bottomPanelTop, w - pad, bottomPanelTop + bottomPanelHeight)
        canvas.drawRoundRect(rightCard, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(data.secondaryArgb, 28) })
        canvas.drawRoundRect(rightCard, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f; color = withAlpha(data.secondaryArgb, 95)
        })
        canvas.drawText("SETTLEMENT PLAN", rightCard.left + 24f, rightCard.top + 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(94, 234, 212); textSize = 18f; typeface = bold; letterSpacing = 0.04f
        })
        var ry = rightCard.top + 78f
        val shownTransfers = data.suggestedTransfers.take(4)
        if (shownTransfers.isEmpty()) {
            canvas.drawText("All settled up!", rightCard.left + 24f, ry + 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(52, 211, 153); textSize = 26f; typeface = bold
            })
            canvas.drawText("Zero pending transfers.", rightCard.left + 24f, ry + 52f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, 175); textSize = 19f
            })
        } else {
            shownTransfers.forEach { tr ->
                val pairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 19f; typeface = bold }
                val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(251, 191, 36); textSize = 20f; typeface = bold }
                canvas.drawText(ellipsize("${tr.fromName} → ${tr.toName}", pairPaint, colW - 48f), rightCard.left + 24f, ry, pairPaint)
                canvas.drawText(fmt(tr.amountPaise), rightCard.left + 24f, ry + 26f, amtPaint)
                ry += 56f
            }
            if (data.suggestedTransfers.size > 4) {
                canvas.drawText("+${data.suggestedTransfers.size - 4} more in email/PDF", rightCard.left + 24f, rightCard.bottom - 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(Color.WHITE, 145); textSize = 17f
                })
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 145)
            textSize = 19f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawLine(pad, h - 86f, w - pad, h - 86f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 30); strokeWidth = 1.5f
        })
        canvas.drawText(
            "Zero-sum verified ledger  •  Tracked with Pangu  •  Split fair. Settle fast.",
            w / 2f,
            h - 48f,
            footerPaint
        )
    }

    @SuppressLint("NewApi")
    private fun saveImageToPictures(context: Context, fileName: String, bytes: ByteArray): Uri {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Image sharing requires Android 10 or newer."
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pangu")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to save wrap image to Pictures.")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Unable to open wrap image output stream.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}
