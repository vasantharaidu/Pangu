package com.example.util

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.example.ui.theme.PanguThemePack
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class PanguVoiceLanguage(val code: String, val label: String) {
    EN("EN", "English"),
    TANGLISH("TANGLISH", "Tanglish"),
    TA("TA", "தமிழ்"),
    HINGLISH("HINGLISH", "Hinglish"),
    HI("HI", "हिन्दी");

    companion object {
        fun fromCode(code: String?): PanguVoiceLanguage =
            entries.firstOrNull { it.code == code } ?: EN
    }
}

enum class PanguVoiceStyle(
    val code: String,
    val label: String,
    val subtitle: String,
    val pitch: Float,
    val rate: Float
) {
    FRIENDLY("FRIENDLY", "Warm Buddy", "Polite & natural", 1.02f, 1.00f),
    HEROIC("HEROIC", "Commander", "Bold character tone", 0.85f, 0.96f),
    ENERGETIC("ENERGETIC", "Hype Spark", "Upbeat & punchy", 1.14f, 1.08f),
    CALM("CALM", "Zen Calm", "Measured & poised", 0.94f, 0.92f);

    companion object {
        fun fromCode(code: String?): PanguVoiceStyle =
            entries.firstOrNull { it.code == code } ?: FRIENDLY
    }
}

/**
 * Character-aware Android Text-to-Speech helper with natural neural voice selection and
 * rotating multi-line movie-character / festive personas per Theme Pack (e.g. J.A.R.V.I.S. for
 * Armor HUD, Thor for Stormbreaker, Hulk for Gamma Smash, Chai Master for Madras Coffee,
 * and Santa festive cheer during Christmas).
 */
object PanguVoiceEngine {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false

    private data class PendingSpeech(
        val text: String,
        val language: PanguVoiceLanguage,
        val style: PanguVoiceStyle,
        val pack: PanguThemePack?
    )

    @Volatile
    private var pendingUtterance: PendingSpeech? = null

    private val variantCounter = AtomicInteger(0)

    private fun pickVariant(options: List<String>, indexHint: Int? = null): String {
        if (options.isEmpty()) return ""
        val idx = (indexHint ?: variantCounter.getAndIncrement()) and 0x7FFFFFFF
        return options[idx % options.size]
    }

