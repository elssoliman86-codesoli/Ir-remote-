package com.nexus.remote.domain

import com.nexus.remote.ir.protocol.AcProtocolEncoder
import com.nexus.remote.ir.protocol.AcProtocols
import com.nexus.remote.ir.protocol.CoolixEncoder
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.TableAcEncoder

enum class DeviceCategory(val dbId: String, val label: String, val hint: String) {
    TV("TV", "TV", "Smart TV, LED, LCD"),
    AC("AC", "Air Conditioner", "Split, window, portable"),
    SATELLITE("SATELLITE", "Satellite / Cable Box", "Receiver, set-top box, DVB-T"),
    TV_BOX("TV_BOX", "Android TV Box", "Streamers, Apple TV, Roku"),
    PROJECTOR("PROJECTOR", "Projector", "Home and office"),
    SOUNDBAR("SOUNDBAR", "Soundbar", "Soundbars, home theater"),
    AUDIO("AUDIO", "Audio / AV Receiver", "Receivers, speakers, CD, car"),
    DVD("DVD", "DVD / Blu-ray / VCR", "Disc and tape players"),
    CONSOLE("CONSOLE", "Game Console", "Console media remotes"),
    FAN("FAN", "Fan", "Stand, ceiling, tower"),
    AIR("AIR", "Heater / Air Purifier", "Heaters, humidifiers, purifiers"),
    LIGHT("LIGHT", "LED / Lights", "LED strips, bulbs, dimmers"),
    DISPLAY("DISPLAY", "Monitor / Display", "Monitors, signage, frames"),
    CAMERA("CAMERA", "Camera / CCTV", "Cameras, DVRs"),
    COMPUTER("COMPUTER", "Computer / KVM", "PCs, KVM, converters"),
    CLEANER("CLEANER", "Vacuum / Cleaner", "Robot vacuum, window cleaner"),
    OTHER("OTHER", "Other Devices", "Anything else");

    companion object {
        fun fromDbId(id: String?): DeviceCategory =
            values().firstOrNull { it.dbId.equals(id?.trim(), ignoreCase = true) } ?: OTHER
    }
}

/** Every logical button a remote layout can place. Profiles map these to real IR commands. */
enum class ButtonId(val label: String) {
    POWER("Power"), POWER_ON("Power on"), POWER_OFF("Power off"),
    SOURCE("Input"), SETTINGS("Settings"), MUTE("Mute"),
    UP("Up"), DOWN("Down"), LEFT("Left"), RIGHT("Right"), OK("OK"),
    BACK("Back"), HOME("Home"), MENU("Menu"), EXIT("Exit"), INFO("Info"), GUIDE("Guide"),
    VOL_UP("Vol +"), VOL_DOWN("Vol -"), CH_UP("Ch +"), CH_DOWN("Ch -"),
    NUM_0("0"), NUM_1("1"), NUM_2("2"), NUM_3("3"), NUM_4("4"),
    NUM_5("5"), NUM_6("6"), NUM_7("7"), NUM_8("8"), NUM_9("9"),
    PLAY("Play"), PAUSE("Pause"), STOP("Stop"), REWIND("Rewind"), FORWARD("Forward"),
    NEXT("Next"), PREV("Previous"), RECORD("Record"), EJECT("Eject"),
    RED("Red"), GREEN("Green"), YELLOW("Yellow"), BLUE("Blue"),
    FAV("Fav"), TEXT("Text"), SUBTITLE("Subtitle"), AUDIO_TRACK("Audio"), TITLE("Title"),
    ZOOM_IN("Zoom +"), ZOOM_OUT("Zoom -"), FREEZE("Freeze"), KEYSTONE_UP("Keystone +"), KEYSTONE_DOWN("Keystone -"),
    BASS_UP("Bass +"), BASS_DOWN("Bass -"), TREBLE_UP("Treble +"), TREBLE_DOWN("Treble -"),
    SURROUND("Surround"), EQ("EQ"), INPUT_AUX("Aux"), INPUT_BT("Bluetooth"), INPUT_OPTICAL("Optical"),
    FAN_SPEED("Speed"), FAN_OSC("Swing"), FAN_TIMER("Timer"), FAN_MODE("Mode"), LIGHT("Light"),
    FAN_SPEED_UP("Speed +"), FAN_SPEED_DOWN("Speed -"),
    TEMP_UP("Temp +"), TEMP_DOWN("Temp -"),
    AC_MODE("Mode"), AC_FAN("Fan"), AC_SWING("Swing"), AC_TIMER("Timer"), AC_SLEEP("Sleep"), AC_TURBO("Turbo");

    companion object {
        private val byName: Map<String, ButtonId> = values().associateBy { it.name.lowercase() }

        fun fromName(name: String): ButtonId? = byName[name.trim().lowercase()]

        fun digit(d: Int): ButtonId = values().first { it.name == "NUM_$d" }
    }
}

/** How widely a code family is confirmed. Derived from how many independent remotes share it in the community database. */
enum class Confidence(val label: String) {
    HIGH("Seen on 3+ remotes"), MEDIUM("Seen on 2 remotes"), UNKNOWN("Single community capture");

    companion object {
        fun fromCount(count: Int) = when {
            count >= 3 -> HIGH
            count == 2 -> MEDIUM
            else -> UNKNOWN
        }
    }
}

enum class ProfileSource { BUNDLED, IMPORTED, CUSTOM }

/** A set of IR codes for one family of devices. */
data class IrProfile(
    val id: String,
    val category: DeviceCategory,
    val brand: String,
    val name: String,
    val protocolName: String,
    val models: List<String>,
    val confidence: Confidence,
    /** Buttons the app knows how to place on a layout. */
    val commands: Map<ButtonId, IrCommandSpec>,
    /** Any other buttons, shown under their original name. */
    val extras: Map<String, IrCommandSpec> = emptyMap(),
    val source: ProfileSource,
    /** How many source remotes share this code family (used to order candidates). */
    val popularity: Int = 1
) {
    val isAc: Boolean get() = category == DeviceCategory.AC

    /** State-based air conditioner support (full-state protocols). Null for button-style remotes. */
    val acEncoder: AcProtocolEncoder? by lazy {
        if (!isAc) null
        else AcProtocols.get(protocolName) ?: TableAcEncoder.from(this)
    }

    /** True when this build can really transmit something for this profile. */
    val isSupported: Boolean
        get() = when {
            isAc && protocolName.equals(CoolixEncoder.id, ignoreCase = true) -> true
            else -> commands.isNotEmpty() || extras.isNotEmpty()
        }

    /** The code used by the wizard to test a profile: power, then any other button. */
    val testSpec: IrCommandSpec?
        get() = commands[ButtonId.POWER] ?: commands[ButtonId.POWER_ON] ?: commands[ButtonId.MUTE]
            ?: commands.values.firstOrNull() ?: extras.values.firstOrNull()

    /** Identifies a code family; profiles with the same signature behave identically for the power key. */
    val signature: String get() = testSpec?.serialize() ?: id

    /** Clear explanation shown instead of a fake remote when the profile cannot be used. */
    val unsupportedReason: String?
        get() = if (isSupported) null else "This profile contains no usable IR commands."
}
