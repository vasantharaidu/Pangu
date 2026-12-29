package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.R
import java.util.Calendar
import java.util.Date

/**
 * Maps each of the 12 supported group currencies to authentic regional festivals & celebrations
 * around the world — adding zero raster image bytes to keep the APK well under 20 MB.
 */
object GlobalFestivalEngine {

    private data class CurrencyFestivalDef(
        val id: String,
        val name: String,
        val badgeLabel: String,
        val greetingText: String,
        val localGreeting: String,
        val window: SeasonalDateWindow,
        val overlay: SeasonalOverlayEffect,
        val accentPrimary: Color,
        val accentSecondary: Color,
        val scrimTop: Color,
        val scrimMid: Color,
        val scrimBottom: Color,
        val cardBg: Color,
        val cardBorder: Color,
        val greetingColor: Color,
        val bgRes: Int? = null,
        val priority: Int = 15
    ) {
        fun toSpec(fallbackThemeId: PanguSeasonalThemeId = PanguSeasonalThemeId.DOOMSDAY): SeasonalThemeSpec =
            SeasonalThemeSpec(
                id = fallbackThemeId,
                name = name,
                badgeLabel = badgeLabel,
                greetingText = greetingText,
                tamilGreeting = localGreeting,
                bgRes = bgRes,
                overlayEffect = overlay,
                accentPrimary = accentPrimary,
                accentSecondary = accentSecondary,
                scrimTop = scrimTop,
                scrimMid = scrimMid,
                scrimBottom = scrimBottom,
                cardBg = cardBg,
                cardBorder = cardBorder,
                greetingColor = greetingColor,
                defaultWindow = window,
                priority = priority,
                festivalKey = id
            )
    }

    private val festivalChristmas = CurrencyFestivalDef(
        id = "christmas_world",
        name = "Christmas & Winter Wonderland",
        badgeLabel = "Christmas Season",
        greetingText = "Merry Christmas! Bells, stars & joyful splits.",
        localGreeting = "இனிய கிறிஸ்துமஸ் • Season's Greetings",
        window = SeasonalDateWindow(12, 1, 12, 26),
        overlay = SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH,
        accentPrimary = Color(0xFFFBBF24),
        accentSecondary = Color(0xFF10B981),
        scrimTop = Color(0xB8081814),
        scrimMid = Color(0x7A0A2018),
        scrimBottom = Color(0xEE040D0A),
        cardBg = Color(0x8A0E241C),
        cardBorder = Color(0x4DFBBF24),
        greetingColor = Color(0xFFFEF3C7),
        bgRes = R.drawable.img_bg_christmas,
        priority = 22
    )

    private val festivalSummerChristmas = festivalChristmas.copy(
        id = "christmas_summer",
        name = "Summer Christmas (AUS)",
        badgeLabel = "Merry Summer Xmas",
        greetingText = "Sunny Christmas down under! Stars, sleigh & cheer.",
        localGreeting = "Happy Holidays • Australia",
        accentPrimary = Color(0xFF38BDF8),
        accentSecondary = Color(0xFFFBBF24),
        scrimTop = Color(0xAD082032),
        scrimMid = Color(0x730B2E40),
        scrimBottom = Color(0xEB04121C)
    )

