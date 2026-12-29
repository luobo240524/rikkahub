package me.rerere.rikkahub.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 唤醒任务登记表：记录所有唤醒任务（进行中/已触发/已取消），
 * 供 query_wake_records 工具查询。按 taskKey 去重（REPLACE 语义）。
 */
@Serializable
data class WakeRecord(
    val taskKey: String,
    val conversationId: String,
    val assistantId: String,
    val note: String,
    val type: String,          // once / daily / weekly / monthly
    val fireAt: Long,          // 预计触发时间（循环=下一次）
    val status: String,        // PENDING / FIRED / CANCELLED
    val createdAt: Long,
    val updatedAt: Long,
)

class WakeRegistry(private val recordsFile: File) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val lock = Any()

    /** r429：每助手保留的最新记录条数（超出只裁终态记录，进行中的永不裁） */
    private val assistantQuota = 200

    private fun load(): MutableList<WakeRecord> = runCatching {
        json.decodeFromString<List<WakeRecord>>(recordsFile.readText()).toMutableList()
    }.getOrElse { mutableListOf() }.also { records ->
        // 僵尸清理：RETRYING 超过 2 小时无活动 → 已放弃
        // （重试链可能因应用重启/装包等中断，登记表状态没人更新，一直挂在重试中）
        val now = System.currentTimeMillis()
        val hasStale = records.any {
            it.status == "RETRYING" && now - it.updatedAt > 2 * 60 * 60 * 1000L
        }
        if (hasStale) {
            val fixed = records.map { r ->
                if (r.status == "RETRYING" && now - r.updatedAt > 2 * 60 * 60 * 1000L) {
                    r.copy(status = "FAILED", updatedAt = now)
                } else r
            }
            save(fixed)
            records.clear()
            records.addAll(fixed)
            android.util.Log.i("WakeRegistry", "swept stale RETRYING records to FAILED")
        }
    }

    private fun save(records: List<WakeRecord>) {
        runCatching {
            recordsFile.parentFile?.mkdirs()
            // 先写临时文件再原子改名：避免写一半被并发读/进程死亡截断，
            // 半截 JSON 会让下次 load() 解析失败返回空表， subsequent save 直接清空全部记录
            val tmp = File(recordsFile.parentFile, recordsFile.name + ".tmp")
            tmp.writeText(json.encodeToString(records.sortedByDescending { it.updatedAt }))
            if (!tmp.renameTo(recordsFile)) {
                recordsFile.writeText(tmp.readText())
                tmp.delete()
            }
            android.util.Log.i("WakeRegistry", "saved ${records.size} records to ${recordsFile.name}")
        }.onFailure {
            android.util.Log.w("WakeRegistry", "WRITE FAILED", it)
        }
    }

    /** 新增/更新登记（同 taskKey 覆盖）。
     *  r429 修复：旧实现 takeLast(200) 在「按 updatedAt 降序保存」的文件上保留的是最旧的 200 条，
     *  每次新增都把最新的记录（刚安排/刚触发的）裁掉——「唤醒记录凭空消失」的根因。
     *  现改为：每助手保留最新 200 条；超出时只从该助手最早的 FIRED/CANCELLED/FAILED 裁起，
     *  进行中的任务（PENDING/RETRYING，含循环）永不裁。全部变更加锁防并发丢写。 */
    fun record(record: WakeRecord) {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.taskKey == record.taskKey }
            if (idx >= 0) records[idx] = record else records.add(record)
            save(trimByAssistantQuota(records))
        }
    }

    /** 每助手配额裁剪：超出配额时，从该助手最早的终态记录（FIRED/CANCELLED/FAILED）开始裁 */
    private fun trimByAssistantQuota(records: List<WakeRecord>): List<WakeRecord> {
        val dropped = mutableSetOf<String>()
        for ((_, list) in records.groupBy { it.assistantId }) {
            var over = list.size - assistantQuota
            if (over <= 0) continue
            for (r in list.filter {
                    it.status == "FIRED" || it.status == "CANCELLED" || it.status == "FAILED"
                }.sortedBy { it.updatedAt }) {
                if (over <= 0) break
                dropped.add(r.taskKey)
                over--
            }
        }
        return if (dropped.isEmpty()) records else records.filterNot { it.taskKey in dropped }
    }

    /** 触发完成；r496:用户取消是终态，不能被触发/失败路径盖回去；返回是否真的写入 */
    fun markFired(taskKey: String): Boolean {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.taskKey == taskKey }
            if (idx < 0) return false
            val current = records[idx]
            if (current.status == "CANCELLED" || current.status == "FAILED") return false
            records[idx] = current.copy(status = "FIRED", updatedAt = System.currentTimeMillis())
            save(records)
            return true
        }
    }

    /** 取消（note 为空 = 全部；否则事项包含关键词且状态为 PENDING/RETRYING 的标记取消）。
     *  返回被取消记录的 taskKey 列表，供调用方按 key 精确取消 WorkManager 排程。 */
    fun markCancelled(conversationId: String, keyword: String): List<String> {
        val cancelledKeys = mutableListOf<String>()
        synchronized(lock) {
            val records = load()
            val updated = records.map { r ->
                if (r.conversationId == conversationId &&
                    (r.status == "PENDING" || r.status == "RETRYING") &&
                    (keyword.isBlank() || r.note.contains(keyword))
                ) {
                    cancelledKeys.add(r.taskKey)
                    r.copy(status = "CANCELLED", updatedAt = System.currentTimeMillis())
                } else r
            }
            if (cancelledKeys.isNotEmpty()) save(updated)
        }
        return cancelledKeys
    }

    fun markAllCancelled(conversationId: String): List<String> = markCancelled(conversationId, "")

    /** 按 taskKey 精确取消一个进行中的任务(唤醒台账手动取消用);返回是否命中 */
    fun markCancelledByTaskKey(taskKey: String): Boolean =
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst {
                it.taskKey == taskKey && (it.status == "PENDING" || it.status == "RETRYING")
            }
            if (idx < 0) {
                false
            } else {
                records[idx] = records[idx].copy(
                    status = "CANCELLED",
                    updatedAt = System.currentTimeMillis(),
                )
                save(records)
                true
            }
        }

    /**
     * 同一事项只保留最新一条：取消该会话里 note 完全相同的进行中任务（PENDING/RETRYING）。
     * note 用精确匹配，避免「喝水」误伤「喝水提醒」；返回被取消的 taskKey 供取消 WorkManager。
     */
    fun markCancelledExactNote(
        conversationId: String,
        note: String,
        exceptTaskKey: String? = null,
    ): List<String> {
        if (note.isBlank()) return emptyList()
        val cancelledKeys = mutableListOf<String>()
        synchronized(lock) {
            val records = load()
            val updated = records.map { r ->
                if (r.conversationId == conversationId &&
                    r.note == note &&
                    r.taskKey != exceptTaskKey &&
                    (r.status == "PENDING" || r.status == "RETRYING")
                ) {
                    cancelledKeys.add(r.taskKey)
                    r.copy(status = "CANCELLED", updatedAt = System.currentTimeMillis())
                } else r
            }
            if (cancelledKeys.isNotEmpty()) save(updated)
        }
        return cancelledKeys
    }

    /** 生成失败进入重试；已取消/已放弃的任务不允许被重试链拉回；返回是否写入 */
    fun markRetrying(taskKey: String): Boolean = updateStatus(taskKey, "RETRYING", setOf("PENDING", "RETRYING"))

    /** 重试耗尽 / 超时放弃；返回是否写入 */
    fun markFailed(taskKey: String): Boolean = updateStatus(taskKey, "FAILED", setOf("PENDING", "RETRYING", "FIRED"))

    private fun updateStatus(taskKey: String, status: String, allowedFrom: Set<String>): Boolean {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.taskKey == taskKey }
            if (idx < 0) return false
            val current = records[idx]
            // r496:取消是终态——任何路径都不得覆盖 CANCELLED
            if (current.status == "CANCELLED" || current.status !in allowedFrom) return false
            records[idx] = current.copy(status = status, updatedAt = System.currentTimeMillis())
            save(records)
            return true
        }
    }

    /** 循环续期/改期重新置为待触发（fireAt=下一次触发时间）；已取消/已放弃的不得复活；返回是否写入 */
    fun markPending(taskKey: String, fireAt: Long): Boolean {
        synchronized(lock) {
            val records = load()
            val idx = records.indexOfFirst { it.taskKey == taskKey }
            if (idx < 0) return false
            val current = records[idx]
            if (current.status == "CANCELLED" || current.status == "FAILED") return false
            records[idx] = current.copy(
                status = "PENDING",
                fireAt = fireAt,
                updatedAt = System.currentTimeMillis(),
            )
            save(records)
            return true
        }
    }

    /** 查询单个任务状态（供重试入口检查：已取消的任务不再重试） */
    fun statusOf(taskKey: String): String? =
        synchronized(lock) {
            load().firstOrNull { it.taskKey == taskKey }?.status
        }

    fun list(conversationId: String? = null, assistantId: String? = null): List<WakeRecord> =
        synchronized(lock) {
            load().filter {
                (conversationId == null || it.conversationId == conversationId) &&
                    (assistantId == null || it.assistantId == assistantId)
            }
        }
}
