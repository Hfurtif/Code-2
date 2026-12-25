package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.offline.BrainMode
import com.example.ui.theme.AccentPresets
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "code_preferences")

enum class MicMode(val id: String, val label: String) {
    CONTINUOUS("continuous", "Écoute permanente"),
    PUSH_TO_TALK("push_to_talk", "Appui pour parler");

    companion object {
        fun fromId(id: String): MicMode = entries.firstOrNull { it.id == id } ?: CONTINUOUS
    }
}

enum class AppLanguage(val id: String, val label: String) {
    FR("fr", "Français"),
    EN("en", "English"),
    SYSTEM("system", "Suivre le téléphone");

    companion object {
        fun fromId(id: String): AppLanguage = entries.firstOrNull { it.id == id } ?: FR
    }
}

data class UserPreferences(
    val userName: String = "",
    val themeMode: ThemeMode = ThemeMode.NUIT,
    val accentPresetId: String = "pervenche",
    val accentHue: Float = 235f,
    val accentSaturation: Float = 0.35f,
    val accentLightness: Float = 0.67f,
    val hapticsEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val micMode: MicMode = MicMode.CONTINUOUS,
    val appLanguage: AppLanguage = AppLanguage.FR,
    val activeAssistantId: String = PRIMARY_ASSISTANT_ID,
    val onboardingCompleted: Boolean = false,
    val textModel: String = DEFAULT_TEXT_MODEL,
    val fallbackModel: String = DEFAULT_FALLBACK_MODEL,
    val liveModel: String = DEFAULT_LIVE_MODEL,
    val morningBriefEnabled: Boolean = false,
    val morningBriefHour: Int = 7,
    val morningBriefMinute: Int = 30,
    val weatherCity: String = "Paris",
    val antiEchoMode: Boolean = false,
    val voiceSilenceTimeoutMinutes: Int = DEFAULT_SILENCE_TIMEOUT_MINUTES,
    val allowedAppPackages: Set<String> = emptySet(),
    val brainMode: BrainMode = BrainMode.AUTO,
    val offlineAllowMobileData: Boolean = false
) {
    companion object {
        const val PRIMARY_ASSISTANT_ID = "code_primary"
        const val DEFAULT_TEXT_MODEL = "gemini-3.8-flash"
        const val DEFAULT_FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_LIVE_MODEL = "gemini-3.8-live"
        const val DEFAULT_SILENCE_TIMEOUT_MINUTES = 15
    }
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET_ID = stringPreferencesKey("accent_preset_id")
        val ACCENT_HUE = floatPreferencesKey("accent_hue")
        val ACCENT_SAT = floatPreferencesKey("accent_saturation")
        val ACCENT_LIGHT = floatPreferencesKey("accent_lightness")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects_enabled")
        val MIC_MODE = stringPreferencesKey("mic_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ACTIVE_ASSISTANT_ID = stringPreferencesKey("active_assistant_id")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val TEXT_MODEL = stringPreferencesKey("text_model")
        val FALLBACK_MODEL = stringPreferencesKey("fallback_model")
        val LIVE_MODEL = stringPreferencesKey("live_model")
        val BRIEF_ENABLED = booleanPreferencesKey("morning_brief_enabled")
        val BRIEF_HOUR = intPreferencesKey("morning_brief_hour")
        val BRIEF_MINUTE = intPreferencesKey("morning_brief_minute")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val ANTI_ECHO_MODE = booleanPreferencesKey("anti_echo_mode")
        val VOICE_SILENCE_TIMEOUT_MIN = intPreferencesKey("voice_silence_timeout_min")
        val ALLOWED_APP_PACKAGES = stringSetPreferencesKey("allowed_app_packages")
        val BRAIN_MODE = stringPreferencesKey("brain_mode")
        val OFFLINE_ALLOW_MOBILE_DATA = booleanPreferencesKey("offline_allow_mobile_data")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            userName = p[Keys.USER_NAME] ?: "",
            themeMode = ThemeMode.fromId(p[Keys.THEME_MODE] ?: ThemeMode.NUIT.id),
            accentPresetId = p[Keys.ACCENT_PRESET_ID] ?: "pervenche",
            accentHue = p[Keys.ACCENT_HUE] ?: 235f,
            accentSaturation = p[Keys.ACCENT_SAT] ?: 0.35f,
            accentLightness = p[Keys.ACCENT_LIGHT] ?: 0.67f,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            soundEffectsEnabled = p[Keys.SOUND_EFFECTS] ?: true,
            micMode = MicMode.fromId(p[Keys.MIC_MODE] ?: MicMode.CONTINUOUS.id),
            appLanguage = AppLanguage.fromId(p[Keys.APP_LANGUAGE] ?: AppLanguage.FR.id),
            activeAssistantId = p[Keys.ACTIVE_ASSISTANT_ID] ?: UserPreferences.PRIMARY_ASSISTANT_ID,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            textModel = p[Keys.TEXT_MODEL]?.takeIf { it.isNotBlank() } ?: UserPreferences.DEFAULT_TEXT_MODEL,
            fallbackModel = p[Keys.FALLBACK_MODEL]?.takeIf { it.isNotBlank() } ?: UserPreferences.DEFAULT_FALLBACK_MODEL,
            liveModel = p[Keys.LIVE_MODEL]?.takeIf { it.isNotBlank() } ?: UserPreferences.DEFAULT_LIVE_MODEL,
            morningBriefEnabled = p[Keys.BRIEF_ENABLED] ?: false,
            morningBriefHour = p[Keys.BRIEF_HOUR] ?: 7,
            morningBriefMinute = p[Keys.BRIEF_MINUTE] ?: 30,
            weatherCity = p[Keys.WEATHER_CITY]?.takeIf { it.isNotBlank() } ?: "Paris",
            antiEchoMode = p[Keys.ANTI_ECHO_MODE] ?: false,
            voiceSilenceTimeoutMinutes = p[Keys.VOICE_SILENCE_TIMEOUT_MIN] ?: UserPreferences.DEFAULT_SILENCE_TIMEOUT_MINUTES,
            allowedAppPackages = p[Keys.ALLOWED_APP_PACKAGES] ?: emptySet(),
            brainMode = BrainMode.fromId(p[Keys.BRAIN_MODE] ?: BrainMode.AUTO.id),
            offlineAllowMobileData = p[Keys.OFFLINE_ALLOW_MOBILE_DATA] ?: false
        )
    }

    suspend fun setUserName(name: String) { context.dataStore.edit { it[Keys.USER_NAME] = name.trim() } }
    suspend fun setThemeMode(mode: ThemeMode) { context.dataStore.edit { it[Keys.THEME_MODE] = mode.id } }

    suspend fun setAccentPreset(presetId: String) {
        val preset = AccentPresets.firstOrNull { it.id == presetId } ?: AccentPresets.first()
        context.dataStore.edit {
            it[Keys.ACCENT_PRESET_ID] = preset.id
            it[Keys.ACCENT_HUE] = preset.hue
            it[Keys.ACCENT_SAT] = preset.saturation
            it[Keys.ACCENT_LIGHT] = preset.lightness
        }
    }

    suspend fun setCustomHue(hue: Float) {
        context.dataStore.edit {
            it[Keys.ACCENT_PRESET_ID] = "custom"
            it[Keys.ACCENT_HUE] = hue.coerceIn(0f, 360f)
            if ((it[Keys.ACCENT_SAT] ?: 0.35f) < 0.25f) it[Keys.ACCENT_SAT] = 0.50f
        }
    }

    suspend fun setAccentLightness(lightness: Float) {
        context.dataStore.edit { it[Keys.ACCENT_LIGHT] = lightness.coerceIn(0.25f, 0.90f) }
    }

    suspend fun resetAppearance() { setAccentPreset("pervenche") }
    suspend fun setHapticsEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.HAPTICS] = enabled } }
    suspend fun setSoundEffectsEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SOUND_EFFECTS] = enabled } }
    suspend fun setMicMode(mode: MicMode) { context.dataStore.edit { it[Keys.MIC_MODE] = mode.id } }
    suspend fun setAppLanguage(language: AppLanguage) { context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.id } }
    suspend fun setActiveAssistantId(id: String) { context.dataStore.edit { it[Keys.ACTIVE_ASSISTANT_ID] = id } }
    suspend fun setOnboardingCompleted(completed: Boolean) { context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed } }

    suspend fun setModels(textModel: String, fallbackModel: String, liveModel: String) {
        context.dataStore.edit {
            it[Keys.TEXT_MODEL] = textModel.trim().ifBlank { UserPreferences.DEFAULT_TEXT_MODEL }
            it[Keys.FALLBACK_MODEL] = fallbackModel.trim().ifBlank { UserPreferences.DEFAULT_FALLBACK_MODEL }
            it[Keys.LIVE_MODEL] = liveModel.trim().ifBlank { UserPreferences.DEFAULT_LIVE_MODEL }
        }
    }

    suspend fun setMorningBrief(enabled: Boolean, hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.BRIEF_ENABLED] = enabled
            it[Keys.BRIEF_HOUR] = hour.coerceIn(0, 23)
            it[Keys.BRIEF_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setWeatherCity(city: String) {
        context.dataStore.edit { it[Keys.WEATHER_CITY] = city.trim().ifBlank { "Paris" } }
    }

    suspend fun setAntiEchoMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANTI_ECHO_MODE] = enabled }
    }

    suspend fun setVoiceSilenceTimeoutMinutes(minutes: Int) {
        val sanitized = if (minutes in listOf(0, 5, 15, 30)) minutes else UserPreferences.DEFAULT_SILENCE_TIMEOUT_MINUTES
        context.dataStore.edit { it[Keys.VOICE_SILENCE_TIMEOUT_MIN] = sanitized }
    }

    suspend fun setAllowedAppPackages(packages: Set<String>) {
        context.dataStore.edit { it[Keys.ALLOWED_APP_PACKAGES] = packages.filter { p -> p.isNotBlank() }.toSet() }
    }

    suspend fun setAppAllowed(packageName: String, allowed: Boolean) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.ALLOWED_APP_PACKAGES] ?: emptySet()).toMutableSet()
            if (allowed) current.add(clean) else current.remove(clean)
            prefs[Keys.ALLOWED_APP_PACKAGES] = current
        }
    }

    suspend fun setBrainMode(mode: BrainMode) {
        context.dataStore.edit { it[Keys.BRAIN_MODE] = mode.id }
    }

    suspend fun setOfflineAllowMobileData(allow: Boolean) {
        context.dataStore.edit { it[Keys.OFFLINE_ALLOW_MOBILE_DATA] = allow }
    }
}
