package com.dopamindetox.feature.blocking

import com.dopamindetox.core.data.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Hält die kurzlebigen "ich darf gerade rein"-Tokens, die der Nutzer durch
 * Lösen einer Challenge bekommt.
 *
 * In-Memory: Phase 2A persistiert Grants bewusst NICHT. DESIGN §9.2 sagt:
 * Grants sind vergänglich. Ein Service-Restart soll alle Grants wegwerfen —
 * sonst ist das ein Bypass-Pfad ("App killen, neu öffnen, Grant noch da").
 *
 * Phase 2B/Phase 6 wird per-App-Grant-Dauer aus [BlockedAppEntity]
 * berücksichtigen. Phase 2A nutzt den globalen Default aus
 * [SettingsRepository].
 */
@Singleton
class AccessGrantStore @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {

    private val grants = mutableMapOf<String, Long>()
    private val lock = Any()

    private val _activeGrantsCount = MutableStateFlow(0)
    val activeGrantsCount: StateFlow<Int> = _activeGrantsCount.asStateFlow()

    // Eigener Scope, weil [Singleton] kein Lifecycle hat. Lebt so lange
    // wie der Process — beim Service-Kill stirbt er mit. Genau richtig.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var currentGrantDurationMs: Long = DEFAULT_GRANT_MS

    init {
        scope.launch {
            settingsRepository.observeSettings().collect { settings ->
                currentGrantDurationMs = settings.grantDurationSecondsDefault * 1000L
            }
        }
    }

    /** Stellt einen Grant für [pkg] aus. Wenn [durationMs] null, wird der aktuelle Default verwendet. */
    fun grant(pkg: String, durationMs: Long? = null) {
        val effective = durationMs ?: currentGrantDurationMs
        synchronized(lock) {
            grants[pkg] = System.currentTimeMillis() + effective
            _activeGrantsCount.value = grants.size
        }
    }

    fun hasActiveGrant(pkg: String): Boolean {
        synchronized(lock) {
            val until = grants[pkg] ?: return false
            if (System.currentTimeMillis() < until) return true
            grants.remove(pkg)
            _activeGrantsCount.value = grants.size
            return false
        }
    }

    fun revoke(pkg: String) {
        synchronized(lock) {
            if (grants.remove(pkg) != null) {
                _activeGrantsCount.value = grants.size
            }
        }
    }

    fun revokeAll() {
        synchronized(lock) {
            grants.clear()
            _activeGrantsCount.value = 0
        }
    }

    companion object {
        /** Fallback-Default, falls Settings noch nicht geladen sind (5min). */
        const val DEFAULT_GRANT_MS: Long = 5 * 60 * 1000L

        /** Sleep-Mode-Grant-Dauer (2min, siehe DESIGN.md §6.8). Phase 2B aktiv. */
        const val SLEEP_GRANT_MS: Long = 2 * 60 * 1000L
    }
}
