package com.dopamindetox.core.data.model

/**
 * Ausgang eines Challenge-Versuchs.
 *
 *  - SUCCESS:    Aufgabe gelöst, Grant wurde ausgestellt.
 *  - CANCELLED:  User hat über den "Schließen"-Button abgebrochen.
 *               (Häufigstes Outcome — das ist der gewünschte Pfad: kurz
 *               innegehalten, Reflex unterbrochen, freiwillig aufgehört.)
 *  - FAILED:     Mehrfach falsche Antwort, keine neue Aufgabe versucht.
 *  - ABANDONED:  User hat App komplett verlassen (Home-Press von außerhalb,
 *               Telefonat etc.) — wir können nicht zwischen "absichtlich"
 *               und "abgelenkt" unterscheiden.
 */
enum class Outcome {
    SUCCESS,
    CANCELLED,
    FAILED,
    ABANDONED,
}
