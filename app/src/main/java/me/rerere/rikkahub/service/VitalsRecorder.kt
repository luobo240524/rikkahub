package me.rerere.rikkahub.service

import me.rerere.rikkahub.AppScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.affect.AffectEngine
import me.rerere.rikkahub.data.db.dao.AffectDAO
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.db.entity.VitalPulseEntity
import me.rerere.rikkahub.data.db.entity.VitalsStateEntity
import me.rerere.rikkahub.data.vitals.VitalsEngine
import kotlin.math.roundToInt

/**
 * 生命体征打点器：所有事件入口都汇到这里,一处公式算状态。
 * fire-and-forget(AppScope),失败静默——打点绝不能影响聊天主链路。
 * 只对 vitalsEnabled=true 的助手被调用(调用方负责判断)。
 */
class VitalsRecorder(
    private val vitalsDAO: VitalsDAO,
    private val affectDAO: AffectDAO, // 数值口径统一:情感引擎(评价器)有数据就以它为准
    private val appScope: AppScope,
) {
    companion object {
        // 各事件参考值(先保守,跑一周再调):
        // valence_delta: 效价冲击(-1~+1), arousal_delta: 唤醒冲击(0~1)
        const val MSG_IN_V = 0.01f
        const val MSG_IN_A = 0.06f
        const val MSG_OUT_V = 0.01f
        const val MSG_OUT_A = 0.03f
        const val MOMENT_POST_V = 0.02f
        const val MOMENT_POST_A = 0.04f
        const val LIKE_V = 0.02f
        const val LIKE_A = 0.03f
        const val COMMENT_V = 0.03f
        const val COMMENT_A = 0.04f
        const val CHECKIN_V = 0.02f
        const val CHECKIN_A = 0.04f
        const val SECRET_V = 0.03f
        const val SECRET_A = 0.05f
    }

    /** 记一次脉冲:先衰减旧状态,再叠冲击,写回快照+事件日志,顺手清 7 天前旧日志 */
    fun pulse(subject: String, kind: String, valenceDelta: Float, arousalDelta: Float, label: String) {
        appScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val state = vitalsDAO.getState(subject)
                    ?: VitalsStateEntity(subject = subject, updatedAt = now)
                val (aDecayed, vDecayed) = VitalsEngine.decay(
                    arousal = state.arousal,
                    valence = state.valence,
                    moodBase = state.moodBase,
                    nowMs = now,
                    updatedAtMs = state.updatedAt,
                )
                val (nv, na) = VitalsEngine.applyPulse(vDecayed, aDecayed, valenceDelta, arousalDelta)
                vitalsDAO.upsertState(
                    state.copy(
                        valence = nv,
                        arousal = na,
                        updatedAt = now,
                        pulse = VitalsEngine.computePulse(na, nv, now).bpm,
                    )
                )
                vitalsDAO.insertPulse(
                    VitalPulseEntity(
                        subject = subject,
                        kind = kind,
                        valenceDelta = valenceDelta,
                        arousalDelta = arousalDelta,
                        label = label,
                        createdAt = now,
                    )
                )
                vitalsDAO.purgePulsesBefore(now - 7L * 24 * 3600_000L)
            }
        }
    }

    /** 当前心跳快照(供角标等轻量展示;无状态行 = 静息) */
    suspend fun currentSnapshot(subject: String): VitalsEngine.Snapshot {
        val now = System.currentTimeMillis()
        val state = vitalsDAO.getState(subject)
        return if (state == null) {
            VitalsEngine.Snapshot(bpm = VitalsEngine.RESTING_BPM, breath = "深长", valence = 0f, arousal = 0f, asleep = false)
        } else {
            val (a, v) = VitalsEngine.decay(state.arousal, state.valence, state.moodBase, now, state.updatedAt)
            VitalsEngine.computePulse(a, v, now)
        }
    }

    /**
     * 「此刻块」:状态注入用,把助手当下的身体与情绪转成第一人称一段话。
     * 每轮生成前由 ChatService 调(仅 vitalsEnabled 助手);失败返回 null 不注入。
     */
    suspend fun nowPrompt(subject: String, userAlias: String): String? {
        return runCatching {
            val now = System.currentTimeMillis()
            // 注入给模型看的「此刻」必须和门控/页面用的是同一套数:
            // 情感引擎有数据就以它为准(评价器算的),没有才退回旧的自评两轴。
            // 否则会出现「prompt 说你现在心情不错,门控却按难过在缩短回复」这种自相矛盾。
            val affect = affectDAO.getState(subject)?.let { row ->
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
            val legacy = vitalsDAO.getState(subject)
            val (a, v) = if (affect != null) {
                affect.arousal to affect.valence
            } else if (legacy == null) {
                0f to 0f
            } else {
                VitalsEngine.decay(legacy.arousal, legacy.valence, legacy.moodBase, now, legacy.updatedAt)
            }
            val snap = VitalsEngine.computePulse(a, v, now)
            // 情绪标签同理:活着的情绪事件优先(无聊只是兜底,不算情绪)
            val live = affectDAO.liveEvents(subject, now, 3)
                .firstOrNull { it.category != AffectEngine.Category.BOREDOM.name }
            val emotion = live?.let { e ->
                AffectEngine.Category.entries.firstOrNull { it.name == e.category }?.label
            } ?: VitalsEngine.dominantEmotion(v, a, snap.asleep)
            VitalsEngine.describeNow(snap, emotion, userAlias)
        }.getOrNull()
    }
}
