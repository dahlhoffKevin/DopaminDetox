package com.dopamindetox.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.model.Difficulty
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Reaktive Schnittstelle zur Preferences-DataStore-Datei `settings`.
 *
 * Liefert das immutable [AppSettings]-Datenobjekt als Flow, schreibt
 * granular per Setter (DataStore kümmert sich um atomare Updates).
 *
 * Wird vom [SettingsRepository] gewrappt — Konsumenten dürfen direkt diese
 * Klasse nicht sehen, damit der Speichermechanismus austauschbar bleibt.
 */
@Singleton
class AppSettingsDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            difficultyDefault = prefs[Keys.DIFFICULTY_DEFAULT]
                ?.let { name -> runCatching { Difficulty.valueOf(name) }.getOrNull() }
                ?: Difficulty.Default,
            grantDurationSecondsDefault = prefs[Keys.GRANT_DURATION_SECONDS] ?: 300,
            audioInBreathing = prefs[Keys.AUDIO_IN_BREATHING] ?: false,
            weeklySummaryNotification = prefs[Keys.WEEKLY_SUMMARY] ?: true,
            blockNotifications = prefs[Keys.BLOCK_NOTIFICATIONS] ?: false,
            adultBlockEnabled = prefs[Keys.ADULT_BLOCK_ENABLED] ?: false,
            accessibilityEverEnabled = prefs[Keys.ACCESSIBILITY_EVER_ENABLED] ?: false,
            accessibilityProtectionPauseUntilEpochMs =
                prefs[Keys.ACCESSIBILITY_PROTECTION_PAUSE_UNTIL] ?: 0L,
            alwaysOnSetupConfirmed = prefs[Keys.ALWAYS_ON_SETUP_CONFIRMED] ?: false,
        )
    }

    suspend fun setDifficulty(difficulty: Difficulty) {
        dataStore.edit { it[Keys.DIFFICULTY_DEFAULT] = difficulty.name }
    }

    suspend fun setGrantDurationSeconds(seconds: Int) {
        dataStore.edit { it[Keys.GRANT_DURATION_SECONDS] = seconds }
    }

    suspend fun setAudioInBreathing(enabled: Boolean) {
        dataStore.edit { it[Keys.AUDIO_IN_BREATHING] = enabled }
    }

    suspend fun setWeeklySummaryNotification(enabled: Boolean) {
        dataStore.edit { it[Keys.WEEKLY_SUMMARY] = enabled }
    }

    suspend fun setBlockNotifications(enabled: Boolean) {
        dataStore.edit { it[Keys.BLOCK_NOTIFICATIONS] = enabled }
    }

    suspend fun setAdultBlockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ADULT_BLOCK_ENABLED] = enabled }
    }

    suspend fun setAccessibilityEverEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ACCESSIBILITY_EVER_ENABLED] = enabled }
    }

    suspend fun setAccessibilityProtectionPauseUntilEpochMs(epochMs: Long) {
        dataStore.edit { it[Keys.ACCESSIBILITY_PROTECTION_PAUSE_UNTIL] = epochMs }
    }

    suspend fun setAlwaysOnSetupConfirmed(confirmed: Boolean) {
        dataStore.edit { it[Keys.ALWAYS_ON_SETUP_CONFIRMED] = confirmed }
    }

    private object Keys {
        val DIFFICULTY_DEFAULT = stringPreferencesKey("difficulty_default")
        val GRANT_DURATION_SECONDS = intPreferencesKey("grant_duration_seconds")
        val AUDIO_IN_BREATHING = booleanPreferencesKey("audio_in_breathing")
        val WEEKLY_SUMMARY = booleanPreferencesKey("weekly_summary_notification")
        val BLOCK_NOTIFICATIONS = booleanPreferencesKey("block_notifications")
        val ADULT_BLOCK_ENABLED = booleanPreferencesKey("adult_block_enabled")
        val ACCESSIBILITY_EVER_ENABLED = booleanPreferencesKey("accessibility_ever_enabled")
        val ACCESSIBILITY_PROTECTION_PAUSE_UNTIL =
            longPreferencesKey("accessibility_protection_pause_until")
        val ALWAYS_ON_SETUP_CONFIRMED = booleanPreferencesKey("always_on_setup_confirmed")
    }
}
