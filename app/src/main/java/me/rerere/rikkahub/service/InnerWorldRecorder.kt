package me.rerere.rikkahub.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.affect.AffectEngine
import me.rerere.rikkahub.data.db.dao.AffectDAO
import me.rerere.rikkahub.data.db.dao.InnerWorldDAO
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.db.entity.InnerDriveEntity
import me.rerere.rikkahub.data.db.entity.InnerDreamEntity
import me.rerere.rikkahub.data.db.entity.InnerThoughtEntity
import me.rerere.rikkahub.data.innerworld.DriveEngine
import me.rerere.rikkahub.data.innerworld.DriveLexicon
import me.rerere.common.android.Logging
import me.rerere.rikkahub.data.vitals.VitalsEngine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 内心世界打点器:驱力结算/念头落库/梦生成数据的统一入口。
 * 与 VitalsRecorder 同规矩:fire-and-forget(AppScope)+ runCatching 全吞,绝不影响聊天主链路。
 * 只对 innerWorldEnabled=true 的助手被调用(调用方负责判断)。
 * 驱力结算 = decay-on-read(每次读取/事件前先按时间结算落回),复用 vitals 先例。
 */
class InnerWorldRecorder(
    private val innerWorldDAO: InnerWorldDAO,
    private val vitalsDAO: VitalsDAO,
    private val affectDAO: AffectDAO,
    private val affectLedger: AffectLedger, // r435:数值变动档案
    private val appScope: AppScope,
) {
    companion object {
        private const val THOUGHT_KEEP = 50
        private const val DEDUPE_WINDOW_MS = 30_000L
    }

    /**
     * 结算驱力并落回,返回结算后的 key->value 表(读取入口都先调它)。
     * lastInteractionAt 用 vitals_state.updated_at 近似:msg_in 等脉冲每次互动都会刷新它,
     * 没开 vitals 时退化为驱力行自己的 updatedAt(冷落判定偏保守)。
     */
    suspend fun settleOnRead(subject: String): Map<String, Float> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = innerWorldDAO.getDrives(subject)
        val current = rows.associate { it.key to it.value }
        if (current.isEmpty()) return@withContext ensureRows(subject, now).associate { it.key to it.value }
        val updatedAt = rows.minOf { it.updatedAt }
        val vitals = vitalsDAO.getState(subject)
        val settled = DriveEngine.settle(
            current = current,
            nowMs = now,
            updatedAtMs = updatedAt,
            valence = vitals?.valence ?: 0f,
            lastInteractionAtMs = vitals?.updatedAt,
        )
        val hours = (now - updatedAt) / 3600000.0
        writeBack(subject, current, settled, now, "时间结算", "距上次结算 %.1f 小时".format(hours))
        settled
    }

    /** 原始驱力行(桥取 trend 用,未结算) */
    suspend fun driveRows(subject: String): List<InnerDriveEntity> = withContext(Dispatchers.IO) {
        innerWorldDAO.getDrives(subject)
    }

    /**
     * 情绪 → 驱力(内容级修正)。评价器每轮算出的情绪事件接到驱力上,
     * 让「聊了什么」真的推动那 11 股,而不只是时间流逝和聊天频次。
     * 与 onDriveSignal(小模型事件标签)并行,互不覆盖:先结算,再叠加增量。
     *
     * @param depth 这轮聊得多实(0..1),给 applyRound 的满足量打折——敷衍的「哦」不该和深聊一样解渴。
     */
    suspend fun onAffectSignal(
        subject: String,
        emotions: List<Pair<String, Float>>,
        depth: Float = 1f,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val rows = innerWorldDAO.getDrives(subject)
            val current = if (rows.isEmpty()) {
                ensureRows(subject, now).associate { it.key to it.value }
            } else {
                rows.associate { it.key to it.value }
            }
            val updatedAt = rows.minOfOrNull { it.updatedAt } ?: now
            val vitals = vitalsDAO.getState(subject)
            val settled = DriveEngine.settle(current, now, updatedAt, vitals?.valence ?: 0f, vitals?.updatedAt)
            // 先按内容深度扣满足,再叠情绪修正(两步分开记账,档案里各归各的来源)
            val satisfied = DriveEngine.applyRound(settled, vitals?.valence ?: 0f, depth)
            val after = DriveEngine.applyDeltas(satisfied, DriveEngine.emotionDeltas(emotions))
            writeBack(subject, settled, satisfied, now, "聊天满足", "内容深度 %.2f".format(depth))
            val emoNote = emotions.joinToString("·") { (c, i) ->
                val label = AffectEngine.Category.entries.firstOrNull { it.name == c }?.label ?: c
                "$label %.2f".format(i)
            }
            writeBack(subject, satisfied, after, now, "情绪事件", emoNote)
        }
    }

    /** 每轮聊天(见面):先结算再按满足扣减,落回 */
    suspend fun onRound(subject: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = innerWorldDAO.getDrives(subject)
        val current = if (rows.isEmpty()) {
            ensureRows(subject, now).associate { it.key to it.value }
        } else {
            rows.associate { it.key to it.value }
        }
        val updatedAt = rows.minOfOrNull { it.updatedAt } ?: now
        val vitals = vitalsDAO.getState(subject)
        val valence = vitals?.valence ?: 0f
        val settled = DriveEngine.settle(current, now, updatedAt, valence, vitals?.updatedAt)
        val after = DriveEngine.applyRound(settled, valence)
        writeBack(subject, settled, after, now, "聊天满足", "常规轮(评价未回,固定满足)")
    }

    private suspend fun writeBack(
        subject: String,
        before: Map<String, Float>,
        after: Map<String, Float>,
        now: Long,
        src: String = "时间结算", // r435:档案来源标记
        note: String = "",
    ) {
        affectLedger.record(subject, src, before, after, note, now)
        innerWorldDAO.upsertDrives(
            DriveEngine.DRIVES.map { d ->
                val old = before[d.key] ?: 0f
                val nv = after[d.key] ?: old
                InnerDriveEntity(
                    subject = subject,
                    key = d.key,
                    value = nv,
                    trend = DriveEngine.trendOf(old, nv),
                    updatedAt = now,
                )
            }
        )
    }

    /** r435:清零回归初始值——11 股全部归 0(ensureRows 即初始态),档案清空后写一条清零标记 */
    suspend fun resetDrives(subject: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        ensureRows(subject, now)
        affectLedger.clear(subject)
        affectLedger.mark(
            subject = subject, src = "清零",
            note = "全部驱力已回归初始值 0,开始重新观察", nowMs = now,
        )
    }

    /** 首次使用:11 股全零初始化 */
    private suspend fun ensureRows(subject: String, now: Long): List<InnerDriveEntity> {
        val rows = DriveEngine.DRIVES.map {
            InnerDriveEntity(subject = subject, key = it.key, value = 0f, trend = 0, updatedAt = now)
        }
        innerWorldDAO.upsertDrives(rows)
        return rows
    }

    /**
     * 兜底分析器每轮吐出的心声/念头落库(零额外请求的副产物)。
     * 同文与最近一条重复则跳过(反刷屏);30s 窗口内的近重复也不记。
     */
    fun onInnerVoice(subject: String, voice: String?, thought: String?) {
        appScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val latest = innerWorldDAO.latestThought(subject)
                fun shouldSkip(text: String): Boolean {
                    if (text.isBlank()) return true
                    if (latest != null && latest.text == text) return true
                    if (latest != null && now - latest.createdAt < DEDUPE_WINDOW_MS) return true
                    return false
                }
                voice?.trim()?.takeIf { !shouldSkip(it) }?.let {
                    innerWorldDAO.insertThought(
                        InnerThoughtEntity(subject = subject, text = it.take(60), source = "voice", createdAt = now)
                    )
                }
                thought?.trim()?.takeIf { !shouldSkip(it) }?.let {
                    innerWorldDAO.insertThought(
                        InnerThoughtEntity(subject = subject, text = it.take(80), source = "thought", createdAt = now)
                    )
                }
                innerWorldDAO.trimThoughts(subject, THOUGHT_KEEP)
            }
        }
    }

    /**
     * 事件修正(第三层,叠加在时间自涨/见面扣减之上):分析器同请求产出的事件标签,
     * 查 DriveEngine.EVENT_RULES 逐股修正——模型只分类,数值全在规则表(纯函数可测可调)。
     * 与 onInnerVoice 同规矩:fire-and-forget + runCatching,绝不影响聊天主链路;空/未知标签不动。
     */
    fun onDriveEvent(subject: String, event: String) {
        if (event.isBlank()) return
        appScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val rows = innerWorldDAO.getDrives(subject)
                val current = if (rows.isEmpty()) {
                    ensureRows(subject, now).associate { it.key to it.value }
                } else {
                    rows.associate { it.key to it.value }
                }
                val updatedAt = rows.minOfOrNull { it.updatedAt } ?: now
                val vitals = vitalsDAO.getState(subject)
                val settled = DriveEngine.settle(
                    current = current,
                    nowMs = now,
                    updatedAtMs = updatedAt,
                    valence = vitals?.valence ?: 0f,
                    lastInteractionAtMs = vitals?.updatedAt,
                )
                val after = DriveEngine.applyEvent(settled, event)
                writeBack(subject, settled, after, now, "事件识别", "事件标签「$event」(模型判定)")
            }
        }
    }

    // ================= 识别信号融合(r388) =================

    /**
     * 分析器每轮产出的「事件标签 + 关键词」融合落库:
     * 模型事件优先(conf<0.6 全部忽略),本地关键词只补模型没覆盖的股,整体封顶 0.03。
     * 精度优先:拿不准就不改数值;每次写一条日志,实机可核对识别是否正确。
     */
    suspend fun onDriveSignal(
        subject: String,
        userText: String,
        replyText: String,
        events: List<String>,
        confidence: Float,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val fused = DriveLexicon.fuse(userText, replyText, events, confidence)
            if (fused.deltas.isEmpty()) return@runCatching
            val (settled, now) = settleNow(subject)
            val after = DriveEngine.applyDeltas(settled, fused.deltas)
            writeBack(subject, settled, after, now, "关键词融合", fused.evidence)
            Logging.log("InnerWorldRecorder", "driveSignal subject=$subject ${fused.evidence} -> ${fused.deltas}")
        }
    }

    /**
     * 冲顶释放(用户 2026-12-17 拍板):某股驱力冲顶醒来一次,该股就回到初始值 0 重新攒。
     * 以前醒来只记水位不清值,1 小时冷却一过 90 还挂在原地,又被拉起来一次(一天 3 次顶格刷)。
     * 先结算再清零落库,写一条「冲顶释放」进数值档案;只动这一股,别的股不受影响。
     */
    suspend fun releaseDrive(subject: String, key: String, note: String = ""): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val (settled, now) = settleNow(subject)
                val after = settled.mapValues { (k, v) -> if (k == key) 0f else v }
                writeBack(
                    subject, settled, after, now, "冲顶释放",
                    note.ifBlank { "${DriveEngine.labelOf(key)} 冲顶醒来,回到初始值重新攒" },
                )
                Logging.log("InnerWorldRecorder", "releaseDrive subject=$subject key=$key -> 0")
                true
            }.getOrDefault(false)
        }

    /**
     * 自主活动完成后的解压:只在该动作真实执行成功时调用。
     * 同时写一条 source=act 的念头,作为世界/念头墙上的可见痕迹与下一轮上下文。
     */
    suspend fun applyActivityRelief(subject: String, activity: String, note: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val (settled, now) = settleNow(subject)
                val after = DriveEngine.applyActivityRelief(settled, activity)
                writeBack(subject, settled, after, now, "活动解压", DriveEngine.activityLabel(activity))
                if (note.isNotBlank()) {
                    innerWorldDAO.insertThought(
                        InnerThoughtEntity(
                            subject = subject,
                            text = note.take(60),
                            source = "act",
                            createdAt = now,
                        )
                    )
                    innerWorldDAO.trimThoughts(subject, THOUGHT_KEEP)
                }
                Logging.log(
                    "InnerWorldRecorder",
                    "activityRelief subject=$subject activity=$activity relief=${DriveEngine.reliefOf(activity)} note=$note"
                )
                true
            }.getOrDefault(false)
        }

    /** 结算并按时间落库,返回(结算后的值, 本次时间戳);私有,供信号/活动复用 */
    private suspend fun settleNow(subject: String): Pair<Map<String, Float>, Long> {
        val now = System.currentTimeMillis()
        val rows = innerWorldDAO.getDrives(subject)
        val current = if (rows.isEmpty()) {
            ensureRows(subject, now).associate { it.key to it.value }
        } else {
            rows.associate { it.key to it.value }
        }
        val updatedAt = rows.minOfOrNull { it.updatedAt } ?: now
        val vitals = vitalsDAO.getState(subject)
        val settled = DriveEngine.settle(
            current = current,
            nowMs = now,
            updatedAtMs = updatedAt,
            valence = vitals?.valence ?: 0f,
            lastInteractionAtMs = vitals?.updatedAt,
        )
        writeBack(
            subject, current, settled, now, "时间结算",
            "距上次结算 %.1f 小时".format((now - updatedAt) / 3600000.0),
        )
        return settled to now
    }

    /** 注入用「此刻的心事」:先结算再拼断言体感文案 */    suspend fun drivePrompt(subject: String, userAlias: String): String? = runCatching {
        val values = settleOnRead(subject)
        val latest = innerWorldDAO.latestThought(subject)?.text
        DriveEngine.describeForPrompt(values, latest, userAlias)
    }.getOrNull()

    /** 主动信号:冲顶检测(settle 后判定),命中返回股 */
    suspend fun peakDrive(subject: String): DriveEngine.TopDrive? = runCatching {
        DriveEngine.peakDrive(settleOnRead(subject))
    }.getOrNull()

    data class Mark(
        val word: String,
        val why: String?,
        val weight: Int,
        val n: Int,
        val at: Long,
    )

    /** 今天亮过的心情(邮戳):从 vital_pulses 的 self_report 派生,同词聚合计数 */
    suspend fun todayMarks(subject: String): List<Mark> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val dayStart = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
        val pulses = vitalsDAO.pulsesSince(subject, dayStart)
            .filter { it.kind == "self_report" && it.label.isNotBlank() }
        val grouped = pulses.groupBy { p ->
            p.label.split(" · ").firstOrNull()?.trim().takeUnless { it.isNullOrBlank() } ?: "心绪一动"
        }
        grouped.map { (word, list) ->
            val first = list.first()
            val why = first.label.split(" · ").getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            val weight = ((list.maxOf { abs(it.valenceDelta) + abs(it.arousalDelta) }) / 0.08f)
                .roundToInt().coerceIn(1, 3)
            Mark(
                word = word.take(8),
                why = why?.take(50),
                weight = weight,
                n = list.size,
                at = list.minOf { it.createdAt },
            )
        }.sortedBy { it.at }
    }

    /** 页面快照组装(桥调):全量真实状态 */
    data class InnerSnapshot(
        val values: Map<String, Float>,
        val top: DriveEngine.TopDrive?,
        val mixed: DriveEngine.Mixed?,
        val emotionWord: String,
        val intensity: Float,
        val vitals: VitalsEngine.Snapshot,
        val valence: Float,
        val arousal: Float,
        val safety: Float,
        val confidence: Float,
        val moodBase: Float,
        val thoughts: List<InnerThoughtEntity>,
        val thoughtTotal: Int, // 库内真实总数(墙可分页看全部,count 用它,不再被快照截断)
        val unread: Int,
        val dreams: List<InnerDreamEntity>,
        val marks: List<Mark>,
    )

    suspend fun snapshot(subject: String): InnerSnapshot = withContext(Dispatchers.IO) {
        val values = settleOnRead(subject)
        val vitalsState = vitalsDAO.getState(subject)
        val now = System.currentTimeMillis()
        // 两条数据源合并(r411):旧 vitals_state 是模型自评的 pulse/report 协议,新 affect_state 是
        // 评价器+原型匹配算出来的。在此之前内心世界页看不到评价器的结果,同一个助手在
        // 生命体征页和内心世界页会显示两种情绪(「两个她」)。规则与 VitalsVM 一致:
        // 有 affect 数据就以 affect 为准,没有才退回旧的两轴近似。
        val affectState = affectDAO.getState(subject)?.let { row ->
            AffectEngine.decay(
                AffectEngine.State(
                    valence = row.valence,
                    arousal = row.arousal,
                    dominance = row.dominance,
                    mood = row.mood,
                    baseline = row.baseline,
                    updatedAtMs = row.updatedAt,
                ),
                now,
            )
        }
        val (a, v) = if (affectState != null) {
            affectState.arousal to affectState.valence
        } else if (vitalsState == null) {
            0f to 0f
        } else {
            VitalsEngine.decay(vitalsState.arousal, vitalsState.valence, vitalsState.moodBase, now, vitalsState.updatedAt)
        }
        val snap = VitalsEngine.computePulse(a, v, now)
        // 情绪词/强度:优先用活着的情绪事件;无聊只是「没事发生」的兜底,不当情绪词显示(与 VitalsVM 同口径)
        val live = affectDAO.liveEvents(subject, now, 3)
            .firstOrNull { it.category != AffectEngine.Category.BOREDOM.name }
        val liveLabel = live?.let { e ->
            AffectEngine.Category.entries.firstOrNull { it.name == e.category }?.label
        }
        InnerSnapshot(
            values = values,
            top = DriveEngine.topDrive(values),
            mixed = DriveEngine.mixedOf(values),
            emotionWord = liveLabel ?: DriveEngine.emotionWord(values, v, a, snap.asleep),
            intensity = live?.intensity ?: DriveEngine.intensity(values),
            vitals = snap,
            valence = v,
            arousal = a,
            safety = if (affectState != null) VitalsEngine.safetyOf(affectState.dominance, v)
            else vitalsState?.safety ?: 0.7f,
            confidence = if (affectState != null) VitalsEngine.confidenceOf(affectState.dominance, v)
            else vitalsState?.confidence ?: 0.5f,
            moodBase = affectState?.mood ?: vitalsState?.moodBase ?: 0f,
            thoughts = innerWorldDAO.latestThoughts(subject, THOUGHT_KEEP), // 全量给页面(墙自己分页)
            thoughtTotal = innerWorldDAO.countThoughts(subject),
            unread = innerWorldDAO.unreadThoughtCount(subject),
            dreams = innerWorldDAO.latestDreams(subject, 10),
            marks = todayMarks(subject),
        )
    }

    /** 最近一条梦(聊天上下文注入用;没有返回 null) */
    suspend fun latestDream(subject: String): me.rerere.rikkahub.data.db.entity.InnerDreamEntity? =
        withContext(Dispatchers.IO) { innerWorldDAO.latestDream(subject) }

    /** 念头标记已读(打开念头页时调) */
    fun markThoughtsRead(subject: String) {
        appScope.launch { runCatching { innerWorldDAO.markAllThoughtsRead(subject) } }
    }

    /** 梦落库(早间 worker 调);当天已生成过则跳过,返回是否新增 */
    suspend fun saveDreamIfAbsent(subject: String, text: String, imagery: String, wakeMood: String): Boolean =
        withContext(Dispatchers.IO) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now()
            val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            if (innerWorldDAO.countDreamsBetween(subject, dayStart, dayEnd) > 0) return@withContext false
            innerWorldDAO.insertDream(
                InnerDreamEntity(
                    subject = subject,
                    text = text.take(120),
                    imagery = imagery.take(40),
                    wakeMood = wakeMood.take(8),
                    createdAt = System.currentTimeMillis(),
                )
            )
            // 梦的余韵也进念头池(醒来第一句)
            innerWorldDAO.insertThought(
                InnerThoughtEntity(
                    subject = subject,
                    text = "刚从一个梦里醒来:" + text.take(50),
                    source = "dream",
                    createdAt = System.currentTimeMillis(),
                )
            )
            innerWorldDAO.trimThoughts(subject, THOUGHT_KEEP)
            true
        }

    /** 时间戳转页面友好时刻(桥用) */
    fun formatMarkTime(epochMs: Long): String {
        val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs), ZoneId.systemDefault())
        val now = LocalDateTime.now()
        return when {
            t.toLocalDate() == now.toLocalDate() -> String.format("%02d:%02d", t.hour, t.minute)
            t.toLocalDate() == now.toLocalDate().minusDays(1) -> "昨天 " + String.format("%02d:%02d", t.hour, t.minute)
            else -> "${t.monthValue}/${t.dayOfMonth} " + String.format("%02d:%02d", t.hour, t.minute)
        }
    }
}
