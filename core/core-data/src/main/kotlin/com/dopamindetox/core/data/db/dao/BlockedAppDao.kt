package com.dopamindetox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {

    @Query("SELECT * FROM blocked_apps ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<BlockedAppEntity>>

    /**
     * Synchroner Read — wird vom AccessibilityService genutzt, der keine
     * Coroutine-Scope-Garantie hat. Bevorzugt aus dem In-Memory-Cache des
     * Repository lesen; dieser DAO-Pfad ist Fallback bei Cold-Start.
     */
    @Query("SELECT packageName FROM blocked_apps")
    fun getAllPackagesSync(): List<String>

    @Query("SELECT * FROM blocked_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun get(packageName: String): BlockedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BlockedAppEntity)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}
