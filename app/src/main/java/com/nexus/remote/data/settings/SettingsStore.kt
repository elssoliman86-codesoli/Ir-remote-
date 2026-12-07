package com.nexus.remote.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(
    val haptics: Boolean = true,
    val holdToRepeat: Boolean = true,
    val keepScreenOn: Boolean = false
)

private val Context.dataStore by preferencesDataStore(name = "nexus_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val HAPTICS = booleanPreferencesKey("haptics")
        val HOLD_REPEAT = booleanPreferencesKey("hold_repeat")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    private fun Preferences.toSettings() = AppSettings(
        haptics = this[Keys.HAPTICS] ?: true,
        holdToRepeat = this[Keys.HOLD_REPEAT] ?: true,
        keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: false
    )

    suspend fun setHaptics(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTICS] = enabled }
    suspend fun setHoldToRepeat(enabled: Boolean) = context.dataStore.edit { it[Keys.HOLD_REPEAT] = enabled }
    suspend fun setKeepScreenOn(enabled: Boolean) = context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
}
