package com.dopamindetox.feature.blocking.accessibility

import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.dopamindetox.feature.blocking.AppMonitorService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Beobachtet, ob der DopaminDetox-AccessibilityService gerade in den System-
 * Einstellungen eingeschaltet ist.
 *
 * Quelle der Wahrheit: `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`. Das
 * ist ein `:`-separierter String aus ComponentNames. Wir vergleichen darauf,
 * ob unser [AppMonitorService] drin steht — die alternative, in einem
 * `AccessibilityService.onServiceConnected()` ein In-Memory-Flag zu setzen,
 * funktioniert nicht: wenn der Service nie verbunden wurde (Erst-Install)
 * oder vom User abgeschaltet wird, kriegen wir nie einen Callback, also auch
 * keinen "ist jetzt aus"-Trigger.
 *
 * Reaktive Updates kommen über einen [ContentObserver] auf die Settings-URI.
 * Das funktioniert auf allen getesteten Androiden — wenn ein OEM den
 * Observer mal nicht feuert, fängt der periodische Re-Check im
 * [AccessibilityProtectionController] das auf.
 *
 * Idempotent: [start] kann mehrfach aufgerufen werden, wir registrieren den
 * Observer nur einmal. Geschrieben für genau eine Lifetime — wir stoppen
 * nicht, weil der Process-Scope = Watchdog-Scope.
 */
@Singleton
class AccessibilityWatchdog @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val _isAccessibilityEnabled = MutableStateFlow(false)
    val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

    @Volatile
    private var started: Boolean = false

    /**
     * Registriert den ContentObserver einmalig und schiebt direkt den
     * Initialwert in den StateFlow. Beobachter, die danach collecten,
     * bekommen sofort den korrekten aktuellen Wert.
     */
    fun start() {
        if (started) return
        started = true

        // Initialwert lesen — wir wollen, dass der Controller schon bei
        // Boot weiß, in welchem Zustand wir sind.
        _isAccessibilityEnabled.value = readEnabled()

        // ContentObserver auf Main-Looper. Die Settings-URI ändert sich
        // selten, der Handler-Thread ist irrelevant; Main ist am
        // einfachsten und macht keinen Stress mit Lifecycle.
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                _isAccessibilityEnabled.value = readEnabled()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                /* notifyForDescendants = */ false,
                observer,
            )
        }.onFailure { Log.w(TAG, "Could not register accessibility-settings observer", it) }
    }

    /**
     * Defensiver manueller Re-Check. Wird vom Controller periodisch
     * aufgerufen, falls der ContentObserver auf exotischen OEM-ROMs
     * nicht feuert. Auch nützlich für Cold-Start-Catch-up und nach
     * onResume der MainActivity.
     */
    fun recheck() {
        _isAccessibilityEnabled.value = readEnabled()
    }

    private fun readEnabled(): Boolean {
        val raw = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        if (raw.isEmpty()) return false

        val ourComponent = ComponentName(context, AppMonitorService::class.java)
        val ourFlat = ourComponent.flattenToString()
        val ourShort = ourComponent.flattenToShortString()

        // ENABLED_ACCESSIBILITY_SERVICES = "<pkg>/<class>:<pkg>/<class>:..."
        // Wir prüfen sowohl flattenToString (mit vollem Klassennamen) als auch
        // flattenToShortString (kann führenden `.` haben), weil unterschiedliche
        // Androiden hier inkonsistent sind.
        return raw.split(':').any { entry ->
            val trimmed = entry.trim()
            trimmed.equals(ourFlat, ignoreCase = true) ||
                trimmed.equals(ourShort, ignoreCase = true)
        }
    }

    private companion object {
        private const val TAG = "AccessibilityWatchdog"
    }
}
