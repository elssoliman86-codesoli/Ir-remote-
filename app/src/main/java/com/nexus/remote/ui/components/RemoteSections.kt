package com.nexus.remote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.domain.ProfileSource

data class KeySpec(val button: ButtonId, val icon: ImageVector? = null, val label: String? = null)

private val RED = Color(0xFFD64545)
private val GREEN = Color(0xFF2EA66B)
private val YELLOW = Color(0xFFD6A92F)
private val BLUE = Color(0xFF3A74D6)

/** A row of evenly spaced keys. Hidden entirely when the active profile has none of them. */
@Composable
fun KeyRowOf(
    specs: List<KeySpec>,
    width: Dp = 64.dp,
    height: Dp = 48.dp,
    repeatable: Boolean = false,
    textSize: Int = 14
) {
    val remote = LocalRemote.current
    if (specs.none { remote.has(it.button) }) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        specs.forEach { spec ->
            RemoteKey(
                button = spec.button,
                icon = spec.icon,
                label = spec.label,
                width = width,
                height = height,
                repeatable = repeatable,
                textSize = textSize
            )
        }
    }
}

/** Number pad 1-9, 0 and two optional corner keys. */
@Composable
fun NumberPad(bottomLeft: KeySpec? = null, bottomRight: KeySpec? = null) {
    val remote = LocalRemote.current
    if (ButtonId.values().filter { it.name.startsWith("NUM_") }.none { remote.has(it) }) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (col in 1..3) {
                    val d = row * 3 + col
                    RemoteKey(ButtonId.digit(d), label = d.toString(), width = 86.dp, height = 54.dp, textSize = 22)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (bottomLeft != null) {
                RemoteKey(bottomLeft.button, icon = bottomLeft.icon, label = bottomLeft.label, width = 86.dp, height = 54.dp, textSize = 14)
            } else Spacer(Modifier.width(86.dp * remote.scale))
            RemoteKey(ButtonId.NUM_0, label = "0", width = 86.dp, height = 54.dp, textSize = 22)
            if (bottomRight != null) {
                RemoteKey(bottomRight.button, icon = bottomRight.icon, label = bottomRight.label, width = 86.dp, height = 54.dp, textSize = 14)
            } else Spacer(Modifier.width(86.dp * remote.scale))
        }
    }
}

@Composable
fun NavCluster(extraRow: List<KeySpec> = DEFAULT_NAV_KEYS) {
    val remote = LocalRemote.current
    if (remote.hasAny(ButtonId.UP, ButtonId.DOWN, ButtonId.LEFT, ButtonId.RIGHT, ButtonId.OK)) {
        DPad()
        Spacer(Modifier.height(14.dp))
    }
    KeyRowOf(extraRow)
}

val DEFAULT_NAV_KEYS = listOf(
    KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack),
    KeySpec(ButtonId.HOME, Icons.Filled.Home),
    KeySpec(ButtonId.MENU, Icons.Filled.Menu),
    KeySpec(ButtonId.EXIT, Icons.AutoMirrored.Filled.ExitToApp)
)

@Composable
fun PlaybackRow() {
    KeyRowOf(
        listOf(
            KeySpec(ButtonId.REWIND, Icons.Filled.FastRewind),
            KeySpec(ButtonId.PLAY, Icons.Filled.PlayArrow),
            KeySpec(ButtonId.PAUSE, Icons.Filled.Pause),
            KeySpec(ButtonId.STOP, Icons.Filled.Stop),
            KeySpec(ButtonId.FORWARD, Icons.Filled.FastForward)
        ),
        width = 56.dp
    )
}

@Composable
fun ColorKeysRow() {
    val remote = LocalRemote.current
    if (!remote.hasAny(ButtonId.RED, ButtonId.GREEN, ButtonId.YELLOW, ButtonId.BLUE)) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RemoteKey(ButtonId.RED, label = "", width = 62.dp, height = 26.dp, baseColor = RED)
        RemoteKey(ButtonId.GREEN, label = "", width = 62.dp, height = 26.dp, baseColor = GREEN)
        RemoteKey(ButtonId.YELLOW, label = "", width = 62.dp, height = 26.dp, baseColor = YELLOW)
        RemoteKey(ButtonId.BLUE, label = "", width = 62.dp, height = 26.dp, baseColor = BLUE)
    }
}

