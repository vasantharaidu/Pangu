package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.R
import java.util.Calendar
import java.util.Date

/**
 * Perpetual, currency-aware Indian & International festival engine.
 * Automatically resolves all 64 festivals for EVERY Gregorian year using
 * [FestivalCalendarCalculator] (zero hardcoded yearly tables, zero raster bloat)
 * plus any owner-added manual [CustomFestivalEntry] calendar entries.
 */
object GlobalFestivalEngine {

    enum class FestivalCategory(val label: String) {
        INDIAN("Indian"),
        INTERNATIONAL("International"),
        CUSTOM("Custom")
    }

    data class ScheduledFestival(
        val id: String,
        val name: String,
        val badgeLabel: String,
        val startEpochDay: Long,
        val endEpochDay: Long,
        val startDate: String,
        val endDate: String,
        val category: FestivalCategory,
        val isCustom: Boolean = false
    )

    private data class Palette(
        val overlay: SeasonalOverlayEffect,
        val accentPrimary: Color,
        val accentSecondary: Color,
        val scrimTop: Color,
        val scrimMid: Color,
        val scrimBottom: Color,
        val cardBg: Color,
        val cardBorder: Color,
        val greetingColor: Color,
        val bgRes: Int? = null
    )

    private data class CurrencyFestivalDef(
        val id: String,
        val name: String,
        val badgeLabel: String,
        val greetingText: String,
        val localGreeting: String,
        val palette: Palette,
        val category: FestivalCategory,
        val priority: Int = 18
    ) {
        fun toSpec(
            fallbackThemeId: PanguSeasonalThemeId = PanguSeasonalThemeId.DOOMSDAY,
            window: SeasonalDateWindow? = null
        ): SeasonalThemeSpec = SeasonalThemeSpec(
            id = fallbackThemeId,
            name = name,
            badgeLabel = badgeLabel,
            greetingText = greetingText,
            tamilGreeting = localGreeting,
            bgRes = palette.bgRes,
            overlayEffect = palette.overlay,
            accentPrimary = palette.accentPrimary,
            accentSecondary = palette.accentSecondary,
            scrimTop = palette.scrimTop,
            scrimMid = palette.scrimMid,
            scrimBottom = palette.scrimBottom,
            cardBg = palette.cardBg,
            cardBorder = palette.cardBorder,
            greetingColor = palette.greetingColor,
            defaultWindow = window,
            priority = priority,
            festivalKey = id
        )
    }

