package com.dopamindetox.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.feature.adultblock.AdultBlockController
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State der Settings-Übersicht: kombinierter Snapshot aus
 * [AppSettings] + Anzahl der geblockten Apps.
 *
 * Die Anzahl steht hier (nicht in [AppSettings]), weil sie aus der
 * Blocklist-Tabelle kommt — also einen separaten Stream hat.
 */
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val blockedAppCount: Int = 0,
)

/**
 * ViewModel für [SettingsScreen]. Phase-3-Stand: aufweichende Änderungen
 * gehen durch den [CooldownManager], härtende laufen direkt in den
 * [SettingsRepository].
 *
 * Entscheidungslogik pro Setter:
 *  - Difficulty: kleinere Stufe (HARD → MEDIUM, MEDIUM → EASY) = SOFTENING,
 *    sonst direkt. EASY → MEDIUM ist also direkt, MEDIUM → EASY braucht
 *    24h Cooldown.
 *  - GrantDuration: längere Dauer = SOFTENING (mehr ungestörter Zugriff),
 *    kürzere = direkt.
 *  - Audio/Weekly/BlockNotifications: keine echte Härtung/Aufweichung im
 *    Friction-Sinne — laufen alle direkt.
 *  - AdultBlock (Phase 4a): EIN = HARDENING (direkt), AUS = CRITICAL
 *    (48h Cooldown via [ChangeRequest.DisableAdultBlock]). Vor dem
 *    Einschalten muss die UI [android.net.VpnService.prepare] durchziehen
 *    — der ViewModel weiß nichts vom Activity-Result.
 *
 * Wir lesen `uiState.value.settings` als "aktueller Wert", gegen den die
 * neuen Werte verglichen werden. Vor dem ersten Emit aus dem Repository
 * verhalten sich alle Setter direkt — das ist ok, weil die UI in der Zeit
 * sowieso noch keinen Tap zulässt (Werte sind noch nicht angezeigt).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val cooldownManager: CooldownManager,
    private val adultBlockController: AdultBlockController,
    blockingRepository: BlockingRepository,
) : ViewModel() {

    private val _pendingRequest = MutableStateFlow<ChangeRequest?>(null)
    val pendingRequest: StateFlow<ChangeRequest?> = _pendingRequest.asStateFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observeSettings(),
        blockingRepository.observeBlockedApps(),
    ) { settings, blockedApps ->
        SettingsUiState(settings = settings, blockedAppCount = blockedApps.size)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = SettingsUiState(),
    )

    /**
     * Phase 4d: technischer Connection-State des Adult-Block-VPN. `true`
     * heißt: User-Intent steht auf "an" ([AppSettings.adultBlockEnabled]),
     * aber die VPN-Permission ist (extern entzogen oder nie erteilt) nicht
     * da → der DNS-Sinkhole läuft NICHT. Die UI rendert eine Recovery-Card
     * mit "Wieder verbinden"-Button, wenn dieser Flow `true` ist und
     * `adultBlockEnabled` auch `true` ist.
     *
     * Bewusst eigener StateFlow statt in [SettingsUiState] eingebaut: der
     * Wert lebt im Controller-Singleton, nicht im DataStore — und er ändert
     * sich aus dem Service-Lifecycle, nicht aus dem User-Intent-Flag.
     */
    val vpnPermissionMissing: StateFlow<Boolean> = adultBlockController.permissionMissing

    fun setDifficultyDefault(difficulty: Difficulty) {
        val current = uiState.value.settings.difficultyDefault
        if (difficulty.ordinal < current.ordinal) {
            // SOFTENING — User will die Hürde senken, das braucht Cooldown.
            _pendingRequest.value = ChangeRequest.LowerDefaultDifficulty(difficulty)
        } else {
            viewModelScope.launch { settingsRepository.setDifficultyDefault(difficulty) }
        }
    }

    fun setGrantDurationSeconds(seconds: Int) {
        val current = uiState.value.settings.grantDurationSecondsDefault
        if (seconds > current) {
            // SOFTENING — mehr Grant-Dauer = länger ungestörter Zugriff.
            _pendingRequest.value = ChangeRequest.IncreaseGrantDuration(seconds)
        } else {
            viewModelScope.launch { settingsRepository.setGrantDurationSeconds(seconds) }
        }
    }

    fun setAudioInBreathing(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAudioInBreathing(enabled) }
    }

    fun setWeeklySummaryNotification(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWeeklySummaryNotification(enabled) }
    }

    fun setBlockNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBlockNotifications(enabled) }
    }

    /**
     * Phase 4a: Adult-Block schalten.
     *
     *  - `true`  → HARDENING, sofort persistieren. Der [AdultBlockController]
     *              picked das via Flow-Observer auf und fährt den VpnService
     *              hoch. Vorraussetzung: VPN-Permission ist schon da (sonst
     *              ist der Toggle ein no-op auf Controller-Seite). Die UI
     *              muss vorher [android.net.VpnService.prepare] durchziehen.
     *  - `false` → CRITICAL, geht durch den 48h-Cooldown. Wir feuern
     *              [ChangeRequest.DisableAdultBlock], die UI zeigt
     *              [com.dopamindetox.feature.settings.pendings.ConfirmRequestSheet]
     *              und der User muss "Antrag stellen" tappen. Erst nach
     *              48h Wartezeit + Re-Confirm wird das Flag tatsächlich
     *              auf false gesetzt.
     */
    fun setAdultBlockEnabled(enabled: Boolean) {
        val current = uiState.value.settings.adultBlockEnabled
        if (enabled == current) return
        if (enabled) {
            viewModelScope.launch { settingsRepository.setAdultBlockEnabled(true) }
        } else {
            _pendingRequest.value = ChangeRequest.DisableAdultBlock
        }
    }

    /**
     * Phase 4d: Vom UI-Launcher nach erfolgreichem VPN-Consent-Re-Grant
     * aufgerufen.
     *
     * Zwei Pfade je nach aktuellem Intent-Zustand:
     *  - `adultBlockEnabled == false` → Initial-Setup. Flag auf `true`
     *    flippen; der [AdultBlockController]-Observer pickt das auf und
     *    startet den Service.
     *  - `adultBlockEnabled == true` → Recovery nach extern entzogener
     *    Permission. Flag steht schon auf `true`, also würde
     *    `settingsRepository.setAdultBlockEnabled(true)` nichts auslösen
     *    (DataStore-Wert unverändert → kein Flow-Emit). Stattdessen
     *    triggern wir den Controller direkt über [AdultBlockController.retryAfterRegrant],
     *    der den Service ohne Umweg über den Flow neu hochfährt und
     *    [AdultBlockController.permissionMissing] cleart.
     *
     * Wird sowohl vom Toggle-Tap (Initial-Setup) als auch vom "Wieder
     * verbinden"-Button (Recovery) aus aufgerufen — die UI muss nicht
     * unterscheiden, was Sache ist, dieser ViewModel-Pfad macht das richtige.
     */
    fun notifyVpnPermissionGranted() {
        val intentEnabled = uiState.value.settings.adultBlockEnabled
        if (intentEnabled) {
            adultBlockController.retryAfterRegrant()
        } else {
            viewModelScope.launch { settingsRepository.setAdultBlockEnabled(true) }
        }
    }

    /**
     * Phase 4e: Wird vom `AdultBlockHardeningCard`-"VPN-Systemeinstellungen
     * öffnen"-Button gerufen, BEVOR der Settings-Intent gefeuert wird.
     * Setzt im Controller den Grace-Period-Anker, sodass der
     * `AppMonitorService` für die nächsten 5 Min den VPN-Settings-Hijack
     * überspringt — damit der User die Always-on-Konfiguration in Ruhe
     * machen kann.
     */
    fun markVpnSettingsButtonTapped() {
        adultBlockController.markVpnSettingsButtonTapped()
    }

    /**
     * Phase 4f: User bestätigt nach Always-on-Konfiguration in den System-
     * Settings, dass das Setup abgeschlossen ist. Persistiert den Flag, was
     * dazu führt, dass die `AdultBlockHardeningCard` den
     * "VPN-Systemeinstellungen öffnen"-Button ausblendet — und damit den
     * Phase-4e-Bypass-Pfad "Button tappen → 5-Min-Grace → disconnect"
     * strukturell zumacht.
     *
     * Wichtig: zusätzlich zum Flag-Set wird die Grace-Period im Controller
     * explizit gecleart. Sonst läuft die noch aus dem
     * "VPN-Systemeinstellungen öffnen"-Tap aktive Grace im Hintergrund
     * weiter (max 5 Min) und der frisch greifende Hijack feuert nicht,
     * wenn der User direkt nach der Confirmation manuell in die VPN-
     * Settings springt. On-device 2026-05-20 von Kevin gemeldet.
     *
     * Reset-Pfad: wird automatisch beim Disable-Adult-Block-Cooldown auf
     * `false` zurückgesetzt (siehe `CooldownManager.apply`).
     */
    fun confirmAlwaysOnSetupComplete() {
        adultBlockController.clearVpnSettingsGracePeriod()
        viewModelScope.launch { settingsRepository.setAlwaysOnSetupConfirmed(true) }
    }

    /**
     * Phase 5: präventiver 1h-Pause-Antrag aus der Settings-UI. Wirkung
     * identisch zum gleichnamigen Button im AccessibilityLockScreen — wir
     * schieben den Request über das normale ConfirmRequestSheet, damit der
     * User noch einmal aktiv "Antrag stellen" tappt, statt versehentlich
     * 48h zu warten.
     */
    fun requestAccessibilityPause() {
        _pendingRequest.value = ChangeRequest.PauseAccessibilityProtection
    }

    fun confirmRequest(request: ChangeRequest) {
        _pendingRequest.value = null
        viewModelScope.launch { cooldownManager.request(request) }
    }

    fun dismissRequest() {
        _pendingRequest.value = null
    }
}
