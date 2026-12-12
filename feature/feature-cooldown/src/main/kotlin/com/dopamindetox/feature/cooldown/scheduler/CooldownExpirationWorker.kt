package com.dopamindetox.feature.cooldown.scheduler

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Täglicher Wartungs-Worker, der alle Pendings ≥ 7 Tage ohne Re-Confirm
 * automatisch auf CANCELLED setzt.
 *
 * Wird vom [WorkManagerCooldownScheduler] als
 * `PeriodicWorkRequest` mit 24h-Intervall registriert (siehe
 * [WorkManagerCooldownScheduler.ensureExpirationWorkerEnqueued]).
 *
 * Bewusst minimaler Worker — delegiert komplett an [CooldownManager.expireStale],
 * damit die Expiration-Policy an einer Stelle steht.
 */
@HiltWorker
class CooldownExpirationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val cooldownManager: CooldownManager,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        cooldownManager.expireStale()
        return Result.success()
    }
}
