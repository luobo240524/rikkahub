package me.rerere.rikkahub.data.world

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import me.rerere.rikkahub.data.db.entity.GardenLogEntity
import me.rerere.rikkahub.data.db.entity.isDue
import me.rerere.rikkahub.data.db.entity.WorldLightEntity
import me.rerere.rikkahub.data.db.entity.WorldFlowerEntity
import me.rerere.rikkahub.data.db.entity.WorldLetterEntity
import me.rerere.rikkahub.data.db.entity.WorldPetEntity
import me.rerere.rikkahub.data.db.entity.WorldPetEventEntity
import me.rerere.rikkahub.data.db.entity.WorldPlantEntity
import me.rerere.rikkahub.data.db.entity.WorldThoughtEntity

/**
 * 「你的世界」页面数据映射:DB 实体 → WebView 页面 JS 期望的形状。
 * 字段名与预览页定稿(thoughts-v3/lights-v1/garden-v2/pet-v4)的 JS 常量一致,页面渲染零改动。
 * 时间戳口径(七问拍板):今天/昨天/M月D日 HH:mm。
 */

// 心情 key → 泡泡底色(前五项取自定稿 demo,后六项同族粉彩由 AI 定,可调)
val MOOD_COLORS = mapOf(
    "happy" to "#FFE9C7",
    "miss" to "#E3E9FB",
    "calm" to "#E3F2E7",
    "sad" to "#DFE8F5",
    "expect" to "#FDE9E4",
    "shy" to "#FAE1EC",
    "aggrieved" to "#E2EAF6",
    "lazy" to "#F3ECDD",
    "content" to "#E7F0E2",
    "excited" to "#FFF2D9",
    "emo" to "#E6E3F2",
)

@Serializable
data class PageThought(
    val id: Long,
    val mood: String,
    val e: String,
    val c: String,
    val text: String,
    val time: String,
    val author: String,
    val who: String = "", // 落款:助手名 / 用户昵称(未设置退「我」)
)

@Serializable
data class PageLight(
    val id: Long,
    val who: String,
    val me: Boolean,
    val text: String,
    val time: String,
)

@Serializable
data class PageLog(val a: String, val t: String, val time: String)

@Serializable
data class PagePlant(
    val id: Long,
    val pot: Int,
    val sp: String?,
    val stage: Int, // -1 空盆 / 0~5 六段(种子→盛放) / 6 凋谢
    val name: String, // 花名
    val meaning: String, // 花语(花下那行小字)
    val en: String, // 英文名(详情卡副标题)
    val perennial: Boolean, // 多年生:剪花/修剪后还会再开
    val thirsty: Boolean,
    val bug: Boolean,
    val weed: Boolean,
    val moisture: Int, // 剩余水分 0~100
    val tier: Int, // 品质星 1~3
    val progress: Int, // 当前段内进度 0~100
    val harvestable: Boolean, // 盛放中,可以剪
    val bloomLeftMs: Long, // 盛放还剩多久可剪;非盛放 0
    val planted: String,
    val days: Int,
    val waters: Int,
    val last: String,
    val cycle: Int, // 第几茬(0 起)
    val regrowable: Boolean, // 调谢后还能修剪复壮(多年生且还有茬数)
)

