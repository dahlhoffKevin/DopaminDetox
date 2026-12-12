package com.dopamindetox.feature.cooldown.ui.reconfirm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.repository.PendingChangeRepository
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import com.dopamindetox.feature.cooldown.domain.CooldownResult
import com.dopamindetox.feature.cooldown.notification.CooldownNotifier
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State + Logik für die [ReConfirmActivity].
 *
 * Liest die `pendingId` aus dem [SavedStateHandle] (die Activity holt sie
 * aus dem Intent-Extra und das Standard-`AndroidViewModelFactory` schiebt
 * Intent-Extras in den SavedStateHandle). Lädt dann den passenden
 * [com.dopamindetox.core.data.db.entity.PendingChangeEntity], decodiert
 * ihn zu einer [ChangeRequest] und zeigt die Beschreibung.
 *
 * Confirm-Flow:
 *  - User tippt die Passphrase.
 *  - [confirm] ruft [CooldownManager.confirm], der prüft Cooldown +
 *    Passphrase und wendet die Mutation an.
 *  - Ergebnis landet im UI-State; bei [CooldownResult.Applied] cancelt
 *    die Activity die Notification und schließt.
 */
@HiltViewModel
class ReConfirmViewModel @Inject constructor(
    private val cooldownManager: CooldownManager,
    private val pendingRepo: PendingChangeRepository,
    private val notifier: CooldownNotifier,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val pendingId: Long =
        savedStateHandle.get<Long>(CooldownNotifier.EXTRA_PENDING_ID) ?: -1L

    private val _uiState = MutableStateFlow(ReConfirmUiState(loading = true))
    val uiState: StateFlow<ReConfirmUiState> = _uiState.asStateFlow()

    init {
        loadPending()
    }

    private fun loadPending() {
        if (pendingId < 0) {
            _uiState.value = ReConfirmUiState(
                loading = false,
                outcome = Outcome.UNKNOWN,
            )
            return
        }
        viewModelScope.launch {
            val entity = pendingRepo.getById(pendingId)
            if (entity == null) {
                _uiState.value = ReConfirmUiState(
                    loading = false,
                    outcome = Outcome.UNKNOWN,
                )
                return@launch
            }
            val request = ChangeRequest.fromEntity(entity)
            if (request == null) {
                // Eintrag korrupt — cancel via Manager, damit Liste sauber bleibt.
                cooldownManager.cancel(pendingId)
                notifier.cancel(pendingId)
                _uiState.value = ReConfirmUiState(
                    loading = false,
                    outcome = Outcome.CORRUPT,
                )
                return@launch
            }
            _uiState.value = ReConfirmUiState(
                loading = false,
                description = request.describe(),
                effectiveAtMillis = entity.effectiveAt,
            )
        }
    }

    fun onPassphraseChange(value: String) {
        _uiState.update {
            it.copy(
                passphraseInput = value.take(MAX_INPUT_LENGTH),
                // Jeder Tipp resettet den Fehler.
                outcome = if (it.outcome == Outcome.WRONG_PASSPHRASE) null else it.outcome,
            )
        }
    }

    fun confirm() {
        val state = _uiState.value
        if (state.busy || state.outcome == Outcome.APPLIED) return
        if (state.passphraseInput.isEmpty()) return
        _uiState.update { it.copy(busy = true, outcome = null) }
        viewModelScope.launch {
            val plain = state.passphraseInput.toCharArray()
            val result = cooldownManager.confirm(pendingId, plain)
            val outcome = when (result) {
                CooldownResult.Applied -> Outcome.APPLIED
                CooldownResult.WrongPassphrase -> Outcome.WRONG_PASSPHRASE
                is CooldownResult.NotYetEffective -> Outcome.NOT_YET_EFFECTIVE
                CooldownResult.Unknown -> Outcome.UNKNOWN
                CooldownResult.Corrupt -> Outcome.CORRUPT
                is CooldownResult.Scheduled -> Outcome.UNKNOWN // sollte nicht passieren
            }
            _uiState.update {
                it.copy(
                    busy = false,
                    outcome = outcome,
                    // Bei erfolgreichem Apply den Eingabe-String löschen — der
                    // String lebt sonst weiter im StateFlow-Cache.
                    passphraseInput = if (outcome == Outcome.APPLIED) "" else it.passphraseInput,
                )
            }
            if (outcome == Outcome.APPLIED) {
                notifier.cancel(pendingId)
            }
        }
    }

    /** Manueller Cancel-Pfad — markiert Pending CANCELLED, schließt Activity. */
    fun cancelPending() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            cooldownManager.cancel(pendingId)
            notifier.cancel(pendingId)
            _uiState.update { it.copy(busy = false, outcome = Outcome.CANCELLED) }
        }
    }

    private companion object {
        const val MAX_INPUT_LENGTH: Int = 64
    }
}

data class ReConfirmUiState(
    val loading: Boolean = false,
    val description: String = "",
    val effectiveAtMillis: Long = 0L,
    val passphraseInput: String = "",
    val busy: Boolean = false,
    val outcome: Outcome? = null,
) {
    val canSubmit: Boolean
        get() = !loading && !busy && outcome != Outcome.APPLIED &&
            passphraseInput.isNotEmpty()
}

enum class Outcome {
    APPLIED,
    WRONG_PASSPHRASE,
    NOT_YET_EFFECTIVE,
    UNKNOWN,
    CORRUPT,
    CANCELLED,
}
