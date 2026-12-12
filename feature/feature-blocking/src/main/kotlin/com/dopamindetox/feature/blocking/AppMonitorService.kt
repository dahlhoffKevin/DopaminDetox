package com.dopamindetox.feature.blocking

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.feature.adultblock.AdultBlockController
import com.dopamindetox.feature.blocking.accessibility.AccessibilityProtectionController
import com.dopamindetox.feature.blocking.accessibility.AccessibilitySettingsHijackActivity
import com.dopamindetox.feature.blocking.shield.ShieldActivity
import com.dopamindetox.feature.blocking.vpn.VpnSettingsHijackActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Der Türsteher.
 *
 * Hört auf Fenster-State-Wechsel und entscheidet, ob ein Shield gezeigt
 * werden muss. Bewusst minimal gehalten: keine Inhaltslesung, kein
 * Pollen, keine fremde DB-Anbindung. Alle Entscheidungen passieren in
 * Memory — Quelle der Wahrheit ist eine [BlockingRepository], deren
 * Cache als StateFlow vorgehalten wird, damit der synchrone
 * Callback-Pfad nicht in einer Coroutine landen muss.
 *
 * **Phase 5.7 — Settings-Hijack:** Der Service hat jetzt eine zweite
 * Reaktion. Wenn das Fokus-Fenster zu `com.android.settings` springt
 * und der ClassName "Accessibility" enthält (case-insensitive Substring,
 * weil OEMs den Pfad unterschiedlich aufteilen), interpretiert der Service
 * das als Bypass-Versuch: User navigiert zu den Accessibility-Settings,
 * vermutlich um unseren Service-Toggle umzulegen. Reaktion: Launch der
 * [AccessibilitySettingsHijackActivity] — Vollbild-Aufklärungsschirm
 * mit `Theme.DopaminDetox.Shield` (Vollbild-deckend, `taskAffinity=""`,
 * `FLAG_ACTIVITY_NEW_TASK`). Legt sich on top of der Settings-Page und
 * verdeckt sie visuell vollständig.
 *
 * **Phase-5.7-Fix (2026-05-19, on-device-Befund: erste Iteration zeigte
 * das Popup nicht — Settings schloss sich einfach):** Der ursprüngliche
 * Code feuerte `performGlobalAction(GLOBAL_ACTION_HOME)` **vor** dem
 * `startActivity`. Auf Pixel/Android 14 triggert HOME eine
 * Launcher-Task-Transition mit Animation; der direkt darauf folgende
 * `startActivity`-Call kollidiert mit der laufenden Transition. Resultat:
 * Activity wird gestartet, landet aber **hinter** dem Launcher-Task —
 * unsichtbar für den User, der nur "Settings schließt sich" sieht.
 *
 * Drei Korrekturen:
 *
 *  1. **HOME-Call komplett raus.** Die Hijack-Activity hat Vollbild-
 *     Theme + eigenen Task, sie verdeckt die Settings-Page visuell
 *     vollständig — kein HOME nötig. Settings bleibt im Hintergrund-
 *     Task, was eh schon der Recents-Bypass-Stand war.
 *  2. **Explizites try/catch + Log** statt `runCatching`-Schlucker beim
 *     `startActivity`. Wenn der Launch von einer
 *     SecurityException/ActivityNotFoundException geworfen wird, sehen
 *     wir das im Logcat statt es silent zu verschlucken.
 *  3. **Visibility-Tracking statt Time-Debounce.** Wir tracken via
 *     `WINDOW_STATE_CHANGED` auf unser eigenes Package + Hijack-
 *     ClassName, wann unsere Activity gerade vorne ist. Solange sie
 *     sichtbar ist, suppressen wir Re-Hijacks. Sobald sie verschwindet
 *     (Home-Tap, User schließt sie), darf das nächste Settings-
 *     Accessibility-Event sofort neu hijacken — wichtig für den
 *     Recents-Bypass-Fall: User wischt via Recents zurück zu Settings,
 *     Hijack feuert wieder.
 *
 * **Race-Window:** Zwischen Settings-Page-Open und Toggle-Tap liegen
 * ~500ms (User muss scrollen, antippen). Unser Event-Reaktion liegt bei
 * ~50-150ms. Wir gewinnen das Race in den meisten Fällen — schneller User
 * kann durchklicken, dann greift Phase 5.6 (Lockscreen + 5-Min-Annoyance
 * mit Alarm-Sound + DND-Bypass).
 *
 * **Pause-Window-Awareness:** Wenn ein 1h-Pause-Fenster aktiv ist (User
 * hat den Cooldown-Antrag erfolgreich durchlaufen), unterdrücken wir den
 * Hijack. Sonst kann der User nicht legitim die Settings öffnen, um den
 * Service abzuschalten — was der ganze Sinn der 48h-Antrag-Reise ist.
 *
 * **Reentrant-Guard:** Mini-Debounce [HIJACK_REENTRANT_GUARD_MS] (250ms)
 * gegen Sub-Page-Wechsel-Bursts in Settings (z.B. wenn User in einer
 * noch-nicht-gehijackten 100ms-Lücke zwei Sub-Pages getriggert hat).
 * Sehr kurz, weil Visibility-Tracking die Hauptarbeit macht. Nicht zu
 * verwechseln mit dem alten 3-Sekunden-Debounce der ersten 5.7-Iteration,
 * der den Recents-Bypass aktiv geschützt hat.
 */
