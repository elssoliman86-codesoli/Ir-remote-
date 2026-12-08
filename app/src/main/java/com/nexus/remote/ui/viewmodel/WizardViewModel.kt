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
import com.nexus.remote.ir.protocol.AcState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WizardStep { CATEGORY, BRAND, MODEL, TEST, SAVE }

/** A manufacturer in the chosen category and how many code families it has. */
data class BrandEntry(val name: String, val profiles: Int)

data class WizardUiState(
    val step: WizardStep = WizardStep.CATEGORY,
    val category: DeviceCategory? = null,
    val brand: String? = null,
    val model: String? = null,
    val brandQuery: String = "",
    val loading: Boolean = false,
    val profiles: List<IrProfile> = emptyList(),
    val brandEntries: List<BrandEntry> = emptyList(),
    /** Compatible profiles to test, best first. */
    val candidates: List<IrProfile> = emptyList(),
    val candidateIndex: Int = 0,
    /** Profiles with the same power code as the current candidate: remotes of the same brand that differ in other keys. */
    val variants: List<IrProfile> = emptyList(),
    val variantIndex: Int = 0,
    /** True when the user does not know the brand and every code family is tried one by one. */
    val scanMode: Boolean = false,
    val exhausted: Boolean = false,
    val hardware: IrHardwareStatus? = null,
    val lastResult: IrSendResult? = null,
    val testSent: Boolean = false,
    val saveName: String = "",
    val savedId: Long? = null,
    val importMessage: String? = null,
    val importing: Boolean = false
) {
    val current: IrProfile? get() = variants.getOrNull(variantIndex) ?: candidates.getOrNull(candidateIndex)
    val hasMoreVariants: Boolean get() = variantIndex < variants.lastIndex
    val hasMoreCandidates: Boolean get() = candidateIndex < candidates.lastIndex

    /** Models known for the chosen brand. */
    val models: List<String>
        get() = profiles.asSequence()
            .filter { it.brand.equals(brand, ignoreCase = true) }
            .flatMap { it.models.asSequence() }
            .distinct()
            .sorted()
            .toList()
}

class WizardViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(WizardUiState(hardware = container.irController.hardwareStatus()))
    val ui: StateFlow<WizardUiState> = _ui.asStateFlow()

    private var loadJob: Job? = null

    fun chooseCategory(category: DeviceCategory) {
        _ui.update {
            it.copy(
                category = category, step = WizardStep.BRAND, brand = null, model = null, brandQuery = "",
                loading = true, profiles = emptyList(), brandEntries = emptyList(), candidates = emptyList(),
                scanMode = false, exhausted = false, importMessage = null
            )
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            container.profiles.observeCategory(category).collect { list ->
                val entries = list.groupingBy { it.brand }.eachCount()
                    .map { BrandEntry(it.key, it.value) }
                    .sortedWith(compareBy({ it.name.startsWith("Generic") }, { it.name.lowercase() }))
                _ui.update { it.copy(profiles = list, brandEntries = entries, loading = false) }
            }
        }
    }

    fun setBrandQuery(q: String) = _ui.update { it.copy(brandQuery = q) }

    /** One entry per distinct power code, most widespread first (how many source remotes use that code in total). */
    private fun scanList(profiles: List<IrProfile>, skip: Set<String> = emptySet()): List<IrProfile> =
        profiles.asSequence()
            .filter { it.isSupported && it.signature !in skip }
            .groupBy { it.signature }
            .values
            .sortedByDescending { group -> group.sumOf { it.popularity } }
            .map { group -> group.maxByOrNull { it.popularity }!! }

    private fun WizardUiState.select(candidates: List<IrProfile>, index: Int, model: String? = null): WizardUiState {
        val candidate = candidates.getOrNull(index)
        val variants = if (candidate == null) emptyList() else {
            profiles.asSequence()
                .filter { it.isSupported && it.signature == candidate.signature }
                .sortedWith(
                    compareByDescending<IrProfile> { it.id == candidate.id }
                        .thenByDescending { model != null && model in it.models }
                        .thenByDescending { it.brand.equals(candidate.brand, true) }
                        .thenByDescending { it.popularity }
                )
                .toList()
        }
        return copy(candidates = candidates, candidateIndex = index, variants = variants, variantIndex = 0, testSent = false, lastResult = null, exhausted = false)
    }

    fun chooseBrand(brand: String) {
        _ui.update { state ->
            val own = scanList(state.profiles.filter { it.brand.equals(brand, true) })
            // After the manufacturer's own codes, keep going with every other family so a rebadged device still works.
            val rest = scanList(state.profiles, own.map { it.signature }.toSet())
            state.select(own + rest, 0).copy(brand = brand, scanMode = false, step = WizardStep.MODEL, model = null)
        }
    }

    /** "I don't know the brand": test every code family, most common first. */
    fun startScan() {
        _ui.update { state ->
            state.select(scanList(state.profiles), 0).copy(brand = null, model = null, scanMode = true, step = WizardStep.TEST)
        }
        sendTest()
    }

    fun chooseModel(model: String?) {
        _ui.update { state ->
            val brand = state.brand
            val ordered = if (model == null || brand == null) state.candidates else {
                val hits = state.profiles.filter { it.brand.equals(brand, true) && model in it.models }.map { it.signature }.toSet()
                state.candidates.sortedBy { if (it.signature in hits) 0 else 1 }
            }
            state.select(ordered, 0, model).copy(model = model, step = WizardStep.TEST)
        }
    }

    fun refreshHardware() = _ui.update { it.copy(hardware = container.irController.refreshHardware()) }

    /** Sends the profile's power code (or the AC power-on state) for a real test transmission. */
    fun sendTest() {
        val profile = _ui.value.current ?: return
        viewModelScope.launch {
            val encoder = profile.acEncoder
            val result: IrSendResult = when {
                profile.isAc && encoder != null ->
                    container.irController.sendAc(profile, AcState(power = false), encoder.testState())
                else -> {
                    val spec = profile.testSpec
                    if (spec == null) IrSendResult.UnsupportedProtocol("This profile has no commands to test.")
                    else container.irController.send(spec)
                }
            }
            _ui.update { it.copy(lastResult = result, testSent = result.isSuccess) }
        }
    }

    /** Test remote keys: transmits the pressed button's real code from the profile under test. */
    fun sendButton(button: ButtonId) {
        val profile = _ui.value.current ?: return
        val spec = profile.commands[button] ?: profile.commands[ButtonId.POWER_ON].takeIf { button == ButtonId.POWER } ?: return
        viewModelScope.launch {
            val result = container.irController.send(spec)
            _ui.update { it.copy(lastResult = result, testSent = it.testSent || result.isSuccess) }
        }
    }

    /** The device did not react: move on to the next compatible profile and test it right away. */
    fun didNotRespond() {
        val state = _ui.value
        if (!state.hasMoreCandidates) {
            _ui.update { it.copy(exhausted = true) }
            return
        }
        _ui.update { it.select(it.candidates, it.candidateIndex + 1, it.model) }
        sendTest()
    }

    /** The power code works but other keys (arrows...) do not: try the next remote of the same brand with that power code. */
    fun nextVariant() {
        _ui.update { if (it.hasMoreVariants) it.copy(variantIndex = it.variantIndex + 1, lastResult = null) else it }
    }

    fun deviceResponded() {
        val s = _ui.value
        val profile = s.current ?: return
        val name = listOfNotNull(profile.brand, s.category?.label).joinToString(" ")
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
                    brand = profile.brand,
                    model = s.model.orEmpty(),
                    profileId = profile.id,
                    acState = if (profile.isAc) (profile.acEncoder?.testState() ?: AcState(power = true)).serialize() else null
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
            WizardStep.TEST -> if (s.scanMode) WizardStep.BRAND else WizardStep.MODEL
            WizardStep.SAVE -> WizardStep.TEST
        }
        _ui.update { it.copy(step = previous, exhausted = false, scanMode = if (previous == WizardStep.BRAND) false else it.scanMode) }
        return true
    }

    /** Imports a Flipper-IRDB .ir file for the chosen category and brand, then selects it for testing. */
    fun importFile(text: String) {
        val category = _ui.value.category ?: return
        _ui.update { it.copy(importing = true, importMessage = null) }
        viewModelScope.launch {
            val brand = _ui.value.brandQuery
            when (val outcome = container.profiles.importFlipperFile(text, category, brand, "")) {
                is ImportOutcome.Failure -> _ui.update { it.copy(importing = false, importMessage = outcome.message) }
                is ImportOutcome.Success -> _ui.update { state ->
                    state.select(listOf(outcome.profile), 0).copy(
                        importing = false,
                        importMessage = "Imported ${outcome.imported} buttons" +
                            (if (outcome.unsupportedProtocols.isNotEmpty()) ". Skipped unsupported protocols: ${outcome.unsupportedProtocols.joinToString()}" else "") + ".",
                        brand = outcome.profile.brand,
                        variants = listOf(outcome.profile),
                        scanMode = false,
                        step = WizardStep.TEST
                    )
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = WizardViewModel(container) as T
    }
}