@Serializable
data class PagePet(
    val id: Long,
    val sp: String,
    val name: String,
    val gender: String,
    val months: Int,
    val joined: String,
    val days: Int,
    val mood: String,
    val hungry: Boolean,
    val playCool: Boolean,
    val hatch: Int,
    val hatchNeed: Int, // 满格信号值(页面按 /10 显示 10.0)
    val hatchReady: Boolean, // 满格且跨本地自然日,可破壳(跨天前前端不许演破壳)
    val eggCool: List<String>, // 蛋冷却中的动作 key:feed/care/ta
    val careCooldowns: Map<String, Long> = emptyMap(), // 成体对方动作冷却截止时间:feed/play/groom
    val taCooldownUntil: Long? = null,
    val rare: Boolean,
    val growthTotal: Int = 0, // 有效成长(照顾累计+陪伴天数);蛋=0
    val stageName: String = "", // 阶段名(幼年期/成长期/成熟期/完全体...)
    val stage: Int = -1, // 阶段序号(0=幼年期;蛋=-1),页面按阶段缩放精灵
    val album: List<PageLog> = emptyList(), // 进阶纪念册(由 stage_up 事件派生,不新建表)
    val origin: String? = null, // 破壳由来(关系信号孵化)
    val nextGrowth: Int? = null, // 下一阶段成长门槛(进度条用;顶期 null)
    val nextDays: Int? = null, // 下一阶段天数门槛
    val logs: List<PageLog>,
)

@Serializable
data class CoverState(
    val wallKey: String,
    val decoKey: String,
    val name: String,
    val avatarChar: String,
    val avatarEmoji: String? = null, // 助手 emoji 头像(封面圆窗复用)
    val avatarUrl: String? = null, // 助手图片头像(http/https 可直接加载;content:// 由页面兜底为字)
)

@Serializable
data class HomeState(val lights: Int, val mailbox: Int, val letters: Int = 0, val name: String)

@Serializable
data class ThoughtsState(val thoughts: List<PageThought>)

@Serializable
data class DrawnState(val drawn: PageThought?)

@Serializable
data class LightsState(val lit: List<PageLight>, val dim: List<PageLight>, val name: String, val userAlias: String = "")

@Serializable
data class PageLetter(
    val id: Long,
    val author: String,
    val who: String,
    val text: String,
    val createdAt: Long,
    val scheduledAt: Long?,
    val due: Boolean,
    val openedAt: Long?,
)

@Serializable
data class PostOfficeState(val letters: List<PageLetter>, val name: String, val userAlias: String = "")

/** 写信页未寄出草稿(每助手一份;页面崩了/杀进程后回来能接着写) */
@Serializable
data class LetterDraft(val text: String = "", val scheduledAt: Long = 0L)

@Serializable
/** 留灯页:灯(TA 留的还亮着)+ 信件计数;碎碎念走首页独立卡,不在此页 */
data class EnvelopeState(val lights: Int, val letters: Int, val pendingLetters: Int)

@Serializable
data class PageFlower(val id: Long, val sp: String, val tier: Int, val who: String, val me: Boolean, val time: String)

/** TA 最近送的一束(同一次送出的几支共用 giftedAt);note=随花的花卡祝福 */
@Serializable
data class PageBouquet(val time: String, val items: List<PageFlower>, val note: String? = null)

/** 押花册的一行:每种花采过几支、最高几星、首采日期(没采过 count=0) */
@Serializable
data class PageAlbum(val sp: String, val count: Int, val best: Int, val first: String)

/** 送花贺卡册的一束:同一次送出的几支共用时间戳;fromTa=TA送给你,否则=你送给TA;note=随花的花卡祝福 */
@Serializable
data class PageGiftRecord(val items: List<PageFlower>, val note: String? = null, val time: String, val fromTa: Boolean)

@Serializable
data class GardenState(
    val plants: List<PagePlant>,
    val logs: List<PageLog>,
    val compost: Int = 0, // 堆肥袋数
    val difficulty: String = "standard", // 花园难度 standard/casual
    val vase: List<PageFlower> = emptyList(), // 花瓶里还没送出的
    val taBouquet: PageBouquet? = null, // TA 最近送的一束(收起态也常驻展示)
    val album: List<PageAlbum> = emptyList(),
    val gifts: List<PageGiftRecord> = emptyList(), // 送花贺卡册:双方送出的花按束分组,新的在前
    val fail: String? = null, // 刚才动作的失败原因(not_found/cooldown/no_compost/not_blooming...);成功 null
    val name: String = "",
    val userAlias: String = "",
)

