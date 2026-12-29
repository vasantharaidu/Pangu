package com.example.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

enum class PanguSeasonalThemeId(val wireKey: String) {
    DOOMSDAY("doomsday"),
    CHRISTMAS("christmas"),
    NEW_YEAR("new-year"),
    PONGAL("pongal"),
    DIWALI("diwali");

    companion object {
        fun fromKey(raw: String?): PanguSeasonalThemeId =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.wireKey.equals(raw, ignoreCase = true) }
                ?: DOOMSDAY
    }
}

enum class SeasonalOverlayEffect {
    NONE,
    SNOW,
    CHRISTMAS_BELLS_SLEIGH,
    SPARKS,
    FIREWORKS,
    LIGHTNING_GLOW,
    BOKEH,
    KOLAM_GLOW,
    LANTERNS,
    CRESCENT_STARS,
    SAKURA,
    LEAVES,
    COLOR_BURST
}

data class SeasonalDateWindow(
    val startMonth: Int, // 1..12
    val startDay: Int,   // 1..31
    val endMonth: Int,   // 1..12
    val endDay: Int      // 1..31
) {
    fun contains(date: Date): Boolean {
        val cal = Calendar.getInstance().apply { time = date }
        val current = (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
        val start = startMonth * 100 + startDay
        val end = endMonth * 100 + endDay
        return if (start <= end) current in start..end else current >= start || current <= end
    }

    fun formatLabel(): String {
        val months = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val sm = months.getOrElse(startMonth.coerceIn(1, 12)) { "Jan" }
        val em = months.getOrElse(endMonth.coerceIn(1, 12)) { "Dec" }
        return "$sm $startDay – $em $endDay"
    }
}

data class SeasonalThemeSpec(
    val id: PanguSeasonalThemeId,
    val name: String,
    val badgeLabel: String,
    val greetingText: String,
    val tamilGreeting: String,
    @DrawableRes val bgRes: Int?,
    val overlayEffect: SeasonalOverlayEffect,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val scrimTop: Color,
    val scrimMid: Color,
    val scrimBottom: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val greetingColor: Color,
    val defaultWindow: SeasonalDateWindow? = null,
    val priority: Int = 0,
    val festivalKey: String = id.wireKey
)

data class CustomFestivalEntry(
    val id: String,
    val name: String,
    val badgeLabel: String = name,
    val greetingText: String = "",
    val startYear: Int,
    val startMonth: Int, // 1..12
    val startDay: Int,   // 1..31
    val endYear: Int,
    val endMonth: Int,   // 1..12
    val endDay: Int,     // 1..31
    val repeatYearly: Boolean = true,
    val currencyScope: String = "ALL", // "ALL" | "INR" | "USD" | ...
    val overlayKey: String = "SPARKS"
) {
    fun matchesCurrency(currencyCode: String?): Boolean {
        val scope = currencyScope.trim().uppercase()
        if (scope.isBlank() || scope == "ALL") return true
        val code = currencyCode?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
        return scope == code
    }

    fun toDateWindow(): SeasonalDateWindow =
        SeasonalDateWindow(startMonth, startDay, endMonth, endDay)

    fun contains(date: Date): Boolean {
        return if (repeatYearly) {
            toDateWindow().contains(date)
        } else {
            val day = FestivalCalendarCalculator.epochDayOf(date)
            val s = FestivalCalendarCalculator.ymdToEpochDay(startYear, startMonth, startDay)
            val e = FestivalCalendarCalculator.ymdToEpochDay(endYear, endMonth, endDay)
            day in minOf(s, e)..maxOf(s, e)
        }
    }

    fun windowsForYear(year: Int): List<FestivalCalendarCalculator.ExactWindow> {
        return if (repeatYearly) {
            if (startMonth < endMonth || (startMonth == endMonth && startDay <= endDay)) {
                listOf(
                    FestivalCalendarCalculator.ExactWindow(
                        FestivalCalendarCalculator.ymdToEpochDay(year, startMonth, startDay),
                        FestivalCalendarCalculator.ymdToEpochDay(year, endMonth, endDay)
                    )
                )
            } else {
                listOf(
                    FestivalCalendarCalculator.ExactWindow(
                        FestivalCalendarCalculator.ymdToEpochDay(year - 1, startMonth, startDay),
                        FestivalCalendarCalculator.ymdToEpochDay(year, endMonth, endDay)
                    ),
                    FestivalCalendarCalculator.ExactWindow(
                        FestivalCalendarCalculator.ymdToEpochDay(year, startMonth, startDay),
                        FestivalCalendarCalculator.ymdToEpochDay(year + 1, endMonth, endDay)
                    )
                )
            }
        } else {
            if (year in minOf(startYear, endYear)..maxOf(startYear, endYear)) {
                val s = FestivalCalendarCalculator.ymdToEpochDay(startYear, startMonth, startDay)
                val e = FestivalCalendarCalculator.ymdToEpochDay(endYear, endMonth, endDay)
                listOf(FestivalCalendarCalculator.ExactWindow(minOf(s, e), maxOf(s, e)))
            } else {
                emptyList()
            }
        }
    }

    fun formatDateLabel(): String {
        val months = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val sm = months.getOrElse(startMonth.coerceIn(1, 12)) { "Jan" }
        val em = months.getOrElse(endMonth.coerceIn(1, 12)) { "Dec" }
        return if (repeatYearly) {
            if (startMonth == endMonth && startDay == endDay) "$sm $startDay (Yearly)"
            else "$sm $startDay – $em $endDay (Yearly)"
        } else {
            if (startYear == endYear && startMonth == endMonth && startDay == endDay) "$sm $startDay, $startYear"
            else "$sm $startDay, $startYear – $em $endDay, $endYear"
        }
    }

    fun resolvedOverlay(): SeasonalOverlayEffect =
        SeasonalOverlayEffect.entries.firstOrNull { it.name.equals(overlayKey, ignoreCase = true) }
            ?: SeasonalOverlayEffect.SPARKS

    fun toJsonObject(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("badgeLabel", badgeLabel)
        .put("greetingText", greetingText)
        .put("startYear", startYear)
        .put("startMonth", startMonth)
        .put("startDay", startDay)
        .put("endYear", endYear)
        .put("endMonth", endMonth)
        .put("endDay", endDay)
        .put("repeatYearly", repeatYearly)
        .put("currencyScope", currencyScope)
        .put("overlayKey", overlayKey)

    companion object {
        fun fromJsonObject(obj: JSONObject): CustomFestivalEntry? {
            val name = obj.optString("name").trim()
            if (name.isBlank()) return null
            val id = obj.optString("id").trim().ifBlank { "custom_${name.hashCode()}" }
            val sy = obj.optInt("startYear", Calendar.getInstance().get(Calendar.YEAR))
            val sm = obj.optInt("startMonth", 1).coerceIn(1, 12)
            val sd = obj.optInt("startDay", 1).coerceIn(1, 31)
            val ey = obj.optInt("endYear", sy)
            val em = obj.optInt("endMonth", sm).coerceIn(1, 12)
            val ed = obj.optInt("endDay", sd).coerceIn(1, 31)
            return CustomFestivalEntry(
                id = id,
                name = name,
                badgeLabel = obj.optString("badgeLabel").trim().ifBlank { name },
                greetingText = obj.optString("greetingText").trim().ifBlank { "Happy $name!" },
                startYear = sy,
                startMonth = sm,
                startDay = sd,
                endYear = ey,
                endMonth = em,
                endDay = ed,
                repeatYearly = obj.optBoolean("repeatYearly", true),
                currencyScope = obj.optString("currencyScope").trim().uppercase().ifBlank { "ALL" },
                overlayKey = obj.optString("overlayKey").trim().uppercase().ifBlank { "SPARKS" }
            )
        }
    }
}

data class SeasonalAdminConfig(
    val mode: String = "AUTO", // "AUTO" | "MANUAL"
    val overrideThemeId: PanguSeasonalThemeId = PanguSeasonalThemeId.DOOMSDAY,
    val customWindows: Map<PanguSeasonalThemeId, SeasonalDateWindow> = emptyMap(),
    val customFestivals: List<CustomFestivalEntry> = emptyList()
) {
    fun toJsonString(): String = runCatching {
        val root = JSONObject()
        root.put("mode", mode)
        root.put("overrideThemeId", overrideThemeId.wireKey)
        val winObj = JSONObject()
        customWindows.forEach { (id, win) ->
            winObj.put(
                id.wireKey,
                JSONObject()
                    .put("startMonth", win.startMonth)
                    .put("startDay", win.startDay)
                    .put("endMonth", win.endMonth)
                    .put("endDay", win.endDay)
            )
        }
        root.put("customWindows", winObj)
        val customArr = org.json.JSONArray()
        customFestivals.forEach { customArr.put(it.toJsonObject()) }
        root.put("customFestivals", customArr)
        root.toString()
    }.getOrDefault("{}")

    companion object {
        fun fromJsonString(raw: String?): SeasonalAdminConfig {
            if (raw.isNullOrBlank()) return SeasonalAdminConfig()
            return runCatching {
                val root = JSONObject(raw)
                val mode = if (root.optString("mode").equals("MANUAL", ignoreCase = true)) "MANUAL" else "AUTO"
                val override = PanguSeasonalThemeId.fromKey(root.optString("overrideThemeId"))
                val map = mutableMapOf<PanguSeasonalThemeId, SeasonalDateWindow>()
                val winObj = root.optJSONObject("customWindows")
                if (winObj != null) {
                    PanguSeasonalThemeId.entries.forEach { id ->
                        val item = winObj.optJSONObject(id.wireKey)
                        if (item != null) {
                            val sm = item.optInt("startMonth", 0).coerceIn(1, 12)
                            val sd = item.optInt("startDay", 0).coerceIn(1, 31)
                            val em = item.optInt("endMonth", 0).coerceIn(1, 12)
                            val ed = item.optInt("endDay", 0).coerceIn(1, 31)
                            map[id] = SeasonalDateWindow(sm, sd, em, ed)
                        }
                    }
                }
                val customList = mutableListOf<CustomFestivalEntry>()
                val customArr = root.optJSONArray("customFestivals")
                if (customArr != null) {
                    for (i in 0 until customArr.length()) {
                        val obj = customArr.optJSONObject(i) ?: continue
                        CustomFestivalEntry.fromJsonObject(obj)?.let(customList::add)
                    }
                }
                SeasonalAdminConfig(
                    mode = mode,
                    overrideThemeId = override,
                    customWindows = map,
                    customFestivals = customList
                )
            }.getOrDefault(SeasonalAdminConfig())
        }
    }
}

object PanguSeasonalThemes {
    val all: List<SeasonalThemeSpec> = listOf(
        SeasonalThemeSpec(
            id = PanguSeasonalThemeId.DOOMSDAY,
            name = "Doomsday / Heroic Default",
            badgeLabel = "Heroic Mode",
            greetingText = "Pangu Command Center",
            tamilGreeting = "பங்கு",
            bgRes = R.drawable.img_bg_doomsday,
            overlayEffect = SeasonalOverlayEffect.LIGHTNING_GLOW,
            accentPrimary = Color(0xFF38BDF8),
            accentSecondary = Color(0xFF22C55E),
            scrimTop = Color(0xAD060A10),
            scrimMid = Color(0x7A080E12),
            scrimBottom = Color(0xEB04080C),
            cardBg = Color(0x8C0F1722),
            cardBorder = Color(0x3894A3B8),
            greetingColor = Color(0xFFF1F5F9),
            defaultWindow = null,
            priority = 0
        ),
        SeasonalThemeSpec(
            id = PanguSeasonalThemeId.CHRISTMAS,
            name = "Christmas / Winter",
            badgeLabel = "Christmas Season",
            greetingText = "Merry Christmas! Split & celebrate together.",
            tamilGreeting = "இனிய கிறிஸ்துமஸ் நல்வாழ்த்துக்கள்",
            bgRes = R.drawable.img_bg_christmas,
            overlayEffect = SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH,
            accentPrimary = Color(0xFFF59E0B),
            accentSecondary = Color(0xFF10B981),
            scrimTop = Color(0xA6061812),
            scrimMid = Color(0x7A081410),
            scrimBottom = Color(0xEB040C0A),
            cardBg = Color(0x850C2018),
            cardBorder = Color(0x3DFBBF24),
            greetingColor = Color(0xFFFEF3C7),
            defaultWindow = SeasonalDateWindow(12, 1, 12, 26),
            priority = 10
        ),
        SeasonalThemeSpec(
            id = PanguSeasonalThemeId.NEW_YEAR,
            name = "New Year Celebration",
            badgeLabel = "New Year",
            greetingText = "Happy New Year! Fresh balances, fresh start.",
            tamilGreeting = "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்",
            bgRes = R.drawable.img_bg_new_year,
            overlayEffect = SeasonalOverlayEffect.SPARKS,
            accentPrimary = Color(0xFFE2E8F0),
            accentSecondary = Color(0xFFEAB308),
            scrimTop = Color(0xAD0A0E20),
            scrimMid = Color(0x730C1226),
            scrimBottom = Color(0xEB060914),
            cardBg = Color(0x8C0F172A),
            cardBorder = Color(0x38E2E8F0),
            greetingColor = Color(0xFFF8FAFC),
            defaultWindow = SeasonalDateWindow(12, 27, 1, 5),
            priority = 20
        ),
        SeasonalThemeSpec(
            id = PanguSeasonalThemeId.PONGAL,
            name = "Pongal / Harvest Festival",
            badgeLabel = "Pongal Special",
            greetingText = "Happy Pongal! Celebrating harvest & togetherness.",
            tamilGreeting = "இனிய பொங்கல் நல்வாழ்த்துக்கள்",
            bgRes = R.drawable.img_bg_pongal,
            overlayEffect = SeasonalOverlayEffect.KOLAM_GLOW,
            accentPrimary = Color(0xFFF97316),
            accentSecondary = Color(0xFFFACC15),
            scrimTop = Color(0x9E2A1208),
            scrimMid = Color(0x75241008),
            scrimBottom = Color(0xEB140A06),
            cardBg = Color(0x8530160C),
            cardBorder = Color(0x3DFACC15),
            greetingColor = Color(0xFFFFEDD5),
            defaultWindow = SeasonalDateWindow(1, 13, 1, 18),
            priority = 15
        ),
        SeasonalThemeSpec(
            id = PanguSeasonalThemeId.DIWALI,
            name = "Diwali / Festival of Lights",
            badgeLabel = "Diwali",
            greetingText = "Happy Diwali! Wishing you light and prosperity.",
            tamilGreeting = "இனிய தீபாவளி நல்வாழ்த்துக்கள்",
            bgRes = R.drawable.img_bg_diwali,
            overlayEffect = SeasonalOverlayEffect.BOKEH,
            accentPrimary = Color(0xFFFBBF24),
            accentSecondary = Color(0xFFA855F7),
            scrimTop = Color(0xA6120C2A),
            scrimMid = Color(0x75160E30),
            scrimBottom = Color(0xEB0A0618),
            cardBg = Color(0x851C1238),
            cardBorder = Color(0x40FBBF24),
            greetingColor = Color(0xFFFEF3C7),
            defaultWindow = SeasonalDateWindow(11, 4, 11, 12),
            priority = 15
        )
    )

    fun byId(id: PanguSeasonalThemeId): SeasonalThemeSpec =
        all.firstOrNull { it.id == id } ?: all.first()

    fun resolveActive(
        date: Date = Date(),
        config: SeasonalAdminConfig = SeasonalAdminConfig(),
        currencyCode: String? = "INR"
    ): SeasonalThemeSpec {
        if (config.mode.equals("MANUAL", ignoreCase = true)) {
            return byId(config.overrideThemeId)
        }
        val customMatch = config.customFestivals
            .firstOrNull { it.matchesCurrency(currencyCode) && it.contains(date) }
        if (customMatch != null) {
            return GlobalFestivalEngine.buildCustomThemeSpec(customMatch)
        }
        return all
            .filter { spec ->
                val win = config.customWindows[spec.id] ?: spec.defaultWindow
                win?.contains(date) == true
            }
            .maxByOrNull { it.priority }
            ?: byId(PanguSeasonalThemeId.DOOMSDAY)
    }
}

/**
 * Renders the active symbol-only seasonal/heroic artwork behind a hero banner or header,
 * always protected by a dark readability scrim and a subtle ambient particle overlay.
 */
@Composable
fun SeasonalHeroSurface(
    theme: SeasonalThemeSpec,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    showOverlayParticles: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = Color(0xFF060A10),
        border = BorderStroke(1.dp, theme.cardBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (theme.bgRes != null) {
                Image(
                    painter = painterResource(id = theme.bgRes),
                    contentDescription = "${theme.name} ambient background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(theme.scrimTop, theme.accentPrimary.copy(alpha = 0.25f), theme.scrimBottom)
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(theme.scrimTop, theme.scrimMid, theme.scrimBottom)
                        )
                    )
            )
            if (showOverlayParticles && theme.overlayEffect != SeasonalOverlayEffect.NONE) {
                SeasonalOverlayCanvas(
                    effect = theme.overlayEffect,
                    accentPrimary = theme.accentPrimary,
                    accentSecondary = theme.accentSecondary,
                    modifier = Modifier.matchParentSize()
                )
            }
            content()
        }
    }
}

