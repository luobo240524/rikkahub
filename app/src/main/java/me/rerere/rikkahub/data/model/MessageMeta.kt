package me.rerere.rikkahub.data.model

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/** 群聊消息元数据键(写在 Text 部件 metadata 里) */
const val META_GROUP_CHAT = "group_chat"
const val META_GROUP_ID = "group_id"
const val META_GROUP_AUTHOR = "group_author" // user | host | model
const val META_GROUP_AUTHOR_NAME = "group_author_name"
const val META_GROUP_MODEL_ID = "group_model_id"
const val META_GROUP_END = "group_end"
/** 群聊引用回复元数据(引用块显示与模型上下文用,写在群聊消息 Text 部件 metadata 里) */
const val META_QUOTE_AUTHOR = "quote_author"
const val META_QUOTE_TEXT = "quote_text"
const val META_QUOTE_ID = "quote_id"

/** 游戏室消息元数据键(写在 Text 部件 metadata 里) */
const val META_GAME_ROOM = "game_room"
const val META_GAME_ID = "game_id"
const val META_GAME_KIND = "game_kind" // truth | monopoly
const val META_GAME_EVENT = "game_event" // question/answer/comment/roll/buy/pass
const val META_GAME_AUTHOR = "game_author" // user | host
const val META_GAME_AUTHOR_NAME = "game_author_name"
const val META_GAME_ROUND = "game_round"
const val META_GAME_END = "game_end"

/** 游戏邀请卡(我或助手发起,Text 部件上的 metadata) */
const val META_GAME_INVITE = "game_invite"
const val META_GAME_INVITE_ID = "game_invite_id"
const val META_GAME_INVITE_FROM = "game_invite_from" // user | assistant
const val META_GAME_INVITE_MESSAGE = "game_invite_message"

fun UIMessagePart.Text.metaString(key: String): String? =
    (metadata?.get(key) as? JsonPrimitive)?.contentOrNull

fun UIMessagePart.Text.isGroupChatMeta(): Boolean = metaString(META_GROUP_CHAT) == "true"

fun UIMessagePart.Text.isGameRoomMeta(): Boolean = metaString(META_GAME_ROOM) == "true"

fun UIMessagePart.Text.isGameInviteMeta(): Boolean = metaString(META_GAME_INVITE) == "true"

fun UIMessage.groupMetaText(): UIMessagePart.Text? =
    parts.filterIsInstance<UIMessagePart.Text>().firstOrNull { it.isGroupChatMeta() }

fun UIMessage.groupId(): String? = groupMetaText()?.metaString(META_GROUP_ID)

fun UIMessage.groupAuthor(): String? = groupMetaText()?.metaString(META_GROUP_AUTHOR)

fun UIMessage.groupAuthorName(): String? = groupMetaText()?.metaString(META_GROUP_AUTHOR_NAME)

fun UIMessage.groupModelId(): String? = groupMetaText()?.metaString(META_GROUP_MODEL_ID)

/** 群聊引用回复元数据(写在群聊消息的 group meta Text 部件里) */
fun UIMessage.quoteAuthor(): String? = groupMetaText()?.metaString(META_QUOTE_AUTHOR)

fun UIMessage.quoteText(): String? = groupMetaText()?.metaString(META_QUOTE_TEXT)

fun UIMessage.quoteId(): String? = groupMetaText()?.metaString(META_QUOTE_ID)

fun UIMessage.isGroupEnded(): Boolean = groupMetaText()?.metaString(META_GROUP_END) == "true"

fun UIMessage.gameMetaText(): UIMessagePart.Text? =
    parts.filterIsInstance<UIMessagePart.Text>().firstOrNull { it.isGameRoomMeta() }

fun UIMessage.gameId(): String? = gameMetaText()?.metaString(META_GAME_ID)

fun UIMessage.gameKind(): String? = gameMetaText()?.metaString(META_GAME_KIND)

fun UIMessage.gameAuthor(): String? = gameMetaText()?.metaString(META_GAME_AUTHOR)

fun UIMessage.gameAuthorName(): String? = gameMetaText()?.metaString(META_GAME_AUTHOR_NAME)

fun UIMessage.gameRound(): Int = gameMetaText()?.metaString(META_GAME_ROUND)?.toIntOrNull() ?: 0

fun UIMessage.isGameEnded(): Boolean = gameMetaText()?.metaString(META_GAME_END) == "true"

fun UIMessage.gameInviteText(): UIMessagePart.Text? =
    parts.filterIsInstance<UIMessagePart.Text>().firstOrNull { it.isGameInviteMeta() }
