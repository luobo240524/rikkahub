package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val WAKE_PROPOSAL_PENDING = "PENDING"
const val WAKE_PROPOSAL_CONFIRMED = "CONFIRMED"
const val WAKE_PROPOSAL_IGNORED = "IGNORED"

/**
 * 助手提出的待确认唤醒（r496）。
 * 模型输出 <wake .../> 后不再直接排程：先落一条提议并在聊天里显示确认卡片/弹窗，
 * 用户确认后才真正入队，忽略则只写隐藏备注告知助手。
 */
@Serializable
data class WakeProposal(
    val id: String,
    val conversationId: String,
    val assistantId: String,
    val taskKey: String,
    val note: String,
    val type: String, // once / daily / weekly / monthly
    val minutes: Long = 0L,
    val day: Int = 0,
    val hour: Int = 0,
    val minute: Int = 0,
    val rawTag: String,
    val fireAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val status: String = WAKE_PROPOSAL_PENDING,
    val resolvedAt: Long = 0L,
) {
    fun typeLabel(): String = when (type) {
        "daily" -> "每天循环"
        "weekly" -> "每周循环"
        "monthly" -> "每月循环"
        else -> "一次性"
    }

    fun scheduleLabel(): String {
        val hm = "%02d:%02d".format(hour, minute)
        return when (type) {
            "once" -> {
                val time = Instant.ofEpochMilli(fireAt)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
                "${minutes} 分钟后（约 $time）"
            }
            "daily" -> "每天 $hm"
            "weekly" -> "每周${"一二三四五六日".getOrNull(day - 1) ?: day.toString()} $hm"
            "monthly" -> "每月 $day 日 $hm"
            else -> hm
        }
    }

    fun summaryLabel(): String =
        "待确认唤醒：${scheduleLabel()}｜事项：${note.ifBlank { "（未填写事项）" }}"
}

/** 待确认唤醒的持久化存储；revision 递增驱动聊天卡片/弹窗刷新 */
class WakeProposalStore(private val proposalsFile: File) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val lock = Any()
    private var cache: MutableList<WakeProposal>? = null
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun load(): MutableList<WakeProposal> {
        cache?.let { return it }
        val loaded = runCatching {
            json.decodeFromString<List<WakeProposal>>(proposalsFile.readText()).toMutableList()
        }.getOrElse { mutableListOf() }
        cache = loaded
        return loaded
    }

    private fun persist(records: List<WakeProposal>) {
        runCatching {
            proposalsFile.parentFile?.mkdirs()
            // 先写临时文件再改名，避免半截 JSON 让下次 load 丢失全部提议
            val tmp = File(proposalsFile.parentFile, proposalsFile.name + ".tmp")
            tmp.writeText(json.encodeToString(records.sortedByDescending { it.updatedAt }))
            if (!tmp.renameTo(proposalsFile)) {
                proposalsFile.writeText(tmp.readText())
                tmp.delete()
            }
            _revision.value += 1
        }.onFailure {
            android.util.Log.w("WakeProposalStore", "WRITE FAILED", it)
        }
    }

    fun add(proposal: WakeProposal) {
        synchronized(lock) {
            val records = load()
            records.removeAll { it.id == proposal.id }
            records.add(proposal)
            persist(records)
        }
    }

    fun update(proposal: WakeProposal) {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.id == proposal.id }
            if (idx >= 0) records[idx] = proposal else records.add(proposal)
            persist(records)
        }
    }

    fun resolve(id: String, status: String, nowMs: Long = System.currentTimeMillis(), fireAt: Long? = null): WakeProposal? {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.id == id }
            if (idx < 0) return null
            val current = records[idx]
            if (current.status != WAKE_PROPOSAL_PENDING) return null
            val updated = current.copy(
                status = status,
                updatedAt = nowMs,
                resolvedAt = nowMs,
                fireAt = fireAt ?: current.fireAt,
            )
            records[idx] = updated
            persist(records)
            return updated
        }
    }

    fun find(id: String): WakeProposal? = synchronized(lock) {
        load().firstOrNull { it.id == id }
    }

    fun pending(conversationId: String): List<WakeProposal> = synchronized(lock) {
        load()
            .filter { it.conversationId == conversationId && it.status == WAKE_PROPOSAL_PENDING }
            .sortedBy { it.createdAt }
    }

    fun findPendingByTaskKey(conversationId: String, taskKey: String): WakeProposal? = synchronized(lock) {
        load().firstOrNull {
            it.conversationId == conversationId &&
                it.taskKey == taskKey &&
                it.status == WAKE_PROPOSAL_PENDING
        }
    }

    fun list(conversationId: String? = null): List<WakeProposal> = synchronized(lock) {
        load().filter { conversationId == null || it.conversationId == conversationId }
    }
}
