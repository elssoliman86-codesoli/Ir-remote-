package com.nexus.remote.ir.protocol

/**
 * Turns an [IrCommandSpec] into real IR timings.
 * Timings follow the published protocol specifications (NEC, Samsung32, Sony SIRC, RC5, RC6 mode 0).
 */
object IrEncoder {

    fun encode(spec: IrCommandSpec, toggle: Boolean = false): EncodeResult = try {
        when (spec.protocol) {
            IrProtocol.NEC -> ok(38_000, necFrame(spec.address and 0xFF, spec.address.inv() and 0xFF, spec.command and 0xFF, spec.command.inv() and 0xFF))
            IrProtocol.NECX -> ok(
                38_000,
                necFrame(spec.address and 0xFF, (spec.address shr 8) and 0xFF, spec.command and 0xFF, spec.command.inv() and 0xFF)
            )
            IrProtocol.NECEXT -> ok(
                38_000,
                necFrame(spec.address and 0xFF, (spec.address shr 8) and 0xFF, spec.command and 0xFF, (spec.command shr 8) and 0xFF)
            )
            IrProtocol.SAMSUNG32 -> ok(38_000, samsungFrame(spec.address and 0xFF, spec.command and 0xFF))
            IrProtocol.SIRC -> sirc(spec)
            IrProtocol.RC5 -> ok(36_000, rc5(spec.address, spec.command, toggle))
            IrProtocol.RC6 -> ok(36_000, rc6(spec.address, spec.command, toggle))
            IrProtocol.RAW -> {
                val raw = spec.raw
                if (raw == null || raw.size < 2) EncodeResult.Unsupported("Raw command has no timings")
                else EncodeResult.Ok(IrSignal(spec.carrierHz, raw.copyOf()))
            }
        }
    } catch (e: IllegalArgumentException) {
        EncodeResult.Unsupported(e.message ?: "Invalid command")
    }

    private fun ok(carrier: Int, pattern: IntArray) = EncodeResult.Ok(IrSignal(carrier, pattern))

    // ---------------------------------------------------------------- NEC family

    private const val NEC_HDR_MARK = 9000
    private const val NEC_HDR_SPACE = 4500
    private const val NEC_BIT_MARK = 560
    private const val NEC_ONE_SPACE = 1690
    private const val NEC_ZERO_SPACE = 560

    /** Four bytes, each sent least-significant bit first. */
    private fun necFrame(b0: Int, b1: Int, b2: Int, b3: Int): IntArray {
        val p = PatternBuilder()
        p.mark(NEC_HDR_MARK).space(NEC_HDR_SPACE)
        for (byte in intArrayOf(b0, b1, b2, b3)) {
            for (i in 0 until 8) {
                p.mark(NEC_BIT_MARK).space(if ((byte shr i) and 1 == 1) NEC_ONE_SPACE else NEC_ZERO_SPACE)
            }
        }
        p.mark(NEC_BIT_MARK)
        return p.build()
    }

    // ---------------------------------------------------------------- Samsung32

    /** Samsung32: 4.5 ms / 4.5 ms header, address byte sent twice, command and its inverse. */
    private fun samsungFrame(address: Int, command: Int): IntArray {
        val p = PatternBuilder()
        p.mark(4500).space(4500)
        for (byte in intArrayOf(address, address, command, command.inv() and 0xFF)) {
            for (i in 0 until 8) {
                p.mark(NEC_BIT_MARK).space(if ((byte shr i) and 1 == 1) NEC_ONE_SPACE else NEC_ZERO_SPACE)
            }
        }
        p.mark(NEC_BIT_MARK)
        return p.build()
    }

    // ---------------------------------------------------------------- Sony SIRC

    /** Sony SIRC, 40 kHz. Sent three times, frame start to frame start every 45 ms, as the spec requires. */
    private fun sirc(spec: IrCommandSpec): EncodeResult {
        val addrBits = when (spec.bits) {
            12 -> 5
            15 -> 8
            20 -> 13
            else -> return EncodeResult.Unsupported("Sony SIRC supports 12, 15 or 20 bits, not ${spec.bits}")
        }
        val p = PatternBuilder()
        repeat(3) {
            val start = p.currentDurationUs()
            p.mark(2400).space(600)
            // 7 command bits then the address bits, least-significant bit first.
            for (i in 0 until 7) sircBit(p, (spec.command shr i) and 1 == 1)
            for (i in 0 until addrBits) sircBit(p, (spec.address shr i) and 1 == 1)
            val used = p.currentDurationUs() - start
            // Frame ends with a space already (bit spaces). Pad out to 45 ms between frame starts.
            p.space(45_000 - used)
        }
        return EncodeResult.Ok(IrSignal(40_000, p.build()))
    }

    private fun sircBit(p: PatternBuilder, one: Boolean) {
        p.mark(if (one) 1200 else 600).space(600)
    }

    // ---------------------------------------------------------------- RC5

    /** RC5 at 36 kHz, 889 us half-bits, Manchester coded (1 = OFF->ON, 0 = ON->OFF), 14 bits MSB first. */
    private fun rc5(address: Int, command: Int, toggle: Boolean): IntArray {
        require(address in 0..31) { "RC5 address must be 0..31" }
        require(command in 0..127) { "RC5 command must be 0..127" }
        val bits = ArrayList<Boolean>(14)
        bits.add(true)                       // S1
        bits.add(command < 64)               // S2 = inverted command bit 6
        bits.add(toggle)                     // toggle
        for (i in 4 downTo 0) bits.add((address shr i) and 1 == 1)
        for (i in 5 downTo 0) bits.add((command shr i) and 1 == 1)
        val p = PatternBuilder()
        for (bit in bits) {
            if (bit) p.space(889).mark(889) else p.mark(889).space(889)
        }
        return p.build()
    }

    // ---------------------------------------------------------------- RC6 mode 0

    /** RC6 mode 0 at 36 kHz, 444 us half-bits, leader + start bit + mode + double-width toggle + 16 data bits. */
    private fun rc6(address: Int, command: Int, toggle: Boolean): IntArray {
        require(address in 0..255) { "RC6 address must be 0..255" }
        require(command in 0..255) { "RC6 command must be 0..255" }
        val t = 444
        val p = PatternBuilder()
        p.mark(2666).space(889)
        // start bit (1)
        p.mark(t).space(t)
        // mode bits 000
        repeat(3) { p.space(t).mark(t) }
        // toggle bit, twice as long
        if (toggle) p.mark(2 * t).space(2 * t) else p.space(2 * t).mark(2 * t)
        for (i in 7 downTo 0) rc6Bit(p, (address shr i) and 1 == 1, t)
        for (i in 7 downTo 0) rc6Bit(p, (command shr i) and 1 == 1, t)
        p.space(2666)
        return p.build()
    }

    private fun rc6Bit(p: PatternBuilder, one: Boolean, t: Int) {
        if (one) p.mark(t).space(t) else p.space(t).mark(t)
    }
}
