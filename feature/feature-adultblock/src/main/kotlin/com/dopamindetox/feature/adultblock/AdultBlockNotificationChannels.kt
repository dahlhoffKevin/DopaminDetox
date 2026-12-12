package com.dopamindetox.feature.adultblock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService

/**
 * Notification-Channels für den Adult-DNS-Block.
 *
 * Drei Channels:
 *  - [CHANNEL_ID_FOREGROUND] — persistente Foreground-Notification, solange
 *    der VpnService läuft. Importance LOW: soll nicht stören, nur als
 *    sichtbares Anzeichen "Adult-Block ist scharf".
 *  - [CHANNEL_ID_WATCHDOG] — Heads-up wenn der Service zu oft crasht und
 *    der [AdultBlockController]-Watchdog abschaltet. Importance HIGH, weil
 *    "Adult-Block ist gerade nicht aktiv" eine wichtige Information ist.
 *  - [CHANNEL_ID_PERMISSION_LOST] (Phase 4d) — Heads-up wenn der User in
 *    den System-Settings die VPN-Permission entzogen oder den VPN-Toggle
 *    umgelegt hat. Importance HIGH mit Vibration, ongoing-Flag, damit der
 *    User merkt: "Adult-Block ist gerade NICHT aktiv, obwohl der Intent-
 *    Toggle in der App noch auf an steht". Vor Phase 4d war dieser
 *    State-Desync unsichtbar — Adult-Block lief still ins Leere, und der
 *    User merkte es erst, wenn er gezielt eine geblockte Domain ansurfte.
 *
 * Alle Channels werden beim App-Start aus DopaminDetoxApp.onCreate
 * registriert — die Foreground-Notification kann sonst nicht gepostet
 * werden, und auf Android 8+ ist das ohne Channel ein stiller No-Op.
 */
object AdultBlockNotificationChannels {

    const val CHANNEL_ID_FOREGROUND: String = "adultblock_foreground"
    const val CHANNEL_ID_WATCHDOG: String = "adultblock_watchdog"
    const val CHANNEL_ID_PERMISSION_LOST: String = "adultblock_permission_lost"
    const val CHANNEL_ID_AA_PAUSED: String = "adultblock_aa_paused"

    fun register(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return

        if (manager.getNotificationChannel(CHANNEL_ID_FOREGROUND) == null) {
            val foregroundChannel = NotificationChannel(
                CHANNEL_ID_FOREGROUND,
                "Adult-Block läuft",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Sichtbares Anzeichen, dass der DNS-Sinkhole aktiv ist."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            manager.createNotificationChannel(foregroundChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_WATCHDOG) == null) {
            val watchdogChannel = NotificationChannel(
                CHANNEL_ID_WATCHDOG,
                "Adult-Block Watchdog",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Warnung, wenn der Adult-Block wegen wiederholter Fehler abschaltet."
                setShowBadge(true)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            manager.createNotificationChannel(watchdogChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_PERMISSION_LOST) == null) {
            val permissionLostChannel = NotificationChannel(
                CHANNEL_ID_PERMISSION_LOST,
                "Adult-Block VPN-Verbindung verloren",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Warnung, wenn die VPN-Permission entzogen wurde und " +
                    "der Adult-Block dadurch inaktiv ist. Erscheint solange der " +
                    "Intent-Toggle in der App auf an steht, der VPN-Service aber " +
                    "nicht verbunden ist."
                setShowBadge(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 300L, 200L, 300L)
                enableLights(true)
            }
            manager.createNotificationChannel(permissionLostChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_AA_PAUSED) == null) {
            val aaPausedChannel = NotificationChannel(
                CHANNEL_ID_AA_PAUSED,
                "Adult-Block für Android Auto pausiert",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Hinweis, wenn der VPN während einer Android-Auto-" +
                    "Session automatisch pausiert wird. AA hat eine harte " +
                    "VPN-Detection und verweigert sonst den Connect. Wird " +
                    "automatisch wieder aktiviert, sobald AA endet."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            manager.createNotificationChannel(aaPausedChannel)
        }
    }
}
