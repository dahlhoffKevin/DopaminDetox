package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.dao.ReflectionDao
import com.dopamindetox.core.data.db.entity.ReflectionEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface ReflectionRepository {
    /** Alle Reflexionen, neueste zuerst (Journal Mode Default-Sortierung). */
    fun observeAll(): Flow<List<ReflectionEntity>>

    /**
     * Volltext-Suche über `prompt` und `response`. Leerer Query wird
     * auf [observeAll] gemappt — das Journal soll bei leerem Suchfeld
     * eben alle Einträge zeigen.
     */
    fun search(query: String): Flow<List<ReflectionEntity>>

    /**
     * Speichert eine Reflexion. Liefert die generierte Row-ID, falls der
     * Aufrufer sie braucht (aktuell nutzt das niemand, aber günstig
     * mitnehmen).
     */
    suspend fun add(packageName: String, prompt: String, response: String): Long

    suspend fun delete(id: Long)
}

@Singleton
class ReflectionRepositoryImpl @Inject constructor(
    private val dao: ReflectionDao,
) : ReflectionRepository {

    override fun observeAll(): Flow<List<ReflectionEntity>> = dao.observeAll()

    override fun search(query: String): Flow<List<ReflectionEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) dao.observeAll() else dao.search(trimmed)
    }

    override suspend fun add(packageName: String, prompt: String, response: String): Long =
        dao.insert(
            ReflectionEntity(
                packageName = packageName,
                prompt = prompt,
                response = response,
                timestamp = System.currentTimeMillis(),
            ),
        )

    override suspend fun delete(id: Long) = dao.delete(id)
}