    // Reusable zero-raster color/overlay palettes
    private val pChristmas = Palette(
        SeasonalOverlayEffect.CHRISTMAS_BELLS_SLEIGH, Color(0xFFFBBF24), Color(0xFF10B981),
        Color(0xB8081814), Color(0x7A0A2018), Color(0xEE040D0A),
        Color(0x8A0E241C), Color(0x4DFBBF24), Color(0xFFFEF3C7), R.drawable.img_bg_christmas
    )
    private val pSummerXmas = pChristmas.copy(
        accentPrimary = Color(0xFF38BDF8), accentSecondary = Color(0xFFFBBF24),
        scrimTop = Color(0xAD082032), scrimMid = Color(0x730B2E40), scrimBottom = Color(0xEB04121C)
    )
    private val pNewYear = Palette(
        SeasonalOverlayEffect.FIREWORKS, Color(0xFFE2E8F0), Color(0xFFEAB308),
        Color(0xAD0A0E20), Color(0x730C1226), Color(0xEB060914),
        Color(0x8C0F172A), Color(0x38E2E8F0), Color(0xFFF8FAFC), R.drawable.img_bg_new_year
    )
    private val pDiwali = Palette(
        SeasonalOverlayEffect.BOKEH, Color(0xFFFBBF24), Color(0xFFA855F7),
        Color(0xA6120C2A), Color(0x75160E30), Color(0xEB0A0618),
        Color(0x851C1238), Color(0x40FBBF24), Color(0xFFFEF3C7), R.drawable.img_bg_diwali
    )
    private val pPongal = Palette(
        SeasonalOverlayEffect.KOLAM_GLOW, Color(0xFFF97316), Color(0xFFFACC15),
        Color(0x9E2A1208), Color(0x75241008), Color(0xEB140A06),
        Color(0x8530160C), Color(0x3DFACC15), Color(0xFFFFEDD5), R.drawable.img_bg_pongal
    )
    private val pSaffronGold = Palette(
        SeasonalOverlayEffect.KOLAM_GLOW, Color(0xFFFACC15), Color(0xFFF97316),
        Color(0xD42E1B06), Color(0xB83B2308), Color(0xF21A0E03),
        Color(0x8C331E07), Color(0x4DFACC15), Color(0xFFFEF9C3)
    )
    private val pSaffronSparks = pSaffronGold.copy(overlay = SeasonalOverlayEffect.SPARKS)
    private val pIndianTricolor = Palette(
        SeasonalOverlayEffect.FIREWORKS, Color(0xFFF97316), Color(0xFF22C55E),
        Color(0xD60C1A2E), Color(0xB8112B22), Color(0xF2060E18),
        Color(0x8C0E1E30), Color(0x4DF97316), Color(0xFFF8FAFC)
    )
    private val pLunarRed = Palette(
        SeasonalOverlayEffect.LANTERNS, Color(0xFFF59E0B), Color(0xFFEF4444),
        Color(0xD93B0A0A), Color(0xB85C1111), Color(0xF21F0404),
        Color(0x8C3D0E0E), Color(0x55FBBF24), Color(0xFFFEF3C7)
    )
    private val pEidGreen = Palette(
        SeasonalOverlayEffect.CRESCENT_STARS, Color(0xFFFBBF24), Color(0xFF10B981),
        Color(0xDB05231C), Color(0xB80A362C), Color(0xF2031410),
        Color(0x8C072921), Color(0x4DFBBF24), Color(0xFFFEF3C7)
    )
    private val pColorBurst = Palette(
        SeasonalOverlayEffect.COLOR_BURST, Color(0xFFEC4899), Color(0xFFFACC15),
        Color(0xD62A0D3D), Color(0xB818224A), Color(0xF212081F),
        Color(0x8C231036), Color(0x4DF472B6), Color(0xFFFCE7F3)
    )
    private val pSakura = Palette(
        SeasonalOverlayEffect.SAKURA, Color(0xFFF9A8D4), Color(0xFFFDE68A),
        Color(0xD92B1226), Color(0xB83D1B35), Color(0xF21A0A17),
        Color(0x8C33152D), Color(0x4DF9A8D4), Color(0xFFFCE7F3)
    )
    private val pAutumn = Palette(
        SeasonalOverlayEffect.LEAVES, Color(0xFFF97316), Color(0xFFFACC15),
        Color(0xD92E1409), Color(0xB8421B0A), Color(0xF21A0A04),
        Color(0x8C361709), Color(0x4DF97316), Color(0xFFFFEDD5)
    )
    private val pRedWhite = Palette(
        SeasonalOverlayEffect.FIREWORKS, Color(0xFFEF4444), Color(0xFFF8FAFC),
        Color(0xD9330A0F), Color(0xB8471018), Color(0xF21F0508),
        Color(0x8C380B12), Color(0x4DF87171), Color(0xFFFEE2E2)
    )
    private val pRoyalBlueGold = Palette(
        SeasonalOverlayEffect.FIREWORKS, Color(0xFF60A5FA), Color(0xFFFBBF24),
        Color(0xD90A1738), Color(0xB8181A3D), Color(0xF2060B1E),
        Color(0x8C0D1B3D), Color(0x4D60A5FA), Color(0xFFDBEAFE)
    )
    private val pSpringGreen = Palette(
        SeasonalOverlayEffect.COLOR_BURST, Color(0xFF34D399), Color(0xFFFBBF24),
        Color(0xD90C2929), Color(0xB8143B38), Color(0xF2061717),
        Color(0x8C0F2E2C), Color(0x4D34D399), Color(0xFFD1FAE5)
    )
    private val pMidnightPurple = Palette(
        SeasonalOverlayEffect.CRESCENT_STARS, Color(0xFF818CF8), Color(0xFF38BDF8),
        Color(0xD90E1030), Color(0xB81A1D4D), Color(0xF207081A),
        Color(0x8C141740), Color(0x4D818CF8), Color(0xFFE0E7FF)
    )
    private val pHalloween = Palette(
        SeasonalOverlayEffect.LANTERNS, Color(0xFFF97316), Color(0xFFA855F7),
        Color(0xD91A0E2B), Color(0xB82B1638), Color(0xF20F071A),
        Color(0x8C211133), Color(0x4DF97316), Color(0xFFFFEDD5)
    )
    private val pGulfGreen = pEidGreen.copy(
        accentPrimary = Color(0xFF10B981), accentSecondary = Color(0xFFFBBF24),
        cardBorder = Color(0x4D10B981), greetingColor = Color(0xFFD1FAE5)
    )
    private val pGoldDiya = Palette(
        SeasonalOverlayEffect.LANTERNS, Color(0xFFFBBF24), Color(0xFFF97316),
        Color(0xD92B1506), Color(0xB83D1F08), Color(0xF2170B03),
        Color(0x8C301807), Color(0x4DFBBF24), Color(0xFFFEF3C7)
    )

