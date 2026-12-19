package me.rerere.rikkahub.data.groupchat

/** 群聊引用回复：引用谁、摘录了什么（id 为被引用消息 id，模型标记引用时可为空） */
data class GroupQuote(
    val author: String = "",
    val text: String = "",
    val id: String = "",
)
