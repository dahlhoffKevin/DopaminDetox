package com.dopamindetox.feature.stats.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.db.entity.ReflectionEntity
import com.dopamindetox.core.data.repository.ReflectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JournalUiState(
    val entries: List<ReflectionEntity> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
)

/**
 * ViewModel für den Journal Mode.
 *
 *  - Beobachtet [ReflectionRepository.search] mit dem aktuellen Query-Wert
 *    (leerer Query → alle Einträge).
 *  - Loading bleibt true, bis Room den ersten Flow-Emit schickt.
 *
 * Löschen: per-Eintrag, ohne UNDO (Phase 6).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class JournalViewModel @Inject constructor(
    private val reflectionRepository: ReflectionRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    val uiState: StateFlow<JournalUiState> = query
        .flatMapLatest { q ->
            reflectionRepository.search(q).map { list ->
                JournalUiState(entries = list, query = q, isLoading = false)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = JournalUiState(),
        )

    fun onQueryChange(new: String) {
        query.value = new
    }

    fun delete(id: Long) {
        viewModelScope.launch { reflectionRepository.delete(id) }
    }
}
