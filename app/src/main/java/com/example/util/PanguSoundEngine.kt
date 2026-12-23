package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class PanguSoundProfile(val label: String) {
    HUD_TECH("Arc Pulse"),
    TACTICAL_GRID("Command Ping"),
    COMIC_POP("Comic Hit"),
    ARCADE_8BIT("Retro 8-Bit"),
    TEMPLE_BELL("Temple Bell"),
    CRYSTAL_GLASS("Glass Chime"),
    CLASSIC_COIN("Coin Spark");

    companion object {
        fun forSelection(theme: PanguColorTheme, layout: PanguLayoutPreset): PanguSoundProfile = when {
            theme == PanguColorTheme.NEON_CYBER && layout == PanguLayoutPreset.TERMINAL_MONO -> ARCADE_8BIT
            theme == PanguColorTheme.NEON_CYBER -> ARCADE_8BIT
            theme == PanguColorTheme.KANCHI_SILK ||
                theme == PanguColorTheme.CHOLA_BRONZE ||
                theme == PanguColorTheme.OBSIDIAN_GOLD -> TEMPLE_BELL
            layout == PanguLayoutPreset.COMIC_PANEL ||
                theme == PanguColorTheme.GAMMA_TITAN ||
                theme == PanguColorTheme.QUANTUM_NEXUS -> COMIC_POP
            layout == PanguLayoutPreset.STARK_HUD ||
                theme == PanguColorTheme.ARMORED_CRIMSON ||
                theme == PanguColorTheme.THUNDER_STORM -> HUD_TECH
            layout == PanguLayoutPreset.COMMAND_GRID ||
                theme == PanguColorTheme.SHIELD_COBALT ||
                theme == PanguColorTheme.VIBRANIUM_ROYAL -> TACTICAL_GRID
            theme.isGlassTheme || layout.isGlassStyle -> CRYSTAL_GLASS
            else -> CLASSIC_COIN
        }
    }
}

enum class PanguSoundEvent {
    EXPENSE_ADDED,
    EXPENSE_UPDATED,
    EXPENSE_DELETED,
    SETTLEMENT_CONFIRMED,
    MONTH_REVERTED,
    GROUP_RESET,
    PACK_APPLIED,
    TOGGLE_ON,
    TOGGLE_OFF
}

/**
 * Lightweight offline PCM chime synthesizer for Theme Pack & Festival sound effects.
 * Respects device ringer mode and requires zero audio asset files or permissions.
 */
object PanguSoundEngine {
    private const val SAMPLE_RATE = 24000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class ToneNote(
        val startMs: Int,
        val durationMs: Int,
        val freqStartHz: Double,
        val freqEndHz: Double = freqStartHz,
        val volume: Double = 0.28,
        val decay: Double = 6.5,
        val harmonic: Double = 0.22
    )

