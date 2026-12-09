package me.rerere.rikkahub.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 数值变动档案(r435):把「每个值为什么变」记下来,用户要求完全透明。
 *
 * 记录内容 = 每次状态施加/驱力结算时,逐 key 的 before→after(差值 <0.001 的 key 不记)。
 * 数据来源标记(src):
 *  - 时间结算   DriveEngine.settle(settleOnRead 入口)
 *  - 聊天满足   applyRound(按内容深度打折)
 *  - 情绪事件   emotionDeltas(评价器算出的情绪接到驱力/情绪状态)
 *  - 活动解压   applyActivityRelief(看书/花园/宠物/日记)
 *  - 情绪状态   AffectRecorder.apply 的 valence/arousal/dominance/mood/baseline 衰减+吸收
 *  - 关系账本   RelationshipEngine.apply(trust/intimacy/debt)
 *  - 清零      用户手动回归初始值
 *
 * 存储:每助手一个 JSON 文件(避免全局单文件的裁剪方向坑,r429 教训),
 * 最多保留 400 条,超出裁最旧。写盘 synchronized + 临时文件 + 原子 rename。
 */
@Serializable
data class AffectLedgerEntry(
    val t: Long,                      // 时间戳 ms
    val src: String,                  // 来源标记(见类注释)
    val keys: Map<String, List<Float>>, // key -> [before, after](3 位小数)
    val note: String = "",            // 人话备注(如「心疼0.44·冲着你」「深度0.62」)
)

class AffectLedger(private val baseDir: File) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val locks = ConcurrentHashMap<String, Any>()

    companion object {
        private const val KEEP = 400
        private const val MIN_DELTA = 0.001f
        private fun fmt(v: Float): Float = Math.round(v * 1000f) / 1000f
    }

    private fun fileFor(subject: String): File =
        File(baseDir.apply { mkdirs() }, "$subject.json")

    private fun load(subject: String): MutableList<AffectLedgerEntry> = runCatching {
        json.decodeFromString<List<AffectLedgerEntry>>(fileFor(subject).readText()).toMutableList()
    }.getOrElse { mutableListOf() } // 半截 JSON → 空表(文件原子写使该概率极低)

    private fun save(subject: String, entries: List<AffectLedgerEntry>) {
        val f = fileFor(subject)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(json.encodeToString(entries.takeLast(KEEP)))
        if (!tmp.renameTo(f)) {
            f.delete(); tmp.renameTo(f)
        }
    }

    /** 记一次变动:只记 |after-before| ≥ 0.001 的 key;全为 0 则不落条目 */
    fun record(
        subject: String,
        src: String,
        before: Map<String, Float>,
        after: Map<String, Float>,
        note: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val changed = after.mapNotNull { (k, a) ->
            val b = before[k] ?: return@mapNotNull null
            if (kotlin.math.abs(a - b) < MIN_DELTA) null else k to listOf(fmt(b), fmt(a))
        }.toMap()
        if (changed.isEmpty()) return
        val lock = locks.computeIfAbsent(subject) { Any() }
        synchronized(lock) {
            val entries = load(subject)
            entries.add(AffectLedgerEntry(t = nowMs, src = src, keys = changed, note = note))
            save(subject, entries)
        }
    }

    /** 记一条无数值变化的标记条目(如「清零」),绕过空变化过滤 */
    fun mark(subject: String, src: String, note: String, nowMs: Long = System.currentTimeMillis()) {
        val lock = locks.computeIfAbsent(subject) { Any() }
        synchronized(lock) {
            val entries = load(subject)
            entries.add(AffectLedgerEntry(t = nowMs, src = src, keys = emptyMap(), note = note))
            save(subject, entries)
        }
    }

    /** 读档案(新的在前);limit=0 取全部 */
    fun list(subject: String, limit: Int = 0): List<AffectLedgerEntry> {
        val lock = locks.computeIfAbsent(subject) { Any() }
        return synchronized(lock) {
            val e = load(subject)
            e.reverse(); if (limit > 0) e.take(limit) else e
        }
    }

    /** 清空某助手的档案(清零回归初始值时用) */
    fun clear(subject: String) {
        val lock = locks.computeIfAbsent(subject) { Any() }
        synchronized(lock) {
            fileFor(subject).delete()
        }
    }
}