@Composable
fun SeasonalGreetingPill(
    theme: SeasonalThemeSpec,
    modifier: Modifier = Modifier
) {
    if (theme.id == PanguSeasonalThemeId.DOOMSDAY && theme.festivalKey == PanguSeasonalThemeId.DOOMSDAY.wireKey) {
        return
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = theme.cardBg,
        border = BorderStroke(1.dp, theme.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(theme.accentPrimary, CircleShape)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = theme.badgeLabel.uppercase(),
                    color = theme.accentPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = theme.greetingText,
                    color = theme.greetingColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (theme.tamilGreeting.isNotBlank() && theme.festivalKey != PanguSeasonalThemeId.DOOMSDAY.wireKey) {
                    Text(
                        text = theme.tamilGreeting,
                        color = theme.greetingColor.copy(alpha = 0.78f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SeasonalOverlayCanvas(
    effect: SeasonalOverlayEffect,
    accentPrimary: Color,
    accentSecondary: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "seasonal_overlay")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "seasonal_phase"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "seasonal_pulse"
    )

    val seeds = remember {
        List(18) { i ->
            FloatArray(3) { k ->
                when (k) {
                    0 -> ((i * 53 + 17) % 100) / 100f // x ratio
                    1 -> ((i * 37 + 11) % 100) / 100f // y offset
                    else -> 0.5f + ((i * 19) % 10) / 10f // size/speed factor
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        when (effect) {
            SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH -> {
                // 1) Twinkling golden 5-point stars across the sky
                seeds.take(9).forEachIndexed { idx, s ->
                    val sx = s[0] * w
                    val sy = (0.08f + (s[1] * 0.42f)) * h
                    val starAlpha = (0.28f + 0.52f * ((sin(progress * 6.28318f * 2f + idx * 1.1f) + 1f) * 0.5f))
                    val sr = 3.2f + (idx % 3) * 1.8f
                    drawFivePointStar(sx, sy, sr, accentPrimary.copy(alpha = starAlpha))
                }
                // 2) Soft falling snowflakes
                seeds.forEachIndexed { idx, s ->
                    val yFrac = (s[1] + progress * s[2]) % 1f
                    val sway = sin((progress * 6.28318f) + idx) * 14f
                    val x = (s[0] * w + sway).coerceIn(0f, w)
                    val y = yFrac * h
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f + (s[2] * 0.22f).coerceAtMost(0.40f)),
                        radius = 1.6f + s[2] * 1.9f,
                        center = Offset(x, y)
                    )
                }
                // 3) Gently swaying twin festive bells in top-right corner
                val bellSway = sin(progress * 6.28318f * 2f) * 6f
                drawFestiveBell(w - 34f, 18f, 13f, accentPrimary.copy(alpha = 0.85f), bellSway)
                drawFestiveBell(w - 58f, 24f, 10f, Color(0xFFFDE68A).copy(alpha = 0.72f), -bellSway * 0.8f)
                // 4) Stylized Santa sleigh & two reindeer silhouette gliding across sky
                val sleighX = -60f + (w + 140f) * progress
                val sleighY = h * 0.24f + sin(progress * 6.28318f * 2f) * 7f
                drawSantaSleighSilhouette(sleighX, sleighY, Color.White.copy(alpha = 0.78f), Color(0xFFEF4444))
            }
            SeasonalOverlayEffect.SNOW -> {
                seeds.forEachIndexed { idx, s ->
                    val yFrac = (s[1] + progress * s[2]) % 1f
                    val sway = sin((progress * 6.28318f) + idx) * 14f
                    val x = (s[0] * w + sway).coerceIn(0f, w)
                    val y = yFrac * h
                    val r = 1.8f + s[2] * 2.1f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f + (s[2] * 0.25f).coerceAtMost(0.42f)),
                        radius = r,
                        center = Offset(x, y)
                    )
                }
            }
            SeasonalOverlayEffect.FIREWORKS -> {
                val burstCenters = listOf(Offset(w * 0.22f, h * 0.26f), Offset(w * 0.78f, h * 0.22f), Offset(w * 0.52f, h * 0.36f))
                burstCenters.forEachIndexed { bIdx, center ->
                    val phase = (progress * 1.4f + bIdx * 0.33f) % 1f
                    val radius = phase * 38f + 4f
                    val alpha = (1f - phase) * 0.72f
                    val col = if (bIdx % 2 == 0) accentPrimary else accentSecondary
                    for (ray in 0 until 8) {
                        val ang = (ray * 45.0) * Math.PI / 180.0
                        val end = Offset(center.x + cos(ang).toFloat() * radius, center.y + sin(ang).toFloat() * radius)
                        drawCircle(col.copy(alpha = alpha), radius = 2.4f, center = end)
                    }
                }
                seeds.take(10).forEachIndexed { idx, s ->
                    val yFrac = (1f - ((s[1] + progress * (0.6f + s[2] * 0.4f)) % 1f))
                    val x = (s[0] * w + cos(progress * 5f + idx) * 10f).coerceIn(0f, w)
                    drawCircle(accentSecondary.copy(alpha = 0.35f), radius = 1.6f, center = Offset(x, yFrac * h))
                }
            }
            SeasonalOverlayEffect.SPARKS -> {
                seeds.forEachIndexed { idx, s ->
                    val yFrac = (1f - ((s[1] + progress * (0.6f + s[2] * 0.4f)) % 1f))
                    val x = (s[0] * w + cos(progress * 5f + idx) * 10f).coerceIn(0f, w)
                    val col = if (idx % 2 == 0) accentSecondary else accentPrimary
                    drawCircle(
                        color = col.copy(alpha = 0.25f + 0.35f * (1f - yFrac)),
                        radius = 1.6f + s[2] * 2f,
                        center = Offset(x, yFrac * h)
                    )
                }
            }
            SeasonalOverlayEffect.LANTERNS -> {
                seeds.take(6).forEachIndexed { idx, s ->
                    val yFrac = (1f - ((s[1] + progress * 0.35f) % 1f))
                    val sway = sin(progress * 6.28318f + idx) * 8f
                    val cx = (s[0] * w + sway).coerceIn(18f, w - 18f)
                    val cy = yFrac * h
                    drawCircle(accentPrimary.copy(alpha = 0.16f * pulse), radius = 20f, center = Offset(cx, cy))
                    drawRoundRect(
                        color = accentSecondary.copy(alpha = 0.72f),
                        topLeft = Offset(cx - 6f, cy - 8f),
                        size = androidx.compose.ui.geometry.Size(12f, 16f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f, 5f)
                    )
                    drawCircle(accentPrimary.copy(alpha = 0.9f), radius = 2.5f, center = Offset(cx, cy + 1f))
                }
            }
            SeasonalOverlayEffect.CRESCENT_STARS -> {
                val mx = w - 46f
                val my = 38f
                drawCircle(accentPrimary.copy(alpha = 0.88f), radius = 16f, center = Offset(mx, my))
                drawCircle(scrimMaskColor(), radius = 13.5f, center = Offset(mx + 6f, my - 4f))
                seeds.take(10).forEachIndexed { idx, s ->
                    val sx = s[0] * (w - 70f)
                    val sy = (0.08f + s[1] * 0.48f) * h
                    val a = 0.25f + 0.55f * ((sin(progress * 6.28318f * 2f + idx) + 1f) * 0.5f)
                    drawFivePointStar(sx, sy, 3.2f + (idx % 2) * 1.6f, accentPrimary.copy(alpha = a))
                }
            }
            SeasonalOverlayEffect.SAKURA -> {
                seeds.take(12).forEachIndexed { idx, s ->
                    val yFrac = (s[1] + progress * 0.55f) % 1f
                    val x = (s[0] * w + sin(progress * 6.28318f + idx) * 20f).coerceIn(0f, w)
                    drawOval(
                        color = accentPrimary.copy(alpha = 0.52f),
                        topLeft = Offset(x, yFrac * h),
                        size = androidx.compose.ui.geometry.Size(8f, 4.5f)
                    )
                }
            }
            SeasonalOverlayEffect.LEAVES -> {
                seeds.take(10).forEachIndexed { idx, s ->
                    val yFrac = (s[1] + progress * 0.48f) % 1f
                    val x = (s[0] * w + cos(progress * 6.28318f + idx) * 18f).coerceIn(0f, w)
                    val col = if (idx % 2 == 0) accentPrimary else accentSecondary
                    drawOval(
                        color = col.copy(alpha = 0.58f),
                        topLeft = Offset(x, yFrac * h),
                        size = androidx.compose.ui.geometry.Size(9f, 5f)
                    )
                }
            }
            SeasonalOverlayEffect.COLOR_BURST -> {
                val palette = listOf(Color(0xFFEC4899), Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFA855F7))
                seeds.take(12).forEachIndexed { idx, s ->
                    val yFrac = (1f - ((s[1] + progress * 0.42f) % 1f))
                    val x = s[0] * w
                    drawCircle(
                        color = palette[idx % palette.size].copy(alpha = 0.16f * pulse),
                        radius = 12f + s[2] * 18f,
                        center = Offset(x, yFrac * h)
                    )
                }
            }
            SeasonalOverlayEffect.BOKEH -> {
                seeds.take(10).forEachIndexed { idx, s ->
                    val yFrac = (s[1] + sin(progress * 6.28318f + idx) * 0.04f).coerceIn(0.05f, 0.95f)
                    val col = if (idx % 3 == 0) accentSecondary else accentPrimary
                    drawCircle(
                        color = col.copy(alpha = 0.08f * pulse),
                        radius = 14f + s[2] * 18f,
                        center = Offset(s[0] * w, yFrac * h)
                    )
                }
            }
            SeasonalOverlayEffect.KOLAM_GLOW -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentSecondary.copy(alpha = 0.14f * pulse), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.28f),
                        radius = w * 0.48f
                    ),
                    radius = w * 0.48f,
                    center = Offset(w * 0.5f, h * 0.28f)
                )
            }
            SeasonalOverlayEffect.LIGHTNING_GLOW -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentPrimary.copy(alpha = 0.12f * pulse), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.22f),
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = Offset(w * 0.5f, h * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentSecondary.copy(alpha = 0.10f * (1f - pulse + 0.35f)), Color.Transparent),
                        center = Offset(w * 0.2f, h * 0.55f),
                        radius = w * 0.42f
                    ),
                    radius = w * 0.42f,
                    center = Offset(w * 0.2f, h * 0.55f)
                )
            }
            SeasonalOverlayEffect.NONE -> Unit
        }
    }
}

