package com.dopamindetox.feature.blocking.challenge

import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import kotlin.random.Random

/**
 * Reine Funktions-Helfer für den ChallengeEngine. Bewusst objektlos und
 * deterministisch (Random wird injiziert), damit das gut testbar bleibt.
 *
 * DESIGN.md §6.8 / §7 / §7.5 definieren die Eskalations-Schwellen:
 *
 *  - Base-Difficulty (pro App) eskaliert auf HARD ab ≥3 Versuchen
 *    in der letzten Stunde.
 *  - Ab ≥5 Versuchen in der letzten Stunde gibt es eine kombinierte
 *    Challenge: Math HARD + Wait HARD.
 *  - Sleep Mode halbiert beide Schwellen (auf ≥2 und ≥3) und zwingt
 *    HARD unabhängig vom Versuchszähler.
 *  - Reflection ist im Sleep Mode doppelt so wahrscheinlich.
 */
object EscalationLogic {

    /** Normale Schwelle, ab der Single-Challenge auf HARD eskaliert. */
    const val HARD_THRESHOLD: Int = 3

    /** Normale Schwelle, ab der die Combined-Challenge greift. */
    const val COMBO_THRESHOLD: Int = 5

    /**
     * Reflection-Boost im Sleep Mode (Faktor "doppelt so wahrscheinlich"
     * gemäß DESIGN §6.8). Wir bilden das ab, indem wir Reflection
     * doppelt im Auswahl-Pool vertreten lassen.
     */
    const val SLEEP_REFLECTION_WEIGHT: Int = 2

    /**
     * Schwierigkeitsstufe nach Eskalations-Regeln.
     *
     * Sleep Mode überschreibt die Base-Difficulty komplett auf HARD —
     * das ist die "Abendhärtung" aus §6.8 und sticht jede App-Konfiguration.
     */
    fun escalate(
        base: Difficulty,
        recentCount: Int,
        sleepActive: Boolean,
    ): Difficulty {
        if (sleepActive) return Difficulty.HARD
        val threshold = HARD_THRESHOLD
        return if (recentCount >= threshold) Difficulty.HARD else base
    }

    /**
     * `true`, wenn die Combined-Challenge greifen soll. Sleep-Mode halbiert
     * die Schwelle (aufgerundet ergibt sich aus 5/2 = 3 — anders gesagt:
     * im Sleep-Mode kommt die Combo eine Stufe früher).
     */
    fun shouldCombine(recentCount: Int, sleepActive: Boolean): Boolean {
        val threshold = if (sleepActive) (COMBO_THRESHOLD + 1) / 2 else COMBO_THRESHOLD
        return recentCount >= threshold
    }

    /**
     * Wählt einen Challenge-Typ aus dem in der App-Konfiguration
     * freigeschalteten Pool. Im Sleep-Mode bekommt REFLECTION zusätzliches
     * Gewicht.
     *
     * Fällt auf MATH zurück, wenn der Pool leer ist (defensiv — sollte nie
     * passieren, weil BlockedAppEntity.enabledChallengeTypes mindestens
     * MATH enthält).
     */
    fun pickType(
        enabled: Set<ChallengeType>,
        sleepActive: Boolean,
        random: Random,
    ): ChallengeType {
        if (enabled.isEmpty()) return ChallengeType.MATH
        val weighted = buildList {
            enabled.forEach { type ->
                add(type)
                if (sleepActive && type == ChallengeType.REFLECTION) {
                    repeat(SLEEP_REFLECTION_WEIGHT - 1) { add(type) }
                }
            }
        }
        return weighted[random.nextInt(weighted.size)]
    }
}
