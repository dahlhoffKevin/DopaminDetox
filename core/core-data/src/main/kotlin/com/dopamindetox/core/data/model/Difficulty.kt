package com.dopamindetox.core.data.model

/**
 * Schwierigkeitsstufen für Challenges.
 *
 * Phase 2A: nur MEDIUM ist tatsächlich implementiert (zwei zweistellige
 * Zahlen multiplizieren). EASY und HARD existieren im Schema, damit Phase 2B
 * ohne Migration zuschalten kann.
 *
 * Wertebereich pro Stufe (siehe DESIGN.md §7):
 *  - EASY:   einstellig × zweistellig
 *  - MEDIUM: zweistellig × zweistellig
 *  - HARD:   zweistellig × dreistellig + Reflection-Pflicht
 */
enum class Difficulty {
    EASY,
    MEDIUM,
    HARD,
    ;

    companion object {
        val Default: Difficulty = MEDIUM
    }
}
