package com.example.ui.theme

import java.util.Calendar
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure, zero-dependency perpetual calendar calculator that automatically computes
 * Indian (solar + lunisolar), Islamic (Hijri), Chinese/East Asian (lunar), Christian
 * (Computus), and fixed/nth-weekday international festivals for ANY Gregorian year
 * without hardcoded yearly lookup tables.
 */
object FestivalCalendarCalculator {
    private const val RAD = PI / 180.0
    private const val IST_OFFSET_DAYS = 5.5 / 24.0

    data class ExactWindow(
        val startEpochDay: Long,
        val endEpochDay: Long
    ) {
        fun contains(epochDay: Long): Boolean = epochDay in startEpochDay..endEpochDay

        fun toDateWindow(): SeasonalDateWindow {
            val s = jdToYmd(startEpochDay + 2440587.5)
            val e = jdToYmd(endEpochDay + 2440587.5)
            return SeasonalDateWindow(s.month, s.day, e.month, e.day)
        }
    }

    data class Ymd(val year: Int, val month: Int, val day: Int)

    private val yearCache = ConcurrentHashMap<Int, Map<String, List<ExactWindow>>>()

    fun epochDayOf(date: Date): Long {
        val cal = Calendar.getInstance().apply { time = date }
        return ymdToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun windowsForYear(year: Int): Map<String, List<ExactWindow>> =
        yearCache.getOrPut(year) { computeYear(year) }

    fun ymdToEpochDay(year: Int, month: Int, day: Int): Long =
        floor(gregorianToJd(year, month, day) + 0.5 - 2440588.0).toLong()

    private fun jdToEpochDay(jd: Double): Long =
        floor(jd + 0.5 - 2440588.0).toLong()

    private fun gregorianToJd(yearIn: Int, monthIn: Int, day: Int): Double {
        var y = yearIn
        var m = monthIn
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    fun jdToYmd(jd: Double): Ymd {
        val z = floor(jd + 0.5).toLong()
        var a = z
        if (z >= 2299161L) {
            val alpha = floor((z - 1867216.25) / 36524.25).toLong()
            a = z + 1 + alpha - floor(alpha / 4.0).toLong()
        }
        val b = a + 1524
        val c = floor((b - 122.1) / 365.25).toLong()
        val d = floor(365.25 * c).toLong()
        val e = floor((b - d) / 30.6001).toLong()
        val day = (b - d - floor(30.6001 * e).toLong()).toInt()
        val month = if (e < 14) (e - 1).toInt() else (e - 13).toInt()
        val year = if (month > 2) (c - 4716).toInt() else (c - 4715).toInt()
        return Ymd(year, month, day)
    }

    private fun normDeg(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** Meeus Chapter 49 simplified New/Full Moon shifted to IST (UTC+5:30). */
    private fun moonPhaseJd(k: Double): Double {
        val t = k / 1236.85
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t
        var jde = 2451550.09766 + 29.530588861 * k + 0.00015437 * t2 - 0.000000150 * t3 + 0.00000000073 * t4
        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        val m = normDeg(2.5534 + 29.10535670 * k - 0.0000014 * t2) * RAD
        val mp = normDeg(201.5643 + 385.81693528 * k + 0.0107582 * t2) * RAD
        val f = normDeg(160.7108 + 390.67050284 * k - 0.0016118 * t2) * RAD
        val isNew = kotlin.math.abs(k - kotlin.math.round(k)) < 0.01
        jde += if (isNew) {
            -0.40720 * sin(mp) + 0.17241 * e * sin(m) + 0.01608 * sin(2 * mp) +
                0.01039 * sin(2 * f) + 0.00739 * e * sin(mp - m) - 0.00514 * e * sin(mp + m) +
                0.00208 * e * e * sin(2 * m) - 0.00111 * sin(mp - 2 * f)
        } else {
            -0.40614 * sin(mp) + 0.17302 * e * sin(m) + 0.01614 * sin(2 * mp) +
                0.01043 * sin(2 * f) + 0.00734 * e * sin(mp - m) - 0.00515 * e * sin(mp + m) +
                0.00209 * e * e * sin(2 * m) - 0.00111 * sin(mp - 2 * f)
        }
        return jde + IST_OFFSET_DAYS
    }

    /** Sidereal (Nirayana / Lahiri) solar longitude in degrees [0, 360). */
    private fun siderealSunLon(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = normDeg(280.46646 + 36000.76983 * t)
        val m = normDeg(357.52911 + 35999.05029 * t) * RAD
        val trop = normDeg(l0 + 1.914602 * sin(m) + 0.019993 * sin(2 * m))
        val ayanamsha = 23.85 + (t * 100.0) * 0.01396
        return normDeg(trop - ayanamsha)
    }

    /** Tabular Islamic (Kuwaiti) calendar to Julian Day (handles 2 occurrences in 1 Gregorian year). */
    private fun hijriToJd(hy: Int, hm: Int, hd: Int): Double =
        floor((11 * hy + 3) / 30.0) + 354 * hy + 30 * hm - floor((hm - 1) / 2.0) + hd + 1948440 - 385 - 0.5

    /** Meeus/Jones/Butcher Gregorian Computus for Easter Sunday. */
    private fun easterEpochDay(year: Int): Long {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return ymdToEpochDay(year, month, day)
    }

    /** Nth occurrence of [calendarDow] (e.g. Calendar.SUNDAY) in [year]-[month]. */
    private fun nthWeekdayEpochDay(year: Int, month: Int, calendarDow: Int, n: Int): Long {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, 1)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val delta = (calendarDow - firstDow + 7) % 7
        val day = 1 + delta + (n - 1) * 7
        return ymdToEpochDay(year, month, day)
    }

    private data class MoonEntry(val k: Int, val jd: Double, val sign: Int, val ymd: Ymd)

    private fun computeYear(year: Int): Map<String, List<ExactWindow>> {
        val map = mutableMapOf<String, MutableList<ExactWindow>>()
        fun add(id: String, startDay: Long, endDay: Long = startDay) {
            map.getOrPut(id) { mutableListOf() }.add(ExactWindow(startDay, endDay))
        }
        fun addFixed(id: String, sm: Int, sd: Int, em: Int = sm, ed: Int = sd) {
            if (sm <= em || (sm == em && sd <= ed)) {
                add(id, ymdToEpochDay(year, sm, sd), ymdToEpochDay(year, em, ed))
            } else {
                // Year-wrapping window (e.g. Dec 27 -> Jan 5): add both halves overlapping this year.
                add(id, ymdToEpochDay(year - 1, sm, sd), ymdToEpochDay(year, em, ed))
                add(id, ymdToEpochDay(year, sm, sd), ymdToEpochDay(year + 1, em, ed))
            }
        }

        // --- Fixed Global & Indian Festivals ---
        addFixed("new_year_world", 12, 27, 1, 5)
        addFixed("lohri", 1, 13, 1, 13)
        addFixed("pongal_world", 1, 14, 1, 17)
        addFixed("au_day", 1, 24, 1, 28)
        addFixed("republic_day_in", 1, 26, 1, 26)
        addFixed("valentines_day", 2, 12, 2, 14)
        addFixed("womens_day", 3, 7, 3, 8)
        addFixed("st_patricks_day", 3, 16, 3, 17)
        addFixed("sakura_jp", 3, 20, 4, 25)
        addFixed("tamil_new_year", 4, 13, 4, 15)
        addFixed("ambedkar_jayanti", 4, 14, 4, 14)
        addFixed("earth_day", 4, 21, 4, 22)
        addFixed("labour_day", 5, 1, 5, 1)
        addFixed("cinco_de_mayo", 5, 5, 5, 5)
        addFixed("canada_day", 6, 29, 7, 2)
        addFixed("july_4", 7, 2, 7, 5)
        addFixed("bastille_day", 7, 13, 7, 14)
        addFixed("sg_national", 8, 5, 8, 12)
        addFixed("independence_day_in", 8, 14, 8, 15)
        addFixed("my_merdeka", 8, 28, 9, 2)
        addFixed("oktoberfest", 9, 20, 10, 6)
        addFixed("gandhi_jayanti", 10, 2, 10, 2)
        addFixed("halloween", 10, 28, 11, 1)
        addFixed("bonfire_uk", 11, 4, 11, 6)
        addFixed("childrens_day_in", 11, 14, 11, 14)
        addFixed("gulf_national", 11, 29, 12, 5)
        addFixed("christmas_world", 12, 1, 12, 26)
        addFixed("christmas_summer", 12, 1, 12, 26)

        // --- Nth-Weekday International Celebrations ---
        val mothers = nthWeekdayEpochDay(year, 5, Calendar.SUNDAY, 2)
        add("mothers_day", mothers, mothers)
        val fathers = nthWeekdayEpochDay(year, 6, Calendar.SUNDAY, 3)
        add("fathers_day", fathers, fathers)
        val thanksCa = nthWeekdayEpochDay(year, 10, Calendar.MONDAY, 2)
        add("thanksgiving_ca", thanksCa - 2, thanksCa)
        val thanksUs = nthWeekdayEpochDay(year, 11, Calendar.THURSDAY, 4)
        add("thanksgiving_us", thanksUs, thanksUs + 2)

        // --- Christian Movable Feasts (Computus) ---
        val easter = easterEpochDay(year)
        add("easter_spring", easter - 2, easter + 1)

        // --- Islamic / Hijri Festivals (handles leap/dual occurrences per year) ---
        val approxHy = floor((year - 622) * 33.0 / 32.0).toInt()
        for (hy in (approxHy - 1)..(approxHy + 2)) {
            val hijriNy = jdToEpochDay(hijriToJd(hy, 1, 1))
            if (jdToYmd(hijriNy + 2440587.5).year == year) add("islamic_new_year", hijriNy, hijriNy)
            val ashura = jdToEpochDay(hijriToJd(hy, 1, 10))
            if (jdToYmd(ashura + 2440587.5).year == year) add("ashura", ashura, ashura)
            val mawlid = jdToEpochDay(hijriToJd(hy, 3, 12))
            if (jdToYmd(mawlid + 2440587.5).year == year) add("mawlid", mawlid, mawlid)
            val ramStart = jdToEpochDay(hijriToJd(hy, 9, 1))
            val ramEnd = jdToEpochDay(hijriToJd(hy, 9, 30))
            if (jdToYmd(ramStart + 2440587.5).year == year || jdToYmd(ramEnd + 2440587.5).year == year) {
                add("ramadan", ramStart, ramEnd)
            }
            val eidFitr = jdToEpochDay(hijriToJd(hy, 10, 1))
            if (jdToYmd(eidFitr + 2440587.5).year == year) add("eid_ramadan", eidFitr, eidFitr + 2)
            val eidAdha = jdToEpochDay(hijriToJd(hy, 12, 10))
            if (jdToYmd(eidAdha + 2440587.5).year == year) add("eid_adha", eidAdha, eidAdha + 2)
        }

        // --- Astronomical Lunar & Indian Lunisolar Festivals (Meeus + Lahiri Sidereal) ---
        val kStart = floor((year - 2000.1) * 12.3685).toInt()
        val newMoons = mutableListOf<MoonEntry>()
        val fullMoons = mutableListOf<MoonEntry>()
        for (k in kStart..(kStart + 16)) {
            val nJd = moonPhaseJd(k.toDouble())
            val np = jdToYmd(nJd)
            if (np.year == year) newMoons.add(MoonEntry(k, nJd, floor(siderealSunLon(nJd) / 30.0).toInt(), np))
            val fJd = moonPhaseJd(k + 0.5)
            val fp = jdToYmd(fJd)
            if (fp.year == year) fullMoons.add(MoonEntry(k, fJd, floor(siderealSunLon(fJd) / 30.0).toInt(), fp))
        }

        // East Asian Lunar New Year (first New Moon on/after Jan 21)
        val lny = newMoons.firstOrNull { (it.ymd.month == 1 && it.ymd.day >= 21) || it.ymd.month == 2 }
        if (lny != null) {
            val lnyDay = jdToEpochDay(lny.jd)
            add("lunar_new_year", lnyDay, lnyDay + 6)
            add("lantern_festival", lnyDay + 14, lnyDay + 14)
            val midAutumn = jdToEpochDay(moonPhaseJd(lny.k + 7.5))
            if (jdToYmd(midAutumn + 2440587.5).year == year) {
                add("mid_autumn", midAutumn - 1, midAutumn)
            }
        }

        // Indian Lunisolar Festivals
        val chaitraNm = newMoons.firstOrNull { it.sign == 11 && it.ymd.month >= 3 }
        if (chaitraNm != null) {
            val vasant = jdToEpochDay(moonPhaseJd(chaitraNm.k - 2.0)) + 5
            if (jdToYmd(vasant + 2440587.5).year == year) add("vasant_panchami", vasant, vasant)
            val shivaratri = jdToEpochDay(moonPhaseJd(chaitraNm.k - 1.0)) - 1
            if (jdToYmd(shivaratri + 2440587.5).year == year) add("maha_shivaratri", shivaratri, shivaratri)
            val holi = jdToEpochDay(moonPhaseJd(chaitraNm.k - 0.5))
            if (jdToYmd(holi + 2440587.5).year == year) add("holi", holi - 1, holi)
            val ugadi = jdToEpochDay(chaitraNm.jd) + 1
            add("ugadi", ugadi, ugadi)
            add("rama_navami", ugadi + 8, ugadi + 8)
            add("mahavir_jayanti", ugadi + 12, ugadi + 12)
            val hanuman = jdToEpochDay(moonPhaseJd(chaitraNm.k + 0.5))
            if (jdToYmd(hanuman + 2440587.5).year == year) add("hanuman_jayanti", hanuman, hanuman)
            val akshaya = jdToEpochDay(moonPhaseJd(chaitraNm.k + 1.0)) + 3
            if (jdToYmd(akshaya + 2440587.5).year == year) add("akshaya_tritiya", akshaya, akshaya)
        }

        val buddhaFm = fullMoons.firstOrNull { it.sign == 0 }
        if (buddhaFm != null) {
            val bDay = jdToEpochDay(buddhaFm.jd)
            add("buddha_purnima", bDay, bDay)
        }

        val ganeshNm = newMoons.firstOrNull { it.sign == 4 }
        if (ganeshNm != null) {
            val rathYatra = jdToEpochDay(moonPhaseJd(ganeshNm.k - 2.0)) + 2
            if (jdToYmd(rathYatra + 2440587.5).year == year) add("rath_yatra", rathYatra, rathYatra)
            val guruPurnima = jdToEpochDay(moonPhaseJd(ganeshNm.k - 1.5))
            if (jdToYmd(guruPurnima + 2440587.5).year == year) add("guru_purnima", guruPurnima, guruPurnima)
            val rakhi = jdToEpochDay(moonPhaseJd(ganeshNm.k - 0.5))
            if (jdToYmd(rakhi + 2440587.5).year == year) add("raksha_bandhan", rakhi, rakhi)
            val janmashtami = rakhi + 8
            if (jdToYmd(janmashtami + 2440587.5).year == year) add("janmashtami", janmashtami, janmashtami)
            val ganeshDay = jdToEpochDay(ganeshNm.jd) + 4
            add("ganesh_chaturthi", ganeshDay, ganeshDay + 2)
        }

        // Onam (Thiruvonam — solar Chingam late Aug / early Sep)
        val onamAnchor = ganeshNm?.let { jdToEpochDay(it.jd) - 8 } ?: ymdToEpochDay(year, 8, 30)
        add("onam", onamAnchor - 2, onamAnchor + 2)

        val ashwinNm = newMoons.firstOrNull { it.sign == 5 }
        if (ashwinNm != null) {
            val navStart = jdToEpochDay(ashwinNm.jd) + 1
            add("navaratri", navStart, navStart + 8)
            add("dussehra", navStart + 9, navStart + 9)
            val karva = jdToEpochDay(moonPhaseJd(ashwinNm.k + 0.5)) + 4
            if (jdToYmd(karva + 2440587.5).year == year) add("karva_chauth", karva, karva)
        }

        val diwaliNm = newMoons.firstOrNull { it.sign == 6 }
        if (diwaliNm != null) {
            val diwaliDay = jdToEpochDay(diwaliNm.jd)
            add("diwali_world", diwaliDay - 2, diwaliDay + 2)
            add("chhath_puja", diwaliDay + 6, diwaliDay + 6)
            val gurpurab = jdToEpochDay(moonPhaseJd(diwaliNm.k + 0.5))
            if (jdToYmd(gurpurab + 2440587.5).year == year) add("guru_nanak_jayanti", gurpurab, gurpurab)
        }

        val karthigaiFm = fullMoons.lastOrNull { it.sign == 7 }
        if (karthigaiFm != null) {
            val kDay = jdToEpochDay(karthigaiFm.jd)
            add("karthigai_deepam", kDay, kDay)
        }

        return map
    }
}