@AndroidEntryPoint
class AppMonitorService : AccessibilityService() {

    @Inject lateinit var blockingRepository: BlockingRepository
    @Inject lateinit var accessGrantStore: AccessGrantStore
    @Inject lateinit var protectionController: AccessibilityProtectionController
    @Inject lateinit var adultBlockController: AdultBlockController

    /**
     * True, solange unsere [AccessibilitySettingsHijackActivity] das
     * vorderste Fenster ist. Geupdated bei jedem
     * `TYPE_WINDOW_STATE_CHANGED`-Event (siehe [onAccessibilityEvent]).
     * Wir nutzen es als Anti-Reentrancy-Guard: solange unsere Activity
     * vorne ist, brauchen wir keinen zweiten Hijack zu feuern.
     */
    @Volatile
    private var hijackActivityVisible: Boolean = false

    /**
     * Phase 4e: True, solange unsere [VpnSettingsHijackActivity] das
     * vorderste Fenster ist. Symmetrisch zu [hijackActivityVisible] —
     * eigenes Flag, weil die zwei Hijack-Activities unabhängig leben
     * können (User könnte z.B. erst aus der A11y-Hijack via Home raus,
     * dann in die VPN-Settings → eigenes Visibility-Tracking ist nötig).
     */
    @Volatile
    private var vpnHijackActivityVisible: Boolean = false

    /** Letzter Hijack-Zeitpunkt (epochMs) für [HIJACK_REENTRANT_GUARD_MS]-Debounce. */
    @Volatile
    private var lastHijackAtEpochMs: Long = 0L

    /** Phase 4e: Letzter VPN-Hijack-Zeitpunkt — analoger Re-Entrant-Guard. */
    @Volatile
    private var lastVpnHijackAtEpochMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = event.packageName?.toString() ?: return
        val className = event.className?.toString().orEmpty()

        // ── Phase 5.7-Fix: Eigene-Activity-Visibility-Tracking ────────
        // Muss vor JEDEM anderen Branch passieren — der frühere
        // `if (pkg == packageName) return` weiter unten würde sonst
        // unser eigenes Window-State-Event verwerfen, ohne dass wir es
        // sehen.
        if (pkg == packageName) {
            hijackActivityVisible = (className == HIJACK_ACTIVITY_FQCN)
            vpnHijackActivityVisible = (className == VPN_HIJACK_ACTIVITY_FQCN)
            // Eigene App-Events brauchen keine weitere Behandlung —
            // weder Settings-Hijack noch Blocklist gilt für uns selbst.
            return
        }
        // Jedes andere Package vorne = unsere Hijack-Activities sind NICHT
        // vorne. Wichtig für den Recents-Rückkehr-Fall: User wischt aus
        // Hijack raus, geht via Recents zurück zu Settings → wir kommen
        // hier an, setzen beide visible-Flags auf false, der Settings-
        // Branch unten kann sofort neu hijacken.
        hijackActivityVisible = false
        vpnHijackActivityVisible = false

