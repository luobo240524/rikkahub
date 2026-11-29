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
}
