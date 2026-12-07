package com.nexus.remote.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RemoteEntity::class, UserProfileEntity::class], version = 1, exportSchema = true)
abstract class NexusDatabase : RoomDatabase() {
    abstract fun remoteDao(): RemoteDao
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        fun create(context: Context): NexusDatabase =
            Room.databaseBuilder(context.applicationContext, NexusDatabase::class.java, "nexus_remote.db").build()
    }
}
