package com.nexus.remote.domain

import com.nexus.remote.ir.hardware.IrHardwareStatus
import com.nexus.remote.ir.hardware.IrSendResult
import com.nexus.remote.ir.hardware.IrTransmitter
import com.nexus.remote.ir.protocol.AcState
import com.nexus.remote.ir.protocol.EncodeResult
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrEncoder
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Turns remote button presses into real transmissions.
 * All hardware access happens on one dedicated thread so signals never overlap and the UI thread is never blocked
 * (several phones block inside transmit() for the duration of the signal).
 */
class IrController(private val transmitter: IrTransmitter) {

    private val irDispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "ir-transmit").apply { isDaemon = true } }
        .asCoroutineDispatcher()

    /** RC5 / RC6 toggle bit: flips with every new key press, stays the same while a key is held. */
    private var toggle = false

    fun hardwareStatus(): IrHardwareStatus = transmitter.status()

    /** Forces the IR hardware to be queried again. */
    fun refreshHardware(): IrHardwareStatus {
        transmitter.refresh()
        return transmitter.status()
    }

    suspend fun send(spec: IrCommandSpec, isRepeat: Boolean = false): IrSendResult = withContext(irDispatcher) {
        if (!isRepeat) toggle = !toggle
        when (val encoded = IrEncoder.encode(spec, toggle)) {
            is EncodeResult.Ok -> transmitter.transmit(encoded.signal)
            is EncodeResult.Unsupported -> IrSendResult.UnsupportedProtocol(encoded.reason)
        }
    }

    /**
     * Air conditioners: sends the frames needed to move from [previous] to [next].
     * Returns the first failure, or [IrSendResult.Sent] when every frame was handed to the hardware.
     */
    suspend fun sendAc(profile: IrProfile, previous: AcState, next: AcState): IrSendResult = withContext(irDispatcher) {
        val encoder = profile.acEncoder
            ?: return@withContext IrSendResult.UnsupportedProtocol(profile.unsupportedReason ?: "Unsupported air conditioner protocol")
        val frames = encoder.encodeTransition(previous, next)
        if (frames.isEmpty()) return@withContext IrSendResult.Sent
        for ((index, frame) in frames.withIndex()) {
            val result = transmitter.transmit(frame)
            if (!result.isSuccess) return@withContext result
            if (index < frames.lastIndex) delay(frame.durationUs / 1000 + 40)
        }
        IrSendResult.Sent
    }
}
