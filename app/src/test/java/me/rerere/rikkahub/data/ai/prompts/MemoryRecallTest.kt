package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.model.MemoryFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryRecallTest {

    private fun file(
        path: String,
        body: String,
        aliases: List<String> = emptyList(),
        description: String = "",
        updatedAt: Long = 0L,
    ): MemoryFile {
        val frontmatter = buildString {
            append("---\nname: test\ntitle: 测试\n")
            if (description.isNotEmpty()) append("description: $description\n")
            if (aliases.isNotEmpty()) append("aliases: [${aliases.joinToString(", ")}]\n")
            append("---\n\n")
        }
        return MemoryFile(path = path, content = frontmatter + body, updatedAt = updatedAt)
    }

    private val threeBody = file(
        "/notes/books/三体-1234.md",
        """
        ## 主要人物
        - [stated] 叶文洁是个外冷内热的人,经历过背叛,对人类文明失望
        - [stated] 罗辑是面壁者,后来成了执剑人
        ## 情节
        - [stated] 黑暗森林法则由罗辑悟出
        """.trimIndent(),
    )

    @Test
    fun `提到条目里的名字时只带回那一条,不返回整篇`() {
        val hits = MemoryRecall.recall(listOf(threeBody), "你还记得叶文洁吗")

        assertEquals(1, hits.size)
        assertEquals("/notes/books/三体-1234.md", hits[0].path)
        assertEquals("主要人物", hits[0].section)
        assertTrue(hits[0].text.contains("叶文洁"))
        // 同文件的其它条目不应被带出来
        assertTrue(hits.none { it.text.contains("罗辑") })
        // 正文命中,不是别名命中
        assertNull(hits[0].matchedAlias)
    }

    @Test
    fun `没提到关键词时不召回`() {
        val hits = MemoryRecall.recall(listOf(threeBody), "今天天气怎么样")
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `纯虚词命中不算相关`() {
        val noisy = file("/topics/misc.md", "- [stated] 什么都可以,随你安排")
        val hits = MemoryRecall.recall(listOf(noisy), "这是什么")
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `profile 与 preferences 已经全文注入,不再重复召回`() {
        val profile = file(MemoryFile.PROFILE_PATH, "- [stated] 用户喜欢叶文洁这个角色")
        val hits = MemoryRecall.recall(listOf(profile), "聊聊叶文洁")
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `多个文件命中时按条目分别返回`() {
        val other = file("/people/laowang.md", "- [stated] 老王也喜欢叶文洁,借过书")
        val hits = MemoryRecall.recall(listOf(threeBody, other), "叶文洁")

        assertEquals(2, hits.size)
        assertEquals(
            setOf("/notes/books/三体-1234.md", "/people/laowang.md"),
            hits.map { it.path }.toSet(),
        )
    }

    @Test
    fun `英文条目按词匹配,少于四字符的巧合不算`() {
        val en = file("/topics/work.md", "- [stated] works at Anthropic on model safety")
        assertTrue(MemoryRecall.recall(listOf(en), "How is Anthropic doing?").isNotEmpty())
        assertTrue(MemoryRecall.recall(listOf(en), "ok").isEmpty())
    }

    @Test
    fun `条目数量与字符预算有上限`() {
        val body = (1..40).joinToString("\n") { i ->
            "- [stated] 关键词命中条目编号 $i ,后面补一段足够长的说明文字让它占用预算空间"
        }
        val many = file("/topics/keyword.md", body)
        val hits = MemoryRecall.recall(listOf(many), "关键词")

        assertTrue(hits.size <= MemoryRecall.MAX_ENTRIES)
        assertTrue(hits.sumOf { it.text.length } <= MemoryRecall.MAX_CHARS + 200)
        // 单个文件不会把名额吃光
        assertTrue(hits.size <= MemoryRecall.MAX_PER_FILE)
    }

    @Test
    fun `列表符号与 stated 标记不影响匹配`() {
        val hits = MemoryRecall.recall(listOf(threeBody), "叶文洁")
        assertTrue(hits.isNotEmpty())
        // 返回的是去掉前缀的纯正文,再由注入层统一加标签
        assertTrue(hits[0].text.startsWith("叶文洁"))
    }

    // ── 别名通道 ──────────────────────────────────────────────

    @Test
    fun `别名命中文件时把该文件条目带回来,并标明命中的别名`() {
        val mom = file(
            "/people/mom.md",
            "- [stated] 生日 3 月 12 日,喜欢桂花糕",
            aliases = listOf("我妈", "母亲", "老妈"),
        )
        val hits = MemoryRecall.recall(listOf(mom), "我妈最近怎么样")

        assertEquals(1, hits.size)
        assertEquals("/people/mom.md", hits[0].path)
        assertEquals("我妈", hits[0].matchedAlias)
    }

    @Test
    fun `别名短到两个字也能召回,但虚词别名不算`() {
        val twoChars = file("/people/xiaoli.md", "- [stated] 在做量化,喜欢打羽毛球", aliases = listOf("小李"))
        assertTrue(MemoryRecall.recall(listOf(twoChars), "小李最近咋样").isNotEmpty())

        val noisyAlias = file("/topics/misc.md", "- [stated] 随手记的一条", aliases = listOf("什么"))
        assertTrue(MemoryRecall.recall(listOf(noisyAlias), "这是什么").isEmpty())
    }

    @Test
    fun `别名命中排在正文弱命中之前`() {
        val weak = file("/topics/misc.md", "- [stated] 生日那天大家一起吃了饭")            // 正文只重合「生日」
        val strong = file("/people/mom.md", "- [stated] 喜欢桂花糕", aliases = listOf("生日")) // 别名精确命中
        val hits = MemoryRecall.recall(listOf(weak, strong), "生日怎么过")

        assertEquals("/people/mom.md", hits.first().path)
    }

    @Test
    fun `描述命中作为主题线索,但弱于正文`() {
        val topic = file(
            "/topics/investing.md",
            "- [stated] 定投沪深300,每月一千",
            description = "投资与理财相关",
        )
        val hits = MemoryRecall.recall(listOf(topic), "最近理财怎么样")
        assertTrue(hits.isNotEmpty())
        assertEquals("/topics/investing.md", hits[0].path)
    }

    // ── 查询窗口 ──────────────────────────────────────────────

    @Test
    fun `第二句只有指代时靠上一句的关键词召回`() {
        val birthday = file("/topics/schedule.md", "- [stated] 生日那天请了假,要提前订蛋糕")
        // 「那他的呢」本身没有任何关键词
        assertTrue(MemoryRecall.recall(listOf(birthday), "那他的呢").isEmpty())

        val hits = MemoryRecall.recall(listOf(birthday), listOf("我生日那天请了假吗", "那他的呢"))
        assertTrue(hits.isNotEmpty())
        assertEquals("/topics/schedule.md", hits[0].path)
    }

    @Test
    fun `窗口只保留最近几条,更早的消息不再参与`() {
        val old = file("/topics/old.md", "- [stated] 去年冬天学过滑雪")
        val queries = listOf("滑雪怎么样", "今天吃什么", "明天几点开会", "在吗")
        assertTrue(MemoryRecall.recall(listOf(old), queries).isEmpty())
    }

    @Test
    fun `最新一条命中优先于更旧的一条命中`() {
        val a = file("/topics/a.md", "- [stated] 周五要和客户开会")
        val b = file("/topics/b.md", "- [stated] 周五去体检")
        // 最新一句提到体检,更旧的一句只提到开会
        val hits = MemoryRecall.recall(listOf(a, b), listOf("周五要和客户开会", "周五去体检"))
        assertEquals("/topics/b.md", hits.first().path)
    }

    // ── 时效 ──────────────────────────────────────────────────

    @Test
    fun `同分时新近更新的条目排前面`() {
        val older = file("/topics/drink.md", "- [stated] 喜欢喝美式", updatedAt = 1_000L)
        val newer = file("/topics/drink2.md", "- [stated] 喜欢喝美式", updatedAt = 9_000L)
        val hits = MemoryRecall.recall(listOf(older, newer), "喜欢喝美式吗")

        assertEquals(2, hits.size)
        assertEquals("/topics/drink2.md", hits[0].path)
    }

    @Test
    fun `时效只在同分时起作用,不会压过更长的正文命中`() {
        val exact = file("/topics/exact.md", "- [stated] 对花生过敏,吃不了花生酱", updatedAt = 0L)
        val recent = file("/topics/recent.md", "- [stated] 花生过敏要随身带药", updatedAt = 9_999_999L)
        val hits = MemoryRecall.recall(listOf(exact, recent), "我对花生过敏吗")

        assertNotNull(hits.firstOrNull())
        assertEquals("/topics/exact.md", hits.first().path)
    }
}
