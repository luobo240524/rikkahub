package me.rerere.rikkahub.ui.components.message

import androidx.compose.ui.util.fastForEachIndexed
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.isGameInviteMeta
import me.rerere.rikkahub.service.wakeProposalId
import me.rerere.rikkahub.utils.JsonInstant

internal const val CHART_DISPLAY_TOOL_NAME = "chart_display"

internal const val GROUP_CHAT_INVITE_TOOL_NAME = "group_chat_invite"

internal const val GAME_ROOM_INVITE_TOOL_NAME = "game_room_invite"

internal const val IMAGE_GEN_TOOL_NAME = "generate_image"

/**
 * 思考步骤类型，用于分组 Reasoning、客户端 Tool 和 ServerTool
 */
sealed interface ThinkingStep {
    data class ReasoningStep(
        val reasoning: UIMessagePart.Reasoning,
    ) : ThinkingStep

    data class ToolStep(
        val tool: UIMessagePart.Tool,
    ) : ThinkingStep

    data class ServerToolStep(
        val tool: UIMessagePart.ServerTool,
    ) : ThinkingStep
}

/**
 * 消息部分块类型，用于保持渲染顺序
 */
sealed interface MessagePartBlock {
    data class ThinkingBlock(val steps: List<ThinkingStep>) : MessagePartBlock
    data class ContentBlock(val part: UIMessagePart, val index: Int) : MessagePartBlock

    /** 成功执行的 chart_display 工具调用, 在正文中以图表卡片展示 */
    data class ChartBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock

    /** 成功执行的 send_sticker 工具调用, 在正文中以贴纸大图展示 */
    data class StickerBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock

    /** 成功执行的 send_voice 工具调用, 在正文中以语音条展示 */
    data class VoiceBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock

    /** 成功执行的 group_chat_invite 工具调用, 在正文中展示「群聊邀请」卡(点按进入群聊) */
    data class GroupInviteBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock

    /** 游戏邀请卡:由助手工具 game_room_invite 发出, 或用户发出的带 game_invite 元数据的消息 */
    data class GameInviteBlock(
        val tool: UIMessagePart.Tool? = null,
        val part: UIMessagePart.Text? = null,
        val index: Int,
    ) : MessagePartBlock

    /** 成功执行的 generate_image 工具调用, 在正文中展示独立助手图片气泡(图片 + 提示词) */
    data class GeneratedImageBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock

    /** r496:待确认唤醒卡片（Text part 带 wake_proposal_id 元数据） */
    data class WakeProposalBlock(val part: UIMessagePart.Text, val index: Int) : MessagePartBlock
}

/**
 * 将 parts 分组成 ThinkingBlock 和 ContentBlock
 * 连续的 Reasoning、客户端 Tool 和 ServerTool 会被分组到一个 ThinkingBlock 中
 * 成功执行的 chart_display 原地替换为 ChartBlock (会切断所在的 ThinkingBlock);
 * 生成中或失败的调用仍作为普通 ToolStep 展示
 */
fun List<UIMessagePart>.groupMessageParts(): List<MessagePartBlock> {
    val result = mutableListOf<MessagePartBlock>()
    var currentThinkingSteps = mutableListOf<ThinkingStep>()

    fun flushThinkingSteps() {
        if (currentThinkingSteps.isNotEmpty()) {
            result.add(MessagePartBlock.ThinkingBlock(currentThinkingSteps.toList()))
            currentThinkingSteps = mutableListOf()
        }
    }

    this.fastForEachIndexed { index, part ->
        when (part) {
            is UIMessagePart.Reasoning -> {
                currentThinkingSteps.add(ThinkingStep.ReasoningStep(part))
            }

            is UIMessagePart.Tool -> {
                if (part.isSuccessfulChartDisplay()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.ChartBlock(part, index))
                } else if (part.isSuccessfulStickerSend()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.StickerBlock(part, index))
                } else if (part.isSuccessfulVoiceSend()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.VoiceBlock(part, index))
                } else if (part.isSuccessfulGroupInvite()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.GroupInviteBlock(part, index))
                } else if (part.isSuccessfulGameInvite()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.GameInviteBlock(tool = part, index = index))
                } else if (part.isSuccessfulGeneratedImage()) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.GeneratedImageBlock(tool = part, index = index))
                } else {
                    currentThinkingSteps.add(ThinkingStep.ToolStep(part))
                }
            }

            is UIMessagePart.ServerTool -> {
                currentThinkingSteps.add(ThinkingStep.ServerToolStep(part))
            }

            is UIMessagePart.Text -> {
                flushThinkingSteps()
                if (part.isGameInviteMeta()) {
                    result.add(MessagePartBlock.GameInviteBlock(part = part, index = index))
                } else if (part.wakeProposalId() != null) {
                    result.add(MessagePartBlock.WakeProposalBlock(part = part, index = index))
                } else {
                    result.add(MessagePartBlock.ContentBlock(part, index))
                }
            }

            else -> {
                flushThinkingSteps()
                result.add(MessagePartBlock.ContentBlock(part, index))
            }
        }
    }
    flushThinkingSteps()
    return result
}

