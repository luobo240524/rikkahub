package me.rerere.rikkahub.ui.pages.world

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.game.ModelGameRepository
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.gameAuthor
import me.rerere.rikkahub.data.model.gameAuthorName
import me.rerere.rikkahub.data.model.gameId
import me.rerere.rikkahub.data.model.groupAuthor
import me.rerere.rikkahub.data.model.groupAuthorName
import me.rerere.rikkahub.data.model.groupId
import me.rerere.rikkahub.service.ModelConsultService
import me.rerere.rikkahub.data.db.entity.isDue
import me.rerere.rikkahub.data.music.MusicPlayerController
import me.rerere.rikkahub.data.music.NeteaseClient
import me.rerere.rikkahub.data.world.CoverState
import me.rerere.rikkahub.data.world.DrawnState
import me.rerere.rikkahub.data.world.GardenEngine
import me.rerere.rikkahub.data.world.GardenState
import me.rerere.rikkahub.data.world.HomeState
import me.rerere.rikkahub.data.world.EnvelopeState
import me.rerere.rikkahub.data.world.LightsState
import me.rerere.rikkahub.data.world.LetterDraft
import me.rerere.rikkahub.data.world.PostOfficeState
import me.rerere.rikkahub.data.world.MusicPageState
import me.rerere.rikkahub.data.world.PageSong
import me.rerere.rikkahub.data.world.PetState
import me.rerere.rikkahub.data.world.ThoughtsState
import me.rerere.rikkahub.data.world.WorldConstants
import me.rerere.rikkahub.data.world.WorldRepository
import me.rerere.rikkahub.data.world.toPageLogs
import me.rerere.rikkahub.data.world.toPagePlants
import me.rerere.rikkahub.data.world.toPageLetter
import me.rerere.rikkahub.data.world.toPagePet
import me.rerere.rikkahub.data.world.toPageReleasedPet
import me.rerere.rikkahub.data.world.toPageThought
import me.rerere.rikkahub.data.world.toPageLights
import me.rerere.rikkahub.data.world.toGardenExtras
import me.rerere.rikkahub.data.world.toGiftRecords
import me.rerere.rikkahub.utils.JsonInstant

/**
 * 「你的世界」JS 桥:页面通过 window.AndroidWorld 调用(WebViewState.interfaces 注入)。
 * 每个 @JavascriptInterface 方法都在 WebView 的 JavaBridge 线程跑,runBlocking 等仓库层落库后
 * 返回该页**最新状态 JSON**(页面拿到直接整页重渲,单一往返、无需反向 evaluate 推送)。
 * 错误统一折成 {"error": "..."} 字符串返回,不让桥线程崩。
 */
