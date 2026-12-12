package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.dao.SleepModeDao
import com.dopamindetox.core.data.db.entity.SleepModeConfigEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SleepModeRepository {
    fun observeConfig(): Flow<SleepModeConfigEntity>
    suspend fun get(): SleepModeConfigEntity
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setWindow(startMinutes: Int, endMinutes: Int)
}

@Singleton
class SleepModeRepositoryImpl @Inject constructor(
    private val dao: SleepModeDao,
) : SleepModeRepository {

    override fun observeConfig(): Flow<SleepModeConfigEntity> =
        dao.observe().map { it ?: SleepModeConfigEntity.Default }

    override suspend fun get(): SleepModeConfigEntity =
        dao.get() ?: SleepModeConfigEntity.Default

    override suspend fun setEnabled(enabled: Boolean) {
        val current = dao.get() ?: SleepModeConfigEntity.Default
        dao.upsert(current.copy(enabled = enabled))
    }

    override suspend fun setWindow(startMinutes: Int, endMinutes: Int) {
        require(startMinutes in 0..1439) { "startMinutes muss in [0, 1439] liegen" }
        require(endMinutes in 0..1439) { "endMinutes muss in [0, 1439] liegen" }
        val current = dao.get() ?: SleepModeConfigEntity.Default
        dao.upsert(current.copy(startMinutes = startMinutes, endMinutes = endMinutes))
    }
}
