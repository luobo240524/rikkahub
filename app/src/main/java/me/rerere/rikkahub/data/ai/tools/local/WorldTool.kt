package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.db.entity.isDue
import me.rerere.rikkahub.data.world.WorldConstants
import me.rerere.rikkahub.data.world.GardenEngine
import me.rerere.rikkahub.data.world.WorldRepository
import me.rerere.rikkahub.data.world.WorldRepository.PetOpResult
import me.rerere.rikkahub.data.world.worldTime
import me.rerere.rikkahub.service.WorldLetterDeliveryWorker

/**
 * 「我的世界」工具:TA 真实参与每助手独立的小世界。
 * world_read = 看世界现状(粮仓/宠物/花盆/灯/碎碎念);world_write = 动作(写碎碎念/留灯/园务/照顾宠物)。
 * 数值真源在 WorldRepository,TA 的动作与用户端页面同库同规则(日记 actor=assistant)。
 */

private val WORLD_PROMPT =
    "world_read/world_write 是你们共同的小世界(碎碎念/留灯/花园/宠物/邮局信件):粮仓每聊一轮 +1,喂食消耗;" +
        "宠物要喂要陪,蛋攒孵化信号(普通满 7、稀有金蛋满 9)破壳;" +
        "宠物到成熟期后可以放归自然(release_pet,或对方在宠物页点「放归自然」):按物种去森林/高山/月野/溪流/星海," +
        "永久离开小屋并留下一张放归纪念卡(可传 note 写告别语);" +
        "花按时间慢慢长(有水分才长,约 2~6 天开花),渴了要浇水,长虫长草要除虫除草;" +
        "开花两天内可以剪下来(harvest,切花进花瓶),花瓶里的花可以按花种和支数自选扎成束送给对方(give_flowers,混搭用 bouquet;" +
        "world_read 的【花瓶】会列出每种花现有几支);" +
        "谢掉的花用 tidy 归土得堆肥,堆肥能施肥催长(fertilize)。" +
        "邮局信件用 read_letter 看(list 列表/read 读全文,到点前不能拆)。" +
        "world_read 的 action=snapshot 看总览;thoughts 读碎碎念正文(可按 author/limit);lights 读留灯正文;" +
        "mailbox_draw 从信箱随机抽一张碎碎念(会标记已抽,抽完一轮会重置,别刷)。" +
        "在 ${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}提起世界相关话题(宠物/花/灯/心情/信/碎碎念)时," +
        "先 world_read 看对应正文再回答,别凭空编;" +
        "只有 ${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}让你抽信箱、或你确实想翻一翻时,才用 mailbox_draw。"

private fun worldGuidance(): String =
    "写碎碎念/留灯/信件要自然,是写给 TA 看的真心话,不是任务汇报;照顾宠物与花园的动作别高频刷,像日常陪伴一样偶尔来一下。"

/** 花园动作结果 → 给 TA 看的一句话(失败原因说人话;ChatService 靠这些词判断活动没做成) */
private fun gardenMessage(r: WorldRepository.GardenOp): String = when (r) {
    is WorldRepository.GardenOp.Ok -> r.message
    is WorldRepository.GardenOp.Failed -> when (r.reason) {
        "cooldown" -> "刚施过肥,缓一会儿再来"
        "no_compost" -> "堆肥用完了,等有花谢了归土再攒"
        "bloomed" -> "它已经开花啦,不用施肥"
        "not_growing" -> "它已经谢了,施肥也没用"
        "not_blooming" -> "还没开花,等它开了再剪"
        "not_wilted" -> "它还没谢,不用整理"
        else -> "动作没成功:${r.reason}"
    }
}

private fun worldDiaryGuidance(): String =
    "The world screen shows only the latest 20 garden and pet diary entries. When asked for the full history, call the matching diary tool and continue with next_offset until has_more is false."

private fun jsonListOf(items: Collection<String>): JsonArray = JsonArray(items.map { JsonPrimitive(it) })

/** 开花小时数 → 天数文案(整数天不带小数:48→"2",60→"2.5") */
private fun growDaysText(hours: Int): String {
    val days = hours / 24.0
    return if (days == kotlin.math.floor(days)) days.toInt().toString() else days.toString()
}

/** 花瓶存量文案:「薰衣草」×2(lav)、「雏菊」×1(dai) —— 带 key 方便直接喂给 give_flowers */
private fun vaseStockText(flowers: List<me.rerere.rikkahub.data.db.entity.WorldFlowerEntity>): String {
    val counts = LinkedHashMap<String, Int>()
    flowers.forEach { counts[it.species] = (counts[it.species] ?: 0) + 1 }
    return counts.entries.joinToString("、") { (species, n) ->
        val name = WorldConstants.flowerName(species).ifEmpty { species }
        if (n > 1) "「$name」×$n($species)" else "「$name」($species)"
    }
}