    private fun ind(id: String, name: String, badge: String, greet: String, local: String, p: Palette, prio: Int = 20) =
        CurrencyFestivalDef(id, name, badge, greet, local, p, FestivalCategory.INDIAN, prio)

    private fun intl(id: String, name: String, badge: String, greet: String, local: String, p: Palette, prio: Int = 18) =
        CurrencyFestivalDef(id, name, badge, greet, local, p, FestivalCategory.INTERNATIONAL, prio)

    // ALL 64 Perpetual Festival Definitions (Indian + International)
    private val allDefs: Map<String, CurrencyFestivalDef> = listOf(
        // --- Core & Global Celebrations ---
        intl("new_year_world", "New Year Celebration", "New Year", "Happy New Year! Fresh balances, fresh start.", "இனிய புத்தாண்டு நல்வாழ்த்துக்கள்", pNewYear, 30),
        intl("christmas_world", "Christmas & Winter Wonderland", "Christmas Season", "Merry Christmas! Bells, stars & joyful splits.", "இனிய கிறிஸ்துமஸ் • Season's Greetings", pChristmas, 24),
        intl("christmas_summer", "Summer Christmas (AUS)", "Merry Summer Xmas", "Sunny Christmas down under! Stars, sleigh & cheer.", "Happy Holidays • Australia", pSummerXmas, 24),
        intl("easter_spring", "Easter & Spring Celebration", "Easter", "Happy Easter! Bright spring days & joyful gatherings.", "ஈஸ்டர் நல்வாழ்த்துக்கள் • Joyful Spring", pSpringGreen, 21),
        intl("valentines_day", "Valentine's Day", "Valentine's Day", "Celebrate love, dinners & thoughtful gestures.", "Happy Valentine's Day", pSakura.copy(accentPrimary = Color(0xFFF43F5E), accentSecondary = Color(0xFFFDA4AF)), 17),
        intl("womens_day", "International Women's Day", "Women's Day", "Celebrating strength, grace & inspiring women everywhere.", "மகளிர் தின வாழ்த்துக்கள்", pSakura.copy(accentPrimary = Color(0xFFC084FC), accentSecondary = Color(0xFFF472B6)), 17),
        intl("earth_day", "Earth Day", "Earth Day", "Small mindful choices make a greener tomorrow.", "Happy Earth Day", pSpringGreen, 14),
        intl("labour_day", "International Workers' Day", "May Day", "Cheers to hard work, rest & shared wins!", "உழைப்பாளர் தின வாழ்த்துக்கள்", pRoyalBlueGold.copy(overlay = SeasonalOverlayEffect.SPARKS), 17),
        intl("mothers_day", "Mother's Day", "Mother's Day", "Celebrating unconditional love & family warmth.", "அன்னையர் தின வாழ்த்துக்கள்", pSakura, 19),
        intl("fathers_day", "Father's Day", "Father's Day", "Thanking every dad for steady guidance & care.", "தந்தையர் தின வாழ்த்துக்கள்", pRoyalBlueGold.copy(overlay = SeasonalOverlayEffect.SPARKS), 19),
        intl("halloween", "Halloween Spooky Night", "Halloween", "Spooky treats, lanterns & group party splits!", "Happy Halloween", pHalloween, 22),

        // --- East Asian / Lunar Festivals ---
        intl("lunar_new_year", "Lunar New Year", "Lunar New Year", "Prosperity & lanterns! Gong Xi Fa Cai.", "恭喜发财 • Happy Lunar New Year", pLunarRed, 25),
        intl("lantern_festival", "Lantern Festival", "Lantern Festival", "Warm glowing skies & sweet reunion moments.", "元宵节快乐 • Lantern Festival", pLunarRed, 20),
        intl("mid_autumn", "Mid-Autumn Festival", "Mid-Autumn", "Mooncakes, lantern walks & autumn family gatherings.", "中秋节快乐 • Mid-Autumn", pGoldDiya, 21),
        intl("sakura_jp", "Sakura Cherry Blossom", "Sakura Season", "Hanami blossoms & peaceful spring gatherings.", "桜の季節 • Sakura Season", pSakura, 16),

        // --- Islamic / Hijri Festivals (Perpetual Tabular Kuwaiti) ---
        intl("islamic_new_year", "Islamic New Year (Hijri)", "Hijri New Year", "Peaceful beginnings & blessings for the year ahead.", "سنة هجرية سعيدة", pEidGreen, 22),
        intl("ashura", "Day of Ashura", "Ashura", "Reflection, gratitude & kindness to all.", "يوم عاشوراء", pMidnightPurple, 20),
        intl("mawlid", "Mawlid al-Nabi", "Milad-un-Nabi", "Peace, compassion & community blessings.", "المولد النبوي الشريف", pEidGreen, 22),
        intl("ramadan", "Ramadan", "Ramadan Mubarak", "Blessed month of reflection, generosity & shared iftar.", "رمضان كريم • Ramadan Kareem", pEidGreen, 8),
        intl("eid_ramadan", "Eid al-Fitr", "Eid Mubarak", "Eid Mubarak! Peace, crescent skies & sweet feasts.", "عيد مبارك • ரம்ஜான் வாழ்த்துக்கள்", pEidGreen, 28),
        intl("eid_adha", "Eid al-Adha", "Eid al-Adha", "Eid al-Adha Mubarak! Gratitude & togetherness.", "عيد أضحى مبارك • பக்ரீத் வாழ்த்துக்கள்", pEidGreen, 28),

        // --- Regional International National & Cultural Days ---
        intl("au_day", "Australia Day", "Australia Day", "Summer skies & harbour fireworks!", "Cheers, Mate • AU", pGulfGreen.copy(overlay = SeasonalOverlayEffect.FIREWORKS, accentPrimary = Color(0xFFFACC15)), 25),
        intl("st_patricks_day", "St. Patrick's Day", "St. Patrick's", "Emerald cheer, good luck & festive rounds!", "Lá Fhéile Pádraig sona duit", pGulfGreen.copy(overlay = SeasonalOverlayEffect.SPARKS), 20),
        intl("cinco_de_mayo", "Cinco de Mayo", "Cinco de Mayo", "Vibrant music, tacos & joyful fiesta splits!", "¡Feliz Cinco de Mayo!", pColorBurst, 19),
        intl("canada_day", "Canada Day", "Canada Day", "Maple leaves & fireworks across the north!", "Bonne fête du Canada", pRedWhite.copy(overlay = SeasonalOverlayEffect.LEAVES), 25),
        intl("july_4", "Independence Day (USA)", "4th of July", "Stars, fireworks & summer BBQ splits!", "Happy Independence Day • US", pRoyalBlueGold.copy(accentSecondary = Color(0xFFF87171)), 25),
        intl("bastille_day", "Bastille Day (France)", "Bastille Day", "Summer skies & sparkling celebrations across Europe!", "Joyeux 14 Juillet", pRoyalBlueGold.copy(accentSecondary = Color(0xFFF87171)), 22),
        intl("sg_national", "Singapore National Day", "Majulah Singapura", "Red & white fireworks over Marina Bay!", "Happy National Day • SG", pRedWhite, 25),
        intl("my_merdeka", "Hari Merdeka (Malaysia)", "Merdeka", "Selamat Hari Merdeka! Unity & celebration.", "Malaysia Madani", pRoyalBlueGold.copy(accentPrimary = Color(0xFFFACC15), accentSecondary = Color(0xFF3B82F6)), 25),
        intl("oktoberfest", "Oktoberfest Season", "Oktoberfest", "Crisp autumn evenings, music & group tables!", "Prost! • Autumn Celebration", pAutumn, 16),
        intl("thanksgiving_ca", "Thanksgiving (Canada)", "Thanksgiving CA", "Crisp autumn leaves & grateful feasts!", "Action de grâce", pAutumn, 23),
        intl("bonfire_uk", "Bonfire Night (UK)", "Bonfire Night", "Sparklers & warm skies across Britain!", "Remember, Remember • 5th Nov", pRoyalBlueGold.copy(accentPrimary = Color(0xFFF59E0B)), 26),
        intl("thanksgiving_us", "Thanksgiving (USA)", "Thanksgiving", "Grateful hearts, warm feasts & fair splits!", "Happy Thanksgiving", pAutumn, 24),
        intl("gulf_national", "Gulf National Day", "National Day", "Starlight & pride across the Gulf!", "يوم وطني سعيد", pGulfGreen, 25),

        // --- ALL Indian National, Regional, Solar & Lunisolar Festivals ---
        ind("lohri", "Lohri Harvest Festival", "Happy Lohri", "Warm bonfires, rewri & Punjabi harvest cheer!", "लोहड़ी की शुभकामनाएं", pPongal, 22),
        ind("pongal_world", "Pongal / Makar Sankranti", "Pongal Special", "Happy Pongal & Sankranti! Harvest warmth & togetherness.", "இனிய பொங்கல் நல்வாழ்த்துக்கள்", pPongal, 26),
        ind("republic_day_in", "Republic Day (India)", "Republic Day", "Celebrating unity, pride & the spirit of India!", "குடியரசு தின வாழ்த்துக்கள்", pIndianTricolor, 27),
        ind("vasant_panchami", "Vasant Panchami", "Vasant Panchami", "Golden spring blooms, music & bright beginnings.", "वसंत पंचमी की शुभकामनाएं", pSaffronGold, 20),
        ind("maha_shivaratri", "Maha Shivaratri", "Maha Shivaratri", "Night of serenity, devotion & inner light.", "மகா சிவராத்திரி • हर हर महादेव", pMidnightPurple, 24),
        ind("holi", "Holi — Festival of Colors", "Happy Holi", "Splash of colors, laughter & shared treats!", "இனிய ஹோலி • रंगों का त्योहार", pColorBurst, 25),
        ind("ugadi", "Ugadi / Gudi Padwa", "Happy Ugadi", "New year sweetness, fresh beginnings & prosperity.", "உகாதி • युगादि शुभकामनाएं", pSaffronSparks, 24),
        ind("rama_navami", "Rama Navami", "Rama Navami", "Harmony, joy & festive blessings to your family.", "ஸ்ரீ ராம நவமி • राम नवमी", pSaffronGold, 22),
        ind("mahavir_jayanti", "Mahavir Jayanti", "Mahavir Jayanti", "Peace, kindness & harmony for every soul.", "महावीर जयंती की शुभकामनाएं", pSaffronSparks, 21),
        ind("tamil_new_year", "Tamil New Year / Vishu / Baisakhi", "Puthandu • Vishu", "Prosperity, harvest joy & bright new beginnings!", "இனிய தமிழ் புத்தாண்டு • വിഷു • Baisakhi", pSaffronGold, 25),
        ind("ambedkar_jayanti", "Ambedkar Jayanti", "Ambedkar Jayanti", "Honoring equality, knowledge & social progress.", "அம்பேத்கர் ஜெயந்தி", pRoyalBlueGold.copy(overlay = SeasonalOverlayEffect.SPARKS), 20),
        ind("hanuman_jayanti", "Hanuman Jayanti", "Hanuman Jayanti", "Strength, courage & devoted spirit.", "हनुमान जयंती की शुभकामनाएं", pPongal.copy(bgRes = null), 20),
        ind("akshaya_tritiya", "Akshaya Tritiya", "Akshaya Tritiya", "Wishing lasting abundance & golden milestones!", "அட்சய திருதியை நல்வாழ்த்துக்கள்", pGoldDiya, 21),
        ind("buddha_purnima", "Buddha Purnima (Vesak)", "Buddha Purnima", "Mindfulness, peace & bright full-moon blessings.", "புத்த பூர்ணிமா • Happy Vesak", pMidnightPurple.copy(accentPrimary = Color(0xFFFDE68A)), 22),
        ind("rath_yatra", "Rath Yatra", "Rath Yatra", "Grand chariots, devotion & festive community joy.", "रथ यात्रा की शुभकामनाएं", pSaffronGold, 21),
        ind("guru_purnima", "Guru Purnima", "Guru Purnima", "Gratitude to every mentor, guide & teacher.", "குரு பூர்ணிமா • गुरु पूर्णिमा", pSaffronSparks, 20),
        ind("independence_day_in", "Independence Day (India)", "Independence Day", "Happy Independence Day! Pride & unity across India.", "சுதந்திர தின வாழ்த்துக்கள்", pIndianTricolor, 27),
        ind("raksha_bandhan", "Raksha Bandhan", "Raksha Bandhan", "Celebrating sibling bonds, sweets & lifelong care.", "रक्षा बंधन की शुभकामनाएं", pSakura.copy(accentPrimary = Color(0xFFFBBF24)), 23),
        ind("janmashtami", "Krishna Janmashtami", "Janmashtami", "Joyful midnight celebrations & festive sweets!", "கோகுலாஷ்டமி • कृष्ण जन्माष्टमी", pMidnightPurple.copy(accentPrimary = Color(0xFF38BDF8), accentSecondary = Color(0xFFFACC15)), 24),
        ind("onam", "Onam Harvest Festival", "Happy Onam", "Golden pookalam & grand sadya moments!", "ഓണാശംസകൾ • Happy Onam", pSaffronGold, 23),
        ind("ganesh_chaturthi", "Ganesh Chaturthi", "Ganesh Chaturthi", "Wishing wisdom, joy & sweet modak splits!", "விநாயகர் சதுர்த்தி • गणपति बप्पा मोरया", pGoldDiya, 25),
        ind("navaratri", "Navaratri / Durga Puja", "Navaratri", "Nine vibrant nights of music, dance & devotion!", "நவராத்திரி • শুভ শারদীয়", pColorBurst, 23),
        ind("gandhi_jayanti", "Gandhi Jayanti", "Gandhi Jayanti", "Peace, simplicity & harmony for all.", "காந்தி ஜெயந்தி • सत्य अहिंसा", pIndianTricolor.copy(overlay = SeasonalOverlayEffect.SPARKS), 24),
        ind("dussehra", "Dussehra / Vijayadashami", "Dussehra", "Victory of light, learning & bright new ventures!", "விஜயதசமி • दशहरा शुभकामनाएं", pSaffronSparks, 27),
        ind("karva_chauth", "Karva Chauth", "Karva Chauth", "Moonlit evening of love, devotion & togetherness.", "करवा चौथ की शुभकामनाएं", pLunarRed.copy(overlay = SeasonalOverlayEffect.CRESCENT_STARS), 21),
        ind("diwali_world", "Diwali / Deepavali", "Diwali", "Happy Diwali! Lights, sweets & prosperity.", "இனிய தீபாவளி நல்வாழ்த்துக்கள்", pDiwali, 28),
        ind("chhath_puja", "Chhath Puja", "Chhath Puja", "Warm sunrise prayers, gratitude & family gatherings.", "छठ पूजा की शुभकामनाएं", pPongal.copy(bgRes = null), 22),
        ind("childrens_day_in", "Children's Day (India)", "Children's Day", "Celebrating curiosity, laughter & bright dreams!", "குழந்தைகள் தின வாழ்த்துக்கள்", pColorBurst, 20),
        ind("guru_nanak_jayanti", "Guru Nanak Jayanti (Gurpurab)", "Gurpurab", "Warm langar, kindness & community harmony.", "ਗੁਰਪੁਰਬ ਦੀਆਂ ਵਧਾਈਆਂ", pSaffronGold, 24),
        ind("karthigai_deepam", "Karthigai Deepam", "Karthigai Deepam", "Rows of glowing lamps illuminating the night!", "கார்த்திகை தீபம் நல்வாழ்த்துக்கள்", pGoldDiya, 24)
    ).associateBy { it.id }

