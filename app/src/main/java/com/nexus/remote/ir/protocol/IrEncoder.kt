package com.nexus.remote.ir.protocol

/**
 * Turns an [IrCommandSpec] into real IR timings.
 * Timings and bit layouts are ported from the open-source Flipper Zero infrared library
 * (lib/infrared/encoder_decoder) so that codes from the Flipper-IRDB database transmit correctly.
 */
object IrEncoder {

    fun encode(spec: IrCommandSpec, toggle: Boolean = false): EncodeResult = try {
        when (spec.protocol) {
            IrProtocol.NEC -> {
                val a = spec.address and 0xFF
                val c = spec.command and 0xFF
                necLike(a.toLong() or (a.inv() and 0xFF).toLong().shl(8) or c.toLong().shl(16) or (c.inv() and 0xFF).toLong().shl(24), 32)
            }
            IrProtocol.NECEXT -> necLike((spec.address and 0xFFFF).toLong() or (spec.command and 0xFFFF).toLong().shl(16), 32)
            IrProtocol.NEC42 -> {
                val a = spec.address.toLong()
                val c = spec.command.toLong()
                val data1 = (a and 0x1FFF) or ((a.inv() and 0x1FFF) shl 13) or ((c and 0x3F) shl 26)
                val data2 = ((c and 0xC0) shr 6) or ((c.inv() and 0xFF) shl 2)
                necLike((data1 and 0xFFFFFFFFL) or (data2 shl 32), 42)
            }
            IrProtocol.NEC42EXT -> {
                val a = spec.address.toLong()
                val c = spec.command.toLong()
                val data1 = (a and 0x3FFFFFF) or ((c and 0x3F) shl 26)
                val data2 = (c and 0xFFC0) shr 6
                necLike((data1 and 0xFFFFFFFFL) or (data2 shl 32), 42)
            }
            IrProtocol.SAMSUNG32 -> {
                val a = spec.address and 0xFF
                val c = spec.command and 0xFF
                val data = a.toLong() or a.toLong().shl(8) or c.toLong().shl(16) or (c.inv() and 0xFF).toLong().shl(24)
                ok(38_000, pdwm(data, 32, 4500, 4500, 550, 1650, 550, 550))
            }
            IrProtocol.SIRC -> sirc(spec)
            IrProtocol.RC5 -> ok(36_000, rc5(spec.address, spec.command, toggle, extended = false))
            IrProtocol.RC5X -> ok(36_000, rc5(spec.address, spec.command, toggle, extended = true))
            IrProtocol.RC6 -> ok(36_000, rc6(spec.address, spec.command, toggle))
            IrProtocol.KASEIKYO -> kaseikyo(spec)
            IrProtocol.RCA -> {
                val a = spec.address and 0xF
                val c = spec.command and 0xFF
                val data = a.toLong() or c.toLong().shl(4) or ((a.inv() and 0xF).toLong() shl 12) or ((c.inv() and 0xFF).toLong() shl 16)
                ok(38_000, pdwm(data, 24, 4000, 4000, 500, 2000, 500, 1000))
            }
            IrProtocol.PIONEER -> pioneer(spec)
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

    /**
     * Pulse-distance coding, bits sent least-significant first, followed by one stop mark.
     * [preMark] / [preSpace] form the header.
     */
    internal fun pdwm(
        data: Long, bitCount: Int,
        preMark: Int, preSpace: Int,
        b1Mark: Int, b1Space: Int, b0Mark: Int, b0Space: Int
    ): IntArray {
        val p = PatternBuilder()
        p.mark(preMark).space(preSpace)
        for (i in 0 until bitCount) {
            if ((data shr i) and 1L == 1L) p.mark(b1Mark).space(b1Space) else p.mark(b0Mark).space(b0Space)
        }
        p.mark(b0Mark)
        return p.build()
    }

    // ---------------------------------------------------------------- NEC family

    private fun necLike(data: Long, bitCount: Int): EncodeResult =
        ok(38_000, pdwm(data, bitCount, 9000, 4500, 560, 1690, 560, 560))

    // ---------------------------------------------------------------- Sony SIRC

    /** Sony SIRC, 40 kHz, 3 frames, 45 ms from the start of one frame to the next (as in the Flipper library). */
    private fun sirc(spec: IrCommandSpec): EncodeResult {
        val addrBits = when (spec.bits) {
            12 -> 5
            15 -> 8
            20 -> 13
            else -> return EncodeResult.Unsupported("Sony SIRC supports 12, 15 or 20 bits, not ${spec.bits}")
        }
        val data = (spec.command and 0x7F).toLong() or ((spec.address.toLong() and ((1L shl addrBits) - 1)) shl 7)
        val p = PatternBuilder()
        repeat(3) {
            val start = p.currentDurationUs()
            p.mark(2400).space(600)
            for (i in 0 until spec.bits) {
                p.mark(if ((data shr i) and 1L == 1L) 1200 else 600).space(600)
            }
            val used = p.currentDurationUs() - start
            p.space(45_000 - used)
        }
        return EncodeResult.Ok(IrSignal(40_000, p.build()))
    }

    // ---------------------------------------------------------------- RC5 / RC5X

    /** RC5 at 36 kHz, 888 us half-bits, Manchester coded (1 = space then mark), 14 bits MSB first. */
    private fun rc5(address: Int, command: Int, toggle: Boolean, extended: Boolean): IntArray {
        require(address in 0..31) { "RC5 address must be 0..31" }
        require(command in 0..127) { "RC5 command must be 0..127" }
        val bits = ArrayList<Boolean>(14)
        bits.add(true)                                   // S1
        // RC5: second start bit is the inverted command bit 6. RC5X (Flipper) always sends it as 0.
        bits.add(if (extended) false else command < 64)
        bits.add(toggle)
        for (i in 4 downTo 0) bits.add((address shr i) and 1 == 1)
        for (i in 5 downTo 0) bits.add((command shr i) and 1 == 1)
        val p = PatternBuilder()
        for (bit in bits) {
            if (bit) p.space(888).mark(888) else p.mark(888).space(888)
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
        p.mark(t).space(t)                               // start bit (1)
        repeat(3) { p.space(t).mark(t) }                 // mode bits 000
        if (toggle) p.mark(2 * t).space(2 * t) else p.space(2 * t).mark(2 * t)
        for (i in 7 downTo 0) rc6Bit(p, (address shr i) and 1 == 1, t)
        for (i in 7 downTo 0) rc6Bit(p, (command shr i) and 1 == 1, t)
        return p.build()
    }

    private fun rc6Bit(p: PatternBuilder, one: Boolean, t: Int) {
        if (one) p.mark(t).space(t) else p.space(t).mark(t)
    }

    // ---------------------------------------------------------------- Kaseikyo (Panasonic and relatives)

    /**
     * 48-bit frame, unit 432 us. Address field (26 bits): bits 25..24 = id, 23..8 = vendor id, 7..4 = genre1, 3..0 = genre2.
     * Command field: 10 bits.
     */
    private fun kaseikyo(spec: IrCommandSpec): EncodeResult {
        val address = spec.address
        val command = spec.command and 0x3FF
        val id = (address shr 24) and 3
        val vendor = (address shr 8) and 0xFFFF
        val genre1 = (address shr 4) and 0xF
        val genre2 = address and 0xF
        val b0 = vendor and 0xFF
        val b1 = (vendor shr 8) and 0xFF
        var parity = b0 xor b1
        parity = (parity and 0xF) xor (parity shr 4)
        val b2 = (parity and 0xF) or (genre1 shl 4)
        val b3 = (genre2 and 0xF) or ((command and 0xF) shl 4)
        val b4 = (id shl 6) or (command shr 4)
        val b5 = (b2 xor b3 xor b4) and 0xFF
        val data = b0.toLong() or (b1.toLong() shl 8) or (b2.toLong() shl 16) or (b3.toLong() shl 24) or
            (b4.toLong() shl 32) or (b5.toLong() shl 40)
        val u = 432
        return ok(38_000, pdwm(data, 48, 8 * u, 4 * u, u, 3 * u, u, u))
    }

    // ---------------------------------------------------------------- Pioneer

    /** Pioneer: 40 kHz, 33 bits (address, ~address, command, ~command, 0), sent twice 26 ms apart. */
    private fun pioneer(spec: IrCommandSpec): EncodeResult {
        val a = spec.address and 0xFF
        val c = spec.command and 0xFF
        val data = a.toLong() or (a.inv() and 0xFF).toLong().shl(8) or c.toLong().shl(16) or (c.inv() and 0xFF).toLong().shl(24)
        val frame = pdwm(data, 33, 8500, 4225, 500, 1500, 500, 500)
        val p = PatternBuilder()
        for (t in frame.indices) if (t % 2 == 0) p.mark(frame[t]) else p.space(frame[t])
        p.space(26_000)
        for (t in frame.indices) if (t % 2 == 0) p.mark(frame[t]) else p.space(frame[t])
        return ok(40_000, p.build())
    }
}