@Serializable
data class PetState(
    val pets: List<PagePet>,
    val pantry: Int,
    val full: Boolean,
    val fail: String? = null,
    val name: String = "",
    val userAlias: String = "",
    val released: List<PageReleasedPet> = emptyList(),
)

// ---------- 「我的世界」音乐(复用一起听网易云接口) ----------

@Serializable
data class PageSong(
    val id: Long,
    val name: String,
    val artist: String,
    val duration: Long, // ms
    val fee: Int, // 0 免费 1 VIP 4 购买专辑 8 低音免费
)

@Serializable
data class MusicPageState(
    val phase: String = "", // Idle/Loading/Playing/Paused/Error
    val name: String = "", // 当前歌名
    val artist: String = "",
    val position: Long = 0,
    val duration: Long = 0,
    val songs: List<PageSong> = emptyList(), // 最近一次搜索结果
)

private val ZONE: ZoneId = ZoneId.systemDefault()

/** 七问口径:今天 HH:mm / 昨天 HH:mm / M月d日 HH:mm */
fun worldTime(epoch: Long): String {
    val ldt = LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZONE)
    val today = LocalDateTime.now(ZONE).toLocalDate()
    val date = ldt.toLocalDate()
    val hm = DateTimeFormatter.ofPattern("HH:mm").format(ldt)
    return when (date) {
        today -> "今天 $hm"
        today.minusDays(1) -> "昨天 $hm"
        else -> DateTimeFormatter.ofPattern("M月d日 HH:mm").format(ldt)
    }
}

/** M月d日( joining/播种日期用) */
fun worldDate(epoch: Long): String =
    DateTimeFormatter.ofPattern("M月d日").format(LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZONE))

fun toPageThought(entity: WorldThoughtEntity, assistantName: String, userAlias: String = ""): PageThought {
    val mood = WorldConstants.MOODS[entity.mood] ?: (entity.mood to "🍃")
    return PageThought(
        id = entity.id,
        mood = mood.first,
        e = mood.second,
        c = MOOD_COLORS[entity.mood] ?: "#E3F2E7",
        text = entity.content,
        time = worldTime(entity.createdAt),
        author = entity.author,
        // 落款复用留灯/信件的署名口径:用户用昵称(未设置退「我」),TA 用助手名
        who = if (entity.author == "user") userAlias.ifBlank { "我" } else assistantName,
    )
}

fun toPageLights(entities: List<WorldLightEntity>, assistantName: String, userAlias: String = ""): LightsState {
    val lit = entities.filter { it.outAt == null }
        .sortedByDescending { it.litAt }
        .map { toPageLight(it, assistantName, userAlias) }
    val dim = entities.filter { it.outAt != null }
        .sortedByDescending { it.outAt ?: it.litAt }
        .map { toPageLight(it, assistantName, userAlias) }
    return LightsState(lit = lit, dim = dim, name = assistantName, userAlias = userAlias)
}

private fun toPageLight(entity: WorldLightEntity, assistantName: String, userAlias: String) = PageLight(
    id = entity.id,
    // 用户署名复用昵称(未设置退「我」,不用代词口径);TA 侧用助手名
    who = if (entity.author == "user") userAlias.ifBlank { "我" } else assistantName,
    me = entity.author == "user",
    text = entity.content,
    time = worldTime(entity.litAt),
)

fun toPageLetter(entity: WorldLetterEntity, assistantName: String, userAlias: String = "", now: Long = System.currentTimeMillis()): PageLetter =
    PageLetter(
        id = entity.id,
        author = entity.author,
        who = if (entity.author == "user") userAlias.ifBlank { "我" } else assistantName,
        text = entity.content,
        createdAt = entity.createdAt,
        scheduledAt = entity.scheduledAt,
        due = isDue(entity.scheduledAt, now),
        openedAt = entity.openedAt,
    )

