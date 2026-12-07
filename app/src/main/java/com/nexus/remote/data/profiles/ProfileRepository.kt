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
import kotlinx.coroutines.withContext
import java.util.UUID

/** Single access point for IR profiles: the bundled offline database plus the user's own profiles. */
class ProfileRepository(
    private val context: Context,
    private val dao: UserProfileDao
) {
    private val bundled: List<IrProfile> by lazy {
        try {
            val json = context.assets.open("ir_database.json").bufferedReader().use { it.readText() }
            BundledProfileLoader.load(json)
        } catch (e: Exception) {
            emptyList() // The app keeps working (custom profiles, imports) even if the asset is damaged.
        }
    }

    fun observeAll(): Flow<List<IrProfile>> =
        dao.observeAll().map { rows -> bundled + rows.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    suspend fun find(id: String): IrProfile? = withContext(Dispatchers.IO) {
        bundled.firstOrNull { it.id == id } ?: dao.get(id)?.toDomain()
    }

    suspend fun saveUserProfile(profile: IrProfile) = withContext(Dispatchers.IO) {
        dao.upsert(profile.toEntity())
    }

    suspend fun deleteUserProfile(id: String): Boolean = withContext(Dispatchers.IO) {
        val row = dao.get(id) ?: return@withContext false
        if (dao.remotesUsing(id) > 0) return@withContext false
        dao.delete(row)
        true
    }

    /** Parses a Flipper-IRDB file and stores it as a new profile. */
    suspend fun importFlipperFile(
        text: String,
        category: DeviceCategory,
        brand: String,
        name: String
    ): ImportOutcome = withContext(Dispatchers.IO) {
        val result = FlipperIrImporter.parse(text)
        if (result.importedCount == 0) {
            return@withContext ImportOutcome.Failure(
                "No usable commands were found. The file may use protocols this version cannot encode" +
                    (if (result.skippedUnsupportedProtocol.isNotEmpty()) " (${result.skippedUnsupportedProtocol.joinToString()})." else ".")
            )
        }
        val profile = IrProfile(
            id = "user_" + UUID.randomUUID().toString().take(8),
            category = category,
            brand = brand.ifBlank { "Imported" },
            name = name.ifBlank { "${brand.ifBlank { "Imported" }} ${category.label}" },
            protocolName = "IMPORTED",
            models = emptyList(),
            confidence = Confidence.UNKNOWN,
            commands = result.commands,
            source = ProfileSource.IMPORTED
        )
        dao.upsert(profile.toEntity())
        ImportOutcome.Success(profile, result.importedCount, result.skippedUnknownButton.size, result.skippedUnsupportedProtocol)
    }
}

sealed interface ImportOutcome {
    data class Success(
        val profile: IrProfile,
        val imported: Int,
        val skippedUnknownButtons: Int,
        val unsupportedProtocols: List<String>
    ) : ImportOutcome

    data class Failure(val message: String) : ImportOutcome
}

private fun UserProfileEntity.toDomain(): IrProfile {
    val commandMap = LinkedHashMap<ButtonId, IrCommandSpec>()
    for (line in commands.lineSequence()) {
        val idx = line.indexOf('=')
        if (idx <= 0) continue
        val button = ButtonId.fromName(line.substring(0, idx)) ?: continue
        val spec = IrCommandSpec.parse(line.substring(idx + 1)) ?: continue
        commandMap[button] = spec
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
    commands = commands.entries.joinToString("\n") { (button, spec) -> "${button.name}=${spec.serialize()}" },
    source = if (source == ProfileSource.CUSTOM) "CUSTOM" else "IMPORTED"
)
