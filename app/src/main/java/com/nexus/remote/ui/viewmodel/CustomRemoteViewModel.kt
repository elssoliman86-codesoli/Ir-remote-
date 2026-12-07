package com.nexus.remote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexus.remote.AppContainer
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.Confidence
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.domain.ProfileSource
import com.nexus.remote.ir.hardware.IrSendResult
import com.nexus.remote.ir.hardware.describe
import com.nexus.remote.ir.protocol.EncodeResult
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrEncoder
import com.nexus.remote.ir.protocol.IrProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** One button row in the editor: a label and the command text (hex for coded protocols, timings for RAW). */
/** Labels are stored in a line-based text format, so '=' and line breaks are not allowed. */
fun cleanLabel(label: String): String = label.replace(Regex("[=\\r\\n]"), " ").trim()

data class CustomButton(val key: Long, val label: String = "", val command: String = "")

data class CustomUiState(
    val loading: Boolean = true,
    val name: String = "",
    val category: DeviceCategory = DeviceCategory.OTHER,
    val protocol: IrProtocol = IrProtocol.NEC,
    val address: String = "0",
    val sircBits: Int = 12,
    val carrierKhz: String = "38",
    val buttons: List<CustomButton> = emptyList(),
    val testMessage: String? = null,
    val savedRemoteId: Long? = null,
    val editing: Boolean = false
) {
    /** Row-by-row validation: null = valid, text = what is wrong. */
    fun errorFor(button: CustomButton): String? = when {
        button.label.isBlank() -> "Needs a name"
        buttons.count { cleanLabel(it.label).equals(cleanLabel(button.label), ignoreCase = true) } > 1 -> "Name already used"
        else -> specFor(button).second
    }

    private fun hex(text: String): Int {
        val t = text.trim().removePrefix("0x")
        if (t.isEmpty()) throw NumberFormatException("empty")
        return t.toLong(16).toInt()
    }

    fun specFor(button: CustomButton): Pair<IrCommandSpec?, String?> {
        return try {
            val spec = if (protocol == IrProtocol.RAW) {
                val timings = button.command.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.map { it.toInt() }
                val carrier = ((carrierKhz.trim().toDoubleOrNull() ?: 38.0) * 1000).toInt()
                IrCommandSpec(IrProtocol.RAW, carrierHz = carrier, raw = timings.toIntArray())
            } else {
                IrCommandSpec(
                    protocol,
                    address = address.trim().removePrefix("0x").ifEmpty { "0" }.toLong(16).toInt(),
                    command = hex(button.command),
                    bits = sircBits
                )
            }
            when (val r = IrEncoder.encode(spec)) {
                is EncodeResult.Ok -> spec to null
                is EncodeResult.Unsupported -> null to r.reason
            }
        } catch (e: NumberFormatException) {
            null to if (protocol == IrProtocol.RAW) "Use whole numbers (microseconds)" else "Use hexadecimal digits"
        }
    }

    val canSave: Boolean get() = name.isNotBlank() && buttons.isNotEmpty() && buttons.all { errorFor(it) == null }
}

