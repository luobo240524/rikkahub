package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import me.rerere.ai.core.Tool
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.game.ModelGameRepository
import me.rerere.rikkahub.data.db.fts.MessageFtsManager
import me.rerere.rikkahub.data.db.dao.AnniversaryDAO
import me.rerere.rikkahub.data.db.dao.MomentsPostDAO
import me.rerere.rikkahub.data.db.dao.MoodCheckinDAO
import me.rerere.rikkahub.data.db.dao.SecretDAO
import me.rerere.rikkahub.data.db.dao.SocialInteractionDAO
import me.rerere.rikkahub.data.db.dao.TimelineEventDAO
import me.rerere.rikkahub.data.event.AppEventBus
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.music.MusicPlayerController
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.stickers.StickerStore
import me.rerere.rikkahub.phoneuse.PHONE_USE_SCREENSHOT_NAME
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.phoneuse.isPhoneUseCheckedInSystem
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatImageGenService
import me.rerere.rikkahub.service.WakeRegistry
import me.rerere.tts.provider.TTSManager

class LocalTools(
    private val context: Context,
    private val eventBus: AppEventBus,
    private val ttsManager: TTSManager,
    private val settingsStore: SettingsStore,
    private val stickerStore: StickerStore,
    private val messageFtsManager: MessageFtsManager,
    private val conversationRepository: ConversationRepository,
    private val wakeRegistry: WakeRegistry,
    private val moodCheckinDAO: MoodCheckinDAO,
    private val momentsPostDAO: MomentsPostDAO,
    private val socialInteractionDAO: SocialInteractionDAO,
    private val secretDAO: SecretDAO,
    private val timelineEventDAO: TimelineEventDAO,
    private val anniversaryDAO: AnniversaryDAO,
    private val musicPlayer: MusicPlayerController,
    private val readTogether: me.rerere.rikkahub.data.readtogether.ReadTogetherRepository,
    private val worldRepository: me.rerere.rikkahub.data.world.WorldRepository,
    private val modelGameRepository: ModelGameRepository,
    private val chatImageGenService: ChatImageGenService,
    private val filesManager: FilesManager,
    private val phoneUseManager: PhoneUseManager,
) {
    val javascriptTool by lazy { buildJavascriptTool() }

    val timeTool by lazy { buildTimeInfoTool() }

    val clipboardTool by lazy { buildClipboardTool(context) }

    val ttsTool by lazy { buildTextToSpeechTool(eventBus, ttsManager, settingsStore) }

    val askUserTool by lazy { buildAskUserTool() }

    val screenTimeTool by lazy { buildScreenTimeTool(context, eventBus) }

    val calendarQueryTool by lazy { buildCalendarQueryTool(context) }

    val calendarCreateTool by lazy { buildCalendarCreateTool(context) }

    val chartDisplayTool by lazy { buildChartDisplayTool() }

    private fun phoneUseTool(conversationId: kotlin.uuid.Uuid?): Tool =
        buildPhoneUseTool(
            ownPackageName = context.packageName,
            manager = phoneUseManager,
            conversationId = conversationId?.toString(),
            saveScreenshot = { bytes ->
                filesManager.createChatFilesByByteArrays(
                    byteArrays = listOf(bytes),
                    displayName = PHONE_USE_SCREENSHOT_NAME,
                    mimeType = "image/jpeg",
                ).first().toString()
            },
            isCheckedInSystem = { isPhoneUseCheckedInSystem(context) },
        )

    fun sendStickerTool(limit: Int): Tool = buildSendStickerTool(stickerStore, limit)

    fun searchMessagesTool(assistantId: kotlin.uuid.Uuid): Tool =
        buildSearchMessagesTool(messageFtsManager, assistantId)

    fun searchMessageDetailTool(assistantId: kotlin.uuid.Uuid): Tool =
        buildSearchMessageDetailTool(conversationRepository, assistantId)

    fun wakeRecordsTool(conversationId: kotlin.uuid.Uuid): Tool =
        buildWakeRecordsTool(wakeRegistry, conversationId)

    fun worldReadTool(assistantId: String): Tool = buildWorldReadTool(worldRepository, assistantId)

    fun worldWriteTool(assistantId: String): Tool = buildWorldWriteTool(worldRepository, assistantId, context)

    fun readLetterTool(assistantId: String): Tool = buildReadLetterTool(worldRepository, assistantId)

    fun worldGardenDiaryReadTool(assistantId: String): Tool =
        buildWorldGardenDiaryReadTool(worldRepository, assistantId)

    fun worldPetDiaryReadTool(assistantId: String): Tool =
        buildWorldPetDiaryReadTool(worldRepository, assistantId)

    val moodCheckinTool by lazy { buildMoodCheckinTool(moodCheckinDAO) }

    val moodReadTool by lazy { buildMoodReadTool(moodCheckinDAO) }

    val moodInteractTool by lazy {
        buildSocialInteractTool(
            name = "mood_interact",
            targetType = "checkin",
            idParamName = "checkin_id",
            targetLabel = "mood check-in",
            socialInteractionDAO = socialInteractionDAO,
            targetContent = { id -> moodCheckinDAO.getById(id)?.phrase },
            recentTargets = {
                moodCheckinDAO.recent(10)
                    .filter { me.rerere.rikkahub.data.db.entity.isDue(it.scheduledAt) }
                    .map { it.id to it.phrase }
            },
        )
    }

    fun momentsPostTool(conversationId: kotlin.uuid.Uuid?): Tool =
        buildMomentsPostTool(momentsPostDAO, conversationId)

    val momentsReadTool by lazy { buildMomentsReadTool(momentsPostDAO) }

    val momentsInteractTool by lazy {
        buildSocialInteractTool(
            name = "moments_interact",
            targetType = "moment",
            idParamName = "post_id",
            targetLabel = "moment post",
            socialInteractionDAO = socialInteractionDAO,
            targetContent = { id -> momentsPostDAO.getById(id)?.content },
            recentTargets = {
                momentsPostDAO.recent(10)
                    .filter { me.rerere.rikkahub.data.db.entity.isDue(it.scheduledAt) }
                    .map { it.id to it.content }
            },
        )
    }

    val secretsReadTool by lazy { buildSecretsReadTool(secretDAO) }

    val secretsWriteTool by lazy { buildSecretsWriteTool(secretDAO) }

    val secretsVisibilityTool by lazy { buildSecretsVisibilityTool(secretDAO) }

    val secretsInteractTool by lazy {
        buildSocialInteractTool(
            name = "secrets_interact",
            targetType = "secret",
            idParamName = "secret_id",
            targetLabel = "secret note",
            socialInteractionDAO = socialInteractionDAO,
            targetContent = { id -> secretDAO.getById(id)?.content },
            recentTargets = {
                secretDAO.recent(10)
                    .filter { me.rerere.rikkahub.data.db.entity.isDue(it.scheduledAt) }
                    .map { it.id to it.content }
            },
        )
    }

    val timelineReadTool by lazy {
        // 聚合读:事件+朋友圈+打卡+心里话,与用户端时间轴页同口径
        buildTimelineReadTool(timelineEventDAO, momentsPostDAO, moodCheckinDAO, secretDAO)
    }

    val timelineWriteTool by lazy { buildTimelineWriteTool(timelineEventDAO) }

    val appLockListTool by lazy { buildAppLockListTool(context, settingsStore) }

    val appLockAddTool by lazy { buildAppLockAddTool(context, settingsStore) }

    val appLockRemoveTool by lazy { buildAppLockRemoveTool(context, settingsStore) }

    val appLockUnlockTool by lazy { buildAppLockUnlockTool(context, settingsStore) }

    val alarmSetTool by lazy { buildAlarmSetTool(context) }

    val voiceCallRingTool by lazy { buildVoiceCallRingTool(context, settingsStore) }

    val groupChatInviteTool by lazy { buildGroupChatInviteTool() }

    val groupChatStartTool by lazy { buildGroupChatStartTool(settingsStore) }

    val sendVoiceTool by lazy { buildSendVoiceTool(context, ttsManager, settingsStore) }

    val musicControlTool by lazy { buildMusicControlTool(musicPlayer) }

    val readTogetherTool by lazy { buildReadTogetherTool(readTogether, socialInteractionDAO) }

    fun hangUpCallTool(conversationId: kotlin.uuid.Uuid): Tool =
        buildHangUpCallTool(eventBus, conversationId)

    val imageGenTool by lazy { buildImageGenTool(chatImageGenService) }

    fun getTools(
        assistant: Assistant,
        conversationId: kotlin.uuid.Uuid? = null,
        onEndGameRoom: ((String) -> Unit)? = null,
    ): List<Tool> {
        val options = assistant.localTools
        val stickerLimit = assistant.stickerToolLimit
        val assistantId = assistant.id
        val tools = mutableListOf<Tool>()
        // 长文模式:发现/社交/语音/世界/时间轴/唤醒相关工具整组收纳(字段值保留,切回小手机模式恢复)
        val longForm = assistant.isLongFormMode
        if (options.contains(LocalToolOption.JavascriptEngine)) {
            tools.add(javascriptTool)
        }
        if (options.contains(LocalToolOption.TimeInfo)) {
            tools.add(timeTool)
        }
        if (options.contains(LocalToolOption.Clipboard)) {
            tools.add(clipboardTool)
        }
        // 语音服务总开关:没开的助手不注入任何会消耗 TTS 的工具(防误触发计费)
        if (options.contains(LocalToolOption.Tts) && assistant.voiceServiceEnabled && !longForm) {
            tools.add(ttsTool)
        }
        if (options.contains(LocalToolOption.AskUser)) {
            tools.add(askUserTool)
        }
        if (options.contains(LocalToolOption.ScreenTime)) {
            tools.add(screenTimeTool)
        }
        if (options.contains(LocalToolOption.Calendar)) {
            tools.add(calendarQueryTool)
            tools.add(calendarCreateTool)
        }
        if (options.contains(LocalToolOption.ChartDisplay)) {
            tools.add(chartDisplayTool)
        }
        if (options.contains(LocalToolOption.SendSticker)) {
            tools.add(sendStickerTool(stickerLimit))
        }
        if (options.contains(LocalToolOption.SendVoice) && assistant.voiceServiceEnabled && !longForm) {
            tools.add(sendVoiceTool)
        }
        if (options.contains(LocalToolOption.MusicControl) && !longForm) {
            tools.add(musicControlTool)
        }
        if (options.contains(LocalToolOption.ReadTogether) && !longForm) {
            tools.add(readTogetherTool)
        }
        if (options.contains(LocalToolOption.Anniversary)) {
            // 工具提示词用真实称呼;每助手用户昵称可能不同,不能懒加载单例,按调用现建
            val userName = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
            tools.add(buildAnniversaryReadTool(anniversaryDAO, userName))
            tools.add(buildAnniversaryWriteTool(anniversaryDAO, userName))
        }
        if (options.contains(LocalToolOption.SearchMessages)) {
            tools.add(searchMessagesTool(assistantId))
            tools.add(searchMessageDetailTool(assistantId))
        }
        if (assistant.autonomousWake && conversationId != null && !longForm) {
            tools.add(wakeRecordsTool(conversationId))
        }
        if (options.contains(LocalToolOption.MoodCheckin) && !longForm) {
            tools.add(moodCheckinTool)
            tools.add(moodReadTool)
            tools.add(moodInteractTool)
        }
        if (options.contains(LocalToolOption.Moments) && !longForm) {
            tools.add(momentsPostTool(conversationId))
            tools.add(momentsReadTool)
            tools.add(momentsInteractTool)
        }
        // 心里话四件套:回归「心里话」开关门控——之前无条件注入,没开发现页工具的助手也能调(工具越权)
        // 曾因开关缺失报过"助手没有发心里话的权限",现在想在某个助手身上用心里话,到 助手详情→本地工具 打开即可
        if (options.contains(LocalToolOption.Secrets) && !longForm) {
            tools.add(secretsReadTool)
            tools.add(secretsWriteTool)
            tools.add(secretsInteractTool)
            tools.add(secretsVisibilityTool)
        }
        // 时间轴双工具:每助手开关(timelineEnabled,默认关选开)——开启后 TA 能查看时间轴、记录事件与提醒
        if (assistant.timelineEnabled && !longForm) {
            tools.add(timelineReadTool)
            tools.add(timelineWriteTool)
        }
        // 「我的世界」双工具:每助手总开关(worldEnabled,默认关,助手页手动开启)——TA 真实参与碎碎念/留灯/花园/宠物
        if (assistant.worldEnabled && !longForm) {
            tools.add(worldReadTool(assistantId.toString()))
            tools.add(worldWriteTool(assistantId.toString()))
            tools.add(readLetterTool(assistantId.toString()))
            tools.add(worldGardenDiaryReadTool(assistantId.toString()))
            tools.add(worldPetDiaryReadTool(assistantId.toString()))
        }
        // 语音通话开关开启的助手:授予主动来电(响铃通知)
        // 语音服务总开关+语音通话开关都开启的助手:授予主动来电(响铃通知)
        if (assistant.voiceServiceEnabled && assistant.voiceCallEnabled && !longForm) {
            tools.add(voiceCallRingTool)
        }
        // 群聊邀请卡/直接开群聊:小手机模式下 TA 可以主动发邀请卡或自己拉起群聊
        // 通话轮(voiceCallMode)只保留挂断工具,不注入
        if (!longForm && !assistant.voiceCallMode) {
            tools.add(groupChatInviteTool)
            if (conversationId != null) tools.add(groupChatStartTool)
        }
        // 游戏室工具:仅开启了游戏室开关的助手;邀请卡 + 回应 TA 的邀请 + 结束当前游戏
        if (assistant.gameRoomEnabled && !longForm && !assistant.voiceCallMode && conversationId != null) {
            tools.add(buildGameRoomInviteTool(modelGameRepository, conversationId.toString(), assistant.id.toString()))
            tools.add(buildGameRoomAcceptTool(modelGameRepository, conversationId.toString()))
            tools.add(buildGameRoomDeclineTool(modelGameRepository, conversationId.toString()))
            tools.add(buildGameRoomEndTool(modelGameRepository, conversationId.toString(), onEndGameRoom))
        }
        // 聊天内生图:仅小手机模式 + 开启生图开关的助手(通话轮不注入，避免误触发计费)
        if (assistant.imageGenActive && !assistant.voiceCallMode) {
            tools.add(imageGenTool)
        }
        // hang_up_call:仅通话轮由 ChatService 注入(用户已授权 TA 主动挂断);普通聊天轮不出现
        if (options.contains(LocalToolOption.HangUpCall) && conversationId != null) {
            tools.add(hangUpCallTool(conversationId))
        }
        // App 锁名单管理:助手只负责 add/remove/list,验证始终由用户本人完成
        if (options.contains(LocalToolOption.AppLock)) {
            tools.add(appLockListTool)
            tools.add(appLockAddTool)
            tools.add(appLockRemoveTool)
            tools.add(appLockUnlockTool)
        }
        // 定闹钟:走系统时钟 App（ACTION_SET_ALARM）,无需用户侧额外授权
        if (options.contains(LocalToolOption.Alarm)) {
            tools.add(alarmSetTool)
        }
        // Phone Use:仅 Android 11+;白名单(小红书/抖音/微博)与敏感动作审批在工具内硬校验
        if (options.contains(LocalToolOption.PhoneUse) && PhoneUseManager.isSupported) {
            tools.add(phoneUseTool(conversationId))
        }
        return tools
    }
}
