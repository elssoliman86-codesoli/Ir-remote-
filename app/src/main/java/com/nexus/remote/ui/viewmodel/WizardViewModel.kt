package com.nexus.remote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexus.remote.AppContainer
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.data.profiles.ImportOutcome
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ir.hardware.IrSendResult
import com.nexus.remote.ir.hardware.describe
import com.nexus.remote.ir.protocol.AcState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WizardStep { CATEGORY, BRAND, MODEL, TEST, CONFIRM, SAVE }

data class WizardUiState(
    val step: WizardStep = WizardStep.CATEGORY,
    val category: DeviceCategory? = null,
    val brand: String? = null,
    val model: String? = null,
    val brandQuery: String = "",
    val allProfiles: List<IrProfile> = emptyList(),
    /** Compatible profiles for the chosen category and brand, best first. */
    val candidates: List<IrProfile> = emptyList(),
    val candidateIndex: Int = 0,
    val hardware: IrHardwareStatus? = null,
    val lastResult: IrSendResult? = null,
    val testSent: Boolean = false,
    val saveName: String = "",
    val savedId: Long? = null,
    val importMessage: String? = null,
    val importing: Boolean = false
) {
    val current: IrProfile? get() = candidates.getOrNull(candidateIndex)
    val brands: List<String>
        get() = allProfiles.asSequence()
            .filter { it.category == category }
            .map { it.brand }
            .distinct()
            .filter { it.contains(brandQuery.trim(), ignoreCase = true) }
            .sortedWith(compareBy({ it.startsWith("Generic") }, { it.lowercase() }))
            .toList()
    val hasMoreCandidates: Boolean get() = candidateIndex < candidates.lastIndex
}

class WizardViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(WizardUiState(hardware = container.irController.hardwareStatus()))
    val ui: StateFlow<WizardUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            container.profiles.observeAll().collect { list -> _ui.update { it.copy(allProfiles = list) } }
        }
    }

    fun chooseCategory(category: DeviceCategory) {
        _ui.update { it.copy(category = category, step = WizardStep.BRAND, brand = null, model = null, brandQuery = "") }
    }

    fun setBrandQuery(q: String) = _ui.update { it.copy(brandQuery = q) }

    fun chooseBrand(brand: String) {
        _ui.update { state ->
            // Same-brand profiles first, then (for categories where it makes sense) generic ones as fallbacks.
            val sameBrand = state.allProfiles.filter { it.category == state.category && it.brand.equals(brand, true) }
            val generic = state.allProfiles.filter {
                it.category == state.category && it.brand.startsWith("Generic") && !it.brand.equals(brand, true)
            }
            val ordered = (sameBrand.sortedByDescending { it.confidence.ordinal * -1 } + generic)
                .distinctBy { it.id }
                .sortedBy { if (it.isSupported) 0 else 1 }
            state.copy(brand = brand, candidates = ordered, candidateIndex = 0, step = WizardStep.MODEL, model = null)
        }
    }

    fun chooseModel(model: String?) {
        _ui.update { it.copy(model = model, step = WizardStep.TEST, testSent = false, lastResult = null) }
    }

    fun refreshHardware() = _ui.update { it.copy(hardware = container.irController.hardwareStatus()) }

    /** Sends the profile's power key (or the AC power-on frame) for a real test transmission. */
    fun sendTest() {
        val state = _ui.value
        val profile = state.current ?: return
        viewModelScope.launch {
            val result: IrSendResult = if (profile.isAc) {
                container.irController.sendAc(profile, AcState(power = false), AcState(power = true, tempC = 24))
            } else {
                val spec = profile.commands[ButtonId.POWER]
                    ?: profile.commands[ButtonId.MUTE]
                    ?: profile.commands.values.firstOrNull()
                if (spec == null) IrSendResult.UnsupportedProtocol("This profile has no commands to test.")
                else container.irController.send(spec)
            }
            _ui.update { it.copy(lastResult = result, testSent = result.isSuccess) }
        }
    }

    /** Test remote keys: transmits the pressed button's real code from the profile under test. */
    fun sendButton(button: ButtonId) {
        val profile = _ui.value.current ?: return
        val spec = profile.commands[button] ?: return
        viewModelScope.launch {
            val result = container.irController.send(spec)
            _ui.update { it.copy(lastResult = result, testSent = it.testSent || result.isSuccess) }
        }
    }

    fun goToConfirm() =_ui.update { it.copy(step = WizardStep.CONFIRM) }

    fun backToTest() = _ui.update { it.copy(step = WizardStep.TEST) }

    /** The device did not react: move on to the next compatible profile and test again. */
    fun tryNextProfile(): Boolean {
        val state = _ui.value
        if (!state.hasMoreCandidates) return false
        _ui.update { it.copy(candidateIndex = it.candidateIndex + 1, step = WizardStep.TEST, testSent = false, lastResult = null) }
        return true
    }

    fun deviceResponded() {
        val s = _ui.value
        val name = listOfNotNull(s.brand, s.category?.label).joinToString(" ")
        _ui.update { it.copy(step = WizardStep.SAVE, saveName = name) }
    }

    fun setSaveName(name: String) = _ui.update { it.copy(saveName = name) }

    fun save() {
        val s = _ui.value
        val profile = s.current ?: return
        viewModelScope.launch {
            val id = container.remotes.add(
                RemoteEntity(
                    name = s.saveName.trim().ifEmpty { profile.name },
                    category = profile.category.dbId,
                    brand = s.brand ?: profile.brand,
                    model = s.model.orEmpty(),
                    profileId = profile.id,
                    acState = if (profile.isAc) AcState(power = true).serialize() else null
                )
            )
            _ui.update { it.copy(savedId = id) }
        }
    }

    fun back(): Boolean {
        val s = _ui.value
        val previous = when (s.step) {
            WizardStep.CATEGORY -> return false
            WizardStep.BRAND -> WizardStep.CATEGORY
            WizardStep.MODEL -> WizardStep.BRAND
            WizardStep.TEST -> WizardStep.MODEL
            WizardStep.CONFIRM -> WizardStep.TEST
            WizardStep.SAVE -> WizardStep.CONFIRM
        }
        _ui.update { it.copy(step = previous) }
        return true
    }

    /** Imports a Flipper-IRDB .ir file for the chosen category and brand, then selects it for testing. */
    fun importFile(text: String, brandHint: String) {
        val category = _ui.value.category ?: return
        _ui.update { it.copy(importing = true, importMessage = null) }
        viewModelScope.launch {
            val brand = brandHint.ifBlank { _ui.value.brandQuery }
            when (val outcome = container.profiles.importFlipperFile(text, category, brand, "")) {
                is ImportOutcome.Failure -> _ui.update { it.copy(importing = false, importMessage = outcome.message) }
                is ImportOutcome.Success -> {
                    _ui.update { state ->
                        state.copy(
                            importing = false,
                            importMessage = "Imported ${outcome.imported} buttons" +
                                (if (outcome.skippedUnknownButtons > 0) " (${outcome.skippedUnknownButtons} unrecognised buttons skipped)" else "") +
                                (if (outcome.unsupportedProtocols.isNotEmpty()) ". Unsupported protocols skipped: ${outcome.unsupportedProtocols.joinToString()}" else "") + ".",
                            brand = outcome.profile.brand,
                            candidates = listOf(outcome.profile),
                            candidateIndex = 0,
                            step = WizardStep.MODEL
                        )
                    }
                }
            }
        }
    }

    fun describeResult(): String? = _ui.value.lastResult?.describe()

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = WizardViewModel(container) as T
    }
}
