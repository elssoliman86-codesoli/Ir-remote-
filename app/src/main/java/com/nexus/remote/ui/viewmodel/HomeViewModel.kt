package com.nexus.remote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexus.remote.AppContainer
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.data.settings.AppSettings
import com.nexus.remote.ir.hardware.IrHardwareStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val remotes: List<RemoteEntity> = emptyList(),
    val favorites: List<RemoteEntity> = emptyList(),
    val recent: List<RemoteEntity> = emptyList(),
    val results: List<RemoteEntity> = emptyList(),
    val query: String = "",
    val hardware: IrHardwareStatus? = null,
    val loaded: Boolean = false
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val query = MutableStateFlow("")
    private val hardware = MutableStateFlow<IrHardwareStatus?>(null)

    val ui: StateFlow<HomeUiState> = combine(container.remotes.observeAll(), query, hardware) { remotes, q, hw ->
        val needle = q.trim().lowercase()
        HomeUiState(
            remotes = remotes,
            favorites = remotes.filter { it.favorite },
            recent = remotes.filter { it.lastUsedAt > 0 }.sortedByDescending { it.lastUsedAt }.take(8),
            results = if (needle.isEmpty()) emptyList() else remotes.filter {
                it.name.lowercase().contains(needle) || it.brand.lowercase().contains(needle) ||
                    it.model.lowercase().contains(needle) || it.category.lowercase().contains(needle)
            },
            query = q,
            hardware = hw,
            loaded = true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        refreshHardware()
    }

    fun setQuery(text: String) = query.update { text }

    fun refreshHardware() {
        hardware.value = container.irController.refreshHardware()
    }

    fun toggleFavorite(remote: RemoteEntity) {
        viewModelScope.launch { container.remotes.setFavorite(remote.id, !remote.favorite) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(container) as T
    }
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setHaptics(v: Boolean) { viewModelScope.launch { container.settings.setHaptics(v) } }
    fun setHoldToRepeat(v: Boolean) { viewModelScope.launch { container.settings.setHoldToRepeat(v) } }
    fun setKeepScreenOn(v: Boolean) { viewModelScope.launch { container.settings.setKeepScreenOn(v) } }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(container) as T
    }
}
