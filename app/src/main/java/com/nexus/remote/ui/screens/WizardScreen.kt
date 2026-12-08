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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.text.style.TextAlign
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

private val STEP_ORDER = listOf(WizardStep.CATEGORY, WizardStep.BRAND, WizardStep.MODEL, WizardStep.TEST, WizardStep.SAVE)

@Composable
fun WizardScreen(
    vm: WizardViewModel,
    startCategory: DeviceCategory?,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
    onCustom: () -> Unit = {}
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
                WizardStep.BRAND -> BrandStep(ui, vm, onCustom)
                WizardStep.MODEL -> ModelStep(ui, vm)
                WizardStep.TEST -> TestStep(ui, vm)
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
    WizardStep.SAVE -> "Save"
}

@Composable
private fun CategoryStep(onPick: (DeviceCategory) -> Unit) {
    val cats = DeviceCategory.values().toList()
    Column {
        Text("What do you want to control?", style = MaterialTheme.typography.titleLarge)
        Text(
            "${cats.size} device types. Pick the closest one; if yours is not listed, choose Other or build a custom remote.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f, fill = false)) {
            items(cats.chunked(2)) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { cat ->
                        Column(
                            Modifier
                                .weight(1f)
                                .height(150.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(NexusColors.Key)
                                .clickable { onPick(cat) }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CategoryIcon(cat, Modifier.size(68.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(cat.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = TextAlign.Center)
                            Text(
                                cat.hint,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun BrandStep(ui: WizardUiState, vm: WizardViewModel, onCustom: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            if (text != null) vm.importFile(text)
        }
    }
    val shown = remember(ui.brandEntries, ui.brandQuery) {
        val q = ui.brandQuery.trim()
        if (q.isEmpty()) ui.brandEntries else ui.brandEntries.filter { it.name.contains(q, ignoreCase = true) }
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
        if (ui.importMessage != null) Text(ui.importMessage, color = NexusColors.Warn, style = MaterialTheme.typography.bodyMedium)
        if (ui.loading) {
            Text("Loading codes...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.brandQuery.isBlank() && ui.profiles.isNotEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusColors.Accent.copy(alpha = 0.18f))
                                .border(1.dp, NexusColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .clickable { vm.startScan() }.padding(16.dp)
                        ) {
                            Text("I don't know the brand", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                "Tries every code family one by one, most common first. Tap Yes when the device reacts.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        ProblemPanel(
                            title = "Manufacturer not in the database",
                            message = "No built-in codes for \"${ui.brandQuery}\" in ${ui.category?.label ?: "this category"}. " +
                                "Use \"I don't know the brand\", import a Flipper-IRDB .ir file, or build a custom remote.",
                            primaryAction = "Import .ir file" to { picker.launch(arrayOf("*/*")) },
                            secondaryAction = "Custom remote" to onCustom
                        )
                    }
                }
                items(shown, key = { it.name }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusColors.Key)
                            .clickable { vm.chooseBrand(entry.name) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(entry.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text("${entry.profiles}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
                item {
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.UploadFile, null)
                        Spacer(Modifier.size(8.dp))
                        Text("Import a Flipper-IRDB .ir file")
                    }
                }
                item {
                    OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth()) { Text("Build a custom remote") }
                }
            }
        }
    }
}

@Composable
private fun ModelStep(ui: WizardUiState, vm: WizardViewModel) {
    val models = ui.models
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${ui.brand} ${ui.category?.label.orEmpty()}", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pick your model if it is listed, or skip. The wizard tests ${ui.candidates.size} code " +
                (if (ui.candidates.size == 1) "family" else "families") + " one by one, starting with this brand.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = { vm.chooseModel(null) },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
        ) { Text(if (models.isEmpty()) "Continue" else "I don't know the model") }
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(models, key = { it }) { model ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusColors.Key)
                        .clickable { vm.chooseModel(model) }.padding(16.dp)
                ) { Text(model) }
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
        if (ui.hardware?.isUsable == false) {
            ProblemPanel(
                "No infrared emitter",
                (ui.hardware.problem ?: "This phone cannot transmit IR.") +
                    " The wizard cannot test a device without IR hardware, so nothing will be sent or saved as working."
            )
            return@Column
        }
        if (ui.exhausted) {
            ProblemPanel(
                "No more code families to try",
                "None of the ${ui.candidates.size} code families made the device react. Check that the phone's IR window " +
                    "points at the device's receiver, try again from a shorter distance, import a .ir file for your exact model, " +
                    "or build a custom remote.",
                primaryAction = "Start over" to { vm.chooseCategory(ui.category ?: DeviceCategory.TV) },
                secondaryAction = "Back" to { vm.back() }
            )
            return@Column
        }

        Text("${profile.brand}  -  ${profile.name}", style = MaterialTheme.typography.titleLarge)
        Text(
            "Code family ${ui.candidateIndex + 1} of ${ui.candidates.size}  -  ${profile.confidence.label}",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium
        )
        Text(
            if (profile.isAc) "Point the phone's IR window at the air conditioner. The test sends a real power-on state (cool, about 24 C)."
            else "Point the top edge of the phone at the device. The test sends the real power code of this family.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = vm::sendTest,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Power)
        ) { Text(if (ui.testSent) "Send again" else "Send test signal", fontWeight = FontWeight.Bold) }

        ui.lastResult?.let { result ->
            Text(
                if (result.isSuccess) "Signal sent from the IR emitter. Android cannot tell whether the device reacted, so check it."
                else result.describe(),
                color = if (result.isSuccess) NexusColors.Good else NexusColors.Power
            )
        }

        if (!profile.isAc) {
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
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RemoteKey(ButtonId.LEFT, icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft, width = 56.dp)
                    RemoteKey(ButtonId.UP, icon = Icons.Filled.KeyboardArrowUp, width = 56.dp)
                    RemoteKey(ButtonId.DOWN, icon = Icons.Filled.KeyboardArrowDown, width = 56.dp)
                    RemoteKey(ButtonId.RIGHT, icon = Icons.AutoMirrored.Filled.KeyboardArrowRight, width = 56.dp)
                    RemoteKey(ButtonId.OK, label = "OK", width = 56.dp)
                }
            }
            if (ui.variants.size > 1) {
                OutlinedButton(
                    onClick = vm::nextVariant,
                    enabled = ui.hasMoreVariants,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        if (ui.hasMoreVariants) "Arrows or other keys do nothing? Try another key set (${ui.variantIndex + 1}/${ui.variants.size})"
                        else "No more key sets with this power code (${ui.variants.size}/${ui.variants.size})",
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Text("Did the device respond?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        Button(
            onClick = vm::deviceResponded,
            enabled = ui.testSent,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Good, contentColor = Color.Black)
        ) { Text("Yes, it worked", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = vm::didNotRespond, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Text(if (ui.hasMoreCandidates) "No - try the next one (${ui.candidates.size - ui.candidateIndex - 1} left)" else "No - nothing left to try")
        }
    }
}

@Composable
private fun SaveStep(ui: WizardUiState, vm: WizardViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Name your remote", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(value = ui.saveName, onValueChange = vm::setSaveName, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Text(
            "Saved on this phone only. Code family: ${ui.current?.brand.orEmpty()} ${ui.current?.name.orEmpty()}",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::save,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
        ) { Text("Save remote", fontWeight = FontWeight.Bold) }
    }
}
