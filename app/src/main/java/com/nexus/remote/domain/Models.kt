package com.nexus.remote.domain

import com.nexus.remote.ir.protocol.AcProtocolEncoder
import com.nexus.remote.ir.protocol.AcProtocols
import com.nexus.remote.ir.protocol.IrCommandSpec

enum class DeviceCategory(val dbId: String, val label: String) {
    TV("TV", "TV"),
    AC("AC", "Air Conditioner"),
    SATELLITE("SATELLITE", "Satellite Receiver"),
    TV_BOX("TV_BOX", "Android TV Box"),
    PROJECTOR("PROJECTOR", "Projector"),
    AUDIO("AUDIO", "Audio System"),
    DVD("DVD", "DVD Player"),
    FAN("FAN", "Fan"),
    OTHER("OTHER", "Other Devices");

    companion object {
        fun fromDbId(id: String?): DeviceCategory =
            values().firstOrNull { it.dbId.equals(id?.trim(), ignoreCase = true) } ?: OTHER
    }
}

/** Every logical button a remote layout can show. Profiles map these to real IR commands. */
enum class ButtonId(val label: String) {
    POWER("Power"), SOURCE("Input"), SETTINGS("Settings"), MUTE("Mute"),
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
    FAN_SPEED("Speed"), FAN_OSC("Swing"), FAN_TIMER("Timer"), FAN_MODE("Mode"), LIGHT("Light"), FAN_SPEED_UP("Speed +"), FAN_SPEED_DOWN("Speed -");

    companion object {
        fun fromName(name: String): ButtonId? = values().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

        fun digit(d: Int): ButtonId = values().first { it.name == "NUM_$d" }
    }
}

enum class Confidence(val label: String) {
    HIGH("Verified table"), MEDIUM("Partial / verify on device"), UNKNOWN("Imported / unverified")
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
    val commands: Map<ButtonId, IrCommandSpec>,
    val source: ProfileSource
) {
    val isAc: Boolean get() = category == DeviceCategory.AC

    val acEncoder: AcProtocolEncoder? get() = if (isAc) AcProtocols.get(protocolName) else null

    /** True when this build can really transmit something for this profile. */
    val isSupported: Boolean get() = if (isAc) acEncoder != null else commands.isNotEmpty()

    /** Clear explanation shown instead of a fake remote when the profile cannot be used. */
    val unsupportedReason: String?
        get() = when {
            isSupported -> null
            isAc -> {
                val family = AcProtocols.knownUnsupported[protocolName.uppercase()] ?: protocolName
                "$brand air conditioners use the $family protocol, which this version of NEXUS REMOTE cannot encode yet. " +
                    "Showing a remote for it would send nothing useful, so it is not offered."
            }
            else -> "This profile contains no usable IR commands."
        }
}
