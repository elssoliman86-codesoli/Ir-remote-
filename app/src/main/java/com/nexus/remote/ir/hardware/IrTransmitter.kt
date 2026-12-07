package com.nexus.remote.ir.hardware

import com.nexus.remote.ir.protocol.IrSignal

/** Carrier frequency range reported by the phone's IR driver, in Hz. */
data class CarrierRange(val minHz: Int, val maxHz: Int) {
    operator fun contains(hz: Int) = hz in minHz..maxHz
    override fun toString() = if (minHz == maxHz) "${minHz / 1000.0} kHz" else "${minHz / 1000.0}-${maxHz / 1000.0} kHz"
}

/** What the app knows about the IR hardware of this phone. */
data class IrHardwareStatus(
    val hasEmitter: Boolean,
    val carrierRanges: List<CarrierRange>,
    /** Human-readable explanation when no usable emitter exists. */
    val problem: String? = null
) {
    val isUsable: Boolean get() = hasEmitter
}

/**
 * Outcome of a transmit request. [Sent] means the signal was handed to the IR driver without error.
 * Android's ConsumerIrManager gives no feedback about whether the target device actually reacted;
 * only the user (or a test in the setup wizard) can confirm that.
 */
sealed interface IrSendResult {
    data object Sent : IrSendResult
    data object NoEmitter : IrSendResult
    data class UnsupportedFrequency(val requestedHz: Int, val ranges: List<CarrierRange>) : IrSendResult
    data class UnsupportedProtocol(val reason: String) : IrSendResult
    data class Failed(val message: String) : IrSendResult

    val isSuccess: Boolean get() = this is Sent
}

interface IrTransmitter {
    fun status(): IrHardwareStatus

    /** Re-reads the hardware state (cached by [status] otherwise). */
    fun refresh()

    fun transmit(signal: IrSignal): IrSendResult
}

/** Short, user-facing explanation of a failed [IrSendResult]. */
fun IrSendResult.describe(): String = when (this) {
    IrSendResult.Sent -> "Signal sent"
    IrSendResult.NoEmitter -> "This phone has no infrared emitter, so nothing was sent."
    is IrSendResult.UnsupportedFrequency ->
        "This phone's IR emitter cannot produce ${requestedHz / 1000.0} kHz (supported: ${ranges.joinToString()})."
    is IrSendResult.UnsupportedProtocol -> reason
    is IrSendResult.Failed -> "IR transmission failed: $message"
}
