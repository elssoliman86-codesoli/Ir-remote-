package com.nexus.remote.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.ui.theme.NexusColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class KeyStyle { RAISED, FLAT }

/**
 * The basic physical key: gradient surface, top highlight, drop shadow, springy press animation,
 * haptic tick and optional hold-to-repeat. Everything on a remote is built from this.
 */
@Composable
fun PhysicalKey(
    description: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    enabled: Boolean = true,
    selected: Boolean = false,
    accent: Color = NexusColors.Accent,
    baseColor: Color? = null,
    repeatable: Boolean = false,
    style: KeyStyle = KeyStyle.RAISED,
    onUnavailable: () -> Unit = {},
    onRepeat: () -> Unit = {},
    onPress: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val prefs = LocalUiPrefs.current
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRepeat by rememberUpdatedState(onRepeat)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "keyScale"
    )
    val elevation by animateDpAsState(
        targetValue = when {
            style == KeyStyle.FLAT -> 0.dp
            pressed -> 1.dp
            else -> 7.dp
        },
        animationSpec = tween(70),
        label = "keyElevation"
    )

    val brush = when {
        style == KeyStyle.FLAT -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (pressed) 0.10f else 0f), Color.White.copy(alpha = if (pressed) 0.10f else 0f))
        )
        selected -> Brush.verticalGradient(
            if (pressed) listOf(accent.copy(alpha = 0.75f), accent.copy(alpha = 0.95f))
            else listOf(accent.copy(alpha = 1f), accent.copy(alpha = 0.78f))
        )
        baseColor != null -> Brush.verticalGradient(
            if (pressed) listOf(baseColor.copy(alpha = 0.8f), baseColor) else listOf(baseColor, baseColor.copy(alpha = 0.78f))
        )
        else -> Brush.verticalGradient(
            if (pressed) listOf(NexusColors.KeyBottom, NexusColors.Key) else listOf(NexusColors.KeyTop, NexusColors.KeyBottom)
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.38f
            }
            .softShadow(elevation, shape)
            .clip(shape)
            .background(brush)
            .then(
                if (style == KeyStyle.RAISED) {
                    Modifier.border(
                        1.dp,
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (pressed) 0.04f else 0.16f), Color.Transparent)),
                        shape
                    )
                } else Modifier
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                onClick(label = description) {
                    if (enabled) currentOnPress() else currentOnUnavailable()
                    true
                }
            }
            .pointerInput(enabled, repeatable, prefs) {
                detectTapGestures(onPress = {
                    if (!enabled) {
                        currentOnUnavailable()
                        return@detectTapGestures
                    }
                    pressed = true
                    prefs.haptics.tick()
                    currentOnPress()
                    try {
                        coroutineScope {
                            val job = if (repeatable && prefs.holdRepeat) {
                                launch {
                                    delay(450)
                                    while (isActive) {
                                        currentOnRepeat()
                                        delay(120)
                                    }
                                }
                            } else null
                            awaitRelease()
                            job?.cancel()
                        }
                    } finally {
                        pressed = false
                    }
                })
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** A key bound to a logical remote button. Sends the real IR command of the active profile. */
@Composable
fun RemoteKey(
    button: ButtonId,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String? = null,
    width: Dp = 64.dp,
    height: Dp = 48.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    repeatable: Boolean = false,
    style: KeyStyle = KeyStyle.RAISED,
    baseColor: Color? = null,
    textSize: Int = 16
) {
    val remote = LocalRemote.current
    val s = remote.scale
    PhysicalKey(
        description = button.label,
        modifier = modifier.size(width * s, height * s),
        shape = shape,
        enabled = remote.has(button),
        baseColor = baseColor,
        accent = remote.accent,
        repeatable = repeatable,
        style = style,
        onUnavailable = { remote.unavailable(button) },
        onRepeat = { remote.press(button, true) },
        onPress = { remote.press(button, false) }
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp * s))
        } else {
            Text(
                text = label ?: button.label,
                color = Color.White,
                fontSize = textSize.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/** The big red power key with a ripple ring that confirms every press. */
@Composable
fun PowerKey(
    modifier: Modifier = Modifier,
    description: String = "Power",
    size: Dp = 64.dp,
    enabled: Boolean = true,
    onUnavailable: () -> Unit = {},
    onPress: () -> Unit
) {
    val pulse = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val power = NexusColors.Power

    Box(modifier = modifier.size(size + 28.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size + 28.dp)) {
            val p = pulse.value
            if (p < 1f) {
                drawCircle(
                    color = power.copy(alpha = (1f - p) * 0.6f),
                    radius = (size.toPx() / 2f) + (14.dp.toPx() * p),
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        PhysicalKey(
            description = description,
            modifier = Modifier.size(size),
            shape = CircleShape,
            enabled = enabled,
            baseColor = power,
            onUnavailable = onUnavailable,
            onPress = {
                scope.launch {
                    pulse.snapTo(0f)
                    pulse.animateTo(1f, tween(520))
                }
                onPress()
            }
        ) {
            Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.46f))
        }
    }
}

/** Power key bound to the active profile's POWER command. */
@Composable
fun RemotePowerKey(modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val remote = LocalRemote.current
    PowerKey(
        modifier = modifier,
        size = size * remote.scale,
        enabled = remote.has(ButtonId.POWER),
        onUnavailable = { remote.unavailable(ButtonId.POWER) },
        onPress = { remote.press(ButtonId.POWER, false) }
    )
}

/** Vertical + / - rocker used for volume and channel, like the pill-shaped keys on real remotes. */
@Composable
fun Rocker(
    label: String,
    up: ButtonId,
    down: ButtonId,
    modifier: Modifier = Modifier,
    width: Dp = 76.dp
) {
    val remote = LocalRemote.current
    val s = remote.scale
    val corner = (width * s) / 2
    Column(
        modifier = modifier
            .width(width * s)
            .softShadow(8.dp, RoundedCornerShape(corner))
            .clip(RoundedCornerShape(corner))
            .background(Brush.verticalGradient(listOf(NexusColors.KeyTop, NexusColors.KeyBottom)))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)),
                RoundedCornerShape(corner)
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RemoteKey(
            button = up,
            icon = Icons.Filled.Add,
            width = width,
            height = 66.dp,
            shape = RoundedCornerShape(topStart = corner, topEnd = corner),
            repeatable = true,
            style = KeyStyle.FLAT
        )
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 2.dp)
        )
        RemoteKey(
            button = down,
            icon = Icons.Filled.Remove,
            width = width,
            height = 66.dp,
            shape = RoundedCornerShape(bottomStart = corner, bottomEnd = corner),
            repeatable = true,
            style = KeyStyle.FLAT
        )
    }
}

/**
 * Cheap drop shadow: one translucent copy of the shape drawn behind the key. Android's built-in elevation
 * shadows are noticeably more expensive, and a remote has dozens of keys on screen at once.
 */
fun Modifier.softShadow(elevation: Dp, shape: Shape): Modifier =
    if (elevation.value <= 0f) this else drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(left = 0f, top = elevation.toPx() * 0.75f) {
            drawOutline(outline, Color.Black.copy(alpha = 0.55f))
        }
    }

/** A key for a button that has no logical id on the layout (Netflix, Sleep, Aspect...), labelled with its own name. */
@Composable
fun ExtraKey(label: String, modifier: Modifier = Modifier, width: Dp = 96.dp, height: Dp = 48.dp) {
    val remote = LocalRemote.current
    val s = remote.scale
    PhysicalKey(
        description = label,
        modifier = modifier.size(width * s, height * s),
        accent = remote.accent,
        onPress = { remote.pressExtra(label, false) }
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}
