package com.nexus.remote.data.profiles

import com.nexus.remote.domain.ButtonId
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrProtocol

/**
 * Imports Flipper-IRDB style `.ir` files, which makes thousands of community-maintained device
 * profiles usable offline. Only protocols this app can really encode are imported; the rest are reported.
 */
object FlipperIrImporter {

    class Result(
        val commands: LinkedHashMap<ButtonId, IrCommandSpec>,
        val skippedUnknownButton: List<String>,
        val skippedUnsupportedProtocol: List<String>
    ) {
        val importedCount: Int get() = commands.size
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
        val unknownButtons = ArrayList<String>()
        val unsupported = ArrayList<String>()

        for (block in blocks) {
            val name = block["name"] ?: continue
            val button = mapButtonName(name)
            if (button == null) {
                unknownButtons.add(name)
                continue
            }
            val spec = toSpec(block)
            if (spec == null) {
                unsupported.add(block["protocol"] ?: block["type"] ?: name)
                continue
            }
            if (!commands.containsKey(button)) commands[button] = spec
        }
        return Result(commands, unknownButtons, unsupported.distinct())
    }

    private fun toSpec(block: Map<String, String>): IrCommandSpec? {
        when (block["type"]?.lowercase()) {
            "raw" -> {
                val freq = block["frequency"]?.toIntOrNull() ?: 38_000
                val data = block["data"]?.split(Regex("\\s+"))?.mapNotNull { it.toIntOrNull() } ?: return null
                if (data.size < 2 || data.any { it <= 0 }) return null
                return IrCommandSpec(IrProtocol.RAW, carrierHz = freq, raw = data.toIntArray())
            }
            "parsed" -> {
                val protocolName = block["protocol"]?.trim() ?: return null
                val address = littleEndian(block["address"])
                val command = littleEndian(block["command"])
                return when (protocolName.uppercase()) {
                    "NEC" -> IrCommandSpec(IrProtocol.NEC, address and 0xFF, command and 0xFF)
                    "NECEXT" -> IrCommandSpec(IrProtocol.NECEXT, address and 0xFFFF, command and 0xFFFF)
                    "SAMSUNG32" -> IrCommandSpec(IrProtocol.SAMSUNG32, address and 0xFF, command and 0xFF)
                    "RC5" -> IrCommandSpec(IrProtocol.RC5, address and 0x1F, command and 0x7F)
                    "RC6" -> IrCommandSpec(IrProtocol.RC6, address and 0xFF, command and 0xFF)
                    "SIRC" -> IrCommandSpec(IrProtocol.SIRC, address, command and 0x7F, bits = 12)
                    "SIRC15" -> IrCommandSpec(IrProtocol.SIRC, address, command and 0x7F, bits = 15)
                    "SIRC20" -> IrCommandSpec(IrProtocol.SIRC, address, command and 0x7F, bits = 20)
                    else -> null
                }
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
        var n = raw.lowercase().replace(Regex("[^a-z0-9+-]"), "")
        for (prefix in listOf("num", "digit", "button", "key")) {
            if (n.startsWith(prefix) && n.length == prefix.length + 1 && n.last().isDigit()) {
                n = n.last().toString()
            }
        }
        if (n.length == 1 && n[0].isDigit()) return ButtonId.digit(n[0] - '0')
        return when (n) {
            "power", "pwr", "poweronoff", "onoff", "poweron", "poweroff", "standby", "powertoggle", "powerbutton" -> ButtonId.POWER
            "mute", "mut", "volmute" -> ButtonId.MUTE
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
            "play", "playpause" -> ButtonId.PLAY
            "pause" -> ButtonId.PAUSE
            "stop" -> ButtonId.STOP
            "rew", "rewind", "rw", "fastrewind", "rwd" -> ButtonId.REWIND
            "ff", "fastforward", "fwd", "ffwd", "forward" -> ButtonId.FORWARD
            "next", "skipnext", "nexttrack" -> ButtonId.NEXT
            "prev", "previous", "skipprev", "skipprevious", "prevtrack" -> ButtonId.PREV
            "rec", "record" -> ButtonId.RECORD
            "eject", "openclose" -> ButtonId.EJECT
            "red" -> ButtonId.RED
            "green" -> ButtonId.GREEN
            "yellow" -> ButtonId.YELLOW
            "blue" -> ButtonId.BLUE
            "fav", "favorite", "favourite" -> ButtonId.FAV
            "text", "ttx", "teletext" -> ButtonId.TEXT
            "subtitle", "sub", "subtitles" -> ButtonId.SUBTITLE
            "audio", "audiotrack", "lang", "language" -> ButtonId.AUDIO_TRACK
            "title", "topmenu" -> ButtonId.TITLE
            "zoomin", "zoom+", "zoom" -> ButtonId.ZOOM_IN
            "zoomout", "zoom-" -> ButtonId.ZOOM_OUT
            "freeze" -> ButtonId.FREEZE
            "bassup", "bass+" -> ButtonId.BASS_UP
            "bassdown", "bass-" -> ButtonId.BASS_DOWN
            "trebleup", "treble+" -> ButtonId.TREBLE_UP
            "trebledown", "treble-" -> ButtonId.TREBLE_DOWN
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
            else -> null
        }
    }
}
