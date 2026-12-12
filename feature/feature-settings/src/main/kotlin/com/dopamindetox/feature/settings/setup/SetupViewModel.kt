package com.dopamindetox.feature.settings.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.feature.lockdown.DevicePolicyEnforcer
import com.dopamindetox.feature.lockdown.ProtectionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SetupStep { DEVICE_OWNER, TRUSTED_PERSON, CODES, ACTIVATE }

data class SetupUiState(
    val step: SetupStep = SetupStep.DEVICE_OWNER,
    val isDeviceOwner: Boolean = false,
    val adbCommand: String = "",
    val codes: List<String> = emptyList(),
    val codesHandedOver: Boolean = false,
    val busy: Boolean = false,
)

/**
 * Einrichtung in vier Schritten:
 *  1. Device Owner per ADB setzen (App prüft nur, ob es geklappt hat).
 *  2. Erklärung für die Vertrauensperson.
 *  3. Notfallcodes erzeugen und an die Vertrauensperson geben.
 *  4. Schutz aktivieren.
 */
@HiltViewModel
class SetupViewModel @Inject constructor(
    private val enforcer: DevicePolicyEnforcer,
    private val manager: ProtectionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SetupUiState(
            isDeviceOwner = enforcer.isDeviceOwner(),
            adbCommand = "adb shell dpm set-device-owner ${enforcer.adminComponentString()}",
        ),
    )
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    fun recheckDeviceOwner() {
        _state.update { it.copy(isDeviceOwner = enforcer.isDeviceOwner()) }
    }

    fun continueFromDeviceOwner() {
        recheckDeviceOwner()
        if (_state.value.isDeviceOwner) _state.update { it.copy(step = SetupStep.TRUSTED_PERSON) }
    }

    fun generateCodes() {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val codes = manager.generateInitialCodes().orEmpty()
            _state.update {
                it.copy(step = SetupStep.CODES, codes = codes, codesHandedOver = false, busy = false)
            }
        }
    }

    fun setCodesHandedOver(value: Boolean) {
        _state.update { it.copy(codesHandedOver = value) }
    }

    fun continueFromCodes() {
        if (!_state.value.codesHandedOver) return
        // Codes aus dem Speicher werfen, sobald sie übergeben sind.
        _state.update { it.copy(step = SetupStep.ACTIVATE, codes = emptyList()) }
    }

    fun activate() {
        if (!enforcer.isDeviceOwner() || !manager.codesSetUp()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch { manager.completeSetup() }
    }

    fun back() {
        _state.update {
            when (it.step) {
                SetupStep.TRUSTED_PERSON -> it.copy(step = SetupStep.DEVICE_OWNER)
                // Zurück aus den Codes heißt: beim nächsten Mal neue erzeugen.
                SetupStep.CODES -> it.copy(step = SetupStep.TRUSTED_PERSON, codes = emptyList())
                SetupStep.ACTIVATE -> it.copy(step = SetupStep.TRUSTED_PERSON)
                SetupStep.DEVICE_OWNER -> it
            }
        }
    }
}
