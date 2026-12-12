package com.dopamindetox.core.data.model

/**
 * Typisierung einer aufweichenden Settings-Änderung.
 *
 * Nur SOFTENING/CRITICAL-Aktionen landen je als [PendingChangeEntity] in
 * der Datenbank — HARDENING geht direkt durch das jeweilige Repository
 * und braucht kein Tracking.
 *
 * Der `payload`-String pro Pending Change wird je nach Type interpretiert:
 *
 *  | Type                            | Payload-Schema           | Beispiel              |
 *  |---------------------------------|--------------------------|-----------------------|
 *  | REMOVE_FROM_BLOCKLIST           | "<packageName>"          | "com.instagram.android"|
 *  | LOWER_DEFAULT_DIFFICULTY        | "<Difficulty.name>"      | "EASY"                |
 *  | INCREASE_GRANT_DURATION         | "<seconds>"              | "600"                 |
 *  | SHRINK_SLEEP_WINDOW             | "<startMin>:<endMin>"    | "1380:300"            |
 *  | DISABLE_SLEEP_MODE              | ""                       | (leer)                |
 *  | DISABLE_ADULT_BLOCK             | ""                       | (leer)                |
 *  | PAUSE_ACCESSIBILITY_PROTECTION  | ""                       | (leer)                |
 *
 * Neue Typen können hier ergänzt werden ohne Migration — Room speichert
 * den enum als String, und der TypeConverter fällt auf einen sicheren
 * Default zurück, falls ein unbekannter Wert im Storage steht.
 */
enum class ChangeType {
    REMOVE_FROM_BLOCKLIST,
    LOWER_DEFAULT_DIFFICULTY,
    INCREASE_GRANT_DURATION,
    SHRINK_SLEEP_WINDOW,
    DISABLE_SLEEP_MODE,
    DISABLE_ADULT_BLOCK,
    PAUSE_ACCESSIBILITY_PROTECTION,
}
