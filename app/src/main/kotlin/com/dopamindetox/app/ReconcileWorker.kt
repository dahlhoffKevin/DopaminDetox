package com.dopamindetox.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Läuft zu einem geplanten Zeitpunkt (Ende einer Pause, Ablauf der
 * 24-Stunden-Wartezeit) und wendet den Schutzzustand neu an. Absicherung
 * für den Fall, dass der Prozess in der Zwischenzeit beendet wurde.
 */
@HiltWorker
class ReconcileWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: ProtectionCoordinator,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = coordinator.reconcileNow()
        val removalReady = settings.isRemovalPending() &&
            System.currentTimeMillis() >= settings.removalEffectiveAtEpochMs
        if (inputData.getBoolean(KEY_NOTIFY_REMOVAL, false) && removalReady) {
            postRemovalReadyNotification(applicationContext)
        }
        return Result.success()
    }

    companion object {
        const val KEY_NOTIFY_REMOVAL = "notify_removal"
        const val CHANNEL_ID = "protection_status"
        private const val NOTIFICATION_ID = 0xADC1

        fun registerChannel(context: Context) {
            context.getSystemService<NotificationManager>()?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Schutz", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Hinweise zur Wartezeit einer beantragten Aufhebung."
                },
            )
        }

        private fun postRemovalReadyNotification(context: Context) {
            val manager = context.getSystemService<NotificationManager>() ?: return
            val tap = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(
                    context, 0, it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("Wartezeit abgelaufen")
                .setContentText("Die Aufhebung des Schutzes kann jetzt mit einem zweiten Notfallcode bestätigt werden.")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setAutoCancel(true)
                .apply { tap?.let { setContentIntent(it) } }
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}
