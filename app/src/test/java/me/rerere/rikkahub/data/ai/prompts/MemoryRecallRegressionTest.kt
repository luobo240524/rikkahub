package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.model.MemoryFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 召回回归：拿一份「普通用户的老记忆」（people/areas 都没写 aliases，topics 只有 description）
 * 配一组真实问法，锁住三件事：
 *  1. `/people`、`/areas`、`/topics`（含子文件夹）的标题能当别名召回（老文件不必补数据）；
 *  2. 两个汉字的正文实体词（定投/香菜/开会）能召回；
 *  3. 日常口语、指代词、填充词不要误召回。
 *
 * 命中集的判定标准是「该召回的召回、不该召回的空」，单个文件的名额与预算另有单测覆盖。
 */
class MemoryRecallRegressionTest {

    private fun file(
        path: String,
        title: String,
        body: String,
        aliases: List<String> = emptyList(),
        description: String = "",
    ): MemoryFile {
        val frontmatter = buildString {
            append("---\nname: ${path.substringAfterLast('/').removeSuffix(".md")}\ntitle: $title\n")
            if (description.isNotEmpty()) append("description: $description\n")
            if (aliases.isNotEmpty()) append("aliases: [${aliases.joinToString(", ")}]\n")
            append("---\n\n")
        }
        return MemoryFile(path = path, content = frontmatter + body, updatedAt = 0L)
    }

    // 老记忆的样子：people/areas 一条 aliases 都没有
    private val store = listOf(
        file(
            "/people/mom.md", "我妈",
            "- [stated] 生日 3 月 12 日\n- [stated] 住在杭州,喜欢桂花糕",
            description = "家人,生日与住址",
        ),
        file(
            "/people/laowang.md", "老王",
            "- [stated] 是用户的前同事,现在在字节做后端",
            description = "前同事,现在在字节",
        ),
        file(
            "/people/partner.md", "伴侣",
            "- [stated] 最近在准备考试",
        ),
        file(
            "/areas/rikkahub.md", "二改项目",
            "- [stated] 在做 RikkaHub 二改版,分支 custom-2.5.6\n- [stated] 下一个版本号是 r401",
            description = "安卓客户端二改项目",
        ),
        file(
            "/topics/investing.md", "投资",
            "- [stated] 定投沪深300,每月一千\n- [stated] 不碰杠杆",
            description = "投资与理财相关",
        ),
        file(
            "/topics/food.md", "饮食",
            "- [stated] 不吃香菜\n- [stated] 能吃辣但不喜欢太辣",
            description = "饮食口味与忌口",
        ),
        file(
            "/topics/work.md", "工作",
            "- [stated] 早上的会议特别多",
            description = "工作与排班",
        ),
        // 陷阱：正文里有口语填充词,两字通道不能靠它们误召回
        file(
            "/topics/schedule.md", "日程",
            "- [stated] 今天下午有一个面试\n- [stated] 最近在调作息,早睡早起",
            description = "日程与作息",
        ),
    )

    private fun recall(vararg queries: String) = MemoryRecall.recall(store, queries.toList())

    @Test
    fun `people 和 areas 没写 aliases 时靠标题召回`() {
        assertEquals("/people/mom.md", recall("我妈最近怎么样").first().path)
        assertEquals("/people/laowang.md", recall("老王还在字节吗").first().path)
        assertEquals("/people/partner.md", recall("我伴侣最近在忙什么").first().path)
        assertEquals("/areas/rikkahub.md", recall("二改项目进度咋样").first().path)
    }

    @Test
    fun `标题兜底的命中会标明 via-alias`() {
        val hit = recall("我妈最近怎么样").first()
        assertEquals("我妈", hit.matchedAlias)
    }

    @Test
    fun `两字的正文实体词也能召回`() {
        assertEquals("/topics/investing.md", recall("定投还继续吗").first().path)
        assertEquals("/topics/food.md", recall("香菜能接受吗").first().path)
        assertEquals("/topics/work.md", recall("早上几点开会").first().path)
    }

    @Test
    fun `口语寒暄与填充词不误召回`() {
        val noise = listOf(
            "今天天气不错", "帮我写个正则表达式", "这个函数为什么报错", "在吗", "哈哈哈",
            "我刚吃了个苹果", "写个脚本", "最近怎么样", "今天有点累", "最近好吗",
            "我觉得可以", "明天见", "那怎么办", "我知道了", "早点睡吧",
        )
        noise.forEach { query ->
            assertTrue("不该召回: $query", recall(query).isEmpty())
        }
    }

    @Test
    fun `指代词靠查询窗口里的上一句召回`() {
        assertTrue(recall("那他的呢").isEmpty())
        assertEquals(
            "/people/laowang.md",
            recall("老王还在字节吗", "那他的呢").first().path,
        )
    }

    @Test
    fun `显式 aliases 仍然压过标题兜底`() {
        val explicit = file(
            "/people/mom.md", "妈妈的近况与健康",
            "- [stated] 喜欢桂花糕",
            aliases = listOf("我妈"),
        )
        val hit = MemoryRecall.recall(listOf(explicit), "我妈最近怎么样").first()
        assertEquals("我妈", hit.matchedAlias)
    }

    @Test
    fun `topics 的标题也能当别名召回`() {
        // 话题标题(「饮食」)本身就是用户会问的主题词,people/areas 之外也要走标题兜底
        val food = store.first { it.path == "/topics/food.md" }
        val hit = MemoryRecall.recall(listOf(food), "饮食上有什么忌口").first()
        assertEquals("/topics/food.md", hit.path)
        assertEquals("饮食", hit.matchedAlias)
    }

    @Test
    fun `topics 子文件夹同样走标题兜底`() {
        val sub = file(
            "/topics/health/diet.md", "饮食",
            "- [stated] 不吃香菜",
        )
        val hit = MemoryRecall.recall(listOf(sub), "饮食要注意什么").first()
        assertEquals("/topics/health/diet.md", hit.path)
        assertEquals("饮食", hit.matchedAlias)
    }

    @Test
    fun `正文命中不带 via-alias 标记`() {
        val hit = recall("定投还继续吗").first()
        assertNull(hit.matchedAlias)
    }
}
