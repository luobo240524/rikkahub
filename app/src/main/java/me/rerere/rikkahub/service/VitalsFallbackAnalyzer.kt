package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.ai.provider.ProviderManager
import me.rerere.common.android.Logging
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.vitals.VitalsTagParser
import org.koin.core.context.GlobalContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/**
 * 生命体征小模型兜底:主模型没吐自评标签时,用「设置→模型→快速小模型」读本轮对话,
 * 补一次情绪分析并走同一条 report 落库(VAD 词典两级算分同样生效)。
 * 用户配免费小模型则零成本;快速小模型没配置就静默跳过。
 * 节流(r386):15s 只约束 vitals 报数(多步工具循环每步都会触发 onGenerationFinish,避免高频打点);
 * 心声/念头不受节流——只要内心世界开启,每轮都产,保证气泡角标每轮都有心声。
 * 全程 fire-and-forget + runCatching,绝不影响聊天主链路。
 */
class VitalsFallbackAnalyzer(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
    private val vitalsRecorder: VitalsRecorder,
    private val innerWorldRecorder: InnerWorldRecorder,
    private val appScope: AppScope,
) {
    companion object {
        private const val TAG = "VitalsFallback"
        private val lastFallbackAt = ConcurrentHashMap<String, Long>()
        private const val THROTTLE_MS = 15_000L
        private const val USER_MAX = 150
        private const val REPLY_MAX = 700

        // r392: 解析失败/空回复/模型失败时的兜底心声池——轮转取句,避免每轮都是「…」显得敷衍。
        // 只用于气泡角标兜底,不落念头池、不改驱力,纯展示。
        private val FALLBACK_VOICES = listOf(
            "……",
            "就这样待着也挺好。",
            "此刻心里安安静静的。",
            "有些话到了嘴边又咽回去了。",
            "我在想刚才那句话。",
            "说不上来是什么滋味。",
        )
        private val fallbackCounter = java.util.concurrent.atomic.AtomicInteger(0)
        private fun fallbackVoice(): String {
            val idx = (fallbackCounter.getAndIncrement() and Int.MAX_VALUE) % FALLBACK_VOICES.size
            return FALLBACK_VOICES[idx]
        }
    }

    fun analyzeFallback(
        subject: String,
        assistantName: String,
        userAlias: String,
        userText: String,
        replyText: String,
        innerWorldEnabled: Boolean = false,
        conversationId: Uuid? = null, // 心声注解写回用;null=旧调用方/无法定位消息,只落念头池
        replyId: Uuid? = null,
        reportVitals: Boolean = true, // r386:主模型已报数时传 false,本次兜底只补心声不重复打点
    ) {
        appScope.launch {
            // r392: 心声写回统一出口——任何失败路径都要补一句兜底,保证气泡角标不缺。
            // 只有开了内心世界、且能定位到本轮消息时才真正写;否则只记日志。
            suspend fun writeVoice(text: String, reason: String) {
                if (!innerWorldEnabled) return
                Logging.log(TAG, "writeVoice[$reason]: $text")
                if (conversationId != null && replyId != null) {
                    runCatching {
                        GlobalContext.get().get<ChatService>()
                            .attachInnerVoice(conversationId, replyId, text.trim().take(40))
                    }.onFailure { Logging.log(TAG, "attachInnerVoice failed: $it") }
                }
            }

            runCatching {
                // r392: 空回复轮(纯工具/自主活动)不调模型,避免污染 vitals/驱力;
                // 但内心世界开启时仍补一句兜底心声——上层 silentRound 已挡掉真正的后台轮。
                if (replyText.isBlank()) {
                    writeVoice(fallbackVoice(), "empty-reply")
                    return@launch
                }
                val now = System.currentTimeMillis()
                val last = lastFallbackAt[subject] ?: 0L
                // r386: 15s 节流只拦 vitals 报数,不再拦心声/念头——每轮都要产心声
                val throttled = now - last < THROTTLE_MS
                if (!throttled) lastFallbackAt[subject] = now

                val settings = settingsStore.settingsFlow.first()
                // r392: 快速模型缺配置时也补兜底心声,不再静默吞
                val model = settings.findModelById(settings.fastModelId)
                if (model == null) {
                    writeVoice(fallbackVoice(), "no-fast-model")
                    return@launch
                }
                val provider = model.findProvider(settings.providers)
                if (provider == null) {
                    writeVoice(fallbackVoice(), "no-provider")
                    return@launch
                }
                val handler = providerManager.getProviderByType(provider)

                val name = assistantName.ifBlank { "TA" }
                val prompt = buildString {
                    append("你是情绪分析器。根据下面的对话记录,判断${name}此刻真实的内在状态。")
                    append("只输出一行JSON,不要输出任何其他文字,格式:")
                    append("{\"v\":效价-1到1,\"a\":唤醒0到1,\"emo\":\"一两个词的情绪\",\"cause\":\"起因一句话\",\"w\":强度0到1,\"neg\":false,\"iv\":\"一句第一人称心声不超过20字\",\"th\":\"一个此刻冒出来的具体念头不超过30字\",\"ev\":\"事件标签\",\"conf\":0到1}")
                    append("。如实评估不表演:普通闲聊 v 接近 0、a 较低;被夸/被关心/兴奋才明显非零;被冷落/难过/委屈为负。")
                    // r386: iv 必须每轮都有——普通闲聊也要有一句轻描淡写的内心独白,不再允许留空
                    append("iv 用${name}自己的口吻写一句内心独白,每轮都必须填、不能留空;")
                    append("哪怕只是平静地 noting 当下也写一句(如「就这样待着也挺好」),不超过20字。")
                    append("th 写一个具体的、和对话有关的念头;不想写可留空。")
                    append("ev 从这十个里选最贴近本轮对话的 1 到 2 个:夸奖/关心/想念/邀约/分享/暧昧/承诺/倾诉/冷落/争吵;多个用中文逗号分隔;都不贴就留空字符串。")
                    append("conf 表示你对 ev 判断的确定程度 0 到 1;拿不准就给 0.3 以下,不要为了填而填。")
                    append("\n【${userAlias}的消息】")
                    append(userText.trim().take(USER_MAX))
                    append("\n【${name}的回复】")
                    append(replyText.trim().take(REPLY_MAX))
                }

                val result = handler.generateText(
                    providerSetting = provider,
                    messages = listOf(me.rerere.ai.ui.UIMessage.user(prompt)),
                    params = backgroundTextGenerationParams(
                        model = model,
                        conversationId = Uuid.random(), // 一次性调用,sessionId 仅用于请求追踪
                        reasoningLevel = settings.fastModelReasoningLevel,
                    ),
                )

                val rawText = result.message.toText()
                val parsed = VitalsTagParser.parseFlexible(rawText)
                if (parsed == null) {
                    // r392: 偶发缺心声的头号原因——小模型偶尔吐半截/夹解释文字,解析失败直接吞。
                    // 现在补兜底 + 记原始输出前 120 字,便于定位是哪家模型爱犯。
                    Logging.log(TAG, "parse failed, raw(head)=${rawText.take(120)}")
                    writeVoice(fallbackVoice(), "parse-failed")
                    return@launch
                }
                // vitals 报数仍按 15s 节流,且主模型已报数时跳过;心声/念头每轮都走
                if (reportVitals && !throttled) {
                    vitalsRecorder.report(
                        subject = subject,
                        valenceTarget = parsed.v,
                        arousalTarget = parsed.a,
                        emo = parsed.emo,
                        cause = parsed.cause,
                        intensity = parsed.w,
                        negated = parsed.neg,
                    )
                }
                // 内心世界:心声/念头落念头池 + 事件/关键词融合改驱力(iv/th/ev 都是同一次请求的副产物,零额外开销)
                if (innerWorldEnabled) {
                    innerWorldRecorder.onInnerVoice(subject, parsed.iv, parsed.th)
                    innerWorldRecorder.onDriveSignal(
                        subject = subject,
                        userText = userText,
                        replyText = replyText,
                        events = parsed.evs,
                        // 没报 conf 视为不达标:只允许本地关键词做微调(precision-first)
                        confidence = parsed.conf ?: 0f,
                    )
                    // 心声写回该轮助手消息(气泡下折叠角标)。r392:空串也用轮转兜底句,
                    // 不再永远显示「…」;统一走 writeVoice 出口。
                    val voice = parsed.iv.trim().ifEmpty { fallbackVoice() }
                    writeVoice(voice, "parsed")
                }
            }.onFailure {
                // r392: 快速模型网络异常/请求失败也补兜底,不再静默吞
                Logging.log(TAG, "analyzeFallback failed: $it")
                appScope.launch { writeVoice(fallbackVoice(), "exception") }
            }
        }
    }
}
