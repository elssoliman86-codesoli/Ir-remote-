package com.nexus.remote

import android.content.Context
import com.nexus.remote.data.RemoteRepository
import com.nexus.remote.data.local.NexusDatabase
import com.nexus.remote.data.profiles.ProfileRepository
import com.nexus.remote.data.settings.SettingsStore
import com.nexus.remote.domain.IrController
import com.nexus.remote.ir.hardware.ConsumerIrTransmitter
import com.nexus.remote.ir.hardware.IrTransmitter

/** Hand-rolled dependency container: the app is small and has no need for a DI framework. */
class AppContainer(context: Context) {
    private val database: NexusDatabase = NexusDatabase.create(context)

    val settings = SettingsStore(context)
    val transmitter: IrTransmitter = ConsumerIrTransmitter(context)
    val irController = IrController(transmitter)
    val remotes = RemoteRepository(database.remoteDao())
    val profiles = ProfileRepository(context, database.userProfileDao())
}
