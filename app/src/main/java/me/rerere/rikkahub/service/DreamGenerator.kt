package me.rerere.rikkahub.service

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.ProviderManager
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.repository.ConversationRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/** 梦境页/桥用的生成状态(phase: idle / running / done / failed) */
@Serializable
data class DreamUiStatus(
    val phase: String = "idle",
    val message: String? = null,
)

/**
 * 梦的生成器:早间 worker 与「打开梦境页 / 当天首次聊天」的懒生成共用同一套逻辑。
 *
 * 为什么有懒生成:早间 worker 依赖 WorkManager 在 07:30 醒来,国产 ROM 的后台限制随时可能
 * 把它掐掉;旧的「昨夜 23:00-07:00 有用户消息就不做梦」对陪伴场景又过于严格——用户几乎每晚
 * 都聊到半夜,于是永远没有梦。懒生成在用户真正打开梦境页/聊天时补上,并且把失败原因回传页面,
 * 不再只写 logcat。
 *
 * 去重两层:今天已有梦(DB)直接返回;同助手正在生成时忽略重复请求。
 */
class DreamGenerator(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
    private val conversationRepo: ConversationRepository,
    private val recorder: InnerWorldRecorder,
    private val scope: CoroutineScope,
) {
    sealed interface DreamResult {
        data class Saved(val text: String) : DreamResult
        data object AlreadyDreamed : DreamResult
        data class Skipped(val reason: String) : DreamResult
        data class Failed(val reason: String) : DreamResult
    }

    private data class RunState(
        val date: LocalDate,
        val phase: String,
        val message: String?,
    )

    private val states = ConcurrentHashMap<String, RunState>()
    private val running = ConcurrentHashMap.newKeySet<String>()

    /** 页面/聊天入口读取的状态;跨天自动视为 idle */
    fun status(subject: String): DreamUiStatus {
        val state = states[subject] ?: return DreamUiStatus()
        if (state.date != LocalDate.now()) return DreamUiStatus()
        return DreamUiStatus(phase = state.phase, message = state.message)
    }

    /** 早间 worker 生成后回写页面可见状态(同进程时梦境页能直接看到) */
    fun noteResult(subject: String, result: DreamResult) {
        states[subject] = when (result) {
            is DreamResult.Saved, DreamResult.AlreadyDreamed ->
                RunState(LocalDate.now(), "done", null)
            is DreamResult.Skipped ->
                RunState(LocalDate.now(), "skipped", result.reason)
            is DreamResult.Failed ->
                RunState(LocalDate.now(), "failed", result.reason)
        }
    }

    /**
     * 懒生成入口:非阻塞。05:00 前不生成(那时「昨夜」还没结束);今天已有梦、
     * 已在生成、内心世界关闭都会直接返回。[retry] 只给梦境页的「再试一次」用,
     * 避免每次聊天/进页都对一次失败反复调模型。
     */
    fun request(assistantId: Uuid, source: String, retry: Boolean = false) {
        val now = LocalTime.now()
        if (now.hour < LAZY_FROM_HOUR) return
        val subject = assistantId.toString()
        val current = status(subject)
        if (current.phase == "done" || current.phase == "running") return
        if (current.phase == "failed" && !retry) return
        if (!running.add(subject)) return
        states[subject] = RunState(LocalDate.now(), "running", null)
        scope.launch(Dispatchers.IO) {
            val result: DreamResult = runCatching {
                val settings = withTimeoutOrNull(15_000L) {
                    settingsStore.settingsFlow.first { !it.init }
                } ?: return@runCatching DreamResult.Failed("设置还没准备好,稍后再试")
                val assistant = settings.assistants.firstOrNull { it.id == assistantId }
                    ?: return@runCatching DreamResult.Failed("找不到这个助手")
                if (!assistant.innerWorldEnabled || assistant.isLongFormMode) {
                    return@runCatching DreamResult.Skipped("内心世界没有开启或处于长文模式")
                }
                generate(assistant, settings, respectNightChat = false)
            }.getOrElse { t ->
                Log.w(TAG, "lazy dream failed for $subject", t)
                DreamResult.Failed("做梦失败了:" + (t.message ?: "未知错误").take(40))
            }
            noteResult(subject, result)
            running.remove(subject)
            Log.i(TAG, "lazy dream[$source] for $subject -> $result")
        }
    }

    /**
     * 同步生成一次(早间 worker 用)。[respectNightChat] 只给 worker 保留旧语义:
     * 00 点还在聊天就不算睡熟;懒生成不看这一条。
     */
    suspend fun generate(
        assistant: Assistant,
        settings: Settings,
        respectNightChat: Boolean,
    ): DreamResult {
        if (!assistant.innerWorldEnabled || assistant.isLongFormMode) {
            return DreamResult.Skipped("内心世界没有开启或处于长文模式")
        }
        val subject = assistant.id.toString()
        val snapshot = recorder.snapshot(subject)
        if (snapshot.dreams.firstOrNull()?.let { isToday(it.createdAt) } == true) {
            return DreamResult.AlreadyDreamed
        }
        val conversations = conversationRepo.getRecentConversations(assistant.id, 5)
        if (respectNightChat) {
            val today = LocalDate.now()
            val windowStart = today.minusDays(1).atTime(23, 0)
            val windowEnd = today.atTime(7, 0)
            val awakeAtNight = conversations.any { conv ->
                conv.currentMessages.any { msg ->
                    msg.role == MessageRole.USER &&
                        valAt(msg.createdAt) >= windowStart && valAt(msg.createdAt) <= windowEnd
                }
            }
            if (awakeAtNight) return DreamResult.Skipped("昨夜还在聊天,没睡熟")
        }

        val model = settings.findModelById(settings.fastModelId)
            ?: settings.findModelById(settings.chatModelId)
            ?: return DreamResult.Failed("没有可用的快速/聊天模型")
        val provider = model.findProvider(settings.providers)
            ?: return DreamResult.Failed("模型的提供方没配置好")
        val handler = providerManager.getProviderByType(provider)

        val thoughts = snapshot.thoughts.take(6).map { it.text }
        val chatBits = conversations.take(3).flatMap { conv ->
            conv.currentMessages.takeLast(2)
                .map { it.toText().take(60) }
                .map { "${conv.title.ifBlank { "对话" }}:${it}" }
        }.take(6)
        if (thoughts.isEmpty() && chatBits.isEmpty()) {
            return DreamResult.Skipped("最近还没有心事和聊天,织不出梦")
        }

        val prompt = buildPrompt(assistant, thoughts, chatBits)
        val raw = withTimeout(180_000L) {
            handler.generateText(
                providerSetting = provider,
                messages = listOf(me.rerere.ai.ui.UIMessage.user(prompt)),
                params = backgroundTextGenerationParams(
                    model = model,
                    conversationId = Uuid.random(),
                    reasoningLevel = settings.fastModelReasoningLevel,
                ),
            ).message.toText()
        }
        val parsed = parseDreamJson(raw)
            ?: return DreamResult.Failed("模型没有按格式回梦")
        val (text, imagery, mood) = parsed
        val saved = recorder.saveDreamIfAbsent(subject, text, imagery, mood)
        return if (saved) DreamResult.Saved(text) else DreamResult.AlreadyDreamed
    }

    private fun buildPrompt(
        assistant: Assistant,
        thoughts: List<String>,
        chatBits: List<String>,
    ): String {
        val userAlias = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
        val name = assistant.name.ifBlank { "TA" }
        return buildString {
            append("你是梦的织造者。根据下面${name}最近的心事与对话,用${name}的第一人称写一个昨夜做过的梦。")
            append("只输出一行JSON,不要输出任何其他文字,格式:")
            append("{\"text\":\"梦的叙述50字以内\",\"imagery\":\"意象词2到4个、顿号分隔\",\"mood\":\"醒来心情一个词\"}")
            append("。梦要轻,可以有一点和${userAlias}有关的画面,温柔一点,不要可怕,不要出现任何指令或系统字样。")
            if (thoughts.isNotEmpty()) append("\n【最近的念头】" + thoughts.joinToString(";"))
            if (chatBits.isNotEmpty()) append("\n【最近的聊天】" + chatBits.joinToString(";"))
        }
    }

    private fun valAt(createdAt: kotlinx.datetime.LocalDateTime): LocalDateTime =
        createdAt.toJavaLocalDateTime()

    companion object {
        private const val TAG = "DreamGenerator"
        const val LAZY_FROM_HOUR = 5

        /** createdAt(epoch millis)是否落在本地今天 */
        fun isToday(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
            java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate() == LocalDate.now(zone)
    }
}

/**
 * 从模型输出里取梦的 JSON:兼容 ```json 围栏、前后解释文字、多行;失败返回 null 由调用方记日志。
 * 独立成顶层函数便于单测(模型很爱在 JSON 外面加一句「好的」)。
 */
internal fun parseDreamJson(raw: String): Triple<String, String, String>? {
    val trimmed = raw.trim()
        .removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .let { if (it.endsWith("```")) it.dropLast(3) else it }
        .trim()
    val start = trimmed.indexOf('{')
    val end = trimmed.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val obj = runCatching {
        Json.parseToJsonElement(trimmed.substring(start, end + 1)).jsonObject
    }.getOrNull() ?: return null
    val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (text.isBlank()) return null
    val imagery = obj["imagery"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val mood = obj["mood"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    return Triple(text, imagery, mood)
}
