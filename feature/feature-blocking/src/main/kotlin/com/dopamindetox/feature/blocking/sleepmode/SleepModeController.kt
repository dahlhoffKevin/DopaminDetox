package com.dopamindetox.feature.blocking.sleepmode

import com.dopamindetox.core.data.db.entity.SleepModeConfigEntity
import com.dopamindetox.core.data.repository.SleepModeRepository
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Prüft, ob der Sleep-Mode gerade aktiv ist.
 *
 *  - Hört reaktiv auf [SleepModeRepository] (Fenster + Enable-Flag).
 *  - Bietet sowohl einen [activeNow]-Flow zum Beobachten als auch einen
 *    synchronen [isActiveNow]-Check für Pfade, die nicht auf einen
 *    Flow-Collector warten können (z.B. ChallengeEngine.nextChallenge,
 *    das vom ShieldActivity-onCreate aufgerufen wird).
 *
 * Edge-Case Über-Mitternacht (Standard 22:00 → 06:00):
 *   - `startMinutes <= endMinutes`  ⇒ same-day-Fenster  → [start..end)
 *   - `startMinutes > endMinutes`   ⇒ wrap-Fenster      → [start..1440) ∪ [0..end)
 *   - `startMinutes == endMinutes`  ⇒ 24h-Fenster (im UI eigentlich nicht
 *     wählbar, aber wir verhalten uns hier "immer an" — defensiv).
 *
 * DESIGN §6.8 erwähnt zusätzlich eine Systemzeit-Manipulationsprüfung
 * via SystemClock.elapsedRealtime-Drift. Das ist Phase-3-Material
 * (Bypass-Härtung) und absichtlich nicht hier — wir vertrauen für jetzt
 * der Systemzeit.
 */
@Singleton
class SleepModeController @Inject constructor(
    private val sleepModeRepository: SleepModeRepository,
) {

    /**
     * Beobachtbarer Sleep-Active-Status. Emittiert beim Start einmal mit
     * dem aktuellen Wert. Reagiert NICHT automatisch auf Minutenwechsel —
     * dafür ist der Flow nicht gedacht (wir checken bei jedem Shield-Start
     * frisch via [isActiveNow]).
     */
    val activeNow: Flow<Boolean> = sleepModeRepository.observeConfig()
        .map { config -> evaluate(config, currentMinutesOfDay()) }
        .distinctUntilChanged()

    /**
     * Synchron-Check für Aufruf-Pfade ohne Flow-Collector. Nimmt die
     * letzten persistierten Werte (suspend-Read aus Room).
     */
    suspend fun isActiveNow(): Boolean {
        val config = sleepModeRepository.get()
        return evaluate(config, currentMinutesOfDay())
    }

    /**
     * Sichtbar für Tests: pure Logik auf den drei Eingaben.
     */
    internal fun evaluate(
        config: SleepModeConfigEntity,
        nowMinutes: Int,
    ): Boolean {
        if (!config.enabled) return false
        val start = config.startMinutes
        val end = config.endMinutes
        return when {
            start == end -> true
            start < end -> nowMinutes in start until end
            else -> nowMinutes >= start || nowMinutes < end
        }
    }

    private fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }
}