        // Phase 4g: Android-Auto-Detection. AA hat eine harte
        // "kein VPN aktiv"-Prüfung und verweigert sonst den Connect — egal
        // ob unser DNS-Only-Tunnel den AA-Traffic tatsächlich beeinflusst.
        // Einzige Lösung: VPN während aktiver AA-Session pausieren.
        // Detection auf `com.google.android.projection.gearhead` deckt
        // sowohl USB-Connect als auch Driver-Mode ab. Der Controller
        // handhabt den Idempotenz-Check + den Auto-Resume nach
        // Session-Ende (siehe notifyAndroidAutoForeground).
        if (pkg == ANDROID_AUTO_PACKAGE) {
            adultBlockController.notifyAndroidAutoForeground()
            // Kein weiterer Settings/Blocklist-Check für AA-Events nötig —
            // AA ist nie in der Blocklist und nicht Settings.
            return
        }

        // ── Phase 5.7: Settings-Hijack-Check ───────────────────────────
        // Muss vor dem Protected-Packages-Filter laufen, weil
        // com.android.settings explizit in PROTECTED_PACKAGES drin ist
        // (für die Block-Logik darf das System nicht blockt werden).
        //
        // Match-Strategie (Phase 5.7-Fix v2, 2026-05-19 — on-device-Befund:
        // direkter Intent-Launch aus der App matched, aber manuelle
        // Navigation durch die Settings-App matched NICHT):
        //
        //   - **className-Match** greift, wenn Settings einen dedizierten
        //     Activity-Alias verwendet (typisch bei `Intent.ACTION_
        //     ACCESSIBILITY_SETTINGS` von außen):
        //     `com.android.settings.Settings$AccessibilitySettingsActivity`
        //     → enthält "ccessibility".
        //   - **text-Match** greift, wenn Settings die generische
        //     `com.android.settings.SubSettings` mit einem Fragment-
        //     Argument launcht (typisch bei manueller Navigation im
        //     Settings-Menü). Der className ist dann generisch, aber
        //     `event.text` enthält den sichtbaren Page-Titel.
        //
        // Strings:
        //   - `"ccessibility"` deckt Englisch (Accessibility) ab — case-
        //     insensitive, ohne führendes "A" auch für "...Accessibility..."
        //     in zusammengesetzten Klassennamen.
        //   - `"ingabehilf"` deckt das aktuelle Pixel-Stock-Deutsch ab
        //     ("Eingabehilfe" / "Eingabehilfen"). Diagnose 2026-05-19 auf
        //     Kevin's Pixel: `text=[Eingabehilfe]`. Ohne führendes "E" für
        //     Robustheit bei case-Varianten oder zusammengesetzten Strings.
        //   - `"edienungshilf"` deckt ältere/andere DE-Builds ab
        //     ("Bedienungshilf*") — Samsung One-UI, ältere AOSP-Forks.
        //     Bleibt als Fallback drin, schadet nicht.
        if (pkg == "com.android.settings") {
            // Phase 4e: VPN-Settings-Detection. Vor dem A11y-Branch, damit
            // ein VPN-Settings-Event nicht versehentlich noch durch die
            // A11y-Heuristik läuft.
            //
            // Match-Strategie:
            //  - className-contains "vpn" (case-insensitive) — Stock-Android
            //    benutzt konsistent "Vpn" in Activity-/Fragment-Namen
            //    (`VpnSettings`, `VpnSettingsActivity`, `VpnSettings2`,
            //    `ConfigDialogFragment` für gear icon, etc.).
            //  - text-equals "VPN" (strict, case-sensitive) als Fallback.
            //    Bewusst KEIN contains, weil "VPN" als 3-Buchstaben-Token
            //    leicht in unrelated Settings-Strings auftaucht
            //    ("VPN-Profil verbunden", "WLAN & VPN", etc., die wir
            //    nicht hijacken wollen).
            val matchedVpnByClassName = className.contains("vpn", ignoreCase = true)
            val matchedVpnByText = event.text?.any { textChunk ->
                textChunk?.toString()?.trim() == "VPN"
            } ?: false

            if (matchedVpnByClassName || matchedVpnByText) {
                Log.d(
                    TAG,
                    "Settings-VPN-Page detected (className-match=$matchedVpnByClassName, " +
                        "text-match=$matchedVpnByText, raw className='$className').",
                )
                maybeHijackVpnSettings()
                return
            }

            val matchedByClassName = className.contains("ccessibility", ignoreCase = true)
            val matchedByText = event.text?.any { textChunk ->
                val s = textChunk?.toString().orEmpty()
                s.contains("ccessibility", ignoreCase = true) ||
                    s.contains("ingabehilf", ignoreCase = true) ||
                    s.contains("edienungshilf", ignoreCase = true)
            } ?: false

            if (matchedByClassName || matchedByText) {
                Log.d(
                    TAG,
                    "Settings-A11y-Page detected (className-match=$matchedByClassName, " +
                        "text-match=$matchedByText, raw className='$className').",
                )
                maybeHijackAccessibilitySettings()
                return
            }
            // Andere Settings-Pages: nicht hijacken, aber loggen — wenn
            // Kevin's manuelle Navigation hier landet, sehen wir auf
            // Logcat welche className/text-Kombi noch matched werden
            // müsste. Log.d statt verbose, weil Settings-Pages selten
            // genug sind, dass das Spam-Volumen ok ist.
            Log.d(
                TAG,
                "Settings page passed (className='$className', text=${event.text}).",
            )
            return
        }

