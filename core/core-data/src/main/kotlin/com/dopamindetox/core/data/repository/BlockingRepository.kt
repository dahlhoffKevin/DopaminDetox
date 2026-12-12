package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.data.model.Difficulty
import kotlinx.coroutines.flow.Flow

/**
 * Schnittstelle für die Blocklist-Verwaltung.
 *
 * Wichtig: [isBlockedSync] muss synchron sein, weil der
 * AccessibilityService im `onAccessibilityEvent`-Callback keine garantierte
 * Coroutine-Umgebung hat. Die Implementierung hält dafür einen
 * In-Memory-Cache, der aus der DB gespeist wird.
 */
interface BlockingRepository {

    /** Reaktiver Stream aller geblockten Apps, neueste zuerst. */
    fun observeBlockedApps(): Flow<List<BlockedAppEntity>>

    /**
     * Synchroner Lookup — bewusst entkoppelt vom DB-Round-Trip. Wenn der
     * Cache noch kalt ist (Service startet vor Repository-Init), liefert
     * er falsch-negativ. Das ist akzeptabel: in dem Moment hatte der User
     * eh keine Chance, etwas zu blocken.
     */
    fun isBlockedSync(packageName: String): Boolean

    suspend fun get(packageName: String): BlockedAppEntity?

    suspend fun addBlock(packageName: String, difficulty: Difficulty = Difficulty.Default)

    suspend fun removeBlock(packageName: String)
}
