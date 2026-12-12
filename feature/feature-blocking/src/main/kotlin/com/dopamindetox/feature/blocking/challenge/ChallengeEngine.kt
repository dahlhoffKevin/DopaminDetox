package com.dopamindetox.feature.blocking.challenge

import com.dopamindetox.core.data.db.dao.AttemptDao
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.feature.blocking.sleepmode.SleepModeController
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.flow.first

/**
 * Erzeugt für einen gegebenen Package-Namen die nächste zu lösende
 * Challenge — unter Berücksichtigung von:
 *
 *  - Per-App-Konfiguration (baseDifficulty, enabledChallengeTypes) aus
 *    [BlockingRepository.get]. Fallback auf globalen Default aus
 *    [SettingsRepository], falls die App (noch) nicht in der DB ist.
 *  - Versuche in der letzten Stunde (für Eskalation und Combo-Trigger).
 *  - Aktiver Sleep-Mode (zwingt HARD, halbiert Schwellen, boostet
 *    Reflection).
 *
 * Die Logik selbst sitzt in [EscalationLogic] — diese Klasse orchestriert
 * nur die IO + Datenzusammenführung. Random ist injizierbar gemacht,
 * damit Tests deterministisch laufen können (Phase 6).
 *
 * Aufruf-Pfad: `ShieldActivity.onCreate` → `lifecycleScope.launch { engine.next(pkg) }`.
 * Wir bleiben suspend, weil sowohl Room als auch SettingsRepository
 * Coroutine-basiert sind.
 */
@Singleton
class ChallengeEngine @Inject constructor(
    private val blockingRepository: BlockingRepository,
    private val settingsRepository: SettingsRepository,
    private val sleepModeController: SleepModeController,
    private val attemptDao: AttemptDao,
) {

    private val random: Random = Random.Default

    suspend fun next(packageName: String): Challenge {
        val app = blockingRepository.get(packageName)
        val settings = settingsRepository.observeSettings().first()

        val baseDifficulty: Difficulty = app?.baseDifficulty ?: settings.difficultyDefault
        val enabled: Set<ChallengeType> = app?.enabledChallengeTypes
            ?.takeIf { it.isNotEmpty() }
            ?: setOf(ChallengeType.MATH)

        val recentCount = recentAttemptsCount(packageName)
        val sleepActive = sleepModeController.isActiveNow()

        return buildChallenge(
            base = baseDifficulty,
            enabled = enabled,
            recentCount = recentCount,
            sleepActive = sleepActive,
            settings = settings,
            packageName = packageName,
        )
    }

    /**
     * Sichtbar für Tests: pure Erzeugung aus den eingesammelten Werten.
     * Keine IO, keine Suspends — nur Logik.
     */
    internal fun buildChallenge(
        base: Difficulty,
        enabled: Set<ChallengeType>,
        recentCount: Int,
        sleepActive: Boolean,
        settings: AppSettings,
        packageName: String,
    ): Challenge {
        if (EscalationLogic.shouldCombine(recentCount, sleepActive)) {
            return Challenge.Combined(
                steps = listOf(
                    Challenge.Math(Difficulty.HARD),
                    Challenge.Wait(Difficulty.HARD),
                ),
            )
        }

        val difficulty = EscalationLogic.escalate(base, recentCount, sleepActive)
        val type = EscalationLogic.pickType(enabled, sleepActive, random)

        return when (type) {
            ChallengeType.MATH -> Challenge.Math(difficulty)
            ChallengeType.BREATHING -> Challenge.Breathing(
                difficulty = difficulty,
                audioEnabled = settings.audioInBreathing,
            )
            ChallengeType.REFLECTION -> Challenge.Reflection(
                difficulty = difficulty,
                packageName = packageName,
            )
            ChallengeType.WAIT -> Challenge.Wait(difficulty)
        }
    }

    private suspend fun recentAttemptsCount(packageName: String): Int {
        val since = System.currentTimeMillis() - ONE_HOUR_MS
        return attemptDao.getForAppSince(packageName, since).size
    }

    private companion object {
        const val ONE_HOUR_MS: Long = 60L * 60L * 1000L
    }
}
