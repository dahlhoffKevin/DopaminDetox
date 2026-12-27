package com.dopamindetox.feature.lockdown

import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.core.data.security.CodeCheck
import com.dopamindetox.core.data.security.EmergencyCodeStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Einziger Weg, den Schutz zu ändern.
 *
 * Regel: **Verschärfen geht immer sofort und ohne Code.** Alles, was den
 * Schutz aufweicht, braucht einen Notfallcode der Vertrauensperson:
 *
 *  | Aktion                                   | Code | Wirkung            |
 *  |------------------------------------------|------|--------------------|
 *  | Domain / URL-Muster hinzufügen           | nein | sofort             |
 *  | Eintrag in den ersten 10 Min. entfernen  | nein | sofort (Tippfehler)|
 *  | Eintrag später entfernen                 | ja   | sofort             |
 *  | SafeSearch / YouTube-Modus ausschalten   | ja   | sofort             |
 *  | Android-Auto-Pause einschalten           | ja   | sofort             |
 *  | Entwicklermodus (ADB) einschalten        | ja   | sofort, dauerhaft  |
 *  | Pause (15 Min bis 4 h)                   | ja   | sofort             |
 *  | Pause vorzeitig beenden                  | nein | sofort             |
 *  | Komplett aufheben                        | ja   | Antrag, 24 h warten,|
 *  |                                          | ja   | dann bestätigen    |
 *  | Neue Codes erzeugen                      | ja   | sofort             |
 *
 * Die Prüfung passiert hier und nicht in der UI, damit es keinen Weg an
 * den Codes vorbei gibt.
 */
