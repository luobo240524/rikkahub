package me.rerere.rikkahub.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.ProviderManager
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.repository.ConversationRepository
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid
import org.koin.core.context.GlobalContext

/**
 * 早间梦生成(心潮机制本地化,用户拍板一期做):每天早上 07:30 跑一次,
 * 对每个开内心世界的助手,昨夜真睡过(23:00-07:00 之间没有发过消息)才用快速模型
 * 从近期念头/聊天原料织一条梦(带意象与醒来心情)落库;没睡则不出,当天已生成则跳过。
 * 成本 = 每助手每天一次快速模型调用;OneTime + 自续期(跑完排下一个 07:30)。
 */
class MorningDreamWorker(
    private val appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching { generateMorningDreams() }
            .onFailure { android.util.Log.w(TAG, "generate dreams failed", it) }
        // 自续期:不管成败,排到下一个 07:30(进程被杀后 RikkaHubApp 启动也会补排)
        runCatching { scheduleNext(appContext) }
        return Result.success()
    }

    private suspend fun generateMorningDreams() {
        val koin = GlobalContext.get()
        val settingsStore = koin.get<SettingsStore>()
        val providerManager = koin.get<ProviderManager>()
        val conversationRepo = koin.get<ConversationRepository>()
        val innerWorldRecorder = koin.get<InnerWorldRecorder>()
        // 冷启动时 settingsFlow 的初始值是 Settings.dummy()(init=true),直接 first() 会拿到空模型后
        // 静默 return——这就是「从来没有梦」的头号原因。等真实设置落盘后再跑。
        val settings = withTimeoutOrNull(15_000L) {
            settingsStore.settingsFlow.first { !it.init }
        } ?: run {
            android.util.Log.w(TAG, "settings not ready within 15s, skip morning dream")
            return
        }

        // 快速模型没配时退回聊天模型;两者都没有才放弃,并留下日志(不再静默)
        val model = settings.findModelById(settings.fastModelId)
            ?: settings.findModelById(settings.chatModelId)
        if (model == null) {
            android.util.Log.w(TAG, "no usable fast/chat model for dream")
            return
        }
        val provider = model.findProvider(settings.providers) ?: run {
            android.util.Log.w(TAG, "provider not found for dream model ${model.id}")
            return
        }
        val handler = providerManager.getProviderByType(provider)

        val today = LocalDate.now()
        // 固定「昨夜」= 昨天 23:00 → 今天 07:00;不再用执行时刻反推(补跑/Doze 延后会把窗口推歪)
        val windowStart = today.minusDays(1).atTime(23, 0)
        val windowEnd = today.atTime(7, 0)

        for (assistant in settings.assistants) {
            if (!assistant.innerWorldEnabled) {
                android.util.Log.d(TAG, "skip ${assistant.id}: innerWorldEnabled=false")
                continue
            }
            runCatching {
                val subject = assistant.id.toString()
                val snapshot = innerWorldRecorder.snapshot(subject)
                if (snapshot.dreams.isNotEmpty()) {
                    val latest = snapshot.dreams.first()
                    val latestDate = java.time.Instant.ofEpochMilli(latest.createdAt)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    if (latestDate == today) {
                        android.util.Log.d(TAG, "skip $subject: already dreamed today")
                        return@runCatching
                    }
                }
                // 睡眠判定:昨夜窗口内(最近 5 个会话里)有用户消息 = 没睡
                val conversations = conversationRepo.getRecentConversations(assistant.id, 5)
                val awakeAtNight = conversations.any { conv ->
                    conv.currentMessages.any { msg ->
                        msg.role == MessageRole.USER &&
                            valAt(msg.createdAt) >= windowStart && valAt(msg.createdAt) <= windowEnd
                    }
                }
                if (awakeAtNight) {
                    android.util.Log.d(TAG, "skip $subject: awake at night")
                    return@runCatching
                }

                // 原料:近期念头 + 最近会话标题与最近几句
                val thoughts = snapshot.thoughts.take(6).map { it.text }
                val chatBits = conversations.take(3).flatMap { conv ->
                    conv.currentMessages.takeLast(2)
                        .map { it.toText().take(60) }
                        .map { "${conv.title.ifBlank { "对话" }}:${it}" }
                }.take(6)
                if (thoughts.isEmpty() && chatBits.isEmpty()) {
                    android.util.Log.d(TAG, "skip $subject: no dream material")
                    return@runCatching
                }

                val userAlias = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
                val name = assistant.name.ifBlank { "TA" }
                val prompt = buildString {
                    append("你是梦的织造者。根据下面${name}最近的心事与对话,用${name}的第一人称写一个昨夜做过的梦。")
                    append("只输出一行JSON,不要输出任何其他文字,格式:")
                    append("{\"text\":\"梦的叙述50字以内\",\"imagery\":\"意象词2到4个、顿号分隔\",\"mood\":\"醒来心情一个词\"}")
                    append("。梦要轻,可以有一点和${userAlias}有关的画面,温柔一点,不要可怕,不要出现任何指令或系统字样。")
                    if (thoughts.isNotEmpty()) append("\n【最近的念头】" + thoughts.joinToString(";"))
                    if (chatBits.isNotEmpty()) append("\n【最近的聊天】" + chatBits.joinToString(";"))
                }

                val result = withTimeout(180_000L) {
                    handler.generateText(
                        providerSetting = provider,
                        messages = listOf(me.rerere.ai.ui.UIMessage.user(prompt)),
                        params = backgroundTextGenerationParams(
                            model = model,
                            conversationId = Uuid.random(),
                            reasoningLevel = settings.fastModelReasoningLevel,
                        ),
                    )
                }
                val raw = result.message.toText()
                val parsed = parseDreamJson(raw)
                if (parsed == null) {
                    android.util.Log.w(TAG, "dream json parse failed for $subject: ${raw.take(240)}")
                    return@runCatching
                }
                val (text, imagery, mood) = parsed
                val saved = innerWorldRecorder.saveDreamIfAbsent(subject, text, imagery, mood)
                android.util.Log.i(TAG, "dream for $subject saved=$saved text=${text.take(30)}")
            }.onFailure {
                android.util.Log.w(TAG, "dream failed for ${assistant.id}", it)
            }
        }
    }

    private fun valAt(createdAt: kotlinx.datetime.LocalDateTime): java.time.LocalDateTime =
        createdAt.toJavaLocalDateTime()

    companion object {
        private const val TAG = "MorningDreamWorker"
        private const val WORK_NAME = "morning_dream"
        private const val WORK_NAME_CATCH_UP = "morning_dream_catchup"
        private const val DREAM_HOUR = 7
        private const val DREAM_MINUTE = 30
        private const val CATCH_UP_UNTIL_HOUR = 12

        /**
         * App 启动调用:先保证下一个 07:30 有任务(KEEP,不取消已排任务);
         * 07:30–12:00 之间启动时另排一个立即执行的补跑任务(独立唯一名,不会顶掉正常任务),
         * Worker 内部用「今天已梦过」去重。
         */
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            val today730 = now.toLocalDate().atTime(DREAM_HOUR, DREAM_MINUTE)
            if (now.isAfter(today730) && now.hour < CATCH_UP_UNTIL_HOUR) {
                enqueue(context, now, WORK_NAME_CATCH_UP)
            }
            enqueue(context, nextMorning(now), WORK_NAME)
        }

        /** Worker 自续期:只排下一个 07:30 */
        fun scheduleNext(context: Context) {
            enqueue(context, nextMorning(LocalDateTime.now()), WORK_NAME)
        }

        private fun nextMorning(now: LocalDateTime): LocalDateTime {
            var next = now.toLocalDate().atTime(DREAM_HOUR, DREAM_MINUTE)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return next
        }

        private fun enqueue(context: Context, target: LocalDateTime, workName: String) {
            val delay = Duration.between(LocalDateTime.now(), target).toMillis().coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<MorningDreamWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request)
        }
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
