package com.nexus.remote.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.ir.protocol.AcCapabilities
import com.nexus.remote.ir.protocol.AcFan
import com.nexus.remote.ir.protocol.AcMode
import com.nexus.remote.ir.protocol.AcState
import com.nexus.remote.ui.components.PhysicalKey
import com.nexus.remote.ui.components.PowerKey
import com.nexus.remote.ui.components.SectionLabel
import com.nexus.remote.ui.theme.NexusColors

private fun modeIcon(m: AcMode): ImageVector = when (m) {
    AcMode.COOL -> Icons.Filled.AcUnit
    AcMode.HEAT -> Icons.Filled.WbSunny
    AcMode.DRY -> Icons.Filled.WaterDrop
    AcMode.FAN -> Icons.Filled.Air
    AcMode.AUTO -> Icons.Filled.AutoMode
}

/**
 * Dedicated air-conditioner remote. The temperature is the hero element; every control maps to a
 * real field of the AC state that is transmitted as a full frame (see [com.nexus.remote.ir.protocol.AcProtocolEncoder]).
 * Controls the protocol cannot do are disabled, never faked.
 */
@Composable
fun AcRemoteContent(
    state: AcState,
    caps: AcCapabilities,
    accent: Color,
    timerRemainingSec: Int?,
    onChange: ((AcState) -> AcState) -> Unit,
    onTimer: (Int?) -> Unit
) {
    val modeColor = when (state.mode) {
        AcMode.COOL -> Color(0xFF4DB6FF)
        AcMode.HEAT -> Color(0xFFFF8A4D)
        AcMode.DRY -> Color(0xFF5ED4C0)
        AcMode.FAN -> Color(0xFFB0BEC5)
        AcMode.AUTO -> accent
    }

    // Display panel
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1019), Color(0xFF0F1826))))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StatusPill(if (state.power) "ON" else "OFF", if (state.power) NexusColors.Good else NexusColors.TextSecondary)
            StatusPill(state.mode.label.uppercase(), modeColor, enabled = state.power)
        }
        Spacer(Modifier.height(4.dp))
        // Big temperature with a slide animation on every change
        AnimatedContent(
            targetState = state.tempC,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120)))
                } else {
                    (slideInVertically(tween(180)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(120)))
                }
            },
            label = "temp"
        ) { temp ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = if (state.mode == AcMode.FAN) "--" else temp.toString(),
                    fontSize = 110.sp,
                    fontWeight = FontWeight.Light,
                    color = if (state.power) Color.White else Color.White.copy(alpha = 0.3f),
                    lineHeight = 112.sp
                )
                Text(
                    text = "°C",
                    fontSize = 28.sp,
                    color = if (state.power) modeColor else Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.padding(top = 18.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoChip(Icons.Filled.Air, "Fan " + state.fan.label, state.power)
            InfoChip(Icons.Filled.SwapVert, "Swing " + if (state.swing) "on" else "off", state.power)
            if (state.turbo) InfoChip(Icons.Filled.Bolt, "Turbo", state.power)
            if (state.sleep) InfoChip(Icons.Filled.Bedtime, "Sleep", state.power)
        }
        if (timerRemainingSec != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Auto-off in ${formatTimer(timerRemainingSec)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }

    Spacer(Modifier.height(18.dp))

    // Temperature and power row
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        PhysicalKey(
            description = "Temperature down",
            modifier = Modifier.size(width = 88.dp, height = 88.dp),
            shape = CircleShape,
            enabled = state.mode != AcMode.FAN && caps.canStep(state.mode, state.tempC, -1),
            repeatable = true,
            onRepeat = { onChange { it.copy(tempC = caps.step(it.mode, it.tempC, -1)) } },
            onPress = { onChange { it.copy(tempC = caps.step(it.mode, it.tempC, -1)) } }
        ) { Icon(Icons.Filled.Remove, null, tint = Color.White, modifier = Modifier.size(38.dp)) }

        PowerKey(
            size = 76.dp,
            onPress = { onChange { it.copy(power = !it.power) } }
        )

        PhysicalKey(
            description = "Temperature up",
            modifier = Modifier.size(width = 88.dp, height = 88.dp),
            shape = CircleShape,
            enabled = state.mode != AcMode.FAN && caps.canStep(state.mode, state.tempC, 1),
            repeatable = true,
            onRepeat = { onChange { it.copy(tempC = caps.step(it.mode, it.tempC, 1)) } },
            onPress = { onChange { it.copy(tempC = caps.step(it.mode, it.tempC, 1)) } }
        ) { Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
    }

    SectionLabel("Mode")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AcMode.values().forEach { mode ->
            val supported = mode in caps.modes
            if (supported || caps.temps == null) PhysicalKey(
                description = mode.label,
                modifier = Modifier.weight(1f).height(66.dp),
                enabled = supported,
                selected = state.mode == mode && state.power,
                accent = accent,
                onPress = { onChange { it.copy(mode = mode) } }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(modeIcon(mode), null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Text(mode.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (caps.fans.isNotEmpty()) SectionLabel("Fan speed")
    if (caps.fans.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AcFan.values().forEach { fan ->
            PhysicalKey(
                description = "Fan " + fan.label,
                modifier = Modifier.weight(1f).height(52.dp),
                enabled = fan in caps.fans,
                selected = state.fan == fan && state.power,
                accent = accent,
                onPress = { onChange { it.copy(fan = fan) } }
            ) { Text(fan.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }

    SectionLabel("Features")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FeatureKey("Swing", Icons.Filled.SwapVert, state.swing, caps.swing, accent, Modifier.weight(1f)) {
            onChange { it.copy(swing = !it.swing) }
        }
        FeatureKey("Turbo", Icons.Filled.Bolt, state.turbo, caps.turbo, accent, Modifier.weight(1f)) {
            onChange { it.copy(turbo = !it.turbo) }
        }
        FeatureKey("Sleep", Icons.Filled.Bedtime, state.sleep, caps.sleep, accent, Modifier.weight(1f)) {
            onChange { it.copy(sleep = !it.sleep) }
        }
        TimerKey(timerRemainingSec, state.power, accent, Modifier.weight(1f), onTimer)
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "Changes are sent as a complete state, like a real AC remote. If the display ever differs from the unit, press Power twice to resync.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun FeatureKey(
    label: String,
    icon: ImageVector,
    on: Boolean,
    supported: Boolean,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    PhysicalKey(
        description = label,
        modifier = modifier.height(66.dp),
        enabled = supported,
        selected = on,
        accent = accent,
        onPress = onClick
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private val TIMER_STEPS = listOf<Int?>(null, 30, 60, 120, 240, 480)

@Composable
private fun TimerKey(remaining: Int?, power: Boolean, accent: Color, modifier: Modifier, onTimer: (Int?) -> Unit) {
    // Tapping cycles through off -> 30m -> 1h -> 2h -> 4h -> 8h. Only meaningful while the unit is on.
    val currentIndex = remaining?.let { r ->
        val minutes = (r + 59) / 60
        TIMER_STEPS.indexOfFirst { it != null && it >= minutes }.takeIf { it >= 0 }
    } ?: 0
    PhysicalKey(
        description = "Auto-off timer",
        modifier = modifier.height(66.dp),
        enabled = power,
        selected = remaining != null,
        accent = accent,
        onPress = { onTimer(TIMER_STEPS[(currentIndex + 1) % TIMER_STEPS.size]) }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Timer, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(
                if (remaining != null) formatTimer(remaining) else "Timer",
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, enabled: Boolean = true) {
    Text(
        text = text,
        color = if (enabled) color else color.copy(alpha = 0.35f),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = if (enabled) 0.14f else 0.05f))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

@Composable
private fun InfoChip(icon: ImageVector, text: String, on: Boolean) {
    val c = if (on) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = c, modifier = Modifier.size(16.dp))
        Text(text, color = c, style = MaterialTheme.typography.labelMedium)
    }
}

private fun formatTimer(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m.toString().padStart(2, '0')}m" else "${m}m ${(sec % 60).toString().padStart(2, '0')}s"
}
