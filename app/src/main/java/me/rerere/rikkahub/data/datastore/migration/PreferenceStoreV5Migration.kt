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
 * v5(2026-12-03,用户拍板):消息下方用量统计存量默认折叠。
 * 以前 showFooterModelInfo 默认开、只挡模型名,token/速度由全局 showTokenUsage 控制,
 * 实机上这一块占三行。本迁移把全部存量助手置 false = 默认只显示一行极简摘要
 * (模型/上下文/缓存百分比),点一下展开完整 token 明细;想默认展开的助手在设置里手动打开。
 * 注意:false 不是「完全不显示」,信息始终可看到(用户 2026-12-03 澄清)。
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