    fun phraseFor(
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage,
        style: PanguVoiceStyle = PanguVoiceStyle.FRIENDLY,
        detail: String = "",
        isChristmas: Boolean = false,
        variantIndex: Int? = null
    ): String {
        val cleanDetail = detail.trim().take(48)
        val suffixDetail = if (cleanDetail.isNotBlank()) " $cleanDetail." else ""

        if (language == PanguVoiceLanguage.TA) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                    PanguThemePack.ARMOR_HUD -> pickVariant(listOf(
                        "ஜார்விஸ் தயார். செலவு கணக்கில் பதிவாகிவிட்டது.",
                        "வணக்கம், செலவு துல்லியமாக சேர்க்கப்பட்டது."
                    ), variantIndex)
                    PanguThemePack.STORMBREAKER -> pickVariant(listOf(
                        "மின்னல் வேகத்தில் செலவு சேர்க்கப்பட்டது!",
                        "இடி முழக்கம்! புதிய செலவு பதிவாகியது!"
                    ), variantIndex)
                    PanguThemePack.GAMMA_SMASH -> "பூம்! செலவு அதிரடியாக பதிவானது!"
                    PanguThemePack.MADRAS_COFFEE -> "சுடச்சுட ஃபில்டர் காபி போல செலவு பதிவானது! நன்றி!"
                    else -> if (isChristmas) {
                        "ஹோ ஹோ ஹோ! கிறிஸ்துமஸ் வாழ்த்துகளுடன் செலவு சேர்க்கப்பட்டது!"
                    } else when (style) {
                        PanguVoiceStyle.HEROIC -> "அருமை அணி! செலவு பதிவாகிவிட்டது."
                        PanguVoiceStyle.ENERGETIC -> "அசத்தல்! செலவு சேர்க்கப்பட்டது!"
                        PanguVoiceStyle.CALM -> "அமைதியாக சேமிக்கப்பட்டது. நன்றி."
                        PanguVoiceStyle.FRIENDLY -> "செலவு சேர்க்கப்பட்டது. நன்றி!"
                    }
                }
                PanguSoundEvent.EXPENSE_UPDATED -> "செலவு திருத்தப்பட்டது. நன்றி!"
                PanguSoundEvent.EXPENSE_DELETED -> "செலவு நீக்கப்பட்டு கணக்கு சரி செய்யப்பட்டது."
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "கணக்கு முடிந்தது. மிக்க நன்றி!"
                PanguSoundEvent.MONTH_REVERTED -> "மாத கணக்கு மீண்டும் திறக்கப்பட்டது!"
                PanguSoundEvent.GROUP_RESET -> "குழு கணக்கு பூஜ்ஜியத்தில் இருந்து புதிதாக தொடங்கியது!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "புதிய தீம்"} இப்போது தயார்!"
                PanguSoundEvent.TOGGLE_ON -> "ஆன் செய்யப்பட்டது"
                PanguSoundEvent.TOGGLE_OFF -> "ஆஃப் செய்யப்பட்டது"
            }
        }

        if (language == PanguVoiceLanguage.HI) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                    PanguThemePack.ARMOR_HUD -> pickVariant(listOf(
                        "तैयार हैं सर। नया खर्च सफलतापूर्वक दर्ज हो गया।",
                        "जर्विस रिपोर्ट: हिसाब संतुलित कर दिया गया है।"
                    ), variantIndex)
                    PanguThemePack.STORMBREAKER -> "बिजली की रफ्तार से खर्च दर्ज हो गया!"
                    PanguThemePack.GAMMA_SMASH -> "धमाका! खर्च जुड़ गया!"
                    else -> if (isChristmas) {
                        "हो हो हो! मैरी क्रिसमस, खर्च जुड़ गया!"
                    } else when (style) {
                        PanguVoiceStyle.HEROIC -> "शाबाश टीम! खर्च दर्ज हो गया।"
                        PanguVoiceStyle.ENERGETIC -> "कमाल! खर्च जुड़ गया, धन्यवाद!"
                        PanguVoiceStyle.CALM -> "आसानी से सेव हो गया। धन्यवाद।"
                        PanguVoiceStyle.FRIENDLY -> "खर्च जुड़ गया। धन्यवाद!"
                    }
                }
                PanguSoundEvent.EXPENSE_UPDATED -> "खर्च अपडेट हो गया। धन्यवाद!"
                PanguSoundEvent.EXPENSE_DELETED -> "खर्च हटा दिया गया और हिसाब अपडेट हो गया।"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "हिसाब पूरा हुआ। बहुत धन्यवाद!"
                PanguSoundEvent.MONTH_REVERTED -> "पिछला महीना फिर से खोल दिया गया है!"
                PanguSoundEvent.GROUP_RESET -> "ग्रुप हिसाब ज़ीरो से फिर शुरू हो गया!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "नई थीम"} तैयार है!"
                PanguSoundEvent.TOGGLE_ON -> "चालू किया गया"
                PanguSoundEvent.TOGGLE_OFF -> "बंद किया गया"
            }
        }

        if (language == PanguVoiceLanguage.HINGLISH) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                    PanguThemePack.ARMOR_HUD -> pickVariant(listOf(
                        "At once sir, expense system mein log ho gaya.",
                        "Jarvis ready hai sir—hisaab ekdam balanced hai."
                    ), variantIndex)
                    PanguThemePack.STORMBREAKER -> pickVariant(listOf(
                        "Bijli ki speed se expense add ho gaya!",
                        "Thunderbolt entry! Sabka hisaab barabar!"
                    ), variantIndex)
                    PanguThemePack.GAMMA_SMASH -> "Boom! Hulk style mein expense add ho gaya!"
                    PanguThemePack.NEON_ARCADE -> "Level up! Naya expense save ho gaya!"
                    else -> if (isChristmas) {
                        "Ho ho ho! Christmas gift jaisa expense add ho gaya!"
                    } else "Expense add ho gaya. Shukriya!"
                }
                PanguSoundEvent.EXPENSE_UPDATED -> "Entry update ho gayi. Shukriya!"
                PanguSoundEvent.EXPENSE_DELETED -> "Transaction delete ho gaya aur balances sync ho gaye!"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Hisaab ekdam clear! Shukriya!"
                PanguSoundEvent.MONTH_REVERTED -> "Month close wapas khul gaya!"
                PanguSoundEvent.GROUP_RESET -> "Group bilkul fresh zero se start ho gaya!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} ready hai sir!"
                PanguSoundEvent.TOGGLE_ON -> "On ho gaya"
                PanguSoundEvent.TOGGLE_OFF -> "Off ho gaya"
            }
        }

        if (language == PanguVoiceLanguage.TANGLISH) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                    PanguThemePack.ARMOR_HUD -> pickVariant(listOf(
                        "Jarvis solren sir—expense clean-a log aachu!",
                        "Systems ready sir, split perfect-a mudinjiduchu!"
                    ), variantIndex)
                    PanguThemePack.STORMBREAKER -> pickVariant(listOf(
                        "Idiyum minnalum pola expense save aachu!",
                        "Stormbreaker style la split aachu, nandri!"
                    ), variantIndex)
                    PanguThemePack.GAMMA_SMASH -> "Mass-aana entry! Boom, add aachu!"
                    PanguThemePack.MADRAS_COFFEE -> pickVariant(listOf(
                        "Sudasuda filter kaapi pola expense add aachu!",
                        "Meter pottachu! Romba nandri nanba!"
                    ), variantIndex)
                    PanguThemePack.NEON_ARCADE -> "High score! Expense save aachu!"
                    else -> if (isChristmas) {
                        "Ho ho ho! Christmas special entry save aachu!"
                    } else "Expense add aachu. Romba nandri!"
                }
                PanguSoundEvent.EXPENSE_UPDATED -> "Expense update aachu. Super!"
                PanguSoundEvent.EXPENSE_DELETED -> "Entry delete panniyachu, balance correct aachu!"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Settle aachu! Vera level nanba!"
                PanguSoundEvent.MONTH_REVERTED -> "Pona maasam thirumba open aachu!"
                PanguSoundEvent.GROUP_RESET -> "Group full-a zero la irundhu fresh-a start aachu!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} ready! Kalakkal!"
                PanguSoundEvent.TOGGLE_ON -> "On aachu"
                PanguSoundEvent.TOGGLE_OFF -> "Off aachu"
            }
        }

        // English natural human & iconic movie-character personas (rotating so it's never repetitive)
        if (isChristmas && event != PanguSoundEvent.PACK_APPLIED && event != PanguSoundEvent.TOGGLE_ON && event != PanguSoundEvent.TOGGLE_OFF) {
            when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> return pickVariant(listOf(
                    "Ho ho ho! Wrapped and added nicely to your holiday ledger.$suffixDetail",
                    "Jingle bells! Another festive expense tallied with cheer."
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> return "Santa checked the list twice—transaction updated cleanly!"
                PanguSoundEvent.EXPENSE_DELETED -> return "No coal needed—entry removed and balances restored cleanly!"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> return pickVariant(listOf(
                    "Ho ho ho! All settled up warm and bright!",
                    "Seasons greetings! Payment confirmed and squared away."
                ), variantIndex)
                PanguSoundEvent.MONTH_REVERTED -> return "Merry rewind! The previous month is wide open again."
                PanguSoundEvent.GROUP_RESET -> return "Fresh winter snow—your group balance begins cleanly at zero!"
                else -> Unit
            }
        }

        return when (pack) {
            PanguThemePack.ARMOR_HUD -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "At once, sir. Transaction recorded in the ledger.$suffixDetail",
                    "Jarvis online. Splits calculated and telemetry synchronized.",
                    "Right away, sir. Ledger balances calibrated cleanly."
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> pickVariant(listOf(
                    "Calibration complete, sir. Transaction updated in the audit trail.",
                    "Adjustments indexed cleanly. All splits remain zero-sum."
                ), variantIndex)
                PanguSoundEvent.EXPENSE_DELETED -> pickVariant(listOf(
                    "Transaction purged from active tally, sir. Audit history preserved.",
                    "Consider it removed, sir. Member balances have been restored."
                ), variantIndex)
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> pickVariant(listOf(
                    "Payment verified, sir. Your accounts are balanced nicely.",
                    "Settlement confirmed. Zero discrepancies detected in the matrix."
                ), variantIndex)
                PanguSoundEvent.MONTH_REVERTED -> "Temporal rollback complete, sir. Previous billing cycle is open once more."
                PanguSoundEvent.GROUP_RESET -> "Clean slate protocol initialized. All group balances now stand at zero."
                PanguSoundEvent.PACK_APPLIED -> "Good evening, sir. Armor HUD diagnostics and ledger voice are online."
                PanguSoundEvent.TOGGLE_ON -> "Systems enabled."
                PanguSoundEvent.TOGGLE_OFF -> "Standing by on mute."
            }
            PanguThemePack.STORMBREAKER -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "By Odin's beard, the share is forged in thunder!$suffixDetail",
                    "Stormbreaker seals this expense! Well played, friend!",
                    "Another mighty entry struck cleanly into our ledger!"
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> pickVariant(listOf(
                    "Reforged in lightning! The numbers ring true!",
                    "Adjusted with Asgardian precision, friend!"
                ), variantIndex)
                PanguSoundEvent.EXPENSE_DELETED -> pickVariant(listOf(
                    "Struck cleanly from the scroll! Nothing escapes the Allfather's audit.",
                    "Gone like thunder! Balances stand restored!"
                ), variantIndex)
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> pickVariant(listOf(
                    "The debt is vanquished! Raise a glass to honor!",
                    "Settled in a flash of Bifrost light! Well done!"
                ), variantIndex)
                PanguSoundEvent.MONTH_REVERTED -> "By the Bifrost, time turns back! Your month is open again!"
                PanguSoundEvent.GROUP_RESET -> "A fresh dawn upon New Asgard! Balances set cleanly to zero!"
                PanguSoundEvent.PACK_APPLIED -> "Bring me the ledger! Stormbreaker is yours to command!"
                PanguSoundEvent.TOGGLE_ON -> "Thunder awaits!"
                PanguSoundEvent.TOGGLE_OFF -> "Quiet skies for now."
            }
            PanguThemePack.GAMMA_SMASH -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "SMASH! Transaction added cleanly!$suffixDetail",
                    "Big share, fair split! Hulk happy!"
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> "Banner checked the math—transaction updated!"
                PanguSoundEvent.EXPENSE_DELETED -> "CRUSHED! Expense deleted from active tally!"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "DEBT SMASHED! Everyone squared up!"
                PanguSoundEvent.MONTH_REVERTED -> "Hulk rewind calendar! Month open again!"
                PanguSoundEvent.GROUP_RESET -> "SMASH OLD CLUTTER! Fresh zero balance!"
                PanguSoundEvent.PACK_APPLIED -> "Gamma Smash active! Let's split fair!"
                PanguSoundEvent.TOGGLE_ON -> "Voice ON!"
                PanguSoundEvent.TOGGLE_OFF -> "Quiet mode."
            }
            PanguThemePack.SHIELD_ISSUE -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "Copy that, team. Expense logged and accounted for.$suffixDetail",
                    "Clean work, squad. Everyone's share is locked in."
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> "Field report updated cleanly, team."
                PanguSoundEvent.EXPENSE_DELETED -> "Entry struck from active ops. Audit trail holds firm."
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Outstanding teamwork. Settlement verified."
                PanguSoundEvent.MONTH_REVERTED -> "Rolling back the cycle. Back in position, team."
                PanguSoundEvent.GROUP_RESET -> "Fresh mission briefing—group starts clean at zero."
                PanguSoundEvent.PACK_APPLIED -> "Shield Issue active. I can balance this ledger all day."
                PanguSoundEvent.TOGGLE_ON -> "Comms open."
                PanguSoundEvent.TOGGLE_OFF -> "Comms silent."
            }
            PanguThemePack.VIBRANIUM_NOIR -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "Secured in the Vibranium vault.$suffixDetail",
                    "Royal precision—balanced cleanly to the paisa."
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> "Shuri's ledger scan updated the transaction."
                PanguSoundEvent.EXPENSE_DELETED -> "Entry cleared from active balance with honor."
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Honor upheld. Settlement confirmed."
                PanguSoundEvent.MONTH_REVERTED -> "The council reopens the prior cycle."
                PanguSoundEvent.GROUP_RESET -> "Vibranium clean slate—all balances stand at zero."
                PanguSoundEvent.PACK_APPLIED -> "Wakanda Forever. Vibranium Noir activated."
                PanguSoundEvent.TOGGLE_ON -> "Vault voice ready."
                PanguSoundEvent.TOGGLE_OFF -> "Vault silent."
            }
            PanguThemePack.MADRAS_COFFEE -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> pickVariant(listOf(
                    "Fresh filter kaapi served—your expense is in the ledger!$suffixDetail",
                    "Piping hot chai and crystal-clear splits. Thank you!"
                ), variantIndex)
                PanguSoundEvent.EXPENSE_UPDATED -> "Adjusted the decoction—expense updated cleanly!"
                PanguSoundEvent.EXPENSE_DELETED -> "Took it off the tea-shop slate! Balances updated."
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Counter bill cleared with a smile! Thank you!"
                PanguSoundEvent.MONTH_REVERTED -> "Reopened last month's notebook for one quick fix!"
                PanguSoundEvent.GROUP_RESET -> "Fresh clean cup, fresh zero balance!"
                PanguSoundEvent.PACK_APPLIED -> "Madras Filter Kaapi mode brewed and ready!"
                PanguSoundEvent.TOGGLE_ON -> "Serving voice!"
                PanguSoundEvent.TOGGLE_OFF -> "Quiet sip mode."
            }
            else -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "Mission expense logged. Good work, team.$suffixDetail"
                    PanguVoiceStyle.ENERGETIC -> pickVariant(listOf(
                        "Awesome! Expense added in style!",
                        "Boom! Clean split saved for the crew!"
                    ), variantIndex)
                    PanguVoiceStyle.CALM -> "Recorded smoothly into your ledger. Thank you."
                    PanguVoiceStyle.FRIENDLY -> pickVariant(listOf(
                        "Got it! Expense added and split cleanly.$suffixDetail",
                        "Nice! Everyone's share is updated. Thank you!"
                    ), variantIndex)
                }
                PanguSoundEvent.EXPENSE_UPDATED -> "Updated cleanly! Audit log recorded the change."
                PanguSoundEvent.EXPENSE_DELETED -> "Transaction removed and member balances restored."
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "Target cleared. Settlement confirmed."
                    PanguVoiceStyle.ENERGETIC -> "All squared up! Awesome job!"
                    PanguVoiceStyle.CALM -> "All settled peacefully. Thank you."
                    PanguVoiceStyle.FRIENDLY -> pickVariant(listOf(
                        "Payment confirmed! You're one step closer to zero!",
                        "Sweet! Settlement locked in cleanly."
                    ), variantIndex)
                }
                PanguSoundEvent.MONTH_REVERTED -> "Cycle reopened cleanly—previous entries restored."
                PanguSoundEvent.GROUP_RESET -> "Clean slate! Group balances are reset to zero."
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} pack is live and sounding great!"
                PanguSoundEvent.TOGGLE_ON -> "Turned on"
                PanguSoundEvent.TOGGLE_OFF -> "Turned off"
            }
        }
    }

    fun speakToggleCue(
        context: Context,
        featureLabel: String,
        enabled: Boolean,
        language: PanguVoiceLanguage,
        style: PanguVoiceStyle = PanguVoiceStyle.FRIENDLY
    ) {
        val text = when (language) {
            PanguVoiceLanguage.TA -> if (enabled) "$featureLabel ஆன்" else "$featureLabel ஆஃப்"
            PanguVoiceLanguage.HI -> if (enabled) "$featureLabel चालू" else "$featureLabel बंद"
            PanguVoiceLanguage.TANGLISH -> if (enabled) "$featureLabel on aachu" else "$featureLabel off aachu"
            PanguVoiceLanguage.HINGLISH -> if (enabled) "$featureLabel on ho gaya" else "$featureLabel off ho gaya"
            PanguVoiceLanguage.EN -> if (enabled) "$featureLabel on" else "$featureLabel off"
        }
        enqueueOrSpeak(context, PendingSpeech(text, language, style, pack = null))
    }

    fun speak(
        context: Context,
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage,
        style: PanguVoiceStyle = PanguVoiceStyle.FRIENDLY,
        respectRingerMode: Boolean = true,
        detail: String = "",
        isChristmas: Boolean = false
    ) {
        if (respectRingerMode) {
            val audioManager = context.getSystemService(AudioManager::class.java)
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
        }
        val text = phraseFor(
            pack = pack,
            event = event,
            language = language,
            style = style,
            detail = detail,
            isChristmas = isChristmas
        )
        enqueueOrSpeak(context, PendingSpeech(text, language, style, pack))
    }

    private fun enqueueOrSpeak(context: Context, speech: PendingSpeech) {
        val appContext = context.applicationContext
        if (tts == null) {
            pendingUtterance = speech
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    ready = (status == TextToSpeech.SUCCESS)
                    val pending = pendingUtterance
                    pendingUtterance = null
                    if (ready && pending != null) {
                        speakInternal(pending)
                    }
                }
            }
            return
        }
        if (!ready) {
            pendingUtterance = speech
            return
        }
        speakInternal(speech)
    }

    private fun selectNaturalVoice(
        engine: TextToSpeech,
        targetLocale: Locale,
        pack: PanguThemePack?
    ): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        if (voices.isEmpty()) return null
        val wantBritish = targetLocale.language == "en" &&
            (pack == PanguThemePack.ARMOR_HUD || pack == PanguThemePack.VIBRANIUM_NOIR)
        val wantIndianEn = targetLocale.language == "en" &&
            (pack == PanguThemePack.MADRAS_COFFEE || pack == PanguThemePack.TEMPLE_SILK || pack == PanguThemePack.SAFFRON_DAWN)

        fun score(v: Voice): Int {
            val vl = v.locale ?: return -1000
            if (vl.language != targetLocale.language) return -500
            var pts = 0
            if (!v.isNetworkConnectionRequired) pts += 60
            pts += when (v.quality) {
                Voice.QUALITY_VERY_HIGH -> 80
                Voice.QUALITY_HIGH -> 60
                Voice.QUALITY_NORMAL -> 30
                else -> 5
            }
            if (v.latency <= Voice.LATENCY_NORMAL) pts += 15
            val nameLow = v.name.lowercase(Locale.US)
            if ("neural" in nameLow || "wavenet" in nameLow || "studio" in nameLow) pts += 45
            if (wantBritish && vl.country.equals("GB", ignoreCase = true)) pts += 90
            else if (wantIndianEn && vl.country.equals("IN", ignoreCase = true)) pts += 90
            else if (vl.country.equals(targetLocale.country, ignoreCase = true)) pts += 50
            return pts
        }
        return voices.filter { it.locale?.language == targetLocale.language }
            .maxByOrNull { score(it) }
    }

    private fun speakInternal(speech: PendingSpeech) {
        val engine = tts ?: return
        runCatching {
            val baseLocale = when (speech.language) {
                PanguVoiceLanguage.TA -> Locale.forLanguageTag("ta-IN")
                PanguVoiceLanguage.HI -> Locale.forLanguageTag("hi-IN")
                PanguVoiceLanguage.TANGLISH,
                PanguVoiceLanguage.HINGLISH,
                PanguVoiceLanguage.EN -> when (speech.pack) {
                    PanguThemePack.ARMOR_HUD -> Locale.UK
                    else -> Locale.forLanguageTag("en-IN")
                }
            }
            val naturalVoice = selectNaturalVoice(engine, baseLocale, speech.pack)
            if (naturalVoice != null) {
                engine.voice = naturalVoice
            } else {
                val result = engine.setLanguage(baseLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.US)
                }
            }
            // Apply expressive character modulation without robotic extremes
            val (pitchMod, rateMod) = when (speech.pack) {
                PanguThemePack.ARMOR_HUD -> 0.96f to 1.03f
                PanguThemePack.STORMBREAKER -> 0.80f to 0.95f
                PanguThemePack.GAMMA_SMASH -> 0.74f to 0.92f
                PanguThemePack.SHIELD_ISSUE -> 0.92f to 0.99f
                PanguThemePack.VIBRANIUM_NOIR -> 0.90f to 0.96f
                PanguThemePack.MADRAS_COFFEE -> 1.02f to 1.02f
                else -> 1.00f to 1.00f
            }
            val finalPitch = ((speech.style.pitch * 0.65f) + (pitchMod * 0.35f)).coerceIn(0.68f, 1.35f)
            val finalRate = ((speech.style.rate * 0.65f) + (rateMod * 0.35f)).coerceIn(0.80f, 1.25f)
            engine.setPitch(finalPitch)
            engine.setSpeechRate(finalRate)
            engine.speak(speech.text, TextToSpeech.QUEUE_FLUSH, null, "pangu_voice_${System.currentTimeMillis()}")
        }
    }
}