class WorldJsBridge(
    private val context: Context,
    private val assistantId: String,
    private val assistantName: String,
    private val userAlias: String, // 用户昵称(页面署名用,空则各页退默认)
    private val avatar: Avatar,
    private val repository: WorldRepository,
    private val music: MusicPlayerController,
    private val modelConsult: ModelConsultService,
    private val chatService: me.rerere.rikkahub.service.ChatService,
    private val gameRepository: ModelGameRepository,
    private val conversationId: String? = null,
    private val pendingGameId: String? = null,
    private val pendingGameKind: String? = null,
    initialLetterId: Long = 0L,
) {
    /** 原生壳注入:回写 JS(主线程由壳切);游戏 AI 完成后调 window.__gameReply(reqId, json) */
    var evalJs: ((String) -> Unit)? = null
    private val gameScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /**
     * 游戏落库串行队列:gameLog/gameEnd/开局备注从 JS 桥线程只入队立即返回,
     * 由单个后台协程按顺序执行——避免 appendConversationMessage/appendSyntheticStatusNote
     * join 生成任务或在长对话上读写数据库时把 WebView JS 线程卡住(聊天框/输入框冻结)。
     */
    private val gameOps = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    /** 通知深链目标信;池化复用桥时由页面每次进页更新(不能重建桥,缓存页绑着旧实例) */
    private var targetLetterId: Long = initialLetterId

    init {
        gameScope.launch {
            for (op in gameOps) {
                runCatching { op() }
            }
        }
    }

    fun updateInitialLetterId(id: Long) {
        targetLetterId = id
    }

    /** 原生壳注入:页面跳转走原生 loadUrl(主线程) */
    var onNav: ((String) -> Unit)? = null

    /** 原生壳注入:页面内「←」回退(优先 WebView 历史,没有历史才退出路由;主线程) */
    var onBack: (() -> Unit)? = null

    /** 原生壳注入:用户在世界页的交互动作 → 后台提醒助手(与社交通知同机制) */
    var onUserAction: ((String) -> Unit)? = null

    private fun err(e: Throwable): String =
        JsonInstant.encodeToString(mapOf("error" to (e.message ?: "error")))

    /** 用户动作 → 通知回调(JavaBridge 线程,回调方自行切线程) */
    private fun notifyUser(summary: String) {
        runCatching { onUserAction?.invoke(summary) }
    }

    /**
     * 助手图片头像地址 → 页面可加载的地址。
     * http(s)/data: 直接透传;content:// 与本地文件路径(coil 能加载,WebView 跨源加载不了)
     * 读字节转 base64 data URL,封面圆窗才能铺满图片而不是退回首字。
     */
    private fun resolveAvatarUrl(raw: String?): String? {
        val url = raw ?: return null
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("data:")) return url
        return runCatching {
            val bytes: ByteArray? = if (url.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
            } else {
                val path = url.removePrefix("file://")
                File(path).takeIf { it.isFile }?.readBytes()
            }
            val data = bytes ?: return null
            val mime = when {
                data.size >= 3 && data[0] == 0x89.toByte() && data[1] == 0x50.toByte() && data[2] == 0x4E.toByte() -> "image/png"
                data.size >= 2 && data[0] == 0xFF.toByte() && data[1] == 0xD8.toByte() -> "image/jpeg"
                data.size >= 4 && data[0] == 0x52.toByte() && data[1] == 0x49.toByte() && data[2] == 0x46.toByte() && data[3] == 0x46.toByte() -> "image/webp"
                data.size >= 3 && data[0] == 0x47.toByte() && data[1] == 0x49.toByte() && data[2] == 0x46.toByte() -> "image/gif"
                else -> "image/jpeg"
            }
            "data:$mime;base64," + Base64.encodeToString(data, Base64.NO_WRAP)
        }.getOrNull()
    }

    // ================= 状态快照 =================

    private suspend fun buildState(page: String, fail: String? = null): String {
        val now = System.currentTimeMillis()
        return when (page) {
            "cover" -> {
                val st = repository.getState(assistantId)
                JsonInstant.encodeToString(
                    CoverState(
                        wallKey = st?.wallKey.orEmpty(),
                        decoKey = st?.decoKey.orEmpty(),
                        name = assistantName,
                        avatarChar = assistantName.firstOrNull()?.toString() ?: "TA",
                        avatarEmoji = (avatar as? Avatar.Emoji)?.content,
                        avatarUrl = resolveAvatarUrl((avatar as? Avatar.Image)?.url),
                    )
                )
            }
            "home" -> JsonInstant.encodeToString(
                HomeState(
                    lights = repository.litLightCountFromTa(assistantId),
                    mailbox = repository.mailboxUndrawnCount(assistantId),
                    // 留灯卡已改 envelope 入口:角标改数待送达信件(亮灯数据暂留但无入口)
                    letters = repository.getLettersSnapshot(assistantId).count { !isDue(it.scheduledAt, now) },
                    name = assistantName,
                )
            )
            "thoughts" -> JsonInstant.encodeToString(
                ThoughtsState(
                    thoughts = repository.observeThoughts(assistantId).first()
                        .map { toPageThought(it, assistantName, userAlias) }
                )
            )
            "envelope" -> {
                val letters = repository.getLettersSnapshot(assistantId)
                EnvelopeState(
                    lights = repository.litLightCountFromTa(assistantId),
                    letters = letters.count { isDue(it.scheduledAt, now) },
                    pendingLetters = letters.count { !isDue(it.scheduledAt, now) },
                ).let { JsonInstant.encodeToString(it) }
            }
            "postoffice" -> JsonInstant.encodeToString(
                PostOfficeState(
                    letters = repository.getLettersSnapshot(assistantId).map { toPageLetter(it, assistantName, userAlias, now) },
                    name = assistantName,
                    userAlias = userAlias,
                )
            )
            "lights" -> JsonInstant.encodeToString(
                toPageLights(repository.observeLights(assistantId).first(), assistantName, userAlias)
            )
            "garden" -> {
                val flowers = repository.getFlowersSnapshot(assistantId)
                val (vase, bouquet, album) = toGardenExtras(flowers, assistantName, userAlias)
                GardenState(
                    plants = toPagePlants(repository.fetchPlantsWithDecay(assistantId)),
                    logs = toPageLogs(repository.observeGardenLog(assistantId).first()),
                    compost = repository.currentCompost(assistantId),
                    difficulty = repository.getGardenDifficulty(assistantId),
                    vase = vase,
                    taBouquet = bouquet,
                    album = album,
                    gifts = toGiftRecords(flowers, assistantName, userAlias),
                    fail = fail,
                    name = assistantName,
                    userAlias = userAlias,
                ).let { JsonInstant.encodeToString(it) }
            }
            "pet" -> {
                val pets = repository.observePets(assistantId).first()
                val eventsByPet = pets.associate { pet ->
                    pet.id to repository.getPetEventsSnapshot(assistantId, pet.id)
                }
                JsonInstant.encodeToString(
                    PetState(
                        pets = pets.map { pet -> toPagePet(pet, eventsByPet[pet.id].orEmpty(), now) },
                        pantry = repository.currentGranary(assistantId),
                        full = pets.size >= WorldConstants.MAX_PETS,
                        fail = fail,
                        name = assistantName,
                        userAlias = userAlias,
                        released = repository.getReleasedPets(assistantId).map { it.toPageReleasedPet() },
                    )
                )
            }
            else -> "{}"
        }
    }

    @JavascriptInterface
    fun getInitialLetterId(): Long = targetLetterId

    @JavascriptInterface
    fun getState(page: String): String = runBlocking {
        runCatching { buildState(page) }.getOrElse { err(it) }
    }

    // ================= 导航 =================

    @JavascriptInterface
    fun nav(page: String) {
        onNav?.invoke(page)
    }

    @JavascriptInterface
    fun back() {
        onBack?.invoke()
    }

    // ================= 碎碎念 =================

    @JavascriptInterface
    fun addThought(mood: String, text: String): String = runBlocking {
        runCatching {
            if (text.isNotBlank()) {
                repository.addThought(assistantId, "user", text.trim(), mood)
                notifyUser("写了一则碎碎念「${text.trim()}」")
            }
            buildState("thoughts")
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun drawMailbox(): String = runBlocking {
        runCatching {
            JsonInstant.encodeToString(
                DrawnState(
                    repository.drawFromMailbox(assistantId)?.let { toPageThought(it, assistantName, userAlias) }
                )
            )
        }.getOrElse { err(it) }
    }

    // ================= 留灯 =================

    private fun lightsOp(action: suspend () -> Unit): String = runBlocking {
        runCatching {
            action()
            buildState("lights")
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun addLight(text: String): String = lightsOp {
        if (text.isNotBlank()) {
            repository.addLight(assistantId, "user", text.trim())
            notifyUser("为${assistantName}留了一盏灯「${text.trim()}」")
        }
    }

    @JavascriptInterface
    fun extinguish(id: Long): String = lightsOp {
        repository.extinguishLight(assistantId, id)
    }

    // ================= 信件 =================

    private fun lettersOp(action: suspend () -> Unit): String = runBlocking {
        runCatching {
            action()
            buildState("postoffice")
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun addLetter(text: String, scheduledAt: Long): String = lettersOp {
        repository.addLetter(assistantId, "user", text, scheduledAt.takeIf { it > 0L })?.let {
            notifyUser(if (it.scheduledAt != null) "写了一封预约信" else "写了一封信")
            me.rerere.rikkahub.service.WorldLetterDeliveryWorker.schedule(context.applicationContext, it.id, it.scheduledAt)
        }
    }

    @JavascriptInterface
    fun openLetter(id: Long): String = lettersOp {
        repository.openLetter(assistantId, id)
    }

    // 写信草稿:存 SharedPreferences(不用 Room,写信用不着迁移;commit 同步落盘,
    // 页面/进程崩掉也不丢)。每助手一份,发送成功后由页面调 clearLetterDraft。
    private val draftPrefs by lazy {
        context.getSharedPreferences("world_letter_draft", Context.MODE_PRIVATE)
    }

    private fun draftKey(suffix: String) = "${assistantId}_$suffix"

    @JavascriptInterface
    fun getLetterDraft(): String = runCatching {
        JsonInstant.encodeToString(
            LetterDraft(
                text = draftPrefs.getString(draftKey("text"), null).orEmpty(),
                scheduledAt = draftPrefs.getLong(draftKey("at"), 0L),
            )
        )
    }.getOrElse { err(it) }

    @JavascriptInterface
    fun saveLetterDraft(text: String, scheduledAt: Long): String = runCatching {
        draftPrefs.edit()
            .putString(draftKey("text"), text)
            .putLong(draftKey("at"), scheduledAt.takeIf { it > 0L } ?: 0L)
            .commit()
        JsonInstant.encodeToString(mapOf("ok" to true))
    }.getOrElse { err(it) }

    @JavascriptInterface
    fun clearLetterDraft(): String = runCatching {
        draftPrefs.edit()
            .remove(draftKey("text"))
            .remove(draftKey("at"))
            .commit()
        JsonInstant.encodeToString(mapOf("ok" to true))
    }.getOrElse { err(it) }

    // ================= 花园 v3(一茬一茬的循环) =================

    /** 动作返回失败原因码则随状态回传给页面提示;成功返回 null 并按需提醒助手 */
    private fun gardenOp(action: suspend () -> String?): String = runBlocking {
        runCatching {
            val fail = action()
            buildState("garden", fail)
        }.getOrElse { err(it) }
    }

    private fun gardenResult(r: WorldRepository.GardenOp): String? {
        if (r is WorldRepository.GardenOp.Ok) {
            notifyUser(r.message)
            return null
        }
        return (r as WorldRepository.GardenOp.Failed).reason
    }

    @JavascriptInterface
    fun sow(slot: Int, sp: String): String = gardenOp {
        // 盆被 TA 抢先种上/花种不对时 sow 返回 false:别报成功,让页面提示换盆
        if (repository.sow(assistantId, slot, sp, "user")) {
            notifyUser("在花园里种下了「${WorldConstants.flowerName(sp)}」")
            null
        } else {
            "not_empty"
        }
    }

    @JavascriptInterface
    fun water(): String = gardenOp {
        if (repository.water(assistantId, "user") != null) {
            notifyUser("给花园的花浇了水")
            null
        } else {
            "all_watered"
        }
    }

    @JavascriptInterface
    fun waterOne(plantId: Long): String = gardenOp {
        if (repository.waterPlant(assistantId, plantId, "user") != null) {
            notifyUser("给花园的花浇了水")
            null
        } else {
            "not_thirsty"
        }
    }

    @JavascriptInterface
    fun sweep(): String = gardenOp {
        if (repository.sweep(assistantId, "user")) {
            notifyUser("在花园里除了虫除了草")
            null
        } else {
            "no_pest"
        }
    }

    /** 施肥:详情卡指定盆;顶栏一键不传 id,施给长得最慢的那盆 */
    @JavascriptInterface
    fun fertilize(plantId: Long): String = gardenOp {
        val now = System.currentTimeMillis()
        val target = if (plantId > 0L) {
            plantId
        } else {
            repository.fetchPlantsWithDecay(assistantId)
                .filter { GardenEngine.stageOf(it.growth, it.bloomAt, now) in 0..4 }
                .minByOrNull { it.growth }?.id ?: return@gardenOp "not_growing"
        }
        gardenResult(repository.fertilize(assistantId, target, "user"))
    }

    /** 剪花(收成):切花进花瓶 */
    @JavascriptInterface
    fun harvest(plantId: Long): String = gardenOp { gardenResult(repository.harvest(assistantId, plantId, "user")) }

    /** 整理凋谢的花盆:多年生修剪复壮,否则归土 */
    @JavascriptInterface
    fun tidy(plantId: Long): String = gardenOp { gardenResult(repository.tidy(assistantId, plantId, "user")) }

    /** 换新种:页面选好花种后传入(不再随机) */
    @JavascriptInterface
    fun replant(plantId: Long, sp: String): String = gardenOp {
        if (repository.replant(assistantId, plantId, sp, "user")) {
            notifyUser("给一盆花换了新种,种下了「${WorldConstants.flowerName(sp)}」")
            null
        } else {
            "not_found"
        }
    }

    /** 扎一束送给 TA:ids = 花瓶里的行 id,逗号分隔(不限支数);note = 随花的花卡祝福(可空) */
    @JavascriptInterface
    fun giftToTa(ids: String, note: String?): String = gardenOp {
        val idList = ids.split(',').mapNotNull { it.trim().toLongOrNull() }
        val sent = repository.giftToTa(assistantId, idList, note)
        if (sent.isEmpty()) {
            "empty_vase"
        } else {
            val card = if (!note.isNullOrBlank()) ",还写了一张花卡" else ""
            notifyUser("把一束${repository.bouquetText(sent)}送给了$assistantName$card")
            null
        }
    }

    // ================= 宠物 =================

    /** fail=操作失败原因(no_granary/full/not_ready...),null=成功;页面据此出提示 */
    private fun petOp(action: suspend () -> String?): String = runBlocking {
        runCatching {
            val fail = action()
            buildState("pet", fail)
        }.getOrElse { err(it) }
    }

    private fun failReason(r: WorldRepository.PetOpResult): String? =
        (r as? WorldRepository.PetOpResult.Failed)?.reason

    @JavascriptInterface
    fun adopt(sp: String): String = petOp {
        val r = failReason(repository.adoptPet(assistantId, sp))
        if (r == null) notifyUser("领养了一只${WorldConstants.PET_KINDS[sp] ?: sp}")
        r
    }

    @JavascriptInterface
    fun rename(petId: Long, name: String): String = petOp {
        val r = failReason(repository.renamePet(assistantId, petId, name))
        if (r == null) notifyUser("给宠物改名叫「$name」")
        r
    }

    @JavascriptInterface
    fun feed(petId: Long): String = petOp {
        val r = failReason(repository.feedPet(assistantId, petId, "user"))
        if (r == null) notifyUser("给宠物喂了食")
        r
    }

    @JavascriptInterface
    fun play(petId: Long): String = petOp {
        val r = failReason(repository.playPet(assistantId, petId, "user"))
        if (r == null) notifyUser("陪宠物玩了一会儿")
        r
    }

    @JavascriptInterface
    fun groom(petId: Long): String = petOp {
        val r = failReason(repository.groomPet(assistantId, petId, "user"))
        if (r == null) notifyUser("给宠物梳了毛")
        r
    }

    @JavascriptInterface
    fun taCare(petId: Long): String = petOp { failReason(repository.taCare(assistantId, petId)) }

    @JavascriptInterface
    fun eggSignal(petId: Long): String = petOp {
        // 档案卡「暖一暖」按暖蛋(feed)计,与 actFeed 冷却同类
        val r = failReason(repository.bumpEggSignal(assistantId, petId, "user", WorldConstants.HATCH_ACT_FEED, WorldConstants.SIGNAL_FEED))
        if (r == null) notifyUser("给宠物蛋攒了孵化信号")
        r
    }

    @JavascriptInterface
    fun hatch(petId: Long): String = petOp {
        val r = failReason(repository.hatchEgg(assistantId, petId))
        if (r == null) notifyUser("帮宠物蛋破了壳")
        r
    }

    /** 放归自然:只接受成熟期(stage>=2)的宠物;note=纪念卡上的自定义告别语(可空) */
    @JavascriptInterface
    fun releasePet(petId: Long, note: String?): String = petOp {
        when (val r = repository.releasePet(assistantId, petId, "user", note)) {
            is WorldRepository.PetOpResult.Ok -> {
                val habitat = WorldConstants.habitatName(WorldConstants.habitatOf(r.pet.species))
                notifyUser("把「${r.pet.name}」放归到了${habitat}")
                null
            }
            is WorldRepository.PetOpResult.Failed -> r.reason
        }
    }

    // ================= 游戏室(AI 回合异步回调 + 游戏记录写进当前对话) =================

    /** 游戏页面展示名/头像:用当前助手本人(不再是模型昵称) */
    @JavascriptInterface
    fun getGameMeta(): String = runBlocking {
        runCatching {
            val avatarUrl = (avatar as? Avatar.Image)?.url?.let { resolveAvatarUrl(it) }
            val avatarText = when (val a = avatar) {
                is Avatar.Emoji -> a.content
                else -> assistantName.firstOrNull()?.toString() ?: "TA"
            }
            buildJsonObject {
                put("name", assistantName.ifBlank { "TA" })
                put("userAlias", userAlias.ifBlank { "你" })
                put("avatarText", avatarText)
                if (avatarUrl != null) put("avatarUrl", avatarUrl)
                put("sessionKey", assistantId + ":" + conversationId.orEmpty())
                if (!pendingGameKind.isNullOrBlank()) {
                    put("pendingGame", buildJsonObject {
                        put("kind", if (pendingGameKind == "monopoly") "monopoly" else "truth")
                        if (!pendingGameId.isNullOrBlank()) put("gameId", pendingGameId)
                    })
                }
            }.toString()
        }.getOrElse { err(it) }
    }

    /** 游戏界面显示的最近聊天记录(当前对话最近 30 条,含普通聊天与游戏记录) */
    @JavascriptInterface
    fun getGameHistory(): String = runBlocking {
        runCatching {
            val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() }
                ?: return@runCatching "[]"
            val conv = chatService.getConversationSnapshot(cid)
            val result = buildJsonArray {
                conv?.currentMessages.orEmpty().filter { !it.isSynthetic }.takeLast(30).forEach { m ->
                    val text = m.parts.filterIsInstance<UIMessagePart.Text>()
                        .joinToString("\n") { it.text }
                        .let { me.rerere.rikkahub.service.stripChatControlMarkers(it) }
                        .trim()
                    val hasSticker = m.parts.any { p ->
                        p is UIMessagePart.Image && (
                            (p.metadata?.get("sticker") as? JsonPrimitive)?.contentOrNull == "true" ||
                                p.url.contains("/stickers/")
                            )
                    }
                    if (text.isBlank() && !hasSticker) return@forEach
                    val isUser = when {
                        m.gameId() != null -> m.gameAuthor() == "user"
                        m.groupId() != null -> m.groupAuthor() == "user"
                        m.role == MessageRole.USER -> true
                        else -> false
                    }
                    val name = when {
                        m.gameId() != null -> m.gameAuthorName()
                        m.groupId() != null -> m.groupAuthorName()
                        isUser -> userAlias.ifBlank { "你" }
                        else -> assistantName
                    }?.takeIf { it.isNotBlank() } ?: if (isUser) userAlias.ifBlank { "你" } else assistantName
                    add(buildJsonObject {
                        put("a", if (isUser) "user" else "host")
                        put("n", name)
                        put("t", text.ifBlank { "[表情包]" })
                    })
                }
            }
            result.toString()
        }.getOrElse { "[]" }
    }

    /**
     * 开始/继续一局游戏:Kotlin 侧建立 active 会话(游戏记录带新 game_id 续写进当前对话),
     * 并把「你正在游戏中」状态备注写进上下文。返回 {ok, gameId, kind, resume}。
     */
    @JavascriptInterface
    fun gameBegin(kind: String, gameId: String, resume: Boolean): String = runBlocking {
        runCatching {
            val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() }
                ?: error("NO_CONVERSATION")
            val k = gameRepository.normalizeKind(kind)
            val state = gameRepository.load(cid.toString())
            val resumeFrom = if (resume) {
                state.session?.takeIf { it.active } ?: state.archived.lastOrNull()
            } else null
            val session = gameRepository.startSession(
                conversationId = cid.toString(),
                assistantId = assistantId,
                kind = k,
                gameId = gameId.takeIf { it.isNotBlank() } ?: gameRepository.newGameId(),
                resumeFrom = resumeFrom,
            )
            // 开局备注进入串行落库队列(排在后续 gameLog 之前),不阻塞 JS 桥
            val cidForNote = cid
            gameOps.trySend { chatService.recordGameStarted(cidForNote, session, resume = resume) }
            buildJsonObject {
                put("ok", true)
                put("gameId", session.gameId)
                put("kind", session.kind)
                put("resume", resume)
            }.toString()
        }.getOrElse { err(it) }
    }

    /** 当前对话最近的消息/游戏记录(让 TA 结合上下文继续玩) */
    private suspend fun buildGameRecentContext(): String? {
        val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() } ?: return null
        return runCatching {
            val conv = chatService.getConversationSnapshot(cid) ?: return null
            conv.currentMessages.filter { !it.isSynthetic }.takeLast(12).mapNotNull { m ->
                val text = m.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }
                    .trim()
                if (text.isBlank()) null else {
                    val who = when {
                        m.groupId() != null -> m.groupAuthorName()
                            ?: if (m.role == MessageRole.USER) userAlias.ifBlank { "你" } else assistantName
                        m.gameId() != null -> m.gameAuthorName()
                            ?: if (m.role == MessageRole.USER) userAlias.ifBlank { "你" } else assistantName
                        m.role == MessageRole.USER -> userAlias.ifBlank { "你" }
                        else -> assistantName
                    }
                    "[$who] ${text.take(200)}"
                }
            }.joinToString("\n").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * 游戏里的 AI 回合(出题/点评/大富翁决策)。异步执行,结果通过
     * window.__gameReply(reqId, {ok:true,text:"..."} | {ok:false,error:"..."}) 回来。
     */
    @JavascriptInterface
    fun gameAsk(reqId: String, scene: String, context: String) {
        val cleanReqId = reqId.take(64)
        gameScope.launch {
            val resultJson = runCatching {
                val text = modelConsult.gameGenerate(
                    assistantId = assistantId,
                    scene = scene.take(40),
                    context = context.take(6000),
                    recentContext = buildGameRecentContext(),
                )
                buildJsonObject {
                    put("ok", true)
                    put("text", text)
                }.toString()
            }.getOrElse {
                buildJsonObject {
                    put("ok", false)
                    put("error", it.message ?: "error")
                }.toString()
            }
            val js = "window.__gameReply && window.__gameReply(" +
                JsonInstant.encodeToString(cleanReqId) + ", " +
                JsonInstant.encodeToString(resultJson) + ");"
            evalJs?.invoke(js)
        }
    }

    /** 游戏事件写进当前对话(带 game_room/game_id 元数据,ChatList 折叠成游戏记录卡) */
    @JavascriptInterface
    fun gameLog(gameId: String, gameKind: String, event: String, author: String, text: String, round: Int) {
        val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() } ?: return
        val gid = gameId.take(64)
        if (gid.isBlank() || text.isBlank()) return
        // 只入队不等待:聊天框事件不能被落库/生成任务卡住;单消费协程保证事件按顺序写进对话
        val gk = gameKind.take(20)
        val ev = event.take(20)
        val au = author.take(10)
        gameOps.trySend {
            chatService.appendGameMessage(
                conversationId = cid,
                gameId = gid,
                gameKind = gk,
                event = ev,
                author = au,
                text = text,
                round = round,
            )
        }
    }

    /** 结束一局游戏(给最后一条游戏记录打 game_end 标记) */
    @JavascriptInterface
    fun gameEnd(gameId: String, gameKind: String) {
        val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() } ?: return
        val gid = gameId.take(64)
        if (gid.isBlank()) return
        gameOps.trySend { chatService.endGameRoom(cid, gid) }
    }

    /**
     * 离开世界页时兜底结束该对话仍 active 的游戏会话。
     * 游戏内回大厅会调 gameEnd，但系统返回/手势返回直接回聊天时没有触发点，
     * 残留的 active 会话会让助手之后每轮都收到「游戏室中」状态提示。
     */
    fun endActiveGame() {
        val cid = conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() } ?: return
        val session = gameRepository.activeSession(cid.toString()) ?: return
        val gid = session.gameId
        gameOps.trySend { chatService.endGameRoom(cid, gid) }
    }

    // ================= 封面壁纸/花线持久化 =================

    /** 各页通用:取当前壁纸/花线选择(壁纸取色兜底是全页拍板口径) */
    @JavascriptInterface
    fun getWall(): String = runBlocking {
        runCatching {
            val st = repository.getState(assistantId)
            JsonInstant.encodeToString(
                CoverState(
                    wallKey = st?.wallKey.orEmpty(),
                    decoKey = st?.decoKey.orEmpty(),
                    name = assistantName,
                    avatarChar = assistantName.firstOrNull()?.toString() ?: "TA",
                )
            )
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun saveWall(wallKey: String, decoKey: String): String = runBlocking {
        runCatching {
            repository.saveWall(assistantId, wallKey.takeIf { it.isNotEmpty() }, decoKey.takeIf { it.isNotEmpty() })
            buildState("cover")
        }.getOrElse { err(it) }
    }

    /** 花园难度切换(standard/casual),返回最新花园状态 */
    @JavascriptInterface
    fun setGardenDifficulty(difficulty: String): String = runBlocking {
        runCatching {
            repository.setGardenDifficulty(assistantId, difficulty)
            buildState("garden")
        }.getOrElse { err(it) }
    }

    // ================= 音乐(复用一起听的网易云接口) =================

    /** 最近一次搜索结果:点播时按 id 找回歌曲 */
    private var lastSearch: List<NeteaseClient.Song> = emptyList()

    private fun musicStateJson(): MusicPageState {
        val st = music.state.value
        return MusicPageState(
            phase = st.phase.name,
            name = st.song?.name.orEmpty(),
            artist = st.song?.artist.orEmpty(),
            position = st.positionMs,
            duration = st.durationMs,
            songs = lastSearch.map {
                PageSong(id = it.id, name = it.name, artist = it.artist, duration = it.durationMs, fee = it.fee)
            },
        )
    }

    @JavascriptInterface
    fun musicSearch(keyword: String): String = runBlocking {
        runCatching {
            if (keyword.isBlank()) error("EMPTY_KEYWORD")
            val songs = music.search(keyword.trim(), 20)
            lastSearch = songs
            JsonInstant.encodeToString(musicStateJson())
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun musicPlay(id: Long): String = runBlocking {
        runCatching {
            val song = lastSearch.firstOrNull { it.id == id } ?: error("SONG_NOT_FOUND")
            music.playSong(song).getOrThrow()
            JsonInstant.encodeToString(musicStateJson())
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun musicToggle(): String = runBlocking {
        runCatching {
            music.togglePlayAwait()
            JsonInstant.encodeToString(musicStateJson())
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun musicNext(): String = runBlocking {
        runCatching {
            music.nextAwait()
            JsonInstant.encodeToString(musicStateJson())
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun musicPrev(): String = runBlocking {
        runCatching {
            music.prevAwait()
            JsonInstant.encodeToString(musicStateJson())
        }.getOrElse { err(it) }
    }

    @JavascriptInterface
    fun musicState(): String = runBlocking {
        runCatching { JsonInstant.encodeToString(musicStateJson()) }.getOrElse { err(it) }
    }
}
