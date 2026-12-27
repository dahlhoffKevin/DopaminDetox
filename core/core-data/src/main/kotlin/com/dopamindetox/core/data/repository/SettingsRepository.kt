package com.dopamindetox.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.dopamindetox.core.data.model.AppSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Einzige Quelle der Wahrheit für [AppSettings] (DataStore).
 *
 * Listen mit Zeitstempel (eigene Domains, URL-Muster) werden als
 * `Set<String>` im Format `"<eintrag>|<epochMs>"` gespeichert.
 */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            filterEnabled = prefs[Keys.FILTER_ENABLED] ?: false,
            customBlockedDomains = decode(prefs[Keys.CUSTOM_DOMAINS]),
            blockedUrlPatterns = decode(prefs[Keys.URL_PATTERNS]),
            safeSearchEnforced = prefs[Keys.SAFE_SEARCH] ?: true,
            youtubeRestricted = prefs[Keys.YOUTUBE_RESTRICTED] ?: true,
            pauseUntilEpochMs = prefs[Keys.PAUSE_UNTIL] ?: 0L,
            removalEffectiveAtEpochMs = prefs[Keys.REMOVAL_EFFECTIVE_AT] ?: 0L,
            protectionRemoved = prefs[Keys.PROTECTION_REMOVED] ?: false,
            pauseDuringAndroidAuto = prefs[Keys.PAUSE_DURING_ANDROID_AUTO] ?: false,
            developerMode = prefs[Keys.DEVELOPER_MODE] ?: false,
        )
    }

    suspend fun completeSetup() = dataStore.edit {
        it[Keys.SETUP_COMPLETED] = true
        it[Keys.FILTER_ENABLED] = true
        it[Keys.PROTECTION_REMOVED] = false
    }

    suspend fun addCustomDomain(domain: String, nowMs: Long) =
        dataStore.edit { it.addEntry(Keys.CUSTOM_DOMAINS, domain, nowMs) }

    suspend fun removeCustomDomain(domain: String) =
        dataStore.edit { it.removeEntry(Keys.CUSTOM_DOMAINS, domain) }

    suspend fun addUrlPattern(pattern: String, nowMs: Long) =
        dataStore.edit { it.addEntry(Keys.URL_PATTERNS, pattern, nowMs) }

    suspend fun removeUrlPattern(pattern: String) =
        dataStore.edit { it.removeEntry(Keys.URL_PATTERNS, pattern) }

    suspend fun setSafeSearchEnforced(enabled: Boolean) =
        dataStore.edit { it[Keys.SAFE_SEARCH] = enabled }

    suspend fun setYoutubeRestricted(enabled: Boolean) =
        dataStore.edit { it[Keys.YOUTUBE_RESTRICTED] = enabled }

    suspend fun setPauseUntil(epochMs: Long) =
        dataStore.edit { it[Keys.PAUSE_UNTIL] = epochMs }

    suspend fun setRemovalEffectiveAt(epochMs: Long) =
        dataStore.edit { it[Keys.REMOVAL_EFFECTIVE_AT] = epochMs }

    suspend fun markProtectionRemoved() = dataStore.edit {
        it[Keys.PROTECTION_REMOVED] = true
        it[Keys.FILTER_ENABLED] = false
        it[Keys.SETUP_COMPLETED] = false
        it[Keys.REMOVAL_EFFECTIVE_AT] = 0L
        it[Keys.PAUSE_UNTIL] = 0L
    }

    suspend fun setPauseDuringAndroidAuto(enabled: Boolean) =
        dataStore.edit { it[Keys.PAUSE_DURING_ANDROID_AUTO] = enabled }

    suspend fun setDeveloperMode(enabled: Boolean) =
        dataStore.edit { it[Keys.DEVELOPER_MODE] = enabled }

    // --- internals ---------------------------------------------------------

    private fun decode(raw: Set<String>?): Map<String, Long> =
        raw.orEmpty().mapNotNull { entry ->
            val sep = entry.lastIndexOf('|')
            if (sep <= 0) return@mapNotNull null
            val value = entry.substring(0, sep)
            val addedAt = entry.substring(sep + 1).toLongOrNull() ?: 0L
            value to addedAt
        }.toMap()

    private fun MutablePreferences.addEntry(
        key: Preferences.Key<Set<String>>,
        value: String,
        nowMs: Long,
    ) {
        val current = this[key].orEmpty()
        if (current.any { it.substringBeforeLast('|') == value }) return
        this[key] = current + "$value|$nowMs"
    }

    private fun MutablePreferences.removeEntry(
        key: Preferences.Key<Set<String>>,
        value: String,
    ) {
        this[key] = this[key].orEmpty().filterNot { it.substringBeforeLast('|') == value }.toSet()
    }

    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val FILTER_ENABLED = booleanPreferencesKey("filter_enabled")
        val CUSTOM_DOMAINS = stringSetPreferencesKey("custom_blocked_domains")
        val URL_PATTERNS = stringSetPreferencesKey("blocked_url_patterns")
        val SAFE_SEARCH = booleanPreferencesKey("safe_search_enforced")
        val YOUTUBE_RESTRICTED = booleanPreferencesKey("youtube_restricted")
        val PAUSE_UNTIL = longPreferencesKey("pause_until")
        val REMOVAL_EFFECTIVE_AT = longPreferencesKey("removal_effective_at")
        val PROTECTION_REMOVED = booleanPreferencesKey("protection_removed")
        val PAUSE_DURING_ANDROID_AUTO = booleanPreferencesKey("pause_during_android_auto")
        val DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
    }
}
