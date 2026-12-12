package com.dopamindetox.feature.cooldown.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.security.PassphraseStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State + Logik für den Passphrase-Setup-Flow.
 *
 * Flow:
 *  1. [Step.Reveal] — Eine 16-Zeichen-Zufalls-Passphrase wird angezeigt
 *     (Klartext). Der User kann sie kopieren und/oder in seinen
 *     Password-Manager packen.
 *  2. [Step.Confirm] — Die Passphrase ist nicht mehr sichtbar; der User
 *     muss sie zur Bestätigung *einmal* abtippen. Damit ist sichergestellt,
 *     dass sie wirklich gespeichert wurde, bevor wir den Hash persistieren.
 *  3. Persist — Bei Match übergeben wir die CharArray-Form an
 *     [PassphraseStore.setPassphrase]. Das löscht das Array selbst und
 *     speichert PBKDF2-Hash + Salt in EncryptedSharedPreferences.
 *
 * [onSetupComplete] wird via [doneEvents] gefeuert, damit der umliegende
 * Navigations-Layer (PassphraseGate in der App) zur nächsten Route
 * weiterspringen kann.
 *
 * Threat-Model-Note: Die generierte Passphrase lebt als `String` im
 * StateFlow — String ist immutable, sitzt im JVM-String-Pool bis GC. Das
 * ist gegen einen forensischen Memory-Dump nicht ideal, aber für unser
 * Bedrohungsmodell ("Mitternachts-Kevin", nicht NSA) absolut ausreichend.
 * Der eigentliche Hash-Pfad (CharArray → PBKDF2) ist sauber.
 */
@HiltViewModel
class PassphraseSetupViewModel @Inject constructor(
    private val passphraseStore: PassphraseStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PassphraseSetupUiState())
    val uiState: StateFlow<PassphraseSetupUiState> = _uiState.asStateFlow()

    init {
        regenerate()
    }

    /** Generiert eine neue Passphrase. Reset von Step + Input. */
    fun regenerate() {
        _uiState.update {
            PassphraseSetupUiState(
                step = PassphraseSetupUiState.Step.Reveal,
                generated = PassphraseGenerator.generate(),
            )
        }
    }

    /** Wechsel von Reveal zu Confirm — User hat die Passphrase gesehen. */
    fun proceedToConfirm() {
        _uiState.update { it.copy(step = PassphraseSetupUiState.Step.Confirm) }
    }

    /** Zurück zu Reveal — z.B. wenn User die Passphrase nochmal sehen will. */
    fun backToReveal() {
        _uiState.update {
            it.copy(
                step = PassphraseSetupUiState.Step.Reveal,
                confirmInput = "",
                mismatch = false,
            )
        }
    }

    fun onConfirmInputChange(value: String) {
        // Cap auf eine vernünftige Länge — verhindert versehentliches
        // Riesenpasten ins Feld.
        val sanitized = value.take(MAX_INPUT_LENGTH)
        _uiState.update {
            it.copy(
                confirmInput = sanitized,
                mismatch = false, // Jeder Tipp resettet den Fehler.
            )
        }
    }

    fun submit() {
        val state = _uiState.value
        if (state.saving || state.done) return
        if (state.confirmInput != state.generated) {
            _uiState.update { it.copy(mismatch = true) }
            return
        }
        _uiState.update { it.copy(saving = true, mismatch = false) }
        viewModelScope.launch {
            // CharArray-Kopie, die PassphraseStore selbst nullen darf.
            passphraseStore.setPassphrase(state.confirmInput.toCharArray())
            _uiState.update {
                it.copy(
                    saving = false,
                    done = true,
                    // Generated jetzt löschen — wird nicht mehr gebraucht.
                    generated = "",
                    confirmInput = "",
                )
            }
        }
    }

    private companion object {
        const val MAX_INPUT_LENGTH: Int = 64
    }
}

/**
 * UI-State für [PassphraseSetupViewModel]. Immutable, von Compose-Side
 * gelesen.
 */
data class PassphraseSetupUiState(
    val step: Step = Step.Reveal,
    val generated: String = "",
    val confirmInput: String = "",
    val mismatch: Boolean = false,
    val saving: Boolean = false,
    val done: Boolean = false,
) {

    /** Bestätigen-Button ist erst bei voller Eingabelänge aktiv. */
    val canSubmit: Boolean
        get() = step == Step.Confirm &&
            !saving &&
            !done &&
            confirmInput.length == PassphraseGenerator.LENGTH

    enum class Step { Reveal, Confirm }
}
