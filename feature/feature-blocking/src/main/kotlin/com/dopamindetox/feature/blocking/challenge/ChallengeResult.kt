package com.dopamindetox.feature.blocking.challenge

/**
 * Ausgang einer einzelnen Challenge bzw. einer kompletten Combo.
 *
 *  - [Success]:   alles korrekt gelöst, der Grant darf ausgestellt werden.
 *  - [Cancelled]: User hat manuell abgebrochen — als CANCELLED in den
 *                 Attempts protokolliert.
 *
 * Wir bilden "Failed" hier *nicht* als eigenen Result-Status ab. Stattdessen
 * passiert Failure innerhalb der jeweiligen Challenge selbst: bei Math
 * kommt automatisch eine neue Aufgabe, bei Reflection erlaubt das Re-Edit
 * weiter zu schreiben. Wer wirklich nicht weiterkommt, drückt "Schließen"
 * → Cancelled. Outcome.FAILED in der DB ist Phase 6-Material (Detektion
 * "User hat aufgegeben, aber nicht Schließen geklickt").
 */
sealed interface ChallengeResult {
    data object Success : ChallengeResult
    data object Cancelled : ChallengeResult
}
