package com.dopamindetox.feature.blocking.accessibility

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.content.getSystemService

/**
 * Notification-Channel für den Phase-5-Accessibility-Schutz.
 *
 * Nur ein Channel: [CHANNEL_ID_GATE], HIGH-Importance, mit Sound +
 * Vibration. Wird gepostet, wenn der [AccessibilityProtectionController]
 * feststellt, dass Accessibility runtergegangen ist (transition:
 * enabled→disabled). Der User soll das **sofort** sehen — sonst hat ein
 * Force-Stop des Service zur Folge, dass der ganze Blocker tot ist, ohne
 * dass irgendwo eine Spur davon zu sehen wäre.
 *
 * **Phase-5.5-Update:** Plus periodische Annoyance-Notification (alle 5
 * Min, solange Accessibility off bleibt). Damit Heads-Up + Sound jedes
 * Mal frisch triggern, postet der Controller die Notification mit
 * Cancel+Notify-Trick neu.
 *
 * **Phase-5.6-Update (2026-05-19, on-device Befund: erste Iteration
 * blieb stumm):** Channel-ID bumpen auf `_v3`, weil Android Channel-
 * Settings nach erstem createNotificationChannel einfriert. Drei
 * Änderungen gegenüber `_v2`:
 *
 *  1. **AudioAttributes auf USAGE_ALARM** (vorher USAGE_NOTIFICATION).
 *     Der Sound läuft dadurch auf dem Alarm-Stream (Volume-Slider
 *     "Alarm"), nicht auf dem Notification-Stream. Der Alarm-Stream
 *     ist auf Pixel-/Stock-Android **immer hörbar**, auch wenn der
 *     User per Side-Button auf Vibrate/Silent stellt (anders als
 *     Notification-Stream). Das ist exakt der Use-Case: der Wecker-
 *     ähnliche "Schutz ist aus"-Klang muss sich nicht von einer Geste
 *     stummschalten lassen.
 *
 *  2. **setBypassDnd(true).** Verlangt clientseitig die Permission
 *     `ACCESS_NOTIFICATION_POLICY`, ohne die wird der Call entweder
 *     silently ignoriert oder wirft (auf manchen ROMs). Wir setzen das
 *     trotzdem, damit es bei eigenhändig erteilter Permission greift —
 *     der erste DND-Bypass-Trigger wird der User-Beweis sein, dass die
 *     Permission gewährt werden muss. Geht ohne Permission trotzdem
 *     weiter, dann eben mit DND-suppress in DND-Window.
 *
 *  3. **Beschreibung präziser:** Verweist auf Alarm-Sound + DND-Bypass,
 *     damit der User in den System-Notification-Settings versteht, was
 *     er erlaubt.
 *
 * **Channel-ID-Bump auf `_v3`:** Identische Mechanik wie der `_v2`-Bump:
 * Channel-Settings sind nach dem ersten `createNotificationChannel`
 * eingefroren. Wir legen einen frischen Channel an und löschen die
 * Vorgänger explizit, damit der User in den App-Notification-Settings
 * keine drei "Accessibility-Schutz"-Einträge sieht. Wenn Phase 6 nochmal
 * Channel-Settings ändert, dann auf `_v4`.
 *
 * Register-Aufruf passiert in [com.dopamindetox.app.DopaminDetoxApp.onCreate].
 * Wird der Channel erst beim Posten der ersten Notification angelegt, dann
 * verpassen wir auf Android 8+ den allerersten Trigger — und das wäre genau
 * der wichtige, weil er meistens kurz nach der App-Installation kommt, bevor
 * der User ein Setup-Häkchen gesetzt hat.
 */
object AccessibilityNotificationChannels {

    /** Aktive Channel-ID. Bei Settings-Änderungen Suffix bumpen, nicht in-place ändern. */
    const val CHANNEL_ID_GATE: String = "accessibility_gate_v3"

    /** Vorherige Channel-ID(s), die beim Register gelöscht werden. */
    private val LEGACY_CHANNEL_IDS = listOf(
        "accessibility_gate",
        "accessibility_gate_v2",
    )

    fun register(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return

        // Alte Channel-Versionen wegräumen, damit der User in den
        // System-Notification-Settings kein Duplikat sieht.
        LEGACY_CHANNEL_IDS.forEach { legacyId ->
            runCatching { manager.deleteNotificationChannel(legacyId) }
        }

        if (manager.getNotificationChannel(CHANNEL_ID_GATE) != null) return

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        // USAGE_ALARM routet den Sound auf den Alarm-Stream, der nicht
        // durch das Notification-Volume oder Vibrate-Mode stummgeschaltet
        // wird. CONTENT_TYPE_SONIFICATION ist die Hint-Klassifikation für
        // "kurzer Klingelton, kein Music/Speech" — Android nutzt das für
        // Routing-Entscheidungen (Bluetooth-Headset etc.).
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val gateChannel = NotificationChannel(
            CHANNEL_ID_GATE,
            "Accessibility-Schutz",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description =
                "Warnung wenn der Accessibility-Service deaktiviert ist — dann läuft kein Blocker mehr. " +
                    "Klingelt alle 5 Minuten auf Alarm-Lautstärke (auch in Silent/DND), " +
                    "bis du den Schutz wieder einschaltest."
            setShowBadge(true)
            setSound(soundUri, audioAttributes)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 400)
            enableLights(true)
            // Bypass Do-Not-Disturb. Braucht ACCESS_NOTIFICATION_POLICY-
            // Permission vom User, sonst silently ignored. runCatching
            // gegen SecurityException-Edge-Cases auf einzelnen ROMs.
            runCatching { setBypassDnd(true) }
        }
        manager.createNotificationChannel(gateChannel)
    }
}
