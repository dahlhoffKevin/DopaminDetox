package com.dopamindetox.feature.blocking.accessibility

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import com.dopamindetox.core.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Phase-5-Brain: orchestriert die Accessibility-Self-Defense.
 *
 * Inputs:
 *  - [AccessibilityWatchdog.isAccessibilityEnabled] — System-Setting reaktiv.
 *  - [SettingsRepository.observeSettings] → `accessibilityEverEnabled` und
 *    `accessibilityProtectionPauseUntilEpochMs`.
 *
 * Outputs:
 *  - [protectionGateActive] — `true`, wenn der Fullscreen-Gate gezeigt
 *    werden soll. Wird von [com.dopamindetox.app.AppGateViewModel] beobachtet.
 *  - HIGH-Importance-Notification via [AccessibilityNotificationChannels],
 *    sobald der Gate transient aktiv wird (false→true) — der User soll
 *    selbst dann eine Warnung kriegen, wenn er gerade nicht in der App ist.
 *
 * Side-Effects auf Settings:
 *  - Setzt `accessibilityEverEnabled = true` **genau einmal**, wenn der
 *    Watchdog erstmals ein "Accessibility ist ON" beobachtet. Das ist der
 *    Onboarding-Diskriminator (sonst würde der Gate sofort bei Erst-Start
 *    feuern, bevor der User überhaupt die Chance hatte, Accessibility zu
 *    aktivieren).
 *
 * Gate-Logik:
 *
 *   ```
 *   gate active  ⇔  accessibilityEverEnabled == true
 *                 ∧ accessibilityCurrentlyEnabled == false
 *                 ∧ now >= pauseUntilEpochMs
 *   ```
 *
 * Das `accessibilityEverEnabled`-Flag ist sticky, einmal true bleibt es
 * true (bis User App-Daten löscht — okay so, weil das auch Passphrase +
 * Pendings + Stats killt, ist also kein silenter Bypass-Pfad).
 *
 * Idempotent: [start] kann mehrfach gerufen werden; nur der erste Aufruf
 * baut den Observer-Job auf.
 *
 * **Phase-5.5-Hardening** (2026-05-19, nachdem der erste Wurf bei
 * Kevin's Self-Test nicht hart genug war — User konnte Accessibility
 * deaktivieren und das Phone normal weiter benutzen, der In-App-Gate ist
 * dann irrelevant, wenn man die App gar nicht mehr öffnet):
 *
 *  - **A: Annoyance-Loop.** Solange der Gate scharf ist, postet ein
 *    Coroutine-Loop alle 5 Min die Notification frisch via Cancel+Notify
 *    (Android suppressed sonst Heads-Up + Sound auf re-`notify()` für
 *    dieselbe ID). Damit klingelt's wirklich alle 5 Min, nicht nur einmal.
 *
 *  - **B: Re-Foreground.** Beim false→true-Übergang versuchen wir
 *    zusätzlich, die App aktiv in den Vordergrund zu schubsen via
 *    FullScreenIntent (Telefon-Lock-Screen-Override) + Direkt-Launch
 *    der MainActivity. Auf Android 10+/14 ist Background-Activity-Launch
 *    eingeschränkt; das ist daher Best-Effort. FullScreenIntent braucht
 *    USE_FULL_SCREEN_INTENT-Permission (declared im Manifest).
 *
 *  - **C: Re-aktivieren-Action.** Notification hat zwei Actions:
 *    "App öffnen" (default tap → MainActivity) und "Re-aktivieren"
 *    (springt direkt in die System-Accessibility-Settings — User
 *    muss nicht erst die App finden).
 *
 *  Was Phase 5.5 NICHT kann: den User daran hindern, Accessibility
 *  überhaupt zu deaktivieren — das ist eine OS-Capability, nicht unsere.
 *  Es kann ihn auch nicht zwingen, die App wieder zu öffnen.
 *  Wir machen es laut, sichtbar, lästig, und stellen sicher, dass der
 *  Weg zurück 1 Tap entfernt ist. Mehr ist auf consumer-Android nicht
 *  zu holen ohne Device-Admin / MDM.
 *
 * **Phase-5.6-Fix (2026-05-19, on-device kam erste Iteration stumm):**
 * Der erste Wurf hat sich beim Klingelton selbst kannibalisiert:
 *
 *  - `attemptForegroundLaunch()` schob die App in den Foreground →
 *    Android suppressed Heads-Up + Sound für Notifications der **eigenen
 *    App im Foreground** ("User sieht das Banner ja eh"). Eigentor.
 *
 *  - `setFullScreenIntent(...)` setzt auf wachem Phone die Notification
 *    statt Heads-Up direkt als App-Launch um — kein Sound, weil Android
 *    annimmt, das visuelle Banner reicht.
 *
 *  - `setOngoing(true)` auf jedem Re-Post markiert die Notification als
 *    "status update", was Re-Alert-Logik auf einigen Versionen
 *    suppressed.
 *
 * Phase-5.6-Korrektur: alle drei Mechaniken **nur bei locked Keyguard
 * aktivieren**. Auf wachem Phone bleibt's bei reinem Heads-Up + Sound +
 * Vibration über den `_v3`-Alarm-Channel — der ist auf USAGE_ALARM
 * verschaltet und klingelt zuverlässig.
 */
