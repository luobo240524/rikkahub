package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.model.MemoryFile

/**
 * 记忆行级预取。
 *
 * 主对话的记忆注入只有两档:`/profile.md` 与 `/preferences.md` 全文,其余文件在 `<memory_listing>`
 * 里各占一行,想看内容得让模型主动 `memory_read`。这里补一层本地预取:用户最近几句话提到的名字或
 * 主题若命中某条记忆,就把**那几行**直接带进 prompt —— 模型不用再调工具。
 *
 * 三条命中通道,都不调模型、不改写入格式、不动数据库:
 *  1. **正文**:用户话里的一段字串出现在条目正文里(最长公共子串,每个字 10 分);
 *  2. **别名**:命中文件 frontmatter 的 `aliases`(「我妈」→ /people/mom.md),整份文件的条目算相关;
 *     `/people/`、`/areas/`、`/topics/`(含子文件夹)下没有写 aliases 的老文件,标题(title,界面上
 *     显示的名字)也算别名——这些目录的标题本来就是用户平时的叫法或会问起的主题词,不需要补数据就能生效;
 *  3. **描述**:命中文件 `description`(主题级线索),权重最低,只作补充。
 *
 * 查询窗口取最近 [MAX_QUERIES] 条用户消息并按新近度衰减,避免话题切换后旧话题把无关条目带进来。
 * 召回不到就什么都不加,行为退化成现状。
 */
internal data class RecalledMemory(
    val path: String,
    val section: String?,
    val text: String,
    /** 靠文件别名命中时带上命中的别名,便于排查召回为什么发生;正文/描述命中时为 null */
    val matchedAlias: String? = null,
)

internal object MemoryRecall {
    /** 一次最多带回几条条目 */
    const val MAX_ENTRIES = 8

    /** 带回内容的字符预算(只算条目正文) */
    const val MAX_CHARS = 1200

    /** 查询窗口最多看最近几条用户消息 */
    const val MAX_QUERIES = 3

    /** 同一个文件最多占几条,避免命中一个别名就把名额吃光 */
    const val MAX_PER_FILE = 4

    private const val MIN_QUERY_CHARS = 2
    private const val MIN_MATCH_CJK = 3
    private const val MIN_MATCH_LATIN = 4

    /** 别名可以短(「我妈」两个汉字),但至少两个字 */
    private const val MIN_ALIAS_CJK = 2
    private const val MIN_ALIAS_LATIN = 3

    /** 正文命中:每个字 10 分 */
    private const val ENTRY_CHAR_SCORE = 10

    /**
     * 两个汉字的正文命中(「定投」「香菜」「加仓」这类实体词)单独一档:给 18 分,
     * 低于三字命中的 30 分,也低于别名命中,只用来补漏;两字巧合太多,靠 [NOISE_MATCHES] 挡掉常见虚词组。
     */
    private const val SHORT_MATCH_CJK = 2
    private const val SHORT_MATCH_SCORE = 18

    /** 条目很短时略加分:这条大概率就是专门讲它的 */
    private const val SHORT_ENTRY_BONUS = 2
    private const val SHORT_ENTRY_CHARS = 80

    /** 别名命中:压过普通正文命中,2 个字的正文命中追不上 */
    private const val ALIAS_BASE_SCORE = 26
    private const val ALIAS_CHAR_SCORE = 4

    /** 描述命中:低于正文,只作主题线索 */
    private const val DESC_BASE_SCORE = 14
    private const val DESC_CHAR_SCORE = 2

    /** 描述可以短:它本来就是一句话主题(「投资与理财相关」),两个汉字就算线索 */
    private const val MIN_DESC_CJK = 2
    private const val MIN_DESC_LATIN = 4

    /** 越旧的用户消息权重越低(百分比);索引与查询窗口一致,最后一档是最新的 */
    private val QUERY_DECAY = intArrayOf(35, 60, 100)

    /** 这两个文件已经全文注入,不再重复召回 */
    private val PINNED_PATHS = setOf(MemoryFile.PROFILE_PATH, MemoryFile.PREFERENCES_PATH)

    /**
     * 这些人情/主题目录下的文件标题本身就是用户会说的称呼(「我妈」「二改项目」),缺 aliases 时拿它兜底。
     * topics 及子文件夹也纳入:话题标题(「投资」「工作」)是用户问起的主题词,靠标题召回比漏召回更划算。
     */
    private fun isTitleAliasDirectory(directory: String): Boolean =
        directory == "/people" || directory == "/areas" ||
            directory == "/topics" || directory.startsWith("/topics/")

    /** 纯虚词命中,不算相关 */
    private val FUNCTION_CHARS = "的了是我你他她它这那有和就都很也还说在吗呢吧啊么什没不才把被给让对从到为以及或但而".toSet()