    private val festivalNewYear = CurrencyFestivalDef(
        id = "new_year_world",
        name = "New Year Celebration",
        badgeLabel = "New Year",
        greetingText = "Happy New Year! Fresh balances, fresh start.",
        localGreeting = "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்",
        window = SeasonalDateWindow(12, 27, 1, 5),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFFE2E8F0),
        accentSecondary = Color(0xFFEAB308),
        scrimTop = Color(0xAD0A0E20),
        scrimMid = Color(0x730C1226),
        scrimBottom = Color(0xEB060914),
        cardBg = Color(0x8C0F172A),
        cardBorder = Color(0x38E2E8F0),
        greetingColor = Color(0xFFF8FAFC),
        bgRes = R.drawable.img_bg_new_year,
        priority = 30
    )

    private val festivalLunarNewYear = CurrencyFestivalDef(
        id = "lunar_new_year",
        name = "Lunar New Year",
        badgeLabel = "Lunar New Year",
        greetingText = "Prosperity & lanterns! Gong Xi Fa Cai.",
        localGreeting = "恭喜发财 • Happy Lunar New Year",
        window = SeasonalDateWindow(1, 20, 2, 16),
        overlay = SeasonalOverlayEffect.LANTERNS,
        accentPrimary = Color(0xFFF59E0B),
        accentSecondary = Color(0xFFEF4444),
        scrimTop = Color(0xD93B0A0A),
        scrimMid = Color(0xB85C1111),
        scrimBottom = Color(0xF21F0404),
        cardBg = Color(0x8C3D0E0E),
        cardBorder = Color(0x55FBBF24),
        greetingColor = Color(0xFFFEF3C7),
        priority = 24
    )

    private val festivalEidRamadan = CurrencyFestivalDef(
        id = "eid_ramadan",
        name = "Ramadan & Eid Celebration",
        badgeLabel = "Eid & Ramadan",
        greetingText = "Eid Mubarak! Peace, crescent skies & sharing.",
        localGreeting = "عيد مبارك • Blessed Season",
        window = SeasonalDateWindow(3, 1, 4, 5),
        overlay = SeasonalOverlayEffect.CRESCENT_STARS,
        accentPrimary = Color(0xFFFBBF24),
        accentSecondary = Color(0xFF10B981),
        scrimTop = Color(0xDB05231C),
        scrimMid = Color(0xB80A362C),
        scrimBottom = Color(0xF2031410),
        cardBg = Color(0x8C072921),
        cardBorder = Color(0x4DFBBF24),
        greetingColor = Color(0xFFFEF3C7),
        priority = 24
    )

    private val festivalEidAdha = festivalEidRamadan.copy(
        id = "eid_adha",
        name = "Eid al-Adha",
        badgeLabel = "Eid al-Adha",
        greetingText = "Eid al-Adha Mubarak! Gratitude & togetherness.",
        localGreeting = "عيد أضحى مبارك",
        window = SeasonalDateWindow(5, 22, 6, 5),
        priority = 24
    )

    private val festivalHoli = CurrencyFestivalDef(
        id = "holi",
        name = "Holi — Festival of Colors",
        badgeLabel = "Happy Holi",
        greetingText = "Splash of colors, laughter & shared treats!",
        localGreeting = "இனிய ஹோலி • रंगों का त्योहार",
        window = SeasonalDateWindow(3, 1, 3, 20),
        overlay = SeasonalOverlayEffect.COLOR_BURST,
        accentPrimary = Color(0xFFEC4899),
        accentSecondary = Color(0xFFFACC15),
        scrimTop = Color(0xD62A0D3D),
        scrimMid = Color(0xB818224A),
        scrimBottom = Color(0xF212081F),
        cardBg = Color(0x8C231036),
        cardBorder = Color(0x4DF472B6),
        greetingColor = Color(0xFFFCE7F3),
        priority = 22
    )

    private val festivalOnam = CurrencyFestivalDef(
        id = "onam",
        name = "Onam Harvest Festival",
        badgeLabel = "Happy Onam",
        greetingText = "Golden pookalam & grand sadya moments!",
        localGreeting = "ഓണാശംസകൾ • Happy Onam",
        window = SeasonalDateWindow(8, 20, 9, 10),
        overlay = SeasonalOverlayEffect.KOLAM_GLOW,
        accentPrimary = Color(0xFFFACC15),
        accentSecondary = Color(0xFFF97316),
        scrimTop = Color(0xD42E1B06),
        scrimMid = Color(0xB83B2308),
        scrimBottom = Color(0xF21A0E03),
        cardBg = Color(0x8C331E07),
        cardBorder = Color(0x4DFACC15),
        greetingColor = Color(0xFFFEF9C3),
        priority = 18
    )

    private val festivalDiwali = CurrencyFestivalDef(
        id = "diwali_world",
        name = "Diwali / Deepavali",
        badgeLabel = "Diwali",
        greetingText = "Happy Diwali! Lights, sweets & prosperity.",
        localGreeting = "இனிய தீபாவளி நல்வாழ்த்துக்கள்",
        window = SeasonalDateWindow(10, 20, 11, 15),
        overlay = SeasonalOverlayEffect.BOKEH,
        accentPrimary = Color(0xFFFBBF24),
        accentSecondary = Color(0xFFA855F7),
        scrimTop = Color(0xA6120C2A),
        scrimMid = Color(0x75160E30),
        scrimBottom = Color(0xEB0A0618),
        cardBg = Color(0x851C1238),
        cardBorder = Color(0x40FBBF24),
        greetingColor = Color(0xFFFEF3C7),
        bgRes = R.drawable.img_bg_diwali,
        priority = 24
    )

    private val festivalPongal = CurrencyFestivalDef(
        id = "pongal_world",
        name = "Pongal / Harvest Festival",
        badgeLabel = "Pongal Special",
        greetingText = "Happy Pongal! Harvest warmth & togetherness.",
        localGreeting = "இனிய பொங்கல் நல்வாழ்த்துக்கள்",
        window = SeasonalDateWindow(1, 12, 1, 18),
        overlay = SeasonalOverlayEffect.KOLAM_GLOW,
        accentPrimary = Color(0xFFF97316),
        accentSecondary = Color(0xFFFACC15),
        scrimTop = Color(0x9E2A1208),
        scrimMid = Color(0x75241008),
        scrimBottom = Color(0xEB140A06),
        cardBg = Color(0x8530160C),
        cardBorder = Color(0x3DFACC15),
        greetingColor = Color(0xFFFFEDD5),
        bgRes = R.drawable.img_bg_pongal,
        priority = 26
    )

    private val festivalSakura = CurrencyFestivalDef(
        id = "sakura_jp",
        name = "Sakura Cherry Blossom",
        badgeLabel = "Sakura Season",
        greetingText = "Hanami blossoms & peaceful spring gatherings.",
        localGreeting = "桜の季節 • Sakura Season",
        window = SeasonalDateWindow(3, 20, 4, 25),
        overlay = SeasonalOverlayEffect.SAKURA,
        accentPrimary = Color(0xFFF9A8D4),
        accentSecondary = Color(0xFFFDE68A),
        scrimTop = Color(0xD92B1226),
        scrimMid = Color(0xB83D1B35),
        scrimBottom = Color(0xF21A0A17),
        cardBg = Color(0x8C33152D),
        cardBorder = Color(0x4DF9A8D4),
        greetingColor = Color(0xFFFCE7F3),
        priority = 22
    )

    private val festivalMomiji = CurrencyFestivalDef(
        id = "autumn_leaves",
        name = "Autumn Foliage & Harvest",
        badgeLabel = "Autumn Season",
        greetingText = "Warm golden leaves & cozy group trips.",
        localGreeting = "紅葉 • Harvest Season",
        window = SeasonalDateWindow(10, 1, 11, 20),
        overlay = SeasonalOverlayEffect.LEAVES,
        accentPrimary = Color(0xFFF97316),
        accentSecondary = Color(0xFFFACC15),
        scrimTop = Color(0xD92E1409),
        scrimMid = Color(0xB8421B0A),
        scrimBottom = Color(0xF21A0A04),
        cardBg = Color(0x8C361709),
        cardBorder = Color(0x4DF97316),
        greetingColor = Color(0xFFFFEDD5),
        priority = 16
    )

    private val festivalJuly4 = CurrencyFestivalDef(
        id = "july_4",
        name = "Independence Day (USA)",
        badgeLabel = "4th of July",
        greetingText = "Stars, fireworks & summer BBQ splits!",
        localGreeting = "Happy Independence Day",
        window = SeasonalDateWindow(7, 1, 7, 6),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFF60A5FA),
        accentSecondary = Color(0xFFF87171),
        scrimTop = Color(0xD90A1738),
        scrimMid = Color(0xB8181A3D),
        scrimBottom = Color(0xF2060B1E),
        cardBg = Color(0x8C0D1B3D),
        cardBorder = Color(0x4D60A5FA),
        greetingColor = Color(0xFFDBEAFE),
        priority = 25
    )

    private val festivalThanksgivingUS = festivalMomiji.copy(
        id = "thanksgiving_us",
        name = "Thanksgiving (USA)",
        badgeLabel = "Thanksgiving",
        greetingText = "Grateful hearts, warm feasts & fair splits!",
        localGreeting = "Happy Thanksgiving",
        window = SeasonalDateWindow(11, 20, 11, 30),
        priority = 23
    )

    private val festivalCanadaDay = CurrencyFestivalDef(
        id = "canada_day",
        name = "Canada Day",
        badgeLabel = "Canada Day",
        greetingText = "Maple leaves & fireworks across the north!",
        localGreeting = "Bonne fête du Canada",
        window = SeasonalDateWindow(6, 28, 7, 3),
        overlay = SeasonalOverlayEffect.LEAVES,
        accentPrimary = Color(0xFFEF4444),
        accentSecondary = Color(0xFFF8FAFC),
        scrimTop = Color(0xD92E0B0E),
        scrimMid = Color(0xB8451116),
        scrimBottom = Color(0xF21A0507),
        cardBg = Color(0x8C380D11),
        cardBorder = Color(0x4DF87171),
        greetingColor = Color(0xFFFEE2E2),
        priority = 25
    )

    private val festivalThanksgivingCA = festivalThanksgivingUS.copy(
        id = "thanksgiving_ca",
        name = "Thanksgiving (Canada)",
        badgeLabel = "Thanksgiving CA",
        greetingText = "Crisp autumn leaves & grateful feasts!",
        localGreeting = "Action de grâce",
        window = SeasonalDateWindow(10, 8, 10, 15),
        priority = 23
    )

    private val festivalBonfire = CurrencyFestivalDef(
        id = "bonfire_uk",
        name = "Bonfire Night (UK)",
        badgeLabel = "Bonfire Night",
        greetingText = "Sparklers & warm skies across Britain!",
        localGreeting = "Remember, Remember",
        window = SeasonalDateWindow(11, 3, 11, 7),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFFF59E0B),
        accentSecondary = Color(0xFF60A5FA),
        scrimTop = Color(0xD910152B),
        scrimMid = Color(0xB81D1A33),
        scrimBottom = Color(0xF2080A17),
        cardBg = Color(0x8C151A30),
        cardBorder = Color(0x4DF59E0B),
        greetingColor = Color(0xFFFEF3C7),
        priority = 26
    )

    private val festivalSingaporeNational = CurrencyFestivalDef(
        id = "sg_national",
        name = "Singapore National Day",
        badgeLabel = "Majulah Singapura",
        greetingText = "Red & white fireworks over Marina Bay!",
        localGreeting = "Happy National Day • SG",
        window = SeasonalDateWindow(8, 5, 8, 12),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFFEF4444),
        accentSecondary = Color(0xFFF8FAFC),
        scrimTop = Color(0xD9330A0F),
        scrimMid = Color(0xB8471018),
        scrimBottom = Color(0xF21F0508),
        cardBg = Color(0x8C380B12),
        cardBorder = Color(0x4DF87171),
        greetingColor = Color(0xFFFEE2E2),
        priority = 25
    )

    private val festivalMerdeka = CurrencyFestivalDef(
        id = "my_merdeka",
        name = "Hari Merdeka (Malaysia)",
        badgeLabel = "Merdeka",
        greetingText = "Selamat Hari Merdeka! Unity & celebration.",
        localGreeting = "Malaysia Madani",
        window = SeasonalDateWindow(8, 28, 9, 2),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFFFACC15),
        accentSecondary = Color(0xFF3B82F6),
        scrimTop = Color(0xD90A1836),
        scrimMid = Color(0xB814274A),
        scrimBottom = Color(0xF2050D1E),
        cardBg = Color(0x8C0D1D3B),
        cardBorder = Color(0x4DFACC15),
        greetingColor = Color(0xFFFEF9C3),
        priority = 25
    )

    private val festivalAustraliaDay = CurrencyFestivalDef(
        id = "au_day",
        name = "Australia Day",
        badgeLabel = "Australia Day",
        greetingText = "Summer skies & harbour fireworks!",
        localGreeting = "Cheers, Mate • AU",
        window = SeasonalDateWindow(1, 24, 1, 28),
        overlay = SeasonalOverlayEffect.FIREWORKS,
        accentPrimary = Color(0xFFFACC15),
        accentSecondary = Color(0xFF10B981),
        scrimTop = Color(0xD907241D),
        scrimMid = Color(0xB80E3328),
        scrimBottom = Color(0xF2041410),
        cardBg = Color(0x8C092921),
        cardBorder = Color(0x4DFACC15),
        greetingColor = Color(0xFFFEF9C3),
        priority = 25
    )

    private val festivalGulfNational = CurrencyFestivalDef(
        id = "gulf_national",
        name = "National Day Celebration",
        badgeLabel = "National Day",
        greetingText = "Starlight & pride across the Gulf!",
        localGreeting = "يوم وطني سعيد",
        window = SeasonalDateWindow(11, 29, 12, 5),
        overlay = SeasonalOverlayEffect.CRESCENT_STARS,
        accentPrimary = Color(0xFF10B981),
        accentSecondary = Color(0xFFFBBF24),
        scrimTop = Color(0xD906241B),
        scrimMid = Color(0xB80B3326),
        scrimBottom = Color(0xF203120D),
        cardBg = Color(0x8C07291F),
        cardBorder = Color(0x4D10B981),
        greetingColor = Color(0xFFD1FAE5),
        priority = 25
    )

    private val festivalHalloween = CurrencyFestivalDef(
        id = "halloween",
        name = "Halloween Spooky Night",
        badgeLabel = "Halloween",
        greetingText = "Spooky treats, lanterns & group party splits!",
        localGreeting = "Happy Halloween",
        window = SeasonalDateWindow(10, 26, 11, 1),
        overlay = SeasonalOverlayEffect.LANTERNS,
        accentPrimary = Color(0xFFF97316),
        accentSecondary = Color(0xFFA855F7),
        scrimTop = Color(0xD91A0E2B),
        scrimMid = Color(0xB82B1638),
        scrimBottom = Color(0xF20F071A),
        cardBg = Color(0x8C211133),
        cardBorder = Color(0x4DF97316),
        greetingColor = Color(0xFFFFEDD5),
        priority = 22
    )

    private val festivalEasterSpring = CurrencyFestivalDef(
        id = "easter_spring",
        name = "Spring & Easter Celebration",
        badgeLabel = "Spring & Easter",
        greetingText = "Bright spring days & joyful gatherings!",
        localGreeting = "Happy Easter • Joyful Spring",
        window = SeasonalDateWindow(4, 1, 4, 20),
        overlay = SeasonalOverlayEffect.COLOR_BURST,
        accentPrimary = Color(0xFF34D399),
        accentSecondary = Color(0xFFFBBF24),
        scrimTop = Color(0xD90C2929),
        scrimMid = Color(0xB8143B38),
        scrimBottom = Color(0xF2061717),
        cardBg = Color(0x8C0F2E2C),
        cardBorder = Color(0x4D34D399),
        greetingColor = Color(0xFFD1FAE5),
        priority = 18
    )

    private val byCurrency: Map<String, List<CurrencyFestivalDef>> = mapOf(
        "INR" to listOf(festivalNewYear, festivalPongal, festivalHoli, festivalOnam, festivalDiwali, festivalChristmas),
        "USD" to listOf(festivalNewYear, festivalJuly4, festivalHalloween, festivalThanksgivingUS, festivalChristmas),
        "EUR" to listOf(festivalNewYear, festivalEasterSpring, festivalMomiji, festivalChristmas),
        "GBP" to listOf(festivalNewYear, festivalEasterSpring, festivalDiwali, festivalBonfire, festivalChristmas),
        "AED" to listOf(festivalNewYear, festivalEidRamadan, festivalEidAdha, festivalGulfNational, festivalChristmas),
        "SAR" to listOf(festivalNewYear, festivalEidRamadan, festivalEidAdha, festivalGulfNational),
        "QAR" to listOf(festivalNewYear, festivalEidRamadan, festivalEidAdha, festivalGulfNational),
        "SGD" to listOf(festivalNewYear, festivalLunarNewYear, festivalEidRamadan, festivalSingaporeNational, festivalDiwali, festivalChristmas),
        "MYR" to listOf(festivalNewYear, festivalLunarNewYear, festivalEidRamadan, festivalMerdeka, festivalDiwali, festivalChristmas),
        "JPY" to listOf(festivalNewYear, festivalSakura, festivalMomiji, festivalChristmas),
        "AUD" to listOf(festivalNewYear, festivalAustraliaDay, festivalEasterSpring, festivalSummerChristmas),
        "CAD" to listOf(festivalNewYear, festivalCanadaDay, festivalThanksgivingCA, festivalHalloween, festivalChristmas)
    )

    fun resolveForCurrency(
        currencyCode: String?,
        date: Date = Date(),
        config: SeasonalAdminConfig = SeasonalAdminConfig()
    ): SeasonalThemeSpec {
        // Respect owner manual override first
        if (config.mode.equals("MANUAL", ignoreCase = true)) {
            return PanguSeasonalThemes.byId(config.overrideThemeId)
        }
        val code = currencyCode?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
        val candidates = byCurrency[code] ?: byCurrency["INR"].orEmpty()
        val matched = candidates
            .filter { it.window.contains(date) }
            .maxByOrNull { it.priority }
        if (matched != null) {
            val mappedId = when (matched.id) {
                "christmas_world", "christmas_summer" -> PanguSeasonalThemeId.CHRISTMAS
                "new_year_world" -> PanguSeasonalThemeId.NEW_YEAR
                "pongal_world" -> PanguSeasonalThemeId.PONGAL
                "diwali_world" -> PanguSeasonalThemeId.DIWALI
                else -> PanguSeasonalThemeId.DOOMSDAY
            }
            return matched.toSpec(mappedId)
        }
        return PanguSeasonalThemes.resolveActive(date, config)
    }

    /** Human-readable list of festivals supported for a currency (used in previews / info chips). */
    fun festivalNamesForCurrency(currencyCode: String?): List<String> {
        val code = currencyCode?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
        return (byCurrency[code] ?: byCurrency["INR"].orEmpty()).map { it.badgeLabel }
    }
}
