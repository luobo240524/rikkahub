package me.rerere.rikkahub.data.readtogether

import kotlinx.serialization.Serializable

/**
 * 「让 TA 读一章/整本」的学习产物模型。
 * 全部存 <bookId>/ 下的 JSON,与 annotations.json 同目录,删书自动清理。
 */

/** 章节摘要(每章一条,按 chapterIndex 覆盖) */
@Serializable
data class ChapterDigest(
    val chapterIndex: Int,
    val title: String,
    val startPage: Int,
    val endPage: Int,
    val sourceHash: String = "",
    val plot: String = "",
    val characters: List<String> = emptyList(),
    val threads: List<String> = emptyList(),
    val quotes: List<String> = emptyList(),
    val tone: String = "",
    val createdAt: Long = 0,
    val model: String = "",
    /** 本次摘要的 token 用量(费用预估/统计用;旧数据为 0) */
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val cachedTokens: Int = 0,
    val totalTokens: Int = 0,
)

/** TA/用户的一条读书笔记(kind: knowledge / insight / book_summary) */
@Serializable
data class ReadNote(
    val id: String = "",
    val chapterIndex: Int = 0,
    val page: Int = 0,
    val kind: String = "insight",
    val title: String,
    val content: String,
    val tags: List<String> = emptyList(),
    val author: String = "ai",
    val createdAt: Long = 0,
    /** 整本总览等笔记的模型与用量(旧数据为空/0) */
    val model: String = "",
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val cachedTokens: Int = 0,
    val totalTokens: Int = 0,
)

/** TA 起草、等用户确认的技能提案 */
@Serializable
data class SkillProposal(
    val id: String = "",
    val chapterIndex: Int = 0,
    val name: String,
    val description: String,
    val whenToUse: String = "",
    val skillMd: String = "",
    val status: String = "pending", // pending / created / dismissed
    val createdAt: Long = 0,
)

// ---------- 模型输出 DTO(解析容错,字段全给默认值) ----------

@Serializable
data class StudyRecap(
    val plot: String = "",
    val characters: List<String> = emptyList(),
    val threads: List<String> = emptyList(),
    val quotes: List<String> = emptyList(),
    val tone: String = "",
)

@Serializable
data class StudyNote(
    val title: String = "",
    val content: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class StudyMemory(
    val title: String = "",
    val content: String = "",
)

@Serializable
data class StudySkill(
    val name: String = "",
    val description: String = "",
    val whenToUse: String = "",
    val steps: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
)

/** 单章分析结果;sections 都可空,空则不产出对应产物 */
@Serializable
data class StudyPayload(
    val recap: StudyRecap? = null,
    val notes: List<StudyNote> = emptyList(),
    val memory: StudyMemory? = null,
    val skill: StudySkill? = null,
)

/** 整本合并结果 */
@Serializable
data class BookMergePayload(
    val summary: String = "",
    val memory: StudyMemory? = null,
)

/**
 * 整本学习进度(按书存 <bookId>/study_progress.json)。
 * 断点续跑只用于展示与恢复按钮:真正的跳过依据仍是每章 digest 的 sourceHash。
 */
@Serializable
data class StudyProgress(
    val done: Int = 0,
    val total: Int = 0,
    val failed: Int = 0,
    val lastChapterIndex: Int = -1,
    val updatedAt: Long = 0,
    val finished: Boolean = false,
)
