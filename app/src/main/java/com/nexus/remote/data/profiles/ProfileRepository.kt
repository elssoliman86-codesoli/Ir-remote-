package com.nexus.remote.data.profiles

import android.content.Context
import com.nexus.remote.data.local.UserProfileDao
import com.nexus.remote.data.local.UserProfileEntity
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.Confidence
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.domain.IrProfile
import com.nexus.remote.domain.ProfileSource
import com.nexus.remote.ir.protocol.IrCommandSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Single access point for IR profiles: the bundled offline database (loaded one category at a time and cached),
 * built-in algorithmic profiles, and the user's own profiles.
 */
class ProfileRepository(
    private val context: Context,
    private val dao: UserProfileDao
) {
    private val cache = HashMap<DeviceCategory, List<IrProfile>>()
    private val lock = Mutex()

    /** Bundled + built-in profiles of one category. Parsed once, then served from memory. */
    suspend fun bundled(category: DeviceCategory): List<IrProfile> = lock.withLock {
        cache[category] ?: withContext(Dispatchers.IO) {
            val fromAssets = try {
                val text = context.assets.open("db/${category.dbId}.txt").bufferedReader().use { it.readText() }
                BundledProfileLoader.parse(text, category)
            } catch (e: Exception) {
                emptyList() // A damaged asset must never take the app down; custom profiles and imports still work.
            }
            (BuiltInProfiles.forCategory(category) + fromAssets).also { cache[category] = it }
        }
    }

    /** All profiles of a category: user-made ones first, then bundled ones. */
    fun observeCategory(category: DeviceCategory): Flow<List<IrProfile>> =
        dao.observeAll().map { rows ->
            val mine = rows.filter { it.category.equals(category.dbId, true) }.map { it.toDomain() }
            mine + bundled(category)
        }.flowOn(Dispatchers.IO)

    suspend fun find(id: String): IrProfile? = withContext(Dispatchers.IO) {
        BuiltInProfiles.find(id)
            ?: dao.get(id)?.toDomain()
            ?: categoryOfId(id)?.let { cat -> bundled(cat).firstOrNull { it.id == id } }
    }

    suspend fun saveUserProfile(profile: IrProfile) = withContext(Dispatchers.IO) { dao.upsert(profile.toEntity()) }

    suspend fun deleteUserProfile(id: String): Boolean = withContext(Dispatchers.IO) {
        val row = dao.get(id) ?: return@withContext false
        if (dao.remotesUsing(id) > 0) return@withContext false
        dao.delete(row)
        true
    }

    /** Parses a Flipper-IRDB file and stores it as a new profile. */
    suspend fun importFlipperFile(text: String, category: DeviceCategory, brand: String, name: String): ImportOutcome =
        withContext(Dispatchers.IO) {
            val result = FlipperIrImporter.parse(text)
            if (result.importedCount == 0) {
                return@withContext ImportOutcome.Failure(
                    "No usable commands were found. The file may use protocols this version cannot encode" +
                        (if (result.skippedUnsupportedProtocol.isNotEmpty()) " (${result.skippedUnsupportedProtocol.joinToString()})." else ".")
                )
            }
            val b = brand.ifBlank { "Imported" }
            val profile = IrProfile(
                id = "user_" + UUID.randomUUID().toString().take(8),
                category = category,
                brand = b,
                name = name.ifBlank { "$b ${category.label}" },
                protocolName = "IMPORTED",
                models = emptyList(),
                confidence = Confidence.UNKNOWN,
                commands = result.commands,
                extras = result.extras,
                source = ProfileSource.IMPORTED
            )
            dao.upsert(profile.toEntity())
            ImportOutcome.Success(profile, result.importedCount, result.skippedUnsupportedProtocol)
        }

    companion object {
        /** Bundled profile ids look like "tv_box_3fa9c1d2": everything before the last underscore names the category file. */
        fun categoryOfId(id: String): DeviceCategory? {
            val prefix = id.substringBeforeLast('_', "")
            return DeviceCategory.values().firstOrNull { it.dbId.equals(prefix, true) }
        }
    }
}

sealed interface ImportOutcome {
    data class Success(val profile: IrProfile, val imported: Int, val unsupportedProtocols: List<String>) : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

private fun UserProfileEntity.toDomain(): IrProfile {
    val commandMap = LinkedHashMap<ButtonId, IrCommandSpec>()
    val extraMap = LinkedHashMap<String, IrCommandSpec>()
    for (line in commands.lineSequence()) {
        val idx = line.indexOf('=')
        if (idx <= 0) continue
        val key = line.substring(0, idx)
        val spec = IrCommandSpec.parse(line.substring(idx + 1)) ?: continue
        if (key.startsWith("X:")) {
            extraMap[key.removePrefix("X:")] = spec
        } else {
            val button = ButtonId.fromName(key) ?: continue
            commandMap[button] = spec
        }
    }
    return IrProfile(
        id = id,
        category = DeviceCategory.fromDbId(category),
        brand = brand,
        name = name,
        protocolName = protocol,
        models = models.split("|").filter { it.isNotBlank() },
        confidence = Confidence.UNKNOWN,
        commands = commandMap,
        extras = extraMap,
        source = if (source == "CUSTOM") ProfileSource.CUSTOM else ProfileSource.IMPORTED
    )
}

private fun IrProfile.toEntity() = UserProfileEntity(
    id = id,
    category = category.dbId,
    brand = brand,
    name = name,
    protocol = protocolName,
    models = models.joinToString("|"),
    commands = buildString {
        for ((button, spec) in commands) append(button.name).append('=').append(spec.serialize()).append('\n')
        for ((label, spec) in extras) append("X:").append(label).append('=').append(spec.serialize()).append('\n')
    },
    source = if (source == ProfileSource.CUSTOM) "CUSTOM" else "IMPORTED"
)
