package com.dopamindetox.app

import android.content.Context
import androidx.car.app.connection.CarConnection
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.feature.filter.FilterController
import com.dopamindetox.feature.lockdown.DevicePolicyEnforcer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Entscheidet, in welchem Zustand der Schutz gerade sein muss, und setzt
 * ihn über [DevicePolicyEnforcer] und [FilterController] um.
 *
 *  - Aufgehoben → alle Richtlinien weg, Device Owner abgegeben, Filter aus.
 *  - Einrichtung nicht abgeschlossen → nichts erzwingen.
 *  - Pause (per Notfallcode) oder Android-Auto-Pause → Always-on-VPN frei,
 *    Filter aus, alle anderen Sperren bleiben.
 *  - Sonst → Filter an, Always-on-VPN, alle Sperren.
 *
 * Läuft bei jeder Einstellungsänderung, beim Ende einer Pause (Timer im
 * Prozess plus WorkManager als Absicherung, falls der Prozess stirbt) und
 * bei jedem App-Start.
 */
@Singleton
class ProtectionCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val enforcer: DevicePolicyEnforcer,
    private val filter: FilterController,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    @Volatile
    private var started = false

    private val _carProjection = MutableStateFlow(false)

    /** `true`, solange das Handy per Android Auto mit einem Auto verbunden ist. */
    val carProjection: StateFlow<Boolean> = _carProjection.asStateFlow()

    fun start() {
        if (started) return
        started = true
        observeCarConnection()
        scope.launch {
            combine(settingsRepository.settings, _carProjection) { settings, car -> settings to car }
                .collectLatest { (settings, car) ->
                    while (true) {
                        reconcile(settings, car)
                        schedule(settings)
                        val wait = settings.pauseUntilEpochMs - System.currentTimeMillis()
                        if (wait <= 0) break
                        delay(wait + 1_000)
                    }
                }
        }
    }

    /** Für den [ReconcileWorker]: aktuellen Zustand einmal neu anwenden. */
    suspend fun reconcileNow(): AppSettings {
        val settings = settingsRepository.settings.first()
        reconcile(settings, _carProjection.value)
        return settings
    }

    private suspend fun reconcile(settings: AppSettings, car: Boolean) = mutex.withLock {
        val now = System.currentTimeMillis()
        when {
            settings.protectionRemoved -> {
                enforcer.removeAll()
                filter.setRunning(false)
            }
            !settings.setupCompleted || !settings.filterEnabled -> filter.setRunning(false)
            settings.isPaused(now) || (settings.pauseDuringAndroidAuto && car) -> {
                // Reihenfolge: erst Always-on lösen, dann VPN stoppen, sonst
                // hätte das Handy kurz gar kein Netz.
                enforcer.apply(DevicePolicyEnforcer.Mode.PAUSED, settings)
                filter.setRunning(false)
            }
            else -> {
                filter.setRunning(true)
                enforcer.apply(DevicePolicyEnforcer.Mode.ENFORCED, settings)
            }
        }
    }

    /** WorkManager-Absicherung für Pausen-Ende und "Aufhebung bestätigbar". */
    private fun schedule(settings: AppSettings) {
        val workManager = WorkManager.getInstance(context)
        val now = System.currentTimeMillis()

        if (settings.pauseUntilEpochMs > now) {
            enqueue(workManager, WORK_PAUSE_END, settings.pauseUntilEpochMs - now, notifyRemoval = false)
        } else {
            workManager.cancelUniqueWork(WORK_PAUSE_END)
        }

        if (settings.isRemovalPending() && settings.removalEffectiveAtEpochMs > now) {
            enqueue(workManager, WORK_REMOVAL_READY, settings.removalEffectiveAtEpochMs - now, notifyRemoval = true)
        } else if (!settings.isRemovalPending()) {
            workManager.cancelUniqueWork(WORK_REMOVAL_READY)
        }
    }

    private fun enqueue(workManager: WorkManager, name: String, delayMs: Long, notifyRemoval: Boolean) {
        val request = OneTimeWorkRequestBuilder<ReconcileWorker>()
            .setInitialDelay(delayMs + 1_000, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReconcileWorker.KEY_NOTIFY_REMOVAL to notifyRemoval))
            .build()
        workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    private fun observeCarConnection() {
        scope.launch(Dispatchers.Main) {
            runCatching {
                CarConnection(context).type.observeForever { type ->
                    _carProjection.value = type == CarConnection.CONNECTION_TYPE_PROJECTION
                }
            }
        }
    }

    private companion object {
        const val WORK_PAUSE_END = "protection_pause_end"
        const val WORK_REMOVAL_READY = "protection_removal_ready"
    }
}
