package com.nexus.remote.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.ui.theme.NexusColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Circular navigation pad drawn like a physical remote component: a raised ring split into four arrow
 * segments around a large OK button. Touch handling maps the finger position to a segment, so the whole
 * ring behaves as four big targets plus the centre.
 */
@Composable
fun DPad(modifier: Modifier = Modifier, size: Dp = 252.dp) {
    val remote = LocalRemote.current
    val prefs = LocalUiPrefs.current
    val currentRemote by rememberUpdatedState(remote)
    val currentPrefs by rememberUpdatedState(prefs)
    var pressed by remember { mutableStateOf<ButtonId?>(null) }
    val okScale by animateFloatAsState(
        targetValue = if (pressed == ButtonId.OK) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "okScale"
    )
    val accent = remote.accent
    val actualSize = size * remote.scale.coerceIn(0.9f, 1.08f)

    Box(
        modifier = modifier
            .size(actualSize)
            .semantics { contentDescription = "Navigation pad" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(actualSize)
                .pointerInput(Unit) {
                    val padWidth = this.size.width.toFloat()
                    val padHeight = this.size.height.toFloat()
                    detectTapGestures(onPress = { offset ->
                        val region = regionAt(offset, padWidth, padHeight) ?: return@detectTapGestures
                        val r = currentRemote
                        val p = currentPrefs
                        if (!r.has(region)) {
                            r.unavailable(region)
                            return@detectTapGestures
                        }
                        pressed = region
                        p.haptics.tick()
                        r.press(region, false)
                        try {
                            coroutineScope {
                                val job = if (region != ButtonId.OK && p.holdRepeat) {
                                    launch {
                                        delay(450)
                                        while (isActive) {
                                            currentRemote.press(region, true)
                                            delay(120)
                                        }
                                    }
                                } else null
                                awaitRelease()
                                job?.cancel()
                            }
                        } finally {
                            pressed = null
                        }
                    })
                }
        ) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val okRadius = radius * OK_FRACTION

            // Soft drop shadow under the whole component.
            drawCircle(Color.Black.copy(alpha = 0.55f), radius, center + Offset(0f, 8.dp.toPx()))
            // Raised outer ring.
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(NexusColors.KeyTop, NexusColors.KeyBottom),
                    startY = center.y - radius,
                    endY = center.y + radius
                ),
                radius = radius,
                center = center
            )
            // Top rim highlight and bottom rim shade.
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.2f), Color.Transparent),
                    startY = center.y - radius,
                    endY = center.y
                ),
                radius = radius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // Inner groove where the OK button sits.
            drawCircle(Color.Black.copy(alpha = 0.55f), okRadius + 7.dp.toPx(), center)

            // Pressed segment glow.
            val active = pressed
            if (active != null && active != ButtonId.OK) {
                val start = when (active) {
                    ButtonId.UP -> -135f
                    ButtonId.RIGHT -> -45f
                    ButtonId.DOWN -> 45f
                    else -> 135f
                }
                val ringMid = (radius + okRadius + 7.dp.toPx()) / 2f
                val ringWidth = radius - okRadius - 7.dp.toPx() - 4.dp.toPx()
                drawArc(
                    color = accent.copy(alpha = 0.42f),
                    startAngle = start,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringMid, center.y - ringMid),
                    size = Size(ringMid * 2, ringMid * 2),
                    style = Stroke(width = ringWidth)
                )
            }

            // Arrow chevrons (dimmed when the profile has no code for that direction).
            val chevronDistance = radius * 0.72f
            val arm = radius * 0.085f
            val directions = listOf(
                ButtonId.UP to 0f, ButtonId.RIGHT to 90f, ButtonId.DOWN to 180f, ButtonId.LEFT to 270f
            )
            for ((button, degrees) in directions) {
                val tint = if (remote.has(button)) Color.White else Color.White.copy(alpha = 0.25f)
                rotate(degrees, pivot = center) {
                    drawChevron(center, chevronDistance, arm, tint)
                }
            }

            // Centre OK button.
            val ok = okRadius * okScale
            drawCircle(Color.Black.copy(alpha = 0.5f), ok, center + Offset(0f, 3.dp.toPx()))
            drawCircle(
                brush = Brush.verticalGradient(
                    if (pressed == ButtonId.OK) listOf(accent.copy(alpha = 0.7f), accent)
                    else listOf(accent, accent.copy(alpha = 0.7f)),
                    startY = center.y - ok,
                    endY = center.y + ok
                ),
                radius = ok,
                center = center
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                    startY = center.y - ok,
                    endY = center.y
                ),
                radius = ok - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Text(
            text = "OK",
            color = Color.White.copy(alpha = if (remote.has(ButtonId.OK)) 1f else 0.4f),
            fontSize = (actualSize.value * 0.095f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private const val OK_FRACTION = 0.36f

private fun DrawScope.drawChevron(center: Offset, distance: Float, arm: Float, tint: Color) {
    val path = Path().apply {
        moveTo(center.x - arm * 1.4f, center.y - distance + arm * 0.7f)
        lineTo(center.x, center.y - distance - arm * 0.7f)
        lineTo(center.x + arm * 1.4f, center.y - distance + arm * 0.7f)
    }
    drawPath(path, tint, style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Maps a touch point on the pad to the button under it, or null when outside the ring. */
private fun regionAt(offset: Offset, width: Float, height: Float): ButtonId? {
    val cx = width / 2f
    val cy = height / 2f
    val dx = offset.x - cx
    val dy = offset.y - cy
    val distance = hypot(dx, dy)
    val radius = minOf(width, height) / 2f
    if (distance > radius) return null
    if (distance <= radius * OK_FRACTION + 6f) return ButtonId.OK
    val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    return when {
        angle >= -135 && angle < -45 -> ButtonId.UP
        angle >= -45 && angle < 45 -> ButtonId.RIGHT
        angle >= 45 && angle < 135 -> ButtonId.DOWN
        else -> ButtonId.LEFT
    }
}
