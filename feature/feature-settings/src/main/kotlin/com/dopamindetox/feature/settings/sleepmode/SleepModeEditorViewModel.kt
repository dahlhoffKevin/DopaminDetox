package com.dopamindetox.feature.settings.sleepmode

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.db.entity.SleepModeConfigEntity
import com.dopamindetox.core.data.repository.SleepModeRepository
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State des Sleep-Mode-Editors. 1:1 die Felder aus [SleepModeConfigEntity],
 * minus der `id` (immer 0, Single-Row-Tabelle).
 */
data class SleepModeUiState(
    val enabled: Boolean = true,
    val startMinutes: Int = 22 * 60,
    val endMinutes: Int = 6 * 60,
) {
    /** "22:00 – 06:00", für Anzeige im Banner. */
    val windowLabel: String
        get() = "${formatMinutes(startMinutes)} – ${formatMinutes(endMinutes)}"

    val wrapsMidnight: Boolean
        get() = startMinutes > endMinutes

    /**
     * Gesamtlänge des Fensters in Minuten — schließt den Tageswechsel
     * korrekt mit ein (22:00 → 06:00 = 480 min, nicht negativ).
     */
    val windowMinutes: Int
        get() = if (startMinutes <= endMinutes) {
            endMinutes - startMinutes
        } else {
            (24 * 60 - startMinutes) + endMinutes
        }

    companion object {
        fun formatMinutes(min: Int): String {
            val h = min / 60
            val m = min % 60
            return "%02d:%02d".format(h, m)
        }

        /** Helfer ohne `this`, identisch zur Property — für VM-interne Vergleiche. */
        fun windowMinutes(startMinutes: Int, endMinutes: Int): Int =
            if (startMinutes <= endMinutes) {
                endMinutes - startMinutes
            } else {
                (24 * 60 - startMinutes) + endMinutes
            }
    }
}

/**
 * ViewModel für den Sleep-Mode-Editor.
 *
 * Phase 3 (DESIGN §6.8): Härtende Änderungen (Aktivieren, Fenster
 * vergrößern) sind sofort wirksam. Aufweichende (Fenster verkleinern)
 * brauchen 24h Cooldown via [CooldownManager]. Sleep Mode komplett aus
 * gilt als CRITICAL (48h Cooldown).
 *
 * Logik beim Setzen einer neuen Start- oder Endzeit: neue
 * Fenstergröße in Minuten gegen die aktuelle stellen — kleiner =
 * SOFTENING, sonst direkt.
 */
@HiltViewModel
class SleepModeEditorViewModel @Inject constructor(
    private val sleepModeRepository: SleepModeRepository,
    private val cooldownManager: CooldownManager,
) : ViewModel() {

    private val _pendingRequest = MutableStateFlow<ChangeRequest?>(null)
    val pendingRequest: StateFlow<ChangeRequest?> = _pendingRequest.asStateFlow()

    val uiState: StateFlow<SleepModeUiState> = sleepModeRepository.observeConfig()
        .map { it.toUi() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SleepModeUiState(),
        )

    fun setEnabled(enabled: Boolean) {
        if (!enabled && uiState.value.enabled) {
            // CRITICAL — Sleep Mode komplett aus = 48h Cooldown.
            _pendingRequest.value = ChangeRequest.DisableSleepMode
        } else {
            // Wieder aktivieren (HARDENING) oder Idempotent — direkt.
            viewModelScope.launch { sleepModeRepository.setEnabled(enabled) }
        }
    }

    fun setStart(hour: Int, minute: Int) {
        val current = uiState.value
        val newStart = hour * 60 + minute
        applyWindowChange(newStart = newStart, newEnd = current.endMinutes, current = current)
    }

    fun setEnd(hour: Int, minute: Int) {
        val current = uiState.value
        val newEnd = hour * 60 + minute
        applyWindowChange(newStart = current.startMinutes, newEnd = newEnd, current = current)
    }

    private fun applyWindowChange(
        newStart: Int,
        newEnd: Int,
        current: SleepModeUiState,
    ) {
        val newMinutes = SleepModeUiState.windowMinutes(newStart, newEnd)
        if (newMinutes < current.windowMinutes) {
            // SOFTENING — kleineres Sleep-Fenster = weniger gehärtete Zeit.
            _pendingRequest.value = ChangeRequest.ShrinkSleepWindow(
                newStartMinutes = newStart,
                newEndMinutes = newEnd,
            )
        } else {
            // HARDENING oder gleich — sofort schreiben.
            viewModelScope.launch {
                sleepModeRepository.setWindow(
                    startMinutes = newStart,
                    endMinutes = newEnd,
                )
            }
        }
    }

    fun confirmRequest(request: ChangeRequest) {
        _pendingRequest.value = null
        viewModelScope.launch { cooldownManager.request(request) }
    }

    fun dismissRequest() {
        _pendingRequest.value = null
    }
}

private fun SleepModeConfigEntity.toUi(): SleepModeUiState =
    SleepModeUiState(
        enabled = enabled,
        startMinutes = startMinutes,
        endMinutes = endMinutes,
    )
