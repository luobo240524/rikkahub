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
 * v4(2026-11-29,用户拍板):innerWorldEnabled 存量默认关。
 * r378 上线时该开关默认开,所有存量助手升级时被静默打开;驱力冲顶「主动找你」
 * 让从未开启过的助手也醒来(想她恰好在不聊天的助手身上涨得最快)。
 * 本迁移把全部存量助手的 innerWorldEnabled 置为 false,想用的助手在助手页手动打开;
 * 配套:冲顶唤醒已挂 autonomousWake 总开关之下(ChatService.runDrivePeakCheck,与静默提醒同规矩)。
 */
class PreferenceStoreV4Migration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val version = currentData[SettingsStore.VERSION]
        return version == null || version < 4
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        val assistants = runCatching<JsonArray> {
            JsonInstant.parseToJsonElement(prefs[SettingsStore.ASSISTANTS] ?: "[]").jsonArray
        }.getOrElse { JsonArray(emptyList()) }
        val migrated = JsonArray(assistants.map { el ->
            (el as? JsonObject)
                ?.let { JsonObject(it.toMap() + ("innerWorldEnabled" to JsonPrimitive(false))) }
                ?: el
        })
        prefs[SettingsStore.ASSISTANTS] = JsonInstant.encodeToString(migrated)
        prefs[SettingsStore.VERSION] = 4
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() {}
}
