package com.nexus.remote.ir.hardware

import android.content.Context
import android.hardware.ConsumerIrManager
import com.nexus.remote.ir.protocol.IrSignal
import kotlin.math.abs

/** Real transmitter backed by Android's [ConsumerIrManager] (the phone's built-in IR blaster). */
class ConsumerIrTransmitter(context: Context) : IrTransmitter {

    private val manager: ConsumerIrManager? =
        context.applicationContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    @Volatile
    private var cached: IrHardwareStatus? = null

    /**
     * Hardware status. Querying the driver costs binder calls, so the answer is cached and only refreshed
     * on request: every key press used to pay for two extra IPC round trips.
     */
    override fun status(): IrHardwareStatus = cached ?: query().also { cached = it }

    override fun refresh() {
        cached = query()
    }

    private fun query(): IrHardwareStatus {
        val m = manager ?: return IrHardwareStatus(
            hasEmitter = false,
            carrierRanges = emptyList(),
            problem = "Android did not provide an infrared service on this device."
        )
        return try {
            if (!m.hasIrEmitter()) {
                IrHardwareStatus(false, emptyList(), "No infrared emitter was detected on this phone.")
            } else {
                val ranges = m.carrierFrequencies?.map { CarrierRange(it.minFrequency, it.maxFrequency) }.orEmpty()
                IrHardwareStatus(true, ranges)
            }
        } catch (e: SecurityException) {
            IrHardwareStatus(false, emptyList(), "The TRANSMIT_IR permission is missing.")
        } catch (e: Exception) {
            IrHardwareStatus(false, emptyList(), "Could not query the IR hardware: ${e.message}")
        }
    }

    override fun transmit(signal: IrSignal): IrSendResult {
        val m = manager ?: return IrSendResult.NoEmitter
        val hw = status()
        if (!hw.hasEmitter) return IrSendResult.NoEmitter

        val carrier = pickCarrier(signal.carrierHz, hw.carrierRanges)
            ?: return IrSendResult.UnsupportedFrequency(signal.carrierHz, hw.carrierRanges)

        return try {
            m.transmit(carrier, signal.pattern)
            IrSendResult.Sent
        } catch (e: SecurityException) {
            IrSendResult.Failed("TRANSMIT_IR permission denied")
        } catch (e: IllegalArgumentException) {
            IrSendResult.Failed(e.message ?: "invalid IR pattern")
        } catch (e: Exception) {
            IrSendResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    companion object {
        /** Allowed distance when snapping a requested carrier to the nearest hardware range (consumer IR tolerates it). */
        private const val SNAP_TOLERANCE_HZ = 2_000

        /**
         * Picks the carrier frequency to use: the requested one when the hardware supports it, a nearby supported one
         * (within [SNAP_TOLERANCE_HZ]) otherwise, or null when the phone cannot produce this frequency.
         * If the driver reports no ranges at all, the requested frequency is passed through unchanged.
         */
        fun pickCarrier(requestedHz: Int, ranges: List<CarrierRange>): Int? {
            if (ranges.isEmpty()) return requestedHz
            if (ranges.any { requestedHz in it }) return requestedHz
            val nearest = ranges
                .flatMap { listOf(it.minHz, it.maxHz) }
                .minByOrNull { abs(it - requestedHz) } ?: return null
            return if (abs(nearest - requestedHz) <= SNAP_TOLERANCE_HZ) nearest else null
        }
    }
}
