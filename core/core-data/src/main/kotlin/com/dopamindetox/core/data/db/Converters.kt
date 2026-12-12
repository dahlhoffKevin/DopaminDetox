package com.dopamindetox.core.data.db

import androidx.room.TypeConverter
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.data.model.ChangeType
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.model.Outcome
import com.dopamindetox.core.data.model.PendingStatus

/**
 * Room-TypeConverter — primitive Repräsentationen für Enums und Sets.
 *
 * Enums werden als Strings persistiert (Name, nicht Ordinal):
 *  - lesbar bei DB-Inspektion
 *  - resilient gegen Umsortierung in der Enum-Definition
 *  - Renames müssen wir via Migration handhaben — okay so.
 *
 * Sets von ChallengeType werden CSV-serialisiert (Kommagetrennt). Kein
 * JSON, kein Moshi — weniger Abhängigkeiten, und der Wertebereich ist
 * geschlossen (vier Werte).
 */
class Converters {

    @TypeConverter
    fun difficultyToString(value: Difficulty): String = value.name

    @TypeConverter
    fun stringToDifficulty(value: String): Difficulty =
        runCatching { Difficulty.valueOf(value) }.getOrDefault(Difficulty.Default)

    @TypeConverter
    fun challengeTypeToString(value: ChallengeType): String = value.name

    @TypeConverter
    fun stringToChallengeType(value: String): ChallengeType =
        runCatching { ChallengeType.valueOf(value) }.getOrDefault(ChallengeType.MATH)

    @TypeConverter
    fun outcomeToString(value: Outcome): String = value.name

    @TypeConverter
    fun stringToOutcome(value: String): Outcome =
        runCatching { Outcome.valueOf(value) }.getOrDefault(Outcome.CANCELLED)

    @TypeConverter
    fun challengeTypeSetToString(value: Set<ChallengeType>): String =
        value.joinToString(separator = ",") { it.name }

    @TypeConverter
    fun stringToChallengeTypeSet(value: String): Set<ChallengeType> =
        if (value.isBlank()) emptySet()
        else value.split(',')
            .mapNotNull { token -> runCatching { ChallengeType.valueOf(token.trim()) }.getOrNull() }
            .toSet()

    @TypeConverter
    fun changeTypeToString(value: ChangeType): String = value.name

    @TypeConverter
    fun stringToChangeType(value: String): ChangeType =
        // Fallback auf einen harmlosen Default — unbekannte Werte aus alten
        // Builds / korrupten DBs sollen nicht zum Crash führen. Wir
        // interpretieren sie als "Block-Removal", was die UI in der
        // Pending-Liste höchstens unscharf anzeigen würde.
        runCatching { ChangeType.valueOf(value) }
            .getOrDefault(ChangeType.REMOVE_FROM_BLOCKLIST)

    @TypeConverter
    fun changeImpactToString(value: ChangeImpact): String = value.name

    @TypeConverter
    fun stringToChangeImpact(value: String): ChangeImpact =
        runCatching { ChangeImpact.valueOf(value) }.getOrDefault(ChangeImpact.SOFTENING)

    @TypeConverter
    fun pendingStatusToString(value: PendingStatus): String = value.name

    @TypeConverter
    fun stringToPendingStatus(value: String): PendingStatus =
        runCatching { PendingStatus.valueOf(value) }.getOrDefault(PendingStatus.CANCELLED)
}
