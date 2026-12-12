package com.dopamindetox.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.dopamindetox.core.data.db.dao.AttemptDao
import com.dopamindetox.core.data.db.dao.BlockedAppDao
import com.dopamindetox.core.data.db.dao.PendingChangeDao
import com.dopamindetox.core.data.db.dao.ReflectionDao
import com.dopamindetox.core.data.db.dao.SleepModeDao
import com.dopamindetox.core.data.db.entity.AttemptEntity
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.db.entity.ReflectionEntity
import com.dopamindetox.core.data.db.entity.SleepModeConfigEntity

/**
 * Zentrale Room-Datenbank der App.
 *
 * Phase 2A startete mit Schema-Version 1. Phase 3 ergänzt die Tabelle
 * `pending_changes` für den Cooldown-Flow (siehe DESIGN.md §6.5) — daher
 * Version 2 + Migration_1_2 in [DatabaseModule].
 *
 * SQLCipher und `dns_blocks` (Phase 4) folgen in einer späteren Migration.
 *
 * Schema-Export ist im Gradle-Modul aktiviert (`schemas/`).
 */
@Database(
    entities = [
        BlockedAppEntity::class,
        AttemptEntity::class,
        ReflectionEntity::class,
        SleepModeConfigEntity::class,
        PendingChangeEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class DopaminDetoxDatabase : RoomDatabase() {

    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun attemptDao(): AttemptDao
    abstract fun reflectionDao(): ReflectionDao
    abstract fun sleepModeDao(): SleepModeDao
    abstract fun pendingChangeDao(): PendingChangeDao

    companion object {
        const val NAME: String = "dopamindetox.db"
    }
}
