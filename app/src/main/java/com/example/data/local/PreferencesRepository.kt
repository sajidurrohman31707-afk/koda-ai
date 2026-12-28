package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.security.AdminSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vault_assist_prefs"
)

data class UserPrefs(
    val speakReplies: Boolean = true,
    val darkTheme: Boolean = true,
    val replyLanguage: String = "AUTO", // AUTO, EN, HI
    val seededDefaults: Boolean = false,
    val wakePhrase: String = AdminSessionManager.DEFAULT_WAKE_PHRASE,
    val adminTimeoutMinutes: Int = 5,
    val microphoneDisabled: Boolean = false,
    val agentPermissionsRevoked: Boolean = false,
    val emergencyStopEngaged: Boolean = false,
    val voiceEnrolled: Boolean = false,
    val voiceEnrolledAt: Long = 0L,
    val voiceSampleCount: Int = 0,
    val selectedVoiceId: String = "Aoede",
    val selectedEmotionStyle: String = "WARM_CONVERSATIONAL",
    val selectedPace: String = "NATURAL",
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val REPLY_LANGUAGE = stringPreferencesKey("reply_language")
        val SEEDED_DEFAULTS = booleanPreferencesKey("seeded_defaults")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val ADMIN_TIMEOUT_MINUTES = intPreferencesKey("admin_timeout_minutes")
        val MICROPHONE_DISABLED = booleanPreferencesKey("microphone_disabled")
        val AGENT_PERMISSIONS_REVOKED = booleanPreferencesKey("agent_permissions_revoked")
        val EMERGENCY_STOP_ENGAGED = booleanPreferencesKey("emergency_stop_engaged")
        val VOICE_ENROLLED = booleanPreferencesKey("voice_enrolled")
        val VOICE_ENROLLED_AT = longPreferencesKey("voice_enrolled_at")
        val VOICE_SAMPLE_COUNT = intPreferencesKey("voice_sample_count")
        val SELECTED_VOICE_ID = stringPreferencesKey("selected_voice_id")
        val SELECTED_EMOTION_STYLE = stringPreferencesKey("selected_emotion_style")
        val SELECTED_PACE = stringPreferencesKey("selected_pace")
    }

    val preferences: Flow<UserPrefs> = context.vaultDataStore.data.map { prefs ->
        UserPrefs(
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            replyLanguage = prefs[Keys.REPLY_LANGUAGE] ?: "AUTO",
            seededDefaults = prefs[Keys.SEEDED_DEFAULTS] ?: false,
            wakePhrase = prefs[Keys.WAKE_PHRASE] ?: AdminSessionManager.DEFAULT_WAKE_PHRASE,
            adminTimeoutMinutes = prefs[Keys.ADMIN_TIMEOUT_MINUTES] ?: 5,
            microphoneDisabled = prefs[Keys.MICROPHONE_DISABLED] ?: false,
            agentPermissionsRevoked = prefs[Keys.AGENT_PERMISSIONS_REVOKED] ?: false,
            emergencyStopEngaged = prefs[Keys.EMERGENCY_STOP_ENGAGED] ?: false,
            voiceEnrolled = prefs[Keys.VOICE_ENROLLED] ?: false,
            voiceEnrolledAt = prefs[Keys.VOICE_ENROLLED_AT] ?: 0L,
            voiceSampleCount = prefs[Keys.VOICE_SAMPLE_COUNT] ?: 0,
            selectedVoiceId = prefs[Keys.SELECTED_VOICE_ID] ?: "Aoede",
            selectedEmotionStyle = prefs[Keys.SELECTED_EMOTION_STYLE] ?: "WARM_CONVERSATIONAL",
            selectedPace = prefs[Keys.SELECTED_PACE] ?: "NATURAL",
        )
    }

    suspend fun setSpeakReplies(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.SPEAK_REPLIES] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setReplyLanguage(lang: String) {
        context.vaultDataStore.edit { it[Keys.REPLY_LANGUAGE] = lang }
    }

    suspend fun markSeeded() {
        context.vaultDataStore.edit { it[Keys.SEEDED_DEFAULTS] = true }
    }

    suspend fun setWakePhrase(phrase: String) {
        val cleaned = phrase.trim().ifEmpty { AdminSessionManager.DEFAULT_WAKE_PHRASE }
        context.vaultDataStore.edit { it[Keys.WAKE_PHRASE] = cleaned }
    }

    suspend fun setAdminTimeoutMinutes(minutes: Int) {
        context.vaultDataStore.edit { it[Keys.ADMIN_TIMEOUT_MINUTES] = minutes.coerceIn(1, 60) }
    }

    suspend fun setMicrophoneDisabled(disabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.MICROPHONE_DISABLED] = disabled }
    }

    suspend fun setAgentPermissionsRevoked(revoked: Boolean) {
        context.vaultDataStore.edit { it[Keys.AGENT_PERMISSIONS_REVOKED] = revoked }
    }

    suspend fun setEmergencyStopEngaged(engaged: Boolean) {
        context.vaultDataStore.edit { it[Keys.EMERGENCY_STOP_ENGAGED] = engaged }
    }

    suspend fun setVoiceEnrollmentMeta(enrolled: Boolean, enrolledAt: Long, sampleCount: Int) {
        context.vaultDataStore.edit {
            it[Keys.VOICE_ENROLLED] = enrolled
            it[Keys.VOICE_ENROLLED_AT] = enrolledAt
            it[Keys.VOICE_SAMPLE_COUNT] = sampleCount
        }
    }

    suspend fun setSelectedVoiceId(voiceId: String) {
        context.vaultDataStore.edit { it[Keys.SELECTED_VOICE_ID] = voiceId }
    }

    suspend fun setSelectedEmotionStyle(styleId: String) {
        context.vaultDataStore.edit { it[Keys.SELECTED_EMOTION_STYLE] = styleId }
    }

    suspend fun setSelectedPace(paceId: String) {
        context.vaultDataStore.edit { it[Keys.SELECTED_PACE] = paceId }
    }
}
