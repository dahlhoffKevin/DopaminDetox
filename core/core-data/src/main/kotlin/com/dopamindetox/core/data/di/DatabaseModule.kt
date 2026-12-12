package com.dopamindetox.core.data.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dopamindetox.core.data.db.DopaminDetoxDatabase
import com.dopamindetox.core.data.db.dao.AttemptDao
import com.dopamindetox.core.data.db.dao.BlockedAppDao
import com.dopamindetox.core.data.db.dao.PendingChangeDao
import com.dopamindetox.core.data.db.dao.ReflectionDao
import com.dopamindetox.core.data.db.dao.SleepModeDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /**
     * Migration 1 → 2: legt die `pending_changes`-Tabelle für Phase 3 an.
     *
     * Schema muss byte-genau zu [com.dopamindetox.core.data.db.entity.PendingChangeEntity]
     * passen, inklusive der zwei Indizes auf `status` und `effectiveAt`.
     * Room verifiziert das beim Build über die exportierten Schemas — wenn
     * hier eine Spalte fehlt, fliegt der Test/Build.
     */
    private val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `pending_changes` (
                    `id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
                    `type` TEXT NOT NULL,
                    `payload` TEXT NOT NULL,
                    `requestedAt` INTEGER NOT NULL,
                    `effectiveAt` INTEGER NOT NULL,
                    `impact` TEXT NOT NULL,
                    `status` TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pending_changes_status` " +
                    "ON `pending_changes` (`status`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pending_changes_effectiveAt` " +
                    "ON `pending_changes` (`effectiveAt`)",
            )
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DopaminDetoxDatabase =
        Room.databaseBuilder(
            context,
            DopaminDetoxDatabase::class.java,
            DopaminDetoxDatabase.NAME,
        )
            .addMigrations(MIGRATION_1_2)
            // Phase 4 wird hier SupportFactory(SQLCipher) ergänzen.
            .build()

    @Provides
    fun provideBlockedAppDao(db: DopaminDetoxDatabase): BlockedAppDao = db.blockedAppDao()

    @Provides
    fun provideAttemptDao(db: DopaminDetoxDatabase): AttemptDao = db.attemptDao()

    @Provides
    fun provideReflectionDao(db: DopaminDetoxDatabase): ReflectionDao = db.reflectionDao()

    @Provides
    fun provideSleepModeDao(db: DopaminDetoxDatabase): SleepModeDao = db.sleepModeDao()

    @Provides
    fun providePendingChangeDao(db: DopaminDetoxDatabase): PendingChangeDao =
        db.pendingChangeDao()
}
