package com.nexus.remote.ir.protocol

/** Remote-control protocols this app can encode into real IR timings. */
enum class IrProtocol(val label: String) {
    NEC("NEC"),
    NECX("NEC extended (16-bit address)"),
    NECEXT("NEC extended (16-bit command)"),
    SAMSUNG32("Samsung32"),
    SIRC("Sony SIRC"),
    RC5("Philips RC5"),
    RC6("Philips RC6 (mode 0)"),
    RAW("Raw timings");

    companion object {
        /** Maps a protocol name from the bundled database or an imported file. Returns null if unknown. */
        fun parse(name: String): IrProtocol? = when (name.trim().uppercase().replace("-", "").replace("_", "").replace(" ", "")) {
            "NEC" -> NEC
            "NECX" -> NECX
            "NECEXT" -> NECEXT
            "SAMSUNG32", "SAMSUNG" -> SAMSUNG32
            "SIRC", "SIRC12", "SIRC15", "SIRC20", "SONY", "SONYSIRC" -> SIRC
            "RC5" -> RC5
            "RC6" -> RC6
            "RAW" -> RAW
            else -> null
        }
    }
}

/**
 * One IR command: a protocol plus its numeric payload.
 * Address and command are stored exactly as the protocol defines them (not bit-reversed).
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
    /** Compact text form used for storing custom profiles, e.g. `NEC;04;08;12` or `RAW;38000;9000 4500 ...`. */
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
                    val bits = if (parts.size >= 4) parts[3].trim().toInt() else 12
                    IrCommandSpec(
                        protocol = protocol,
                        address = parts[1].trim().removePrefix("0x").toInt(16),
                        command = parts[2].trim().removePrefix("0x").toInt(16),
                        bits = bits
                    )
                }
            } catch (e: NumberFormatException) {
                null
            }
        }
    }
}
