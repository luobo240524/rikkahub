package me.rerere.rikkahub.service

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * r495:唤醒标记解析的幂等边界——只看本轮新生成的消息,系统落的接力提示不算模型输出。
 * 此前末尾所有连续助手消息每次都被整段重扫,唤醒轮用隐藏输入不落库,助手消息块永不被打断,
 * 同一批标记每次唤醒都被再次「接受」;接力提示原文又嵌着标记,循环任务一轮解析两遍后 3→15→63。
 */
class WakeSourceTextTest {
    private val tag = "<wake after=\"30m\" note=\"问问小渝头晕好点没\"/>"

    private fun notice(text: String) = UIMessage.assistant(text).copy(
        parts = listOf(
            UIMessagePart.Text(text, metadata = buildJsonObject { put(WAKE_HANDOFF_NOTICE_META, true) })
        )
    )

    @Test
    fun oldRepliesAndNoticesAreNotReparsed() {
        // 唤醒轮:上一轮回复(带标记) + 接力提示 + 本轮新回复(没有标记)
        val oldReply = UIMessage.assistant("好，我到点提醒你。$tag")
        val handoff = notice("⏰ 已自动续接唤醒：30 分钟后（约 21:05）｜事项：问问小渝头晕好点没")
        val newReply = UIMessage.assistant("早上好，头还晕吗？")
        val text = wakeSourceText(listOf(oldReply, handoff, newReply), setOf(oldReply.id, handoff.id))
        assertFalse("旧回复里的标记不应被再次解析", text.contains("<wake"))
        assertTrue(text.contains("早上好"))
    }

    @Test
    fun noticeEmbeddingRawTagIsSkippedEvenWithoutBoundary() {
        // 旧版接力提示原文嵌着标记:带系统元数据的提示不算模型输出,哪怕没传边界
        val legacy = notice("⏰ 已接力安排唤醒：$tag（模型在回复中自动续接）")
        val text = wakeSourceText(listOf(legacy))
        assertFalse(text.contains("<wake"))
    }

    @Test
    fun withoutBoundaryOldTagsAreStillFound() {
        // 对照:不传边界时一路回溯——这正是此前自激的成因,也保证旧调用方行为不变
        val oldReply = UIMessage.assistant("好。$tag")
        val text = wakeSourceText(listOf(oldReply, UIMessage.assistant("新回复")))
        assertTrue(text.contains("<wake"))
    }

    @Test
    fun stopsAtUserMessageAndKeepsChronologicalOrder() {
        val a1 = UIMessage.assistant("第一段")
        val a2 = UIMessage.assistant("第二段")
        val user = UIMessage.user("在吗")
        val text = wakeSourceText(listOf(a1, a2, user, UIMessage.assistant("在的")), emptySet())
        assertTrue(text.contains("在的"))
        assertFalse(text.contains("第一段"))
        assertEquals("第一段\n第二段", wakeSourceText(listOf(a1, a2)).trim())
    }

    @Test
    fun toolPartsDoNotBreakTheScan() {
        // 模型取消唤醒前常先调用查询工具:Tool 与 Text 同在一条消息,不能遇工具即断
        val reply = UIMessage.assistant("").copy(
            parts = listOf(
                UIMessagePart.Text("先查一下"),
                UIMessagePart.Tool(toolCallId = "call_1", toolName = "query_wake_records", input = "{}"),
                UIMessagePart.Text("<wake cancel note=\"问问小渝头晕好点没\"/>"),
            )
        )
        assertTrue(wakeSourceText(listOf(reply)).contains("wake cancel"))
    }

    @Test
    fun handoffNoticeIsReadableAndCarriesNoRawTag() {
        val now = LocalDateTime.of(2026, 12, 27, 20, 35)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val oneShot = wakeHandoffNoticeText(
            WakeSchedule.OneShot(minutes = 30, note = "问问小渝头晕好点没"), now
        )
        assertTrue(oneShot.startsWith("⏰ 已自动续接唤醒：30 分钟后（约 21:05）"))
        assertTrue(oneShot.contains("事项：问问小渝头晕好点没"))
        assertFalse(oneShot.contains("<wake"))

        val cycle = wakeHandoffNoticeText(
            WakeSchedule.Cycle(type = "daily", hour = 9, minute = 5, day = 0, note = "早安问候"), now
        )
        assertTrue(cycle.contains("每天 09:05"))
        assertFalse(cycle.contains("<wake"))
    }

    @Test
    fun noticeFlagDetection() {
        assertTrue(notice("任意文本").isWakeHandoffNotice())
        assertFalse(UIMessage.assistant("普通回复").isWakeHandoffNotice())
    }
}
