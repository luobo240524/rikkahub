package me.rerere.rikkahub.data.ai

import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/**
 * 上下文用量构成的轻量估算。
 *
 * 仓库不带本地 tokenizer,这里只做字符级估算:中日韩字符按 1 token/字,其余非空白字符按 4 字符/token。
 * 结果只用于给「上下文用量构成」提供各类的相对占比;界面展示时会按本次实际输入 token 折算总量,
 * 所以不同 tokenizer 的细微差异不影响结论。
 */
object ContextUsageEstimator {
    fun estimateTokens(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        var cjk = 0
        var other = 0
        for (ch in text) {
            when {
                ch.isWhitespace() -> Unit
                ch.code in 0x2E80..0x9FFF || ch.code in 0xAC00..0xD7AF ||
                    ch.code in 0xF900..0xFAFF || ch.code in 0xFF00..0xFFEF -> cjk++
                else -> other++
            }
        }
        return cjk + (other + 3) / 4
    }

    fun estimateMessage(message: UIMessage): Int = message.parts.sumOf { estimatePart(it) }

    fun estimatePart(part: UIMessagePart): Int = when (part) {
        is UIMessagePart.Text -> estimateTokens(part.text)
        is UIMessagePart.Reasoning -> estimateTokens(part.reasoning)
        is UIMessagePart.Document -> estimateTokens(part.fileName)
        is UIMessagePart.Tool -> estimateTokens(part.toolName) + estimateTokens(part.input) +
            part.output.sumOf { estimatePart(it) }
        is UIMessagePart.ServerTool -> estimateTokens(part.toolName) +
            estimateTokens(part.input?.toString().orEmpty()) + estimateTokens(part.output?.toString().orEmpty())
        is UIMessagePart.ToolCall -> estimateTokens(part.toolName) + estimateTokens(part.arguments)
        is UIMessagePart.ToolResult -> estimateTokens(part.toolName) +
            estimateTokens(part.content.toString()) + estimateTokens(part.arguments.toString())
        else -> 0
    }

    /** 工具说明 + 参数 JSON 的估算(工具定义随请求发给模型的固定开销) */
    fun estimateToolSchema(tool: Tool): Int {
        val params = runCatching { tool.parameters()?.toString().orEmpty() }.getOrDefault("")
        return estimateTokens(tool.name) + estimateTokens(tool.description) + estimateTokens(params)
    }
}
