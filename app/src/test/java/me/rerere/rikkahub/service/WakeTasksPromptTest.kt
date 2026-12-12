package me.rerere.rikkahub.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeTasksPromptTest {
    private fun record(
        note: String,
        type: String = "once",
        status: String = "PENDING",
        fireAt: Long = 1_800_000_000_000L,
        taskKey: String = "$note|$type|$status|$fireAt",
    ) = WakeRecord(
        taskKey = taskKey,
        conversationId = "conv",
        assistantId = "assistant",
        note = note,
        type = type,
        fireAt = fireAt,
        status = status,
        createdAt = fireAt - 1_000,
        updatedAt = fireAt - 500,
    )

    @Test
    fun noActiveTasksReturnsNull() {
        assertNull(buildWakeTasksPrompt(emptyList()))
        assertNull(buildWakeTasksPrompt(listOf(record("旧事项", status = "FIRED"))))
        assertNull(buildWakeTasksPrompt(listOf(record("取消的事项", status = "CANCELLED"))))
        assertNull(buildWakeTasksPrompt(listOf(record("放弃的事项", status = "FAILED"))))
    }

    @Test
    fun pendingTasksListedWithTypeAndNote() {
        val prompt = buildWakeTasksPrompt(
            listOf(
                record("问问小渝头晕好点没", type = "once"),
                record("早安问候", type = "daily"),
                record("周报", type = "weekly"),
                record("月度回顾", type = "monthly"),
            )
        )!!
        assertTrue(prompt.contains("【当前待触发唤醒】"))
        assertTrue(prompt.contains("一次性"))
        assertTrue(prompt.contains("每天循环"))
        assertTrue(prompt.contains("每周循环"))
        assertTrue(prompt.contains("每月循环"))
        assertTrue(prompt.contains("问问小渝头晕好点没"))
        assertTrue(prompt.contains("早安问候"))
        // 历史状态（已触发/已取消/失败）不进快照
        assertFalse(prompt.contains("已触发"))
        assertFalse(prompt.contains("已取消"))
    }

    @Test
    fun retryingAndBlankNoteHandled() {
        val prompt = buildWakeTasksPrompt(listOf(record("", status = "RETRYING")))!!
        assertTrue(prompt.contains("重试中"))
        assertTrue(prompt.contains("（未填写事项）"))
    }

    @Test
    fun oversizedListTruncated() {
        val records = (1..12).map { record("事项$it") }
        val prompt = buildWakeTasksPrompt(records, maxItems = 10)!!
        assertTrue(prompt.contains("共 12 项，其余略"))
    }

    @Test
    fun cancelTagHasNoMisleadingCycleWording() {
        val pretty = prettifyWakeTag("好，先这样。\n<wake cancel note=\"问问小渝头晕好点没\"/>")
        assertTrue(pretty.contains("已取消唤醒（问问小渝头晕好点没）"))
        assertFalse(pretty.contains("循环"))
    }

    @Test
    fun oneShotTagStillRendersAsScheduled() {
        val pretty = prettifyWakeTag("<wake after=\"40m\" note=\"问问小渝头晕好点没\"/>")
        assertTrue(pretty.contains("已设置 40 分钟后唤醒"))
        assertTrue(pretty.contains("事项：问问小渝头晕好点没"))
    }
}
