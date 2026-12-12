package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.dao.BlockedAppDao
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Singleton
class BlockingRepositoryImpl @Inject constructor(
    private val dao: BlockedAppDao,
) : BlockingRepository {

    // Dedizierter Scope für den Cache-Updater. Lebt so lange wie der Singleton.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // In-Memory-Cache: Set<packageName>. Wird vom AccessibilityService
    // *synchron* abgefragt, daher die StateFlow-Konstruktion.
    private val cache: StateFlow<Set<String>> = dao.observeAll()
        .map { rows -> rows.mapTo(HashSet()) { it.packageName } as Set<String> }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = warmStart(),
        )

    /**
     * Cold-Start-Fallback: liest die Tabelle einmal synchron, damit der
     * AccessibilityService nach App-Restart sofort korrekt urteilen kann.
     * Falls Room hier blockiert (sehr selten), fällt der Cache auf leer
     * zurück — Worst Case: ein Aufruf nach Restart kommt durch ohne Shield.
     */
    private fun warmStart(): Set<String> = try {
        dao.getAllPackagesSync().toHashSet()
    } catch (t: Throwable) {
        emptySet()
    }

    override fun observeBlockedApps(): Flow<List<BlockedAppEntity>> = dao.observeAll()

    override fun isBlockedSync(packageName: String): Boolean =
        packageName in cache.value

    override suspend fun get(packageName: String): BlockedAppEntity? = dao.get(packageName)

    override suspend fun addBlock(packageName: String, difficulty: Difficulty) {
        dao.upsert(
            BlockedAppEntity(
                packageName = packageName,
                addedAt = System.currentTimeMillis(),
                baseDifficulty = difficulty,
                enabledChallengeTypes = setOf(ChallengeType.MATH),
            ),
        )
    }

    override suspend fun removeBlock(packageName: String) {
        dao.delete(packageName)
    }

    /** Nur sichtbar, damit der Cache als StateFlow auch außen lesbar ist (z.B. Debug). */
    fun observeCache(): StateFlow<Set<String>> = cache
}
