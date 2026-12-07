package com.nexus.remote.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A remote the user saved: one physical device paired with an IR profile. */
@Entity(tableName = "remotes")
data class RemoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val brand: String,
    val model: String,
    val profileId: String,
    val theme: String = "NEXUS",
    /** 0.85 / 1.0 / 1.15 button scale chosen in customization. */
    val buttonScale: Float = 1f,
    /** "FULL" shows every section, "COMPACT" hides the number pad / extras behind a toggle. */
    val layout: String = "FULL",
    val favorite: Boolean = false,
    val lastUsedAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** Serialized AcState for air conditioners (the app tracks state because AC remotes send full state). */
    val acState: String? = null
)

/** IR profiles created by the user: imported from a Flipper .ir file, or built by hand. */
@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val category: String,
    val brand: String,
    val name: String,
    val protocol: String,
    /** Pipe-separated model names. */
    val models: String,
    /** One `BUTTON=serialized command` per line, in display order. */
    val commands: String,
    /** IMPORTED or CUSTOM. */
    val source: String
)
