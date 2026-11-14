package com.neal.suping.engine

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "suping")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DOCK = stringPreferencesKey("dock_slots")
        val QUEUE = stringPreferencesKey("wallpaper_queue")
        val CURRENT_ID = stringPreferencesKey("wallpaper_current_id")
    }

    suspend fun loadDock(): List<String>? =
        context.dataStore.data.first()[Keys.DOCK]?.let { DockSlots.parse(it) }

    suspend fun saveDock(slots: List<String>) {
        context.dataStore.edit { it[Keys.DOCK] = DockSlots.serialize(slots) }
    }

    suspend fun loadQueue(): List<String> =
        context.dataStore.data.first()[Keys.QUEUE]
            ?.split(',')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    suspend fun loadCurrentId(): String? =
        context.dataStore.data.first()[Keys.CURRENT_ID]

    suspend fun saveRotation(remaining: List<String>, currentId: String) {
        context.dataStore.edit {
            it[Keys.QUEUE] = remaining.joinToString(",")
            it[Keys.CURRENT_ID] = currentId
        }
    }
}