        // ── Phase 1: normale Blocklist-Logik ───────────────────────────
        // System/Launcher überspringen (eigenes Package ist oben schon raus).
        if (pkg in PROTECTED_PACKAGES) return
        if (pkg.endsWith(".launcher") || pkg.contains("launcher", ignoreCase = true)) return

        if (!blockingRepository.isBlockedSync(pkg)) return

        // Aktiver Grant? Dann durchlassen.
        if (accessGrantStore.hasActiveGrant(pkg)) {
            Log.d(TAG, "Active grant for $pkg — passing through.")
            return
        }

        Log.d(TAG, "Blocked package detected: $pkg — launching shield.")
        launchShield(pkg)
    }

    /**
     * Settings-Hijack-Pfad. Wird gerufen, wenn der User in eine
     * Accessibility-Page der System-Settings navigiert. Vor-Bedingungen
     * kommen hier, weil wir den Aufrufer (onAccessibilityEvent) sauber
     * halten wollen.
     */
    private fun maybeHijackAccessibilitySettings() {
        // Pause-Window aktiv? Dann legitim — der User hat den 48h-Antrag
        // bewilligt bekommen und darf in den Settings rumräumen.
        if (protectionController.isInPauseWindow()) {
            Log.d(TAG, "A11y settings opened during pause window — allowing.")
            return
        }

        // Gate eh schon scharf? Dann ist Accessibility bereits aus —
        // Hijack hier wäre redundant, der User braucht den Pfad zu den
        // Settings, um den Service wieder zu aktivieren.
        if (protectionController.isGateActiveSnapshot()) {
            Log.d(TAG, "A11y settings opened while gate is active — allowing re-enable path.")
            return
        }

        // Unsere Hijack-Activity ist bereits sichtbar? Dann ist Settings
        // ohnehin verdeckt — keine weitere Aktion nötig, sonst flackert
        // die Activity (singleTask bringt sie zwar nur nach vorne, aber
        // löst trotzdem onNewIntent + Window-Animation aus).
        if (hijackActivityVisible) {
            Log.d(TAG, "Hijack activity already visible — skipping re-hijack.")
            return
        }

        // Reentrant-Guard: sehr kurzes Debounce gegen Burst-Events in
        // Settings (Sub-Page-Wechsel in 100ms-Folge bevor unsere
        // Activity gelauncht ist). Visibility-Tracking macht die
        // Hauptarbeit.
        val now = System.currentTimeMillis()
        if (now - lastHijackAtEpochMs < HIJACK_REENTRANT_GUARD_MS) {
            Log.d(TAG, "Hijack reentrant-guard blocked (last fired ${now - lastHijackAtEpochMs}ms ago).")
            return
        }
        lastHijackAtEpochMs = now

        Log.i(TAG, "A11y settings navigation detected — hijacking.")

        // Aufklärungs-Activity drüberlegen. KEIN performGlobalAction(HOME)
        // mehr — siehe KDoc Phase-5.7-Fix. Die Activity hat Vollbild-
        // Theme + eigenen Task und verdeckt die Settings-Page allein.
        val intent = Intent(this, AccessibilitySettingsHijackActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            // FLAG_ACTIVITY_NO_ANIMATION weggelassen: auf manchen Android-
            // Versionen wird der Launch dabei als "instant-switch" gewertet
            // und kollidiert mit anderen laufenden Animations. Die kurze
            // Standard-Animation ist akzeptabel.
        }
        try {
            startActivity(intent)
        } catch (e: SecurityException) {
            // Background-Activity-Launch-Restriction (Android 10+).
            // AccessibilityServices haben normalerweise eine Exception,
            // aber auf 14+ kann das enger sein. Wenn wir hier landen:
            // Logcat zeigt's, und wir wissen, dass Device-Owner / Lock-
            // Task-Mode (Phase 5.8) der nächste Schritt ist.
            Log.e(TAG, "Hijack activity launch blocked by SecurityException (BAL restriction).", e)
        } catch (e: ActivityNotFoundException) {
            // Sollte nie passieren — Activity ist im Manifest registriert.
            // Wenn doch: Manifest-Mismatch / Package-Refactor-Issue.
            Log.e(TAG, "Hijack activity not found — manifest/package mismatch.", e)
        } catch (e: RuntimeException) {
            // Letzter Fallback. Wir wollen den AccessibilityService
            // hier nicht crashen lassen — der Türsteher für die normale
            // Blocklist ist wichtiger als die 5.7-Härtung.
            Log.e(TAG, "Hijack activity launch failed with RuntimeException.", e)
        }
    }

    /**
     * Phase 4e: VPN-Settings-Hijack-Pfad. Strukturell identisch zu
     * [maybeHijackAccessibilitySettings], aber mit drei eigenen Guards:
     *
     *  1. **Intent-Flag** `adultBlockEnabled == false` → User hat
     *     Adult-Block gar nicht aktiviert (oder bereits durch den
     *     48h-Cooldown abgeschaltet). Hijack wäre Unsinn — nichts zu
     *     schützen.
     *  2. **Grace-Period** aktiv → User hat eben aus der App heraus auf
     *     "VPN-Systemeinstellungen öffnen" getappt (Phase-4b-Setup oder
     *     manuelle Always-on-Anpassung). Die nächsten 5 Min freier Lauf,
     *     sonst kann er Always-on nicht konfigurieren.
     *  3. **PermissionMissing** → User ist gerade dabei, die VPN-Permission
     *     neu zu erteilen (Phase-4d-Recovery-Flow). Hijack hier würde den
     *     Re-Connect-Pfad blocken.
     */
    private fun maybeHijackVpnSettings() {
        if (!adultBlockController.isIntentEnabledSnapshot()) {
            Log.d(TAG, "VPN settings opened while adult-block intent off — allowing.")
            return
        }
        if (adultBlockController.isInVpnSettingsGracePeriod()) {
            Log.d(TAG, "VPN settings opened within 5-min grace period — allowing.")
            return
        }
        if (adultBlockController.permissionMissing.value) {
            Log.d(TAG, "VPN settings opened while permission missing — allowing re-grant path.")
            return
        }

        // Visibility-Guard analog zur A11y-Hijack-Variante.
        if (vpnHijackActivityVisible) {
            Log.d(TAG, "VPN hijack activity already visible — skipping re-hijack.")
            return
        }

        // Reentrant-Burst-Guard. Sehr kurz, weil Visibility-Tracking die
        // Hauptlast trägt. Schützt vor Sub-Page-Wechsel-Bursts in den
        // VPN-Settings (z.B. VPN-Liste → DopaminDetox-Detail in 100ms).
        val now = System.currentTimeMillis()
        if (now - lastVpnHijackAtEpochMs < HIJACK_REENTRANT_GUARD_MS) {
            Log.d(TAG, "VPN hijack reentrant-guard blocked (last fired ${now - lastVpnHijackAtEpochMs}ms ago).")
            return
        }
        lastVpnHijackAtEpochMs = now

        Log.i(TAG, "VPN settings navigation detected — hijacking.")

        val intent = Intent(this, VpnSettingsHijackActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        try {
            startActivity(intent)
        } catch (e: SecurityException) {
            Log.e(TAG, "VPN hijack activity launch blocked by SecurityException (BAL restriction).", e)
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "VPN hijack activity not found — manifest/package mismatch.", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "VPN hijack activity launch failed with RuntimeException.", e)
        }
    }

    override fun onInterrupt() {
        // Wir haben nichts laufen, das hier gestoppt werden müsste.
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "AppMonitorService connected.")
    }

    private fun launchShield(blockedPackage: String) {
        val intent = Intent(this, ShieldActivity::class.java).apply {
            putExtra(EXTRA_BLOCKED_PACKAGE, blockedPackage)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION
        }
        startActivity(intent)
    }

    companion object {
        private const val TAG = "AppMonitorService"
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"

        /**
         * FQCN der Hijack-Activity. Hardcoded statt
         * `AccessibilitySettingsHijackActivity::class.java.name`, weil das
         * im AccessibilityService-Callback-Pfad jedes Mal Reflection-
         * Overhead wäre — und der ClassName ändert sich genau dann, wenn
         * wir die Activity umbennen, was hier ohnehin auffallen würde
         * (Unit-Test-mäßiges Verhalten: nach Refactor sehen wir das im
         * Logcat-Vergleich). Wenn der Wert je auseinanderläuft: zur
         * Manifest-Eintragung / Package-Path-Definition prüfen.
         */
        private const val HIJACK_ACTIVITY_FQCN: String =
            "com.dopamindetox.feature.blocking.accessibility.AccessibilitySettingsHijackActivity"

        /**
         * Phase 4e: FQCN der VPN-Settings-Hijack-Activity. Hardcoded aus
         * demselben Grund wie [HIJACK_ACTIVITY_FQCN]: kein Reflection-
         * Overhead im AccessibilityService-Hot-Path.
         */
        private const val VPN_HIJACK_ACTIVITY_FQCN: String =
            "com.dopamindetox.feature.blocking.vpn.VpnSettingsHijackActivity"

        /**
         * Phase 4g: Package-Name der Android-Auto-App auf dem Phone. Deckt
         * sowohl USB-Connect als auch Driver-Mode ab (beide laufen unter
         * diesem Package). Sehe ich ein WINDOW_STATE_CHANGED-Event hierauf,
         * informiere ich den [AdultBlockController], der den VPN pausiert.
         */
        private const val ANDROID_AUTO_PACKAGE: String =
            "com.google.android.projection.gearhead"

        /**
         * Sehr kurzes Reentrant-Guard-Fenster für den Settings-Hijack.
         * Schützt nur vor Burst-Events innerhalb der ~100-200ms zwischen
         * unserem `startActivity` und dem `WINDOW_STATE_CHANGED` auf
         * unserer eigenen Activity. Visibility-Tracking
         * ([hijackActivityVisible]) trägt die Hauptlast.
         *
         * **Bewusst KEIN 3s-Debounce mehr** (die erste 5.7-Iteration
         * hatte das, und es war der Mechanismus, der den Recents-Bypass
         * geschützt hat: User wischt via Recents zurück zu Settings, und
         * wir blockten den Re-Hijack 3 Sekunden lang).
         */
        private const val HIJACK_REENTRANT_GUARD_MS: Long = 250L

        /**
         * System-Packages, die wir nie blocken dürfen — sonst sperrt sich
         * der Nutzer aus seinem eigenen Gerät aus. Launcher werden
         * zusätzlich heuristisch über den Namen gefiltert (siehe
         * [onAccessibilityEvent]), weil OEMs eigene Launcher-Packages
         * verwenden. `com.android.settings` ist hier, weil generelle
         * Settings-Navigation nicht hijack-relevant ist — nur der
         * Accessibility-Pfad-Match in [onAccessibilityEvent] greift.
         */
        private val PROTECTED_PACKAGES: Set<String> = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
        )
    }
}
