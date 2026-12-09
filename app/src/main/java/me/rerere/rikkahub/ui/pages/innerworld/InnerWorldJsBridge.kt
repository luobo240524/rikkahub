package me.rerere.rikkahub.ui.pages.innerworld

import android.webkit.JavascriptInterface
import kotlinx.coroutines.runBlocking
import me.rerere.ai.core.MessageRole
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.innerworld.DriveDTO
import me.rerere.rikkahub.data.innerworld.DriveEngine
import me.rerere.rikkahub.data.innerworld.DreamDTO
import me.rerere.rikkahub.data.innerworld.InnerWorldState
import me.rerere.rikkahub.data.innerworld.MarkDTO
import me.rerere.rikkahub.data.innerworld.MixedDTO
import me.rerere.rikkahub.data.innerworld.PlaneWordDTO
import me.rerere.rikkahub.data.innerworld.ThoughtsDTO
import me.rerere.rikkahub.data.innerworld.WallNoteDTO
import me.rerere.rikkahub.data.readtogether.ReadTogetherRepository
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.vitals.VitalsEngine
import me.rerere.rikkahub.data.vitals.VitalsTagParser
import me.rerere.rikkahub.data.vitals.VitalsVadDict
import me.rerere.rikkahub.service.AffectLedger
import me.rerere.rikkahub.service.DreamGenerator
import me.rerere.rikkahub.service.InnerWorldRecorder
import me.rerere.rikkahub.service.VitalsRecorder
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.math.roundToInt
import kotlin.uuid.Uuid

/** 戳心返回(bpm 已含 +9 上头;bubble=TA 的回应,页面直接展示) */
@kotlinx.serialization.Serializable
private data class PokeResult(val bpm: Int, val bubble: String)

/**
 * 「内心世界」JS 桥:页面通过 window.AndroidInner 调用(WebViewState.interfaces 注入)。
 * 与 WorldJsBridge 同规矩:每个 @JavascriptInterface 方法在 JavaBridge 线程 runBlocking,
 * 返回该页最新状态 JSON(单一往返);错误折成 {"error":...} 不让桥线程崩。
 * 所有数值来自真实引擎:驱力 decay-on-read 结算、邮戳从 vital_pulses 派生、
 * 星云词=邮戳词×VAD词典坐标、轨迹=脉冲重放、常说词=最近聊天真统计。
 */
