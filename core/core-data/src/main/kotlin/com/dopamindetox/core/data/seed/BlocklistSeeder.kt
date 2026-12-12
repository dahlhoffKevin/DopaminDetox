package com.dopamindetox.core.data.seed

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.dopamindetox.core.data.db.dao.BlockedAppDao
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Bestimmt einmalig pro Installation eine sinnvolle Default-Blocklist —
 * die gleichen Apps, die Phase 1 hardkodiert hatte. Wer hier mit klarer
 * Tabelle starten will, kann nach dem ersten Start einfach alles löschen;
 * der Seed läuft danach nicht erneut.
 *
 * Die Flag-Logik nutzt DataStore (nicht Room), damit die "haben wir
 * geseedet?"-Frage auch dann sinnvoll bleibt, wenn die DB gewipt wird
 * (z.B. Phase 3 SQLCipher-Reset).
 */
@Singleton
class BlocklistSeeder @Inject constructor(
    private val dao: BlockedAppDao,
    private val dataStore: DataStore<Preferences>,
) {

    suspend fun seedIfNeeded() {
        val already = dataStore.data.first()[SEEDED_FLAG] == true
        if (already) return

        val now = System.currentTimeMillis()
        DEFAULTS.forEach { packageName ->
            dao.upsert(
                BlockedAppEntity(
                    packageName = packageName,
                    addedAt = now,
                    baseDifficulty = Difficulty.MEDIUM,
                    enabledChallengeTypes = setOf(ChallengeType.MATH),
                ),
            )
        }

        dataStore.edit { it[SEEDED_FLAG] = true }
    }

    private companion object {
        val SEEDED_FLAG = booleanPreferencesKey("has_seeded_blocklist_v1")

        /** Identisch mit der Phase-1-Hardcoded-Liste in `Blocklist.kt`. */
        val DEFAULTS: List<String> = listOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.reddit.frontpage",
            "com.google.android.youtube",
            "com.twitter.android",
            "com.snapchat.android",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.pinterest",
            "com.linkedin.android",
        )
    }
}