class CustomRemoteViewModel(
    private val container: AppContainer,
    private val profileId: String?,
    private val remoteId: Long,
    startCategory: DeviceCategory
) : ViewModel() {
    private val _ui = MutableStateFlow(CustomUiState(category = startCategory, loading = profileId != null, editing = profileId != null))
    val ui: StateFlow<CustomUiState> = _ui.asStateFlow()
    private var nextKey = 1L

    init {
        if (profileId != null) {
            viewModelScope.launch {
                val profile = container.profiles.find(profileId)
                if (profile == null || profile.source != ProfileSource.CUSTOM) {
                    _ui.update { it.copy(loading = false) }
                    return@launch
                }
                // Rebuild the editor rows from the saved profile. All buttons were stored in display order.
                val first = (profile.commands.values + profile.extras.values).firstOrNull()
                val rows = ArrayList<CustomButton>()
                for ((b, spec) in profile.commands) rows.add(CustomButton(nextKey++, b.label, commandText(spec)))
                for ((label, spec) in profile.extras) rows.add(CustomButton(nextKey++, label, commandText(spec)))
                _ui.update {
                    it.copy(
                        loading = false,
                        name = profile.name,
                        category = profile.category,
                        protocol = first?.protocol ?: IrProtocol.NEC,
                        address = (first?.address ?: 0).toString(16),
                        sircBits = first?.bits ?: 12,
                        carrierKhz = ((first?.carrierHz ?: 38_000) / 1000.0).toString().removeSuffix(".0"),
                        buttons = rows
                    )
                }
            }
        }
    }

    private fun commandText(spec: IrCommandSpec) =
        if (spec.protocol == IrProtocol.RAW) spec.raw?.joinToString(" ").orEmpty() else spec.command.toString(16)

    fun setName(v: String) = _ui.update { it.copy(name = v) }
    fun setCategory(v: DeviceCategory) = _ui.update { it.copy(category = v) }
    fun setProtocol(v: IrProtocol) = _ui.update { it.copy(protocol = v) }
    fun setAddress(v: String) = _ui.update { it.copy(address = v) }
    fun setSircBits(v: Int) = _ui.update { it.copy(sircBits = v) }
    fun setCarrier(v: String) = _ui.update { it.copy(carrierKhz = v) }

    fun addButton(label: String = "") = _ui.update { it.copy(buttons = it.buttons + CustomButton(nextKey++, label)) }

    fun addCommonButtons() = _ui.update { state ->
        val existing = state.buttons.map { it.label.lowercase() }.toSet()
        val labels = listOf("Power", "Vol +", "Vol -", "Mute", "Ch +", "Ch -", "Up", "Down", "Left", "Right", "OK", "Back", "Menu", "Input")
        state.copy(buttons = state.buttons + labels.filter { it.lowercase() !in existing }.map { CustomButton(nextKey++, it) })
    }

    fun updateButton(key: Long, label: String? = null, command: String? = null) = _ui.update { state ->
        state.copy(buttons = state.buttons.map {
            if (it.key == key) it.copy(label = label ?: it.label, command = command ?: it.command) else it
        })
    }

    fun deleteButton(key: Long) = _ui.update { it.copy(buttons = it.buttons.filterNot { b -> b.key == key }) }

    fun move(key: Long, delta: Int) = _ui.update { state ->
        val list = state.buttons.toMutableList()
        val i = list.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in list.indices) state else {
            list.add(j, list.removeAt(i))
            state.copy(buttons = list)
        }
    }

    /** Sends one row's code through the real IR hardware so the user can check it before saving. */
    fun test(key: Long) {
        val state = _ui.value
        val button = state.buttons.firstOrNull { it.key == key } ?: return
        val spec = state.specFor(button).first ?: return
        viewModelScope.launch {
            val result = container.irController.send(spec)
            _ui.update {
                it.copy(testMessage = if (result.isSuccess) "Sent \"${button.label}\" from the IR emitter" else result.describe())
            }
        }
    }

    fun save() {
        val state = _ui.value
        if (!state.canSave) return
        viewModelScope.launch {
            val commands = LinkedHashMap<ButtonId, IrCommandSpec>()
            val extras = LinkedHashMap<String, IrCommandSpec>()
            for (b in state.buttons) {
                val spec = state.specFor(b).first ?: continue
                val label = cleanLabel(b.label)
                if (label.equals("power", true) && !commands.containsKey(ButtonId.POWER)) {
                    commands[ButtonId.POWER] = spec
                } else {
                    extras[label] = spec
                }
            }
            val id = profileId ?: ("custom_" + UUID.randomUUID().toString().take(8))
            val profile = IrProfile(
                id = id,
                category = state.category,
                brand = "Custom",
                name = state.name.trim(),
                protocolName = "CUSTOM",
                models = emptyList(),
                confidence = Confidence.UNKNOWN,
                commands = commands,
                extras = extras,
                source = ProfileSource.CUSTOM
            )
            container.profiles.saveUserProfile(profile)
            val target = if (profileId != null && remoteId > 0) {
                container.remotes.rename(remoteId, state.name)
                remoteId
            } else {
                container.remotes.add(
                    RemoteEntity(
                        name = state.name.trim(),
                        category = state.category.dbId,
                        brand = "Custom",
                        model = "",
                        profileId = id
                    )
                )
            }
            _ui.update { it.copy(savedRemoteId = target) }
        }
    }

    class Factory(
        private val container: AppContainer,
        private val profileId: String?,
        private val remoteId: Long,
        private val category: DeviceCategory
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CustomRemoteViewModel(container, profileId, remoteId, category) as T
    }
}