    private val allIndianIds = listOf(
        "lohri", "pongal_world", "republic_day_in", "vasant_panchami", "maha_shivaratri", "holi",
        "ugadi", "rama_navami", "mahavir_jayanti", "tamil_new_year", "ambedkar_jayanti",
        "hanuman_jayanti", "akshaya_tritiya", "buddha_purnima", "rath_yatra", "guru_purnima",
        "independence_day_in", "raksha_bandhan", "janmashtami", "onam", "ganesh_chaturthi",
        "navaratri", "gandhi_jayanti", "dussehra", "karva_chauth", "diwali_world", "chhath_puja",
        "childrens_day_in", "guru_nanak_jayanti", "karthigai_deepam"
    )

    private val sharedGlobalIds = listOf(
        "new_year_world", "valentines_day", "womens_day", "earth_day", "labour_day",
        "mothers_day", "fathers_day", "easter_spring", "eid_ramadan", "eid_adha",
        "christmas_world"
    )

    private val byCurrency: Map<String, List<String>> = mapOf(
        "INR" to (allIndianIds + sharedGlobalIds + listOf("lunar_new_year", "islamic_new_year", "ashura", "mawlid", "ramadan", "halloween")).distinct(),
        "USD" to (sharedGlobalIds + listOf("lunar_new_year", "st_patricks_day", "cinco_de_mayo", "july_4", "halloween", "thanksgiving_us", "diwali_world", "holi")).distinct(),
        "EUR" to (sharedGlobalIds + listOf("lunar_new_year", "st_patricks_day", "bastille_day", "oktoberfest", "halloween", "diwali_world")).distinct(),
        "GBP" to (sharedGlobalIds + listOf("lunar_new_year", "st_patricks_day", "holi", "diwali_world", "halloween", "bonfire_uk", "ramadan")).distinct(),
        "AED" to (sharedGlobalIds + listOf("islamic_new_year", "ashura", "mawlid", "ramadan", "diwali_world", "holi", "onam", "gulf_national")).distinct(),
        "SAR" to listOf("new_year_world", "islamic_new_year", "ashura", "mawlid", "ramadan", "eid_ramadan", "eid_adha", "earth_day", "gulf_national"),
        "QAR" to listOf("new_year_world", "islamic_new_year", "ashura", "mawlid", "ramadan", "eid_ramadan", "eid_adha", "earth_day", "gulf_national"),
        "SGD" to (sharedGlobalIds + listOf("lunar_new_year", "lantern_festival", "mid_autumn", "buddha_purnima", "sg_national", "ramadan", "pongal_world", "tamil_new_year", "diwali_world")).distinct(),
        "MYR" to (sharedGlobalIds + listOf("lunar_new_year", "lantern_festival", "mid_autumn", "buddha_purnima", "my_merdeka", "ramadan", "islamic_new_year", "mawlid", "pongal_world", "tamil_new_year", "diwali_world")).distinct(),
        "JPY" to (sharedGlobalIds + listOf("lunar_new_year", "sakura_jp", "mid_autumn", "halloween", "oktoberfest")).distinct(),
        "AUD" to (sharedGlobalIds.filter { it != "christmas_world" } + listOf("au_day", "lunar_new_year", "st_patricks_day", "diwali_world", "holi", "christmas_summer")).distinct(),
        "CAD" to (sharedGlobalIds + listOf("lunar_new_year", "st_patricks_day", "canada_day", "thanksgiving_ca", "halloween", "diwali_world", "guru_nanak_jayanti")).distinct()
    )

