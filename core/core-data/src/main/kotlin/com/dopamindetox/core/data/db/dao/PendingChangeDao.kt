package com.dopamindetox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.model.PendingStatus
import kotlinx.coroutines.flow.Flow

/**
 * Dao für [PendingChangeEntity].
 *
 * Auffälligkeiten:
 *  - `observePending` filtert auf `status == PENDING` und sortiert nach
 *    nächstem effective-Zeitpunkt — die Settings-UI zeigt die Liste so.
 *  - `getDueBefore` ist die Worker-Query: alle PENDINGs, deren
 *    effectiveAt schon erreicht ist (catch-up nach Reboot / Doze).
 *  - `updateStatus` ist suspend — die Statuswechsel passieren in
 *    [CooldownManager]-Coroutines, nicht aus Flow-Subscriptions.
 */
@Dao
interface PendingChangeDao {

    @Query(
        """
        SELECT * FROM pending_changes
        WHERE status = 'PENDING'
        ORDER BY effectiveAt ASC
        """,
    )
    fun observePending(): Flow<List<PendingChangeEntity>>

    @Query("SELECT * FROM pending_changes WHERE id = :id")
    suspend fun getById(id: Long): PendingChangeEntity?

    @Query(
        """
        SELECT * FROM pending_changes
        WHERE status = 'PENDING' AND effectiveAt <= :nowMillis
        """,
    )
    suspend fun getDueBefore(nowMillis: Long): List<PendingChangeEntity>

    @Query("UPDATE pending_changes SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: PendingStatus)

    /**
     * Markiert alle PENDING-Einträge älter als [olderThanMillis] (auf
     * `requestedAt` bezogen) als CANCELLED. Wird vom täglichen
     * Expiration-Worker aufgerufen, um Pending Changes, die nie bestätigt
     * wurden, nicht endlos liegen zu lassen.
     */
    @Query(
        """
        UPDATE pending_changes
        SET status = 'CANCELLED'
        WHERE status = 'PENDING' AND requestedAt < :olderThanMillis
        """,
    )
    suspend fun expireOlderThan(olderThanMillis: Long): Int

    @Insert
    suspend fun insert(entity: PendingChangeEntity): Long
}
