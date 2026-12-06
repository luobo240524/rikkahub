package me.rerere.rikkahub.ui.pages.vitals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import me.rerere.rikkahub.data.affect.AffectEngine
import me.rerere.rikkahub.data.affect.RelationshipEngine
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.db.dao.AffectDAO
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.db.entity.VitalPulseEntity
import me.rerere.rikkahub.data.db.entity.VitalsStateEntity
import me.rerere.rikkahub.data.db.entity.dueTickerFlow
import me.rerere.rikkahub.data.vitals.VitalsEngine
import kotlin.math.exp

/** 24h 心跳曲线采样点 */
data class VitalsCurvePoint(val t: Long, val bpm: Int)

data class VitalsUiState(
    val subject: String? = null,
    val name: String = "",
    val enabled: Boolean = false,
    val stateRow: VitalsStateEntity? = null,
    val snapshot: VitalsEngine.Snapshot? = null,
    val emotion: String = "", // 主情绪(两轴算出),角标第二段
    val modelWord: String = "", // 模型自造词(最近一次自评,30分钟内有效),角标第三段,空=不显示
    val safety: Float = 0.5f, // 安全感(0~1),由支配感+心情投影(r306 起,不再读死值列)
    val confidence: Float = 0.5f, // 自信(0~1),同上
    val pulses: List<VitalPulseEntity> = emptyList(), // 新→旧
    val curve: List<VitalsCurvePoint> = emptyList(), // 24h,每 5 分钟一个点
    // 关系账本(慢变量):信任/亲密/亏欠。null = 还没有任何情感记录
    val relationship: RelationshipEngine.State? = null,
    val relationshipNote: String = "", // 一句话注解(人话,不带数值)
    val emotionIntensity: Float = 0f, // 当前主情绪强度(0 = 没有活着的情绪事件)
    val emotionTarget: String = "", // 这次情绪冲谁:冲着你 / 冲着自己 / 因为外界 / ""(无对象)
)

