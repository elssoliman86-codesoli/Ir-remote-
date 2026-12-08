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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    /** Signals are sent strictly one after another, including the wait for each to finish. */
    private val lock = Mutex()

    /** RC5 / RC6 toggle bit: flips with every new key press, stays the same while a key is held. */
    private var toggle = false

    fun hardwareStatus(): IrHardwareStatus = transmitter.status()

    /** Forces the IR hardware to be queried again. */
    fun refreshHardware(): IrHardwareStatus {
        transmitter.refresh()
        return transmitter.status()
    }

    suspend fun send(spec: IrCommandSpec, isRepeat: Boolean = false): IrSendResult = lock.withLock { sendNow(spec, isRepeat) }

    private suspend fun sendNow(spec: IrCommandSpec, isRepeat: Boolean): IrSendResult = withContext(irDispatcher) {
        if (!isRepeat) toggle = !toggle
        when (val encoded = IrEncoder.encode(spec, toggle)) {
            is EncodeResult.Ok -> {
                val started = System.nanoTime()
                val result = transmitter.transmit(encoded.signal)
                // Some phones return from transmit() before the signal has left the LED. Wait out the rest of it
                // (plus a short gap) so quick successive taps on the arrows are not cut off or merged.
                if (result.isSuccess) {
                    val elapsedMs = (System.nanoTime() - started) / 1_000_000
                    val waitMs = encoded.signal.durationUs / 1000 + MIN_GAP_MS - elapsedMs
                    if (waitMs > 0) delay(waitMs.coerceAtMost(MAX_WAIT_MS))
                }
                result
            }
            is EncodeResult.Unsupported -> IrSendResult.UnsupportedProtocol(encoded.reason)
        }
    }

    /**
     * Air conditioners: sends the frames needed to move from [previous] to [next].
     * Returns the first failure, or [IrSendResult.Sent] when every frame was handed to the hardware.
     */
    suspend fun sendAc(profile: IrProfile, previous: AcState, next: AcState): IrSendResult = lock.withLock { sendAcNow(profile, previous, next) }

    private suspend fun sendAcNow(profile: IrProfile, previous: AcState, next: AcState): IrSendResult = withContext(irDispatcher) {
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

    private companion object {
        const val MIN_GAP_MS = 25L
        const val MAX_WAIT_MS = 400L
    }
}
