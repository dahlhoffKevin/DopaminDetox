package com.dopamindetox.feature.cooldown.scheduler

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dopamindetox.core.data.model.PendingStatus
import com.dopamindetox.core.data.repository.PendingChangeRepository
import com.dopamindetox.feature.cooldown.notification.CooldownNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager-Worker, der bei `effectiveAt` die Re-Confirm-Notification postet.
 *
 * Wird vom [WorkManagerCooldownScheduler] mit
 * [androidx.work.OneTimeWorkRequest.Builder.setInitialDelay] geschedult.
 * WorkManager garantiert Ausführung auch nach Reboot/Doze — Belt-and-
 * Suspenders haben wir trotzdem den [com.dopamindetox.feature.cooldown.domain.CooldownManager.rescheduleAllDue]
 * Catch-up beim App-Start.
 *
 * Defensive Checks im [doWork]:
 *  - Pending existiert nicht mehr → success, kein Re-Try.
 *  - Pending nicht mehr PENDING (schon applied/cancelled) → success.
 *  - effectiveAt liegt noch in der Zukunft (Clock-Skew, Reschedule-Race) →
 *    `retry()`, damit WorkManager noch mal versucht. Das ist defensiv —
 *    in der Praxis sollte das durch die Schedule-Delay-Logik nie passieren.
 *
 * Hilt-Setup: `@HiltWorker` + `@AssistedInject`. Voraussetzung:
 * [com.dopamindetox.app.DopaminDetoxApp] implementiert `Configuration.Provider`
 * und liefert eine `HiltWorkerFactory` (siehe Task #34 im App-Modul).
 */
@HiltWorker
class CooldownReConfirmWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val pendingRepo: PendingChangeRepository,
    private val notifier: CooldownNotifier,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val pendingId = inputData.getLong(KEY_PENDING_ID, -1L)
        if (pendingId < 0) return Result.failure()

        val entity = pendingRepo.getById(pendingId) ?: return Result.success()
        if (entity.status != PendingStatus.PENDING) return Result.success()

        val now = System.currentTimeMillis()
        if (now < entity.effectiveAt) {
            // Clock-Skew oder Reschedule-Race. WorkManager probiert noch
            // einmal mit Backoff — in der Zwischenzeit hat die Differenz
            // sich erledigt.
            return Result.retry()
        }

        notifier.post(entity)
        return Result.success()
    }

    companion object {
        const val KEY_PENDING_ID: String = "pending_id"
    }
}
