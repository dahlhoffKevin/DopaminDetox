package com.dopamindetox.feature.cooldown.scheduler

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dopamindetox.feature.cooldown.domain.CooldownScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkManager-Backed-Implementierung von [CooldownScheduler].
 *
 * Schedule-Strategie:
 *  - Ein OneTimeWorkRequest pro Pending mit `setInitialDelay(effectiveAt - now)`.
 *  - `uniqueWork(uniqueName, REPLACE)` mit `cooldown_<pendingId>` als Name,
 *    damit ein zweiter [schedule]-Aufruf den vorherigen Worker ersetzt
 *    (z.B. nach Reboot-Reschedule).
 *  - Negative Delays werden auf 0 geclampt → der Worker läuft sofort, was
 *    okay ist, weil [CooldownReConfirmWorker.doWork] selbst prüft, ob die
 *    Zeit erreicht ist.
 *
 * Wartungs-Worker:
 *  - [ensureExpirationWorkerEnqueued] meldet einen 24h-PeriodicWorkRequest
 *    an (KEEP-Policy, damit App-Restart ihn nicht resettet).
 *  - Aufruf passiert beim App-Start aus [com.dopamindetox.app.DopaminDetoxApp]
 *    (Task #39).
 */
@Singleton
class WorkManagerCooldownScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : CooldownScheduler {

    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    override fun schedule(pendingId: Long, effectiveAtMillis: Long) {
        val delayMs = (effectiveAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<CooldownReConfirmWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(CooldownReConfirmWorker.KEY_PENDING_ID to pendingId))
            .addTag(TAG_RECONFIRM)
            .build()
        workManager.enqueueUniqueWork(
            uniqueName(pendingId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancel(pendingId: Long) {
        workManager.cancelUniqueWork(uniqueName(pendingId))
    }

    /**
     * Registriert den 24h-Expiration-Worker, falls noch nicht laufend.
     * Idempotent — KEEP-Policy verhindert Duplikate.
     */
    fun ensureExpirationWorkerEnqueued() {
        val request = PeriodicWorkRequestBuilder<CooldownExpirationWorker>(
            EXPIRATION_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .addTag(TAG_EXPIRATION)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_NAME_EXPIRATION,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private fun uniqueName(pendingId: Long): String = "cooldown_$pendingId"

    private companion object {
        const val TAG_RECONFIRM: String = "cooldown_reconfirm"
        const val TAG_EXPIRATION: String = "cooldown_expiration"
        const val UNIQUE_NAME_EXPIRATION: String = "cooldown_expiration_periodic"
        const val EXPIRATION_INTERVAL_HOURS: Long = 24
    }
}
