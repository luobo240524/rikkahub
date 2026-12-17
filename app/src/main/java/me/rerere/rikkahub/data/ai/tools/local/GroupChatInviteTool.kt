package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart

/**
 * group_chat_invite:助手发一张「群聊邀请」卡(点按进入群聊,成员由用户自己选)。
 * 执行本身不建会话,只回执成功;卡片由 ChatMessage 的 GroupInviteBlock 渲染。
 */
internal fun buildGroupChatInviteTool(): Tool = Tool(
    name = "group_chat_invite",
    description = "Invite the user to start a group chat with other AI models via an invitation card in the chat. " +
        "The user picks which models join. Use it when the user wants to chat with several models together " +
        "or you want to bring model friends into the conversation. Don't send invitations repeatedly.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("message", buildJsonObject {
                    put("type", "string")
                    put("description", "One short line shown on the invitation card (e.g. why you want to start a group chat)")
                })
            },
            required = listOf()
        )
    },
    systemPrompt = { _, _ ->
        "群聊邀请规则:\n" +
            "- 你可以在合适的时候调用 group_chat_invite 邀请${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}开启一场群聊:" +
            "群里除了你,还会拉几个模型朋友一起聊;拉谁由${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}自己挑\n" +
            "- 调用后聊天里会出现一张「群聊邀请」卡片,${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}点按卡片就能进入群聊\n" +
            "- 只在自然合适的时候邀请(比如${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}想找人一起聊、想听听别的模型怎么说),不要反复发邀请卡\n" +
            me.rerere.rikkahub.service.NAMING_GUIDE
    },
    execute = { args ->
        val message = (args as? JsonObject)?.get("message")
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?.trim()
            ?.take(120)
            .orEmpty()
        val payload = buildJsonObject {
            put("ok", true)
            put("message", message)
            put("note", "群聊邀请卡已发送,${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}点按卡片即可进入群聊")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    }
)
