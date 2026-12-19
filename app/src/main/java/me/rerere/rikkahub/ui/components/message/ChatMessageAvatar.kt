package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.groupAuthor
import me.rerere.rikkahub.data.model.groupAuthorName
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalSettings

@Composable
fun ChatMessageUserAvatar(
    message: UIMessage,
    avatar: Avatar,
    nickname: String,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current
    if (message.role == MessageRole.USER && !message.parts.isEmptyUIMessage() && settings.displaySetting.showUserAvatar) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = nickname.ifEmpty { stringResource(R.string.user_default_name) },
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 1,
            )
            UIAvatar(
                name = nickname,
                modifier = Modifier.size(28.dp),
                value = avatar,
                loading = false,
            )
        }
    }
}

@Composable
fun ChatMessageAssistantAvatar(
    message: UIMessage,
    loading: Boolean,
    model: Model?,
    assistant: Assistant?,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current
    val showIcon = settings.displaySetting.showModelIcon
    val useAssistantAvatar = assistant?.useAssistantAvatar == true
    val guestName = message.guestAuthorName()
    if (message.role == MessageRole.ASSISTANT && (model != null || useAssistantAvatar || guestName != null)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
        ) {
            if (guestName != null) {
                if (showIcon) {
                    AutoAIIcon(
                        name = guestName,
                        modifier = Modifier.size(28.dp),
                        loading = loading,
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (settings.displaySetting.showModelName) {
                        Text(
                            text = guestName,
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (useAssistantAvatar) {
                if (showIcon) {
                    UIAvatar(
                        name = assistant.name,
                        modifier = Modifier.size(28.dp),
                        value = assistant.avatar,
                        loading = loading,
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (settings.displaySetting.showModelName) {
                        Text(
                            text = assistant.name.ifEmpty { stringResource(R.string.assistant_page_default_assistant) },
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                        )
                    }
                }
            } else if (model != null) {
                if (showIcon) {
                    AutoAIIcon(
                        name = model.modelId,
                        modifier = Modifier.size(28.dp),
                        loading = loading
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (settings.displaySetting.showModelName) {
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 群聊 guest(group_author=model)消息的作者名;普通消息/助手本人消息返回 null */
private fun UIMessage.guestAuthorName(): String? =
    if (groupAuthor() == "model") groupAuthorName()?.takeIf { it.isNotBlank() } ?: "其他模型" else null

/**
 * r384 头像置侧(微信/QQ 风格)用的**纯头像**组件:只画 32dp 圆形头像,不画昵称/模型名。
 * 昵称仍由上方 header 行承载(side 模式下 header 行保留文字、头像移下来),避免气泡旁堆文字。
 * 是否显示由各全局开关决定,与 header 行口径一致。
 */
@Composable
fun ChatMessageSideUserAvatar(
    avatar: Avatar,
    nickname: String,
) {
    val settings = LocalSettings.current
    if (settings.displaySetting.showUserAvatar) {
        UIAvatar(
            name = nickname,
            modifier = Modifier
                .size(32.dp)
                .padding(end = 2.dp),
            value = avatar,
            loading = false,
        )
    }
}

@Composable
fun ChatMessageSideAssistantAvatar(
    model: Model?,
    assistant: Assistant?,
    loading: Boolean,
    message: UIMessage? = null,
) {
    val settings = LocalSettings.current
    if (!settings.displaySetting.showModelIcon) return
    val guestName = message?.guestAuthorName()
    if (guestName != null) {
        AutoAIIcon(
            name = guestName,
            modifier = Modifier
                .size(32.dp)
                .padding(end = 2.dp),
            loading = loading,
        )
        return
    }
    val useAssistantAvatar = assistant?.useAssistantAvatar == true
    if (useAssistantAvatar) {
        UIAvatar(
            name = assistant!!.name,
            modifier = Modifier
                .size(32.dp)
                .padding(end = 2.dp),
            value = assistant.avatar,
            loading = loading,
        )
    } else if (model != null) {
        AutoAIIcon(
            name = model.modelId,
            modifier = Modifier
                .size(32.dp)
                .padding(end = 2.dp),
            loading = loading,
        )
    }
}
