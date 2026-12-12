package com.dopamindetox.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.model.Outcome

/**
 * Ein einzelner Challenge-Versuch.
 *
 * Indices auf `packageName` und `timestamp` — die zwei häufigsten Filter
 * für Stats-Queries (Phase 2B Dashboard, Phase 6 Weekly Summary).
 *
 * `durationMs` misst vom Shield-Erscheinen bis zum Outcome — interessant
 * für Friction-Tuning ("löse ich die Aufgabe in 3s oder 15s, also ist
 * der Bypass-Reflex stark oder schwach?").
 */
@Entity(
    tableName = "attempts",
    indices = [
        Index("packageName"),
        Index("timestamp"),
    ],
)
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val challengeType: ChallengeType,
    val difficulty: Difficulty,
    val outcome: Outcome,
    val timestamp: Long,
    val durationMs: Long,
)
