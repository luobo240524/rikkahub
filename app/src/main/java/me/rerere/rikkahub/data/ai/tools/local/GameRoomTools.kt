package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.game.ModelGameRepository
import me.rerere.rikkahub.service.NAMING_GUIDE
import me.rerere.rikkahub.service.USER_ALIAS_TOKEN

private fun normalizeGameKind(raw: String?): String {
    val s = raw.orEmpty().trim().lowercase()
    return if (s.contains("mono") || s.contains("大富翁") || s.contains("富翁")) "monopoly" else "truth"
}

private fun kindLabel(kind: String): String = if (kind == "monopoly") "大富翁·小镇漫步" else "真心话大冒险"

/**
 * game_room_invite:助手发一张「游戏邀请」卡到聊天界面。
 * 由 TA 点接受或拒绝;拒绝/不回应则不会开启游戏。
 */
internal fun buildGameRoomInviteTool(
    repo: ModelGameRepository,
    conversationId: String,
    assistantId: String,
): Tool = Tool(
    name = "game_room_invite",
    description = "Invite the user to play a mini-game with you by sending an invitation card into the chat. " +
        "The user must accept it before the game starts; if the user declines, the game will not start. " +
        "Games available: truth (真心话大冒险) and monopoly (大富翁·小镇漫步).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("kind", buildJsonObject {
                    put("type", "string")
                    put("enum", kotlinx.serialization.json.buildJsonArray {
                        add(JsonPrimitive("truth"))
                        add(JsonPrimitive("monopoly"))
                    })
                    put("description", "truth = 真心话大冒险；monopoly = 大富翁·小镇漫步")
                })
                put("message", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional one-line message shown on the invitation card")
                })
            },
            required = listOf("kind")
        )
    },
    systemPrompt = { _, _ ->
        "游戏室规则:\n" +
            "- 你可以用 game_room_invite 发一张游戏邀请卡到当前聊天里(可选真心话大冒险 / 大富翁)，" +
            "${USER_ALIAS_TOKEN}接受后才会开始，${USER_ALIAS_TOKEN}拒绝则无法开启\n" +
            "- 邀请卡发出后，${USER_ALIAS_TOKEN}点「接受」才会进入游戏室；不要假装已经开局\n" +
            "- 如果${USER_ALIAS_TOKEN}发来游戏邀请卡，你愿意就调用 game_room_accept，不愿意就调用 game_room_decline\n" +
            "- 不要反复发邀请卡\n" +
            NAMING_GUIDE
    },
    execute = { args ->
        val obj = args as? JsonObject
        val kind = normalizeGameKind((obj?.get("kind") as? JsonPrimitive)?.contentOrNull)
        val message = (obj?.get("message") as? JsonPrimitive)?.contentOrNull?.trim()?.take(120).orEmpty()
        val invite = repo.createInvite(
            conversationId = conversationId,
            assistantId = assistantId,
            kind = kind,
            from = "assistant",
            message = message.ifBlank { "想和你一起玩「${kindLabel(kind)}」，接受邀请就开局～" },
        )
        val payload = buildJsonObject {
            put("ok", true)
            put("invite_id", invite.inviteId)
            put("kind", invite.kind)
            put("message", invite.message)
            put("status", invite.status)
            put("note", "游戏邀请卡已发送；需要 TA 在卡片上点「接受」才会开始游戏，拒绝则无法开启")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    }
)

/** game_room_accept:接受 TA 发来的游戏邀请卡(由助手在回应 TA 邀请时调用) */
internal fun buildGameRoomAcceptTool(
    repo: ModelGameRepository,
    conversationId: String,
): Tool = Tool(
    name = "game_room_accept",
    description = "Accept the user's pending game room invitation card. Only call this when there is a pending " +
        "game invitation from the user; it makes the invite accepted and lets the user start the game.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}, required = listOf()) },
    systemPrompt = { _, _ ->
        "回应游戏邀请:\n" +
            "- 当${USER_ALIAS_TOKEN}发来游戏邀请卡(真心话大冒险 / 大富翁)时，如果你愿意一起玩，请调用 game_room_accept；" +
            "不想玩就调用 game_room_decline(或明确拒绝)\n" +
            "- 只有确实存在待回应的游戏邀请时才调用，不要主动发起\n" +
            NAMING_GUIDE
    },
    execute = { _ ->
        val invite = repo.pendingInvite(conversationId, from = "user")
        if (invite == null) {
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", false)
                put("error", "没有待回应的游戏邀请")
            }.toString()))
        } else {
            val updated = repo.respondInvite(conversationId, invite.inviteId, accepted = true)
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", true)
                put("accepted", true)
                put("invite_id", invite.inviteId)
                put("kind", invite.kind)
                put("note", "已接受游戏邀请；TA 可以在邀请卡上点「开始游戏」进入游戏室")
            }.toString()))
        }
    }
)

/** game_room_end:助手结束当前进行中的游戏会话（回到普通聊天） */
internal fun buildGameRoomEndTool(
    repo: ModelGameRepository,
    conversationId: String,
    onEndGameRoom: ((String) -> Unit)? = null,
): Tool = Tool(
    name = "game_room_end",
    description = "End the current mini-game session in this conversation and return to normal chat. " +
        "Use it when the user wants to stop playing, the game is over, or you want to wrap up.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}, required = listOf()) },
    systemPrompt = { _, _ ->
        "结束游戏:\n" +
            "- 这一局玩完、${USER_ALIAS_TOKEN}说不想玩了/要结束，或你想收场时，调用 game_room_end 结束当前游戏；" +
            "结束后就回到普通聊天，不要再说还在游戏中\n" +
            "- 没有进行中的游戏时不要调用\n" +
            NAMING_GUIDE
    },
    execute = { _ ->
        val active = repo.activeSession(conversationId)
        if (active == null) {
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", false)
                put("error", "当前没有进行中的游戏")
            }.toString()))
        } else {
            // 立刻结束会话（后续轮次不再注入「游戏室中」）；游戏记录打 game_end 标记/系统备注由 ChatService 收尾
            repo.endSession(conversationId, active.gameId)
            onEndGameRoom?.invoke(active.gameId)
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", true)
                put("ended", true)
                put("game_id", active.gameId)
                put("kind", active.kind)
                put("note", "游戏室已结束，回到普通聊天")
            }.toString()))
        }
    }
)

/** game_room_decline:拒绝 TA 发来的游戏邀请卡 */
internal fun buildGameRoomDeclineTool(
    repo: ModelGameRepository,
    conversationId: String,
): Tool = Tool(
    name = "game_room_decline",
    description = "Decline the user's pending game room invitation card. Either side declining means the game " +
        "cannot be started.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}, required = listOf()) },
    systemPrompt = { _, _ ->
        "回应游戏邀请:\n" +
            "- 当${USER_ALIAS_TOKEN}发来游戏邀请卡而你不想玩时，调用 game_room_decline 明确拒绝；拒绝后无法开局\n" +
            "- 拒绝时也请自然说明原因，不要反复拒绝或假装开局\n" +
            NAMING_GUIDE
    },
    execute = { _ ->
        val invite = repo.pendingInvite(conversationId, from = "user")
        if (invite == null) {
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", false)
                put("error", "没有待回应的游戏邀请")
            }.toString()))
        } else {
            repo.respondInvite(conversationId, invite.inviteId, accepted = false)
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", true)
                put("declined", true)
                put("invite_id", invite.inviteId)
            }.toString()))
        }
    }
)
