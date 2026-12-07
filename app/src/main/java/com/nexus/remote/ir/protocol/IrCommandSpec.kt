package com.nexus.remote.ir.protocol

/** Remote-control protocols this app can encode into real IR timings. */
enum class IrProtocol(val label: String) {
    NEC("NEC"),
    NECEXT("NEC extended"),
    NEC42("NEC42"),
    NEC42EXT("NEC42 extended"),
    SAMSUNG32("Samsung32"),
    SIRC("Sony SIRC"),
    RC5("Philips RC5"),
    RC5X("Philips RC5X"),
    RC6("Philips RC6"),
    KASEIKYO("Kaseikyo (Panasonic)"),
    RCA("RCA"),
    PIONEER("Pioneer"),
    RAW("Raw timings");

    companion object {
        /** Maps a protocol name as written in .ir files or the bundled database. SIRC15 / SIRC20 map to [SIRC]. */
        fun parse(name: String): IrProtocol? = when (name.trim().uppercase().replace("-", "").replace("_", "").replace(" ", "")) {
            "NEC" -> NEC
            "NECEXT" -> NECEXT
            "NEC42" -> NEC42
            "NEC42EXT" -> NEC42EXT
            "SAMSUNG32", "SAMSUNG" -> SAMSUNG32
            "SIRC", "SIRC12", "SIRC15", "SIRC20", "SONY", "SONYSIRC" -> SIRC
            "RC5" -> RC5
            "RC5X" -> RC5X
            "RC6" -> RC6
            "KASEIKYO", "PANASONIC" -> KASEIKYO
            "RCA" -> RCA
            "PIONEER" -> PIONEER
            "RAW" -> RAW
            else -> null
        }

        /** Bit length implied by a SIRC protocol name (SIRC = 12, SIRC15, SIRC20), or null for other names. */
        fun sircBits(name: String): Int? = when (name.trim().uppercase()) {
            "SIRC", "SIRC12" -> 12
            "SIRC15" -> 15
            "SIRC20" -> 20
            else -> null
        }
    }
}

/**
 * One IR command: a protocol plus its numeric payload, stored as the protocol defines it
 * (address / command values as shown by remote-control databases, not bit-reversed).
 */
class IrCommandSpec(
    val protocol: IrProtocol,
    val address: Int = 0,
    val command: Int = 0,
    /** SIRC only: 12, 15 or 20 bits. */
    val bits: Int = 12,
    /** RAW only. */
    val carrierHz: Int = 38_000,
    /** RAW only: ON/OFF durations in microseconds, starting with ON. */
    val raw: IntArray? = null
) {
    /** Compact text form: `NEC;4;8;12` or `RAW;38000;9000 4500 ...` (numbers in hex except RAW). */
    fun serialize(): String = when (protocol) {
        IrProtocol.RAW -> "RAW;$carrierHz;${raw?.joinToString(" ").orEmpty()}"
        else -> "${protocol.name};${address.toString(16)};${command.toString(16)};$bits"
    }

    override fun toString(): String = serialize()

    companion object {
        /** Parses the format written by [serialize]. Returns null when the text is not a valid command. */
        fun parse(text: String): IrCommandSpec? {
            val parts = text.trim().split(";")
            if (parts.size < 3) return null
            val protocol = IrProtocol.parse(parts[0]) ?: return null
            return try {
                if (protocol == IrProtocol.RAW) {
                    val carrier = parts[1].trim().toInt()
                    val timings = parts[2].trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.map { it.toInt() }
                    if (timings.size < 2 || timings.any { it <= 0 }) return null
                    IrCommandSpec(protocol, carrierHz = carrier, raw = timings.toIntArray())
                } else {
                    val bits = IrProtocol.sircBits(parts[0]) ?: if (parts.size >= 4) parts[3].trim().toInt() else 12
                    IrCommandSpec(
                        protocol = protocol,
                        address = parts[1].trim().removePrefix("0x").toLong(16).toInt(),
                        command = parts[2].trim().removePrefix("0x").toLong(16).toInt(),
                        bits = bits
                    )
                }
            } catch (e: NumberFormatException) {
                null
            }
        }
    }
}
