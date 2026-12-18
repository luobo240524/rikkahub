package me.rerere.rikkahub.data.game

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 游戏邀请卡:我或助手都能发起;任一方拒绝则无法开启 */
@Serializable
data class ModelGameInvite(
    val inviteId: String = "",
    val conversationId: String = "",
    val assistantId: String = "",
    val kind: String = "truth", // truth | monopoly
    val from: String = "user", // user | assistant
    val message: String = "",
    val status: String = "pending", // pending | accepted | declined
    val gameId: String = "",
    val createdAt: Long = 0L,
)

/** 一局游戏会话(绑定当前对话;游戏过程带 game_id 写进对话) */
@Serializable
data class ModelGameSession(
    val gameId: String = "",
    val conversationId: String = "",
    val assistantId: String = "",
    val kind: String = "truth",
    val active: Boolean = true,
    val previousGameIds: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val endedAt: Long = 0L,
)

@Serializable
data class ModelGameState(
    val session: ModelGameSession? = null,
    val archived: List<ModelGameSession> = emptyList(),
    val invites: List<ModelGameInvite> = emptyList(),
)

/**
 * 游戏室会话/邀请按对话存 JSON(filesDir/model_game/<conversationId>.json)。
 * revision 每次落盘递增,Compose 卡片据此刷新邀请状态。
 */
class ModelGameRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun file(conversationId: String): File =
        File(File(context.filesDir, "model_game").apply { mkdirs() }, "$conversationId.json")

    fun load(conversationId: String): ModelGameState {
        val raw = runCatching {
            val f = file(conversationId)
            if (!f.isFile) ModelGameState() else json.decodeFromString<ModelGameState>(f.readText())
        }.getOrDefault(ModelGameState())
        val archived = raw.archived.toMutableList()
        var session = raw.session
        if (session != null && !session.active) {
            if (archived.none { it.gameId == session.gameId }) archived.add(session)
            session = null
        }
        return raw.copy(session = session, archived = archived.takeLast(20))
    }

    fun save(conversationId: String, state: ModelGameState) {
        runCatching { file(conversationId).writeText(json.encodeToString(state)) }
        _revision.update { it + 1 }
    }

    fun findInvite(conversationId: String, inviteId: String): ModelGameInvite? =
        load(conversationId).invites.firstOrNull { it.inviteId == inviteId }

    fun createInvite(
        conversationId: String,
        assistantId: String,
        kind: String,
        from: String,
        message: String = "",
    ): ModelGameInvite {
        val state = load(conversationId)
        val invite = ModelGameInvite(
            inviteId = "gi" + UUID.randomUUID().toString().replace("-", "").take(12),
            conversationId = conversationId,
            assistantId = assistantId,
            kind = normalizeKind(kind),
            from = if (from == "assistant") "assistant" else "user",
            message = message.trim().take(120),
            status = "pending",
            gameId = newGameId(),
            createdAt = System.currentTimeMillis(),
        )
        val invites = (state.invites + invite)
            .filterNot { it.status != "pending" && System.currentTimeMillis() - it.createdAt > 24L * 3600_000L }
            .takeLast(20)
        save(conversationId, state.copy(invites = invites))
        return invite
    }

    fun respondInvite(conversationId: String, inviteId: String, accepted: Boolean): ModelGameInvite? {
        val state = load(conversationId)
        val existing = state.invites.firstOrNull { it.inviteId == inviteId } ?: return null
        if (existing.status != "pending") return existing
        val updated = existing.copy(status = if (accepted) "accepted" else "declined")
        save(conversationId, state.copy(invites = state.invites.map { if (it.inviteId == inviteId) updated else it }))
        return updated
    }

    /** 最新一条待回应的邀请(助手工具 accept/decline 用) */
    fun pendingInvite(conversationId: String, from: String? = null): ModelGameInvite? =
        load(conversationId).invites.lastOrNull {
            it.status == "pending" && (from == null || it.from == from)
        }

    fun activeSession(conversationId: String): ModelGameSession? =
        load(conversationId).session?.takeIf { it.active }

    fun lastSession(conversationId: String): ModelGameSession? =
        load(conversationId).let { it.session?.takeIf { s -> s.active } ?: it.archived.lastOrNull() }

    /** 开始一局:同一对话同时只保留一个 active;继续时保留上一局状态对应的记录分段 */
    fun startSession(
        conversationId: String,
        assistantId: String,
        kind: String,
        gameId: String = newGameId(),
        resumeFrom: ModelGameSession? = null,
    ): ModelGameSession {
        val state = load(conversationId)
        val now = System.currentTimeMillis()
        val previous = buildList {
            resumeFrom?.let {
                addAll(it.previousGameIds)
                if (it.gameId.isNotBlank()) add(it.gameId)
            }
        }.distinct().takeLast(20)
        val archived = state.archived.toMutableList()
        state.session?.takeIf { it.active }?.let {
            if (archived.none { a -> a.gameId == it.gameId }) archived.add(it.copy(active = false, endedAt = now))
        }
        val session = ModelGameSession(
            gameId = gameId.takeIf { it.isNotBlank() } ?: newGameId(),
            conversationId = conversationId,
            assistantId = assistantId,
            kind = normalizeKind(kind),
            active = true,
            previousGameIds = previous,
            createdAt = now,
        )
        save(
            conversationId,
            state.copy(
                session = session,
                archived = archived.takeLast(20),
            )
        )
        return session
    }

    fun endSession(conversationId: String, gameId: String) {
        val state = load(conversationId)
        val session = state.session ?: return
        if (gameId.isNotBlank() && session.gameId != gameId) return
        val archived = state.archived.toMutableList()
        if (archived.none { it.gameId == session.gameId }) {
            archived.add(session.copy(active = false, endedAt = System.currentTimeMillis()))
        }
        save(conversationId, state.copy(session = null, archived = archived.takeLast(20)))
    }

    fun normalizeKind(kind: String): String = if (kind == "monopoly") "monopoly" else "truth"

    fun newGameId(): String = "gm" + UUID.randomUUID().toString().replace("-", "").take(12)
}