/**
 * 生命体征 VM:当前助手的内在状态。dueTickerFlow 30 秒心跳驱动重算
 * (衰减/时段/会话热都是时间的函数),与 mood/secrets/moments VM 同套路。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VitalsVM(
    private val vitalsDAO: VitalsDAO,
    private val affectDAO: AffectDAO,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val assistantFlow = settingsStore.settingsFlow
        .map { it.getCurrentAssistant() }
        .distinctUntilChangedBy { it.id }

    val state: StateFlow<VitalsUiState> = assistantFlow
        .flatMapLatest { assistant ->
            val subject = assistant.id.toString()
            combine(
                vitalsDAO.flowState(subject),
                vitalsDAO.flowPulsesSince(subject, System.currentTimeMillis() - 24L * 3600_000L),
                affectDAO.flowState(subject),
                affectDAO.flowRecentEvents(subject),
                // combine 最多 5 个参数,关系账本和 ticker 先并成一个
                combine(affectDAO.flowRelationship(subject), dueTickerFlow()) { rel, _ -> rel },
            ) { row, pulses, affectRow, affectEvents, relRow ->
                val now = System.currentTimeMillis()
                val since = now - 24L * 3600_000L
                val recent = pulses.filter { it.createdAt >= since }
                val lastMsgAt = recent.lastOrNull { it.kind == "msg_in" || it.kind == "msg_out" }?.createdAt
                // 情感层有数据就以情感引擎为准:页面看到的情绪必须是引擎算出来的那套,
                // 不再是旧 vitals 两轴近似——这是 r410 遗留的「两个她」问题(展示层仍读旧的)。
                // 无聊是「没什么事发生」的兜底(gr<0.25 且不新鲜),不是被触发的情绪:
                // 拿它当情绪标签,「哦」「在忙」这类中性轮次会在页面上显示成「无聊」,
                // 而且和「真的很久没说话了」不是一回事。展示层跳过,退回两轴近似。
                val liveEmotion = affectEvents
                    .filter { it.decayAt > now && it.category != AffectEngine.Category.BOREDOM.name }
                    .maxByOrNull { it.intensity }
                val snapshot: VitalsEngine.Snapshot
                val dDecayed: Float
                if (affectRow != null) {
                    val decayed = AffectEngine.decay(
                        AffectEngine.State(
                            valence = affectRow.valence,
                            arousal = affectRow.arousal,
                            dominance = affectRow.dominance,
                            mood = affectRow.mood,
                            baseline = affectRow.baseline,
                            updatedAtMs = affectRow.updatedAt,
                        ),
                        now,
                    )
                    snapshot = VitalsEngine.computePulse(decayed.arousal, decayed.valence, now, lastMsgAt)
                    dDecayed = decayed.dominance
                } else {
                    snapshot = if (row == null) {
                        VitalsEngine.computePulse(0f, 0f, now, lastMsgAt)
                    } else {
                        val (a, v) = VitalsEngine.decay(row.arousal, row.valence, row.moodBase, now, row.updatedAt)
                        VitalsEngine.computePulse(a, v, now, lastMsgAt)
                    }
                    dDecayed = row?.let { VitalsEngine.decayDominance(it.dominance, now, it.updatedAt) } ?: 0f
                }
                // 安全感/自信:由支配感(慢变轴)+当前心情投影;无状态行时中性 0.5
                val vNow = snapshot.valence
                val safety = VitalsEngine.safetyOf(dDecayed, vNow)
                val confidence = VitalsEngine.confidenceOf(dDecayed, vNow)
                // 模型自造词:最近一条自评脉冲的 label 形如 "emo · cause",
                // 跳过诊断标记;30 分钟内的才算数——太旧的词配不上现在的状态。
                // pulsesSince 是 ASC 升序,r304 曾误用 firstOrNull 拿到 24h 前最旧条,第三段永远不显示
                val latestSelfReport = recent.lastOrNull {
                    it.kind == "self_report" && !it.label.startsWith("⚠️")
                }
                val modelWord = if (latestSelfReport != null && now - latestSelfReport.createdAt < 30L * 60_000L) {
                    latestSelfReport.label.substringBefore(" · ").trim().take(8)
                } else ""
                // 关系账本:慢变量,不受 30 秒 ticker 影响,但页面要能跟着聊天更新
                val relationship = relRow?.let {
                    RelationshipEngine.State(
                        trust = it.trust,
                        intimacy = it.intimacy,
                        debt = it.debt,
                        updatedAtMs = it.updatedAt,
                    )
                }

                VitalsUiState(
                    subject = subject,
                    name = assistant.name,
                    enabled = assistant.vitalsEnabled,
                    stateRow = row,
                    snapshot = snapshot,
                    emotion = if (snapshot.asleep) {
                        VitalsEngine.dominantEmotion(snapshot.valence, snapshot.arousal, true)
                    } else {
                        // 优先用情感引擎活着的那条情绪(带类别标签);没有情绪事件时退回两轴近似
                        liveEmotion?.let { emotionLabelOf(it.category) }
                            ?: VitalsEngine.dominantEmotion(snapshot.valence, snapshot.arousal, snapshot.asleep)
                    },
                    modelWord = modelWord,
                    safety = safety,
                    confidence = confidence,
                    pulses = recent.sortedByDescending { it.createdAt },
                    curve = replayCurve(recent.sortedBy { it.createdAt }, row?.moodBase ?: 0f, now),
                    relationship = relationship,
                    relationshipNote = relationship?.let { RelationshipEngine.summary(it, userAlias(assistant)) } ?: "",
                    emotionIntensity = liveEmotion?.intensity ?: 0f,
                    emotionTarget = targetLabelOf(liveEmotion?.target),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VitalsUiState())

    /** 情绪事件里存的是枚举名(字符串),展示要中文标签;老数据/未知类别返回 null 走兜底 */
    private fun emotionLabelOf(categoryName: String): String? =
        AffectEngine.Category.entries.firstOrNull { it.name == categoryName }?.label

    /** 用户称呼:与 ChatService.resolveUserAlias 同口径(助手没填昵称就用 TA) */
    private fun userAlias(assistant: me.rerere.rikkahub.data.model.Assistant): String =
        assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"

    /** 情绪冲谁:affect_events.target 存 user/self/world,空=无对象 */
    private fun targetLabelOf(target: String?): String = when (target) {
        "user" -> "冲着你"
        "self" -> "冲着自己"
        "world" -> "因为外界"
        else -> ""
    }

    /**
     * 24h 曲线重放:从 24h 前的静息态出发,每 5 分钟推进一次(逐步衰减+叠脉冲),
     * 用与实时完全相同的 computePulse 算每个采样点的心跳。纯函数,不查库。
     */
    private fun replayCurve(
        pulsesAsc: List<VitalPulseEntity>,
        moodBase: Float,
        now: Long,
    ): List<VitalsCurvePoint> {
        val start = now - 24L * 3600_000L
        val stepMs = 5L * 60_000L
        val aDecay = exp(-5.0 / VitalsEngine.AROUSAL_TAU_MIN).toFloat()
        val vFactor = Math.pow(0.5, 5.0 / VitalsEngine.VALENCE_HALF_LIFE_MIN).toFloat()
        var arousal = 0f
        var valence = moodBase
        var lastMsgAt: Long? = null
        val points = mutableListOf<VitalsCurvePoint>()
        var idx = 0
        var t = start
        while (t <= now) {
            arousal *= aDecay
            valence = moodBase + (valence - moodBase) * vFactor
            while (idx < pulsesAsc.size && pulsesAsc[idx].createdAt <= t) {
                val p = pulsesAsc[idx]
                val (v, a) = VitalsEngine.applyPulse(valence, arousal, p.valenceDelta, p.arousalDelta)
                valence = v
                arousal = a
                if (p.kind == "msg_in" || p.kind == "msg_out") lastMsgAt = p.createdAt
                idx++
            }
            points.add(VitalsCurvePoint(t, VitalsEngine.computePulse(arousal, valence, t, lastMsgAt).bpm))
            t += stepMs
        }
        return points
    }
}
