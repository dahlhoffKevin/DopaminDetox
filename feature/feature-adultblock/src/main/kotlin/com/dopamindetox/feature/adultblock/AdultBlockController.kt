package com.dopamindetox.feature.adultblock

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Orchestriert den Lifecycle des [AdultDomainBlockService].
 *
 * Wird beim App-Start von [com.dopamindetox.app.DopaminDetoxApp.onCreate] über
 * [start] aktiviert. Ab dann beobachtet er reaktiv das Settings-Flag
 * `adultBlockEnabled` und treibt den VpnService:
 *
 *  - `true`  → wenn VPN-Permission da ist: [ContextCompat.startForegroundService].
 *              Falls noch nicht: keinen Crash, einfach nichts tun — die UI
 *              (Settings-Toggle, Phase 4b Setup-Flow) muss `prepareIntent` für
 *              den User feuern.
 *  - `false` → [Context.stopService] — Service [onDestroy] räumt sauber ab.
 *
 * Warum hier und nicht im Service selbst: der VpnService wird vom System nach
 * Crash via START_STICKY neu gestartet — er weiß aber nicht, ob das System
 * ihn nur restartet hat oder ob der User ihn überhaupt will. Der Controller
 * ist die Single-Source-of-Truth: er liest das Settings-Flag und ent-
 * scheidet "soll laufen?", der Service führt nur aus.
 *
 * ## Watchdog
 *
 * Wenn der Service in einem kurzen Sliding-Window ([WATCHDOG_WINDOW_MS],
 * default 10min) zu oft startet ([WATCHDOG_MAX_STARTS], default 4), gehen
 * wir davon aus, dass irgendwas den Tunnel kaputt macht und Android in einen
 * Crash-Loop-Restart-Loop fährt. Wir:
 *
 *   1. Stoppen den Service hart (kein weiteres Auto-Restart von uns aus —
 *      das `adultBlockEnabled`-Flag bleibt aber `true`, damit kein
 *      Backdoor entsteht: wer den Block aushebeln will, MUSS den
 *      regulären 48h-CRITICAL-Cooldown durchlaufen).
 *   2. Posten eine HIGH-Importance-Notification über
 *      [AdultBlockNotificationChannels.CHANNEL_ID_WATCHDOG], die den User
 *      darüber informiert, dass der Adult-Block gerade nicht aktiv ist.
 *   3. Lassen den Controller im "tripped"-Modus, bis [resetWatchdog]
 *      explizit aufgerufen wird (z.B. aus den Settings, oder beim
 *      nächsten App-Cold-Start — siehe [start]).
 *
 * Es ist bewusst NICHT vorgesehen, dass ein Crash-Loop das Setting
 * automatisch ausschaltet. Das wäre eine triviale Bypass-Möglichkeit
 * ("VpnService gezielt crashen → Adult-Block off").
 *
 * ## VPN-Permission-Flow
 *
 * Der erste Start braucht [VpnService.prepare] → Activity → System-Dialog
 * "<app> möchte VPN aktivieren". Diesen Flow stößt der Controller NICHT an;
 * er wird aus der UI gefahren (Settings-Toggle oder Phase-4b-Setup). Der
 * Controller wartet einfach, bis der Toggle wieder gesetzt wird, und checkt
 * dann via [VpnService.prepare], ob die Permission jetzt da ist.
 *
 * ## Permission-Recovery (Phase 4d)
 *
 * Wenn der User den VPN extern abschaltet (Quick-Settings, System-Settings →
 * VPN-Toggle, persistente Notification → "Disconnect"), passiert eines von
 * zwei Dingen:
 *
 *   1. Permission bleibt intakt — der Service stirbt nur. Auto-Restart via
 *      START_STICKY oder Always-on greift, sofern aktiviert.
 *   2. Permission wird entzogen — Android ruft [AdultDomainBlockService.onRevoke]
 *      auf. Vor Phase 4d: der Service rief nur stopSelf(), keiner merkte was.
 *      Folge: [adultBlockEnabled] blieb auf `true`, der Toggle in der App
 *      zeigte weiter "aktiv", aber tatsächlich lief kein DNS-Sinkhole mehr.
 *      State-Desync, der den User unbemerkt ungeschützt zurückließ.
 *
 * Phase 4d schließt das: der Service ruft [notifyPermissionRevoked], der
 * Controller setzt [permissionMissing] auf `true` und postet eine sticky
 * HIGH-Importance-Notification. Die UI ([com.dopamindetox.feature.settings.SettingsScreen])
 * beobachtet den StateFlow und zeigt einen "Wieder verbinden"-Button — nach
 * erfolgreichem Re-Grant ruft die UI [retryAfterRegrant], das den Service
 * frisch hochfährt und den State zurücksetzt.
 *
 * Bewusst KEIN Cooldown-Trigger bei extern entzogener Permission: der
 * 48h-Cooldown bewacht die User-Intent-Änderung (Flag flippen), nicht
 * technische Verbindungs-Unterbrechungen. Versehentliche Disconnects
 * (Fehl-Tap im Quick-Settings, fremde VPN-App installiert) sollen schnell
 * recoverable sein, nicht für 48h Schutz aushebeln.
 */
