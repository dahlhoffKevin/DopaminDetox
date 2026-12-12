package com.dopamindetox.feature.cooldown.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.ui.reconfirm.ReConfirmActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Baut und postet die Re-Confirm-Notification für ein fälliges Pending.
 *
 * Wird vom [com.dopamindetox.feature.cooldown.scheduler.CooldownReConfirmWorker]
 * aufgerufen, sobald `effectiveAt` erreicht ist. Tap auf die Notification
 * startet die [ReConfirmActivity] mit der `pendingId` als Extra.
 *
 * Notifications NICHT auto-cancel:
 *  - User soll mehrfach tappen können, falls er die ReConfirmActivity
 *    versehentlich schließt.
 *  - Erst nach erfolgreichem Confirm/Cancel cancelt die Activity die
 *    Notification über [cancel].
 */
@Singleton
class CooldownNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun post(entity: PendingChangeEntity) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Permission-Check ist die Aufgabe der App-Startup-Routine
            // (Task #39). Hier prüfen wir nicht aktiv — wenn es nicht
            // erlaubt ist, schluckt Android die Notification stumm. Das ist
            // akzeptabel; die Pending steht trotzdem in der Settings-UI.
        }

        val title = ChangeRequest.fromEntity(entity)?.describe()
            ?: "Beantragte Änderung bestätigen"

        val intent = Intent(context, ReConfirmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_PENDING_ID, entity.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            entity.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(
            context,
            CooldownNotificationChannels.CHANNEL_ID_RECONFIRM,
        )
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText("Zum Bestätigen tippen — Passphrase erforderlich.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(false)
            .setOngoing(false)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(notificationId(entity.id), notification)
    }

    fun cancel(pendingId: Long) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        manager.cancel(notificationId(pendingId))
    }

    private fun notificationId(pendingId: Long): Int =
        // Notification-IDs sind Int; Pending-IDs sind Long, in der Praxis
        // aber weit unter Int.MAX_VALUE. Wir akzeptieren das Risiko.
        pendingId.toInt()

    companion object {
        const val EXTRA_PENDING_ID: String = "extra_pending_id"
    }
}
