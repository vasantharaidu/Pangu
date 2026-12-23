package com.example.util

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import com.example.ui.theme.PanguThemePack
import java.util.Locale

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
    FRIENDLY("FRIENDLY", "Warm Buddy", "Polite & helpful", 1.03f, 1.04f),
    HEROIC("HEROIC", "Commander", "Bold & deep", 0.86f, 0.98f),
    ENERGETIC("ENERGETIC", "Hype Spark", "Upbeat & fast", 1.18f, 1.14f),
    CALM("CALM", "Zen Calm", "Soft & relaxed", 0.95f, 0.92f);

    companion object {
        fun fromCode(code: String?): PanguVoiceStyle =
            entries.firstOrNull { it.code == code } ?: FRIENDLY
    }
}

/**
 * Offline Android Text-to-Speech helper for short Theme Pack voice acknowledgements
 * such as "Expense added — thank you!" with selectable languages and personas.
 * Respects ringer mode and requires zero permissions.
 */
object PanguVoiceEngine {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    @Volatile
    private var pendingUtterance: Triple<String, PanguVoiceLanguage, PanguVoiceStyle>? = null

    fun phraseFor(
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage,
        style: PanguVoiceStyle = PanguVoiceStyle.FRIENDLY
    ): String {
        if (language == PanguVoiceLanguage.TA) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "கணக்கு பதிவாகிவிட்டது. அருமை அணி!"
                    PanguVoiceStyle.ENERGETIC -> "அசத்தல்! செலவு சேர்க்கப்பட்டது!"
                    PanguVoiceStyle.CALM -> "அமைதியாக சேமிக்கப்பட்டது. நன்றி."
                    PanguVoiceStyle.FRIENDLY -> "செலவு சேர்க்கப்பட்டது. நன்றி!"
                }
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "கணக்கு முடிந்தது. நன்றி!"
                PanguSoundEvent.PACK_APPLIED -> "புதிய தீம் தயார்!"
                PanguSoundEvent.TOGGLE_ON -> "ஆன் செய்யப்பட்டது"
                PanguSoundEvent.TOGGLE_OFF -> "ஆஃப் செய்யப்பட்டது"
            }
        }
        if (language == PanguVoiceLanguage.HI) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "खर्च दर्ज हो गया। शाबाश टीम!"
                    PanguVoiceStyle.ENERGETIC -> "वाह! खर्च जुड़ गया, धन्यवाद!"
                    PanguVoiceStyle.CALM -> "आसानी से सेव हो गया। धन्यवाद।"
                    PanguVoiceStyle.FRIENDLY -> "खर्च जुड़ गया। धन्यवाद!"
                }
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "हिसाब पूरा हुआ। धन्यवाद!"
                PanguSoundEvent.PACK_APPLIED -> "नई थीम तैयार है!"
                PanguSoundEvent.TOGGLE_ON -> "चालू किया गया"
                PanguSoundEvent.TOGGLE_OFF -> "बंद किया गया"
            }
        }
        if (language == PanguVoiceLanguage.HINGLISH) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "Mission expense logged. Shabaash team!"
                    PanguVoiceStyle.ENERGETIC -> "Bawaal! Expense add ho gaya, shukriya!"
                    PanguVoiceStyle.CALM -> "Aaram se save ho gaya. Shukriya."
                    PanguVoiceStyle.FRIENDLY -> when (pack) {
                        PanguThemePack.GAMMA_SMASH -> "Boom! Expense add ho gaya, thanks!"
                        PanguThemePack.NEON_ARCADE -> "Level up! Expense save ho gaya!"
                        else -> "Expense add ho gaya. Shukriya!"
                    }
                }
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Hisaab clear! Shukriya!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} ready hai!"
                PanguSoundEvent.TOGGLE_ON -> "On ho gaya"
                PanguSoundEvent.TOGGLE_OFF -> "Off ho gaya"
            }
        }
        if (language == PanguVoiceLanguage.TANGLISH) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                    PanguVoiceStyle.HEROIC -> "Mission expense save aachu. Mass team!"
                    PanguVoiceStyle.ENERGETIC -> "Vera level! Expense add aachu, nandri!"
                    PanguVoiceStyle.CALM -> "Amaithiya save aachu. Nandri."
                    PanguVoiceStyle.FRIENDLY -> when (pack) {
                        PanguThemePack.GAMMA_SMASH -> "Boom! Expense add aachu, nandri!"
                        PanguThemePack.STORMBREAKER -> "Flash la save aachu, nandri!"
                        PanguThemePack.MADRAS_COFFEE -> "Super filter coffee vibe! Saved, nandri!"
                        PanguThemePack.NEON_ARCADE -> "High score! Expense save aachu!"
                        else -> "Expense add aachu. Nandri!"
                    }
                }
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Settle aachu. Nandri!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} ready! Super!"
                PanguSoundEvent.TOGGLE_ON -> "On aachu"
                PanguSoundEvent.TOGGLE_OFF -> "Off aachu"
            }
        }
        return when (event) {
            PanguSoundEvent.EXPENSE_ADDED -> when (style) {
                PanguVoiceStyle.HEROIC -> "Mission expense logged. Good work, team."
                PanguVoiceStyle.ENERGETIC -> when (pack) {
                    PanguThemePack.GAMMA_SMASH -> "Boom! Smashed into the ledger!"
                    PanguThemePack.NEON_ARCADE -> "Level up! Expense added, thank you!"
                    else -> "Awesome! Expense added in style!"
                }
                PanguVoiceStyle.CALM -> "Recorded smoothly. Thank you."
                PanguVoiceStyle.FRIENDLY -> when (pack) {
                    PanguThemePack.ARMOR_HUD -> "Expense logged. Thank you."
                    PanguThemePack.SHIELD_ISSUE -> "Recorded, team. Thank you."
                    PanguThemePack.STORMBREAKER -> "Saved in a flash. Thank you."
                    PanguThemePack.GAMMA_SMASH -> "Boom! Expense added, thank you!"
                    PanguThemePack.VIBRANIUM_NOIR -> "Secured in the ledger. Thank you."
                    PanguThemePack.QUANTUM_PULSE -> "Synced across the grid. Thank you."
                    PanguThemePack.NEON_ARCADE -> "Coin collected! Expense saved."
                    PanguThemePack.TEMPLE_SILK -> "Blest and balanced. Thank you."
                    PanguThemePack.MADRAS_COFFEE -> "Freshly brewed into your ledger. Thank you!"
                    PanguThemePack.EMERALD_ZEN -> "Calmly balanced. Thank you."
                    else -> "Expense added. Thank you!"
                }
            }
            PanguSoundEvent.SETTLEMENT_CONFIRMED -> when (style) {
                PanguVoiceStyle.HEROIC -> "Target cleared. Settlement confirmed."
                PanguVoiceStyle.ENERGETIC -> "All squared up! Awesome job!"
                PanguVoiceStyle.CALM -> "All settled peacefully. Thank you."
                PanguVoiceStyle.FRIENDLY -> when (pack) {
                    PanguThemePack.STORMBREAKER -> "Settled in a flash. Thank you."
                    PanguThemePack.GAMMA_SMASH -> "All clear! Settled, thank you!"
                    else -> "Payment confirmed. Thank you!"
                }
            }
            PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} pack activated!"
            PanguSoundEvent.TOGGLE_ON -> "Turned on"
            PanguSoundEvent.TOGGLE_OFF -> "Turned off"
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
        val appContext = context.applicationContext
        if (tts == null) {
            pendingUtterance = Triple(text, language, style)
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    ready = (status == TextToSpeech.SUCCESS)
                    val pending = pendingUtterance
                    pendingUtterance = null
                    if (ready && pending != null) {
                        speakInternal(pending.first, pending.second, pending.third)
                    }
                }
            }
            return
        }
        if (!ready) {
            pendingUtterance = Triple(text, language, style)
            return
        }
        speakInternal(text, language, style)
    }

    fun speak(
        context: Context,
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage,
        style: PanguVoiceStyle = PanguVoiceStyle.FRIENDLY,
        respectRingerMode: Boolean = true
    ) {
        if (respectRingerMode) {
            val audioManager = context.getSystemService(AudioManager::class.java)
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
        }
        val text = phraseFor(pack, event, language, style)
        val appContext = context.applicationContext
        if (tts == null) {
            pendingUtterance = Triple(text, language, style)
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    ready = (status == TextToSpeech.SUCCESS)
                    val pending = pendingUtterance
                    pendingUtterance = null
                    if (ready && pending != null) {
                        speakInternal(pending.first, pending.second, pending.third)
                    }
                }
            }
            return
        }
        if (!ready) {
            pendingUtterance = Triple(text, language, style)
            return
        }
        speakInternal(text, language, style)
    }

    private fun speakInternal(text: String, language: PanguVoiceLanguage, style: PanguVoiceStyle) {
        val engine = tts ?: return
        runCatching {
            val locale = when (language) {
                PanguVoiceLanguage.TA -> Locale.forLanguageTag("ta-IN")
                PanguVoiceLanguage.HI -> Locale.forLanguageTag("hi-IN")
                PanguVoiceLanguage.TANGLISH,
                PanguVoiceLanguage.HINGLISH,
                PanguVoiceLanguage.EN -> Locale.forLanguageTag("en-IN")
            }
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.setPitch(style.pitch)
            engine.setSpeechRate(style.rate)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pangu_voice_${System.currentTimeMillis()}")
        }
    }
}