    val allFestivalIds: Set<String> = allDefs.keys

    fun buildCustomThemeSpec(entry: CustomFestivalEntry): SeasonalThemeSpec = SeasonalThemeSpec(
        id = PanguSeasonalThemeId.DOOMSDAY,
        name = entry.name,
        badgeLabel = entry.badgeLabel.ifBlank { entry.name },
        greetingText = entry.greetingText.ifBlank { "Happy ${entry.name}!" },
        tamilGreeting = entry.formatDateLabel(),
        bgRes = null,
        overlayEffect = entry.resolvedOverlay(),
        accentPrimary = Color(0xFFFBBF24),
        accentSecondary = Color(0xFF38BDF8),
        scrimTop = Color(0xD6101B2E),
        scrimMid = Color(0xB817263D),
        scrimBottom = Color(0xF2080E1A),
        cardBg = Color(0x8C101E33),
        cardBorder = Color(0x4DFBBF24),
        greetingColor = Color(0xFFFEF3C7),
        defaultWindow = entry.toDateWindow(),
        priority = 40,
        festivalKey = "custom_${entry.id}"
    )

    private fun coreThemeIdForFestival(festivalId: String): PanguSeasonalThemeId = when (festivalId) {
        "christmas_world", "christmas_summer" -> PanguSeasonalThemeId.CHRISTMAS
        "new_year_world" -> PanguSeasonalThemeId.NEW_YEAR
        "pongal_world" -> PanguSeasonalThemeId.PONGAL
        "diwali_world" -> PanguSeasonalThemeId.DIWALI
        else -> PanguSeasonalThemeId.DOOMSDAY
    }

