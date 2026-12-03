package me.rerere.rikkahub.data.datastore.migration

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.utils.JsonInstant

/**
 * v5(2026-12-03,用户拍板):消息下方用量统计(模型/token/速度/耗时)存量默认关。
 * 以前 showFooterModelInfo 默认开、只挡模型名,token/速度由全局 showTokenUsage 控制,
 * 实机上这一块占三行,聊天看着不像小手机。本迁移把全部存量助手置 false,
 * 想看的助手在助手设置里手动打开;关掉时整行完全不渲染、不占位置。
 */
class PreferenceStoreV5Migration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val version = currentData[SettingsStore.VERSION]
        return version == null || version < 5
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        val assistants = runCatching<JsonArray> {
            JsonInstant.parseToJsonElement(prefs[SettingsStore.ASSISTANTS] ?: "[]").jsonArray
        }.getOrElse { JsonArray(emptyList()) }
        val migrated = JsonArray(assistants.map { el ->
            (el as? JsonObject)
                ?.let { JsonObject(it.toMap() + ("showFooterModelInfo" to JsonPrimitive(false))) }
                ?: el
        })
        prefs[SettingsStore.ASSISTANTS] = JsonInstant.encodeToString(migrated)
        prefs[SettingsStore.VERSION] = 5
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() {}
}
