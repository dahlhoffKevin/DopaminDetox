package com.dopamindetox.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.security.PassphraseStore
import com.dopamindetox.feature.blocking.accessibility.AccessibilityProtectionController
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Boot-Gate der App. Entscheidet beim Start (und reaktiv während der App
 * läuft), in welchen UI-Zweig wir gehen:
 *
 *  - [GateState.Loading] — Prüfung läuft noch (kurzer Splash-Pixel, kein
 *    sichtbarer Loading-Indicator, weil EncryptedSharedPrefs sub-100ms ist).
 *  - [GateState.NeedsSetup] — Passphrase wurde noch nie gesetzt. Wir routen
 *    direkt in den PassphraseSetupScreen, OHNE die normale Navigation
 *    aufzusetzen. Sobald der Setup-Screen fertig ist, ruft er
 *    [markSetupCompleted] und wir flippen auf Ready.
 *  - [GateState.AccessibilityLocked] — Phase 5: Passphrase ist da, aber der
 *    Accessibility-Service ist gerade aus. Wir zeigen den
 *    [com.dopamindetox.feature.blocking.accessibility.AccessibilityLockScreen]
 *    statt der normalen Navigation. Sobald der Watchdog meldet, dass
 *    Accessibility wieder an ist (oder eine bewilligte 1h-Pause läuft),
 *    flippt der State automatisch auf Ready.
 *  - [GateState.Ready] — App darf normal starten. Im selben Schritt holen
 *    wir Cooldown-Pendings nach (rescheduleAllDue), damit nach Reboot/Doze
 *    keine Notification ausfällt.
 *
 * Phase-5-Reaktivität: Wir beobachten kontinuierlich den
 * [AccessibilityProtectionController.protectionGateActive]-StateFlow. Das
 * heißt: dreht der User die Accessibility während laufender App ab, dann
 * springt MainActivity sofort in den Lockscreen, ohne dass eine neue
 * Aktivität gestartet werden muss.
 *
 * Bewusst keine Persistenz im VM-State: bei einem Prozesstod fängt der
 * Gate-Check beim nächsten Start einfach wieder an — die "Welt ist im
 * PassphraseStore und in der DB", nicht im VM.
 */
@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val passphraseStore: PassphraseStore,
    private val cooldownManager: CooldownManager,
    private val accessibilityController: AccessibilityProtectionController,
) : ViewModel() {

    private val _state = MutableStateFlow<GateState>(GateState.Loading)
    val state: StateFlow<GateState> = _state.asStateFlow()

    /**
     * True, sobald [PassphraseStore.isSetUp] geprüft und positiv war. Wir
     * merken uns das im VM-Lifecycle, damit der Gate-Observer (siehe
     * [observeGate]) nicht jedes Mal die Disk-IO triggern muss.
     */
    @Volatile
    private var setupVerified: Boolean = false

    init {
        viewModelScope.launch {
            if (passphraseStore.isSetUp()) {
                // Catch-up: alle Pendings, deren effectiveAt schon in der
                // Vergangenheit liegt, wieder schedulen — sonst hat ein
                // Reboot zur falschen Stunde die Notification verschluckt.
                runCatching { cooldownManager.rescheduleAllDue() }
                setupVerified = true
                observeGate()
            } else {
                _state.value = GateState.NeedsSetup
            }
        }
    }

    /**
     * Vom PassphraseSetupScreen aufgerufen, sobald die Passphrase erfolgreich
     * gespeichert wurde. Erledigt direkt den rescheduleAllDue-Catch-up — auch
     * wenn nach Frisch-Setup natürlich keine Pendings existieren, halten wir
     * die Reihenfolge mit dem Cold-Boot-Pfad konsistent.
     */
    fun markSetupCompleted() {
        viewModelScope.launch {
            runCatching { cooldownManager.rescheduleAllDue() }
            setupVerified = true
            observeGate()
        }
    }

    /**
     * Vom AccessibilityLockScreen aufgerufen: stellt eine 1h-Pause-Anfrage
     * mit 48h-CRITICAL-Cooldown. Erfolg/Misserfolg wird hier nicht weiter
     * propagiert — die UI weiß, was sie tut, und der Cooldown-Worker
     * postet die Re-Confirm-Notification, wenn's so weit ist.
     */
    fun requestAccessibilityPause() {
        viewModelScope.launch {
            runCatching {
                cooldownManager.request(ChangeRequest.PauseAccessibilityProtection)
            }
        }
    }

    private fun observeGate() {
        // Kontinuierlich auf den Controller hören. Solange setupVerified=true,
        // bestimmt das Flag, ob wir Ready oder AccessibilityLocked zeigen.
        // Direkt initial einmal applyen, damit der Splash nicht stehenbleibt.
        viewModelScope.launch {
            accessibilityController.protectionGateActive.collect { gateActive ->
                _state.value = if (gateActive) {
                    GateState.AccessibilityLocked
                } else {
                    GateState.Ready
                }
            }
        }
    }
}

sealed interface GateState {
    data object Loading : GateState
    data object NeedsSetup : GateState
    data object AccessibilityLocked : GateState
    data object Ready : GateState
}
