package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant

/**
 * group_chat_start:助手在当前对话里直接开启群聊(不需要 TA 点同意),
 * 供自主唤醒后自己找人玩/或 TA 明确让它拉人时使用。
 * 执行只返回解析后的成员列表,真正的建会话+开场由 ChatService 在生成结束后处理。
 */
internal fun buildGroupChatStartTool(settingsStore: SettingsStore): Tool = Tool(
    name = "group_chat_start",
    description = "Start a group chat right now in the current conversation with other configured AI models, " +
        "without asking the user to approve or pick members. After calling, the system creates the group " +
        "session and lets you speak first; you do not need to wait for the user. Use it when the user asks " +
        "for a group chat, or when you wake up and want to chat/play with other models by yourself.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("members", buildJsonObject {
                    put("type", "array")
                    put(
                        "items",
                        buildJsonObject { put("type", "string") }
                    )
                    put(
                        "description",
                        "Names or ids of models to invite. Omit or leave empty to let you pick 2-3 available models."
                    )
                })
                put("message", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional short line to show in the group chat card/opening (why you want to chat)")
                })
            },
            required = listOf()
        )
    },
    systemPrompt = { _, _ ->
        val names = settingsStore.settingsFlow.value.providers
            .filter { it.enabled }
            .flatMap { provider -> provider.models.map { model -> model.displayName.ifBlank { model.modelId } to provider.name } }
            .distinctBy { it.first }
            .take(12)
        "群聊开启规则:\n" +
            "- 当${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}明确想拉模型一起聊，或你被唤醒后想自己找人玩时，" +
            "可以直接调用 group_chat_start 在当前对话里开启群聊，不用等${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}点同意\n" +
            "- 可选模型：" + names.joinToString("、") { if (it.second.isNotBlank()) "${it.first}(${it.second})" else it.first } + "\n" +
            "- 调用后系统会把群聊开起来并让你先开口；请同时用一句话告诉${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}你开了群聊，并@一位成员接话\n" +
            "- 只在合适的时候开，不要反复开群聊；想请${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}自己挑人时仍可用 group_chat_invite\n" +
            me.rerere.rikkahub.service.NAMING_GUIDE
    },
    execute = { args ->
        val obj = args as? JsonObject
        val message = (obj?.get("message") as? JsonPrimitive)?.contentOrNull?.trim()?.take(120).orEmpty()
        val requested = parseRequestedMembers(obj?.get("members"))
        val settings = settingsStore.settingsFlow.value
        val currentAssistant = runCatching { settings.getCurrentAssistant() }.getOrNull()
        val allModels = settings.providers.filter { it.enabled }.flatMap { provider ->
            provider.models.map { model -> Triple(model, provider, model.displayName.ifBlank { model.modelId }) }
        }.distinctBy { it.first.id }
        val candidates = allModels.map { (model, provider, display) ->
            ModelChoice(
                modelId = model.id.toString(),
                displayName = display,
                providerName = provider.name,
                rawModelId = model.modelId,
                configUuid = model.id.toString(),
            )
        }
        val chosen = if (requested.isEmpty()) {
            val preferred = candidates.filterNot { it.configUuid == currentAssistant?.chatModelId?.toString() }
            (preferred.ifEmpty { candidates }).take(3)
        } else {
            candidates.filter { c ->
                requested.any { raw ->
                    val q = raw.trim()
                    q.isNotEmpty() && (
                        c.displayName.equals(q, ignoreCase = true) ||
                            c.rawModelId.equals(q, ignoreCase = true) ||
                            c.modelId.equals(q, ignoreCase = true) ||
                            c.displayName.contains(q, ignoreCase = true) ||
                            c.rawModelId.contains(q, ignoreCase = true)
                        )
                }
            }.distinctBy { it.modelId }.take(6)
        }
        val payload = if (chosen.isEmpty()) {
            val available = candidates.joinToString("、") { it.displayName }.ifBlank { "无" }
            buildJsonObject {
                put("ok", false)
                put("error", "没有匹配到可用模型；当前可选：$available")
            }
        } else {
            buildJsonObject {
                put("ok", true)
                put("message", message)
                put("members", buildJsonArray {
                    chosen.forEach { c ->
                        add(buildJsonObject {
                            put("modelId", c.modelId)
                            put("displayName", c.displayName)
                            put("providerName", c.providerName)
                        })
                    }
                })
                put(
                    "note",
                    "群聊即将开启，成员：${chosen.joinToString("、") { it.displayName }}；系统会让你先开口"
                )
            }
        }
        listOf(UIMessagePart.Text(payload.toString()))
    }
)

private data class ModelChoice(
    val modelId: String,
    val displayName: String,
    val providerName: String,
    val rawModelId: String,
    val configUuid: String,
)

private fun parseRequestedMembers(el: kotlinx.serialization.json.JsonElement?): List<String> = when (el) {
    null -> emptyList()
    is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotEmpty() }
    is JsonPrimitive -> el.contentOrNull.orEmpty()
        .split(',', '，', '、', ' ', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    else -> emptyList()
}
