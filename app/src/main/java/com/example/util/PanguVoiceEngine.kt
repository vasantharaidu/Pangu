package com.example.util

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import com.example.ui.theme.PanguThemePack
import java.util.Locale

enum class PanguVoiceLanguage(val code: String, val label: String) {
    EN("EN", "English"),
    TANGLISH("TANGLISH", "Tanglish"),
    TA("TA", "தமிழ்");

    companion object {
        fun fromCode(code: String?): PanguVoiceLanguage =
            entries.firstOrNull { it.code == code } ?: EN
    }
}

/**
 * Offline Android Text-to-Speech helper for short Theme Pack voice acknowledgements
 * such as "Expense added — thank you!". Respects ringer mode and requires zero permissions.
 */
object PanguVoiceEngine {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    @Volatile
    private var pendingUtterance: Pair<String, PanguVoiceLanguage>? = null

    fun phraseFor(
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage
    ): String {
        if (language == PanguVoiceLanguage.TA) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> "செலவு சேர்க்கப்பட்டது. நன்றி!"
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "கணக்கு முடிந்தது. நன்றி!"
                PanguSoundEvent.PACK_APPLIED -> "புதிய தீம் தயார்!"
            }
        }
        if (language == PanguVoiceLanguage.TANGLISH) {
            return when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                    PanguThemePack.GAMMA_SMASH -> "Boom! Expense add aachu, nandri!"
                    PanguThemePack.STORMBREAKER -> "Flash la save aachu, nandri!"
                    else -> "Expense add aachu. Nandri!"
                }
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> "Settle aachu. Nandri!"
                PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} ready! Super!"
            }
        }
        return when (event) {
            PanguSoundEvent.EXPENSE_ADDED -> when (pack) {
                PanguThemePack.ARMOR_HUD -> "Expense logged. Thank you."
                PanguThemePack.SHIELD_ISSUE -> "Recorded, team. Thank you."
                PanguThemePack.STORMBREAKER -> "Saved in a flash. Thank you."
                PanguThemePack.GAMMA_SMASH -> "Boom! Expense added, thank you!"
                PanguThemePack.VIBRANIUM_NOIR -> "Secured in the ledger. Thank you."
                PanguThemePack.QUANTUM_PULSE -> "Synced across the grid. Thank you."
                else -> "Expense added. Thank you!"
            }
            PanguSoundEvent.SETTLEMENT_CONFIRMED -> when (pack) {
                PanguThemePack.STORMBREAKER -> "Settled in a flash. Thank you."
                PanguThemePack.GAMMA_SMASH -> "All clear! Settled, thank you!"
                else -> "Payment confirmed. Thank you!"
            }
            PanguSoundEvent.PACK_APPLIED -> "${pack?.displayName ?: "Theme"} pack activated!"
        }
    }

    fun speak(
        context: Context,
        pack: PanguThemePack?,
        event: PanguSoundEvent,
        language: PanguVoiceLanguage,
        respectRingerMode: Boolean = true
    ) {
        if (respectRingerMode) {
            val audioManager = context.getSystemService(AudioManager::class.java)
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
        }
        val text = phraseFor(pack, event, language)
        val appContext = context.applicationContext
        if (tts == null) {
            pendingUtterance = text to language
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    ready = (status == TextToSpeech.SUCCESS)
                    val pending = pendingUtterance
                    pendingUtterance = null
                    if (ready && pending != null) {
                        speakInternal(pending.first, pending.second)
                    }
                }
            }
            return
        }
        if (!ready) {
            pendingUtterance = text to language
            return
        }
        speakInternal(text, language)
    }

    private fun speakInternal(text: String, language: PanguVoiceLanguage) {
        val engine = tts ?: return
        runCatching {
            val locale = when (language) {
                PanguVoiceLanguage.TA -> Locale.forLanguageTag("ta-IN")
                PanguVoiceLanguage.TANGLISH -> Locale.forLanguageTag("en-IN")
                PanguVoiceLanguage.EN -> Locale.forLanguageTag("en-IN")
            }
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.setSpeechRate(1.06f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pangu_voice_${System.currentTimeMillis()}")
        }
    }
}
