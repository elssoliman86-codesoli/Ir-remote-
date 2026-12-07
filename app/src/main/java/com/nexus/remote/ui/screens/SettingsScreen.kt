package com.nexus.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ui.components.IrStatusChip
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(vm: SettingsViewModel, hardware: () -> IrHardwareStatus, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    Column(Modifier.fillMaxSize().background(NexusColors.Background).statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val hw = hardware()
            Text("INFRARED HARDWARE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IrStatusChip(hw)
            Text(
                if (hw.isUsable) {
                    "Carrier ranges reported by this phone: " +
                        (if (hw.carrierRanges.isEmpty()) "not reported" else hw.carrierRanges.joinToString()) + "."
                } else hw.problem ?: "No infrared emitter was found.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("FEEDBACK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            SettingRow("Haptic feedback", "Subtle vibration when a key is pressed", settings.haptics, vm::setHaptics)
            SettingRow("Hold to repeat", "Volume, channel and arrows repeat while held", settings.holdToRepeat, vm::setHoldToRepeat)
            SettingRow("Keep screen on", "Stop the screen from sleeping while a remote is open", settings.keepScreenOn, vm::setKeepScreenOn)

            Text("ABOUT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            Text(
                "NEXUS REMOTE works fully offline. No account, no cloud, no tracking. Remotes, favorites and profiles are stored only on this phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NexusColors.Surface).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
