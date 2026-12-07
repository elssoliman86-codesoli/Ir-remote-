package com.nexus.remote.data.profiles

import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.Confidence
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.domain.ProfileSource
import com.nexus.remote.ir.protocol.IrCommandSpec
import com.nexus.remote.ir.protocol.IrProtocol
import org.json.JSONObject

/** Reads the offline code database bundled in assets/ir_database.json. */
object BundledProfileLoader {

    fun load(json: String): List<IrProfile> {
        val profiles = ArrayList<IrProfile>()
        val array = JSONObject(json).getJSONArray("profiles")
        for (i in 0 until array.length()) {
            val parsed = try {
                parseProfile(array.getJSONObject(i))
            } catch (e: Exception) {
                null // A malformed entry must never take the whole database down.
            }
            if (parsed != null) profiles.add(parsed)
        }
        return profiles
    }

    private fun parseHex(text: String): Int = text.trim().removePrefix("0x").removePrefix("0X").toInt(16)

    private fun parseProfile(o: JSONObject): IrProfile {
        val category = DeviceCategory.fromDbId(o.getString("category"))
        val protocolName = o.getString("protocol")
        val protocol = IrProtocol.parse(protocolName)
        val address = parseHex(o.optString("address", "0x00"))
        val bits = o.optInt("bits", 12)

        val commands = LinkedHashMap<ButtonId, IrCommandSpec>()
        val commandJson = o.optJSONObject("commands")
        if (commandJson != null && protocol != null) {
            val keys = commandJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val button = ButtonId.fromName(key) ?: continue
                commands[button] = IrCommandSpec(
                    protocol = protocol,
                    address = address,
                    command = parseHex(commandJson.getString(key)),
                    bits = bits
                )
            }
        }

        val models = ArrayList<String>()
        val modelArray = o.optJSONArray("models")
        if (modelArray != null) for (i in 0 until modelArray.length()) models.add(modelArray.getString(i))

        val confidence = when (o.optString("confidence", "").lowercase()) {
            "high" -> Confidence.HIGH
            "medium" -> Confidence.MEDIUM
            else -> Confidence.UNKNOWN
        }

        return IrProfile(
            id = o.getString("id"),
            category = category,
            brand = o.getString("brand"),
            name = o.getString("name"),
            protocolName = protocolName,
            models = models,
            confidence = confidence,
            commands = commands,
            source = ProfileSource.BUNDLED
        )
    }
}