/** Volume and channel rockers with an optional centre column, like a real TV remote. */
@Composable
fun RockerPair(
    leftLabel: String, leftUp: ButtonId, leftDown: ButtonId,
    rightLabel: String? = null, rightUp: ButtonId? = null, rightDown: ButtonId? = null,
    centre: @Composable () -> Unit = {}
) {
    val remote = LocalRemote.current
    val showLeft = remote.hasAny(leftUp, leftDown)
    val showRight = rightUp != null && rightDown != null && remote.hasAny(rightUp, rightDown)
    if (!showLeft && !showRight) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showLeft) Rocker(leftLabel, leftUp, leftDown)
        centre()
        if (showRight) Rocker(rightLabel.orEmpty(), rightUp!!, rightDown!!)
    }
}

/** Collapsible area so COMPACT layouts keep numbers and extras one tap away. */
@Composable
fun Collapsible(compact: Boolean, title: String, content: @Composable () -> Unit) {
    var open by remember(compact) { mutableStateOf(!compact) }
    if (compact) {
        Spacer(Modifier.height(10.dp))
        PhysicalKey(
            description = title,
            modifier = Modifier.width(150.dp).height(38.dp),
            shape = CircleShape,
            onPress = { open = !open }
        ) {
            Text(if (open) "HIDE $title" else "SHOW $title", color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
        }
    }
    AnimatedVisibility(visible = open) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

private val INPUT_KEY = KeySpec(ButtonId.SOURCE, Icons.AutoMirrored.Filled.Input)
private val MUTE_KEY = KeySpec(ButtonId.MUTE, Icons.AutoMirrored.Filled.VolumeOff)
private val SETTINGS_KEY = KeySpec(ButtonId.SETTINGS, Icons.Filled.Settings)
private val INFO_KEY = KeySpec(ButtonId.INFO, Icons.Filled.Info)

@Composable
private fun TopBar(vararg others: KeySpec) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemotePowerKey()
        others.forEach { RemoteKey(it.button, icon = it.icon, label = it.label, width = 58.dp, height = 46.dp, textSize = 12) }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Category layouts
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun TvLayout(compact: Boolean) {
    TopBar(INPUT_KEY, SETTINGS_KEY, MUTE_KEY)
    Spacer(Modifier.height(12.dp))
    NavCluster()
    Spacer(Modifier.height(16.dp))
    RockerPair("VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN, "CH", ButtonId.CH_UP, ButtonId.CH_DOWN)
    Collapsible(compact, "KEYPAD") {
        NumberPad(
            bottomLeft = KeySpec(ButtonId.GUIDE, label = "GUIDE"),
            bottomRight = INFO_KEY
        )
        PlaybackRow()
    }
}

@Composable
fun SatelliteLayout(compact: Boolean) {
    TopBar(KeySpec(ButtonId.MUTE, MUTE_KEY.icon), KeySpec(ButtonId.FAV, label = "FAV"), KeySpec(ButtonId.GUIDE, label = "EPG"))
    Spacer(Modifier.height(12.dp))
    NavCluster(
        listOf(
            KeySpec(ButtonId.MENU, Icons.Filled.Menu),
            KeySpec(ButtonId.EXIT, Icons.AutoMirrored.Filled.ExitToApp),
            KeySpec(ButtonId.INFO, Icons.Filled.Info),
            KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack)
        )
    )
    Spacer(Modifier.height(16.dp))
    RockerPair("VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN, "CH", ButtonId.CH_UP, ButtonId.CH_DOWN)
    Collapsible(compact, "KEYPAD") {
        NumberPad()
        ColorKeysRow()
        KeyRowOf(
            listOf(
                KeySpec(ButtonId.TEXT, label = "TXT"),
                KeySpec(ButtonId.SUBTITLE, Icons.Filled.Subtitles),
                KeySpec(ButtonId.AUDIO_TRACK, label = "AUD"),
                KeySpec(ButtonId.SOURCE, INPUT_KEY.icon)
            )
        )
        PlaybackRow()
        KeyRowOf(listOf(KeySpec(ButtonId.RECORD, Icons.Filled.FiberManualRecord)))
    }
}

@Composable
fun TvBoxLayout(compact: Boolean) {
    TopBar(KeySpec(ButtonId.HOME, Icons.Filled.Home), SETTINGS_KEY, MUTE_KEY)
    Spacer(Modifier.height(12.dp))
    NavCluster(
        listOf(
            KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack),
            KeySpec(ButtonId.MENU, Icons.Filled.Menu),
            KeySpec(ButtonId.SOURCE, INPUT_KEY.icon)
        )
    )
    Spacer(Modifier.height(16.dp))
    RockerPair("VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN, "CH", ButtonId.CH_UP, ButtonId.CH_DOWN)
    Collapsible(compact, "MEDIA") {
        PlaybackRow()
        NumberPad()
    }
}

@Composable
fun ProjectorLayout(compact: Boolean) {
    TopBar(INPUT_KEY, KeySpec(ButtonId.MENU, Icons.Filled.Menu), MUTE_KEY)
    Spacer(Modifier.height(12.dp))
    NavCluster(
        listOf(
            KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack),
            KeySpec(ButtonId.EXIT, Icons.AutoMirrored.Filled.ExitToApp),
            KeySpec(ButtonId.INFO, Icons.Filled.Info)
        )
    )
    Spacer(Modifier.height(16.dp))
    RockerPair("VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN, "ZOOM", ButtonId.ZOOM_IN, ButtonId.ZOOM_OUT)
    Collapsible(compact, "PICTURE") {
        RockerPair("KEYSTONE", ButtonId.KEYSTONE_UP, ButtonId.KEYSTONE_DOWN)
        KeyRowOf(listOf(KeySpec(ButtonId.FREEZE, label = "FREEZE"), KeySpec(ButtonId.SETTINGS, SETTINGS_KEY.icon)), width = 96.dp)
    }
}

@Composable
fun DvdLayout(compact: Boolean) {
    TopBar(KeySpec(ButtonId.EJECT, Icons.Filled.Eject), KeySpec(ButtonId.TITLE, label = "TITLE"), KeySpec(ButtonId.MENU, Icons.Filled.Menu))
    Spacer(Modifier.height(12.dp))
    NavCluster(
        listOf(
            KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack),
            KeySpec(ButtonId.INFO, Icons.Filled.Info),
            KeySpec(ButtonId.SETTINGS, SETTINGS_KEY.icon)
        )
    )
    Spacer(Modifier.height(14.dp))
    KeyRowOf(
        listOf(
            KeySpec(ButtonId.PREV, Icons.Filled.SkipPrevious),
            KeySpec(ButtonId.REWIND, Icons.Filled.FastRewind),
            KeySpec(ButtonId.PLAY, Icons.Filled.PlayArrow),
            KeySpec(ButtonId.FORWARD, Icons.Filled.FastForward),
            KeySpec(ButtonId.NEXT, Icons.Filled.SkipNext)
        ),
        width = 56.dp
    )
    KeyRowOf(
        listOf(
            KeySpec(ButtonId.PAUSE, Icons.Filled.Pause),
            KeySpec(ButtonId.STOP, Icons.Filled.Stop),
            KeySpec(ButtonId.SUBTITLE, Icons.Filled.Subtitles),
            KeySpec(ButtonId.AUDIO_TRACK, label = "AUD")
        ),
        width = 64.dp
    )
    RockerPair("VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN)
    Collapsible(compact, "KEYPAD") { NumberPad() }
}

@Composable
fun AudioLayout(compact: Boolean) {
    TopBar(INPUT_KEY, MUTE_KEY, KeySpec(ButtonId.EQ, Icons.Filled.GraphicEq))
    Spacer(Modifier.height(14.dp))
    RockerPair(
        "VOL", ButtonId.VOL_UP, ButtonId.VOL_DOWN,
        "BASS", ButtonId.BASS_UP, ButtonId.BASS_DOWN
    ) {
        RemoteKey(ButtonId.SURROUND, label = "SURR", width = 66.dp, height = 46.dp, textSize = 12)
    }
    Spacer(Modifier.height(12.dp))
    RockerPair("TREBLE", ButtonId.TREBLE_UP, ButtonId.TREBLE_DOWN)
    Spacer(Modifier.height(6.dp))
    KeyRowOf(
        listOf(
            KeySpec(ButtonId.INPUT_AUX, label = "AUX"),
            KeySpec(ButtonId.INPUT_BT, Icons.Filled.Bluetooth),
            KeySpec(ButtonId.INPUT_OPTICAL, label = "OPT")
        ),
        width = 80.dp
    )
    Spacer(Modifier.height(6.dp))
    KeyRowOf(
        listOf(
            KeySpec(ButtonId.PREV, Icons.Filled.SkipPrevious),
            KeySpec(ButtonId.PLAY, Icons.Filled.PlayArrow),
            KeySpec(ButtonId.PAUSE, Icons.Filled.Pause),
            KeySpec(ButtonId.STOP, Icons.Filled.Stop),
            KeySpec(ButtonId.NEXT, Icons.Filled.SkipNext)
        ),
        width = 56.dp
    )
    Collapsible(compact, "MENU") {
        NavCluster(listOf(KeySpec(ButtonId.BACK, Icons.AutoMirrored.Filled.ArrowBack), KeySpec(ButtonId.MENU, Icons.Filled.Menu)))
        NumberPad()
    }
}

@Composable
fun FanLayout() {
    TopBar(KeySpec(ButtonId.FAN_MODE, Icons.Filled.Autorenew), KeySpec(ButtonId.LIGHT, Icons.Filled.Lightbulb), KeySpec(ButtonId.FAN_TIMER, Icons.Filled.Timer))
    Spacer(Modifier.height(20.dp))
    RockerPair("SPEED", ButtonId.FAN_SPEED_UP, ButtonId.FAN_SPEED_DOWN) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RemoteKey(ButtonId.FAN_SPEED, label = "SPEED", width = 92.dp, height = 56.dp, textSize = 13)
            RemoteKey(ButtonId.FAN_OSC, label = "SWING", width = 92.dp, height = 56.dp, textSize = 13)
        }
    }
    Spacer(Modifier.height(10.dp))
}

/**
 * Layout for profiles without a fixed category design (category "Other", or a hand-built custom remote):
 * lists exactly the buttons the profile defines, in the order the user arranged them.
 */
@Composable
fun GenericLayout(profile: IrProfile) {
    val buttons = profile.commands.keys.toList()
    if (buttons.contains(ButtonId.POWER)) {
        RemotePowerKey()
        Spacer(Modifier.height(10.dp))
    }
    val rest = buttons.filter { it != ButtonId.POWER }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rest.chunked(3).forEach { chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                chunk.forEach { b -> RemoteKey(b, label = b.label, width = 92.dp, height = 56.dp, textSize = 13) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** Picks the dedicated layout for a profile's device category. */
@Composable
fun RemoteLayoutFor(profile: IrProfile, layout: String) {
    val compact = layout == "COMPACT"
    if (profile.source == ProfileSource.CUSTOM) {
        GenericLayout(profile)
        return
    }
    when (profile.category) {
        DeviceCategory.TV -> TvLayout(compact)
        DeviceCategory.SATELLITE -> SatelliteLayout(compact)
        DeviceCategory.TV_BOX -> TvBoxLayout(compact)
        DeviceCategory.PROJECTOR -> ProjectorLayout(compact)
        DeviceCategory.DVD -> DvdLayout(compact)
        DeviceCategory.AUDIO -> AudioLayout(compact)
        DeviceCategory.FAN -> FanLayout()
        DeviceCategory.OTHER, DeviceCategory.AC -> GenericLayout(profile)
    }
}
