package com.dopamindetox.feature.blocking.challenge

import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty

/**
 * Eine konkret zu lösende Challenge. Wird vom [ChallengeEngine] erzeugt
 * und vom [ChallengeHost] gerendert.
 *
 * DESIGN.md §6.3 skizziert ein Interface mit `@Composable fun Render(...)`.
 * Wir bevorzugen sealed Datentypen + zentralen Dispatcher (ChallengeHost),
 * weil das in Compose besser harmoniert (kein Render-in-Interface-Lifecycle,
 * `remember`/`hiltViewModel` sauber pro Sub-Composable, leichter zu testen).
 *
 * Jede Variante carriert die für ihre Anzeige nötigen Parameter — alle
 * weiteren Daten (Schwierigkeits-Defaults pro Stufe etc.) leben in den
 * Composables selbst (§7.1–§7.4).
 *
 * [Combined] entsteht ab ≥5 Versuchen/Stunde (DESIGN §7.5): Math HARD und
 * Wait HARD hintereinander. Der Host führt die Liste sequenziell aus und
 * meldet erst Erfolg, wenn alle Teil-Challenges gelöst sind. Abbruch
 * irgendwo mittendrin meldet `Cancelled` für die gesamte Combo.
 */
sealed interface Challenge {

    /** Welcher Tab in den Stats später zugeordnet wird. */
    val type: ChallengeType

    /** Tatsächlich gerenderter Schwierigkeitsgrad (nach Eskalation). */
    val difficulty: Difficulty

    /**
     * Multiplikation oder lineare Gleichung. §7.1.
     */
    data class Math(
        override val difficulty: Difficulty,
    ) : Challenge {
        override val type: ChallengeType = ChallengeType.MATH
    }

    /**
     * Geführte Atemübung. §7.2.
     */
    data class Breathing(
        override val difficulty: Difficulty,
        /** Wenn true, läuft ein dezenter Atem-Cue mit. Aus AppSettings. */
        val audioEnabled: Boolean = false,
    ) : Challenge {
        override val type: ChallengeType = ChallengeType.BREATHING
    }

    /**
     * Freitext-Reflexion, gespeichert ins Journal. §7.3.
     *
     * Carriert den Package-Namen, damit das ViewModel die ReflectionEntity
     * korrekt verknüpfen kann. Falls der Aufrufer den Package-Namen nicht
     * kennt (z.B. Preview), darf hier `""` stehen — die Speicherung wird
     * dann übersprungen.
     */
    data class Reflection(
        override val difficulty: Difficulty,
        val packageName: String,
    ) : Challenge {
        override val type: ChallengeType = ChallengeType.REFLECTION
    }

    /**
     * Reine Wartezeit. §7.4.
     */
    data class Wait(
        override val difficulty: Difficulty,
    ) : Challenge {
        override val type: ChallengeType = ChallengeType.WAIT
    }

    /**
     * Mehrere Challenges sequenziell. Aktuell nur über Eskalation erzeugt
     * (Math HARD → Wait HARD). Wenn die Liste leer ist, meldet der Host
     * sofort Success — das wäre aber ein Bug im Engine.
     */
    data class Combined(
        val steps: List<Challenge>,
    ) : Challenge {
        init {
            require(steps.isNotEmpty()) { "Combined challenge braucht mindestens einen Schritt" }
            require(steps.none { it is Combined }) { "Verschachtelte Combined sind verboten" }
        }

        /** Für Statistik: der härteste Anteil zählt. */
        override val type: ChallengeType = steps.last().type
        override val difficulty: Difficulty =
            steps.maxByOrNull { it.difficulty.ordinal }?.difficulty ?: Difficulty.HARD
    }
}
