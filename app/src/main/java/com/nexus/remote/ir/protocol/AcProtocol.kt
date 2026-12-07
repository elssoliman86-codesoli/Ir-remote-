package com.nexus.remote.ir.protocol

enum class AcMode(val label: String) { COOL("Cool"), HEAT("Heat"), DRY("Dry"), FAN("Fan"), AUTO("Auto") }

enum class AcFan(val label: String) { AUTO("Auto"), LOW("Low"), MEDIUM("Med"), HIGH("High") }

/** The complete state of an air conditioner. AC remotes transmit this whole state with every press. */
data class AcState(
    val power: Boolean = false,
    val mode: AcMode = AcMode.COOL,
    val tempC: Int = 24,
    val fan: AcFan = AcFan.AUTO,
    val swing: Boolean = false,
    val turbo: Boolean = false,
    val sleep: Boolean = false
) {
    fun serialize(): String = listOf(power, mode.name, tempC, fan.name, swing, turbo, sleep).joinToString(",")

    companion object {
        fun parse(text: String?): AcState {
            if (text.isNullOrBlank()) return AcState()
            return try {
                val p = text.split(",")
                AcState(
                    power = p[0].toBoolean(),
                    mode = AcMode.valueOf(p[1]),
                    tempC = p[2].toInt(),
                    fan = AcFan.valueOf(p[3]),
                    swing = p[4].toBoolean(),
                    turbo = p[5].toBoolean(),
                    sleep = p[6].toBoolean()
                )
            } catch (e: Exception) {
                AcState()
            }
        }
    }
}

/** What a given AC protocol can really do. The UI disables everything outside this set instead of faking it. */
data class AcCapabilities(
    val minTemp: Int,
    val maxTemp: Int,
    val modes: Set<AcMode>,
    val fans: Set<AcFan>,
    val swing: Boolean,
    val turbo: Boolean,
    val sleep: Boolean,
    /** When not null, only these temperatures exist for each mode (table-based remotes). */
    val temps: Map<AcMode, List<Int>>? = null
) {
    /** Next valid temperature when stepping by [dir] (+1 / -1) in [mode]. */
    fun step(mode: AcMode, current: Int, dir: Int): Int {
        val list = temps?.get(mode)
        if (list.isNullOrEmpty()) return (current + dir).coerceIn(minTemp, maxTemp)
        return if (dir > 0) list.firstOrNull { it > current } ?: list.last() else list.lastOrNull { it < current } ?: list.first()
    }

    /** Closest valid temperature to [temp] in [mode]. */
    fun clamp(mode: AcMode, temp: Int): Int {
        val list = temps?.get(mode)
        if (list.isNullOrEmpty()) return temp.coerceIn(minTemp, maxTemp)
        return list.minByOrNull { kotlin.math.abs(it - temp) } ?: temp
    }

    fun canStep(mode: AcMode, current: Int, dir: Int) = step(mode, current, dir) != current
}

interface AcProtocolEncoder {
    val id: String
    val displayName: String
    val capabilities: AcCapabilities

    /**
     * Builds the IR frames needed to move the AC from [previous] to [next].
     * Most protocols send the full state; some features (swing, turbo, sleep) are separate toggle commands.
     */
    fun encodeTransition(previous: AcState, next: AcState): List<IrSignal>

    /** Non-null when this remote has no code for [next] (the UI then refuses the change instead of faking it). */
    fun unsupportedReason(next: AcState): String? = null

    /** The state sent by the wizard's test: power on, cool, close to 24 C. */
    fun testState(): AcState = AcState(power = true, mode = AcMode.COOL, tempC = capabilities.clamp(AcMode.COOL, 24))
}

object AcProtocols {
    private val encoders: Map<String, AcProtocolEncoder> = listOf<AcProtocolEncoder>(CoolixEncoder).associateBy { it.id }

    /** Algorithmic (full-state) encoders, by protocol id. */
    fun get(id: String): AcProtocolEncoder? = encoders[id.trim().uppercase()]
}

