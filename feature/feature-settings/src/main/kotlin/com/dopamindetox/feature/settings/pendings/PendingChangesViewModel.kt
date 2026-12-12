package com.dopamindetox.feature.settings.pendings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State + Cancel-Aktionen für die [PendingChangesSection].
 *
 * Beobachtet [CooldownManager.observePending] und mappt die rohen Entities
 * in eine UI-freundliche Form mit Description, Impact und effectiveAt.
 *
 * Cancel-Aktionen gehen direkt durch den [CooldownManager] — der nimmt
 * den Eintrag aus der UI raus, markiert ihn CANCELLED und cancelt den
 * Worker. Kein Cooldown auf den Cancel selbst, weil Abbruch immer härter
 * ist als Anwenden.
 */
@HiltViewModel
class PendingChangesViewModel @Inject constructor(
    private val cooldownManager: CooldownManager,
) : ViewModel() {

    val uiState: StateFlow<List<PendingChangeRow>> = cooldownManager.observePending()
        .map { list -> list.map { it.toRow() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = emptyList(),
        )

    fun cancel(pendingId: Long) {
        viewModelScope.launch { cooldownManager.cancel(pendingId) }
    }

    private fun PendingChangeEntity.toRow(): PendingChangeRow {
        val description = ChangeRequest.fromEntity(this)?.describe()
            ?: "Beantragte Änderung"
        return PendingChangeRow(
            id = id,
            description = description,
            impact = impact,
            effectiveAtMillis = effectiveAt,
        )
    }
}

/**
 * Ein Listeneintrag in der Pending-Sektion. Bewusst dünn — die UI braucht
 * nicht das ganze Entity-Schema.
 */
data class PendingChangeRow(
    val id: Long,
    val description: String,
    val impact: ChangeImpact,
    val effectiveAtMillis: Long,
)