    fun resolveForCurrency(
        currencyCode: String?,
        date: Date = Date(),
        config: SeasonalAdminConfig = SeasonalAdminConfig()
    ): SeasonalThemeSpec {
        // 1) Owner manual global theme override
        if (config.mode.equals("MANUAL", ignoreCase = true)) {
            return PanguSeasonalThemes.byId(config.overrideThemeId)
        }

        // 2) Owner manual calendar-picked custom festival entries (highest priority)
        val customMatch = config.customFestivals
            .firstOrNull { it.matchesCurrency(currencyCode) && it.contains(date) }
        if (customMatch != null) {
            return buildCustomThemeSpec(customMatch)
        }

        val code = currencyCode?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
        val cal = Calendar.getInstance().apply { time = date }
        val year = cal.get(Calendar.YEAR)
        val todayEpoch = FestivalCalendarCalculator.epochDayOf(date)
        val yearWindows = FestivalCalendarCalculator.windowsForYear(year)

        // 3) Perpetual automatic Indian & International festivals for this currency & year
        val candidateIds = byCurrency[code] ?: byCurrency["INR"].orEmpty()
        val matched = candidateIds
            .mapNotNull { id -> allDefs[id] }
            .mapNotNull { def ->
                val coreId = coreThemeIdForFestival(def.id)
                val customWin = if (coreId != PanguSeasonalThemeId.DOOMSDAY) config.customWindows[coreId] else null
                if (customWin != null) {
                    if (customWin.contains(date)) def to customWin else null
                } else {
                    val exactWin = yearWindows[def.id]?.firstOrNull { it.contains(todayEpoch) }
                    exactWin?.let { def to it.toDateWindow() }
                }
            }
            .maxByOrNull { (def, _) -> def.priority }

        if (matched != null) {
            val (def, win) = matched
            return def.toSpec(coreThemeIdForFestival(def.id), win)
        }

        // 4) Fallback to core seasonal theme (returns DOOMSDAY -> blank greeting on non-festival days)
        return PanguSeasonalThemes.resolveActive(date, config, code)
    }