/**
 * Coolix 24-bit AC protocol (used by Midea-family and many OEM split units).
 *
 * Frame: header 4692/4416 us, then 3 bytes (0xB2, fan byte, temperature+mode byte), each byte followed by its
 * bitwise inverse, MSB first, 552 us bit mark, 1656 / 552 us spaces. The whole message is sent twice.
 *
 * Byte layout (low byte): bits 7..4 = temperature code, bits 3..2 = mode. Fan byte: bits 7..5 = fan speed.
 * Power-off, swing, turbo and sleep are fixed 24-bit commands. Layout recalled from open protocol
 * documentation; confirm against the real unit in the pairing wizard.
 */
object CoolixEncoder : AcProtocolEncoder {
    override val id = "COOLIX"
    override val displayName = "Coolix (Midea family)"
    override val capabilities = AcCapabilities(
        minTemp = 17,
        maxTemp = 30,
        modes = AcMode.values().toSet(),
        fans = AcFan.values().toSet(),
        swing = true,
        turbo = true,
        sleep = true
    )

    private const val OFF = 0xB27BE0
    private const val SWING = 0xB26BE0
    private const val SLEEP = 0xB2E003
    private const val TURBO = 0xB5F5A2

    /** Gray-coded temperature nibbles for 17..30 C. */
    private val tempCodes = intArrayOf(
        0b0000, 0b0001, 0b0011, 0b0010, 0b0110, 0b0111, 0b0101,
        0b0100, 0b1100, 0b1101, 0b1001, 0b1000, 0b1010, 0b1011
    )
    private const val FAN_ONLY_TEMP_CODE = 0b1110

    private fun modeBits(mode: AcMode) = when (mode) {
        AcMode.COOL -> 0b00
        AcMode.DRY -> 0b01
        AcMode.AUTO -> 0b10
        AcMode.HEAT -> 0b11
        AcMode.FAN -> 0b01
    }

    private fun fanBits(mode: AcMode, fan: AcFan) = when {
        mode == AcMode.AUTO || mode == AcMode.DRY -> 0b000
        else -> when (fan) {
            AcFan.AUTO -> 0b101
            AcFan.LOW -> 0b100
            AcFan.MEDIUM -> 0b010
            AcFan.HIGH -> 0b001
        }
    }

    /** The 24-bit state word for the given state. Visible for unit tests. */
    fun stateWord(state: AcState): Int {
        val temp = state.tempC.coerceIn(capabilities.minTemp, capabilities.maxTemp)
        val tempCode = if (state.mode == AcMode.FAN) FAN_ONLY_TEMP_CODE else tempCodes[temp - capabilities.minTemp]
        val fanByte = (fanBits(state.mode, state.fan) shl 5) or 0x1F
        val tempModeByte = (tempCode shl 4) or (modeBits(state.mode) shl 2)
        return (0xB2 shl 16) or (fanByte shl 8) or tempModeByte
    }

    override fun encodeTransition(previous: AcState, next: AcState): List<IrSignal> {
        val frames = ArrayList<IrSignal>()
        if (!next.power) {
            if (previous.power) frames.add(message(OFF))
            return frames
        }
        val turningOn = !previous.power
        val stateChanged = turningOn ||
            previous.mode != next.mode || previous.tempC != next.tempC || previous.fan != next.fan
        if (stateChanged) frames.add(message(stateWord(next)))
        if (!turningOn) {
            if (previous.swing != next.swing) frames.add(message(SWING))
            if (previous.turbo != next.turbo) frames.add(message(TURBO))
            if (previous.sleep != next.sleep) frames.add(message(SLEEP))
        }
        return frames
    }

    /** Full Coolix message: the 24-bit word (with inverted bytes) sent twice. */
    fun message(word: Int): IrSignal {
        val p = PatternBuilder()
        repeat(2) {
            p.mark(4692).space(4416)
            for (shift in intArrayOf(16, 8, 0)) {
                val b = (word shr shift) and 0xFF
                sendByte(p, b)
                sendByte(p, b.inv() and 0xFF)
            }
            p.mark(552).space(5244)
        }
        return IrSignal(38_000, p.build())
    }

    private fun sendByte(p: PatternBuilder, b: Int) {
        for (i in 7 downTo 0) {
            p.mark(552).space(if ((b shr i) and 1 == 1) 1656 else 552)
        }
    }
}

/**
 * Air conditioners captured as one fixed full-state command per mode and temperature ("Cool_23", "Heat_30"...).
 * Every press sends exactly the captured state, which is how those remotes behave. Combinations that were not
 * captured are refused with an explanation. Swing / turbo / sleep are separate captured toggle commands.
 */
