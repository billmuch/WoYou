package com.neal.suping.engine

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.dataStore by preferencesDataStore(
    name = "suping",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class SettingsRepository(private val context: Context) {

    /** 读取流:偏好文件损坏(IOException)时降级为空偏好,HOME 进程不致崩溃循环。 */
    private val reads = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) }

    private object Keys {
        val DOCK = stringPreferencesKey("dock_slots")
        val QUEUE = stringPreferencesKey("wallpaper_queue")
        val CURRENT_ID = stringPreferencesKey("wallpaper_current_id")
    }

    suspend fun loadDock(): List<String>? =
        reads.first()[Keys.DOCK]?.let { DockSlots.parse(it) }

    suspend fun saveDock(slots: List<String>) {
        context.dataStore.edit { it[Keys.DOCK] = DockSlots.serialize(slots) }
    }

    suspend fun loadQueue(): List<String> =
        reads.first()[Keys.QUEUE]
            ?.split(',')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    suspend fun loadCurrentId(): String? =
        reads.first()[Keys.CURRENT_ID]

    // 不变量:包名与画作 id 均不含逗号,故逗号拼接无损
    suspend fun saveRotation(remaining: List<String>, currentId: String) {
        context.dataStore.edit {
            it[Keys.QUEUE] = remaining.joinToString(",")
            it[Keys.CURRENT_ID] = currentId
        }
    }

    /** 手动浏览换图:只更新当前 id,不扰动轮换队列。 */
    suspend fun saveCurrentId(currentId: String) {
        context.dataStore.edit { it[Keys.CURRENT_ID] = currentId }
    }
}
