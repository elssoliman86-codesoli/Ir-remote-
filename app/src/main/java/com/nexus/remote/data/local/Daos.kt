package com.nexus.remote.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RemoteDao {
    @Query("SELECT * FROM remotes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RemoteEntity>>

    @Query("SELECT * FROM remotes WHERE id = :id")
    fun observe(id: Long): Flow<RemoteEntity?>

    @Query("SELECT * FROM remotes WHERE id = :id")
    suspend fun get(id: Long): RemoteEntity?

    @Insert
    suspend fun insert(remote: RemoteEntity): Long

    @Update
    suspend fun update(remote: RemoteEntity)

    @Query("DELETE FROM remotes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE remotes SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE remotes SET lastUsedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("UPDATE remotes SET acState = :state WHERE id = :id")
    suspend fun saveAcState(id: Long, state: String)

    @Query("UPDATE remotes SET profileId = :profileId WHERE id = :id")
    suspend fun setProfile(id: Long, profileId: String)

    @Query("UPDATE remotes SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE remotes SET theme = :theme, buttonScale = :scale, layout = :layout WHERE id = :id")
    suspend fun saveLook(id: Long, theme: String, scale: Float, layout: String)
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles ORDER BY brand, name")
    fun observeAll(): Flow<List<UserProfileEntity>>

    @Query("SELECT * FROM user_profiles WHERE id = :id")
    suspend fun get(id: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Delete
    suspend fun delete(profile: UserProfileEntity)

    @Query("SELECT COUNT(*) FROM remotes WHERE profileId = :profileId")
    suspend fun remotesUsing(profileId: String): Int
}
