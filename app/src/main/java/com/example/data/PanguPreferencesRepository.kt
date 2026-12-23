package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.PanguColorTheme
import com.example.ui.theme.PanguLayoutPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.panguDataStore: DataStore<Preferences> by preferencesDataStore(name = "pangu_prefs")

data class PanguUserPreferences(
    val theme: PanguColorTheme = PanguColorTheme.LIQUID_GLASS,
    val layoutPreset: PanguLayoutPreset = PanguLayoutPreset.PILL_MODERN,
    val remindersEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8,
    val packSoundsEnabled: Boolean = true,
    val packVoiceEnabled: Boolean = true,
    val packEffectsEnabled: Boolean = true,
    val packVoiceLanguage: String = "EN",
    val packVoiceStyle: String = "FRIENDLY"
) {
    fun isWithinQuietHours(hourOfDay24: Int): Boolean {
        if (!quietHoursEnabled) return false
        return if (quietStartHour <= quietEndHour) {
            hourOfDay24 in quietStartHour until quietEndHour
        } else {
            hourOfDay24 >= quietStartHour || hourOfDay24 < quietEndHour
        }
    }
}

class PanguPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.panguDataStore

    val preferencesFlow: Flow<PanguUserPreferences> = dataStore.data.map { prefs ->
        PanguUserPreferences(
            theme = PanguColorTheme.fromNameOrDefault(prefs[KEY_THEME]),
            layoutPreset = PanguLayoutPreset.fromNameOrDefault(prefs[KEY_LAYOUT]),
            remindersEnabled = prefs[KEY_REMINDERS_ENABLED] ?: true,
            quietHoursEnabled = prefs[KEY_QUIET_HOURS_ENABLED] ?: true,
            quietStartHour = prefs[KEY_QUIET_START] ?: 22,
            quietEndHour = prefs[KEY_QUIET_END] ?: 8,
            packSoundsEnabled = prefs[KEY_PACK_SOUNDS] ?: true,
            packVoiceEnabled = prefs[KEY_PACK_VOICE] ?: true,
            packEffectsEnabled = prefs[KEY_PACK_EFFECTS] ?: true,
            packVoiceLanguage = prefs[KEY_PACK_VOICE_LANG] ?: "EN",
            packVoiceStyle = prefs[KEY_PACK_VOICE_STYLE] ?: "FRIENDLY"
        )
    }

    suspend fun currentPreferences(): PanguUserPreferences = preferencesFlow.first()

    suspend fun setTheme(theme: PanguColorTheme) {
        dataStore.edit { it[KEY_THEME] = theme.name }
    }

    suspend fun setLayoutPreset(layoutPreset: PanguLayoutPreset) {
        dataStore.edit { it[KEY_LAYOUT] = layoutPreset.name }
    }

    suspend fun setPackSoundsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_PACK_SOUNDS] = enabled }
    }

    suspend fun setPackVoiceEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_PACK_VOICE] = enabled }
    }

    suspend fun setPackEffectsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_PACK_EFFECTS] = enabled }
    }

    suspend fun setPackVoiceLanguage(code: String) {
        dataStore.edit { it[KEY_PACK_VOICE_LANG] = code }
    }

    suspend fun setPackVoiceStyle(code: String) {
        dataStore.edit { it[KEY_PACK_VOICE_STYLE] = code }
    }

    suspend fun setReminderSettings(
        remindersEnabled: Boolean,
        quietHoursEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int
    ) {
        dataStore.edit {
            it[KEY_REMINDERS_ENABLED] = remindersEnabled
            it[KEY_QUIET_HOURS_ENABLED] = quietHoursEnabled
            it[KEY_QUIET_START] = quietStartHour.coerceIn(0, 23)
            it[KEY_QUIET_END] = quietEndHour.coerceIn(0, 23)
        }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("pangu_theme")
        val KEY_LAYOUT = stringPreferencesKey("pangu_layout")
        val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val KEY_QUIET_START = intPreferencesKey("quiet_start_hour")
        val KEY_QUIET_END = intPreferencesKey("quiet_end_hour")
        val KEY_PACK_SOUNDS = booleanPreferencesKey("pack_sounds_enabled")
        val KEY_PACK_VOICE = booleanPreferencesKey("pack_voice_enabled")
        val KEY_PACK_EFFECTS = booleanPreferencesKey("pack_effects_enabled")
        val KEY_PACK_VOICE_LANG = stringPreferencesKey("pack_voice_lang")
        val KEY_PACK_VOICE_STYLE = stringPreferencesKey("pack_voice_style")
    }
}
