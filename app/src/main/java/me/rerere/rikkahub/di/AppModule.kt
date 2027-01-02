package me.rerere.rikkahub.di

import kotlinx.serialization.json.Json
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.ai.tools.local.LocalTools
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.event.AppEventBus
import me.rerere.rikkahub.data.files.FileReferenceScanner
import me.rerere.rikkahub.data.music.MusicPlayerController
import me.rerere.rikkahub.data.music.NeteaseClient
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.service.ChatNotificationManager
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.ui.pages.extensions.workspace.WorkspaceTerminalSessionManager
import me.rerere.rikkahub.utils.EmojiData
import me.rerere.rikkahub.utils.EmojiUtils
import me.rerere.rikkahub.utils.JsonInstant
import me.rerere.rikkahub.utils.SoundEffectPlayer
import me.rerere.rikkahub.utils.UpdateChecker
import me.rerere.rikkahub.web.WebServerManager
import me.rerere.tts.provider.TTSManager
import org.koin.dsl.module

val appModule = module {
    single<Json> { JsonInstant }

    single {
        AppEventBus()
    }

    single {
        me.rerere.rikkahub.service.WakeRegistry(
            java.io.File(get<android.content.Context>().filesDir, "wake_records.json")
        )
    }

    single {
        me.rerere.rikkahub.service.WakeProposalStore(
            java.io.File(get<android.content.Context>().filesDir, "wake_proposals.json")
        )
    }

    single {
        NeteaseClient()
    }

    single {
        MusicPlayerController(get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.readtogether.ReadTogetherRepository(get())
    }

    single {
        PhoneUseManager()
    }

    single {
        FileReferenceScanner(
            settingsStore = get(),
            messageNodeDAO = get(),
        )
    }

    single {
        LocalTools(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get())
    }

    single {
        me.rerere.rikkahub.service.ChatImageGenService(get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.stickers.StickerStore(get())
    }

    single {
        UpdateChecker(
            client = get(),
            appScope = get(),
        )
    }

    single {
        AppScope()
    }

    single<EmojiData> {
        EmojiUtils.loadEmoji(get())
    }

    single {
        TTSManager(get())
    }

    single {
        SoundEffectPlayer(get())
    }

    single {
        WorkspaceTerminalSessionManager(get(), get())
    }

    // 生成通知与业务解耦：ChatService 只发事件，通知由这里消费；
    // createdAtStart 保证进程启动即订阅，否则后台生成的事件会因无订阅者而丢失
    single(createdAtStart = true) {
        ChatNotificationManager(
            context = get(),
            appScope = get(),
            eventBus = get(),
            settingsStore = get(),
        )
    }

    single {
        ChatToolFactory(
            json = get(),
            memoryRepository = get(),
            conversationRepository = get(),
            localTools = get(),
            mcpManager = get(),
            skillManager = get(),
            workspaceRepository = get(),
        )
    }

    // 生命体征打点器:fire-and-forget 记情绪脉冲,失败静默不影响聊天主链路
    single {
        me.rerere.rikkahub.service.VitalsRecorder(
            vitalsDAO = get(),
            affectDAO = get(), // 「此刻体感」注入优先读情感引擎,与门控同源
            appScope = get(),
        )
    }

    // r435:数值变动档案(每助手一个 JSON 文件)
    single {
        me.rerere.rikkahub.service.AffectLedger(
            java.io.File(get<android.content.Context>().filesDir, "affect_ledger"),
        )
    }

    // 情感状态读写:所有「事件 → 情绪」统一走这里(聊天/朋友圈/信/宠物/打卡/秘密/梦)
    single {
        me.rerere.rikkahub.service.AffectRecorder(
            affectDAO = get(),
            affectLedger = get(),
        )
    }

    // 评价器:让主模型判断「这件事对 TA 意味着什么」(12 维结构化),失败静默返回 null
    single {
        me.rerere.rikkahub.service.AppraisalService(
            settingsStore = get(),
            providerManager = get(),
            affectRecorder = get(), // 关系账本:评价器要知道「我们多近」才能判断目标相关性
        )
    }

    // 内心世界打点器:11 股驱力 decay-on-read 结算/念头落库/梦写入,同样 fire-and-forget
    single {
        me.rerere.rikkahub.service.InnerWorldRecorder(
            innerWorldDAO = get(),
            vitalsDAO = get(),
            affectDAO = get(), // 展示层合并:内心世界页优先读情感引擎(与生命体征页同源)
            affectLedger = get(), // r435:数值变动档案
            appScope = get(),
        )
    }

    // 梦生成:早间 worker 与「页面/聊天懒生成」共用;状态挂单例,梦境页轮询能读到
    single {
        me.rerere.rikkahub.service.DreamGenerator(
            settingsStore = get(),
            providerManager = get(),
            conversationRepo = get(),
            recorder = get(),
            scope = get<AppScope>(),
        )
    }

    // 共同阅读学习:读章节→摘要/笔记/记忆/技能提案(单章聊天模型,整本/自动快速模型)
    single {
        me.rerere.rikkahub.service.ReadTogetherStudyService(
            readTogether = get(),
            memoryRepository = get(),
            skillManager = get(),
            settingsStore = get(),
            providerManager = get(),
            appScope = get(),
        )
    }

    // 生命体征小模型兜底:主模型没吐自评标签时用快速小模型补一次情绪分析
    single {
        me.rerere.rikkahub.service.VitalsFallbackAnalyzer(
            settingsStore = get(),
            providerManager = get(),
            innerWorldRecorder = get(),
            appScope = get(),
        )
    }

    // r436:唤醒记录台账(每助手一个 JSON 文件)
    single {
        me.rerere.rikkahub.service.WakeLedger(
            java.io.File(get<android.content.Context>().filesDir, "wake_ledger"),
        )
    }

    single {
        ChatService(
            context = get(),
            appScope = get(),
            appEventBus = get(),
            settingsStore = get(),
            conversationRepo = get(),
            memoryRepository = get(),
            generationLoop = get(),
            translationHandler = get(),
            templateTransformer = get(),
            providerManager = get(),
            chatToolFactory = get(),
            mcpManager = get(),
            filesManager = get(),
            workspaceRepository = get(),
            folderRepository = get(),
            musicPlayer = get(),
            readTogether = get(),
            timelineEventDAO = get(),
            anniversaryDAO = get(),
            vitalsRecorder = get(),
            innerWorldRecorder = get(),
            dreamGenerator = get(),
            worldRepository = get(),
            affectRecorder = get(),
            appraisalService = get(),
            wakeLedger = get(),
            wakeProposalStore = get(),
            modelConsult = get(),
            modelGroupRepository = get(),
            modelGameRepository = get(),
            stickerStore = get(),
            phoneUseManager = get(),
        )
    }

    single {
        me.rerere.rikkahub.service.SocialNotifyController(
            context = get(),
            settingsStore = get(),
            conversationRepo = get(),
            chatService = get(),
        )
    }

    // 语音通话全局会话:脱离页面生命周期,通话页退出/退桌面后通话继续挂后台(FGS microphone 保活)
    single {
        me.rerere.rikkahub.ui.pages.call.VoiceCallSessionManager(
            settingsStore = get(),
            chatService = get(),
            conversationRepository = get(),
            context = get(),
            client = get(),
            appScope = get(),
            eventBus = get(),
        )
    }

    single {
        WebServerManager(
            context = get(),
            appScope = get(),
            chatService = get(),
            conversationRepo = get(),
            folderRepo = get(),
            settingsStore = get(),
            filesManager = get()
        )
    }
}
