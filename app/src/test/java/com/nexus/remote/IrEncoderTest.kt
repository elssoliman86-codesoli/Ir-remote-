package com.nexus.remote

import com.nexus.remote.data.profiles.BundledProfileLoader
import com.nexus.remote.data.profiles.FlipperIrImporter
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.Confidence
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.domain.ProfileSource
import com.nexus.remote.ir.protocol.TableAcEncoder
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
        // address 0x07: bits 0..2 are ones (mark 550, space 1650), bit 3 is a zero (space 550)
        assertEquals(550, s.pattern[2])
        assertEquals(1650, s.pattern[3])
        assertEquals(550, s.pattern[3 + 2 * 3])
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
        // does not allow as the first element, so it is dropped: 14 * 1776 - 888.
        assertEquals(14 * 2 * 888L - 888L, s.durationUs)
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
            IrCommandSpec(IrProtocol.NECEXT, 0x1234, 0x0856),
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


    // ------------------------------------------------------------------ more protocols

    /** Reads pulse-distance bits back out of a pattern: bit i is 1 when its space is longer than [oneSpaceAbove]. */
    private fun bits(p: IntArray, count: Int, oneSpaceAbove: Int): List<Int> =
        (0 until count).map { if (p[3 + 2 * it] > oneSpaceAbove) 1 else 0 }

    private fun value(bits: List<Int>): Long = bits.foldIndexed(0L) { i, acc, b -> acc or (b.toLong() shl i) }

    @Test
    fun necExt_sendsSixteenBitAddressAndCommand() {
        val s = encode(IrCommandSpec(IrProtocol.NECEXT, address = 0x7201, command = 0xE11E))
        assertEquals(2 + 64 + 1, s.pattern.size)
        assertEquals(0xE11E7201L, value(bits(s.pattern, 32, 1000)))
    }

    @Test
    fun nec42_has42BitsAndInvertedAddressAndCommand() {
        val s = encode(IrCommandSpec(IrProtocol.NEC42, address = 0x1234, command = 0xA5))
        assertEquals(2 + 84 + 1, s.pattern.size)
        val v = value(bits(s.pattern, 42, 1000))
        assertEquals(0x1234L, v and 0x1FFF)
        assertEquals(0x1234L.inv() and 0x1FFF, (v shr 13) and 0x1FFF)
        assertEquals(0xA5L, ((v shr 26) and 0x3F) or (((v shr 32) and 0x3) shl 6))
        assertEquals(0xA5L.inv() and 0xFF, (v shr 34) and 0xFF)
    }

    @Test
    fun rca_has24BitsWithLongHeader() {
        val s = encode(IrCommandSpec(IrProtocol.RCA, address = 0x0A, command = 0x5C))
        assertEquals(4000, s.pattern[0])
        assertEquals(4000, s.pattern[1])
        assertEquals(2 + 48 + 1, s.pattern.size)
        val v = value(bits(s.pattern, 24, 1500))
        assertEquals(0x0AL, v and 0xF)
        assertEquals(0x5CL, (v shr 4) and 0xFF)
        assertEquals(0x0AL.inv() and 0xF, (v shr 12) and 0xF)
        assertEquals(0x5CL.inv() and 0xFF, (v shr 16) and 0xFF)
    }

    @Test
    fun pioneer_sendsTheFrameTwiceAt40kHz() {
        val s = encode(IrCommandSpec(IrProtocol.PIONEER, address = 0x0A, command = 0x1C))
        assertEquals(40_000, s.carrierHz)
        assertEquals(8500, s.pattern[0])
        val frameLength = 2 + 33 * 2 + 1                 // header + 33 bits + stop mark
        assertEquals(2 * frameLength + 1, s.pattern.size) // two frames and the gap between them
        assertEquals(26_000, s.pattern[frameLength])
        assertEquals(8500, s.pattern[frameLength + 1])
    }

    @Test
    fun kaseikyo_has48BitsAndConsistentChecksums() {
        // Panasonic-style: vendor 0x4004, genre1 0x0, genre2 0x8, id 0, command 0x3D
        val address = (0 shl 24) or (0x4004 shl 8) or (0x0 shl 4) or 0x8
        val s = encode(IrCommandSpec(IrProtocol.KASEIKYO, address = address, command = 0x3D))
        assertEquals(38_000, s.carrierHz)
        assertEquals(3456, s.pattern[0])
        assertEquals(1728, s.pattern[1])
        assertEquals(2 + 96 + 1, s.pattern.size)
        val v = value(bits(s.pattern, 48, 864))
        val b = (0 until 6).map { ((v shr (8 * it)) and 0xFF).toInt() }
        assertEquals(0x04, b[0])                              // vendor low byte
        assertEquals(0x40, b[1])                              // vendor high byte
        assertEquals(((b[0] xor b[1]) and 0xF) xor ((b[0] xor b[1]) shr 4), b[2] and 0xF)   // vendor parity
        assertEquals(0x8, b[3] and 0xF)                       // genre2
        assertEquals(0x3D and 0xF, b[3] shr 4)                // command low nibble
        assertEquals(0x3D shr 4, b[4] and 0x3F)               // command high bits
        assertEquals((b[2] xor b[3] xor b[4]) and 0xFF, b[5]) // overall checksum
    }

    @Test
    fun rc5x_secondStartBitIsAlwaysZero() {
        val a = encode(IrCommandSpec(IrProtocol.RC5X, address = 5, command = 20))
        val b = encode(IrCommandSpec(IrProtocol.RC5, address = 5, command = 20))
        // RC5 sends the inverted command bit 6 as the second start bit (1 for commands below 64); RC5X always sends 0.
        assertTrue(!a.pattern.contentEquals(b.pattern))
    }

    @Test
    fun everyProtocolEncodesToPositiveAlternatingPattern() {
        val specs = listOf(
            IrCommandSpec(IrProtocol.NEC, 4, 8),
            IrCommandSpec(IrProtocol.NECEXT, 0x7201, 0xE11E),
            IrCommandSpec(IrProtocol.NEC42, 0x1234, 0x56),
            IrCommandSpec(IrProtocol.NEC42EXT, 0x1234, 0x56),
            IrCommandSpec(IrProtocol.SAMSUNG32, 7, 2),
            IrCommandSpec(IrProtocol.SIRC, 1, 0x15, bits = 12),
            IrCommandSpec(IrProtocol.SIRC, 1, 0x15, bits = 15),
            IrCommandSpec(IrProtocol.SIRC, 1, 0x15, bits = 20),
            IrCommandSpec(IrProtocol.RC5, 5, 17),
            IrCommandSpec(IrProtocol.RC5X, 5, 80),
            IrCommandSpec(IrProtocol.RC6, 4, 12),
            IrCommandSpec(IrProtocol.KASEIKYO, 0x400408, 0x3D),
            IrCommandSpec(IrProtocol.RCA, 5, 0x40),
            IrCommandSpec(IrProtocol.PIONEER, 5, 0x40)
        )
        for (spec in specs) {
            val s = encode(spec)
            assertTrue("${spec.protocol} empty", s.pattern.size >= 3)
            assertTrue("${spec.protocol} has non-positive timing", s.pattern.all { it > 0 })
            assertTrue("${spec.protocol} carrier", s.carrierHz in 30_000..60_000)
        }
    }

    // ------------------------------------------------------------------ air conditioner tables

    private fun acProfile(): IrProfile {
        val cool23 = IrCommandSpec(IrProtocol.NEC, 0x10, 0x23)
        val cool24 = IrCommandSpec(IrProtocol.NEC, 0x10, 0x24)
        val heat30 = IrCommandSpec(IrProtocol.NEC, 0x10, 0x30)
        val off = IrCommandSpec(IrProtocol.NEC, 0x10, 0x01)
        return IrProfile(
            id = "ac_test", category = DeviceCategory.AC, brand = "Test", name = "Test AC", protocolName = "DATABASE",
            models = emptyList(), confidence = Confidence.UNKNOWN,
            commands = linkedMapOf(ButtonId.POWER_OFF to off),
            extras = linkedMapOf("Cool_23" to cool23, "Cool_24" to cool24, "Heat_30" to heat30),
            source = ProfileSource.BUNDLED
        )
    }

    @Test
    fun tableAc_buildsFromStateLabels() {
        val enc = TableAcEncoder.from(acProfile())
        assertNotNull(enc)
        assertEquals(23, enc!!.capabilities.minTemp)
        assertEquals(30, enc.capabilities.maxTemp)
        assertTrue(TableAcEncoder.isStateLabel("Cool_23"))
        assertTrue(!TableAcEncoder.isStateLabel("Swing"))
    }

    @Test
    fun tableAc_sendsTheCapturedStateAndRefusesUnknownOnes() {
        val enc = TableAcEncoder.from(acProfile())!!
        val off = AcState(power = false)
        val on = AcState(power = true, mode = AcMode.COOL, tempC = 23)
        assertEquals(1, enc.encodeTransition(off, on).size)
        assertNull(enc.unsupportedReason(on))
        // No Cool_26 was captured: the encoder must say so instead of sending something else.
        assertNotNull(enc.unsupportedReason(on.copy(tempC = 26)))
        // Off uses the captured Off code.
        assertEquals(1, enc.encodeTransition(on, off).size)
    }

    @Test
    fun tableAc_profileWithoutStateLabelsIsNotTableBased() {
        val plain = acProfile().copy(extras = linkedMapOf("Swing" to IrCommandSpec(IrProtocol.NEC, 1, 2)))
        assertNull(TableAcEncoder.from(plain))
    }

    // ------------------------------------------------------------------ bundled database

    private fun dbDir() = File("src/main/assets/db")

    private fun load(category: DeviceCategory): List<IrProfile> =
        BundledProfileLoader.parse(File(dbDir(), "${category.dbId}.txt").readText(), category)

    @Test
    fun bundledDatabase_everyCategoryHasBrandsAndUniqueIds() {
        for (category in DeviceCategory.values()) {
            val file = File(dbDir(), "${category.dbId}.txt")
            assertTrue("missing ${file.path}", file.isFile)
            val profiles = load(category)
            assertTrue("$category has no profiles", profiles.isNotEmpty())
            assertEquals("$category ids not unique", profiles.size, profiles.map { it.id }.toSet().size)
            assertTrue("$category needs several brands", profiles.map { it.brand }.toSet().size >= 3)
        }
    }

    @Test
    fun bundledDatabase_isLarge() {
        val total = DeviceCategory.values().sumOf { load(it).size }
        assertTrue("only $total profiles", total >= 1000)
        assertTrue(load(DeviceCategory.TV).map { it.brand }.toSet().size >= 100)
        assertTrue(DeviceCategory.values().size >= 15)
    }

    @Test
    fun bundledDatabase_arrowKeysOfAProfileComeFromOneRemoteFamily() {
        // Regression: remotes that merely share a power code used to be merged, mixing arrow codes of different models.
        var mixed = 0
        for (category in DeviceCategory.values().filter { it != DeviceCategory.AC }) {
            for (p in load(category)) {
                val arrows = listOf(ButtonId.UP, ButtonId.DOWN, ButtonId.LEFT, ButtonId.RIGHT).map { p.commands[it] }
                if (arrows.any { it == null || it.protocol == IrProtocol.RAW }) continue
                if (arrows.map { it!!.protocol to it.address }.toSet().size > 1) mixed++
            }
        }
        assertTrue("$mixed profiles mix arrow code families", mixed <= 10)
    }

    @Test
    fun bundledDatabase_sameBrandRemotesWithSamePowerCodeStaySeparate() {
        val toshiba = load(DeviceCategory.TV).filter { it.brand.equals("Toshiba", true) }
        val necPower = toshiba.filter { it.commands[ButtonId.POWER]?.serialize() == "NEC;40;12;12" }
        assertTrue("expected several Toshiba families with the same power code", necPower.size >= 3)
        assertTrue(necPower.map { it.commands[ButtonId.LEFT]?.serialize() }.toSet().size >= 3)
    }

    @Test
    fun profileIds_resolveToTheirCategoryFile() {
        assertEquals(DeviceCategory.TV, com.nexus.remote.data.profiles.ProfileRepository.categoryOfId("tv_3a176b43"))
        assertEquals(DeviceCategory.TV_BOX, com.nexus.remote.data.profiles.ProfileRepository.categoryOfId("tv_box_c69748cf"))
        assertEquals(DeviceCategory.LIGHT, com.nexus.remote.data.profiles.ProfileRepository.categoryOfId("light_d429a89f"))
        assertNull(com.nexus.remote.data.profiles.ProfileRepository.categoryOfId("builtin_coolix_a"))
    }

    @Test
    fun bundledDatabase_everyCommandEncodes() {
        val failures = ArrayList<String>()
        for (category in DeviceCategory.values()) {
            for (p in load(category)) {
                for ((button, spec) in p.commands) {
                    if (IrEncoder.encode(spec) !is EncodeResult.Ok) failures.add("${p.id}/$button ${spec.serialize().take(60)}")
                }
                for ((label, spec) in p.extras) {
                    if (IrEncoder.encode(spec) !is EncodeResult.Ok) failures.add("${p.id}/$label ${spec.serialize().take(60)}")
                }
            }
        }
        assertTrue("commands that do not encode (${failures.size}): ${failures.take(10)}", failures.isEmpty())
    }

    @Test
    fun bundledDatabase_nonAcProfilesHaveAPowerCodeOrAnyTestCode() {
        for (category in DeviceCategory.values().filter { it != DeviceCategory.AC }) {
            for (p in load(category)) assertNotNull("${p.id} has nothing to test", p.testSpec)
        }
    }

    @Test
    fun bundledDatabase_televisionsHaveFullRemotes() {
        val tvs = load(DeviceCategory.TV)
        val withVolume = tvs.count { it.commands.containsKey(ButtonId.VOL_UP) && it.commands.containsKey(ButtonId.VOL_DOWN) }
        val withDigits = tvs.count { p -> (0..9).all { p.commands.containsKey(ButtonId.digit(it)) } }
        assertTrue("few TVs with volume: $withVolume", withVolume > tvs.size / 2)
        assertTrue("few TVs with digits: $withDigits", withDigits >= 50)
    }

    @Test
    fun bundledDatabase_toshibaTvHasMoreThanPowerAndVolume() {
        val toshiba = load(DeviceCategory.TV).filter { it.brand.equals("Toshiba", true) }
        assertTrue(toshiba.isNotEmpty())
        assertTrue(toshiba.any { it.commands.size + it.extras.size > 10 })
    }

    @Test
    fun bundledDatabase_airConditionersAreTableOrButtonStyle() {
        val ac = load(DeviceCategory.AC)
        assertTrue(ac.any { TableAcEncoder.from(it) != null })
        assertTrue(ac.all { it.isSupported })
    }

    // ------------------------------------------------------------------ Flipper importer

    @Test
    fun flipperImport_parsesParsedAndRawSignalsAndKeepsUnmappedButtonsAsExtras() {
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
            protocol: Unknownproto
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
        assertEquals(4, r.importedCount)
        assertEquals(0x04, r.commands[ButtonId.POWER]!!.address)
        assertEquals(0x08, r.commands[ButtonId.POWER]!!.command)
        assertEquals(IrProtocol.SAMSUNG32, r.commands[ButtonId.VOL_UP]!!.protocol)
        assertEquals(6, r.commands[ButtonId.MUTE]!!.raw!!.size)
        assertEquals(0x99, r.extras["Mystery button"]!!.command)
        assertTrue(r.skippedUnsupportedProtocol.contains("Unknownproto"))
    }

    @Test
    fun flipperImport_kaseikyoIsNowSupported() {
        val text = """
            name: Power
            type: parsed
            protocol: Kaseikyo
            address: 08 00 04 40
            command: 3D 00 00 00
        """.trimIndent()
        val r = FlipperIrImporter.parse(text)
        assertEquals(1, r.importedCount)
        assertEquals(IrProtocol.KASEIKYO, r.commands[ButtonId.POWER]!!.protocol)
    }

    @Test
    fun flipperImport_buttonNameMapping() {
        assertEquals(ButtonId.VOL_UP, FlipperIrImporter.mapButtonName("Vol_up"))
        assertEquals(ButtonId.NUM_5, FlipperIrImporter.mapButtonName("5"))
        assertNull(FlipperIrImporter.mapButtonName("Totally_unknown"))
    }

    // ------------------------------------------------------------------ confidence

    @Test
    fun confidence_reflectsHowManyRemotesShareACode() {
        assertEquals(Confidence.HIGH, Confidence.fromCount(5))
        assertEquals(Confidence.MEDIUM, Confidence.fromCount(2))
        assertEquals(Confidence.UNKNOWN, Confidence.fromCount(1))
    }
}