/** 4 盆:缺槽补空盆(stage=-1);stage/品质星/剩余可剪时间都按 now 派生 */
fun toPagePlants(entities: List<WorldPlantEntity>, now: Long = System.currentTimeMillis()): List<PagePlant> {
    val bySlot = entities.associateBy { it.slot }
    return (0..3).map { slot ->
        val p = bySlot[slot]
        if (p == null) {
            PagePlant(
                id = 0, pot = slot, sp = null, stage = -1, name = "空盆", meaning = "", en = "", perennial = false,
                thirsty = false, bug = false, weed = false, moisture = 0, tier = 0, progress = 0, harvestable = false,
                bloomLeftMs = 0, planted = "—", days = 0, waters = 0, last = "—", cycle = 0, regrowable = false,
            )
        } else {
            val spec = WorldConstants.FLOWERS[p.species]
            val stage = GardenEngine.stageOf(p.growth, p.bloomAt, now)
            PagePlant(
                id = p.id,
                pot = slot,
                sp = p.species,
                stage = stage,
                name = spec?.name ?: p.species,
                meaning = spec?.meaning.orEmpty(),
                en = spec?.en.orEmpty(),
                perennial = spec?.perennial == true,
                thirsty = p.thirst > WorldConstants.THIRSTY_THRESHOLD,
                bug = p.hasPest,
                weed = p.hasWeed,
                moisture = (WorldConstants.THIRST_MAX - p.thirst).coerceIn(0, WorldConstants.THIRST_MAX),
                tier = GardenEngine.tierOf(p.quality),
                progress = GardenEngine.stageProgress(p.growth),
                harvestable = stage == 5,
                bloomLeftMs = if (stage == 5) GardenEngine.bloomLeftMs(p.bloomAt, now) else 0L,
                planted = worldDate(p.plantedAt),
                days = ((now - p.plantedAt) / 86_400_000L).toInt().coerceAtLeast(0),
                waters = p.waters,
                last = if (p.lastCareAt > 0) worldTime(p.lastCareAt) else "—",
                cycle = p.cycle,
                regrowable = stage == GardenEngine.STAGE_WILTED && GardenEngine.canRegrow(p.species, p.cycle),
            )
        }
    }
}

private fun toPageFlower(f: WorldFlowerEntity, assistantName: String, userAlias: String): PageFlower = PageFlower(
    id = f.id,
    sp = f.species,
    tier = f.tier,
    // 用户署名复用昵称(未设置退「我」);TA 侧用助手名
    who = if (f.actor == "user") userAlias.ifBlank { "我" } else assistantName,
    me = f.actor == "user",
    time = worldTime(f.createdAt),
)

/**
 * 剪下的花流水 → (花瓶里还没送出的, TA 最近送的一束, 押花册)。
 * 押花册 8 种花都出一行(没采过 count=0),页面好显示「还没采过」。
 */
fun toGardenExtras(
    flowers: List<WorldFlowerEntity>,
    assistantName: String,
    userAlias: String,
): Triple<List<PageFlower>, PageBouquet?, List<PageAlbum>> {
    val vase = flowers.filter { it.giftedTo == null }.map { toPageFlower(it, assistantName, userAlias) }
    val fromTa = flowers.filter { it.giftedTo == "user" }
    val bouquet = fromTa.maxOfOrNull { it.giftedAt ?: 0L }?.let { at ->
        val items = fromTa.filter { it.giftedAt == at }
        PageBouquet(
            time = worldTime(at),
            items = items.map { toPageFlower(it, assistantName, userAlias) },
            note = items.firstNotNullOfOrNull { it.giftNote?.takeIf { s -> s.isNotBlank() } },
        )
    }
    val album = WorldConstants.FLOWERS.keys.map { sp ->
        val mine = flowers.filter { it.species == sp }
        PageAlbum(
            sp = sp,
            count = mine.size,
            best = mine.maxOfOrNull { it.tier } ?: 0,
            first = mine.minOfOrNull { it.createdAt }?.let { worldDate(it) }.orEmpty(),
        )
    }
    return Triple(vase, bouquet, album)
}