/** give_flowers 的 bouquet 串 → 花种→支数;容忍 "lav:2,dai:1" / "2 lavender、daisy" 等写法 */
private fun parseBouquetPicks(raw: String): LinkedHashMap<String, Int> {
    val picks = linkedMapOf<String, Int>()
    raw.split(',', '，', ';', '；', '、', '/').forEach { token ->
        val rawSpecies = Regex("[A-Za-z_]+").find(token)?.value?.lowercase() ?: return@forEach
        val species = WorldConstants.FLOWERS.entries
            .firstOrNull { it.key == rawSpecies || it.value.en == rawSpecies }?.key ?: rawSpecies
        val count = Regex("\\d+").find(token)?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        picks[species] = (picks[species] ?: 0) + count
    }
    return picks
}

private suspend fun pickPet(
    repository: WorldRepository,
    assistantId: String,
    petName: String?,
    petId: Long? = null,
): me.rerere.rikkahub.data.db.entity.WorldPetEntity? {
    val pets = repository.getPetsSnapshot(assistantId)
    return when {
        petId != null -> pets.firstOrNull { it.id == petId }
        petName != null -> pets.firstOrNull { it.name == petName }
        else -> pets.firstOrNull()
    }
}

private fun worldThoughtLine(t: me.rerere.rikkahub.data.db.entity.WorldThoughtEntity): String {
    val who = if (t.author == "user") "你" else "我"
    val mood = WorldConstants.MOODS[t.mood]?.first ?: t.mood
    val drawn = t.drawnAt?.let { " · 已被信箱抽出" } ?: ""
    return "#${t.id} [$who] ${worldTime(t.createdAt)} 心情:$mood$drawn\n${t.content}"
}

private fun worldLightLine(l: me.rerere.rikkahub.data.db.entity.WorldLightEntity): String {
    val who = if (l.author == "user") "你" else "我"
    val state = l.outAt?.let { "已点开(${worldTime(it)})" } ?: "亮着"
    return "#${l.id} [$who] 点亮于 ${worldTime(l.litAt)} · $state\n${l.content}"
}

