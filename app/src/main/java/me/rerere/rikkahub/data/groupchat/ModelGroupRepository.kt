package me.rerere.rikkahub.data.groupchat

import android.content.Context
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 群聊里的顾问成员(选的是已配置的模型,不是助手) */
@Serializable
data class ModelGroupMember(
    val modelId: String,
    val displayName: String = "",
    val providerName: String = "",
)

/** 一条群聊消息。role: user(我) | host(当前助手) | advisor(顾问模型) */
@Serializable
data class ModelGroupMessage(
    val id: String,
    val role: String,
    val authorKey: String = "",
    val authorName: String = "",
    val modelLabel: String = "",
    val content: String = "",
    val createdAt: Long = 0L,
)

@Serializable
data class ModelGroupState(
    val members: List<ModelGroupMember> = emptyList(),
    val messages: List<ModelGroupMessage> = emptyList(),
)

/** 模型群聊按助手存 JSON 文件(filesDir/model_group/<assistantId>.json),不走 Room 免迁移 */
class ModelGroupRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun file(assistantId: String): File =
        File(File(context.filesDir, "model_group").apply { mkdirs() }, "$assistantId.json")

    fun load(assistantId: String): ModelGroupState = runCatching {
        val f = file(assistantId)
        if (!f.isFile) ModelGroupState() else json.decodeFromString<ModelGroupState>(f.readText())
    }.getOrDefault(ModelGroupState())

    fun save(assistantId: String, state: ModelGroupState) {
        runCatching { file(assistantId).writeText(json.encodeToString(state)) }
    }
}
