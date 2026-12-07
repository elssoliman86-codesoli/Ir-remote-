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
    val sleep: Boolean
)

interface AcProtocolEncoder {
    val id: String
    val displayName: String
    val capabilities: AcCapabilities

    /**
     * Builds the IR frames needed to move the AC from [previous] to [next].
     * Most protocols send the full state; some features (swing, turbo, sleep) are separate toggle commands.
     */
    fun encodeTransition(previous: AcState, next: AcState): List<IrSignal>
}

object AcProtocols {
    private val encoders: Map<String, AcProtocolEncoder> = listOf<AcProtocolEncoder>(CoolixEncoder).associateBy { it.id }

    fun get(id: String): AcProtocolEncoder? = encoders[id.trim().uppercase()]

    /**
     * AC families that exist in the wild and appear in the database as candidates, but for which this build
     * has no encoder. They are reported as incompatible rather than shown with fake working buttons.
     */
    val knownUnsupported: Map<String, String> = mapOf(
        "DAIKIN" to "Daikin",
        "MITSUBISHI_AC" to "Mitsubishi Electric",
        "SAMSUNG_AC" to "Samsung AC",
        "LG_AC" to "LG AC",
        "PANASONIC_AC" to "Panasonic AC",
        "GREE" to "Gree",
        "SHARP_AC" to "Sharp AC",
        "HITACHI_AC" to "Hitachi AC",
        "FUJITSU_AC" to "Fujitsu AC",
        "TOSHIBA_AC" to "Toshiba AC"
    )

    fun isKnownUnsupported(id: String) = knownUnsupported.containsKey(id.trim().uppercase())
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
