package com.dopamindetox.core.data.model

/**
 * Klassifizierung einer Settings-Änderung nach ihrer Wirkung auf die
 * Friktion der App.
 *
 *  - [HARDENING]  — Die Änderung macht die App **strenger**. Wird sofort
 *                   angewendet, ohne Cooldown. Beispiel: App zur Blocklist
 *                   hinzufügen, Difficulty hochsetzen, Sleep-Mode-Fenster
 *                   vergrößern.
 *
 *  - [SOFTENING]  — Die Änderung macht die App **leichter umgehbar**.
 *                   Erzeugt ein [PendingChangeEntity] mit Cooldown
 *                   (Default 24h) plus Passphrase-Doppelbestätigung.
 *                   Beispiel: App aus Blocklist entfernen, Difficulty
 *                   absenken, Grant-Dauer hochsetzen.
 *
 *  - [CRITICAL]   — Die Änderung **hebelt einen ganzen Schutzmechanismus
 *                   aus**. Cooldown 48h, ansonsten gleicher Flow wie
 *                   [SOFTENING]. Beispiel: Sleep Mode komplett aus,
 *                   DNS-VPN deaktivieren (Phase 4), Accessibility-Service
 *                   deaktivieren (Phase 5).
 *
 * Hinweis: DESIGN.md §12 listet "Verringerung = SOFTENING" pauschal für
 * mehrere Settings — das stimmt semantisch nicht überall. Wir entscheiden
 * pragmatisch nach Wirkrichtung: jede Aktion, die *Friktion reduziert*
 * (Block weg, Aufgabe leichter, längerer ungestörter Zugriff) ist
 * SOFTENING; jede Aktion, die *Friktion erhöht*, ist HARDENING.
 */
enum class ChangeImpact {
    HARDENING,
    SOFTENING,
    CRITICAL,
}