    /** Human-readable list of festival labels supported for a currency. */
    fun festivalNamesForCurrency(currencyCode: String?): List<String> {
        val code = currencyCode?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
        return (byCurrency[code] ?: byCurrency["INR"].orEmpty())
            .mapNotNull { allDefs[it]?.badgeLabel }
    }

    /**
     * Returns ALL scheduled festivals (automatic perpetual + optional manual custom entries)
     * sorted chronologically for ANY Gregorian [year].
     * Pass [scope] = "ALL" for all 64+ festivals, "INDIAN" for Indian only,
     * "INTERNATIONAL" for International only, or a currency code like "INR", "USD", etc.
     */
    fun festivalsForYear(
        year: Int,
        scope: String = "ALL",
        customFestivals: List<CustomFestivalEntry> = emptyList()
    ): List<ScheduledFestival> {
        val normScope = scope.trim().uppercase().ifBlank { "ALL" }
        val yearWindows = FestivalCalendarCalculator.windowsForYear(year)
        val months = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        fun fmtDay(epoch: Long): String {
            val ymd = FestivalCalendarCalculator.jdToYmd(epoch + 2440587.5)
            return "${months.getOrElse(ymd.month.coerceIn(1, 12)) { "Jan" }} ${ymd.day}"
        }

        val ids = when (normScope) {
            "ALL" -> allDefs.keys.toList()
            "INDIAN" -> allDefs.values.filter { it.category == FestivalCategory.INDIAN }.map { it.id }
            "INTERNATIONAL" -> allDefs.values.filter { it.category == FestivalCategory.INTERNATIONAL }.map { it.id }
            else -> byCurrency[normScope] ?: byCurrency["INR"].orEmpty()
        }

        val autoItems = mutableListOf<ScheduledFestival>()
        ids.forEach { id ->
            val def = allDefs[id] ?: return@forEach
            val wins = yearWindows[id].orEmpty()
            wins.forEach { w ->
                val startYmd = FestivalCalendarCalculator.jdToYmd(w.startEpochDay + 2440587.5)
                val endYmd = FestivalCalendarCalculator.jdToYmd(w.endEpochDay + 2440587.5)
                // Avoid showing next-year wrap tail (e.g. Dec 27 -> Jan 5 duplicated on Jan 1)
                if (startYmd.year == year || endYmd.year == year) {
                    autoItems.add(
                        ScheduledFestival(
                            id = "${def.id}_${w.startEpochDay}",
                            name = def.name,
                            badgeLabel = def.badgeLabel,
                            startEpochDay = w.startEpochDay,
                            endEpochDay = w.endEpochDay,
                            startDate = fmtDay(w.startEpochDay),
                            endDate = fmtDay(w.endEpochDay),
                            category = def.category
                        )
                    )
                }
            }
        }

        val customItems = mutableListOf<ScheduledFestival>()
        customFestivals.forEach { entry ->
            val includeByScope = when (normScope) {
                "ALL", "CUSTOM" -> true
                "INDIAN" -> entry.currencyScope == "ALL" || entry.currencyScope == "INR"
                "INTERNATIONAL" -> entry.currencyScope != "INR"
                else -> entry.matchesCurrency(normScope)
            }
            if (!includeByScope) return@forEach
            entry.windowsForYear(year).forEach { w ->
                customItems.add(
                    ScheduledFestival(
                        id = "${entry.id}_${w.startEpochDay}",
                        name = entry.name,
                        badgeLabel = entry.badgeLabel,
                        startEpochDay = w.startEpochDay,
                        endEpochDay = w.endEpochDay,
                        startDate = fmtDay(w.startEpochDay),
                        endDate = fmtDay(w.endEpochDay),
                        category = FestivalCategory.CUSTOM,
                        isCustom = true
                    )
                )
            }
        }

        return (autoItems + customItems).sortedBy { it.startEpochDay }
    }
}