private fun UIMessagePart.Tool.isSuccessfulChartDisplay(): Boolean {
    if (toolName != CHART_DISPLAY_TOOL_NAME || !isExecuted) return false
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("success") as? JsonPrimitive)?.booleanOrNull == true
}

internal const val STICKER_SEND_TOOL_NAME = "send_sticker"

internal const val VOICE_SEND_TOOL_NAME = "send_voice"

private fun UIMessagePart.Tool.isSuccessfulVoiceSend(): Boolean {
    if (toolName != VOICE_SEND_TOOL_NAME || !isExecuted) return false
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("success") as? JsonPrimitive)?.booleanOrNull == true &&
        voiceUrlFromOutput() != null
}

/** 从 send_voice 工具输出中解析语音条本地 file:// 地址 */
internal fun UIMessagePart.Tool.voiceUrlFromOutput(): String? {
    if (toolName != VOICE_SEND_TOOL_NAME) return null
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("url") as? JsonPrimitive)?.contentOrNull
}

/** 从 send_voice 工具输出中解析估算时长(秒;非 WAV/PCM 格式无此字段) */
internal fun UIMessagePart.Tool.voiceDurationFromOutput(): Int {
    if (toolName != VOICE_SEND_TOOL_NAME) return 0
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("duration") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
}

private fun UIMessagePart.Tool.isSuccessfulStickerSend(): Boolean {
    if (toolName != STICKER_SEND_TOOL_NAME || !isExecuted) return false
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("success") as? JsonPrimitive)?.booleanOrNull == true
}

/** 从 send_sticker 工具输出中解析贴纸图片的本地 file:// 地址 */
internal fun UIMessagePart.Tool.stickerUrlFromOutput(): String? {
    if (toolName != STICKER_SEND_TOOL_NAME) return null
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("url") as? JsonPrimitive)?.contentOrNull
}

private fun UIMessagePart.Tool.isSuccessfulGroupInvite(): Boolean {
    if (toolName != GROUP_CHAT_INVITE_TOOL_NAME || !isExecuted) return false
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("ok") as? JsonPrimitive)?.booleanOrNull == true
}

/** 群聊邀请卡文案:优先取工具入参 message,空则用默认邀请语 */
internal fun UIMessagePart.Tool.groupInviteMessage(): String {
    val msg = runCatching {
        (inputAsJson() as? JsonObject)?.get("message")
            ?.let { it as? JsonPrimitive }?.contentOrNull
    }.getOrNull()?.trim().orEmpty()
    return msg.ifBlank { "我想拉几个模型朋友进来一起聊聊天，你来挑人吧～" }
}

private fun UIMessagePart.Tool.isSuccessfulGameInvite(): Boolean {
    if (toolName != GAME_ROOM_INVITE_TOOL_NAME || !isExecuted) return false
    val result = runCatching {
        val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
        JsonInstant.parseToJsonElement(outputText) as? JsonObject
    }.getOrNull() ?: return false
    return (result.get("ok") as? JsonPrimitive)?.booleanOrNull == true
}

private fun UIMessagePart.Tool.isSuccessfulGeneratedImage(): Boolean {
    if (toolName != IMAGE_GEN_TOOL_NAME || !isExecuted) return false
    return output.any { it is UIMessagePart.Image && it.url.isNotBlank() }
}

/** 游戏邀请工具输出里的字段(invite_id / kind / message) */
internal fun UIMessagePart.Tool.gameInviteField(key: String): String? = runCatching {
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val outputObj = JsonInstant.parseToJsonElement(outputText) as? JsonObject
    val fromOutput = (outputObj?.get(key) as? JsonPrimitive)?.contentOrNull
    if (!fromOutput.isNullOrBlank()) fromOutput
    else (inputAsJson() as? JsonObject)?.get(key)?.let { (it as? JsonPrimitive)?.contentOrNull }
}.getOrNull()
