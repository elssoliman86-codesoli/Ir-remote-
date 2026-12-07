package com.nexus.remote

import android.app.Application
import com.nexus.remote.domain.DeviceCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NexusApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Parse the bundled code database in the background so the setup wizard opens instantly.
        appScope.launch {
            DeviceCategory.values().forEach { runCatching { container.profiles.bundled(it) } }
        }
    }
}
