package com.nexus.remote.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ir.hardware.describe
import com.nexus.remote.ui.components.CategoryIcon
import com.nexus.remote.ui.components.IrStatusChip
import com.nexus.remote.ui.components.LocalRemote
import com.nexus.remote.ui.components.ProblemPanel
import com.nexus.remote.ui.components.RemoteActions
import com.nexus.remote.ui.components.RemoteKey
import com.nexus.remote.ui.components.RemotePowerKey
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.viewmodel.WizardStep
import com.nexus.remote.ui.viewmodel.WizardUiState
import com.nexus.remote.ui.viewmodel.WizardViewModel

private val STEP_ORDER = listOf(WizardStep.CATEGORY, WizardStep.BRAND, WizardStep.MODEL, WizardStep.TEST, WizardStep.CONFIRM, WizardStep.SAVE)

@Composable
fun WizardScreen(
    vm: WizardViewModel,
    startCategory: DeviceCategory?,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(startCategory) { if (startCategory != null && ui.category == null) vm.chooseCategory(startCategory) }
    LaunchedEffect(ui.savedId) { ui.savedId?.let(onSaved) }
    BackHandler { if (!vm.back()) onClose() }

    Column(
        Modifier.fillMaxSize().background(NexusColors.Background).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (!vm.back()) onClose() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Add remote", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Step ${STEP_ORDER.indexOf(ui.step) + 1} of ${STEP_ORDER.size}  -  " + titleFor(ui.step),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        LinearProgressIndicator(
            progress = { (STEP_ORDER.indexOf(ui.step) + 1) / STEP_ORDER.size.toFloat() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            color = NexusColors.Accent,
            trackColor = NexusColors.Key
        )
        Box(Modifier.weight(1f).padding(16.dp)) {
            when (ui.step) {
                WizardStep.CATEGORY -> CategoryStep(onPick = vm::chooseCategory)
                WizardStep.BRAND -> BrandStep(ui, vm)
                WizardStep.MODEL -> ModelStep(ui, vm)
                WizardStep.TEST -> TestStep(ui, vm)
                WizardStep.CONFIRM -> ConfirmStep(ui, vm)
                WizardStep.SAVE -> SaveStep(ui, vm)
            }
        }
    }
}

private fun titleFor(step: WizardStep) = when (step) {
    WizardStep.CATEGORY -> "Device type"
    WizardStep.BRAND -> "Manufacturer"
    WizardStep.MODEL -> "Model"
    WizardStep.TEST -> "Test signal"
    WizardStep.CONFIRM -> "Did it respond?"
    WizardStep.SAVE -> "Save"
}

@Composable
private fun CategoryStep(onPick: (DeviceCategory) -> Unit) {
    val cats = DeviceCategory.values().toList()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(cats.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { cat ->
                    Column(
                        Modifier
                            .weight(1f)
                            .height(118.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(NexusColors.Key)
                            .clickable { onPick(cat) }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CategoryIcon(cat, Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(cat.label, style = MaterialTheme.typography.labelMedium, maxLines = 2)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BrandStep(ui: WizardUiState, vm: WizardViewModel) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            if (text != null) vm.importFile(text, ui.brandQuery) else vm.setBrandQuery(ui.brandQuery)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = ui.brandQuery,
            onValueChange = vm::setBrandQuery,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Search manufacturer") },
            singleLine = true,
            shape = RoundedCornerShape(50)
        )
        val brands = ui.brands
        if (ui.importMessage != null) Text(ui.importMessage, color = NexusColors.Warn, style = MaterialTheme.typography.bodyMedium)
        if (brands.isEmpty()) {
            ProblemPanel(
                title = "Manufacturer not in the database",
                message = "No built-in codes exist for \"${ui.brandQuery}\" in ${ui.category?.label ?: "this category"}. " +
                    "You can import a community Flipper-IRDB .ir file for it, or try a Generic profile if one is listed.",
                primaryAction = "Import .ir file" to { picker.launch(arrayOf("*/*")) }
            )
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(brands) { brand ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusColors.Key)
                            .clickable { vm.chooseBrand(brand) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text(brand, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
                }
                item {
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.UploadFile, null)
                        Spacer(Modifier.size(8.dp))
                        Text("Import a Flipper-IRDB .ir file")
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelStep(ui: WizardUiState, vm: WizardViewModel) {
    val models = ui.candidates.flatMap { it.models }.distinct()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${ui.brand} ${ui.category?.label.orEmpty()}", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pick the closest model, or skip if you don't know it. ${ui.candidates.size} compatible code " +
                (if (ui.candidates.size == 1) "profile" else "profiles") + " will be tested one by one.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(models) { model ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusColors.Key)
                        .clickable { vm.chooseModel(model) }.padding(16.dp)
                ) { Text(model) }
            }
            item {
                Button(
                    onClick = { vm.chooseModel(null) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
                ) { Text(if (models.isEmpty()) "Continue" else "I don't know the model") }
            }
        }
    }
}

@Composable
private fun TestStep(ui: WizardUiState, vm: WizardViewModel) {
    val profile = ui.current
    LaunchedEffect(Unit) { vm.refreshHardware() }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IrStatusChip(ui.hardware)
        if (profile == null) {
            ProblemPanel("No profile available", "There are no code profiles for this selection.", primaryAction = "Back" to { vm.back() })
            return@Column
        }
        if (!profile.isSupported) {
            ProblemPanel(
                "Protocol not supported",
                profile.unsupportedReason.orEmpty(),
                primaryAction = if (ui.hasMoreCandidates) "Try next profile" to { vm.tryNextProfile() } else null,
                secondaryAction = "Back" to { vm.back() }
            )
            return@Column
        }
        if (ui.hardware?.isUsable == false) {
            ProblemPanel(
                "No infrared emitter",
                (ui.hardware.problem ?: "This phone cannot transmit IR.") + " The wizard cannot test a device without IR hardware, so nothing will be sent or saved as working."
            )
            return@Column
        }

        Text(profile.name, style = MaterialTheme.typography.titleLarge)
        Text(
            "Profile ${ui.candidateIndex + 1} of ${ui.candidates.size}  -  ${profile.confidence.label}",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium
        )
        Text(
            if (profile.isAc) "Point the phone's IR window at the air conditioner and press the button. It sends a real power-on frame (24 C, cool)."
            else "Point the top edge of the phone at the device and press the button. It sends the real power code of this profile.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = vm::sendTest,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Power)
        ) { Text(if (profile.isAc) "Send power-on test" else "Send power test", fontWeight = FontWeight.Bold) }

        ui.lastResult?.let { result ->
            Text(
                if (result.isSuccess) "Signal sent from the IR emitter. Android cannot tell whether the device reacted, so check it."
                else result.describe(),
                color = if (result.isSuccess) NexusColors.Good else NexusColors.Power
            )
        }

        if (!profile.isAc) {
            Text("Test remote", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val actions = remember(profile) {
                RemoteActions(profile, NexusColors.Accent, 1f, { b, _ -> vm.sendButton(b) }, { })
            }
            CompositionLocalProvider(LocalRemote provides actions) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RemotePowerKey(size = 56.dp)
                    RemoteKey(ButtonId.VOL_UP, label = "VOL+", width = 62.dp)
                    RemoteKey(ButtonId.VOL_DOWN, label = "VOL-", width = 62.dp)
                    RemoteKey(ButtonId.MUTE, label = "MUTE", width = 62.dp)
                }
            }
        }

        Button(
            onClick = vm::goToConfirm,
            enabled = ui.testSent,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
        ) { Text("Next: did the device respond?") }
    }
}

@Composable
private fun ConfirmStep(ui: WizardUiState, vm: WizardViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        Text("Did your ${ui.category?.label.orEmpty().lowercase()} respond?", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Only you can confirm this: the phone's IR hardware has no way to see the device.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::deviceResponded,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Good, contentColor = Color.Black)
        ) { Text("Yes, it worked", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = vm::backToTest, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Send the test again") }
        if (ui.hasMoreCandidates) {
            Button(
                onClick = { vm.tryNextProfile() },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Key)
            ) { Text("No - try the next profile (${ui.candidates.size - ui.candidateIndex - 1} left)") }
        } else {
            ProblemPanel(
                "No more compatible profiles",
                "None of the built-in profiles for ${ui.brand} worked. You can import a Flipper-IRDB .ir file for this exact model, " +
                    "choose a different manufacturer, or check that the phone's IR window is pointed at the device's receiver.",
                primaryAction = "Choose another manufacturer" to { vm.back(); vm.back(); vm.back() }
            )
        }
    }
}

@Composable
private fun SaveStep(ui: WizardUiState, vm: WizardViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Name your remote", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(value = ui.saveName, onValueChange = vm::setSaveName, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Text(
            "Saved on this phone only. Working profile: ${ui.current?.name.orEmpty()}",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::save,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
        ) { Text("Save remote", fontWeight = FontWeight.Bold) }
    }
}
