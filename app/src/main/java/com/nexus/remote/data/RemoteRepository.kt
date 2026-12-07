package com.nexus.remote.data

import com.nexus.remote.data.local.RemoteDao
import com.nexus.remote.data.local.RemoteEntity
import kotlinx.coroutines.flow.Flow

/** Persistence for the remotes the user saved. Everything is local; no account, no cloud. */
class RemoteRepository(private val dao: RemoteDao) {
    fun observeAll(): Flow<List<RemoteEntity>> = dao.observeAll()
    fun observe(id: Long): Flow<RemoteEntity?> = dao.observe(id)
    suspend fun get(id: Long): RemoteEntity? = dao.get(id)

    suspend fun add(remote: RemoteEntity): Long = dao.insert(remote)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim().ifEmpty { "Remote" })
    suspend fun setProfile(id: Long, profileId: String) = dao.setProfile(id, profileId)
    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)
    suspend fun markUsed(id: Long) = dao.touch(id, System.currentTimeMillis())
    suspend fun saveAcState(id: Long, serialized: String) = dao.saveAcState(id, serialized)
    suspend fun saveLook(id: Long, theme: String, scale: Float, layout: String) = dao.saveLook(id, theme, scale, layout)
}