/**
 * 送花贺卡册:送出去的花(giftedTo 非空)按束分组——同一束共用 gifted_at,gift_note 随束。
 * fromTa=TA 送给你(gifted_to='user'),否则=你送给 TA(gifted_to='assistant');新的在前。
 */
fun toGiftRecords(
    flowers: List<WorldFlowerEntity>,
    assistantName: String,
    userAlias: String,
): List<PageGiftRecord> =
    flowers.asSequence()
        .filter { it.giftedTo != null }
        .groupBy { it.giftedTo.orEmpty() to (it.giftedAt ?: it.createdAt) }
        .entries
        .sortedByDescending { it.key.second }
        .map { (key, bunch) ->
            PageGiftRecord(
                items = bunch.map { toPageFlower(it, assistantName, userAlias) },
                note = bunch.firstNotNullOfOrNull { it.giftNote?.takeIf { s -> s.isNotBlank() } },
                time = worldTime(key.second),
                fromTa = key.first == "user",
            )
        }
        .toList()

/** 花园动作 → 页面日记署名:你 / TA / 花园(开花、凋谢这类不是谁做的) */
fun toPageLogs(list: List<GardenLogEntity>): List<PageLog> = list.map {
    PageLog(
        a = when (it.actor) {
            "user" -> "you"
            "assistant" -> "ta"
            else -> "garden"
        },
        t = it.detail,
        time = worldTime(it.createdAt),
    )
}

/** 破壳前置:满信号 + 至少跨一个本地自然日(领养当天算第1天,隔天才能孵) */
fun eggCrossedDays(startAt: Long, now: Long): Boolean {
    val zone = ZoneId.systemDefault()
    val d0 = LocalDateTime.ofInstant(Instant.ofEpochMilli(startAt), zone).toLocalDate()
    val d1 = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone).toLocalDate()
    return ChronoUnit.DAYS.between(d0, d1) >= WorldConstants.CROSS_DAYS - 1L
}

/** 从同一只宠物最近事件里取仍在冷却的动作 key(展示用;真值判定在 WorldRepository)。 */
private fun eggCoolingKeys(events: List<WorldPetEventEntity>, petId: Long, now: Long): List<String> {
    val scoped = events.filter { it.petId == petId }
    val rules = listOf(
        WorldConstants.HATCH_ACT_FEED to WorldConstants.COOLDOWN_FEED_MS,
        WorldConstants.HATCH_ACT_CARE to WorldConstants.COOLDOWN_CARE_MS,
        WorldConstants.HATCH_ACT_TA to WorldConstants.COOLDOWN_TA_MS,
    )
    return rules.filter { (action, ms) ->
        scoped.firstOrNull { it.action == action }?.let { now - it.createdAt < ms } == true
    }.map { (action, _) -> when (action) {
        WorldConstants.HATCH_ACT_FEED -> "feed"
        WorldConstants.HATCH_ACT_CARE -> "care"
        else -> "ta"
    } }
}

private fun latestCareEvent(
    events: List<WorldPetEventEntity>,
    petId: Long,
    actor: String,
    action: String? = null,
): WorldPetEventEntity? = events
    .asSequence()
    .filter { it.petId == petId && it.actor == actor && (action == null || it.action == action) }
    .maxByOrNull { it.createdAt }

private fun careCooldowns(events: List<WorldPetEventEntity>, petId: Long, now: Long): Map<String, Long> =
    listOf("feed", "play", "groom").mapNotNull { action ->
        latestCareEvent(events, petId, "user", action)
            ?.let { (it.createdAt + WorldConstants.COOLDOWN_CARE_MS).takeIf { until -> until > now } }
            ?.let { action to it }
    }.toMap()

private fun taCooldownUntil(events: List<WorldPetEventEntity>, petId: Long, now: Long): Long? =
    latestCareEvent(events, petId, "assistant")?.let { event ->
        (event.createdAt + WorldConstants.COOLDOWN_TA_MS).takeIf { it > now }
    }

