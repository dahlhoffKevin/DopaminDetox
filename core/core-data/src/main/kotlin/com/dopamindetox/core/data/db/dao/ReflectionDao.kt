package com.dopamindetox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.dopamindetox.core.data.db.entity.ReflectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReflectionDao {

    @Query("SELECT * FROM reflection_entries ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ReflectionEntity>>

    @Query(
        """
        SELECT * FROM reflection_entries
        WHERE response LIKE '%' || :query || '%' OR prompt LIKE '%' || :query || '%'
        ORDER BY timestamp DESC
        """,
    )
    fun search(query: String): Flow<List<ReflectionEntity>>

    @Insert
    suspend fun insert(entity: ReflectionEntity): Long

    @Query("DELETE FROM reflection_entries WHERE id = :id")
    suspend fun delete(id: Long)
}
