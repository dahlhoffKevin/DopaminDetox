package com.dopamindetox.core.data.model

/**
 * Lebenszyklus einer Pending Change.
 *
 *  - [PENDING]   — Erstellt, wartet auf `effectiveAt`. Sichtbar in der
 *                  Settings-UI mit Restzeit-Countdown.
 *  - [APPLIED]   — Die Änderung wurde nach Notification + Re-Confirm
 *                  durch den Cooldown-Manager wirksam.
 *  - [CANCELLED] — Der Nutzer hat die Änderung abgebrochen oder sie ist
 *                  durch [PendingExpirationWorker] (>7 Tage ohne
 *                  Confirm) verfallen.
 *
 * Wir behalten APPLIED/CANCELLED-Einträge für eine Weile (purge per
 * separater Wartung), damit das Journal nachvollziehbar bleibt — die
 * Settings-UI filtert auf `PENDING`.
 */
enum class PendingStatus {
    PENDING,
    APPLIED,
    CANCELLED,
}
