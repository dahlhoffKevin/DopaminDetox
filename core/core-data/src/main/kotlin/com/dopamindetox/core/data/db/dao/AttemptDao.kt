package com.dopamindetox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.dopamindetox.core.data.db.entity.AttemptEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttemptDao {

    @Query("SELECT * FROM attempts ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<AttemptEntity>>

    @Query(
        """
        SELECT * FROM attempts
        WHERE packageName = :packageName AND timestamp >= :sinceMillis
        ORDER BY timestamp DESC
        """,
    )
    suspend fun getForAppSince(packageName: String, sinceMillis: Long): List<AttemptEntity>

    @Query("SELECT COUNT(*) FROM attempts WHERE timestamp >= :sinceMillis")
    fun observeCountSince(sinceMillis: Long): Flow<Int>

    @Insert
    suspend fun insert(entity: AttemptEntity): Long
}
