package com.dopamindetox.core.data.model

/**
 * Verfügbare Challenge-Typen.
 *
 * Phase 2A: nur MATH ist in der App registriert. Die anderen sind im
 * Schema vorhanden, damit Phase 2B sie ohne DB-Migration aktivieren kann.
 */
enum class ChallengeType {
    /** Multiplikation zweier zweistelliger Zahlen. */
    MATH,

    /** 90s geführte Atemübung (Phase 2B). */
    BREATHING,

    /** Freitext: "Was suchst du gerade?" (Phase 2B). */
    REFLECTION,

    /** Reine Wartezeit, 30s Fortschrittsring (Phase 2B). */
    WAIT,
}
