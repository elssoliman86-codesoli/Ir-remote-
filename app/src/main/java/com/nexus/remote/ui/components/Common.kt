package com.nexus.remote.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ui.theme.NexusColors

/**
 * The matte-black remote body that every remote layout sits on. The small lens at the top glows briefly
 * whenever a signal is handed to the IR emitter.
 */
@Composable
fun RemoteBody(
    accent: Color,
    transmitting: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val lens by animateColorAsState(
        targetValue = if (transmitting) accent else Color(0xFF1A2230),
        animationSpec = tween(if (transmitting) 40 else 260),
        label = "irLens"
    )
    val shape = RoundedCornerShape(44.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF151D2B), Color(0xFF0C121C))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(9.dp)
                .clip(CircleShape)
                .background(lens)
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** Short label above a group of keys. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp)
    )
}

/** Hardware status pill: green when an IR emitter was found, red with the reason otherwise. */
@Composable
fun IrStatusChip(status: IrHardwareStatus?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val ok = status?.isUsable == true
    val color = when {
        status == null -> NexusColors.TextSecondary
        ok -> NexusColors.Good
        else -> NexusColors.Power
    }
    val text = when {
        status == null -> "Checking IR hardware..."
        ok -> {
            val range = status.carrierRanges.joinToString(" / ")
            if (range.isEmpty()) "IR blaster ready" else "IR blaster ready  |  $range"
        }
        else -> "No IR emitter"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.45f)), RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** Clear explanation + recovery actions, used wherever something cannot work (no hardware, bad profile...). */
@Composable
fun ProblemPanel(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    primaryAction: Pair<String, () -> Unit>? = null,
    secondaryAction: Pair<String, () -> Unit>? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(NexusColors.Surface)
            .border(1.dp, NexusColors.Power.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = NexusColors.Power)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (primaryAction != null || secondaryAction != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (primaryAction != null) {
                    Button(
                        onClick = primaryAction.second,
                        colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Accent)
                    ) { Text(primaryAction.first) }
                }
                if (secondaryAction != null) {
                    OutlinedButton(onClick = secondaryAction.second) { Text(secondaryAction.first) }
                }
            }
        }
    }
}