class TableAcEncoder private constructor(
    private val table: Map<Pair<AcMode, Int>, IrCommandSpec>,
    private val off: IrCommandSpec?,
    private val toggles: Map<String, IrCommandSpec>
) : AcProtocolEncoder {
    override val id = "TABLE"
    override val displayName = "Captured states"

    override val capabilities: AcCapabilities = run {
        val byMode = table.keys.groupBy({ it.first }, { it.second }).mapValues { it.value.sorted() }
        val all = table.keys.map { it.second }
        AcCapabilities(
            minTemp = all.minOrNull() ?: 16,
            maxTemp = all.maxOrNull() ?: 30,
            modes = byMode.keys,
            fans = emptySet(),
            swing = toggles.containsKey("swing"),
            turbo = toggles.containsKey("turbo"),
            sleep = toggles.containsKey("sleep"),
            temps = byMode
        )
    }

    override fun unsupportedReason(next: AcState): String? {
        if (!next.power) return if (off == null) "This remote has no Off code." else null
        if (table[next.mode to next.tempC] == null)
            return "This remote has no captured code for ${next.mode.label} ${next.tempC}°C."
        return null
    }

    private fun signal(spec: IrCommandSpec): IrSignal? =
        (IrEncoder.encode(spec) as? EncodeResult.Ok)?.signal

    override fun encodeTransition(previous: AcState, next: AcState): List<IrSignal> {
        val frames = ArrayList<IrSignal>()
        if (!next.power) {
            if (previous.power) off?.let { signal(it) }?.let(frames::add)
            return frames
        }
        val turningOn = !previous.power
        if (turningOn || previous.mode != next.mode || previous.tempC != next.tempC) {
            table[next.mode to next.tempC]?.let { signal(it) }?.let(frames::add)
        }
        if (!turningOn) {
            if (previous.swing != next.swing) toggles["swing"]?.let { signal(it) }?.let(frames::add)
            if (previous.turbo != next.turbo) toggles["turbo"]?.let { signal(it) }?.let(frames::add)
            if (previous.sleep != next.sleep) toggles["sleep"]?.let { signal(it) }?.let(frames::add)
        }
        return frames
    }

    companion object {
        private val STATE_NAME = Regex("^(cool|heat|dry|fan|auto)[ _-]?(\\d{2})$", RegexOption.IGNORE_CASE)

        /** True for labels like "Cool_23" that are state codes handled by the AC display, not extra buttons. */
        fun isStateLabel(label: String) = STATE_NAME.matches(label.trim())

        /** Builds a table encoder from a profile, or null when the profile has no per-state codes. */
        fun from(profile: com.nexus.remote.domain.IrProfile): TableAcEncoder? {
            val table = HashMap<Pair<AcMode, Int>, IrCommandSpec>()
            for ((label, spec) in profile.extras) {
                val m = STATE_NAME.matchEntire(label.trim()) ?: continue
                val mode = when (m.groupValues[1].lowercase()) {
                    "cool" -> AcMode.COOL
                    "heat" -> AcMode.HEAT
                    "dry" -> AcMode.DRY
                    "fan" -> AcMode.FAN
                    else -> AcMode.AUTO
                }
                table.putIfAbsent(mode to m.groupValues[2].toInt(), spec)
            }
            if (table.isEmpty()) return null
            val off = profile.commands[com.nexus.remote.domain.ButtonId.POWER_OFF]
                ?: profile.extras.entries.firstOrNull { it.key.equals("off", true) || it.key.equals("power off", true) }?.value
                ?: profile.commands[com.nexus.remote.domain.ButtonId.POWER]
            val toggles = HashMap<String, IrCommandSpec>()
            profile.commands[com.nexus.remote.domain.ButtonId.AC_SWING]?.let { toggles["swing"] = it }
            profile.commands[com.nexus.remote.domain.ButtonId.AC_TURBO]?.let { toggles["turbo"] = it }
            profile.commands[com.nexus.remote.domain.ButtonId.AC_SLEEP]?.let { toggles["sleep"] = it }
            return TableAcEncoder(table, off, toggles)
        }
    }
}
