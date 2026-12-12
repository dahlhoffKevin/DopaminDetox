package com.dopamindetox.core.data.repository

import com.dopamindetox.core.data.db.dao.AttemptDao
import com.dopamindetox.core.data.db.entity.AttemptEntity
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.model.Outcome
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface AttemptRepository {
    fun observeRecent(limit: Int = 200): Flow<List<AttemptEntity>>
    fun observeCountSince(sinceMillis: Long): Flow<Int>
    suspend fun record(
        packageName: String,
        challengeType: ChallengeType,
        difficulty: Difficulty,
        outcome: Outcome,
        durationMs: Long,
    )
}

@Singleton
class AttemptRepositoryImpl @Inject constructor(
    private val dao: AttemptDao,
) : AttemptRepository {

    override fun observeRecent(limit: Int): Flow<List<AttemptEntity>> = dao.observeRecent(limit)

    override fun observeCountSince(sinceMillis: Long): Flow<Int> =
        dao.observeCountSince(sinceMillis)

    override suspend fun record(
        packageName: String,
        challengeType: ChallengeType,
        difficulty: Difficulty,
        outcome: Outcome,
        durationMs: Long,
    ) {
        dao.insert(
            AttemptEntity(
                packageName = packageName,
                challengeType = challengeType,
                difficulty = difficulty,
                outcome = outcome,
                timestamp = System.currentTimeMillis(),
                durationMs = durationMs,
            ),
        )
    }
}
