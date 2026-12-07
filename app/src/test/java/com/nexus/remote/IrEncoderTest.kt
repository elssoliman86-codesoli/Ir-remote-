package com.nexus.remote

import com.nexus.remote.data.profiles.BundledProfileLoader
import com.nexus.remote.data.profiles.FlipperIrImporter
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.ir.hardware.CarrierRange
import com.nexus.remote.ir.hardware.ConsumerIrTransmitter
import com.nexus.remote.ir.protocol.AcFan
import com.nexus.remote.ir.protocol.AcMode
import com.nexus.remote.ir.protocol.AcState
import com.nexus.remote.ir.protocol.CoolixEncoder
import com.nexus.remote.ir.protocol.EncodeResult
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrEncoder
import com.nexus.remote.ir.protocol.IrProtocol
import com.nexus.remote.ir.protocol.IrSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IrEncoderTest {

    private fun encode(spec: IrCommandSpec, toggle: Boolean = false): IrSignal =
        (IrEncoder.encode(spec, toggle) as EncodeResult.Ok).signal

    @Test
    fun nec_frameHasHeaderAnd32Bits() {
        val s = encode(IrCommandSpec(IrProtocol.NEC, address = 0x04, command = 0x08))
        assertEquals(38_000, s.carrierHz)
        assertEquals(9000, s.pattern[0])
        assertEquals(4500, s.pattern[1])
        // header(2) + 32 bits * 2 + stop mark(1)
        assertEquals(2 + 64 + 1, s.pattern.size)
    }

    @Test
    fun nec_bitsAreLsbFirst() {
        // address 0x01 => first bit is 1 (long space), the next seven are 0 (short spaces)
        val s = encode(IrCommandSpec(IrProtocol.NEC, address = 0x01, command = 0x00))
        assertEquals(1690, s.pattern[3])
        for (i in 1..7) assertEquals(560, s.pattern[3 + 2 * i])
    }

    @Test
    fun nec_inverseBytesAreCorrect() {
        val s = encode(IrCommandSpec(IrProtocol.NEC, address = 0x00, command = 0xFF))
        // address byte 0x00 then ~address 0xFF: bits 8..15 all long spaces
        for (i in 8..15) assertEquals(1690, s.pattern[3 + 2 * i])
    }

    @Test
    fun samsung_usesShortHeaderAndRepeatedAddress() {
        val s = encode(IrCommandSpec(IrProtocol.SAMSUNG32, address = 0x07, command = 0x02))
        assertEquals(4500, s.pattern[0])
        assertEquals(4500, s.pattern[1])
        for (i in 0 until 8) assertEquals(s.pattern[3 + 2 * i], s.pattern[3 + 2 * (i + 8)])
    }

    @Test
    fun sirc_sendsThreeFramesAt40kHz() {
        val s = encode(IrCommandSpec(IrProtocol.SIRC, address = 1, command = 0x15, bits = 12))
        assertEquals(40_000, s.carrierHz)
        assertEquals(2400, s.pattern[0])
        val headers = s.pattern.indices.count { it % 2 == 0 && s.pattern[it] == 2400 }
        assertEquals(3, headers)
    }

    @Test
    fun sirc_framePeriodIs45ms() {
        val s = encode(IrCommandSpec(IrProtocol.SIRC, address = 1, command = 0x15, bits = 12))
        // three frames of exactly 45 ms
        assertEquals(135_000L, s.durationUs)
    }

    @Test
    fun sirc_rejectsInvalidBitLength() {
        assertTrue(IrEncoder.encode(IrCommandSpec(IrProtocol.SIRC, address = 1, command = 1, bits = 13)) is EncodeResult.Unsupported)
    }

    @Test
    fun rc5_has14ManchesterBits() {
        val s = encode(IrCommandSpec(IrProtocol.RC5, address = 0, command = 12))
        assertEquals(36_000, s.carrierHz)
        // 14 bits of 2 x 889 us. The first bit (S1 = 1) starts with a space, which the Android API
        // does not allow as the first element, so it is dropped: 14 * 1778 - 889.
        assertEquals(14 * 2 * 889L - 889L, s.durationUs)
    }

    @Test
    fun rc5_rejectsOutOfRange() {
        assertTrue(IrEncoder.encode(IrCommandSpec(IrProtocol.RC5, address = 40, command = 1)) is EncodeResult.Unsupported)
        assertTrue(IrEncoder.encode(IrCommandSpec(IrProtocol.RC5, address = 1, command = 200)) is EncodeResult.Unsupported)
    }

    @Test
    fun rc5_toggleChangesSignal() {
        val a = encode(IrCommandSpec(IrProtocol.RC5, address = 0, command = 12), toggle = false)
        val b = encode(IrCommandSpec(IrProtocol.RC5, address = 0, command = 12), toggle = true)
        assertTrue(!a.pattern.contentEquals(b.pattern))
    }

    @Test
    fun rc6_startsWithLeader() {
        val s = encode(IrCommandSpec(IrProtocol.RC6, address = 0, command = 12))
        assertEquals(2666, s.pattern[0])
        assertEquals(889, s.pattern[1])
    }

    @Test
    fun raw_isPassedThrough() {
        val s = encode(IrCommandSpec(IrProtocol.RAW, carrierHz = 36_000, raw = intArrayOf(100, 200, 300)))
        assertEquals(36_000, s.carrierHz)
        assertEquals(listOf(100, 200, 300), s.pattern.toList())
    }

    @Test
    fun raw_withoutTimingsIsReportedUnsupported() {
        assertTrue(IrEncoder.encode(IrCommandSpec(IrProtocol.RAW)) is EncodeResult.Unsupported)
    }

    @Test
    fun allPatternsStartWithMarkAndHavePositiveDurations() {
        val specs = listOf(
            IrCommandSpec(IrProtocol.NEC, 4, 8),
            IrCommandSpec(IrProtocol.NECX, 0x1234, 8),
            IrCommandSpec(IrProtocol.SAMSUNG32, 7, 2),
            IrCommandSpec(IrProtocol.SIRC, 1, 0x15, bits = 15),
            IrCommandSpec(IrProtocol.RC5, 5, 17),
            IrCommandSpec(IrProtocol.RC6, 4, 12)
        )
        for (spec in specs) {
            val s = encode(spec)
            assertTrue(spec.protocol.name, s.pattern.isNotEmpty())
            assertTrue(spec.protocol.name, s.pattern.all { it > 0 })
        }
    }

    // ------------------------------------------------------------------ command text format

    @Test
    fun commandSpec_roundTrips() {
        val nec = IrCommandSpec(IrProtocol.NEC, 0x04, 0x08)
        val parsed = IrCommandSpec.parse(nec.serialize())
        assertNotNull(parsed)
        assertEquals(IrProtocol.NEC, parsed!!.protocol)
        assertEquals(0x04, parsed.address)
        assertEquals(0x08, parsed.command)

        val raw = IrCommandSpec(IrProtocol.RAW, carrierHz = 38_000, raw = intArrayOf(9000, 4500, 560))
        val rawParsed = IrCommandSpec.parse(raw.serialize())!!
        assertEquals(listOf(9000, 4500, 560), rawParsed.raw!!.toList())
    }

    @Test
    fun commandSpec_rejectsGarbage() {
        assertNull(IrCommandSpec.parse("hello"))
        assertNull(IrCommandSpec.parse("NEC;zz;01;12"))
        assertNull(IrCommandSpec.parse("RAW;38000;-5 100"))
    }

    // ------------------------------------------------------------------ Coolix AC

    @Test
    fun coolix_messageIsTwoFramesOf48Bits() {
        val s = CoolixEncoder.message(0xB2BF40)
        // per frame: header(2) + 48 bits * 2 + footer mark + gap = 2 + 96 + 2
        assertEquals(2 * 100, s.pattern.size)
        assertEquals(4692, s.pattern[0])
    }

    @Test
    fun coolix_stateWordChangesWithTemperatureAndMode() {
        val base = AcState(power = true, mode = AcMode.COOL, tempC = 24, fan = AcFan.AUTO)
        assertTrue(CoolixEncoder.stateWord(base) != CoolixEncoder.stateWord(base.copy(tempC = 25)))
        assertTrue(CoolixEncoder.stateWord(base) != CoolixEncoder.stateWord(base.copy(mode = AcMode.HEAT)))
        assertTrue(CoolixEncoder.stateWord(base) != CoolixEncoder.stateWord(base.copy(fan = AcFan.HIGH)))
        assertEquals(0xB2, CoolixEncoder.stateWord(base) shr 16)
    }

    @Test
    fun coolix_tempCodesAreUnique() {
        val words = (17..30).map { CoolixEncoder.stateWord(AcState(power = true, tempC = it)) }
        assertEquals(14, words.toSet().size)
    }

    @Test
    fun coolix_turningOnSendsFullState() {
        val frames = CoolixEncoder.encodeTransition(AcState(power = false), AcState(power = true))
        assertEquals(1, frames.size)
    }

    @Test
    fun coolix_turningOffSendsOneFrame_andOffToOffSendsNothing() {
        assertEquals(1, CoolixEncoder.encodeTransition(AcState(power = true), AcState(power = false)).size)
        assertEquals(0, CoolixEncoder.encodeTransition(AcState(power = false), AcState(power = false, tempC = 20)).size)
    }

    @Test
    fun coolix_swingIsSeparateToggleCommand() {
        val on = AcState(power = true)
        assertEquals(1, CoolixEncoder.encodeTransition(on, on.copy(swing = true)).size)
        assertEquals(0, CoolixEncoder.encodeTransition(on, on).size)
    }

    @Test
    fun acState_roundTripsAndSurvivesCorruptInput() {
        val s = AcState(power = true, mode = AcMode.HEAT, tempC = 27, fan = AcFan.HIGH, swing = true, turbo = false, sleep = true)
        assertEquals(s, AcState.parse(s.serialize()))
        assertEquals(AcState(), AcState.parse("garbage"))
        assertEquals(AcState(), AcState.parse(null))
    }

    // ------------------------------------------------------------------ carrier selection

    @Test
    fun carrier_exactMatchPassesThrough() {
        assertEquals(38_000, ConsumerIrTransmitter.pickCarrier(38_000, listOf(CarrierRange(30_000, 60_000))))
    }

    @Test
    fun carrier_snapsWhenWithinTolerance() {
        assertEquals(38_000, ConsumerIrTransmitter.pickCarrier(37_000, listOf(CarrierRange(38_000, 38_000))))
    }

    @Test
    fun carrier_rejectsWhenHardwareCannotProduceIt() {
        assertNull(ConsumerIrTransmitter.pickCarrier(56_000, listOf(CarrierRange(30_000, 40_000))))
    }

    @Test
    fun carrier_noReportedRangesPassesThrough() {
        assertEquals(36_000, ConsumerIrTransmitter.pickCarrier(36_000, emptyList()))
    }

    // ------------------------------------------------------------------ database + importer

    @Test
    fun bundledDatabase_loadsAndEveryDeviceProfileEncodes() {
        val json = File("src/main/assets/ir_database.json").readText()
        val profiles = BundledProfileLoader.load(json)
        assertTrue(profiles.size >= 10)
        for (p in profiles.filter { !it.isAc }) {
            assertTrue("${p.id} has no commands", p.commands.isNotEmpty())
            assertTrue("${p.id} has no POWER", p.commands.containsKey(ButtonId.POWER))
            for ((button, spec) in p.commands) {
                assertTrue("${p.id}/$button does not encode", IrEncoder.encode(spec) is EncodeResult.Ok)
            }
        }
        val ac = profiles.filter { it.isAc }
        assertTrue(ac.any { it.isSupported })
        assertTrue(ac.any { !it.isSupported && it.unsupportedReason != null })
    }

    @Test
    fun bundledDatabase_idsAreUnique() {
        val profiles = BundledProfileLoader.load(File("src/main/assets/ir_database.json").readText())
        assertEquals(profiles.size, profiles.map { it.id }.toSet().size)
    }

    @Test
    fun flipperImport_parsesParsedAndRawSignals() {
        val text = """
            Filetype: IR signals file
            Version: 1
            #
            name: Power
            type: parsed
            protocol: NEC
            address: 04 00 00 00
            command: 08 00 00 00
            #
            name: Vol_up
            type: parsed
            protocol: Samsung32
            address: 07 00 00 00
            command: 07 00 00 00
            #
            name: Mute
            type: raw
            frequency: 38000
            duty_cycle: 0.330000
            data: 9000 4500 560 560 560 1690
            #
            name: Menu
            type: parsed
            protocol: Kaseikyo
            address: 01 00 00 00
            command: 02 00 00 00
            #
            name: Mystery_button
            type: parsed
            protocol: NEC
            address: 04 00 00 00
            command: 99 00 00 00
        """.trimIndent()
        val r = FlipperIrImporter.parse(text)
        assertEquals(3, r.importedCount)
        assertEquals(0x04, r.commands[ButtonId.POWER]!!.address)
        assertEquals(0x08, r.commands[ButtonId.POWER]!!.command)
        assertEquals(IrProtocol.SAMSUNG32, r.commands[ButtonId.VOL_UP]!!.protocol)
        assertEquals(6, r.commands[ButtonId.MUTE]!!.raw!!.size)
        assertEquals(listOf("Mystery_button"), r.skippedUnknownButton)
        assertTrue(r.skippedUnsupportedProtocol.contains("Kaseikyo"))
    }

    @Test
    fun flipperImport_buttonNameMapping() {
        assertEquals(ButtonId.VOL_UP, FlipperIrImporter.mapButtonName("Vol_up"))
        assertEquals(ButtonId.CH_DOWN, FlipperIrImporter.mapButtonName("Ch_prev"))
        assertEquals(ButtonId.NUM_5, FlipperIrImporter.mapButtonName("5"))
        assertEquals(ButtonId.NUM_7, FlipperIrImporter.mapButtonName("Num_7"))
        assertNull(FlipperIrImporter.mapButtonName("Totally_unknown"))
    }
}