/** 下一阶段门槛(成长/天数):进入档 stage+1 所需;顶期返回 null */
fun petNextStage(stage: Int): Pair<Int, Int>? {
    val thresholds = WorldConstants.PET_STAGE_THRESHOLDS
    val days = WorldConstants.PET_STAGE_DAYS
    return when {
        stage < thresholds.size ->
            thresholds[stage] to days[stage]
        else -> {
            val k = stage - thresholds.size + 1
            (thresholds.last() + k * WorldConstants.PET_STAGE_STEP_GROWTH) to
                (days.last() + k * WorldConstants.PET_STAGE_STEP_DAYS)
        }
    }
}

fun toPagePet(pet: WorldPetEntity, events: List<WorldPetEventEntity>, now: Long): PagePet {
    val isEgg = pet.species == "egg"
    val ageBase = pet.bornAt ?: pet.createdAt
    val hungry = !isEgg && now - pet.lastFedAt > WorldConstants.HUNGRY_AFTER_HOURS * 3600_000L
    val need = if (pet.isGolden) WorldConstants.HATCH_NEED_RARE else WorldConstants.HATCH_NEED
    val full = pet.hatchSignals >= need
    val days = WorldConstants.petDays(pet.bornAt, pet.createdAt, now)
    val eff = WorldConstants.petEffGrowth(pet.growth, pet.bornAt, pet.createdAt, now)
    val stageIdx = if (isEgg) 0 else WorldConstants.petStageOf(eff, days).coerceAtLeast(pet.stage)
    val next = if (isEgg) null else petNextStage(stageIdx)
    return PagePet(
        id = pet.id,
        sp = pet.species,
        name = pet.name,
        gender = if (isEgg) "?" else if (pet.gender == "boy") "弟弟" else "妹妹",
        months = ((now - ageBase) / (30L * 86_400_000L)).toInt().coerceAtLeast(0),
        joined = worldDate(pet.createdAt),
        days = ((now - pet.createdAt) / 86_400_000L).toInt().coerceAtLeast(0),
        mood = when {
            isEgg -> when {
                !full -> "熟睡"
                eggCrossedDays(pet.createdAt, now) -> "可以孵啦"
                else -> "快醒啦"
            }
            hungry -> "饿饿"
            now - pet.lastPlayAt < 2 * 3600_000L -> "开心"
            now - pet.lastFedAt < 4 * 3600_000L -> "满足"
            else -> "慵懒"
        },
        hungry = hungry,
        playCool = false,
        hatch = pet.hatchSignals,
        hatchNeed = need,
        hatchReady = isEgg && full && eggCrossedDays(pet.createdAt, now),
        eggCool = if (isEgg) eggCoolingKeys(events, pet.id, now) else emptyList(),
        careCooldowns = if (isEgg) emptyMap() else careCooldowns(events, pet.id, now),
        taCooldownUntil = if (isEgg) null else taCooldownUntil(events, pet.id, now),
        rare = pet.isGolden,
        growthTotal = eff,
        stageName = if (isEgg) "" else WorldConstants.petStageName(stageIdx),
        stage = if (isEgg) -1 else stageIdx,
        album = if (isEgg) emptyList() else events
            .filter { it.petId == pet.id && it.action == WorldConstants.PET_ACTION_STAGE_UP }
            .sortedByDescending { it.createdAt }
            .map { PageLog(a = "ta", t = it.detail, time = worldTime(it.createdAt)) },
        origin = pet.origin?.takeIf { !isEgg },
        nextGrowth = next?.first,
        nextDays = next?.second,
        logs = events.filter { it.petId == pet.id }.map {
            PageLog(a = if (it.actor == "user") "you" else "ta", t = it.detail, time = worldTime(it.createdAt))
        },
    )
}

fun toPagePets(pets: List<WorldPetEntity>, events: List<WorldPetEventEntity>, now: Long): List<PagePet> =
    pets.map { toPagePet(it, events, now) }
