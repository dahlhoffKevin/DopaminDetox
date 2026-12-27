package com.dopamindetox.feature.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.feature.filter.DomainBlocklist
import com.dopamindetox.feature.filter.FilterController
import com.dopamindetox.feature.lockdown.ActionResult
import com.dopamindetox.feature.lockdown.DevicePolicyEnforcer
import com.dopamindetox.feature.lockdown.ProtectionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Alles, was die Hauptbildschirme anzeigen. */
data class ProtectionUiState(
    /** `false`, bis die Einstellungen einmal geladen sind (verhindert Aufblitzen der Einrichtung). */
    val loaded: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val nowMs: Long = System.currentTimeMillis(),
    val isDeviceOwner: Boolean = false,
    val tunnelUp: Boolean = false,
    val permissionMissing: Boolean = false,
    val remainingCodes: Int = 0,
    val baseDomainCount: Int = 0,
    /** Debug-Build: ADB und Zurücksetzen bleiben erlaubt (Probelauf). */
    val testBuild: Boolean = false,
)

/** Eine Aktion, die (eventuell) einen Notfallcode braucht. */
sealed interface CodeAction {
    val title: String
    val explanation: String

    data class Pause(val durationMs: Long) : CodeAction {
        override val title = "Filter pausieren"
        override val explanation =
            "Der Filter wird für ${formatDuration(durationMs)} ausgeschaltet und danach automatisch wieder aktiv."
    }

    data object RequestRemoval : CodeAction {
        override val title = "Aufhebung beantragen"
        override val explanation =
            "Nach 24 Stunden kannst du die Aufhebung mit einem zweiten Code bestätigen. Bis dahin bleibt alles aktiv."
    }

    data object ConfirmRemoval : CodeAction {
        override val title = "Schutz vollständig aufheben"
        override val explanation =
            "Alle Sperren werden entfernt, danach lässt sich die App deinstallieren."
    }

    data object RegenerateCodes : CodeAction {
        override val title = "Neue Codes erzeugen"
        override val explanation =
            "Alle alten Codes werden ungültig. Zeig die neuen nur deiner Vertrauensperson."
    }

    data class RemoveDomain(val domain: String) : CodeAction {
        override val title = "Domain entsperren"
        override val explanation = "$domain wird wieder erreichbar."
    }

    data class RemoveUrlPattern(val pattern: String) : CodeAction {
        override val title = "Seite entsperren"
        override val explanation = "$pattern wird in Chrome wieder erreichbar."
    }

    data object SafeSearchOff : CodeAction {
        override val title = "SafeSearch ausschalten"
        override val explanation = "Google, Bing und DuckDuckGo zeigen wieder ungefilterte Ergebnisse."
    }

    data object YoutubeRestrictionOff : CodeAction {
        override val title = "YouTube-Einschränkung ausschalten"
        override val explanation = "YouTube zeigt wieder alle Videos."
    }

    data object DeveloperModeOn : CodeAction {
        override val title = "Entwicklermodus einschalten"
        override val explanation =
            "USB-Debugging und Entwickleroptionen sind danach dauerhaft erlaubt, bis du den Modus " +
                "wieder ausschaltest. Der Filter und alle anderen Sperren bleiben aktiv."
    }

    data object AndroidAutoPauseOn : CodeAction {
        override val title = "Pause während Android Auto"
        override val explanation =
            "Nur nötig, falls Android Auto trotz Ausnahme nicht verbindet. Der Filter ist dann während jeder Autofahrt aus."
    }
}