@Singleton
class ProtectionManager @Inject constructor(
    private val codes: EmergencyCodeStore,
    private val settingsRepository: SettingsRepository,
    enforcer: DevicePolicyEnforcer,
) {

    /**
     * Wartezeit bis zur Bestätigung der Aufhebung. Im Debug-Build nur
     * 2 Minuten, damit sich der komplette Ausstieg im Probelauf testen lässt.
     */
    val removalDelayMs: Long = if (enforcer.isTestBuild) TEST_REMOVAL_DELAY_MS else REMOVAL_DELAY_MS

    private suspend fun current(): AppSettings = settingsRepository.settings.first()

    // --- Einrichtung --------------------------------------------------------

    fun codesSetUp(): Boolean = codes.isSetUp()

    fun remainingCodes(): Int = codes.remainingCodes()

    fun codeLockoutUntil(): Long = codes.lockedUntilEpochMs()

    /** Nur für die Ersteinrichtung, solange noch keine Codes existieren. */
    suspend fun generateInitialCodes(): List<String>? {
        if (codes.isSetUp() && current().setupCompleted) return null
        return codes.generateNewCodes()
    }

    suspend fun completeSetup() = settingsRepository.completeSetup()

    // --- Pause --------------------------------------------------------------

    suspend fun startPause(code: String, durationMs: Long): ActionResult {
        require(durationMs in PAUSE_DURATIONS_MS) { "Ungültige Pausendauer" }
        return withCode(code) {
            settingsRepository.setPauseUntil(System.currentTimeMillis() + durationMs)
        }
    }

    suspend fun endPauseNow() {
        settingsRepository.setPauseUntil(0L)
    }

    // --- Vollständige Aufhebung --------------------------------------------

    suspend fun requestRemoval(code: String): ActionResult {
        if (current().isRemovalPending()) return ActionResult.AlreadyPending
        return withCode(code) {
            settingsRepository.setRemovalEffectiveAt(System.currentTimeMillis() + removalDelayMs)
        }
    }

    suspend fun cancelRemoval() {
        settingsRepository.setRemovalEffectiveAt(0L)
    }

    suspend fun confirmRemoval(code: String): ActionResult {
        val settings = current()
        if (!settings.isRemovalPending()) return ActionResult.NothingPending
        if (System.currentTimeMillis() < settings.removalEffectiveAtEpochMs) {
            // Vor Ablauf der Wartezeit keinen Code verbrauchen.
            return ActionResult.TooEarly(settings.removalEffectiveAtEpochMs)
        }
        return withCode(code) { settingsRepository.markProtectionRemoved() }
    }

    // --- Neue Codes ---------------------------------------------------------

    suspend fun regenerateCodes(code: String): Pair<ActionResult, List<String>?> {
        val result = withCode(code) { }
        if (result !is ActionResult.Done) return result to null
        return result to codes.generateNewCodes()
    }

    // --- Sperrlisten ----------------------------------------------------------

    suspend fun addDomain(domain: String) =
        settingsRepository.addCustomDomain(domain, System.currentTimeMillis())

    suspend fun removeDomain(domain: String, code: String?): ActionResult {
        val addedAt = current().customBlockedDomains[domain] ?: return ActionResult.NothingPending
        return freeOrWithCode(addedAt, code) { settingsRepository.removeCustomDomain(domain) }
    }

    suspend fun addUrlPattern(pattern: String) =
        settingsRepository.addUrlPattern(pattern, System.currentTimeMillis())

    suspend fun removeUrlPattern(pattern: String, code: String?): ActionResult {
        val addedAt = current().blockedUrlPatterns[pattern] ?: return ActionResult.NothingPending
        return freeOrWithCode(addedAt, code) { settingsRepository.removeUrlPattern(pattern) }
    }

    // --- Schalter -----------------------------------------------------------

    suspend fun setSafeSearch(enabled: Boolean, code: String?): ActionResult =
        if (enabled) done { settingsRepository.setSafeSearchEnforced(true) }
        else withOptionalCode(code) { settingsRepository.setSafeSearchEnforced(false) }

    suspend fun setYoutubeRestricted(enabled: Boolean, code: String?): ActionResult =
        if (enabled) done { settingsRepository.setYoutubeRestricted(true) }
        else withOptionalCode(code) { settingsRepository.setYoutubeRestricted(false) }

    suspend fun setPauseDuringAndroidAuto(enabled: Boolean, code: String?): ActionResult =
        if (!enabled) done { settingsRepository.setPauseDuringAndroidAuto(false) }
        else withOptionalCode(code) { settingsRepository.setPauseDuringAndroidAuto(true) }

    suspend fun setDeveloperMode(enabled: Boolean, code: String?): ActionResult =
        if (!enabled) done { settingsRepository.setDeveloperMode(false) }
        else withOptionalCode(code) { settingsRepository.setDeveloperMode(true) }

    // --- internals ---------------------------------------------------------

    private suspend fun freeOrWithCode(
        addedAt: Long,
        code: String?,
        action: suspend () -> Unit,
    ): ActionResult =
        if (isInUndoWindow(addedAt)) done(action) else withOptionalCode(code, action)

    private suspend fun withOptionalCode(code: String?, action: suspend () -> Unit): ActionResult =
        if (code == null) ActionResult.CodeRequired else withCode(code, action)

    private suspend fun done(action: suspend () -> Unit): ActionResult {
        action()
        return ActionResult.Done(remainingCodes = codes.remainingCodes())
    }

    private suspend fun withCode(code: String, action: suspend () -> Unit): ActionResult =
        when (val check = codes.consume(code)) {
            is CodeCheck.Accepted -> {
                action()
                ActionResult.Done(remainingCodes = check.remaining)
            }
            CodeCheck.Wrong -> ActionResult.WrongCode
            is CodeCheck.LockedOut -> ActionResult.LockedOut(check.untilEpochMs)
            CodeCheck.NotSetUp -> ActionResult.NotSetUp
        }

    companion object {
        /** 24 Stunden zwischen Antrag und Bestätigung der vollständigen Aufhebung. */
        const val REMOVAL_DELAY_MS: Long = 24L * 60 * 60 * 1000
        private const val TEST_REMOVAL_DELAY_MS: Long = 2L * 60 * 1000

        val PAUSE_DURATIONS_MS: List<Long> = listOf(
            15L * 60 * 1000,
            60L * 60 * 1000,
            4L * 60 * 60 * 1000,
        )

        fun isInUndoWindow(addedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
            nowMs - addedAtMs in 0..AppSettings.UNDO_WINDOW_MS
    }
}

sealed interface ActionResult {
    data class Done(val remainingCodes: Int) : ActionResult
    data object CodeRequired : ActionResult
    data object WrongCode : ActionResult
    data class LockedOut(val untilEpochMs: Long) : ActionResult
    data object NotSetUp : ActionResult
    data class TooEarly(val effectiveAtEpochMs: Long) : ActionResult
    data object NothingPending : ActionResult
    data object AlreadyPending : ActionResult
}
