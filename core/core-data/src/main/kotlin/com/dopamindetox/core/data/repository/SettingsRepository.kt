package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.datastore.AppSettingsDataSource
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.model.Difficulty
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun setDifficultyDefault(difficulty: Difficulty)
    suspend fun setGrantDurationSeconds(seconds: Int)
    suspend fun setAudioInBreathing(enabled: Boolean)
    suspend fun setWeeklySummaryNotification(enabled: Boolean)
    suspend fun setBlockNotifications(enabled: Boolean)

    /**
     * Schaltet den Adult-DNS-Block ein/aus.
     *
     * Direkt-Aufruf ist nur für HARDENING (false → true) erlaubt. Für das
     * Ausschalten (true → false) MUSS der Pfad durch
     * [com.dopamindetox.feature.cooldown.domain.CooldownManager.request]
     * mit `ChangeRequest.DisableAdultBlock` gehen. Am Ende des 48h-Cooldowns
     * ruft der Manager dann doch wieder diese Methode auf, deshalb ist die
     * Signatur symmetrisch — die Disziplin liegt in der UI-Schicht.
     */
    suspend fun setAdultBlockEnabled(enabled: Boolean)

    /**
     * Phase 5: One-Way-Flag. Wird **nur** vom [AccessibilityWatchdog] gesetzt,
     * wenn er erstmals beobachtet, dass Accessibility eingeschaltet ist. Der
     * Setter akzeptiert technisch auch `false`, wir nutzen das aber nicht —
     * die Erinnerung, dass Accessibility schon einmal ON war, soll persistent
     * bleiben, sonst kann ein Nutzer den Gate durch App-Daten-Löschen aushebeln.
     * Für Tests / Reinstall ist Datenlöschung trotzdem der einzige Weg, das
     * Flag zurückzusetzen — das ist akzeptabel, weil Datenlöschung ohnehin
     * Passphrase + Pendings + Stats killt.
     */
    suspend fun setAccessibilityEverEnabled(enabled: Boolean)

    /**
     * Phase 5: Ende-Zeitpunkt eines bewilligten Pause-Fensters für den
     * Accessibility-Gate. Wird **ausschließlich** vom [CooldownManager.apply]
     * gesetzt, nachdem eine [PauseAccessibilityProtection]-ChangeRequest den
     * 48h-Cooldown durchlaufen hat. UI darf nur **lesen**, nie schreiben.
     *
     * `0L` (oder Werte aus der Vergangenheit) = keine aktive Pause = Gate ist
     * scharf, sobald Accessibility off und [accessibilityEverEnabled] true.
     */
    suspend fun setAccessibilityProtectionPauseUntilEpochMs(epochMs: Long)

    /**
     * Phase 4f: User-asserted Bestätigung, dass Always-on VPN konfiguriert
     * ist. Setter wird aus zwei Pfaden gerufen:
     *
     *  - Vom `SettingsViewModel.confirmAlwaysOnSetupComplete` nach
     *    User-Bestätigung im AlertDialog (`true`).
     *  - Vom `CooldownManager.apply(ChangeRequest.DisableAdultBlock)` nach
     *    abgelaufenem 48h-Cooldown (`false`) — damit der Re-Enable-Pfad
     *    sauber wieder in die Setup-Phase springt.
     *
     * Direkt-Aufruf mit `true` aus anderen Pfaden ist bewusst nicht
     * vorgesehen — die Bestätigung muss aktiv per User-Tap kommen, damit
     * der Hardening-Schritt eine bewusste Entscheidung bleibt.
     */
    suspend fun setAlwaysOnSetupConfirmed(confirmed: Boolean)
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val source: AppSettingsDataSource,
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> = source.settings

    override suspend fun setDifficultyDefault(difficulty: Difficulty) =
        source.setDifficulty(difficulty)

    override suspend fun setGrantDurationSeconds(seconds: Int) =
        source.setGrantDurationSeconds(seconds.coerceIn(MIN_GRANT_SEC, MAX_GRANT_SEC))

    override suspend fun setAudioInBreathing(enabled: Boolean) =
        source.setAudioInBreathing(enabled)

    override suspend fun setWeeklySummaryNotification(enabled: Boolean) =
        source.setWeeklySummaryNotification(enabled)

    override suspend fun setBlockNotifications(enabled: Boolean) =
        source.setBlockNotifications(enabled)

    override suspend fun setAdultBlockEnabled(enabled: Boolean) =
        source.setAdultBlockEnabled(enabled)

    override suspend fun setAccessibilityEverEnabled(enabled: Boolean) =
        source.setAccessibilityEverEnabled(enabled)

    override suspend fun setAccessibilityProtectionPauseUntilEpochMs(epochMs: Long) =
        source.setAccessibilityProtectionPauseUntilEpochMs(epochMs)

    override suspend fun setAlwaysOnSetupConfirmed(confirmed: Boolean) =
        source.setAlwaysOnSetupConfirmed(confirmed)

    private companion object {
        // Spiegel der Tabelle in DESIGN.md §12.
        const val MIN_GRANT_SEC = 60
        const val MAX_GRANT_SEC = 15 * 60
    }
}