    /** 常见无信息量的两三字组合 */
    private val NOISE_MATCHES = setOf(
        "什么", "怎么", "这个", "那个", "一个", "可以", "不是", "就是", "我们", "你们", "他们",
        "现在", "时候", "问题", "东西", "这样", "那样", "如果", "因为", "所以", "但是", "还是",
        // 两字通道放开后要挡掉的时间词与口语填充词
        "今天", "明天", "昨天", "后天", "最近", "一起", "已经", "一下", "觉得", "知道",
        "应该", "需要", "有点", "多少", "哪里", "自己", "真的", "好像", "其实", "然后",
    )

    /** 一条条目的正文与所属小节标题 */
    private data class Entry(val section: String?, val text: String)

    private data class Scored(val path: String, val section: String?, val text: String,
                              val score: Int, val updatedAt: Long, val matchedAlias: String?)

    /**
     * 单条查询的召回(保留旧签名,内部转成单元素窗口)。
     */
    fun recall(files: List<MemoryFile>, userText: String): List<RecalledMemory> =
        recall(files, userTexts = listOf(userText))

    /**
     * @param userTexts 最近几条用户消息,按时间正序(最后一个是最新的);空串会被忽略
     * @return 命中的记忆条目,按相关度从高到低;无命中返回空列表
     */
    fun recall(files: List<MemoryFile>, userTexts: List<String>): List<RecalledMemory> {
        val queries = userTexts
            .map { normalize(it) }
            .filter { it.length >= MIN_QUERY_CHARS }
            .takeLast(MAX_QUERIES)
        if (queries.isEmpty()) return emptyList()

        val scored = mutableListOf<Scored>()
        for (file in files) {
            if (file.path in PINNED_PATHS) continue
            val entries = parseEntries(file)
            if (entries.isEmpty()) continue

            // 文件级命中:别名/描述提到这个文件,整份文件算相关
            val fileLevel = bestFileLevelHit(file, queries)
            // 条目级命中:正文与用户话的字面重合
            val entryLevel = entries.map { it to bestEntryScore(it.text, queries) }

            for ((entry, score) in entryLevel) {
                val total = maxOf(score, fileLevel.score)
                if (total <= 0) continue
                // 别名/描述压过正文时,把"为什么召回"记成别名
                val alias = if (fileLevel.score > score) fileLevel.alias else null
                scored += Scored(file.path, entry.section, entry.text, total, file.updatedAt, alias)
            }
        }
        if (scored.isEmpty()) return emptyList()

        val out = mutableListOf<RecalledMemory>()
        val perFile = HashMap<String, Int>()
        var usedChars = 0
        scored
            .sortedWith(
                compareByDescending<Scored> { it.score }
                    .thenByDescending { it.updatedAt }   // 同分时新近的优先:只做 tiebreaker,不压命中长度
                    .thenBy { it.path }
            )
            .forEach { item ->
                if (out.size >= MAX_ENTRIES) return@forEach
                val count = perFile[item.path] ?: 0
                if (count >= MAX_PER_FILE) return@forEach
                val text = item.text
                if (out.any { it.path == item.path && it.text == text }) return@forEach
                if (usedChars + text.length > MAX_CHARS && out.isNotEmpty()) return@forEach
                out += RecalledMemory(item.path, item.section, text, item.matchedAlias)
                perFile[item.path] = count + 1
                usedChars += text.length
            }
        return out.take(MAX_ENTRIES)
    }

    /** 别名优先于描述;两者都按多条查询各自的衰减后取最高分 */
    private data class FileLevelHit(val score: Int, val alias: String?)

    private fun bestFileLevelHit(file: MemoryFile, queries: List<String>): FileLevelHit {
        var best = FileLevelHit(0, null)
        val aliases = recallAliases(file).map { it to normalize(it) }.filter { isMeaningfulAlias(it.second) }
        val desc = normalize(file.description)

        for (i in queries.indices) {
            val query = queries[i]
            val decay = decayOf(i, queries.size)

            for ((raw, norm) in aliases) {
                if (!query.contains(norm)) continue
                val score = (ALIAS_BASE_SCORE + norm.length * ALIAS_CHAR_SCORE) * decay / 100
                if (score > best.score) best = FileLevelHit(score, raw)
            }

            if (desc.isNotEmpty()) {
                val matched = longestCommonSubstring(desc, query)
                if (isMeaningfulDesc(matched)) {
                    val score = (DESC_BASE_SCORE + matched.length * DESC_CHAR_SCORE) * decay / 100
                    if (score > best.score) best = FileLevelHit(score, null)
                }
            }
        }
        return best
    }

    private fun bestEntryScore(text: String, queries: List<String>): Int {
        val normEntry = normalize(text)
        var best = 0
        for (i in queries.indices) {
            val matched = longestCommonSubstring(normEntry, queries[i])
            val base = entryMatchScore(matched, text) ?: continue
            val weighted = base * decayOf(i, queries.size) / 100
            if (weighted > best) best = weighted
        }
        return best
    }