    fun play(
        context: Context,
        profile: PanguSoundProfile,
        event: PanguSoundEvent,
        isChristmasSeason: Boolean = false
    ) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }
        val baseNotes = buildNotes(profile, event)
        val notes = if (isChristmasSeason && event != PanguSoundEvent.TOGGLE_ON && event != PanguSoundEvent.TOGGLE_OFF) {
            // Layer crisp twinkling sleigh-bell high notes without extra assets
            baseNotes + listOf(
                ToneNote(10, 90, 2093.0, 2093.0, 0.11, 8.0, 0.35),
                ToneNote(115, 110, 2637.0, 2637.0, 0.10, 7.5, 0.35)
            )
        } else {
            baseNotes
        }
        scope.launch {
            runCatching { playPcm(notes) }
        }
    }

    fun playToggle(context: Context, enabled: Boolean) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }
        val notes = toggleNotes(enabled)
        scope.launch {
            runCatching { playPcm(notes) }
        }
    }

    private fun toggleNotes(enabled: Boolean): List<ToneNote> = if (enabled) {
        listOf(
            ToneNote(0, 80, 620.0, 740.0, 0.20, 6.0, 0.16),
            ToneNote(65, 130, 880.0, 1046.0, 0.22, 5.2, 0.14)
        )
    } else {
        listOf(
            ToneNote(0, 85, 740.0, 620.0, 0.18, 6.0, 0.14),
            ToneNote(70, 130, 523.0, 415.0, 0.18, 5.8, 0.12)
        )
    }

    private fun buildNotes(profile: PanguSoundProfile, event: PanguSoundEvent): List<ToneNote> {
        if (event == PanguSoundEvent.TOGGLE_ON) return toggleNotes(true)
        if (event == PanguSoundEvent.TOGGLE_OFF) return toggleNotes(false)
        if (event == PanguSoundEvent.EXPENSE_UPDATED) {
            return listOf(
                ToneNote(0, 95, 587.0, 784.0, 0.22, 5.8, 0.24),
                ToneNote(75, 175, 880.0, 1175.0, 0.23, 4.8, 0.20)
            )
        }
        if (event == PanguSoundEvent.EXPENSE_DELETED) {
            return listOf(
                ToneNote(0, 110, 784.0, 587.0, 0.22, 5.6, 0.20),
                ToneNote(85, 190, 523.0, 392.0, 0.22, 5.0, 0.16)
            )
        }
        if (event == PanguSoundEvent.MONTH_REVERTED) {
            return listOf(
                ToneNote(0, 100, 988.0, 784.0, 0.21, 5.5, 0.22),
                ToneNote(85, 100, 784.0, 659.0, 0.21, 5.5, 0.22),
                ToneNote(170, 220, 659.0, 880.0, 0.24, 4.2, 0.20)
            )
        }
        if (event == PanguSoundEvent.GROUP_RESET) {
            return listOf(
                ToneNote(0, 90, 523.0, 523.0, 0.22, 5.2, 0.22),
                ToneNote(75, 90, 659.0, 659.0, 0.22, 5.2, 0.22),
                ToneNote(150, 90, 784.0, 784.0, 0.22, 5.2, 0.20),
                ToneNote(225, 280, 1046.0, 1046.0, 0.26, 3.8, 0.18)
            )
        }
        return when (profile) {
            PanguSoundProfile.HUD_TECH -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 120, 520.0, 980.0, 0.24, 5.2, 0.30),
                    ToneNote(95, 190, 988.0, 1318.0, 0.22, 4.8, 0.18)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 110, 587.0, 880.0, 0.24, 5.0, 0.25),
                    ToneNote(80, 130, 880.0, 1175.0, 0.24, 5.0, 0.25),
                    ToneNote(170, 260, 1318.0, 1568.0, 0.26, 4.0, 0.20)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 180, 320.0, 880.0, 0.24, 4.2, 0.32),
                    ToneNote(120, 220, 1046.0, 1046.0, 0.20, 4.5, 0.15)
                )
                else -> emptyList()
            }
            PanguSoundProfile.TACTICAL_GRID -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 110, 440.0, 440.0, 0.24, 6.0, 0.35),
                    ToneNote(85, 200, 659.0, 659.0, 0.26, 4.5, 0.30)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 120, 440.0, 440.0, 0.24, 5.5, 0.35),
                    ToneNote(90, 120, 554.0, 554.0, 0.24, 5.5, 0.35),
                    ToneNote(180, 280, 659.0, 659.0, 0.28, 3.8, 0.30)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 150, 392.0, 392.0, 0.24, 5.0, 0.32),
                    ToneNote(95, 230, 587.0, 587.0, 0.26, 4.2, 0.28)
                )
                else -> emptyList()
            }
            PanguSoundProfile.COMIC_POP -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 120, 190.0, 78.0, 0.36, 7.5, 0.25),
                    ToneNote(40, 170, 523.0, 784.0, 0.24, 5.2, 0.28)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 130, 210.0, 82.0, 0.38, 7.0, 0.22),
                    ToneNote(65, 130, 659.0, 659.0, 0.24, 5.5, 0.25),
                    ToneNote(150, 240, 1046.0, 1046.0, 0.26, 4.2, 0.20)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 150, 170.0, 68.0, 0.38, 6.8, 0.25),
                    ToneNote(55, 200, 440.0, 880.0, 0.22, 4.8, 0.28)
                )
                else -> emptyList()
            }
            PanguSoundProfile.ARCADE_8BIT -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 75, 587.0, 587.0, 0.22, 5.5, 0.48),
                    ToneNote(65, 75, 880.0, 880.0, 0.22, 5.5, 0.48),
                    ToneNote(130, 150, 1175.0, 1175.0, 0.24, 4.8, 0.45)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 70, 523.0, 523.0, 0.22, 5.5, 0.48),
                    ToneNote(60, 70, 659.0, 659.0, 0.22, 5.5, 0.48),
                    ToneNote(120, 70, 784.0, 784.0, 0.22, 5.5, 0.48),
                    ToneNote(180, 220, 1046.0, 1046.0, 0.25, 4.0, 0.45)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 65, 440.0, 880.0, 0.22, 5.0, 0.48),
                    ToneNote(70, 65, 659.0, 1318.0, 0.22, 5.0, 0.45),
                    ToneNote(140, 180, 1568.0, 1568.0, 0.22, 4.2, 0.42)
                )
                else -> emptyList()
            }
            PanguSoundProfile.TEMPLE_BELL -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 320, 659.0, 659.0, 0.20, 3.0, 0.35),
                    ToneNote(110, 360, 988.0, 988.0, 0.16, 2.8, 0.28)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 300, 523.0, 523.0, 0.20, 3.0, 0.35),
                    ToneNote(120, 320, 659.0, 659.0, 0.20, 2.8, 0.32),
                    ToneNote(240, 420, 1046.0, 1046.0, 0.18, 2.4, 0.30)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 380, 440.0, 440.0, 0.20, 2.6, 0.38),
                    ToneNote(120, 420, 659.0, 659.0, 0.18, 2.4, 0.32)
                )
                else -> emptyList()
            }
            PanguSoundProfile.CRYSTAL_GLASS -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 160, 784.0, 784.0, 0.18, 5.5, 0.10),
                    ToneNote(90, 240, 1175.0, 1175.0, 0.16, 4.5, 0.10)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 150, 784.0, 784.0, 0.18, 5.2, 0.08),
                    ToneNote(80, 180, 1046.0, 1046.0, 0.18, 4.8, 0.08),
                    ToneNote(160, 300, 1568.0, 1568.0, 0.18, 3.8, 0.06)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 220, 659.0, 659.0, 0.16, 4.8, 0.10),
                    ToneNote(95, 260, 988.0, 988.0, 0.16, 4.2, 0.08)
                )
                else -> emptyList()
            }
            PanguSoundProfile.CLASSIC_COIN -> when (event) {
                PanguSoundEvent.EXPENSE_ADDED -> listOf(
                    ToneNote(0, 95, 988.0, 988.0, 0.22, 6.5, 0.22),
                    ToneNote(75, 240, 1318.0, 1318.0, 0.24, 4.5, 0.20)
                )
                PanguSoundEvent.SETTLEMENT_CONFIRMED -> listOf(
                    ToneNote(0, 100, 988.0, 988.0, 0.22, 6.0, 0.22),
                    ToneNote(80, 100, 1318.0, 1318.0, 0.22, 6.0, 0.20),
                    ToneNote(160, 280, 1568.0, 1568.0, 0.24, 4.0, 0.18)
                )
                PanguSoundEvent.PACK_APPLIED -> listOf(
                    ToneNote(0, 110, 880.0, 880.0, 0.20, 6.0, 0.20),
                    ToneNote(85, 240, 1318.0, 1318.0, 0.22, 4.5, 0.18)
                )
                else -> emptyList()
            }
        }
    }

    private fun playPcm(notes: List<ToneNote>) {
        val totalMs = notes.maxOfOrNull { it.startMs + it.durationMs } ?: return
        val totalSamples = (SAMPLE_RATE * totalMs) / 1000
        if (totalSamples <= 0) return

        val mix = DoubleArray(totalSamples)
        for (note in notes) {
            val startIdx = (SAMPLE_RATE * note.startMs) / 1000
            val len = (SAMPLE_RATE * note.durationMs) / 1000
            var phase = 0.0
            for (i in 0 until len) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                val t = i.toDouble() / len.coerceAtLeast(1)
                val freq = note.freqStartHz + (note.freqEndHz - note.freqStartHz) * t
                phase += (2.0 * PI * freq) / SAMPLE_RATE
                val attack = (i / (SAMPLE_RATE * 0.006)).coerceAtMost(1.0)
                val env = attack * exp(-note.decay * t)
                val sample = (sin(phase) + note.harmonic * sin(phase * 2.0)) * env * note.volume
                mix[outIdx] += sample
            }
        }

        val pcm = ShortArray(totalSamples) { i ->
            (mix[i].coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
        }

        val bufferBytes = pcm.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((totalMs + 60).toLong())
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