data class CodeDialogState(
    val action: CodeAction,
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ProtectionViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val manager: ProtectionManager,
    private val enforcer: DevicePolicyEnforcer,
    private val filter: FilterController,
    private val blocklist: DomainBlocklist,
) : ViewModel() {

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }

    val state: StateFlow<ProtectionUiState> = combine(
        settingsRepository.settings,
        ticker,
        filter.tunnelUp,
        filter.permissionMissing,
    ) { settings, now, tunnelUp, permissionMissing ->
        ProtectionUiState(
            loaded = true,
            settings = settings,
            nowMs = now,
            isDeviceOwner = enforcer.isDeviceOwner(),
            tunnelUp = tunnelUp,
            permissionMissing = permissionMissing,
            remainingCodes = manager.remainingCodes(),
            baseDomainCount = blocklist.baseSize(),
            testBuild = enforcer.isTestBuild,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProtectionUiState())

    private val _codeDialog = MutableStateFlow<CodeDialogState?>(null)
    val codeDialog: StateFlow<CodeDialogState?> = _codeDialog.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Frisch erzeugte Codes, die einmalig angezeigt werden. */
    private val _newCodes = MutableStateFlow<List<String>?>(null)
    val newCodes: StateFlow<List<String>?> = _newCodes.asStateFlow()

    // --- Aktionen ohne Code -------------------------------------------------

    fun addDomain(raw: String): Boolean {
        val domain = DomainBlocklist.normalize(raw) ?: return false
        viewModelScope.launch { manager.addDomain(domain) }
        return true
    }

    fun addUrlPattern(raw: String): Boolean {
        val pattern = raw.trim().removePrefix("https://").removePrefix("http://")
        if (pattern.isEmpty() || pattern.any { it.isWhitespace() } || !pattern.contains('.')) return false
        viewModelScope.launch { manager.addUrlPattern(pattern) }
        return true
    }

    fun enableSafeSearch() = launchAndReport { manager.setSafeSearch(true, null) }

    fun enableYoutubeRestriction() = launchAndReport { manager.setYoutubeRestricted(true, null) }

    fun disableAndroidAutoPause() = launchAndReport { manager.setPauseDuringAndroidAuto(false, null) }

    fun disableDeveloperMode() = launchAndReport { manager.setDeveloperMode(false, null) }

    fun endPauseNow() {
        viewModelScope.launch {
            manager.endPauseNow()
            _message.value = "Pause beendet. Der Filter ist wieder aktiv."
        }
    }

    fun cancelRemoval() {
        viewModelScope.launch {
            manager.cancelRemoval()
            _message.value = "Aufhebung zurückgezogen."
        }
    }

    fun vpnPermissionIntent(): Intent? = filter.prepareIntent()

    fun onVpnPermissionResult() = filter.retryAfterPermissionGranted()

    fun consumeMessage() {
        _message.value = null
    }

    fun dismissNewCodes() {
        _newCodes.value = null
    }

    // --- Aktionen mit (möglichem) Code ------------------------------------

    /**
     * Startet eine Aktion. Ist sie ohne Code erlaubt (z. B. Eintrag in den
     * ersten 10 Minuten entfernen), passiert sie sofort; sonst öffnet sich
     * der Code-Dialog.
     */
    fun request(action: CodeAction) {
        viewModelScope.launch {
            val withoutCode = when (action) {
                is CodeAction.RemoveDomain -> manager.removeDomain(action.domain, null)
                is CodeAction.RemoveUrlPattern -> manager.removeUrlPattern(action.pattern, null)
                else -> ActionResult.CodeRequired
            }
            if (withoutCode is ActionResult.CodeRequired) {
                _codeDialog.value = CodeDialogState(action)
            } else {
                report(action, withoutCode)
            }
        }
    }

    fun submitCode(code: String) {
        val dialog = _codeDialog.value ?: return
        if (dialog.busy) return
        _codeDialog.value = dialog.copy(busy = true, error = null)
        viewModelScope.launch {
            val result = perform(dialog.action, code)
            when (result) {
                ActionResult.WrongCode -> _codeDialog.update {
                    it?.copy(busy = false, error = "Dieser Code ist ungültig oder wurde schon benutzt.")
                }
                is ActionResult.LockedOut -> _codeDialog.update {
                    it?.copy(
                        busy = false,
                        error = "Zu viele Fehlversuche. Nächster Versuch ab ${formatTime(result.untilEpochMs)}.",
                    )
                }
                else -> {
                    _codeDialog.value = null
                    report(dialog.action, result)
                }
            }
        }
    }

    fun dismissCodeDialog() {
        if (_codeDialog.value?.busy == true) return
        _codeDialog.value = null
    }

    private suspend fun perform(action: CodeAction, code: String): ActionResult = when (action) {
        is CodeAction.Pause -> manager.startPause(code, action.durationMs)
        CodeAction.RequestRemoval -> manager.requestRemoval(code)
        CodeAction.ConfirmRemoval -> manager.confirmRemoval(code)
        CodeAction.RegenerateCodes -> {
            val (result, codes) = manager.regenerateCodes(code)
            if (codes != null) _newCodes.value = codes
            result
        }
        is CodeAction.RemoveDomain -> manager.removeDomain(action.domain, code)
        is CodeAction.RemoveUrlPattern -> manager.removeUrlPattern(action.pattern, code)
        CodeAction.SafeSearchOff -> manager.setSafeSearch(false, code)
        CodeAction.YoutubeRestrictionOff -> manager.setYoutubeRestricted(false, code)
        CodeAction.AndroidAutoPauseOn -> manager.setPauseDuringAndroidAuto(true, code)
        CodeAction.DeveloperModeOn -> manager.setDeveloperMode(true, code)
    }

    private fun report(action: CodeAction, result: ActionResult) {
        _message.value = when (result) {
            is ActionResult.Done -> when (action) {
                is CodeAction.Pause -> "Pausiert für ${formatDuration(action.durationMs)}."
                CodeAction.RequestRemoval -> "Aufhebung beantragt. Bestätigen kannst du sie in 24 Stunden."
                CodeAction.ConfirmRemoval -> "Der Schutz ist aufgehoben."
                else -> "Erledigt."
            } + codesLeftHint(result.remainingCodes, action)
            is ActionResult.TooEarly -> "Noch nicht möglich, erst ab ${formatTime(result.effectiveAtEpochMs)}."
            ActionResult.AlreadyPending -> "Die Aufhebung ist bereits beantragt."
            ActionResult.NothingPending -> "Es ist nichts beantragt."
            ActionResult.NotSetUp -> "Es sind noch keine Notfallcodes eingerichtet."
            ActionResult.CodeRequired, ActionResult.WrongCode, is ActionResult.LockedOut -> null
        }
    }

    private fun codesLeftHint(remaining: Int, action: CodeAction): String = when {
        action is CodeAction.RegenerateCodes -> ""
        action is CodeAction.ConfirmRemoval -> ""
        remaining <= LOW_CODES_WARNING -> " Nur noch $remaining Codes übrig."
        else -> ""
    }

    private fun launchAndReport(block: suspend () -> ActionResult) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val TICK_MS = 15_000L
        const val LOW_CODES_WARNING = 3
    }
}

fun formatTime(epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMs))

fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes < 60 -> "$minutes Minuten"
        minutes % 60 == 0L -> if (minutes == 60L) "1 Stunde" else "${minutes / 60} Stunden"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

/** Verbleibende Zeit als "3 h 12 min" bzw. "12 min". */
fun formatRemaining(untilMs: Long, nowMs: Long): String {
    val minutes = ((untilMs - nowMs).coerceAtLeast(0) + 59_999) / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}
