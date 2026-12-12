package com.dopamindetox.feature.settings.blocklist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import com.dopamindetox.feature.settings.installedapps.InstalledApp
import com.dopamindetox.feature.settings.installedapps.InstalledAppsProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State des Editors: aktuell geblockte Apps, alle verfügbaren Apps,
 * der Such-Filter und ein Loading-Flag für den ersten Paket-Manager-
 * Roundtrip.
 *
 * Bewusst getrennt: [blocked] und [available] kommen aus
 * unterschiedlichen Quellen (DB Flow vs. einmaliger PM-Snapshot). Wir
 * blenden auf der UI die `blocked`-Apps aus `available` aus, damit der
 * Nutzer dieselbe App nicht doppelt sieht.
 */
data class BlocklistEditorUiState(
    val blocked: List<BlockedAppEntity> = emptyList(),
    val available: List<InstalledApp> = emptyList(),
    val query: String = "",
    val isLoadingAvailable: Boolean = true,
) {
    /**
     * Verfügbare Apps minus bereits geblockte, gefiltert nach Suche.
     */
    val filteredAvailable: List<InstalledApp>
        get() {
            val blockedSet = blocked.mapTo(HashSet()) { it.packageName }
            val needle = query.trim().lowercase()
            return available.asSequence()
                .filter { it.packageName !in blockedSet }
                .filter { needle.isEmpty() || it.label.lowercase().contains(needle) }
                .toList()
        }
}

@HiltViewModel
class BlocklistEditorViewModel @Inject constructor(
    private val blockingRepository: BlockingRepository,
    private val installedAppsProvider: InstalledAppsProvider,
    private val cooldownManager: CooldownManager,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val available = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val isLoading = MutableStateFlow(true)

    /**
     * Ausstehende [ChangeRequest], die noch durch den ConfirmRequestSheet
     * vom User bestätigt werden muss. `null` = Sheet zu.
     *
     * Wir halten die `ChangeRequest`-Instanz selbst (nicht nur einen
     * Boolean), damit der Sheet `describe()` aufrufen kann und beim
     * Confirm exakt diese Instanz an den [CooldownManager] geht — kein
     * State-Drift zwischen "was angezeigt wird" und "was beantragt wird".
     */
    private val _pendingRequest = MutableStateFlow<ChangeRequest?>(null)
    val pendingRequest: StateFlow<ChangeRequest?> = _pendingRequest.asStateFlow()

    val uiState: StateFlow<BlocklistEditorUiState> = combine(
        blockingRepository.observeBlockedApps(),
        available,
        query,
        isLoading,
    ) { blocked, avail, q, loading ->
        BlocklistEditorUiState(
            blocked = blocked,
            available = avail,
            query = q,
            isLoadingAvailable = loading,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = BlocklistEditorUiState(),
    )

    init {
        viewModelScope.launch {
            available.value = installedAppsProvider.launchableApps()
            isLoading.value = false
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    /**
     * HARDENING — geht direkt durch, kein Cooldown. Eine App auf die
     * Blockliste zu setzen ist immer "härter" und braucht keine zweite
     * Bestätigung.
     */
    fun addApp(packageName: String) {
        viewModelScope.launch { blockingRepository.addBlock(packageName) }
    }

    /**
     * SOFTENING — öffnet den ConfirmRequestSheet. Der eigentliche
     * `cooldownManager.request(...)` läuft erst, wenn der User dort
     * "Antrag stellen" tappt (siehe [confirmRequest]).
     */
    fun requestRemoveApp(packageName: String) {
        _pendingRequest.value = ChangeRequest.RemoveFromBlocklist(packageName)
    }

    fun confirmRequest(request: ChangeRequest) {
        _pendingRequest.value = null
        viewModelScope.launch { cooldownManager.request(request) }
    }

    fun dismissRequest() {
        _pendingRequest.value = null
    }

    /**
     * Best-effort Lookup für ein lesbares Label aus dem geladenen
     * [available]-Cache. Fällt auf den Paketnamen zurück, wenn die App
     * zwischenzeitlich deinstalliert wurde.
     */
    fun labelFor(packageName: String): String =
        available.value.firstOrNull { it.packageName == packageName }?.label
            ?: packageName
}
