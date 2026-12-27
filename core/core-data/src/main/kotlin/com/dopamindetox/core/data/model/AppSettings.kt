package com.dopamindetox.core.data.model

/**
 * Globale App-Einstellungen aus DataStore.
 *
 * Alles, was den Schutz **verschärft** (Domain hinzufügen, SafeSearch an,
 * Pause vorzeitig beenden), darf direkt geschrieben werden. Alles, was ihn
 * **aufweicht**, läuft über `EmergencyAccessManager` und braucht einen
 * Notfallcode der Vertrauensperson.
 */
data class AppSettings(
    /** Einrichtung (Device Owner + Notfallcodes + Aktivierung) abgeschlossen. */
    val setupCompleted: Boolean = false,

    /** Soll der DNS-Filter laufen? Wird beim Abschluss der Einrichtung gesetzt. */
    val filterEnabled: Boolean = false,

    /**
     * Eigene zusätzlich gesperrte Domains → Zeitpunkt des Hinzufügens
     * (epoch ms). Der Zeitpunkt erlaubt das kostenlose Rückgängigmachen
     * eines Tippfehlers innerhalb von [UNDO_WINDOW_MS].
     */
    val customBlockedDomains: Map<String, Long> = emptyMap(),

    /**
     * URL-Muster für Chromes `URLBlocklist`-Richtlinie (z. B.
     * `reddit.com/r/xyz`) → Zeitpunkt des Hinzufügens. Wirkt nur in Chrome,
     * dafür auch auf Pfad-Ebene.
     */
    val blockedUrlPatterns: Map<String, Long> = emptyMap(),

    /** SafeSearch für Google, Bing und DuckDuckGo per DNS erzwingen. */
    val safeSearchEnforced: Boolean = true,

    /** YouTube "Eingeschränkter Modus" per DNS erzwingen. */
    val youtubeRestricted: Boolean = true,

    /** Ende einer per Notfallcode gestarteten Pause (epoch ms), 0 = keine. */
    val pauseUntilEpochMs: Long = 0L,

    /**
     * Ab wann die beantragte vollständige Aufhebung bestätigt werden darf
     * (epoch ms), 0 = keine Aufhebung beantragt.
     */
    val removalEffectiveAtEpochMs: Long = 0L,

    /** Schutz wurde vollständig aufgehoben (Device Owner entfernt). */
    val protectionRemoved: Boolean = false,

    /**
     * Fallback für Android Auto: Filter pausieren, solange das Handy mit
     * einem Auto verbunden ist. Standard aus, weil Android Auto zuerst über
     * die Ausnahme im VPN laufen soll (siehe [ExemptPackages]).
     */
    val pauseDuringAndroidAuto: Boolean = false,

    /**
     * Entwicklermodus: ADB und Entwickleroptionen bleiben dauerhaft erlaubt.
     * Filter und alle anderen Sperren laufen weiter.
     */
    val developerMode: Boolean = false,
) {
    fun isPaused(nowMs: Long): Boolean = pauseUntilEpochMs > nowMs

    fun isRemovalPending(): Boolean = removalEffectiveAtEpochMs > 0L

    companion object {
        /** Innerhalb dieser Zeit darf ein frisch hinzugefügter Eintrag ohne Code wieder weg. */
        const val UNDO_WINDOW_MS: Long = 10L * 60 * 1000
    }
}
