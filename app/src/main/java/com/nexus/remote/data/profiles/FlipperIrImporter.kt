package com.nexus.remote.data.profiles

import com.nexus.remote.domain.ButtonId
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrProtocol

/**
 * Imports Flipper-IRDB style `.ir` files, so any community profile can be added offline.
 * Only protocols this app can really encode are imported; the rest are reported.
 */
object FlipperIrImporter {

    class Result(
        val commands: LinkedHashMap<ButtonId, IrCommandSpec>,
        val extras: LinkedHashMap<String, IrCommandSpec>,
        val skippedUnsupportedProtocol: List<String>
    ) {
        val importedCount: Int get() = commands.size + extras.size
    }

    fun parse(text: String): Result {
        val blocks = ArrayList<Map<String, String>>()
        var current = HashMap<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) {
                if (current.isNotEmpty()) {
                    blocks.add(current)
                    current = HashMap()
                }
                continue
            }
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            current[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        if (current.isNotEmpty()) blocks.add(current)

        val commands = LinkedHashMap<ButtonId, IrCommandSpec>()
        val extras = LinkedHashMap<String, IrCommandSpec>()
        val unsupported = ArrayList<String>()

        for (block in blocks) {
            val name = block["name"] ?: continue
            val spec = toSpec(block)
            if (spec == null) {
                unsupported.add(block["protocol"] ?: block["type"] ?: name)
                continue
            }
            val button = mapButtonName(name)
            if (button != null) {
                if (!commands.containsKey(button)) commands[button] = spec
            } else {
                val label = name.replace('_', ' ').trim().replaceFirstChar { it.uppercase() }
                if (!extras.containsKey(label)) extras[label] = spec
            }
        }
        return Result(commands, extras, unsupported.distinct())
    }

    internal fun toSpec(block: Map<String, String>): IrCommandSpec? {
        when (block["type"]?.lowercase()) {
            "raw" -> {
                val freq = block["frequency"]?.toIntOrNull() ?: 38_000
                val data = block["data"]?.split(Regex("\\s+"))?.mapNotNull { it.toIntOrNull() } ?: return null
                if (data.size < 2 || data.any { it <= 0 }) return null
                return IrCommandSpec(IrProtocol.RAW, carrierHz = if (freq in 20_000..60_000) freq else 38_000, raw = data.toIntArray())
            }
            "parsed" -> {
                val protocolName = block["protocol"]?.trim() ?: return null
                val protocol = IrProtocol.parse(protocolName) ?: return null
                if (protocol == IrProtocol.RAW) return null
                val address = littleEndian(block["address"])
                val command = littleEndian(block["command"])
                val bits = IrProtocol.sircBits(protocolName) ?: 12
                val (aMask, cMask) = when (protocol) {
                    IrProtocol.NEC -> 0xFF to 0xFF
                    IrProtocol.NECEXT -> 0xFFFF to 0xFFFF
                    IrProtocol.NEC42 -> 0x1FFF to 0xFF
                    IrProtocol.NEC42EXT -> 0x3FFFFFF to 0xFFFF
                    IrProtocol.SAMSUNG32 -> 0xFF to 0xFF
                    IrProtocol.SIRC -> (if (bits == 12) 0x1F else if (bits == 15) 0xFF else 0x1FFF) to 0x7F
                    IrProtocol.RC5 -> 0x1F to 0x3F
                    IrProtocol.RC5X -> 0x1F to 0x7F
                    IrProtocol.RC6 -> 0xFF to 0xFF
                    IrProtocol.KASEIKYO -> 0x3FFFFFF to 0x3FF
                    IrProtocol.RCA -> 0xF to 0xFF
                    IrProtocol.PIONEER -> 0xFF to 0xFF
                    IrProtocol.RAW -> return null
                }
                return IrCommandSpec(protocol, address and aMask, command and cMask, bits)
            }
        }
        return null
    }

    /** Flipper stores values as space-separated bytes, least significant byte first: "04 00 00 00" = 4. */
    private fun littleEndian(text: String?): Int {
        if (text.isNullOrBlank()) return 0
        var value = 0L
        text.trim().split(Regex("\\s+")).forEachIndexed { i, hex ->
            if (i < 4) value = value or ((hex.toLongOrNull(16) ?: 0L) shl (8 * i))
        }
        return (value and 0xFFFFFFFFL).toInt()
    }

