package com.dopamindetox.feature.cooldown.domain

/**
 * Ergebnis-Typen für [CooldownManager.request] / [CooldownManager.confirm].
 *
 * Bewusst als sealed class mit konkreten Sub-Typen statt simplem `Boolean`,
 * damit die UI weiß, *warum* etwas fehlgeschlagen ist (Passphrase falsch
 * vs. Pending nicht gefunden vs. Cooldown noch nicht abgelaufen).
 */
sealed class CooldownResult {

    /**
     * Eine neue Pending Change wurde angelegt. [pendingId] ist die ID in der
     * `pending_changes`-Tabelle, [effectiveAtMillis] der Zeitpunkt, zu dem
     * der User per Notification re-bestätigen darf.
     */
    data class Scheduled(
        val pendingId: Long,
        val effectiveAtMillis: Long,
    ) : CooldownResult()

    /** Eine SOFTENING/CRITICAL-Änderung wurde nach Re-Confirm erfolgreich angewendet. */
    data object Applied : CooldownResult()

    /** Passphrase war falsch — UI zeigt Fehler, lässt erneut versuchen. */
    data object WrongPassphrase : CooldownResult()

    /** Cooldown läuft noch — `effectiveAt` liegt in der Zukunft. */
    data class NotYetEffective(val effectiveAtMillis: Long) : CooldownResult()

    /** Pending existiert nicht (mehr) — eingedeutscht: schon angewendet, gecancelt oder expired. */
    data object Unknown : CooldownResult()

    /** Pending-Eintrag in der DB ist korrupt (unbekannter Typ, kaputter Payload). */
    data object Corrupt : CooldownResult()
}
