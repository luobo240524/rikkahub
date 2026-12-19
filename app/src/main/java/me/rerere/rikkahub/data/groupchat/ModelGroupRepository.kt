package me.rerere.rikkahub.data.groupchat

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    // 继续上一次群聊时保存的历史分段 id;页面据此展示完整群聊记录
    val previousGroupIds: List<String> = emptyList(),
    // 标题(空则用成员名自动生成)
    val title: String = "",
    // 模型互相 @ 自动接话(默认开)
    val autoContinue: Boolean = true,
)

@Serializable
data class ModelGroupState(
    // 当前进行中的群聊(没有则为空)
    val session: ModelGroupSession? = null,
    // 已结束的群聊历史(最新在最后;可继续/开新会话)
    val archived: List<ModelGroupSession> = emptyList(),
)

/** 群聊按会话存 JSON 文件(filesDir/model_group/<conversationId>.json) */
class ModelGroupRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // 每次落盘递增,页面/记录卡据此刷新(如群聊自动生成的标题)
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun file(conversationId: String): File =
        File(File(context.filesDir, "model_group").apply { mkdirs() }, "$conversationId.json")

    fun load(conversationId: String): ModelGroupState {
        val raw = runCatching {
            val f = file(conversationId)
            if (!f.isFile) ModelGroupState() else json.decodeFromString<ModelGroupState>(f.readText())
        }.getOrDefault(ModelGroupState())
        return normalize(raw)
    }

    /** 兼容旧版本:结束的 session 移动进 archived,不丢失记录 */
    private fun normalize(state: ModelGroupState): ModelGroupState {
        val archived = state.archived.toMutableList()
        var session = state.session
        if (session != null && !session.active) {
            if (archived.none { it.groupId == session.groupId }) archived.add(session)
            session = null
        }
        return ModelGroupState(session = session, archived = archived.takeLast(20))
    }

    fun save(conversationId: String, state: ModelGroupState) {
        runCatching { file(conversationId).writeText(json.encodeToString(state)) }
        _revision.update { it + 1 }
    }

    /** 自动生成标题后回写:进行中会话与已归档历史里同 groupId 的都更新 */
    fun updateTitle(conversationId: String, groupId: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val state = load(conversationId)
        var changed = false
        val session = state.session?.let { s ->
            if (s.groupId == groupId && s.title != clean) {
                changed = true
                s.copy(title = clean)
            } else s
        }
        val archived = state.archived.map { s ->
            if (s.groupId == groupId && s.title != clean) {
                changed = true
                s.copy(title = clean)
            } else s
        }
        if (changed) save(conversationId, state.copy(session = session, archived = archived))
    }
}
