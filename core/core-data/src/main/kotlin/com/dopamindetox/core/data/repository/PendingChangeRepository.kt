package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.dao.PendingChangeDao
import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.data.model.ChangeType
import com.dopamindetox.core.data.model.PendingStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * Persistenz-Layer für aufweichende Settings-Änderungen.
 *
 * Wird *nur* vom `CooldownManager` (feature-cooldown) aufgerufen — die
 * Settings-UI redet nicht direkt mit dem Repository, sondern beantragt
 * Änderungen über den Manager. Das verhindert, dass irgendwo in der App
 * ein Pending umgangen wird.
 *
 * Phase-3-Scope:
 *  - Anlegen einer neuen Pending Change (Status PENDING)
 *  - Beobachten der aktiven Pendings (für Settings-UI)
 *  - Status-Wechsel zu APPLIED / CANCELLED
 *  - Catch-up für fällige Pendings nach Reboot/Doze
 *  - Expiration alter Pendings (>7 Tage ohne Confirm)
 */
interface PendingChangeRepository {

    fun observePending(): Flow<List<PendingChangeEntity>>

    suspend fun getById(id: Long): PendingChangeEntity?

    suspend fun create(
        type: ChangeType,
        payload: String,
        impact: ChangeImpact,
        requestedAt: Long,
        effectiveAt: Long,
    ): Long

    suspend fun markApplied(id: Long)

    suspend fun cancel(id: Long)

    suspend fun getDueBefore(nowMillis: Long): List<PendingChangeEntity>

    suspend fun expireOlderThan(olderThanMillis: Long): Int
}

@Singleton
class PendingChangeRepositoryImpl @Inject constructor(
    private val dao: PendingChangeDao,
) : PendingChangeRepository {

    override fun observePending(): Flow<List<PendingChangeEntity>> = dao.observePending()

    override suspend fun getById(id: Long): PendingChangeEntity? = dao.getById(id)

    override suspend fun create(
        type: ChangeType,
        payload: String,
        impact: ChangeImpact,
        requestedAt: Long,
        effectiveAt: Long,
    ): Long = dao.insert(
        PendingChangeEntity(
            type = type,
            payload = payload,
            requestedAt = requestedAt,
            effectiveAt = effectiveAt,
            impact = impact,
            status = PendingStatus.PENDING,
        ),
    )

    override suspend fun markApplied(id: Long) {
        dao.updateStatus(id, PendingStatus.APPLIED)
    }

    override suspend fun cancel(id: Long) {
        dao.updateStatus(id, PendingStatus.CANCELLED)
    }

    override suspend fun getDueBefore(nowMillis: Long): List<PendingChangeEntity> =
        dao.getDueBefore(nowMillis)

    override suspend fun expireOlderThan(olderThanMillis: Long): Int =
        dao.expireOlderThan(olderThanMillis)
}
