package me.rerere.rikkahub.service

import me.rerere.rikkahub.data.affect.AffectEngine
import me.rerere.rikkahub.data.affect.Appraisal
import me.rerere.rikkahub.data.affect.RelationshipEngine
import me.rerere.rikkahub.data.db.dao.AffectDAO
import me.rerere.rikkahub.data.db.entity.AffectEventEntity
import me.rerere.rikkahub.data.db.entity.AffectRelationshipEntity
import me.rerere.rikkahub.data.db.entity.AffectStateEntity

/**
 * 情感状态的统一读写口。
 *
 * 所有「事件 → 情绪」都走这里:聊天、朋友圈、信、宠物、打卡、秘密、梦……
 * 这样情绪只有一套状态、一套衰减、一套审计,不会出现「两个她」。
 *
 * 失败一律吞掉(fire-and-forget 由调用方决定),情感层不能影响聊天主链路。
 */
class AffectRecorder(
    private val affectDAO: AffectDAO,
    private val affectLedger: AffectLedger, // r435:数值变动档案
) {
    companion object {
        /** 情绪事件保留上限:够反刍和关系账本用,又不至于无限涨 */
        private const val KEEP_MS = 30L * 24 * 3_600_000L
        /** 反刍下限:30 分钟内重复不算「又想起」,那是正在聊这件事 */
        private const val RUMINATION_MIN_GAP_MS = 30L * 60_000L
        /** 反刍窗口:超过一天还没散的情绪,再想起就不续命了(让它自然过去) */
        private const val RUMINATION_WINDOW_MS = 24L * 3_600_000L
    }

    /** 读当前状态(已按时间衰减),不写库 */
    suspend fun load(subject: String, nowMs: Long): AffectEngine.State {
        val row = affectDAO.getState(subject) ?: return AffectEngine.State(updatedAtMs = nowMs)
        return AffectEngine.decay(
            AffectEngine.State(
                valence = row.valence,
                arousal = row.arousal,
                dominance = row.dominance,
                mood = row.mood,
                baseline = row.baseline,
                updatedAtMs = row.updatedAt,
            ),
            nowMs,
        )
    }

    /**
     * 施加一次评价:衰减 → 叠加 → 落状态 → 落情绪事件。
     * 返回施加后的结果(含本轮产生的情绪),供行为门控使用。
     */
    suspend fun apply(
        subject: String,
        appraisal: Appraisal,
        source: String,
        target: String,
        trigger: String,
        nowMs: Long = System.currentTimeMillis(),
    ): AffectEngine.Result {
        val current = load(subject, nowMs)
        val result = AffectEngine.appraise(current, appraisal, nowMs)

        // r435:情绪状态变动入档(衰减已含在 current 里,这里记的是本轮评价施加前后的差)
        val stateNote = result.emotions.joinToString("·") { e ->
            "${e.category.label} ${"%.2f".format(e.intensity)}"
        } + if (trigger.isNotBlank()) " | " + trigger.take(40) else ""
        affectLedger.record(
            subject = subject, src = "情绪状态",
            before = mapOf(
                "valence" to current.valence, "arousal" to current.arousal,
                "dominance" to current.dominance, "mood" to current.mood,
                "baseline" to current.baseline,
            ),
            after = mapOf(
                "valence" to result.state.valence, "arousal" to result.state.arousal,
                "dominance" to result.state.dominance, "mood" to result.state.mood,
                "baseline" to result.state.baseline,
            ),
            note = stateNote, nowMs = nowMs,
        )

        affectDAO.upsertState(
            AffectStateEntity(
                subject = subject,
                valence = result.state.valence,
                arousal = result.state.arousal,
                dominance = result.state.dominance,
                mood = result.state.mood,
                baseline = result.state.baseline,
                updatedAt = nowMs,
            )
        )

        val appraisalJson = appraisal.toJson()
        val recent = affectDAO.recentEvents(subject, 20)
        result.emotions.forEach { emotion ->
            // 反刍检测(Response Styles Theory, Nolen-Hoeksema 1991):
            // 同类情绪在「30 分钟 ~ 24 小时」内又冒出来,说明这件事没过去——
            // 下限 30 分钟是为了排除「正在聊同一件事」,那不是反刍,是正在经历。
            val ruminationSource = recent.firstOrNull { old ->
                old.category == emotion.category.name &&
                    old.decayAt > nowMs &&
                    (nowMs - old.createdAt) in RUMINATION_MIN_GAP_MS..RUMINATION_WINDOW_MS
            }
            if (ruminationSource != null) {
                affectDAO.bumpRumination(ruminationSource.id)
                // 续命:每次又想起,存活截止往后推该类情绪时长的一半
                affectDAO.extendDecay(
                    ruminationSource.id,
                    AffectEngine.durationMinutes(emotion.category) * 60_000L / 2,
                )
            }
            affectDAO.insertEvent(
                AffectEventEntity(
                    subject = subject,
                    source = source,
                    target = target,
                    category = emotion.category.name,
                    intensity = emotion.intensity,
                    tendency = emotion.tendency.name,
                    trigger = trigger.take(120),
                    appraisal = appraisalJson,
                    createdAt = nowMs,
                    decayAt = nowMs + AffectEngine.durationMinutes(emotion.category) * 60_000L,
                )
            )
        }

        // 关系账本:情绪是快变量,关系是慢变量。这里按本轮 top-3 情绪折算三本账,
        // 单轮封顶见 RelationshipEngine.MAX_DELTA(一次对话不该把关系打满)。
        val relationBefore = loadRelationship(subject, nowMs)
        val relationAfter = RelationshipEngine.apply(relationBefore, result.emotions, nowMs)
        if (relationAfter != relationBefore) {
            // r435:关系账本变动入档
            affectLedger.record(
                subject = subject, src = "关系账本",
                before = mapOf(
                    "trust" to relationBefore.trust,
                    "intimacy" to relationBefore.intimacy,
                    "debt" to relationBefore.debt,
                ),
                after = mapOf(
                    "trust" to relationAfter.trust,
                    "intimacy" to relationAfter.intimacy,
                    "debt" to relationAfter.debt,
                ),
                note = stateNote.ifBlank { "本轮情绪折算" }, nowMs = nowMs,
            )
            affectDAO.upsertRelationship(
                AffectRelationshipEntity(
                    subject = subject,
                    trust = relationAfter.trust,
                    intimacy = relationAfter.intimacy,
                    debt = relationAfter.debt,
                    updatedAt = nowMs,
                )
            )
        }

        // 顺手清理过期事件(情绪已经散了的)
        affectDAO.purgeExpired(nowMs - KEEP_MS)
        return result
    }

    /** 读关系账本(已按时间衰减),不写库 */

    /** r435:清零回归初始值——情绪三表清空(下次 load/读取回到默认基线),档案标记由调用方统一写 */
    suspend fun resetAll(subject: String) {
        affectDAO.clearState(subject)
        affectDAO.clearEvents(subject)
        affectDAO.clearRelationship(subject)
    }
    suspend fun loadRelationship(subject: String, nowMs: Long): RelationshipEngine.State {
        val row = affectDAO.getRelationship(subject)
            ?: return RelationshipEngine.State(updatedAtMs = nowMs)
        return RelationshipEngine.settle(
            RelationshipEngine.State(
                trust = row.trust,
                intimacy = row.intimacy,
                debt = row.debt,
                updatedAtMs = row.updatedAt,
            ),
            nowMs,
        )
    }

    /**
     * 关系注入:三本账都在中性区间时返回 null(不占上下文)。
     * 只写行为倾向,不写台词——与 BehaviorGate 同一条边界。
     */
    suspend fun relationshipPrompt(
        subject: String,
        userAlias: String,
        nowMs: Long = System.currentTimeMillis(),
    ): String? = RelationshipEngine.prompt(loadRelationship(subject, nowMs), userAlias)

    /** 还活着的情绪(未过 decay_at),给注入/展示用 */
    suspend fun liveEmotions(subject: String, nowMs: Long, limit: Int = 3): List<AffectEventEntity> =
        affectDAO.liveEvents(subject, nowMs, limit)

    /** 最近事件(给反刍/关系账本用) */
    suspend fun recentEvents(subject: String, limit: Int = 30): List<AffectEventEntity> =
        affectDAO.recentEvents(subject, limit)

    /**
     * 反刍:同一件事又被想起一次 → 延长它的存活时间。
     * 依据:Response Styles Theory(Nolen-Hoeksema 1991)——反刍延长情绪,分心缩短。
     * 目前由「念头池里出现相似内容」触发(调用方做相似判断),这里只负责续命 + 计数。
     */
    suspend fun onRumination(eventId: Long, extraMs: Long) {
        affectDAO.bumpRumination(eventId)
        affectDAO.extendDecay(eventId, extraMs)
    }
}
