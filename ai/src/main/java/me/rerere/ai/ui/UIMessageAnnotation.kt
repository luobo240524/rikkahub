package me.rerere.ai.ui

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class UIMessageAnnotation {
    @Serializable
    @SerialName("url_citation")
    data class UrlCitation(
        val title: String,
        val url: String
    ) : UIMessageAnnotation()

    /**
     * 内心世界心声(r379+):每轮回复后由快速小模型异步分析产出,
     * 写回该轮助手消息,聊天界面气泡下以折叠角标展示。本地派生数据。
     */
    @Serializable
    @SerialName("inner_voice")
    data class InnerVoice(val text: String) : UIMessageAnnotation()

    /**
     * 上下文用量构成:本次请求输入的 token 分类估算(提示词/记忆/技能/工具/历史消息/其它)。
     * 存的是各类估算值,界面按占比展示并可按本次实际 prompt token 折算总量。
     */
    @Serializable
    @SerialName("context_usage")
    data class ContextUsage(
        val prompt: Int = 0,
        val memory: Int = 0,
        val skills: Int = 0,
        val tools: Int = 0,
        val history: Int = 0,
        val other: Int = 0,
    ) : UIMessageAnnotation()
}