@Singleton
class AccessibilityProtectionController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val watchdog: AccessibilityWatchdog,
) {

    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Default + supervisor)
    private var observerJob: Job? = null
    private var rechecker: Job? = null
    private var annoyanceJob: Job? = null

    private val _protectionGateActive = MutableStateFlow(false)
    val protectionGateActive: StateFlow<Boolean> = _protectionGateActive.asStateFlow()

    @Volatile
    private var started: Boolean = false

    /** True, wenn die letzte Gate-Entscheidung von einem aktiven Pause-Fenster gedrückt wird. */
    @Volatile
    private var inPauseWindow: Boolean = false

    /** Epoch-MS, an dem der Gate zuletzt false→true geflippt ist (für "seit X Min off"). */
    @Volatile
    private var gateActivatedAtEpochMs: Long = 0L

    /**
     * Genau-einmal-Idempotent. Startet:
     *  - den [AccessibilityWatchdog] (falls noch nicht gestartet),
     *  - den Combiner-Observer, der gate-Zustand fortlaufend neu berechnet,
     *  - den 30s-Rechecker für Fallback, falls der ContentObserver mal nicht
     *    feuert (gesehen auf manchen MIUI-Varianten — kein Drama, der
     *    Rechecker holt es nach).
     */
    fun start() {
        if (started) return
        started = true

        watchdog.start()

        observerJob = scope.launch {
            combine(
                watchdog.isAccessibilityEnabled,
                settingsRepository.observeSettings(),
            ) { isEnabled, settings ->
                Triple(
                    isEnabled,
                    settings.accessibilityEverEnabled,
                    settings.accessibilityProtectionPauseUntilEpochMs,
                )
            }
                .distinctUntilChanged()
                .collect { (isEnabled, everEnabled, pauseUntil) ->
                    onTick(isEnabled, everEnabled, pauseUntil)
                }
        }

        rechecker = scope.launch {
            while (true) {
                delay(RECHECK_INTERVAL_MS)
                watchdog.recheck()
                // Auch das Pause-Fenster kann zwischen Ticks ablaufen, ohne
                // dass sich der Flow ändert (epochMs ist statisch im
                // DataStore). Wir lösen das, indem wir bei jedem Recheck
                // die letzten bekannten Inputs neu durchrechnen.
                reevaluateNow()
            }
        }
    }

    /** Aktueller Berechnungs-Snapshot — synchronen UI-Anfragen aus dem Lockscreen ausgeliefert. */
    fun isGateActiveSnapshot(): Boolean = _protectionGateActive.value

    /** Letzte bekannte "Pause-Window-aktiv"-Information. */
    fun isInPauseWindow(): Boolean = inPauseWindow

    // --- internals ---------------------------------------------------------

    private suspend fun onTick(
        isEnabled: Boolean,
        everEnabled: Boolean,
        pauseUntil: Long,
    ) {
        // Sticky-Flag setzen, sobald wir Accessibility erstmals als ON sehen.
        // Wir prüfen `!everEnabled` zuerst, um Flow-Schreib-Loops zu vermeiden.
        if (isEnabled && !everEnabled) {
            runCatching { settingsRepository.setAccessibilityEverEnabled(true) }
            // Kein return — der Observer kriegt den nächsten Emit mit
            // everEnabled=true und rechnet dann sauber durch. Hier könnten
            // wir auch direkt fortfahren, aber das wäre ein Race-Condition-
            // Magnet.
            return
        }

        val now = System.currentTimeMillis()
        val pauseActive = pauseUntil > now
        inPauseWindow = pauseActive

        val effectiveEverEnabled = everEnabled || isEnabled // siehe oben — Race-Safe
        val shouldGate = effectiveEverEnabled && !isEnabled && !pauseActive

        val wasGated = _protectionGateActive.value
        _protectionGateActive.value = shouldGate

        when {
            shouldGate && !wasGated -> onGateActivated()
            !shouldGate && wasGated -> onGateDeactivated()
        }
    }

    private fun reevaluateNow() {
        scope.launch {
            val isEnabled = watchdog.isAccessibilityEnabled.value
            val settings = settingsRepository.observeSettings().first()
            onTick(
                isEnabled = isEnabled,
                everEnabled = settings.accessibilityEverEnabled,
                pauseUntil = settings.accessibilityProtectionPauseUntilEpochMs,
            )
        }
    }

    // --- Phase 5.5: Gate-Lifecycle-Hooks -----------------------------------

    /**
     * False→True-Übergang: Alle Phase-5.5-Effekte ausspielen.
     *  - Initial-Notification mit FullScreenIntent (versucht, den
     *    Sperrbildschirm zu durchbrechen).
     *  - Annoyance-Loop starten (alle 5 Min frischer Klingel-Trigger).
     *  - Best-Effort Activity-Launch — auf neueren Android-Versionen
     *    geblockt, schadet aber nie.
     */
    private fun onGateActivated() {
        gateActivatedAtEpochMs = System.currentTimeMillis()
        val locked = isKeyguardLocked()
        runCatching { postGateNotification(elapsedMinutes = 0L, initial = true, keyguardLocked = locked) }
        // Activity-Launch nur bei locked Keyguard — auf wachem Phone würde
        // die App in den Foreground kommen und Android suppressed dann
        // Heads-Up + Sound der eigenen Notification (Eigentor aus Phase 5.5).
        if (locked) {
            runCatching { attemptForegroundLaunch() }
        }
        startAnnoyanceLoop()
    }

    /**
     * True→False-Übergang (User hat Accessibility wieder aktiviert oder
     * Pause-Fenster ist gestartet): Alles aufräumen.
     */
    private fun onGateDeactivated() {
        stopAnnoyanceLoop()
        cancelGateNotification()
        gateActivatedAtEpochMs = 0L
    }

    /**
     * Loop: alle [ANNOYANCE_INTERVAL_MS] erneut die Notification posten,
     * solange der Gate scharf bleibt. Cancel+notify weil Android sonst
     * Heads-Up + Sound auf identische re-notify()-Calls suppressed.
     *
     * Idempotent — Doppelaufrufe ersetzen den alten Job.
     */
    private fun startAnnoyanceLoop() {
        annoyanceJob?.cancel()
        annoyanceJob = scope.launch {
            while (true) {
                delay(ANNOYANCE_INTERVAL_MS)
                if (!_protectionGateActive.value) break
                val elapsedMs = System.currentTimeMillis() - gateActivatedAtEpochMs
                val elapsedMin = (elapsedMs / 60_000L).coerceAtLeast(0L)
                runCatching {
                    cancelGateNotification()
                    // Mini-Delay, damit Android den Channel-Sound-Trigger
                    // nicht mit dem alten zusammen-debounced.
                    delay(ANNOYANCE_REPOST_DEBOUNCE_MS)
                    // Race-Safety: in den 250ms könnte der User
                    // Accessibility wieder eingeschaltet haben — dann
                    // wäre eine Re-Post peinlich-spurious.
                    if (!_protectionGateActive.value) return@runCatching
                    postGateNotification(
                        elapsedMinutes = elapsedMin,
                        initial = false,
                        keyguardLocked = isKeyguardLocked(),
                    )
                }
            }
        }
    }

    private fun stopAnnoyanceLoop() {
        annoyanceJob?.cancel()
        annoyanceJob = null
    }

    // --- Phase 5.5: Notification + Activity-Launch -------------------------

    private fun postGateNotification(
        elapsedMinutes: Long,
        initial: Boolean,
        keyguardLocked: Boolean,
    ) {
        val manager = context.getSystemService<NotificationManager>() ?: return

        val openAppIntent = buildOpenAppPendingIntent()
        val openA11yIntent = buildOpenA11ySettingsPendingIntent()

        val contentText = if (elapsedMinutes <= 0L) {
            "DopaminDetox kann ohne Accessibility nichts blocken. Tippe, um den Schutz wieder zu aktivieren."
        } else {
            "Seit ca. ${elapsedMinutes} Min ohne Schutz. DopaminDetox blockt nichts, solange Accessibility aus ist."
        }

        val builder = NotificationCompat.Builder(
            context, AccessibilityNotificationChannels.CHANNEL_ID_GATE,
        )
            .setContentTitle("Accessibility-Schutz ist aus")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            // Default-Tap → App öffnen, landet auf dem Lockscreen-Branch.
            .apply { openAppIntent?.let { setContentIntent(it) } }
            // Action 1: "Re-aktivieren" → System-Accessibility-Settings.
            .addAction(
                android.R.drawable.ic_lock_lock,
                "Re-aktivieren",
                openA11yIntent,
            )
            // Action 2: "App öffnen" (explizit, falls Default-Tap unklar).
            .apply {
                openAppIntent?.let {
                    addAction(android.R.drawable.ic_menu_view, "App öffnen", it)
                }
            }

        // setOngoing(true) NUR auf den Initial-Post:
        // Phase 5.6: auf Re-Posts würde "ongoing" als status-update gewertet,
        // was Re-Alert-Sound auf einigen Versionen suppressed. Wir wollen
        // dass jeder 5-Min-Re-Post knallt — also re-Posts NICHT ongoing.
        // Initial-Post bleibt ongoing, damit der User die Notification nicht
        // wegswipen kann, ohne aktiv eine Action zu tappen.
        if (initial) {
            builder.setOngoing(true)
        }

        // FullScreenIntent NUR wenn Lock-Screen aktiv:
        // Phase 5.6: auf wachem Phone würde FullScreenIntent das Heads-Up
        // ersetzen → kein Sound. Nur am Lock-Screen ist es der erwünschte
        // Bypass-Pfad.
        if (initial && keyguardLocked && openAppIntent != null) {
            builder.setFullScreenIntent(openAppIntent, /* highPriority = */ true)
        }

        manager.notify(GATE_NOTIFICATION_ID, builder.build())
    }

    private fun isKeyguardLocked(): Boolean {
        val km = context.getSystemService<KeyguardManager>() ?: return false
        return runCatching { km.isKeyguardLocked }.getOrDefault(false)
    }

    private fun cancelGateNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        runCatching { manager.cancel(GATE_NOTIFICATION_ID) }
    }

    /**
     * Best-Effort: MainActivity direkt aus dem Hintergrund starten.
     *
     * Phase 5.6: Wird nur noch bei locked Keyguard gerufen, **nicht**
     * auf wachem Phone. Grund: auf wachem Phone würde der Launch die App
     * in den Foreground bringen, und Android suppressed dann Heads-Up +
     * Sound der eigenen Notification ("User sieht das Banner ja eh") —
     * das hat die Phase-5.5-Iteration stumm gemacht.
     *
     * Bei locked Keyguard funktioniert der Launch trotzdem oft nicht
     * direkt (Android 10+ Background-Activity-Launch-Restriktionen),
     * aber kombiniert mit setFullScreenIntent ist es der Lock-Screen-
     * Sonderpfad: System launcht die Activity selbst, sobald der
     * Keyguard entsperrt wird. Der direkt-startActivity-Call ist hier
     * eher Defensiv-Belt-And-Suspenders.
     */
    private fun attemptForegroundLaunch() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
                or Intent.FLAG_ACTIVITY_CLEAR_TOP
                or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        runCatching { context.startActivity(intent) }
    }

    private fun buildOpenAppPendingIntent(): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return null
        launch.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP,
        )
        return PendingIntent.getActivity(
            context,
            PI_REQUEST_OPEN_APP,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildOpenA11ySettingsPendingIntent(): PendingIntent {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            context,
            PI_REQUEST_OPEN_A11Y,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        /** 30s Re-Check — sicher genug für UX, niedrig genug Strom. */
        const val RECHECK_INTERVAL_MS: Long = 30L * 1000

        /** Annoyance-Intervall — Phase 5.5: alle 5 Min frisch klingeln. */
        const val ANNOYANCE_INTERVAL_MS: Long = 5L * 60 * 1000

        /**
         * Mini-Pause zwischen cancel() und re-notify() — Android debounced
         * sonst gelegentlich den Channel-Sound-Trigger, wenn der gleiche
         * notification-Id-Slot zu schnell wieder belegt wird.
         */
        const val ANNOYANCE_REPOST_DEBOUNCE_MS: Long = 250L

        /** Eindeutige ID; Phase-4-Watchdog liegt auf 0xADB2 — wir bleiben fern davon. */
        const val GATE_NOTIFICATION_ID: Int = 0xACC5

        /** Request-Codes für die PendingIntents — distinct, damit beide nebeneinander leben. */
        const val PI_REQUEST_OPEN_APP: Int = 0xA001
        const val PI_REQUEST_OPEN_A11Y: Int = 0xA002
    }
}