    /** Maps the many names used in community files onto this app's logical buttons. */
    fun mapButtonName(raw: String): ButtonId? {
        val n = raw.lowercase().replace(Regex("[^a-z0-9+\\-/]"), "")
        var digit: Char? = null
        if (n.length == 1 && n[0].isDigit()) digit = n[0]
        for (prefix in listOf("num", "digit", "button", "key")) {
            if (n.length == prefix.length + 1 && n.startsWith(prefix) && n.last().isDigit()) digit = n.last()
        }
        if (digit != null) return ButtonId.digit(digit - '0')
        return when (n) {
            "power", "pwr", "poweronoff", "onoff", "standby", "powertoggle", "powerbutton" -> ButtonId.POWER
            "poweron", "on" -> ButtonId.POWER_ON
            "poweroff", "off" -> ButtonId.POWER_OFF
            "mute", "mut", "volmute", "muting" -> ButtonId.MUTE
            "volup", "volumeup", "vol+", "volplus", "volumeplus", "vup", "volumeinc" -> ButtonId.VOL_UP
            "voldn", "voldown", "volumedown", "vol-", "volminus", "volumeminus", "vdown", "volumedec", "voldwn" -> ButtonId.VOL_DOWN
            "chnext", "chup", "channelup", "ch+", "chplus", "chnxt", "channelnext", "chanup", "pageup" -> ButtonId.CH_UP
            "chprev", "chdown", "chdn", "channeldown", "ch-", "chminus", "chprv", "channelprev", "chandown", "pagedown" -> ButtonId.CH_DOWN
            "ok", "enter", "select", "center" -> ButtonId.OK
            "up", "navup" -> ButtonId.UP
            "down", "navdown" -> ButtonId.DOWN
            "left", "navleft" -> ButtonId.LEFT
            "right", "navright" -> ButtonId.RIGHT
            "back", "return", "ret" -> ButtonId.BACK
            "home" -> ButtonId.HOME
            "menu" -> ButtonId.MENU
            "exit", "close" -> ButtonId.EXIT
            "info", "display", "disp" -> ButtonId.INFO
            "guide", "epg" -> ButtonId.GUIDE
            "settings", "setup", "tools", "option", "options" -> ButtonId.SETTINGS
            "source", "input", "inputsel", "tvav", "av", "inputselect", "sourceselect" -> ButtonId.SOURCE
            "play", "playpause", "play/pause" -> ButtonId.PLAY
            "pause" -> ButtonId.PAUSE
            "stop" -> ButtonId.STOP
            "rew", "rewind", "rw", "fastrewind", "rwd" -> ButtonId.REWIND
            "ff", "fastforward", "fwd", "ffwd", "forward" -> ButtonId.FORWARD
            "next", "skipnext", "nexttrack" -> ButtonId.NEXT
            "prev", "previous", "skipprev", "skipprevious", "prevtrack" -> ButtonId.PREV
            "rec", "record" -> ButtonId.RECORD
            "eject", "openclose", "open/close" -> ButtonId.EJECT
            "red" -> ButtonId.RED
            "green" -> ButtonId.GREEN
            "yellow" -> ButtonId.YELLOW
            "blue" -> ButtonId.BLUE
            "fav", "favorite", "favourite" -> ButtonId.FAV
            "text", "ttx", "teletext", "txt" -> ButtonId.TEXT
            "subtitle", "sub", "subtitles" -> ButtonId.SUBTITLE
            "audio", "audiotrack", "lang", "language" -> ButtonId.AUDIO_TRACK
            "title", "topmenu" -> ButtonId.TITLE
            "zoomin", "zoom+", "zoom" -> ButtonId.ZOOM_IN
            "zoomout", "zoom-" -> ButtonId.ZOOM_OUT
            "freeze" -> ButtonId.FREEZE
            "bassup", "bass+" -> ButtonId.BASS_UP
            "bassdown", "bassdn", "bass-" -> ButtonId.BASS_DOWN
            "trebleup", "treble+" -> ButtonId.TREBLE_UP
            "trebledown", "trebledn", "treble-" -> ButtonId.TREBLE_DOWN
            "surround" -> ButtonId.SURROUND
            "eq", "equalizer" -> ButtonId.EQ
            "aux" -> ButtonId.INPUT_AUX
            "bluetooth", "bt" -> ButtonId.INPUT_BT
            "optical", "opt" -> ButtonId.INPUT_OPTICAL
            "speed", "fanspeed" -> ButtonId.FAN_SPEED
            "speedup", "speed+" -> ButtonId.FAN_SPEED_UP
            "speeddown", "speed-" -> ButtonId.FAN_SPEED_DOWN
            "swing", "osc", "oscillate", "oscillation" -> ButtonId.FAN_OSC
            "timer" -> ButtonId.FAN_TIMER
            "mode" -> ButtonId.FAN_MODE
            "light", "lamp" -> ButtonId.LIGHT
            "temp+", "tempup" -> ButtonId.TEMP_UP
            "temp-", "tempdown" -> ButtonId.TEMP_DOWN
            else -> null
        }
    }
}
