package com.nexus.remote.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.ProfileSource
import com.nexus.remote.ui.components.ProblemPanel
import com.nexus.remote.ui.components.RemoteActions
import com.nexus.remote.ir.protocol.TableAcEncoder
import com.nexus.remote.ui.components.MoreButtons
import com.nexus.remote.ui.components.RemoteBody
import com.nexus.remote.ui.components.RemoteLayoutFor
import com.nexus.remote.ui.components.LocalRemote
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.theme.RemoteTheme
import com.nexus.remote.ui.viewmodel.RemoteViewModel
import kotlinx.coroutines.delay

@Composable
fun RemoteScreen(vm: RemoteViewModel, onBack: () -> Unit, onOpenWizard: () -> Unit, onEditCustom: (String) -> Unit = {}) {
    val ui by vm.ui.collectAsState()
    val pulse by vm.pulse.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showRename by remember { mutableStateOf(false) }
    var showLook by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showFamilies by remember { mutableStateOf(false) }
    var transmitting by remember { mutableStateOf(false) }

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.refreshHardware() }
    LaunchedEffect(pulse) {
        if (pulse > 0) {
            transmitting = true
            delay(110)
            transmitting = false
        }
    }

    val remote = ui.remote
    val profile = ui.profile
    val theme = RemoteTheme.fromId(remote?.theme)
    val accent = theme.accent

    Box(Modifier.fillMaxSize().background(NexusColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(remote?.name ?: "Remote", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    if (profile != null) {
                        Text(profile.name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                if (remote != null) {
                    IconButton(onClick = { vm.toggleFavorite() }) {
                        Icon(
                            if (remote.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            "Favorite",
                            tint = if (remote.favorite) NexusColors.Warn else NexusColors.TextSecondary
                        )
                    }
                    if (profile != null && profile.source == ProfileSource.BUNDLED) {
                        IconButton(onClick = { vm.loadFamilies(); showFamilies = true }) { Icon(Icons.Filled.SwapHoriz, "Try another code family") }
                    }
                    if (profile?.source == ProfileSource.CUSTOM) {
                        IconButton(onClick = { onEditCustom(profile.id) }) { Icon(Icons.Filled.Build, "Edit buttons") }
                    }
                    IconButton(onClick = { showLook = true }) { Icon(Icons.Filled.Palette, "Appearance") }
                    IconButton(onClick = { showRename = true }) { Icon(Icons.Filled.Edit, "Rename") }
                    IconButton(onClick = { showDelete = true }) { Icon(Icons.Filled.Delete, "Delete", tint = NexusColors.Power) }
                }
            }

            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val hardware = ui.hardware
                when {
                    ui.loading -> Unit
                    remote == null -> ProblemPanel(
                        "Remote not found",
                        "This remote was deleted or could not be loaded.",
                        primaryAction = "Back" to onBack
                    )
                    ui.profileMissing || profile == null -> ProblemPanel(
                        "IR profile missing",
                        "The code profile used by this remote is no longer in the database (a custom or imported profile may have been removed). " +
                            "Pair the device again to pick a working profile.",
                        primaryAction = "Pair again" to onOpenWizard,
                        secondaryAction = "Delete remote" to { showDelete = true }
                    )
                    !profile.isSupported -> ProblemPanel(
                        "Protocol not supported",
                        profile.unsupportedReason ?: "This profile cannot be transmitted by this version.",
                        primaryAction = "Pair another profile" to onOpenWizard,
                        secondaryAction = "Delete remote" to { showDelete = true }
                    )
                    else -> {
                        if (hardware != null && !hardware.isUsable) {
                            ProblemPanel(
                                "No infrared emitter",
                                (hardware.problem ?: "This phone cannot transmit infrared.") +
                                    " Buttons will not send anything until you use a phone with an IR blaster. Nothing is simulated.",
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }
                        val actions = remember(profile, accent, remote.buttonScale) {
                            RemoteActions(
                                profile = profile,
                                accent = accent,
                                scale = remote.buttonScale,
                                press = { b: ButtonId, repeat: Boolean -> vm.press(b, repeat) },
                                unavailable = { b: ButtonId -> vm.unavailable(b) },
                                pressExtra = { label: String, repeat: Boolean -> vm.pressExtra(label, repeat) }
                            )
                        }
                        CompositionLocalProvider(LocalRemote provides actions) {
                            RemoteBody(accent = accent, transmitting = transmitting) {
                                val encoder = profile.acEncoder
                                if (profile.isAc && encoder != null) {
                                    AcRemoteContent(
                                        state = ui.acState,
                                        caps = encoder.capabilities,
                                        accent = accent,
                                        timerRemainingSec = ui.timerRemainingSec,
                                        onChange = vm::updateAc,
                                        onTimer = vm::setOffTimer
                                    )
                                    MoreButtons(profile, AC_UI_KEYS, skipExtra = { TableAcEncoder.isStateLabel(it) })
                                } else {
                                    RemoteLayoutFor(profile, remote.layout)
                                }
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
    }

    if (showFamilies && profile != null) {
        val families by vm.families.collectAsState()
        AlertDialog(
            onDismissRequest = { showFamilies = false },
            title = { Text("Try another code family") },
            text = {
                Column {
                    Text(
                        "If some keys (for example the arrows) do nothing, the code family may not match your device exactly. " +
                            "Pick another one, close this and test the keys. The same brand is listed first.",
                        color = NexusColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.height(340.dp)) {
                        items(families, key = { it.id }) { f ->
                            val current = f.id == profile.id
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !current) { vm.switchProfile(f); showFamilies = false }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    f.brand + if (current) "  (current)" else "",
                                    fontWeight = FontWeight.Bold,
                                    color = if (current) NexusColors.Accent else Color.White
                                )
                                Text(
                                    f.models.take(3).joinToString(", ").ifBlank { f.name } + " \u2022 " + f.confidence.label +
                                        " \u2022 ${f.commands.size + f.extras.size} buttons",
                                    color = NexusColors.TextSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFamilies = false }) { Text("Close") } }
        )
    }

    if (showRename && remote != null) {
        var text by remember { mutableStateOf(remote.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename remote") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(text); showRename = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } }
        )
    }

    if (showDelete && remote != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete \"${remote.name}\"?") },
            text = { Text("The saved remote is removed from this phone. Its IR profile stays in the database.") },
            confirmButton = {
                TextButton(onClick = { showDelete = false; vm.delete(onBack) }) { Text("Delete", color = NexusColors.Power) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } }
        )
    }

    if (showLook && remote != null) {
        var selTheme by remember { mutableStateOf(remote.theme) }
        var selScale by remember { mutableStateOf(remote.buttonScale) }
        var selLayout by remember { mutableStateOf(remote.layout) }
        AlertDialog(
            onDismissRequest = { showLook = false },
            title = { Text("Appearance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RemoteTheme.values().forEach { t ->
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .background(t.accent, CircleShape)
                                    .border(if (selTheme == t.id) 3.dp else 0.dp, Color.White, CircleShape)
                                    .clickable { selTheme = t.id }
                            )
                        }
                    }
                    Text("Button size", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(
                        options = listOf("Small" to 0.88f, "Normal" to 1f, "Large" to 1.12f),
                        selected = selScale,
                        onSelect = { selScale = it }
                    )
                    Text("Layout", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(
                        options = listOf("Full" to "FULL", "Compact" to "COMPACT"),
                        selected = selLayout,
                        onSelect = { selLayout = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.saveLook(selTheme, selScale, selLayout); showLook = false }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showLook = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun <T> ChoiceRow(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, value) ->
            val on = value == selected
            Text(
                text = label,
                color = Color.White,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .background(if (on) NexusColors.Accent else NexusColors.Key, RoundedCornerShape(50))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

private val AC_UI_KEYS = setOf(
    ButtonId.POWER, ButtonId.POWER_ON, ButtonId.POWER_OFF, ButtonId.AC_SWING, ButtonId.AC_TURBO, ButtonId.AC_SLEEP
)