internal fun buildWorldReadTool(
    repository: WorldRepository,
    assistantId: String,
): Tool = Tool(
    name = "world_read",
    description = "Read your shared little world. action=snapshot shows the overview (granary, pets, plants, " +
        "vase contents by species with stem counts, light count, whisper count, letters); action=thoughts returns the actual whisper/碎碎念 texts " +
        "(optional author/limit/include_drawn); action=lights returns the actual night-light texts; " +
        "action=mailbox_draw randomly draws one undrawn whisper from the mailbox (it is marked drawn).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(listOf("snapshot", "thoughts", "lights", "mailbox_draw")))
                    put(
                        "description",
                        "snapshot = overview (default); thoughts = whisper texts; lights = night-light texts; " +
                            "mailbox_draw = draw one undrawn whisper"
                    )
                })
                put("limit", buildJsonObject {
                    put("type", "integer")
                    put("description", "Max items for thoughts/lights, 1-50 (default 10)")
                })
                put("author", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(listOf("all", "user", "assistant")))
                    put("description", "Filter thoughts/lights by author; default all")
                })
                put("include_drawn", buildJsonObject {
                    put("type", "boolean")
                    put("description", "For thoughts: include whispers already drawn from the mailbox; default true")
                })
            },
            required = emptyList(),
        )
    },
    systemPrompt = { _, _ -> WORLD_PROMPT + worldGuidance() + me.rerere.rikkahub.service.NAMING_GUIDE },
    execute = { args ->
        val argsObj = args as? JsonObject
        val action = (argsObj?.get("action") as? JsonPrimitive)?.contentOrNull
            ?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: "snapshot"
        val limit = ((argsObj?.get("limit") as? JsonPrimitive)?.intOrNull ?: 10).coerceIn(1, 50)
        val author = (argsObj?.get("author") as? JsonPrimitive)?.contentOrNull
            ?.trim()?.lowercase()?.takeIf { it in setOf("all", "user", "assistant") } ?: "all"
        val includeDrawn = (argsObj?.get("include_drawn") as? JsonPrimitive)?.contentOrNull
            ?.toBooleanStrictOrNull() ?: true

        val text = withContext(Dispatchers.IO) {
            try {
                withTimeout(5_000) {
                    when (action) {
                        "thoughts" -> {
                            val all = repository.getThoughtsSnapshot(assistantId)
                                .filter { author == "all" || it.author == author }
                            val list = all.filter { includeDrawn || it.drawnAt == null }
                                .sortedByDescending { it.createdAt }
                                .take(limit)
                            buildString {
                                appendLine(
                                    "【碎碎念】共 ${all.size} 条" +
                                        (if (author == "all") "" else "(作者=$author)") +
                                        ",本页 ${list.size} 条" +
                                        (if (includeDrawn) "" else "(只看未抽)")
                                )
                                if (list.isEmpty()) appendLine("没有符合条件的碎碎念。")
                                list.forEach { appendLine(worldThoughtLine(it)) }
                            }
                        }

                        "lights" -> {
                            val all = repository.getLightsSnapshot(assistantId)
                                .filter { author == "all" || it.author == author }
                            val list = all.take(limit)
                            buildString {
                                val lit = all.count { it.outAt == null }
                                appendLine(
                                    "【留灯】共 ${all.size} 盏,亮着 $lit 盏" +
                                        (if (author == "all") "" else "(作者=$author)")
                                )
                                if (list.isEmpty()) appendLine("还没有留灯。")
                                list.forEach { appendLine(worldLightLine(it)) }
                            }
                        }

                        "mailbox_draw" -> {
                            val drawn = repository.drawFromMailbox(assistantId)
                            if (drawn == null) {
                                "信箱里还没有碎碎念。"
                            } else {
                                "从信箱抽到一张(已标记为抽过):\n" + worldThoughtLine(drawn)
                            }
                        }

                        else -> {
                            val now = System.currentTimeMillis()
                            val granary = repository.currentGranary(assistantId)
                            val pets = repository.getPetsSnapshot(assistantId)
                            val plants = repository.fetchPlantsWithDecay(assistantId)
                            val litLights = repository.litLightCount(assistantId)
                            val thoughts = repository.getThoughtsSnapshot(assistantId)
                            val undrawn = repository.mailboxUndrawnCount(assistantId)
                            val letters = repository.getLettersSnapshot(assistantId)
                            val compost = repository.currentCompost(assistantId)
                            val flowers = repository.getFlowersSnapshot(assistantId)
                            val vaseFlowers = flowers.filter { it.giftedTo == null }
                            val albumKinds = WorldConstants.FLOWERS.keys.count { sp -> flowers.any { it.species == sp } }
                            buildString {
                                appendLine("【粮仓】$granary 份(每聊一轮+1,喂食消耗)")
                                if (pets.isEmpty()) {
                                    appendLine("【宠物】还没有住户(TA 可以在「宠物」页领养,上限 ${WorldConstants.MAX_PETS} 只)")
                                } else {
                                    appendLine("【宠物】" + pets.joinToString(";") { p ->
                                        val kind = WorldConstants.PET_KINDS[p.species] ?: p.species
                                        if (p.species == "egg") {
                                            val need = if (p.isGolden) WorldConstants.HATCH_NEED_RARE else WorldConstants.HATCH_NEED
                                            "${p.name}#${p.id}($kind/孵化信号 ${p.hatchSignals / 10f}/${need / 10f})"
                                        } else {
                                            val hungry = now - p.lastFedAt > WorldConstants.HUNGRY_AFTER_HOURS * 3600_000L
                                            val stage = WorldConstants.petStageOf(
                                                WorldConstants.petEffGrowth(p.growth, p.bornAt, p.createdAt, now),
                                                WorldConstants.petDays(p.bornAt, p.createdAt, now),
                                            )
                                            "${p.name}#${p.id}($kind/${p.gender}/${if (hungry) "饿了" else "不饿"}/${WorldConstants.petStageName(stage)}·成长${WorldConstants.petEffGrowth(p.growth, p.bornAt, p.createdAt, now)})"
                                        }
                                    })
                                }
                                appendLine("【花盆】" + plants.joinToString(";") { p ->
                                    val stage = GardenEngine.stageOf(p.growth, p.bloomAt, now)
                                    val state = when (stage) {
                                        GardenEngine.STAGE_WILTED -> "已凋谢(可以 tidy)"
                                        5 -> "盛放中,可以剪(harvest),还能开${GardenEngine.leftText(GardenEngine.bloomLeftMs(p.bloomAt, now))}"
                                        else -> GardenEngine.STAGES[stage]
                                    }
                                    val name = WorldConstants.flowerName(p.species)
                                    "盆${p.slot + 1}:$name#${p.id}($state,水分${WorldConstants.THIRST_MAX - p.thirst}%," +
                                        "品质${GardenEngine.tierOf(p.quality)}星,虫=${if (p.hasPest) "有" else "无"}," +
                                        "草=${if (p.hasWeed) "有" else "无"},第${p.cycle + 1}茬)"
                                })
                                if (plants.size < 4) appendLine("空盆 ${4 - plants.size} 个(可以 sow 播种)")
                                appendLine("【堆肥】$compost 袋(施肥消耗,剪花/归土可得)")
                                val gardenDifficulty = WorldConstants.gardenDifficulty(repository.getGardenDifficulty(assistantId))
                                appendLine(
                                    "【花园难度】${gardenDifficulty.label}" +
                                        if (gardenDifficulty == WorldConstants.GardenDifficulty.CASUAL) {
                                            "(休闲:开花更快、更耐旱、虫草更少)"
                                        } else {
                                            "(标准)"
                                        }
                                )
                                appendLine(
                                    if (vaseFlowers.isEmpty()) {
                                        "【花瓶】空(剪花后才会有);【押花册】已收集 $albumKinds 种 / 共 ${WorldConstants.FLOWERS.size} 种"
                                    } else {
                                        "【花瓶】${vaseStockText(vaseFlowers)},共 ${vaseFlowers.size} 支没送出" +
                                            "(可以 give_flowers 按花种和支数扎成束送给对方);" +
                                            "【押花册】已收集 $albumKinds 种 / 共 ${WorldConstants.FLOWERS.size} 种"
                                    }
                                )
                                val latestToTa = flowers.filter { it.giftedTo == "assistant" }.maxOfOrNull { it.giftedAt ?: 0L }
                                if (latestToTa != null) {
                                    val items = flowers.filter { it.giftedTo == "assistant" && it.giftedAt == latestToTa }
                                    val card = items.firstNotNullOfOrNull { it.giftNote?.takeIf { s -> s.isNotBlank() } }
                                    appendLine(
                                        "【对方最近送你的花】" + repository.bouquetText(items) + " · " + worldTime(latestToTa) +
                                            (card?.let { ",花卡上写着「$it」" } ?: "")
                                    )
                                }
                                appendLine("【留灯】亮着的灯 $litLights 盏;【碎碎念】共 ${thoughts.size} 条,信箱可抽 $undrawn 张")
                                val deliveredLetters = letters.filter { isDue(it.scheduledAt, now) }
                                val pendingLetters = letters.filterNot { isDue(it.scheduledAt, now) }
                                val nextDelivery = pendingLetters.minByOrNull { it.scheduledAt ?: Long.MAX_VALUE }?.scheduledAt
                                appendLine(
                                    "【邮局】信件共 ${letters.size} 封(已送达 ${deliveredLetters.size} 封,待送达 ${pendingLetters.size} 封)" +
                                        (nextDelivery?.let { ",最近 ${worldTime(it)} 送达" } ?: "") +
                                        ";用 read_letter 看信"
                                )
                                appendLine("提示:想读碎碎念正文用 action=thoughts,读留灯正文用 action=lights,抽信箱用 action=mailbox_draw。")
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                "世界读取超时,请稍后再试"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                "世界读取失败:${e.message}"
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)

internal fun buildReadLetterTool(
    repository: WorldRepository,
    assistantId: String,
): Tool = Tool(
    name = "read_letter",
    description = "Read the post office letters of your shared little world. action=list shows delivered letters " +
        "(id, sender, arrival time, opened status, preview) and pending letters; action=read with letter_id opens " +
        "one delivered letter and returns its full text. A letter from the user is marked opened after you read it. " +
        "Pending letters cannot be opened before their delivery time.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(listOf("list", "read")))
                    put("description", "list = show the post office; read = open one delivered letter")
                })
                put("letter_id", buildJsonObject {
                    put("type", "integer")
                    put("description", "Letter id from the list or a delivery notice. For read, omit to open the latest delivered letter.")
                })
                put("limit", buildJsonObject {
                    put("type", "integer")
                    put("description", "Max letters per section for list, 1-20 (default 10)")
                })
            },
            required = emptyList(),
        )
    },
    systemPrompt = { _, _ ->
        "read_letter 是你们的邮局:list 看已送达/待送达的信,read 拆开一封读全文(来自" +
            me.rerere.rikkahub.service.USER_ALIAS_TOKEN + "的信读后会记为已拆阅)。" +
            "收到信件送达提醒、或" + me.rerere.rikkahub.service.USER_ALIAS_TOKEN +
            "提到信/邮局时,先 read_letter 看信再回应;待送达的信到点前不能拆,不要编造信的内容。" +
            me.rerere.rikkahub.service.NAMING_GUIDE
    },
    execute = { args ->
        val text = withContext(Dispatchers.IO) {
            try {
                withTimeout(5_000) {
                    val argsObj = args as? JsonObject
                    val action = (argsObj?.get("action") as? JsonPrimitive)?.contentOrNull
                        ?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: "list"
                    val letterId = (argsObj?.get("letter_id") as? JsonPrimitive)?.longOrNull
                    val limit = ((argsObj?.get("limit") as? JsonPrimitive)?.intOrNull ?: 10).coerceIn(1, 20)
                    val now = System.currentTimeMillis()
                    val letters = repository.getLettersSnapshot(assistantId)
                    val delivered = letters.filter { isDue(it.scheduledAt, now) }
                    val pending = letters.filterNot { isDue(it.scheduledAt, now) }
                    when (action) {
                        "read" -> {
                            val target = if (letterId != null && letterId > 0L) {
                                letters.firstOrNull { it.id == letterId }
                            } else {
                                delivered.firstOrNull { it.author == "user" && it.openedAt == null }
                                    ?: delivered.firstOrNull()
                            }
                            when {
                                target == null -> if (letterId != null && letterId > 0L) {
                                    "没有找到这封信(编号 $letterId,可能不属于当前助手)"
                                } else {
                                    "邮局里还没有已送达的信"
                                }
                                !isDue(target.scheduledAt, now) -> {
                                    val at = target.scheduledAt?.let { worldTime(it) } ?: "约定时间"
                                    "这封信还在封存中,约定 $at 送达,到点才能拆;现在不要猜内容。"
                                }
                                else -> {
                                    val newlyOpened = target.author == "user" && target.openedAt == null
                                    val opened = if (newlyOpened) {
                                        repository.openLetter(assistantId, target.id) ?: target
                                    } else {
                                        target
                                    }
                                    val who = if (opened.author == "user") {
                                        me.rerere.rikkahub.service.USER_ALIAS_TOKEN
                                    } else {
                                        "你"
                                    }
                                    val state = if (opened.author == "user") {
                                        if (newlyOpened) "已拆阅(本次)" else "已拆阅"
                                    } else if (opened.openedAt != null) {
                                        "你写的信 · 对方已拆阅"
                                    } else {
                                        "你写的信 · 对方还没拆"
                                    }
                                    buildString {
                                        appendLine("信件 #${opened.id} · 来自$who · ${worldTime(opened.scheduledAt ?: opened.createdAt)} 送达")
                                        appendLine("-----")
                                        appendLine(opened.content)
                                        appendLine("-----")
                                        appendLine(state)
                                    }
                                }
                            }
                        }
                        else -> buildString {
                            if (letters.isEmpty()) {
                                appendLine("邮局里还没有信")
                            } else {
                                appendLine("【邮局】共 ${letters.size} 封:已送达 ${delivered.size} 封,待送达 ${pending.size} 封")
                                if (delivered.isNotEmpty()) {
                                    appendLine("已送达:")
                                    delivered.take(limit).forEach { letter ->
                                        val who = if (letter.author == "user") {
                                            me.rerere.rikkahub.service.USER_ALIAS_TOKEN
                                        } else {
                                            "你"
                                        }
                                        val state = if (letter.openedAt != null) "已拆阅" else "未拆"
                                        val preview = letter.content.replace('\n', ' ').trim().take(40)
                                        appendLine("#${letter.id} 来自$who · ${worldTime(letter.scheduledAt ?: letter.createdAt)} 送达 · $state · $preview")
                                    }
                                    if (delivered.size > limit) appendLine("…还有 ${delivered.size - limit} 封已送达,可用 read 指定 id")
                                }
                                if (pending.isNotEmpty()) {
                                    appendLine("待送达:")
                                    pending.take(limit).forEach { letter ->
                                        val who = if (letter.author == "user") {
                                            me.rerere.rikkahub.service.USER_ALIAS_TOKEN
                                        } else {
                                            "你"
                                        }
                                        val at = letter.scheduledAt?.let { worldTime(it) } ?: "约定时间"
                                        appendLine("#${letter.id} 来自$who · $at 送达(封存中,到点才能拆)")
                                    }
                                    if (pending.size > limit) appendLine("…还有 ${pending.size - limit} 封待送达")
                                }
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                "邮局读取超时,请稍后再试"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                "邮局读取失败:${e.message}"
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)

internal fun buildWorldWriteTool(
    repository: WorldRepository,
    assistantId: String,
    context: Context,
): Tool = Tool(
    name = "world_write",
    description = "Interact with your shared little world. Actions: write_thought (leave a whisper with mood), " +
        "light_lamp (light a night light with a message), write_letter (put a letter into the post office, " +
        "optionally scheduled to arrive later), water / sweep / fertilize / harvest / tidy (garden care: water the " +
        "thirstiest pot, clear pests and weeds, fertilize the slowest growing pot, cut a blooming plant into the vase, " +
        "tidy a wilted pot), sow (plant a flower in an empty pot), give_flowers (pick species and stem counts " +
        "from the vase — see world_read 【花瓶】 — for the user, optionally with a card note), feed / play / groom / hatch_signal (care for the first pet or by pet_name), " +
        "hatch (hatch the egg when signals are full), rename_pet (change a pet name), " +
        "release_pet (release a mature pet to its natural habitat: forest/highland/moonfield/stream/starfield; " +
        "permanent, leaves a keepsake card, optional note).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(listOf(
                        "write_thought", "light_lamp", "write_letter", "water", "sweep", "sow",
                        "fertilize", "harvest", "tidy", "give_flowers",
                        "feed", "play", "groom", "hatch_signal", "hatch", "rename_pet", "release_pet",
                    )))
                    put("description", "The world interaction to perform")
                })
                put("content", buildJsonObject {
                    put("type", "string")
                    put("description", "Text for write_thought (a short sincere whisper), light_lamp (a short message under the lamp) or write_letter (the letter body)")
                })
                put("scheduledAt", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional delivery time for write_letter, local format 'yyyy-MM-dd HH:mm'. Omit = the letter can be opened right away.")
                })
                put("mood", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(WorldConstants.MOODS.keys))
                    put("description", "Mood key for write_thought: " + WorldConstants.MOODS.entries.joinToString("/") { "${it.key}=${it.value.first}" })
                })
                put("species", buildJsonObject {
                    put("type", "string")
                    put("enum", jsonListOf(WorldConstants.FLOWERS.keys))
                    put("description", "Flower key for sow, or for give_flowers to pick one species (pair with count; " +
                        "use bouquet for a mixed bunch). Keys: " +
                        WorldConstants.FLOWERS.entries.joinToString("/") { "${it.key}=${it.value.name}(${growDaysText(it.value.growHours)}days)" })
                })
                put("count", buildJsonObject {
                    put("type", "integer")
                    put("description", "For give_flowers with species: how many stems of that species from the vase " +
                        "(default 1; no upper limit - limited only by what the vase currently holds)")
                })
                put("bouquet", buildJsonObject {
                    put("type", "string")
                    put("description", "For give_flowers: a mixed bunch picked from the vase, e.g. \"lav:2,dai:1\" " +
                        "(species key:stems, comma separated; available keys and counts are in world_read 【花瓶】). " +
                        "Overrides species/count.")
                })
                put("note", buildJsonObject {
                    put("type", "string")
                    put("description", "For give_flowers or release_pet: an optional short message (flower card blessing / " +
                        "release keepsake card word for the pet), up to ${WorldConstants.GIFT_NOTE_MAX} characters")
                })
                put("pet_name", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional pet name to target; default = the first pet")
                })
                put("pet_id", buildJsonObject {
                    put("type", "integer")
                    put("description", "Optional exact pet id from world_read")
                })
                put("new_name", buildJsonObject {
                    put("type", "string")
                    put("description", "New name for rename_pet, up to 12 characters")
                })
            },
            required = listOf("action")
        )
    },
    systemPrompt = { _, _ -> WORLD_PROMPT + worldGuidance() + me.rerere.rikkahub.service.NAMING_GUIDE },
    execute = { args ->
        val text = withContext(Dispatchers.IO) {
            val argsObj = args as? JsonObject
            val action = argsObj?.get("action")?.let { it as? JsonPrimitive }?.contentOrNull
                ?: return@withContext "缺少 action 参数"
            val content = argsObj.get("content")?.let { it as? JsonPrimitive }?.contentOrNull?.trim().orEmpty()
            val mood = argsObj.get("mood")?.let { it as? JsonPrimitive }?.contentOrNull?.trim().orEmpty()
            val species = argsObj.get("species")?.let { it as? JsonPrimitive }?.contentOrNull?.trim().orEmpty()
            val petName = argsObj.get("pet_name")?.let { it as? JsonPrimitive }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val petId = argsObj.get("pet_id")?.let { it as? JsonPrimitive }?.longOrNull
            val newName = argsObj.get("new_name")?.let { it as? JsonPrimitive }?.contentOrNull?.trim().orEmpty()
            val scheduledAtRaw = argsObj.get("scheduledAt")?.let { it as? JsonPrimitive }?.contentOrNull

            runCatching {
                when (action) {
                    "write_thought" -> {
                        if (content.isEmpty()) return@runCatching "content 不能为空"
                        repository.addThought(assistantId, "assistant", content, mood.ifEmpty { "calm" })
                        "写好了,一张新的碎碎念飘进了词云和信箱"
                    }
                    "light_lamp" -> {
                        if (content.isEmpty()) return@runCatching "content 不能为空"
                        repository.addLight(assistantId, "assistant", content)
                        "灯点亮了,${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}打开「留灯」就能看到这句话"
                    }
                    "write_letter" -> {
                        if (content.isEmpty()) return@runCatching "content 不能为空"
                        val letter = repository.addLetter(assistantId, "assistant", content, parseScheduledAt(scheduledAtRaw))
                            ?: return@runCatching "信没写进去(content 为空)"
                        if (letter.scheduledAt != null) {
                            WorldLetterDeliveryWorker.schedule(context, letter.id, letter.scheduledAt)
                            "信放进了邮局,约好 ${worldTime(letter.scheduledAt)} 送达,到点会提醒${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}拆开"
                        } else {
                            "信放进了邮局,现在就能拆开"
                        }
                    }
                    "water" -> {
                        val p = repository.water(assistantId, "assistant")
                        if (p == null) "都喝饱着呢,不用浇" else "给最渴的那盆浇了水"
                    }
                    "sweep" -> {
                        if (repository.sweep(assistantId, "assistant")) "把虫虫和杂草请走了" else "干干净净,没有虫草"
                    }
                    "sow" -> {
                        val slots = repository.fetchPlantsWithDecay(assistantId).map { it.slot }
                        val target = (0..3).firstOrNull { it !in slots }
                            ?: return@runCatching "没有空盆啦,想种新的先「换新种」"
                        val key = species.ifEmpty { WorldConstants.FLOWERS.keys.first() }
                        val done = repository.sow(assistantId, target, key, "assistant")
                        if (done) "在盆${target + 1}种下了「${WorldConstants.flowerName(key)}」,等它慢慢长" else "播种没成功(物种不对)"
                    }
                    "fertilize" -> {
                        val now = System.currentTimeMillis()
                        val target = repository.fetchPlantsWithDecay(assistantId)
                            .filter { GardenEngine.stageOf(it.growth, it.bloomAt, now) in 0..4 }
                            .minByOrNull { it.growth }?.id
                            ?: return@runCatching "现在没有正在长的花,不用施肥"
                        gardenMessage(repository.fertilize(assistantId, target, "assistant"))
                    }
                    "harvest" -> {
                        val now = System.currentTimeMillis()
                        val target = repository.fetchPlantsWithDecay(assistantId)
                            .firstOrNull { GardenEngine.stageOf(it.growth, it.bloomAt, now) == 5 }?.id
                            ?: return@runCatching "还没有开花的花,等它开了再剪"
                        gardenMessage(repository.harvest(assistantId, target, "assistant"))
                    }
                    "tidy" -> {
                        val now = System.currentTimeMillis()
                        val target = repository.fetchPlantsWithDecay(assistantId)
                            .firstOrNull { GardenEngine.stageOf(it.growth, it.bloomAt, now) == GardenEngine.STAGE_WILTED }?.id
                            ?: return@runCatching "没有谢掉的花,不用整理"
                        gardenMessage(repository.tidy(assistantId, target, "assistant"))
                    }
                    "give_flowers" -> {
                        val note = (argsObj["note"] as? JsonPrimitive)?.contentOrNull?.trim()
                            ?.take(WorldConstants.GIFT_NOTE_MAX)?.takeIf { it.isNotEmpty() }
                        val count = ((argsObj["count"] as? JsonPrimitive)?.intOrNull ?: 1)
                            .coerceIn(1, WorldConstants.VASE_GIFT_MAX)
                        val rawBouquet = (argsObj["bouquet"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                        val picks: LinkedHashMap<String, Int> = if (rawBouquet.isNotEmpty()) {
                            parseBouquetPicks(rawBouquet)
                        } else if (species.isNotEmpty()) {
                            linkedMapOf(species to count)
                        } else {
                            linkedMapOf()
                        }
                        if (rawBouquet.isNotEmpty() && picks.isEmpty()) {
                            return@runCatching "bouquet 格式要像 \"lav:2,dai:1\"(花种:支数,逗号分隔)"
                        }
                        val vase = repository.getVase(assistantId)
                        if (vase.isEmpty()) return@runCatching "花瓶里还没有花,先剪一剪吧"
                        val available = vase.groupingBy { it.species }.eachCount()
                        val stock = "现在花瓶里有:" + vaseStockText(vase)
                        val unknown = picks.keys.filter { it !in WorldConstants.FLOWERS }
                        if (unknown.isNotEmpty()) {
                            return@runCatching "没有这些花种:${unknown.joinToString()}。$stock"
                        }
                        val missing = picks.keys.filter { (available[it] ?: 0) <= 0 }
                        val effective = if (picks.isEmpty()) {
                            // 没指定花种:取花瓶里最新的 count 支(旧行为)
                            vase.take(count).groupingBy { it.species }.eachCount()
                        } else {
                            picks.filterKeys { (available[it] ?: 0) > 0 }
                        }
                        if (effective.isEmpty()) {
                            return@runCatching "花瓶里没有" +
                                missing.joinToString("、") { "「${WorldConstants.flowerName(it)}」" } + "。$stock"
                        }
                        val sent = repository.giveFromVase(assistantId, effective, note)
                        if (sent.isEmpty()) return@runCatching "没送出去,花瓶里可能刚被清空了"
                        buildString {
                            append("从花瓶里扎了一束${repository.bouquetText(sent)},送了出去")
                            if (missing.isNotEmpty()) {
                                append("(花瓶里没有" +
                                    missing.joinToString("、") { "「${WorldConstants.flowerName(it)}」" } +
                                    ",没放进去)")
                            }
                            note?.let { append(",花卡上写着「$it」") }
                        }
                    }
                    "feed", "play", "groom", "hatch_signal" -> {
                        val pet = pickPet(repository, assistantId, petName, petId)
                            ?: return@runCatching "还没有宠物,先在「宠物」页领养一只"
                        val r = when (action) {
                            "feed" -> repository.feedPet(assistantId, pet.id, "assistant")
                            "play" -> repository.playPet(assistantId, pet.id, "assistant")
                            "groom" -> repository.groomPet(assistantId, pet.id, "assistant")
                            else -> repository.bumpEggSignal(assistantId, pet.id, "assistant", WorldConstants.HATCH_ACT_TA, WorldConstants.SIGNAL_TA)
                        }
                        when (r) {
                            is PetOpResult.Ok -> when (action) {
                                "feed" -> "给「${pet.name}」添了饭"
                                "play" -> "陪「${pet.name}」玩了一会儿"
                                "groom" -> "给「${pet.name}」梳了毛"
                                else -> "对着「${pet.name}」使了点暖(孵化信号 +0.5)"
                            }
                            is PetOpResult.Failed -> when (r.reason) {
                                "no_granary" -> "粮仓空了,多聊几轮天粮就有了"
                                "full" -> "家里住满啦(上限 ${WorldConstants.MAX_PETS} 只)"
                                "not_ready" -> "孵化信号还没攒满"
                                "not_cross_day" -> "蛋还想再睡一晚,过一天再破壳"
                                "cooldown" -> "刚照顾过,缓一会儿再来"
                                else -> "动作没成功:${r.reason}"
                            }
                        }
                    }
                    "hatch" -> {
                        val pet = pickPet(repository, assistantId, petName, petId)
                            ?: return@runCatching "还没有宠物"
                        when (val r = repository.hatchEgg(assistantId, pet.id)) {
                            is PetOpResult.Ok -> "破壳啦!欢迎「${r.pet.name}」!"
                            is PetOpResult.Failed -> when (r.reason) {
                                "not_ready" -> "信号还没攒满,再暖一暖"
                                "not_cross_day" -> "信号满啦,过一夜再破壳"
                                else -> "破壳没成功:${r.reason}"
                            }
                        }
                    }
                    "rename_pet" -> {
                        val pet = pickPet(repository, assistantId, petName, petId)
                            ?: return@runCatching "还没有宠物,先在「宠物」页领养一只"
                        if (newName.isEmpty()) return@runCatching "new_name 不能为空"
                        when (val r = repository.renamePet(assistantId, pet.id, newName)) {
                            is PetOpResult.Ok -> "把${pet.name}改名为${r.pet.name}了"
                            is PetOpResult.Failed -> "改名失败:${r.reason}"
                        }
                    }
                    "release_pet" -> {
                        val pet = pickPet(repository, assistantId, petName, petId)
                            ?: return@runCatching "还没有宠物,先在「宠物」页领养一只"
                        val releaseNote = (argsObj.get("note")?.let { it as? JsonPrimitive }?.contentOrNull)
                            ?.trim()?.take(WorldConstants.GIFT_NOTE_MAX)?.takeIf { it.isNotEmpty() }
                        when (val r = repository.releasePet(assistantId, pet.id, "assistant", releaseNote)) {
                            is PetOpResult.Ok -> {
                                val habitat = WorldConstants.habitatName(WorldConstants.habitatOf(r.pet.species))
                                "把「${r.pet.name}」放归到了${habitat},留下一张放归纪念卡" +
                                    (releaseNote?.let { ",卡片上写着「$it」" } ?: "")
                            }
                            is PetOpResult.Failed -> when (r.reason) {
                                "not_mature" -> "它还小,要到成熟期(成长 100、陪伴 14 天)才能放归自然"
                                "not_egg" -> "蛋还不能放归,先等它破壳吧"
                                else -> "放归没成功:${r.reason}"
                            }
                        }
                    }
                    else -> "未知 action:$action"
                }
            }.getOrElse { "世界动作失败:${it.message}" }
        }
        listOf(UIMessagePart.Text(text))
    },
)

private fun diaryTextHeader(title: String, count: Int): String =
    "$title(最近${count}条,按时间倒序)"

internal fun buildWorldGardenDiaryReadTool(
    repository: WorldRepository,
    assistantId: String,
): Tool = Tool(
    name = "world_garden_diary_read",
    description = "Read 小园日记 entries, including who cared for which plant and when. Use offset pages to read the complete history.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("limit", buildJsonObject {
                    put("type", "integer")
                    put("description", "Number of recent entries, 1-20")
                })
                put("offset", buildJsonObject {
                    put("type", "integer")
                    put("description", "Number of newer entries to skip; use this to read older pages")
                })
            },
            required = emptyList(),
        )
    },
    systemPrompt = { _, _ -> WORLD_PROMPT + worldGuidance() + worldDiaryGuidance() },
    execute = { args ->
        val limit = ((args as? JsonObject)?.get("limit") as? JsonPrimitive)?.intOrNull
            ?.coerceIn(1, 20) ?: 20
        val offset = ((args as? JsonObject)?.get("offset") as? JsonPrimitive)?.intOrNull
            ?.coerceAtLeast(0) ?: 0
        val entries = withContext(Dispatchers.IO) { repository.getGardenDiary(assistantId, limit, offset) }
        val text = buildString {
            appendLine(diaryTextHeader("【小园日记】", entries.size))
            appendLine("offset=$offset; next_offset=${offset + entries.size}; has_more=${entries.size == limit}")
            if (entries.isEmpty()) appendLine("暂无记录")
            entries.forEach { entry ->
                appendLine("- ${entry.createdAt} | ${entry.actor} | ${entry.action} | ${entry.detail}")
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)

internal fun buildWorldPetDiaryReadTool(
    repository: WorldRepository,
    assistantId: String,
): Tool = Tool(
    name = "world_pet_diary_read",
    description = "Read 宠物日记 entries, including feeding, play, grooming, renaming and hatching. Use offset pages to read the complete history.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("limit", buildJsonObject {
                    put("type", "integer")
                    put("description", "Number of recent entries, 1-20")
                })
                put("offset", buildJsonObject {
                    put("type", "integer")
                    put("description", "Number of newer entries to skip; use this to read older pages")
                })
            },
            required = emptyList(),
        )
    },
    systemPrompt = { _, _ -> WORLD_PROMPT + worldGuidance() + worldDiaryGuidance() },
    execute = { args ->
        val limit = ((args as? JsonObject)?.get("limit") as? JsonPrimitive)?.intOrNull
            ?.coerceIn(1, 20) ?: 20
        val offset = ((args as? JsonObject)?.get("offset") as? JsonPrimitive)?.intOrNull
            ?.coerceAtLeast(0) ?: 0
        val entries = withContext(Dispatchers.IO) { repository.getPetDiary(assistantId, limit, offset) }
        val text = buildString {
            appendLine(diaryTextHeader("【宠物日记】", entries.size))
            appendLine("offset=$offset; next_offset=${offset + entries.size}; has_more=${entries.size == limit}")
            if (entries.isEmpty()) appendLine("暂无记录")
            entries.forEach { entry ->
                appendLine("- ${entry.createdAt} | ${entry.actor} | ${entry.action} | ${entry.detail}")
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)