class InnerWorldJsBridge(
    private val assistantId: String,
    private val assistantUuid: Uuid,
    private val assistantName: String,
    private val userAlias: String,
    themeLabel: String, // discoverTheme id → 中文 label(与页面八套色键一致)
    safeTopCss: Float = 0f, // 状态栏高度(换算成 WebView CSS px),页面顶栏据此让位
    private val recorder: InnerWorldRecorder,
    private val vitalsRecorder: VitalsRecorder,
    private val vitalsDAO: VitalsDAO,
    private val conversationRepo: ConversationRepository,
    private val readTogether: ReadTogetherRepository,
    private val dreamGenerator: DreamGenerator,
    private val affectLedger: AffectLedger, // r435:数值变动档案
) {
    var onNav: ((String) -> Unit)? = null
    var onBack: (() -> Unit)? = null

    // WebView 池化复用时主题/安全区可能变化,桥实例常驻,字段需可更新
    @Volatile
    private var themeLabel: String = themeLabel

    @Volatile
    private var safeTopCss: Float = safeTopCss

    fun updateChrome(themeLabel: String, safeTopCss: Float) {
        this.themeLabel = themeLabel
        this.safeTopCss = safeTopCss
    }

    private fun err(e: Throwable): String =
        JsonInstant.encodeToString(mapOf("error" to (e.message ?: "error")))

    // ================= 状态快照 =================

    @JavascriptInterface
    fun getState(page: String): String = runBlocking {
        runCatching { JsonInstant.encodeToString(buildState(page)) }.getOrElse { err(it) }
    }

    /** 页面跳转走原生 loadUrl(主线程回调) */
    @JavascriptInterface
    fun nav(page: String) {
        runCatching { onNav?.invoke(page) }
    }

    /** 梦境页懒生成:今天还没梦时触发一次,立即返回当前状态,页面轮询 getState 看进度 */
    @JavascriptInterface
    fun requestDream(): String = requestDreamInternal(retry = false)

    /** 梦境页「再试一次」:允许对今天失败过的一次重新调模型 */
    @JavascriptInterface
    fun retryDream(): String = requestDreamInternal(retry = true)

    private fun requestDreamInternal(retry: Boolean): String = runCatching {
        dreamGenerator.request(assistantUuid, "dreams-page", retry = retry)
        JsonInstant.encodeToString(dreamGenerator.status(assistantId))
    }.getOrElse { err(it) }

    /** 页面内「←」回退 */
    @JavascriptInterface
    fun back() {
        runCatching { onBack?.invoke() }
    }

    /** 戳心:打一次真实脉冲 + 返回新心跳与一句回话 */
    @JavascriptInterface
    fun poke(): String = runBlocking {
        runCatching {
            val subject = assistantId
            vitalsRecorder.pulse(
                subject = subject,
                kind = "poke",
                valenceDelta = 0.005f,
                arousalDelta = 0.03f,
                label = "被戳了一下心",
            )
            val snap = vitalsRecorder.currentSnapshot(subject)
            val bubble = POKE_LINES.random()
            JsonInstant.encodeToString(PokeResult(bpm = minOf(128, snap.bpm + 9), bubble = bubble))
        }.getOrElse { err(it) }
    }

    /** 打开念头页 → 未读清零 */
    @JavascriptInterface
    fun markThoughtsRead() {
        runCatching { recorder.markThoughtsRead(assistantId) }
    }

    /** r435:某股驱力的变动档案(新的在前,最近 12 条),驱力键盘按下一股时拉取 */
    @JavascriptInterface
    fun getDriveLedger(key: String): String = runBlocking {
        runCatching {
            val entries = affectLedger.list(assistantId)
                .filter { it.keys.containsKey(key) }
                .take(12)
            JsonInstant.encodeToString(entries)
        }.getOrElse { err(it) }
    }

    private suspend fun buildState(page: String): InnerWorldState {
        val snap = recorder.snapshot(assistantId)
        val asleep = snap.vitals.asleep
        val driveRows = runCatching { recorder.driveRows(assistantId) }.getOrDefault(emptyList())
        val drives = DriveEngine.DRIVES.map { d ->
            val row = driveRows.firstOrNull { it.key == d.key }
            DriveDTO(
                key = d.key,
                label = d.label,
                value = snap.values[d.key] ?: 0f,
                trend = row?.trend ?: 0,
                note = DriveEngine.noteOf(d.key),
            )
        }
        val top = snap.top?.let { t ->
            drives.firstOrNull { it.key == t.key }
        }
        val doing = runCatching { readTogether.currentBook() }.getOrNull()?.let { "在读书" }
        val sub = buildString {
            append("刚刚更新")
            doing?.let { append(" · ").append(it) }
            if (asleep) append(" · 睡着了")
        }
        val thoughts = snap.thoughts
        val lines = thoughts.filter { it.source == "voice" }.take(3).map { it.text }
            .ifEmpty { thoughts.take(3).map { it.text } }
        val thought = thoughts.firstOrNull { it.source == "thought" }?.text
            ?: thoughts.firstOrNull()?.text
        // 切页「空白期」主要耗在这两处重派生:常说词要扫最近 3 个会话、轨迹要重放 24h 脉冲。
        // 只有星图页用 say/trail/planeWords,邮戳只有 radio/stars 用;其余页跳过,缩短 getState。
        val needsMarks = page == "radio" || page == "stars"
        val needsStars = page == "stars"
        val marks = if (needsMarks) snap.marks.map { m ->
            val vad = VitalsVadDict.lookup(m.word)
            MarkDTO(
                word = m.word,
                at = recorder.formatMarkTime(m.at),
                weight = m.weight,
                why = m.why,
                n = m.n,
                v = vad?.v ?: 0.1f,
                a = vad?.a ?: 0.3f,
            )
        } else emptyList()
        val latestDream = snap.dreams.firstOrNull()
        val dreamStatus = dreamGenerator.status(assistantId)
        return InnerWorldState(
            page = page,
            name = assistantName,
            sub = sub,
            asleep = asleep,
            theme = themeLabel,
            scale = SCALE,
            at = scaleIndexOf(snap.emotionWord),
            intensity = snap.intensity,
            bpm = snap.vitals.bpm,
            breathText = snap.vitals.breath,
            breathPerMin = (10 + 8 * snap.arousal).roundToInt(),
            mixed = snap.mixed?.let { MixedDTO(a = it.aLabel, b = it.bLabel, name = it.name) },
            sec = snap.safety,
            conf = snap.confidence,
            mood = snap.moodBase,
            valence = snap.valence,
            arousal = snap.arousal,
            marks = marks,
            drives = drives,
            top = top,
            thoughts = ThoughtsDTO(
                lines = lines,
                thought = thought,
                unread = snap.unread,
                count = snap.thoughtTotal, // 库内真实总数(不再被快照截断)
                wall = thoughts.map { // 全量下发,墙在页面侧按 6 条一页翻
                    WallNoteDTO(text = it.text, t = recorder.formatMarkTime(it.createdAt))
                },
            ),
            dreams = snap.dreams.take(5).map {
                DreamDTO(at = recorder.formatMarkTime(it.createdAt), text = it.text)
            },
            dreamToday = latestDream != null && DreamGenerator.isToday(latestDream.createdAt),
            dreamStatus = dreamStatus.phase,
            dreamMessage = dreamStatus.message,
            say = if (needsStars) topSayWords() else emptyList(),
            // 星云词只收真情绪词:「⚠️本轮没收到自评」这类观测噪音不进(与 VitalsPage 同口径)
            planeWords = if (needsStars) {
                marks.filter { !it.word.startsWith("⚠️") }.take(8)
                    .map { PlaneWordDTO(w = it.word, v = it.v, a = it.a, t = it.at, cause = it.why) }
            } else emptyList(),
            trail = if (needsStars) trailPoints() else emptyList(),
            safeTop = safeTopCss,
        )
    }

    private fun scaleIndexOf(word: String): Int =
        SCALE.indexOf(word).takeIf { it >= 0 } ?: 3

    private val SCALE = listOf("平静", "开心", "心动", "想念", "委屈", "低落", "生气")

    private val POKE_LINES = listOf("诶?戳我干嘛~", "别戳啦……痒。", "再戳就要跳更快了哦")

    // ================= 真实派生数据 =================

    /**
     * 最近常说词:最近 3 个会话里 TA 的消息做中文二元组词频统计(真统计,非词库)。
     * 停用词表过滤高频虚词,只收出现 ≥3 次的,取前 5。
     */
    private suspend fun topSayWords(): List<String> = runCatching {
        val convs = conversationRepo.getRecentConversations(assistantUuid, 3)
        val text = convs.flatMap { it.currentMessages }
            .filter { it.role == MessageRole.ASSISTANT }
            .joinToString("") { VitalsTagParser.stripTag(it.toText()) }
        if (text.length < 40) return emptyList()
        val cleaned = text.replace(Regex("<[^>]*>"), " ")
            .replace(Regex("[^\\u4e00-\\u9fa5]"), " ")
        val stop = setOf(
            "的话", "我们", "你们", "自己", "什么", "这个", "那个", "没有", "就是", "可以",
            "因为", "所以", "但是", "如果", "现在", "时候", "知道", "觉得", "已经", "这么",
            "那么", "一下", "一些", "有点", "真的", "可能", "不过", "还是", "一个", "一样",
            "怎么", "这样", "那样", "然后", "应该", "需要", "不用", "不是", "会说", "说说",
            "今天", "明天", "昨天", "晚上", "早上", "下午", "上午", "总是", "其实", "感觉",
        )
        // 白名单:含虚词字但本身就是甜词/高频实词的组合,优先放行(不然会被下面的单字表误杀)
        val keep = setOf("想你", "想我", "想念", "一直", "一起", "好梦", "陪我", "陪你", "等你", "抱抱", "晚安", "聊天", "心动")
        // 单字虚词:二元组任一字命中即丢弃(挡「了X/X的/在你/一会儿」这类跨词碎片);
        // 刻意不含 想/一/好/和/对/跟——会误杀 想你/一直/好梦/和你 这类词,已并入白名单口径
        val stopChars = setOf(
            '的', '了', '在', '是', '我', '你', '他', '她', '它', '吗', '呢', '吧', '啊',
            '呀', '哦', '嗯', '哈', '不', '有', '个', '人', '这', '那', '就', '也',
            '都', '还', '很', '会', '能', '说', '到', '为', '把', '让', '被', '从', '而',
            '于', '上', '下', '里', '外', '去', '过', '太', '才', '只', '更', '别', '再',
            '又', '要', '真', '儿', '们', '地', '得',
        )
        val counts = HashMap<String, Int>()
        for (token in cleaned.split(" ").filter { it.length >= 2 }) {
            for (i in 0..token.length - 2) {
                val bg = token.substring(i, i + 2)
                if (bg in stop) continue
                if (bg !in keep && (bg[0] in stopChars || bg[1] in stopChars)) continue
                counts[bg] = (counts[bg] ?: 0) + 1
            }
        }
        counts.entries.filter { it.value >= 3 }
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }
    }.getOrDefault(emptyList())

    /**
     * 24h 情绪轨迹:从 moodBase 起点正向重放 vital_pulses(时间衰减+脉冲叠加),
     * 均匀采样 12 点(含此刻)——与 VitalsVM 曲线同一套可追溯公式。
     */
    private suspend fun trailPoints(): List<List<Float>> = runCatching {
        val now = System.currentTimeMillis()
        val since = now - 24L * 3600_000L
        val pulses = vitalsDAO.pulsesSince(assistantId, since)
        val moodBase = vitalsDAO.getState(assistantId)?.moodBase ?: 0f
        var v = moodBase
        var a = 0f
        var lastT = since
        val samples = mutableListOf<Pair<Float, Float>>()
        for (p in pulses) {
            val decayed = VitalsEngine.decay(arousal = a, valence = v, moodBase = moodBase, nowMs = p.createdAt, updatedAtMs = lastT)
            a = decayed.first; v = decayed.second
            v = (v + p.valenceDelta).coerceIn(-1f, 1f)
            a = (a + p.arousalDelta).coerceIn(0f, 1f)
            samples.add(v to a)
            lastT = p.createdAt
        }
        val decayed = VitalsEngine.decay(arousal = a, valence = v, moodBase = moodBase, nowMs = now, updatedAtMs = lastT)
        samples.add(decayed.second to decayed.first)
        if (samples.isEmpty()) return emptyList()
        // 线性插值均匀采样 12 点
        val out = mutableListOf<List<Float>>()
        for (i in 0 until 12) {
            val pos = i / 11.0 * (samples.size - 1)
            val lo = pos.toInt()
            val hi = minOf(samples.size - 1, lo + 1)
            val frac = pos - lo
            val vI = samples[lo].first + (samples[hi].first - samples[lo].first) * frac.toFloat()
            val aI = samples[lo].second + (samples[hi].second - samples[lo].second) * frac.toFloat()
            out.add(listOf(vI, aI))
        }
        out
    }.getOrDefault(emptyList())
}
