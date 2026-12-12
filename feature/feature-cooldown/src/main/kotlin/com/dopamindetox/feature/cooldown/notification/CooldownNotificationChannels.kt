package com.dopamindetox.feature.cooldown.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService

/**
 * Channel-IDs und -Registrierung für die Cooldown-Notifications.
 *
 * Wird beim App-Start aus [com.dopamindetox.app.DopaminDetoxApp.onCreate] über
 * [register] aufgerufen — der Channel muss existieren, bevor irgendein
 * Worker eine Notification postet, sonst schluckt Android die Notification
 * stumm.
 *
 * Nur ein Channel in Phase 3:
 *  - [CHANNEL_ID_RECONFIRM]: Heads-up-Notification für fällige Cooldowns.
 *    Importance HIGH, damit der User sie auch sieht, wenn das Phone im
 *    Sleep-Mode-Fenster aufwacht — aber `setSound(null)` weil keine
 *    Sound-Reize gewünscht (siehe DESIGN.md §11 "ruhige Notifications").
 */
object CooldownNotificationChannels {

    const val CHANNEL_ID_RECONFIRM: String = "cooldown_reconfirm"

    fun register(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        if (manager.getNotificationChannel(CHANNEL_ID_RECONFIRM) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID_RECONFIRM,
            "Cooldown-Bestätigungen",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Erinnerungen, wenn eine beantragte Settings-Änderung fällig ist."
            setShowBadge(true)
            // Bewusst leiser Channel — keine Töne, kein Vibrieren. Phase-3-
            // Notifications sind funktional, nicht aufmerksamkeitssuchend.
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
        }
        manager.createNotificationChannel(channel)
    }
}
