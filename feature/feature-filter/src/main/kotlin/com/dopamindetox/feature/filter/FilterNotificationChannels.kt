package com.dopamindetox.feature.filter

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService

/** Notification-Channels des Filters. Wird in `DopaminDetoxApp.onCreate` registriert. */
object FilterNotificationChannels {

    const val CHANNEL_ID_FOREGROUND: String = "filter_foreground"
    const val CHANNEL_ID_STATUS: String = "filter_status"

    fun register(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID_FOREGROUND,
                "Inhaltsfilter läuft",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Dauerhafte Anzeige, dass der Inhaltsfilter aktiv ist."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID_STATUS,
                "Inhaltsfilter-Status",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Warnung, wenn der Inhaltsfilter nicht laufen kann."
                setShowBadge(true)
            },
        )
    }
}
