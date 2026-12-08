package com.nexus.remote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexus.remote.AppContainer
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ir.hardware.IrSendResult
import com.nexus.remote.ir.hardware.describe
import com.nexus.remote.ir.protocol.AcState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RemoteUiState(
    val loading: Boolean = true,
    val remote: RemoteEntity? = null,
    val profile: IrProfile? = null,
    /** The remote exists but its IR profile is no longer in the database. */
    val profileMissing: Boolean = false,
    val acState: AcState = AcState(),
    val hardware: IrHardwareStatus? = null,
    /** Seconds left on the auto-off timer (works while the app is open). */
    val timerRemainingSec: Int? = null
)

class RemoteViewModel(
    private val remoteId: Long,
    private val container: AppContainer
) : ViewModel() {

    private val _ui = MutableStateFlow(RemoteUiState(hardware = container.irController.hardwareStatus()))
    val ui: StateFlow<RemoteUiState> = _ui.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Increments every time a signal was really handed to the IR emitter (drives the lens glow). */
    private val _pulse = MutableStateFlow(0)
    val pulse: StateFlow<Int> = _pulse.asStateFlow()

    private var acLoaded = false
    private var timerJob: Job? = null
    private var lastMessageAt = 0L

    init {
        viewModelScope.launch {
            container.remotes.observe(remoteId).collect { entity ->
                if (entity == null) {
                    _ui.update { it.copy(loading = false, remote = null) }
                    return@collect
                }
                val known = _ui.value.profile
                var profile = if (known != null && known.id == entity.profileId) known else container.profiles.find(entity.profileId)
                if (profile == null) profile = repairMissingProfile(entity)
                _ui.update {
                    it.copy(
                        loading = false,
                        remote = entity,
                        profile = profile,
                        profileMissing = profile == null,
                        acState = if (!acLoaded) AcState.parse(entity.acState) else it.acState
                    )
                }
                acLoaded = true
            }
        }
        viewModelScope.launch { container.remotes.markUsed(remoteId) }
    }

    /**
     * The code database was rebuilt since this remote was saved and its profile id no longer exists:
     * pick the closest profile (same category and brand, same model if known) instead of showing an error.
     */
    private suspend fun repairMissingProfile(entity: RemoteEntity): IrProfile? {
        val category = com.nexus.remote.domain.DeviceCategory.fromDbId(entity.category)
        val sameBrand = container.profiles.bundled(category).filter { it.isSupported && it.brand.equals(entity.brand, true) }
        val pick = sameBrand.firstOrNull { entity.model.isNotBlank() && entity.model in it.models }
            ?: sameBrand.maxByOrNull { it.popularity }
            ?: return null
        container.remotes.setProfile(remoteId, pick.id)
        say("This remote was moved to the updated code database. If some keys do nothing, use the swap button to try another key set.")
        return pick
    }

    private val _families = MutableStateFlow<List<IrProfile>>(emptyList())

    /** Other code families for this device type: the same brand first, then every other family by popularity. */
    val families: StateFlow<List<IrProfile>> = _families.asStateFlow()

    fun loadFamilies() {
        val current = _ui.value.profile ?: return
        if (current.source != com.nexus.remote.domain.ProfileSource.BUNDLED) return
        viewModelScope.launch {
            val all = container.profiles.bundled(current.category).filter { it.isSupported }
            // Same power code first (same device, different key layout), then the same brand, then everything else.
            val sorted = all.sortedWith(
                compareByDescending<IrProfile> { it.signature == current.signature }
                    .thenByDescending { it.brand.equals(current.brand, true) }
                    .thenByDescending { it.popularity }
            )
            _families.value = sorted
        }
    }

    /** Points this remote at another code family so the user can try its keys right away. */
    fun switchProfile(profile: IrProfile) {
        viewModelScope.launch {
            container.remotes.setProfile(remoteId, profile.id)
            _ui.update { it.copy(profile = profile, profileMissing = false) }
            say("Now using ${profile.brand} ${profile.name.removePrefix(profile.brand).trim()}. Try the keys.")
        }
    }

    fun refreshHardware() {
        _ui.update { it.copy(hardware = container.irController.refreshHardware()) }
    }

    // ------------------------------------------------------------------ standard remotes

    fun press(button: ButtonId, isRepeat: Boolean) {
        val profile = _ui.value.profile ?: return
        val spec = profile.commands[button] ?: if (button == ButtonId.POWER) {
            profile.commands[ButtonId.POWER_ON] ?: profile.commands[ButtonId.POWER_OFF]
        } else null
        if (spec == null) {
            unavailable(button)
            return
        }
        viewModelScope.launch { handle(container.irController.send(spec, isRepeat)) }
    }

    fun pressExtra(label: String, isRepeat: Boolean) {
        val spec = _ui.value.profile?.extras?.get(label) ?: return
        viewModelScope.launch { handle(container.irController.send(spec, isRepeat)) }
    }

    fun unavailable(button: ButtonId) {
        val name = _ui.value.profile?.name ?: "This profile"
        say("$name has no code for ${button.label}. Try another profile or add it in a custom remote.")
    }

    // ------------------------------------------------------------------ air conditioner

    /** Applies a change to the AC state and transmits the full resulting state. */
    fun updateAc(change: (AcState) -> AcState) {
        val profile = _ui.value.profile ?: return
        val previous = _ui.value.acState
        var next = change(previous)
        val encoder = profile.acEncoder
        if (encoder != null) {
            val caps = encoder.capabilities
            next = next.copy(tempC = caps.clamp(next.mode, next.tempC))
            val problem = encoder.unsupportedReason(next)
            if (problem != null) {
                say(problem)
                return
            }
        }
        if (next == previous) return

        _ui.update { it.copy(acState = next) }
        viewModelScope.launch { container.remotes.saveAcState(remoteId, next.serialize()) }

        // Like a real AC remote, changes made while the unit is off are only stored, not transmitted.
        if (!previous.power && !next.power) return

        viewModelScope.launch {
            val result = container.irController.sendAc(profile, previous, next)
            if (result.isSuccess) {
                _pulse.update { it + 1 }
            } else {
                // Never pretend: roll the display back to what the unit last received.
                _ui.update { if (it.acState == next) it.copy(acState = previous) else it }
                container.remotes.saveAcState(remoteId, previous.serialize())
                handle(result)
            }
        }
    }

    /** Auto power-off. Runs inside the app (no background service), so the app must stay open. */
    fun setOffTimer(minutes: Int?) {
        timerJob?.cancel()
        if (minutes == null) {
            _ui.update { it.copy(timerRemainingSec = null) }
            return
        }
        timerJob = viewModelScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                _ui.update { it.copy(timerRemainingSec = remaining) }
                delay(1000)
                remaining--
            }
            _ui.update { it.copy(timerRemainingSec = null) }
            updateAc { it.copy(power = false) }
        }
    }

    // ------------------------------------------------------------------ customization

    fun toggleFavorite() {
        val remote = _ui.value.remote ?: return
        viewModelScope.launch { container.remotes.setFavorite(remote.id, !remote.favorite) }
    }

    fun rename(name: String) {
        viewModelScope.launch { container.remotes.rename(remoteId, name) }
    }

    fun saveLook(theme: String, scale: Float, layout: String) {
        viewModelScope.launch { container.remotes.saveLook(remoteId, theme, scale, layout) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            container.remotes.delete(remoteId)
            onDone()
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun handle(result: IrSendResult) {
        if (result.isSuccess) _pulse.update { it + 1 } else say(result.describe())
    }

    /** Debounced so holding a key on a phone without IR does not flood the screen with messages. */
    private fun say(text: String) {
        val now = System.currentTimeMillis()
        if (now - lastMessageAt < 1500) return
        lastMessageAt = now
        _messages.tryEmit(text)
    }

    class Factory(private val remoteId: Long, private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = RemoteViewModel(remoteId, container) as T
    }
}