@Singleton
class AdultBlockController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {

    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Default + supervisor)
    private var observerJob: Job? = null

    @Volatile
    private var started: Boolean = false

    /**
     * Sliding-Window aus Timestamps der Service-onCreate-Events. Synchroni-
     * sation über das Deque-Objekt selbst — wird sehr selten geschrieben
     * (nur bei Start) und nie aus dem DNS-Hot-Loop.
     */
    private val recentBoots = ArrayDeque<Long>()

    @Volatile
    private var watchdogTripped: Boolean = false

    /**
     * Phase 4d: gesetzt, wenn der User den VPN extern abgeschaltet hat (oder
     * die App noch nie eine Permission hatte und der Intent-Flag schon auf
     * `true` steht — z.B. nach Reinstall ohne fresh Setup). Die UI beobachtet
     * den StateFlow und blendet die Recovery-Card ein.
     *
     * Wird in [applyDesiredState] gesetzt/gelöscht und in [notifyPermissionRevoked]
     * explizit auf `true` gepusht.
     */
    private val _permissionMissing = MutableStateFlow(false)
    val permissionMissing: StateFlow<Boolean> = _permissionMissing.asStateFlow()

    /**
     * Phase 4e: Letzter Timestamp (epoch ms), zu dem der User aus der App
     * heraus auf "VPN-Systemeinstellungen öffnen" getappt hat. Wird vom
     * `AppMonitorService`-VPN-Hijack-Pfad gelesen, um den User bei der
     * Always-on-Konfiguration (Phase 4b) nicht aus den Settings raus-
     * zu-werfen. 0L = nie getappt, oder Grace-Period abgelaufen.
     *
     * Gesetzt von [markVpnSettingsButtonTapped] (vom SettingsScreen.
     * openVpnSystemSettings), gelesen von [isInVpnSettingsGracePeriod].
     */
    @Volatile
    private var lastVpnSettingsButtonTapAtMs: Long = 0L

    /**
     * Phase 4e: Cached snapshot des User-Intent-Flags. Wird in
     * [applyDesiredState] (= Settings-Flow-Observer-Callback) bei jedem
     * Emit aktualisiert. Exposed via [isIntentEnabledSnapshot] für den
     * synchronen AccessibilityService-Callback-Pfad, der keine
     * Suspend-Coroutine sein darf.
     *
     * Mit `@Volatile` markiert, weil der Setter im IO-Coroutine-Scope
     * läuft und der Reader im AccessibilityService-Callback-Thread.
     */
    @Volatile
    private var lastKnownIntentEnabled: Boolean = false

    /**
     * Phase 4g: Android-Auto-Auto-Pause-Zustand.
     *
     * `true`, solange wir den VpnService wegen einer aktiven AA-Session
     * angehalten haben. Während dieser Zeit unterdrückt [applyDesiredState]
     * jegliche Service-Starts, lässt aber Stopps zu (für Intent-Off-Flips).
     *
     * Wird in [notifyAndroidAutoForeground] auf `true` gesetzt und in
     * [resumeAfterAndroidAuto] (vom Auto-End-Checker oder vom
     * Intent-Off-Pfad in applyDesiredState) wieder auf `false`.
     */
    @Volatile
    private var androidAutoPaused: Boolean = false

    /**
     * Phase 4g: Letzter Timestamp eines AA-Foreground-Events (epoch ms).
     * Der Auto-End-Checker liest das, um zu entscheiden, ob die AA-Session
     * lang genug "ruhig" war, um den VPN wieder hochzufahren.
     */
    @Volatile
    private var lastAndroidAutoForegroundAtMs: Long = 0L

    /** Phase 4g: Job für die periodische Auto-End-Detection-Coroutine. */
    private var androidAutoEndCheckJob: Job? = null

    /**
     * Idempotent. Mehrfach-Aufrufe sind no-ops. Beim ersten Call wird der
     * Settings-Observer gestartet und der aktuelle Soll-Zustand sofort
     * umgesetzt (collect emittiert den initialen Wert).
     *
     * Cold-Start = Watchdog wird zurückgesetzt: wenn der User die App
     * komplett neu öffnet, geben wir dem Service eine neue Chance.
     */
    fun start() {
        if (started) return
        started = true
        watchdogTripped = false
        synchronized(recentBoots) { recentBoots.clear() }

        observerJob = scope.launch {
            settingsRepository.observeSettings()
                .map { it.adultBlockEnabled }
                .distinctUntilChanged()
                .collect { enabled -> applyDesiredState(enabled) }
        }
    }

    /**
     * Wird vom [AdultDomainBlockService.onCreate] aufgerufen. Pflegt das
     * Sliding-Window für die Crash-Loop-Erkennung. Muss thread-safe sein,
     * weil der Service in seinem eigenen Lifecycle-Thread läuft.
     */
    fun notifyServiceStarted() {
        val now = System.currentTimeMillis()
        val tripNow: Boolean
        synchronized(recentBoots) {
            recentBoots.addLast(now)
            val cutoff = now - WATCHDOG_WINDOW_MS
            while (recentBoots.isNotEmpty() && recentBoots.first() < cutoff) {
                recentBoots.removeFirst()
            }
            tripNow = recentBoots.size > WATCHDOG_MAX_STARTS && !watchdogTripped
            if (tripNow) watchdogTripped = true
        }
        if (tripNow) tripWatchdog()
    }

    /**
     * Manueller Reset aus dem UI ("Adult-Block neu starten"-Button in den
     * Settings) oder beim Cold-Start in [start].
     *
     * Setzt das Trip-Flag zurück, löscht das Sliding-Window und reapplied
     * den aktuellen Soll-Zustand. Wenn das Settings-Flag noch `true` ist,
     * versucht der Controller den Service neu zu starten — wenn der
     * Crash-Loop noch da ist, läuft er sofort wieder rein. Das ist ok,
     * dann hat der User Feedback.
     */
    fun resetWatchdog() {
        watchdogTripped = false
        synchronized(recentBoots) { recentBoots.clear() }
        scope.launch {
            val desired = settingsRepository.observeSettings().first().adultBlockEnabled
            applyDesiredState(desired)
        }
    }

    /** True, solange die Watchdog-Bremse zieht. UI darf darauf reagieren. */
    fun isWatchdogTripped(): Boolean = watchdogTripped

    /**
     * Wrappt [VpnService.prepare] — Convenience für die Settings-UI:
     *
     *  - `null` → Permission ist schon da, Toggle kann direkt umgelegt werden.
     *  - sonst → diesen Intent in einer Activity per `startActivityForResult`
     *           feuern, damit der System-Consent-Dialog kommt.
     *
     * Die Activity-Seite davon ist Phase 4b.
     */
    fun prepareIntent(): Intent? = VpnService.prepare(context)

    /**
     * Phase 4d: Wird von [AdultDomainBlockService.onRevoke] aufgerufen, wenn
     * Android signalisiert, dass die VPN-Permission entzogen wurde (User hat
     * den VPN-Toggle in den System-Settings umgelegt, oder eine andere VPN-
     * App hat die Permission übernommen, oder das Always-on-Setting wurde
     * abgeschaltet).
     *
     * Setzt den [permissionMissing]-StateFlow auf `true` und postet die
     * "Permission verloren"-Notification. Setzt das Settings-Flag bewusst
     * NICHT auf `false` — das ist User-Intent und gehört in den 48h-Cooldown-
     * Pfad. Hier wird nur signalisiert "technischer Zustand: nicht mehr
     * verbunden". Recovery passiert über [retryAfterRegrant] aus dem UI-
     * Pfad, nachdem der User den VPN-Consent-Dialog neu durchlaufen hat.
     *
     * Idempotent: mehrfaches Aufrufen mit gleichem Zustand ist no-op auf der
     * Flow-Seite (MutableStateFlow.value vergleicht via equals), die
     * Notification wird neu gepostet (NotificationManager.notify mit
     * gleicher ID ersetzt die bestehende — kein Spam).
     */
    fun notifyPermissionRevoked() {
        _permissionMissing.value = true
        runCatching { postPermissionLostNotification() }
    }

    /**
     * Phase 4d: Wird von der Settings-UI nach erfolgreichem Re-Grant des
     * VPN-Consent-Dialogs aufgerufen. Re-applied den aktuellen Soll-Zustand
     * unabhängig vom Flow-Observer (der distinctUntilChanged feuert nicht
     * neu, weil sich [adultBlockEnabled] nicht geändert hat — der User-Intent
     * war ja die ganze Zeit "an", nur die technische Permission war weg).
     *
     * Wenn jetzt Permission da ist und Intent auf `true` steht, startet
     * [applyDesiredState] den Service neu und cleart [permissionMissing].
     */
    fun retryAfterRegrant() {
        scope.launch {
            val desired = settingsRepository.observeSettings().first().adultBlockEnabled
            applyDesiredState(desired)
        }
    }

    /**
     * Phase 4e: Wird vom `SettingsScreen.openVpnSystemSettings` aufgerufen,
     * BEVOR die System-VPN-Settings via Intent gestartet werden. Markiert
     * einen Grace-Period-Anker, sodass der VPN-Settings-Hijack im
     * `AppMonitorService` für die nächsten [VPN_SETTINGS_GRACE_PERIOD_MS]
     * (5 Min) den Hijack überspringt. Use-Case: Phase-4b-Setup, in dem der
     * User die Always-on-VPN-Option in den System-Settings konfigurieren
     * soll, ohne dass wir ihn dabei gegen unsere eigene Mauer rennen lassen.
     *
     * Bewusst NICHT als Flow exponiert — Hijack-Check ist ein synchroner
     * Pfad im AccessibilityService-Callback, der keine Coroutine schluckt.
     */
    fun markVpnSettingsButtonTapped() {
        lastVpnSettingsButtonTapAtMs = System.currentTimeMillis()
    }

    /**
     * Phase 4f: Cleart die Grace-Period. Wird vom `SettingsViewModel.
     * confirmAlwaysOnSetupComplete` gerufen, sobald der User die System-
     * Härtung im AlertDialog bestätigt hat.
     *
     * Hintergrund: Der User tappt im Setup-Flow zwingend zuerst
     * "VPN-Systemeinstellungen öffnen" (Grace-Anker auf "jetzt"), konfiguriert
     * Always-on, kommt zurück, tappt "System-Härtung abgeschlossen" +
     * Bestätigen. In dem Moment ist die Grace-Period noch aktiv (i.d.R. nur
     * Sekunden bis Minuten alt). Wenn der User jetzt direkt manuell in die
     * VPN-Settings navigiert, würde der Hijack stillschweigend wegen der
     * Grace übersprungen werden — semantisch falsch, weil der Setup-Pfad
     * abgeschlossen ist. Explizites Clearen schließt die Lücke.
     */
    fun clearVpnSettingsGracePeriod() {
        lastVpnSettingsButtonTapAtMs = 0L
    }

    /**
     * Phase 4e: `true`, wenn der User innerhalb der letzten
     * [VPN_SETTINGS_GRACE_PERIOD_MS] auf "VPN-Systemeinstellungen öffnen"
     * gedrückt hat. Vom `AppMonitorService`-Hijack-Pfad als Guard
     * gelesen.
     */
    fun isInVpnSettingsGracePeriod(): Boolean {
        val anchor = lastVpnSettingsButtonTapAtMs
        if (anchor == 0L) return false
        return System.currentTimeMillis() - anchor < VPN_SETTINGS_GRACE_PERIOD_MS
    }

    /**
     * Phase 4e: synchroner Snapshot des User-Intent-Flags
     * (`adultBlockEnabled` aus DataStore). Wird vom AppMonitorService-
     * Callback-Pfad gelesen, der keine Suspend-Coroutine sein darf.
     *
     * Wir cachen den Wert hier nicht — wir lesen das DataStore-StateFlow,
     * der durch die `start()`-Observer-Schleife sowieso warm gehalten wird.
     * Im Disabled-State (Intent=false) ist der Service ja eh nicht relevant,
     * also gibt's auch keinen Latency-Druck.
     *
     * Race-Window: wenn der User den Toggle EXAKT im Moment des Settings-
     * Page-Open umlegt, kann der Snapshot kurz "veraltet" sein (DataStore-
     * Write → Flow-Emit braucht ein paar Millisekunden). In dem Fall
     * triggern wir entweder false-positive einen Hijack auf einer "gerade
     * disabled gewordenen" App oder false-negative — beides irrelevant,
     * weil der User dann sowieso direkt in der Settings-App ist und
     * weitermachen kann.
     */
    fun isIntentEnabledSnapshot(): Boolean = lastKnownIntentEnabled

    /**
     * Phase 4g: Wird vom `AppMonitorService` gerufen, sobald ein
     * WINDOW_STATE_CHANGED-Event für `com.google.android.projection.gearhead`
     * (Android Auto) reinkommt — sowohl bei USB-Connect als auch beim
     * Driver-Mode auf dem Phone. AA hat eine harte Binär-Prüfung "kein VPN
     * aktiv" und verweigert sonst den Connect.
     *
     * Verhalten:
     *  1. Timestamp aktualisieren — der Auto-End-Checker liest das, damit er
     *     weiß, dass die AA-Session noch lebt. Ungeachtet ob wir gerade
     *     bereits paused sind.
     *  2. Wenn User-Intent off ist: nichts weiter tun (Service läuft eh
     *     nicht).
     *  3. Wenn schon paused: nichts weiter tun.
     *  4. Sonst: Service stoppen, LOW-Notification posten,
     *     [startAndroidAutoEndChecker] anstoßen.
     *
     * Bewusst NICHT geändert: das DataStore-`adultBlockEnabled`-Flag.
     * User-Intent ist weiterhin "an"; nur die technische Umsetzung pausiert
     * temporär. Analog zur Phase-4d-Logik bleibt die Trennung
     * Intent-vs-Tech sauber.
     */
    fun notifyAndroidAutoForeground() {
        lastAndroidAutoForegroundAtMs = System.currentTimeMillis()
        if (!lastKnownIntentEnabled) return
        if (androidAutoPaused) return

        androidAutoPaused = true
        runCatching { postAndroidAutoPausedNotification() }
        // Service stoppen — AA kann erst connecten, wenn kein VpnService mehr
        // läuft. stopService ist idempotent; wenn der Service eh nicht läuft
        // (Edge-Case: AA startet bevor unser Service gestartet ist), kein
        // Schaden.
        runCatching { context.stopService(startServiceIntent(context)) }
        startAndroidAutoEndChecker()
    }

    /**
     * Phase 4g: Resume-Pfad nach AA-Session-Ende. Wird vom Auto-End-Checker
     * gerufen (nach Timeout-Inaktivität) oder von [applyDesiredState] beim
     * Intent-Off-Flip (in dem Fall ohne Service-Restart, weil intent ja off).
     */
    private fun resumeAfterAndroidAuto() {
        androidAutoPaused = false
        androidAutoEndCheckJob?.cancel()
        androidAutoEndCheckJob = null
        runCatching { cancelAndroidAutoPausedNotification() }
        // Re-apply: wenn Intent noch on, Service starten. Wenn Intent off,
        // wäre es ohnehin schon gestoppt.
        applyDesiredState(lastKnownIntentEnabled)
    }

    /**
     * Phase 4g: Periodische Coroutine, die alle [AA_END_CHECK_INTERVAL_MS]
     * prüft, ob das letzte AA-Foreground-Event älter als
     * [AA_SESSION_TIMEOUT_MS] ist. Wenn ja, gehen wir davon aus, dass die
     * AA-Session vorbei ist (Phone ausgesteckt, AA-App geschlossen) und
     * fahren den VPN wieder hoch.
     *
     * Bewusst polling-basiert statt event-basiert: Android Auto liefert kein
     * sauberes "Session ended"-Broadcast, das wir abonnieren könnten ohne
     * Companion-App-Status. Die 30s-Latenz beim Resume ist akzeptabel — wer
     * gerade aus dem Auto steigt, surft nicht in der Sekunde danach Adult-
     * Content.
     */
    private fun startAndroidAutoEndChecker() {
        androidAutoEndCheckJob?.cancel()
        androidAutoEndCheckJob = scope.launch {
            while (isActive && androidAutoPaused) {
                delay(AA_END_CHECK_INTERVAL_MS)
                val now = System.currentTimeMillis()
                if (now - lastAndroidAutoForegroundAtMs > AA_SESSION_TIMEOUT_MS) {
                    resumeAfterAndroidAuto()
                    break
                }
            }
        }
    }

    // --- internals ---------------------------------------------------------

    private fun applyDesiredState(enabled: Boolean) {
        // Phase 4e: Snapshot pflegen für synchrone Reader (AppMonitorService).
        // Vor watchdogTripped-Check, weil auch in der Tripped-Phase der
        // User-Intent-Wert eine semantische Bedeutung hat — wir wollen
        // wissen, ob der User immer noch "an" haben will, auch wenn der
        // Service gerade aus-gewatchdogged ist.
        lastKnownIntentEnabled = enabled

        // Phase 4g: Wenn der User Intent auf "aus" flippt während wir
        // AA-paused sind, räumen wir den AA-Resume-Pfad ab. Sonst würde der
        // Auto-End-Checker später den Service starten, obwohl der User
        // (z.B. via abgelaufenem 48h-Cooldown) explizit ausgeschaltet hat.
        if (!enabled && androidAutoPaused) {
            androidAutoPaused = false
            androidAutoEndCheckJob?.cancel()
            androidAutoEndCheckJob = null
            runCatching { cancelAndroidAutoPausedNotification() }
        }

        // Phase 4g: Während aktiver AA-Pause Service-Starts unterdrücken.
        // Stopps gehen durch (above) bzw. unten beim enabled==false-Pfad —
        // wenn der User intent off setzt oder watchdog tripped, soll der
        // Service runter (er ist schon runter, aber idempotent).
        if (androidAutoPaused && enabled) {
            return
        }

        if (watchdogTripped) return
        if (enabled) {
            // Falls Permission fehlt: state setzen + Notification posten,
            // damit die UI eine Recovery-Card zeigen kann. Vorher war das ein
            // stiller No-Op — Adult-Block war aus, niemand merkte es.
            // (Phase 4d Fix.)
            if (VpnService.prepare(context) != null) {
                _permissionMissing.value = true
                runCatching { postPermissionLostNotification() }
                return
            }
            // Permission ist da — Service kann hochfahren, alte
            // Recovery-Notification ggf. wegräumen.
            _permissionMissing.value = false
            runCatching { cancelPermissionLostNotification() }
            ContextCompat.startForegroundService(context, startServiceIntent(context))
        } else {
            // Intent ist "aus" — Recovery-State ist irrelevant, weil wir den
            // Service explizit nicht laufen lassen wollen.
            _permissionMissing.value = false
            runCatching { cancelPermissionLostNotification() }
            // stopService statt Action-Intent: kein Bedarf, den Service nur
            // zum Selbst-Stoppen erst hochzufahren. Falls nicht laufend =
            // no-op.
            context.stopService(startServiceIntent(context))
        }
    }

    private fun tripWatchdog() {
        // Service hart stoppen — Android wird ihn dank START_STICKY nicht
        // mehr neu starten, weil wir explizit stopService rufen.
        runCatching { context.stopService(startServiceIntent(context)) }
        runCatching { postWatchdogNotification() }
    }

    private fun postWatchdogNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        val tapIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(
            context, AdultBlockNotificationChannels.CHANNEL_ID_WATCHDOG,
        )
            .setContentTitle("Adult-Block aktuell inaktiv")
            .setContentText("Der DNS-Sinkhole konnte zu oft hintereinander nicht starten. App öffnen, um es erneut zu versuchen.")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { tapIntent?.let { setContentIntent(it) } }
            .build()
        manager.notify(WATCHDOG_NOTIFICATION_ID, notification)
    }

    /**
     * Phase 4d: Heads-Up-Notification bei extern entzogener VPN-Permission.
     *
     * Bewusst:
     *  - `setOngoing(true)` + `setAutoCancel(false)` — User kann nicht
     *    wegswipen. Erst echtes Re-Connect cleart die Notification (über
     *    [cancelPermissionLostNotification]).
     *  - `BigTextStyle` mit klarem Aufruf, damit die expandierte Form auch
     *    auf dem Sperrbildschirm verständlich ist.
     *  - Tap → MainActivity (Launch-Intent des eigenen Packages). Die 
     *    Settings-Card mit dem Re-Connect-Button ist dort prominent
     *    sichtbar, sobald `permissionMissing == true`.
     */ 
    private fun postPermissionLostNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        val tapIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(
            context, AdultBlockNotificationChannels.CHANNEL_ID_PERMISSION_LOST,
        )
            .setContentTitle("Adult-Block aktuell NICHT aktiv")
            .setContentText("VPN-Verbindung unterbrochen. Tippe, um wieder zu verbinden.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Die VPN-Verbindung wurde unterbrochen oder die Permission " +
                        "entzogen. Der Adult-Block schützt aktuell NICHT. App " +
                        "öffnen und auf \"Wieder verbinden\" tippen.",
                ),
            )
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply { tapIntent?.let { setContentIntent(it) } }
            .build()
        manager.notify(PERMISSION_LOST_NOTIFICATION_ID, notification)
    }

    /** Phase 4d: Cleared die Recovery-Notification nach erfolgreichem Re-Connect. */
    private fun cancelPermissionLostNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        manager.cancel(PERMISSION_LOST_NOTIFICATION_ID)
    }

    /**
     * Phase 4g: LOW-Importance-Notification während AA-Pause. Kein Heads-Up,
     * kein Sound, nur dezent in der Notification-Drawer sichtbar. Tap →
     * MainActivity (für den Fall, dass der User die App öffnen will).
     *
     * `setOngoing(true)` damit der User sie nicht versehentlich wegswipet
     * und denkt, der Schutz sei zurück. Wird automatisch in
     * [cancelAndroidAutoPausedNotification] entfernt, sobald die AA-Session
     * vorbei ist.
     */
    private fun postAndroidAutoPausedNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        val tapIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(
            context, AdultBlockNotificationChannels.CHANNEL_ID_AA_PAUSED,
        )
            .setContentTitle("Adult-Block für Android Auto pausiert")
            .setContentText("Wird automatisch reaktiviert, sobald AA endet.")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .apply { tapIntent?.let { setContentIntent(it) } }
            .build()
        manager.notify(AA_PAUSED_NOTIFICATION_ID, notification)
    }

    /** Phase 4g: Cancelt die AA-Pause-Notification, wenn die Session endet. */
    private fun cancelAndroidAutoPausedNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        manager.cancel(AA_PAUSED_NOTIFICATION_ID)
    }

    companion object {
        /** 10 Minuten. Empirisch grob: bei legitimer Nutzung sehen wir nie >2 Boots im Window. */
        const val WATCHDOG_WINDOW_MS: Long = 10L * 60 * 1000

        /** Tripped, sobald die Anzahl der Starts im Fenster DIESEN Wert ÜBERSCHREITET. */
        const val WATCHDOG_MAX_STARTS: Int = 4

        /**
         * Phase 4e: 5-Minuten-Fenster, in dem der VPN-Settings-Hijack pausiert,
         * nachdem der User aus der App heraus auf "VPN-Systemeinstellungen
         * öffnen" gedrückt hat. Trade-off:
         *
         *  - Genug, um Always-on-Toggle, Lockdown-Off und ggf. das System-
         *    VPN-Permission-Re-Grant entspannt durchzuführen.
         *  - Kurz genug, dass es kein Bypass-Vehikel wird: für einen
         *    Disconnect-Versuch müsste der User erst in die App, den
         *    Button tappen, dann wieder zurück in die System-Settings —
         *    fünf-mal so viel Friktion wie ohne Hijack überhaupt.
         */
        const val VPN_SETTINGS_GRACE_PERIOD_MS: Long = 5L * 60 * 1000

        /**
         * Phase 4g: Wenn das letzte AA-Foreground-Event älter als das ist,
         * gehen wir davon aus, dass die AA-Session vorbei ist und resumen
         * den VPN. 60s sind großzügig genug, dass kurze Mode-Switches in AA
         * (Map → Music → Map etc.) keinen falschen Resume triggern, aber
         * kurz genug, dass der Resume nach echtem AA-Ende nicht ewig
         * dauert.
         */
        const val AA_SESSION_TIMEOUT_MS: Long = 60_000L

        /**
         * Phase 4g: Tick-Frequenz der Auto-End-Detection-Coroutine. 30s ist
         * der Kompromiss zwischen "schnell wieder online nach AA-Ende" und
         * "kein CPU-Druck im Hintergrund". Auflösung des Resumes liegt damit
         * effektiv bei 30-60s nach echtem AA-Ende.
         */
        const val AA_END_CHECK_INTERVAL_MS: Long = 30_000L

        private const val WATCHDOG_NOTIFICATION_ID: Int = 0xADB2
        private const val PERMISSION_LOST_NOTIFICATION_ID: Int = 0xADB3
        private const val AA_PAUSED_NOTIFICATION_ID: Int = 0xADB4
    }
}

/**
 * Convenience: Start-Service-Intent. [AdultBlockController] ruft das
 * intern; UI sollte den Service NIE direkt starten, sondern über den
 * Toggle gehen.
 */
internal fun startServiceIntent(context: Context): Intent =
    Intent(context, AdultDomainBlockService::class.java)