    /** 字面重合的得分;两个汉字的实体词走降档通道,虚词组仍算不相关 */
    private fun entryMatchScore(matched: String, text: String): Int? {
        val base = if (isMeaningful(matched)) {
            matched.length * ENTRY_CHAR_SCORE
        } else if (isShortCjkMatch(matched)) {
            SHORT_MATCH_SCORE
        } else {
            return null
        }
        return base + if (text.length <= SHORT_ENTRY_CHARS) SHORT_ENTRY_BONUS else 0
    }

    /**
     * 两个汉字、且不是虚词/噪音词/常见填充词。中文里「定投」「香菜」「加仓」这类实体词就是两个字,
     * 三字门槛会把它们全漏掉。
     */
    private fun isShortCjkMatch(matched: String): Boolean {
        if (matched.length != SHORT_MATCH_CJK) return false
        if (!matched.all { isCjk(it) }) return false
        if (matched in NOISE_MATCHES) return false
        return matched.any { it !in FUNCTION_CHARS }
    }

    /** 参与别名通道的字符串:显式 aliases,加上 people/areas/topics 的标题兜底(重复的只留一份) */
    private fun recallAliases(file: MemoryFile): List<String> {
        val explicit = file.aliases.map { it.trim() }.filter { it.isNotEmpty() }
        if (!isTitleAliasDirectory(file.directory)) return explicit
        val title = file.title.trim()
        if (title.isEmpty() || explicit.any { it.equals(title, ignoreCase = true) }) return explicit
        return explicit + title
    }

    /** index 0 是窗口里最旧的一条,权重最低 */
    private fun decayOf(index: Int, size: Int): Int {
        val offset = (QUERY_DECAY.size - size).coerceAtLeast(0)
        return QUERY_DECAY[(index + offset).coerceIn(0, QUERY_DECAY.size - 1)]
    }

    /** 按行切条目,记住所属小节标题;跳过空行与小节标题本身 */
    private fun parseEntries(file: MemoryFile): List<Entry> {
        val out = mutableListOf<Entry>()
        var section: String? = null
        for (raw in file.body.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                section = line.trimStart('#').trim().ifEmpty { null }
                continue
            }
            val text = stripEntryPrefix(line)
            if (text.length < MIN_MATCH_CJK) continue
            out += Entry(section, text)
        }
        return out
    }

    /** 只保留字母与数字(CJK 也算字母),用来做与标点无关的匹配 */
    private fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c.isLetterOrDigit()) append(c.lowercaseChar())
        }
    }

    /** 去掉列表符号与 `[stated]` 标记,只留条目正文 */
    private fun stripEntryPrefix(line: String): String = line
        .replace(Regex("""^([-*+]|\d+[.)])\s+"""), "")
        .replace(Regex("""^\[stated\]\s*""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun isMeaningful(matched: String): Boolean {
        if (matched.isEmpty()) return false
        if (matched in NOISE_MATCHES) return false
        if (matched.all { it in FUNCTION_CHARS }) return false
        val hasCjk = matched.any { isCjk(it) }
        return if (hasCjk) matched.length >= MIN_MATCH_CJK else matched.length >= MIN_MATCH_LATIN
    }

    /** 别名比正文宽松:两个汉字就算命中,但仍要挡掉虚词与噪音词 */
    private fun isMeaningfulAlias(normalizedAlias: String): Boolean {
        if (normalizedAlias.isEmpty()) return false
        if (normalizedAlias in NOISE_MATCHES) return false
        if (normalizedAlias.all { it in FUNCTION_CHARS }) return false
        val hasCjk = normalizedAlias.any { isCjk(it) }
        return if (hasCjk) normalizedAlias.length >= MIN_ALIAS_CJK else normalizedAlias.length >= MIN_ALIAS_LATIN
    }

    /** 描述同理:主题词两个汉字就够,但仍要挡虚词与噪音词 */
    private fun isMeaningfulDesc(matched: String): Boolean {
        if (matched.isEmpty()) return false
        if (matched in NOISE_MATCHES) return false
        if (matched.all { it in FUNCTION_CHARS }) return false
        val hasCjk = matched.any { isCjk(it) }
        return if (hasCjk) matched.length >= MIN_DESC_CJK else matched.length >= MIN_DESC_LATIN
    }

    private fun isCjk(c: Char): Boolean = c.code in 0x3400..0x9FFF || c.code in 0xF900..0xFAFF

    /** 最长公共子串(两行滚动 DP,记忆条目都很短,成本可忽略) */
    private fun longestCommonSubstring(a: String, b: String): String {
        if (a.isEmpty() || b.isEmpty()) return ""
        var bestLen = 0
        var bestEnd = 0
        var prev = IntArray(b.length + 1)
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                if (a[i - 1] == b[j - 1]) {
                    cur[j] = prev[j - 1] + 1
                    if (cur[j] > bestLen) {
                        bestLen = cur[j]
                        bestEnd = i
                    }
                } else {
                    cur[j] = 0
                }
            }
            val swap = prev
            prev = cur
            cur = swap
            cur.fill(0)
        }
        return if (bestLen == 0) "" else a.substring(bestEnd - bestLen, bestEnd)
    }
}
