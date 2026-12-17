package me.rerere.rikkahub.ui.pages.discover

import androidx.compose.ui.graphics.vector.ImageVector
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.BookOpen01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.BubbleChatQuestion
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.Clock02
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.InLove
import me.rerere.hugeicons.stroke.MusicNote03
import me.rerere.hugeicons.stroke.QuillWrite01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Voice
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Assistant

/**
 * 发现页与顶栏地球下拉(WakeCapsule)共用的入口定义:
 * 同一份条目、同一套显示条件、同一个未读红点来源,两边不再各写一份。
 */
data class DiscoverEntry(
    val key: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val screen: Screen,
    val unreadType: String? = null,
    val isNew: Boolean = false,
)

fun discoverEntries(assistant: Assistant): List<DiscoverEntry> {
    // 长文模式:发现体系整组收纳
    if (assistant.isLongFormMode) return emptyList()
    return buildList {
        add(
            DiscoverEntry(
                key = "moments",
                title = "朋友圈",
                description = "TA 的生活动态与互动",
                icon = HugeIcons.InLove,
                screen = Screen.Moments,
                unreadType = "moment",
            )
        )
        add(
            DiscoverEntry(
                key = "mood",
                title = "心情打卡",
                description = "记录每天的心情",
                icon = HugeIcons.Clock02,
                screen = Screen.MoodCheckin,
                unreadType = "checkin",
            )
        )
        add(
            DiscoverEntry(
                key = "secrets",
                title = "心里话",
                description = "写给自己/对方的小秘密,可设置是否可见",
                icon = HugeIcons.QuillWrite01,
                screen = Screen.Secrets,
                unreadType = "secret",
            )
        )
        add(
            DiscoverEntry(
                key = "timeline",
                title = "时间轴",
                description = "自动提炼/手动记录/串联动态/节点提醒",
                icon = HugeIcons.Calendar03,
                screen = Screen.Timeline,
                unreadType = "timeline",
            )
        )
        add(
            DiscoverEntry(
                key = "music",
                title = "一起听",
                description = "点歌/切歌/暂停,和 TA 边听边聊",
                icon = HugeIcons.MusicNote03,
                screen = Screen.Music,
            )
        )
        add(
            DiscoverEntry(
                key = "read_together",
                title = "共同阅读",
                description = "导入 txt/epub/pdf,人机同步进度,标注评论共享",
                icon = HugeIcons.BookOpen01,
                screen = Screen.ReadTogether,
                unreadType = "read_annotation",
            )
        )
        if (assistant.voiceServiceEnabled && assistant.voiceCallEnabled) {
            add(
                DiscoverEntry(
                    key = "voice_call",
                    title = "语音通话",
                    description = "像打电话一样和 TA 实时聊天",
                    icon = HugeIcons.Voice,
                    screen = Screen.VoiceCall(),
                )
            )
        }
        if (assistant.vitalsEnabled) {
            add(
                DiscoverEntry(
                    key = "vitals",
                    title = "生命体征",
                    description = "TA 此刻的心跳、呼吸与情绪",
                    icon = HugeIcons.Favourite,
                    screen = Screen.Vitals,
                )
            )
        }
        if (assistant.worldEnabled) {
            add(
                DiscoverEntry(
                    key = "world",
                    title = "我的世界",
                    description = "碎碎念 · 留灯 · 花园 · 宠物",
                    icon = HugeIcons.Sparkles,
                    screen = Screen.YourWorld(),
                )
            )
        }
        if (assistant.innerWorldEnabled) {
            add(
                DiscoverEntry(
                    key = "inner_world",
                    title = "内心世界",
                    description = "TA 真实的心事 · 调频 · 驱力 · 梦",
                    icon = HugeIcons.Brain02,
                    screen = Screen.InnerWorld(),
                )
            )
        }
        add(
            DiscoverEntry(
                key = "group_chat",
                title = "群聊",
                description = "拉上几个模型，和你跟 TA 一起聊天逗乐",
                icon = HugeIcons.BubbleChatQuestion,
                screen = Screen.ModelGroupChat(),
                isNew = true,
            )
        )
    }
}
