package com.nexus.remote.ir.protocol

/**
 * A fully encoded infrared signal, ready for ConsumerIrManager.transmit().
 *
 * [pattern] alternates ON/OFF durations in microseconds and always starts with an ON (mark) period.
 */
class IrSignal(val carrierHz: Int, val pattern: IntArray) {
    val durationUs: Long get() = pattern.sumOf { it.toLong() }

    override fun toString(): String = "IrSignal(${carrierHz}Hz, ${pattern.size} timings, ${durationUs}us)"
}

/** Result of encoding a command spec. Encoding never "pretends": invalid input is reported. */
sealed interface EncodeResult {
    data class Ok(val signal: IrSignal) : EncodeResult
    data class Unsupported(val reason: String) : EncodeResult
}

/**
 * Collects marks (carrier ON) and spaces (carrier OFF). Adjacent periods of the same kind are merged,
 * which is what Manchester-coded protocols (RC5 / RC6) need. A leading space is dropped because the
 * Android API requires the pattern to start with an ON period.
 */
class PatternBuilder {
    private val list = ArrayList<Int>()
    private var lastIsMark: Boolean? = null

    fun mark(us: Int): PatternBuilder = add(us, true)
    fun space(us: Int): PatternBuilder = add(us, false)

    private fun add(us: Int, isMark: Boolean): PatternBuilder {
        if (us <= 0) return this
        val last = lastIsMark
        if (last == null) {
            if (!isMark) return this
            list.add(us)
            lastIsMark = true
        } else if (last == isMark) {
            list[list.lastIndex] = list[list.lastIndex] + us
        } else {
            list.add(us)
            lastIsMark = isMark
        }
        return this
    }

    fun currentDurationUs(): Int = list.sum()

    fun build(): IntArray = list.toIntArray()
}
