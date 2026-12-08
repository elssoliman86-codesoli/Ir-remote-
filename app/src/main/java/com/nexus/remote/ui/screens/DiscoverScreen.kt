package com.nexus.remote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ir.hardware.describe
import com.nexus.remote.ui.components.IrStatusChip
import com.nexus.remote.ui.components.ProblemPanel
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.viewmodel.DiscoverViewModel

/**
 * Fast device discovery. Each screen sends one real key from one code family; the user only taps
 * "Volume +" to repeat it, "This is my device" to save it, or "Next" to try the next family.
 */
@Composable
fun DiscoverScreen(vm: DiscoverViewModel, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val ui by vm.ui.collectAsState()
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { vm.refreshHardware() }
    LaunchedEffect(ui.savedId) { ui.savedId?.let(onSaved) }

    Column(Modifier.fillMaxSize().background(NexusColors.Background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Discover device", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Point the phone at the device, then tap Next until it reacts",
                    color = NexusColors.TextSecondary, style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeviceCategory.values().filter { it != DeviceCategory.AC }.forEach { cat ->
                val on = cat == ui.category
                Text(
                    cat.label,
                    color = Color.White,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .background(if (on) NexusColors.Accent else NexusColors.Key, RoundedCornerShape(50))
                        .clickable { vm.setCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IrStatusChip(ui.hardware, onClick = vm::refreshHardware)
            val hardware = ui.hardware
            val current = ui.current
            when {
                hardware != null && !hardware.isUsable -> ProblemPanel(
                    "No infrared emitter",
                    (hardware.problem ?: "This phone cannot transmit IR.") + " Nothing can be sent, so nothing can be discovered."
                )
                ui.loading -> Text("Loading codes...", color = NexusColors.TextSecondary)
                current == null -> ProblemPanel("No codes", "There are no codes with a test key for this device type.")
                else -> {
                    Column(
                        Modifier.fillMaxWidth().background(NexusColors.Surface, RoundedCornerShape(22.dp)).padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(current.profile.brand, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                        Text(
                            current.profile.models.take(2).joinToString(", ").ifBlank { current.profile.name },
                            color = NexusColors.TextSecondary, textAlign = TextAlign.Center, maxLines = 2
                        )
                        Text(
                            "Code ${ui.index + 1} of ${ui.candidates.size}  -  sends ${if (ui.usesPower) "Power" else "Volume +"}",
                            color = NexusColors.TextSecondary, style = MaterialTheme.typography.labelMedium
                        )
                        ui.lastResult?.let { r ->
                            Text(
                                if (r.isSuccess) "Sent" else r.describe(),
                                color = if (r.isSuccess) NexusColors.Good else NexusColors.Power,
                                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
        val enabled = ui.current != null && ui.hardware?.isUsable != false
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(
                text = if (ui.usesPower) "Send Power again" else "Volume +",
                color = NexusColors.Key, contentColor = Color.White, enabled = enabled, onClick = vm::resend
            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null) }
            BigButton(
                text = "This is my device", color = NexusColors.Good, contentColor = Color.Black,
                enabled = enabled, onClick = vm::accept
            ) { Icon(Icons.Filled.Check, null) }
            BigButton(
                text = "Next", color = NexusColors.Accent, contentColor = Color.White,
                enabled = enabled, onClick = vm::next
            ) { Icon(Icons.Filled.SkipNext, null) }
        }
    }
}

@Composable
private fun BigButton(
    text: String, color: Color, contentColor: Color, enabled: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(68.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = contentColor)
    ) {
        icon()
        Spacer(Modifier.padding(4.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
