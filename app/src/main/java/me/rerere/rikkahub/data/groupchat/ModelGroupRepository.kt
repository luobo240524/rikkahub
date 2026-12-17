package me.rerere.rikkahub.data.groupchat

import android.content.Context
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 群聊成员(选的是已配置的模型,不是助手) */
@Serializable
data class ModelGroupMember(
    val modelId: String,
    val displayName: String = "",
    val providerName: String = "",
    // 主动性: always=每轮都说 / random=随机插话 / mentioned=被点名才说 / silent=潜水静默
    val initiative: String = "random",
)

/**
 * 一次绑定在当前对话里的群聊会话(消息写进对话,带 group_id 元数据;
 * 设置/成员/开关状态按会话存 JSON 文件,不走 Room 免迁移)。
 */
@Serializable
data class ModelGroupSession(
    val groupId: String = "",
    val conversationId: String = "",
    val assistantId: String = "",
    val members: List<ModelGroupMember> = emptyList(),
    // 发言顺序: sequential=顺序发言 / random=每轮随机 / mentioned=只被点名
    val order: String = "sequential",
    // 助手本人的主动性(同成员四档)
    val hostInitiative: String = "always",
    val active: Boolean = true,
    val createdAt: Long = 0L,
    val endedAt: Long = 0L,
)

@Serializable
data class ModelGroupState(
    val session: ModelGroupSession? = null,
)

/** 群聊按会话存 JSON 文件(filesDir/model_group/<conversationId>.json) */
class ModelGroupRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun file(conversationId: String): File =
        File(File(context.filesDir, "model_group").apply { mkdirs() }, "$conversationId.json")

    fun load(conversationId: String): ModelGroupState = runCatching {
        val f = file(conversationId)
        if (!f.isFile) ModelGroupState() else json.decodeFromString<ModelGroupState>(f.readText())
    }.getOrDefault(ModelGroupState())

    fun save(conversationId: String, state: ModelGroupState) {
        runCatching { file(conversationId).writeText(json.encodeToString(state)) }
    }
}
