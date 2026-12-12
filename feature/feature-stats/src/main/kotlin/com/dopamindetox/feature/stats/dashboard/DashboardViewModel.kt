package com.dopamindetox.feature.stats.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.db.entity.AttemptEntity
import com.dopamindetox.core.data.model.Outcome
import com.dopamindetox.core.data.repository.AttemptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val totalLastWeek: Int = 0,
    val cancelledLastWeek: Int = 0,
    val solvedLastWeek: Int = 0,
    val byApp: List<AppBreakdown> = emptyList(),
)

data class AppBreakdown(
    val packageName: String,
    val total: Int,
    val cancelled: Int,
)

/**
 * Dashboard-Hero-Stat: Wieviele Pausen pro Woche, wieviele davon
 * "nüchtern wieder geschlossen" (= Outcome.CANCELLED).
 *
 * Bewusst klein gehalten (DESIGN §10): keine Streaks, kein "X Tage in
 * Folge", keine Belohnungs-Sprache. Nur eine ehrliche Zahl, die der User
 * selbst interpretiert.
 *
 * Datenquelle ist [AttemptRepository.observeRecent], wir filtern lokal
 * auf das 7-Tage-Fenster — Room-seitige Aggregation wäre eleganter, aber
 * bei <500 Versuchen/Woche (großzügig geschätzt) macht das hier kein
 * spürbar messbares delta.
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = attemptRepository.observeRecent(limit = 1000)
        .map { all -> aggregate(all) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(),
        )

    internal fun aggregate(all: List<AttemptEntity>): DashboardUiState {
        val cutoff = System.currentTimeMillis() - ONE_WEEK_MS
        val lastWeek = all.filter { it.timestamp >= cutoff }
        val cancelled = lastWeek.count { it.outcome == Outcome.CANCELLED }
        val solved = lastWeek.count { it.outcome == Outcome.SUCCESS }

        val byApp = lastWeek
            .groupBy { it.packageName }
            .map { (pkg, list) ->
                AppBreakdown(
                    packageName = pkg,
                    total = list.size,
                    cancelled = list.count { it.outcome == Outcome.CANCELLED },
                )
            }
            .sortedByDescending { it.total }

        return DashboardUiState(
            totalLastWeek = lastWeek.size,
            cancelledLastWeek = cancelled,
            solvedLastWeek = solved,
            byApp = byApp,
        )
    }

    private companion object {
        const val ONE_WEEK_MS: Long = 7L * 24 * 60 * 60 * 1000
    }
}
