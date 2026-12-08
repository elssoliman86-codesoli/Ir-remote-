package com.nexus.remote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexus.remote.AppContainer
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ir.hardware.IrSendResult
import com.nexus.remote.ir.protocol.IrCommandSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One thing to try: a code family represented by its best profile and the single key that is sent to test it. */
data class DiscoverCandidate(val profile: IrProfile, val spec: IrCommandSpec)

data class DiscoverUiState(
    val category: DeviceCategory = DeviceCategory.TV,
    val loading: Boolean = true,
    val candidates: List<DiscoverCandidate> = emptyList(),
    val index: Int = 0,
    /** True when the category has no volume key to test with and the power key is sent instead. */
    val usesPower: Boolean = false,
    val hardware: IrHardwareStatus? = null,
    val lastResult: IrSendResult? = null,
    val savedId: Long? = null
) {
    val current: DiscoverCandidate? get() = candidates.getOrNull(index)
}

/**
 * Quick device discovery: sends one key (volume up, or power when the category has no volume) from one code family
 * at a time. The user only answers "this is my device" or "next".
 */
class DiscoverViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(DiscoverUiState(hardware = container.irController.hardwareStatus()))
    val ui: StateFlow<DiscoverUiState> = _ui.asStateFlow()

    private var sendJob: Job? = null
    private var loadJob: Job? = null

    init {
        setCategory(DeviceCategory.TV)
    }

    fun setCategory(category: DeviceCategory) {
        loadJob?.cancel()
        sendJob?.cancel()
        _ui.update { it.copy(category = category, loading = true, candidates = emptyList(), index = 0, lastResult = null) }
        loadJob = viewModelScope.launch {
            val all = container.profiles.bundled(category).filter { it.isSupported }
            val withVolume = all.count { it.commands.containsKey(ButtonId.VOL_UP) }
            val usePower = withVolume < 15
            fun specOf(p: IrProfile): IrCommandSpec? =
                if (usePower) p.testSpec else p.commands[ButtonId.VOL_UP]
            // One entry per distinct code, the most widespread codes first.
            val candidates = all.mapNotNull { p -> specOf(p)?.let { p to it } }
                .groupBy { it.second.serialize() }
                .values
                .sortedByDescending { group -> group.sumOf { it.first.popularity } }
                .map { group -> group.maxByOrNull { it.first.popularity }!!.let { DiscoverCandidate(it.first, it.second) } }
            _ui.update { it.copy(loading = false, candidates = candidates, index = 0, usesPower = usePower) }
            send()
        }
    }

    fun refreshHardware() = _ui.update { it.copy(hardware = container.irController.refreshHardware()) }

    /** Sends the test key of the current candidate again. */
    fun resend() = send()

    /** Moves on to the next code family and sends its test key right away. */
    fun next() {
        val s = _ui.value
        if (s.candidates.isEmpty()) return
        _ui.update { it.copy(index = (it.index + 1) % it.candidates.size, lastResult = null) }
        send()
    }

    private fun send() {
        val spec = _ui.value.current?.spec ?: return
        // A newer press replaces one that is still waiting for its turn on the IR emitter.
        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            val result = container.irController.send(spec)
            _ui.update { it.copy(lastResult = result) }
        }
    }

    /** The device reacted: save this code family as a new remote. */
    fun accept() {
        val s = _ui.value
        val profile = s.current?.profile ?: return
        viewModelScope.launch {
            val id = container.remotes.add(
                RemoteEntity(
                    name = "${profile.brand} ${s.category.label}",
                    category = profile.category.dbId,
                    brand = profile.brand,
                    model = "",
                    profileId = profile.id
                )
            )
            _ui.update { it.copy(savedId = id) }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DiscoverViewModel(container) as T
    }
}