private fun scrimMaskColor(): Color = Color(0xFF06241B)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFivePointStar(
    cx: Float,
    cy: Float,
    outerR: Float,
    color: Color
) {
    val innerR = outerR * 0.45f
    val path = androidx.compose.ui.graphics.Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val ang = Math.toRadians((i * 36 - 90).toDouble())
        val x = cx + cos(ang).toFloat() * r
        val y = cy + sin(ang).toFloat() * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFestiveBell(
    cx: Float,
    topY: Float,
    r: Float,
    color: Color,
    swayOffset: Float
) {
    val x = cx + swayOffset * 0.4f
    val bellPath = androidx.compose.ui.graphics.Path().apply {
        moveTo(x, topY)
        cubicTo(x - r * 0.8f, topY + r * 0.2f, x - r * 0.9f, topY + r * 1.15f, x - r * 1.2f, topY + r * 1.4f)
        lineTo(x + r * 1.2f, topY + r * 1.4f)
        cubicTo(x + r * 0.9f, topY + r * 1.15f, x + r * 0.8f, topY + r * 0.2f, x, topY)
        close()
    }
    drawPath(bellPath, color = color)
    drawCircle(color = color.copy(alpha = 0.95f), radius = r * 0.22f, center = Offset(x, topY + r * 1.52f))
    // Ribbon bow dot on top
    drawCircle(color = Color(0xFFEF4444).copy(alpha = 0.9f), radius = r * 0.22f, center = Offset(x, topY - 1f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSantaSleighSilhouette(
    x: Float,
    y: Float,
    color: Color,
    noseGlow: Color
) {
    // Sleigh runner & curved body
    val runner = androidx.compose.ui.graphics.Path().apply {
        moveTo(x, y + 12f)
        lineTo(x + 24f, y + 12f)
        lineTo(x + 29f, y + 7f)
    }
    drawPath(runner, color = color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
    drawRoundRect(
        color = color,
        topLeft = Offset(x + 3f, y + 3f),
        size = androidx.compose.ui.geometry.Size(20f, 8f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
    )
    // Stylized gift sack + hat silhouette (minimal vector icon, no face)
    drawCircle(color = color, radius = 4f, center = Offset(x + 12f, y))
    // Reins line connecting sleigh to two reindeer silhouettes
    drawLine(color.copy(alpha = 0.65f), Offset(x + 23f, y + 5f), Offset(x + 56f, y + 3f), strokeWidth = 1.2f)
    listOf(38f, 54f).forEachIndexed { idx, dx ->
        drawOval(
            color = color,
            topLeft = Offset(x + dx - 5f, y + 1f),
            size = androidx.compose.ui.geometry.Size(10f, 5.5f)
        )
        // Antler hints
        drawLine(color, Offset(x + dx + 5f, y + 1f), Offset(x + dx + 8f, y - 4f), strokeWidth = 1.3f)
        drawLine(color, Offset(x + dx + 4f, y + 1f), Offset(x + dx + 5f, y - 4f), strokeWidth = 1.3f)
        // Tiny glowing red nose spark on the lead reindeer
        if (idx == 1) {
            drawCircle(noseGlow.copy(alpha = 0.9f), radius = 1.8f, center = Offset(x + dx + 7f, y + 2f))
        }
    }
}

