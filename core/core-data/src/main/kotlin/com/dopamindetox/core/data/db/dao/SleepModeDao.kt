package com.dopamindetox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dopamindetox.core.data.db.entity.SleepModeConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepModeDao {

    @Query("SELECT * FROM sleep_mode_config WHERE id = :id LIMIT 1")
    fun observe(id: Int = SleepModeConfigEntity.SINGLE_ROW_ID): Flow<SleepModeConfigEntity?>

    @Query("SELECT * FROM sleep_mode_config WHERE id = :id LIMIT 1")
    suspend fun get(id: Int = SleepModeConfigEntity.SINGLE_ROW_ID): SleepModeConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SleepModeConfigEntity)
}
