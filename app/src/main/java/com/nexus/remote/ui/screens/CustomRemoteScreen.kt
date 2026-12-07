package com.nexus.remote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ir.protocol.IrProtocol
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.viewmodel.CustomButton
import com.nexus.remote.ui.viewmodel.CustomRemoteViewModel
import com.nexus.remote.ui.viewmodel.CustomUiState

/**
 * Builds or edits a remote from codes the user already knows (for example from a manufacturer's code table).
 * Every row can be test-sent through the real IR emitter before the remote is saved.
 */
@Composable
fun CustomRemoteScreen(vm: CustomRemoteViewModel, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val ui by vm.ui.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    BackHandler(onBack = onClose)
    LaunchedEffect(ui.savedRemoteId) { ui.savedRemoteId?.let(onSaved) }
    LaunchedEffect(ui.testMessage) { ui.testMessage?.let { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize().background(NexusColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(
                    if (ui.editing) "Edit custom remote" else "Custom remote",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = vm::save, enabled = ui.canSave) { Text("Save") }
                androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
            }
            if (ui.loading) return@Column
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        "Enter IR codes in hexadecimal exactly as a code table or another remote's database lists them. " +
                            "Use Test on each row: the code is sent through the phone's real IR emitter.",
                        color = NexusColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                item {
                    OutlinedTextField(
                        value = ui.name, onValueChange = vm::setName, label = { Text("Remote name") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                item { CategoryPicker(ui.category, vm::setCategory) }
                item { ProtocolSettings(ui, vm) }
                items(ui.buttons, key = { it.key }) { button ->
                    ButtonRow(
                        button = button, error = ui.errorFor(button),
                        isRaw = ui.protocol == IrProtocol.RAW,
                        onLabel = { vm.updateButton(button.key, label = it) },
                        onCommand = { vm.updateButton(button.key, command = it) },
                        onTest = { vm.test(button.key) },
                        onUp = { vm.move(button.key, -1) },
                        onDown = { vm.move(button.key, 1) },
                        onDelete = { vm.deleteButton(button.key) }
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { vm.addButton() }) {
                            Icon(Icons.Filled.Add, null)
                            Text("  Add button")
                        }
                        OutlinedButton(onClick = vm::addCommonButtons) { Text("Add common buttons") }
                    }
                }
                item {
                    if (!ui.canSave) {
                        Text(
                            when {
                                ui.name.isBlank() -> "Give the remote a name to save it."
                                ui.buttons.isEmpty() -> "Add at least one button."
                                else -> "Fix the rows marked in red to save."
                            },
                            color = NexusColors.Warn, style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
    }
}

@Composable
private fun CategoryPicker(selected: DeviceCategory, onSelect: (DeviceCategory) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DeviceCategory.values().forEach { Chip(it.label, it == selected) { onSelect(it) } }
    }
}

@Composable
private fun ProtocolSettings(ui: CustomUiState, vm: CustomRemoteViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Protocol", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IrProtocol.values().forEach { Chip(it.label, it == ui.protocol) { vm.setProtocol(it) } }
        }
        if (ui.protocol == IrProtocol.RAW) {
            OutlinedTextField(
                value = ui.carrierKhz, onValueChange = vm::setCarrier, label = { Text("Carrier (kHz)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedTextField(
                value = ui.address, onValueChange = vm::setAddress, label = { Text("Address (hex)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (ui.protocol == IrProtocol.SIRC) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(12, 15, 20).forEach { Chip("$it bit", it == ui.sircBits) { vm.setSircBits(it) } }
                }
            }
        }
    }
}

@Composable
private fun ButtonRow(
    button: CustomButton, error: String?, isRaw: Boolean,
    onLabel: (String) -> Unit, onCommand: (String) -> Unit,
    onTest: () -> Unit, onUp: () -> Unit, onDown: () -> Unit, onDelete: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().background(NexusColors.Surface, RoundedCornerShape(14.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = button.label, onValueChange = onLabel, label = { Text("Button name") },
                singleLine = true, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onTest, enabled = error == null) { Icon(Icons.Filled.PlayArrow, "Test", tint = NexusColors.Accent) }
        }
        OutlinedTextField(
            value = button.command, onValueChange = onCommand,
            label = { Text(if (isRaw) "Timings in microseconds (on off on off ...)" else "Command (hex)") },
            singleLine = !isRaw, isError = error != null && button.label.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                error ?: "Ready",
                color = if (error == null) NexusColors.Good else NexusColors.Power,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onUp) { Icon(Icons.Filled.ArrowUpward, "Move up") }
            IconButton(onClick = onDown) { Icon(Icons.Filled.ArrowDownward, "Move down") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete button", tint = NexusColors.Power) }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = Color.White,
        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .background(if (on) NexusColors.Accent else NexusColors.Key, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
