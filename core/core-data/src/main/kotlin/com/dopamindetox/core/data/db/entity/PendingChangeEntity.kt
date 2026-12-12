package com.dopamindetox.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.data.model.ChangeType
import com.dopamindetox.core.data.model.PendingStatus

/**
 * Eine aufweichende Settings-Änderung, die noch nicht wirksam ist.
 *
 * Schema-Skizze in DESIGN.md §9.1. Felder leicht angepasst:
 *  - `requestedAt` und `effectiveAt` sind `Long` (Epoch-Millis), nicht
 *    `Instant` — konsistent mit `AttemptEntity.timestamp`.
 *  - `payload` ist ein einfacher String, dessen Format vom [type]
 *    abhängt (siehe Tabelle in [com.dopamindetox.core.data.model.ChangeType]).
 *
 * Indices auf `status` und `effectiveAt` — die zwei häufigsten Filter
 * (Settings-UI fragt PENDING ab, Worker fragt fällige Pendings ab).
 */
@Entity(
    tableName = "pending_changes",
    indices = [
        Index("status"),
        Index("effectiveAt"),
    ],
)
data class PendingChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: ChangeType,
    val payload: String,
    val requestedAt: Long,
    val effectiveAt: Long,
    val impact: ChangeImpact,
    val status: PendingStatus,
)
