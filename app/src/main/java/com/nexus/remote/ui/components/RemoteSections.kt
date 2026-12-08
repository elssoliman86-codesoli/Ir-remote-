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
    textSize: Int = 14,
    /** false: the whole row disappears when the profile has none of its buttons (for rarely used rows). */
    alwaysShow: Boolean = true
) {
    val remote = LocalRemote.current
    if (!alwaysShow && specs.none { remote.has(it.button) }) return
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
    DPad()
    Spacer(Modifier.height(14.dp))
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
    val showRight = rightUp != null && rightDown != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Rocker(leftLabel, leftUp, leftDown)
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
        ColorKeysRow()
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
            ),
            alwaysShow = false
        )
        PlaybackRow()
        KeyRowOf(listOf(KeySpec(ButtonId.RECORD, Icons.Filled.FiberManualRecord)), alwaysShow = false)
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
 * Layout for profiles without a fixed category design (category "Other", button-style air conditioners, or a
 * hand-built custom remote): shows exactly the buttons the profile defines, in the order the profile lists them.
 */
@Composable
fun GenericLayout(profile: IrProfile) {
    val remote = LocalRemote.current
    if (remote.has(ButtonId.POWER)) {
        RemotePowerKey()
        Spacer(Modifier.height(10.dp))
    }
    val ids = profile.commands.keys.filter { it != ButtonId.POWER }.map { it to it.label }
    val extras = profile.extras.keys.map { null to it }
    val all: List<Pair<ButtonId?, String>> = ids + extras
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        all.chunked(3).forEach { chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                chunk.forEach { (id, label) ->
                    if (id != null) RemoteKey(id, label = label, width = 96.dp, height = 52.dp, textSize = 13)
                    else ExtraKey(label, height = 52.dp)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** Every button of the profile that the category layout has no dedicated key for, so nothing is ever hidden. */
@Composable
fun MoreButtons(profile: IrProfile, used: Set<ButtonId>, skipExtra: (String) -> Boolean = { false }) {
    val ids = profile.commands.keys.filter { it !in used }.map { it to it.label }
    val extras = profile.extras.keys.filter { !skipExtra(it) }.map { null to it }
    val all: List<Pair<ButtonId?, String>> = ids + extras
    if (all.isEmpty()) return
    SectionLabel("More buttons")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        all.chunked(3).forEach { chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                chunk.forEach { (id, label) ->
                    if (id != null) RemoteKey(id, label = label, width = 96.dp, height = 48.dp, textSize = 12)
                    else ExtraKey(label)
                }
            }
        }
    }
}

private val NAV_KEYS = setOf(ButtonId.UP, ButtonId.DOWN, ButtonId.LEFT, ButtonId.RIGHT, ButtonId.OK)
private val NUM_KEYS = (0..9).map { ButtonId.digit(it) }.toSet()
private val PLAY_KEYS = setOf(ButtonId.REWIND, ButtonId.PLAY, ButtonId.PAUSE, ButtonId.STOP, ButtonId.FORWARD)
private val COLOR_KEYS = setOf(ButtonId.RED, ButtonId.GREEN, ButtonId.YELLOW, ButtonId.BLUE)
private val VOL_CH = setOf(ButtonId.VOL_UP, ButtonId.VOL_DOWN, ButtonId.CH_UP, ButtonId.CH_DOWN)

/** Buttons that have a dedicated place on the category layout. */
fun layoutUsed(category: DeviceCategory): Set<ButtonId> = when (category) {
    DeviceCategory.TV -> NAV_KEYS + NUM_KEYS + PLAY_KEYS + COLOR_KEYS + VOL_CH + setOf(
        ButtonId.POWER, ButtonId.SOURCE, ButtonId.SETTINGS, ButtonId.MUTE, ButtonId.BACK, ButtonId.HOME,
        ButtonId.MENU, ButtonId.EXIT, ButtonId.INFO, ButtonId.GUIDE
    )
    DeviceCategory.SATELLITE -> NAV_KEYS + NUM_KEYS + PLAY_KEYS + COLOR_KEYS + VOL_CH + setOf(
        ButtonId.POWER, ButtonId.MUTE, ButtonId.FAV, ButtonId.GUIDE, ButtonId.MENU, ButtonId.EXIT, ButtonId.INFO,
        ButtonId.BACK, ButtonId.TEXT, ButtonId.SUBTITLE, ButtonId.AUDIO_TRACK, ButtonId.SOURCE, ButtonId.RECORD
    )
    DeviceCategory.TV_BOX -> NAV_KEYS + NUM_KEYS + PLAY_KEYS + VOL_CH + setOf(
        ButtonId.HOME, ButtonId.SETTINGS, ButtonId.MUTE, ButtonId.POWER, ButtonId.BACK, ButtonId.MENU, ButtonId.SOURCE
    )
    DeviceCategory.PROJECTOR -> NAV_KEYS + setOf(
        ButtonId.POWER, ButtonId.SOURCE, ButtonId.MENU, ButtonId.MUTE, ButtonId.BACK, ButtonId.EXIT, ButtonId.INFO,
        ButtonId.VOL_UP, ButtonId.VOL_DOWN, ButtonId.ZOOM_IN, ButtonId.ZOOM_OUT, ButtonId.KEYSTONE_UP,
        ButtonId.KEYSTONE_DOWN, ButtonId.FREEZE, ButtonId.SETTINGS
    )
    DeviceCategory.DVD -> NAV_KEYS + NUM_KEYS + PLAY_KEYS + setOf(
        ButtonId.EJECT, ButtonId.TITLE, ButtonId.MENU, ButtonId.POWER, ButtonId.BACK, ButtonId.INFO, ButtonId.SETTINGS,
        ButtonId.PREV, ButtonId.NEXT, ButtonId.SUBTITLE, ButtonId.AUDIO_TRACK, ButtonId.VOL_UP, ButtonId.VOL_DOWN
    )
    DeviceCategory.SOUNDBAR -> layoutUsed(DeviceCategory.AUDIO)
    DeviceCategory.CONSOLE -> layoutUsed(DeviceCategory.TV_BOX)
    DeviceCategory.DISPLAY -> layoutUsed(DeviceCategory.TV)
    DeviceCategory.AIR -> layoutUsed(DeviceCategory.FAN)
    DeviceCategory.AUDIO -> NAV_KEYS + NUM_KEYS + setOf(
        ButtonId.POWER, ButtonId.SOURCE, ButtonId.MUTE, ButtonId.EQ, ButtonId.VOL_UP, ButtonId.VOL_DOWN,
        ButtonId.BASS_UP, ButtonId.BASS_DOWN, ButtonId.SURROUND, ButtonId.TREBLE_UP, ButtonId.TREBLE_DOWN,
        ButtonId.INPUT_AUX, ButtonId.INPUT_BT, ButtonId.INPUT_OPTICAL, ButtonId.PREV, ButtonId.PLAY, ButtonId.PAUSE,
        ButtonId.STOP, ButtonId.NEXT, ButtonId.BACK, ButtonId.MENU
    )
    DeviceCategory.FAN -> setOf(
        ButtonId.POWER, ButtonId.FAN_MODE, ButtonId.LIGHT, ButtonId.FAN_TIMER, ButtonId.FAN_SPEED_UP,
        ButtonId.FAN_SPEED_DOWN, ButtonId.FAN_SPEED, ButtonId.FAN_OSC
    )
    else -> emptySet()
}

/** Categories with a hand-designed layout; the rest (lights, cameras, computers, cleaners, other) list their own buttons. */
private val DEDICATED_LAYOUTS = setOf(
    DeviceCategory.TV, DeviceCategory.SATELLITE, DeviceCategory.TV_BOX, DeviceCategory.PROJECTOR, DeviceCategory.DVD,
    DeviceCategory.AUDIO, DeviceCategory.SOUNDBAR, DeviceCategory.FAN, DeviceCategory.AIR, DeviceCategory.CONSOLE,
    DeviceCategory.DISPLAY
)

/** Picks the dedicated layout for a profile's device category. */
@Composable
fun RemoteLayoutFor(profile: IrProfile, layout: String) {
    val compact = layout == "COMPACT"
    val dedicated = profile.source != ProfileSource.CUSTOM && !profile.isAc &&
        profile.category in DEDICATED_LAYOUTS
    if (!dedicated) {
        GenericLayout(profile)
        return
    }
    when (profile.category) {
        DeviceCategory.TV -> TvLayout(compact)
        DeviceCategory.SATELLITE -> SatelliteLayout(compact)
        DeviceCategory.TV_BOX -> TvBoxLayout(compact)
        DeviceCategory.PROJECTOR -> ProjectorLayout(compact)
        DeviceCategory.DVD -> DvdLayout(compact)
        DeviceCategory.AUDIO, DeviceCategory.SOUNDBAR -> AudioLayout(compact)
        DeviceCategory.FAN, DeviceCategory.AIR -> FanLayout()
        DeviceCategory.CONSOLE -> TvBoxLayout(compact)
        DeviceCategory.DISPLAY -> TvLayout(compact)
        else -> GenericLayout(profile)
    }
    MoreButtons(profile, layoutUsed(profile.category))
}
