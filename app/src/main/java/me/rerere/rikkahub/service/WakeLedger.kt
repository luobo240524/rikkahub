package me.rerere.rikkahub.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 唤醒记录台账(r436):所有形式的唤醒——无论进不进聊天层面——都记一笔。
 * 用户要求完全透明:模型什么时候被唤醒、唤醒后做了什么(静默/失败/什么都不做也写上)。
 *
 * src(唤醒形式):
 *  - 唤醒事项   到点/循环任务触发(AutonomousWakeWorker → triggerAutonomousWake)
 *  - 静默提醒   满 idleNotifyMinutes 无新消息(triggerIdleNotify)
 *  - 驱力冲顶   想她/偏爱/牵挂 ≥90(triggerDriveNotify)
 *  - 自主活动   驱力过线 TA 自己做事,输出被抑制不进聊天(triggerAutonomousActivity)
 *  - 唤醒上限   每日 FIRED 数超 wakeDailyLimit,本轮被拦
 *
 * outcome(唤醒后做了什么):
 *  - 触发       已进入生成流程(结果见后续条目)
 *  - 已回复     生成成功,消息进了聊天
 *  - 由TA自定   requireVisibleReply=false 的轮(静默提醒),开口与否模型自己定
 *  - 未进聊天   自主活动/抑制输出轮,只在世界页/念头墙留痕
 *  - 失败重试   生成失败进入重试链
 *  - 失败放弃   重试耗尽或被取消
 *  - 被上限拦截 每日上限/长文模式等未进入生成
 *
 * 存储:每助手一个 JSON 文件(filesDir/wake_ledger/),最多 400 条,超出裁最旧;
 * 写盘 synchronized + 临时文件 + 原子 rename(r429 模板)。
 */
@Serializable
data class WakeLedgerEntry(
    val t: Long,
    val src: String,
    val outcome: String,
    val note: String = "",   // 人话:事项内容/哪股驱力/静默时长等
    val detail: String = "", // 补充(重试轮次/上限计数等)
)

class WakeLedger(private val baseDir: File) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val locks = ConcurrentHashMap<String, Any>()

    companion object {
        private const val KEEP = 400
    }

    private fun fileFor(subject: String): File =
        File(baseDir.apply { mkdirs() }, "$subject.json")

    private fun load(subject: String): MutableList<WakeLedgerEntry> = runCatching {
        json.decodeFromString<List<WakeLedgerEntry>>(fileFor(subject).readText()).toMutableList()
    }.getOrElse { mutableListOf() }

    private fun save(subject: String, entries: List<WakeLedgerEntry>) {
        val f = fileFor(subject)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(json.encodeToString(entries.takeLast(KEEP)))
        if (!tmp.renameTo(f)) {
            f.delete(); tmp.renameTo(f)
        }
    }

    fun record(
        subject: String,
        src: String,
        outcome: String,
        note: String = "",
        detail: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val lock = locks.computeIfAbsent(subject) { Any() }
        synchronized(lock) {
            val entries = load(subject)
            entries.add(WakeLedgerEntry(t = nowMs, src = src, outcome = outcome, note = note, detail = detail))
            save(subject, entries)
        }
    }

    /** 读台账(新的在前);limit=0 取全部 */
    fun list(subject: String, limit: Int = 0): List<WakeLedgerEntry> {
        val lock = locks.computeIfAbsent(subject) { Any() }
        return synchronized(lock) {
            val e = load(subject)
            e.reverse(); if (limit > 0) e.take(limit) else e
        }
    }
}
