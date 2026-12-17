package me.rerere.rikkahub.data.world

/**
 * 「你的世界」玩法常量(拍板口径 2026-11-22,数值集中可调)。
 * 与预览页 JS(pet-v4/garden-v2)的常量保持同值:页面为显示层,数值真源在此。
 */
object WorldConstants {
    // ---------- 宠物(cove 玩法) ----------
    const val MAX_PETS = 6 // 多宠上限(含蛋),住满显示「住满啦」
    // 破壳信号:内部单位×10(满 100 = 页面显示 10.0),不动 DB 字段类型、无迁移
    const val HATCH_NEED = 100 // 普通蛋满格信号(页面显示 10.0)
    const val HATCH_NEED_RARE = 120 // 稀有金蛋满格(页面显示 12.0)
    const val SIGNAL_FEED = 5 // 喂食/暖蛋 +0.5
    const val SIGNAL_CARE = 5 // 摇蛋/盖毯 +0.5
    const val SIGNAL_TA = 5 // TA 照顾 +0.5
    const val SIGNAL_CHAT = 1 // 聊天/关系信号 +0.1(小额贡献,不卡冷却)
    const val COOLDOWN_FEED_MS = 4L * 3600_000L // 喂食/暖蛋冷却 4h
    const val COOLDOWN_CARE_MS = 4L * 3600_000L // 摇蛋/盖毯冷却 4h
    const val COOLDOWN_TA_MS = 6L * 3600_000L // TA 照顾冷却 6h
    const val CROSS_DAYS = 2 // 破壳至少跨 2 个本地自然日(领养当天算第 1 天)
    // 孵蛋信号事件 action(冷却查询按此过滤;旧数据 hatch_signal 不影响)
    const val HATCH_ACT_FEED = "hatch_feed"
    const val HATCH_ACT_CARE = "hatch_care"
    const val HATCH_ACT_TA = "hatch_ta"
    const val HATCH_ACT_CHAT = "hatch_chat"
    const val RARE_CHANCE = 0.12 // 领养蛋时出稀有金蛋的概率
    val DIRECT_PET_POOL = listOf("cove-cat", "cove-dog") // 可直接领养的普通宠物
    // 神秘蛋孵化池:参考 cove-pet-nest 原作的 4 个幻想身份,不再只孵猫狗
    val FANTASY_HATCH_POOL = listOf("moon", "forest", "stardust", "tide", "otter")

    // 物种 key → 默认中文名/种类(用户领养后档案卡 ✎ 可改名)
    val PET_NAMES = linkedMapOf(
        "cove-cat" to "奶油",
        "cove-dog" to "泡芙",
        "egg" to "小蛋蛋",
        "moon" to "月团",
        "forest" to "茸耳",
        "stardust" to "星角",
        "tide" to "潮鳞",
        "otter" to "潮团",
    )
    val PET_KINDS = linkedMapOf(
        "cove-cat" to "云绒猫",
        "cove-dog" to "云绒犬",
        "egg" to "神秘灵宠",
        "moon" to "月光绒兽",
        "forest" to "森林长耳兽",
        "stardust" to "星尘独角兽",
        "tide" to "潮汐蛟龙",
        "otter" to "潮汐水獭",
    )

    // ---------- 宠物成长(批次B,对齐原版 cove-pet-nest 双门槛) ----------
    // 阶段门槛:有效成长(=growth+陪伴天数)且陪伴天数同时达标才进阶;之后每级 +120成长/+30天 无限
    val PET_STAGE_THRESHOLDS = listOf(40, 100, 220) // 成长门槛(幼年期为第0档,无需门槛)
    val PET_STAGE_DAYS = listOf(7, 14, 21) // 陪伴天数门槛
    const val PET_STAGE_STEP_GROWTH = 120 // 预设档之后每级成长增量
    const val PET_STAGE_STEP_DAYS = 30 // 预设档之后每级天数增量
    val PET_STAGE_NAMES = listOf("幼年期", "成长期", "成熟期", "完全体")
    const val PET_ACTION_STAGE_UP = "stage_up" // 进阶里程碑事件 action(相册按此读)
    const val GROWTH_PER_FEED = 2 // 喂食 +2
    const val GROWTH_PER_PLAY = 2 // 玩耍 +2
    const val GROWTH_PER_GROOM = 1 // 梳毛 +1
    const val GROWTH_TA_MIN = 1 // TA照顾 +1~2
    const val GROWTH_TA_MAX = 2
    // 关系信号孵化:主导维度 → 物种/由来文案(听歌未落库,本期不触发)
    val HATCH_DIM_SPECIES = linkedMapOf(
        "affection" to "moon",
        "reading" to "forest",
        "listening" to "stardust",
        "watching" to "tide",
    )
    val HATCH_DIM_ORIGIN = linkedMapOf(
        "affection" to "因为你们总在一起,它从暖意里出生",
        "reading" to "因为一起读过很多故事,它从书页间出生",
        "listening" to "因为一起听过很多歌,它从旋律里出生",
        "watching" to "因为一起看过很多故事,它从光影里出生",
        "exploration" to "因为一起走过很多地方,它从风里出生",
    )

    /** 有效成长 = 照顾收益累计 + 陪伴天数(每陪伴 1 天 +1,纯派生;老宠物迁移后立即有成长) */
    fun petEffGrowth(growth: Int, bornAt: Long?, createdAt: Long, now: Long): Int {
        val base = bornAt ?: createdAt
        val days = ((now - base) / 86_400_000L).toInt().coerceAtLeast(0)
        return growth + days
    }

    /** 陪伴天数(蛋=领养起算) */
    fun petDays(bornAt: Long?, createdAt: Long, now: Long): Int {
        val base = bornAt ?: createdAt
        return ((now - base) / 86_400_000L).toInt().coerceAtLeast(0)
    }

    /** 阶段判定:有效成长与陪伴天数双门槛;预设 3 档之外每 +120/+30 一级 */
    fun petStageOf(effGrowth: Int, days: Int): Int {
        var stage = 0
        for (i in PET_STAGE_THRESHOLDS.indices) {
            if (effGrowth >= PET_STAGE_THRESHOLDS[i] && days >= PET_STAGE_DAYS[i]) stage = i + 1
        }
        var g = PET_STAGE_THRESHOLDS.last()
        var d = PET_STAGE_DAYS.last()
        while (effGrowth >= g + PET_STAGE_STEP_GROWTH && days >= d + PET_STAGE_STEP_DAYS) {
            g += PET_STAGE_STEP_GROWTH
            d += PET_STAGE_STEP_DAYS
            stage++
        }
        return stage
    }

    /** 阶段名:预设 4 名,超出的叫「完全体·N」 */
    fun petStageName(stage: Int): String =
        if (stage < PET_STAGE_NAMES.size) PET_STAGE_NAMES[stage]
        else PET_STAGE_NAMES.last() + "·" + (stage - PET_STAGE_NAMES.size + 2)

    // ---------- 宠物放归(成熟期可放归到适合物种的自然栖息地,永久离开、留纪念卡) ----------
    const val PET_RELEASE_MIN_STAGE = 2 // 成熟期(有效成长≥100 且陪伴≥14 天)
    val PET_HABITATS = linkedMapOf(
        "forest" to "森林",
        "highland" to "高山",
        "moonfield" to "月野",
        "stream" to "溪流",
        "starfield" to "星海",
    )

    /** 物种 → 归处栖息地 key(云绒猫/森林长耳兽→森林、云绒犬/潮汐蛟龙→高山、月团→月野、水獭→溪流、星角→星海) */
    fun habitatOf(species: String?): String = when (species) {
        "cove-cat", "forest" -> "forest"
        "cove-dog", "tide" -> "highland"
        "moon" -> "moonfield"
        "otter" -> "stream"
        "stardust" -> "starfield"
        else -> "forest"
    }

    fun habitatName(habitat: String?): String = PET_HABITATS[habitat] ?: ""

    /** 放归纪念卡上的话(用户放归时的默认告别语;TA 放归可传自定义 note) */
    fun defaultReleaseWord(species: String?): String = when (species) {
        "forest" -> "愿你每天都有新叶子可以闻。"
        "tide" -> "云海散开的时候，会想起你。"
        "moon" -> "今晚的月亮很圆，你也抬头看看呀。"
        "otter" -> "流水会替我记住你的声音。"
        "stardust" -> "我在星星最多的山脊上，替你留了一颗。"
        "cove-cat" -> "窗台的阳光，我会替你晒着。"
        "cove-dog" -> "山顶的风很大，我会跑得稳稳的。"
        else -> "我会在远方好好生活，也会记得你。"
    }

    // ---------- 花园 v3(一茬一茬的循环;用户 2026-12-05 拍板:按时间成长 / 2–6 天一茬 / 剪花·花瓶·押花册·互送) ----------
    /** 花种表的一行:key = DB 存储的花种;页面显示名/花语/生长时长/习性都在这 */
    data class FlowerSpec(
        val name: String, // 页面显示名
        val en: String, // 英文名(详情卡副标题)
        val growHours: Int, // 播种到盛放的小时数(水分充足、无虫草)
        val perennial: Boolean, // 多年生:剪花后回到抽枝再开,最多 PERENNIAL_MAX_CYCLES 茬;一年生剪完空盆
        val meaning: String, // 花语(花下那行小字)
    )

    val FLOWERS = linkedMapOf(
        "sun" to FlowerSpec("向日葵", "sunflower", 96, false, "沉默的爱"),
        "bell" to FlowerSpec("风铃草", "bellflower", 72, false, "远方来的祝福"),
        "mint" to FlowerSpec("薄荷", "mint", 60, true, "愿与你再次相逢"),
        "tul" to FlowerSpec("郁金香", "tulip", 72, false, "爱的告白"),
        "dai" to FlowerSpec("雏菊", "daisy", 48, false, "深藏在心底的爱"),
        "lav" to FlowerSpec("薰衣草", "lavender", 84, true, "等待爱情"),
        "ros" to FlowerSpec("玫瑰", "rose", 144, true, "我爱你"),
        "suc" to FlowerSpec("多肉", "succulent", 120, true, "坚韧的心"),
    )

    fun flowerName(species: String?): String = FLOWERS[species]?.name ?: ""
    const val THIRST_MAX = 100
    const val THIRST_PER_HOUR = 4 // decay-on-read:每小时口渴度增量(干透后暂停生长)
    const val THIRSTY_THRESHOLD = 55 // 页面「渴了」判定线
    const val PEST_AFTER_HOURS = 20L // 距上次照料超过此时长才可能生虫长草
    const val PEST_CHANCE = 0.30 // 生虫概率(每次读取判定,落在整点种子上防抖)
    const val QUALITY_MAX = 100 // 品质满值:干透/带虫会掉,盛放时折算星级
    const val QUALITY_TIER3 = 85 // ★★★ 上品
    const val QUALITY_TIER2 = 60 // ★★
    const val BLOOM_KEEP_HOURS = 48L // 盛放这么久没剪就凋谢
    const val FERTILIZE_GAIN = 150 // 一次施肥催长的进度(=15%)
    const val FERTILIZE_COOLDOWN_MS = 6L * 3600_000L // 同一盆施肥冷却
    const val COMPOST_INITIAL = 2 // 堆肥起始袋数(world_state.compost 列默认值也是这个数)
    const val REGROWTH_GROWTH = 550 // 多年生剪花/修剪后回到抽枝
    const val PERENNIAL_MAX_CYCLES = 3 // 多年生最多开几茬
    const val VASE_GIFT_MAX = Int.MAX_VALUE // TA 送花也不限支数(与用户手选同口径,数量上限=花瓶里实际切花数)
    const val GIFT_NOTE_MAX = 80 // 花卡祝福语上限(页面与 TA 工具同口径)

    // ---------- 花园难度(每助手一行 world_state.garden_difficulty,默认标准) ----------

    enum class GardenDifficulty(val key: String, val label: String) {
        STANDARD("standard", "标准"),
        CASUAL("casual", "休闲"),
    }

    /** 难度倍率:标准档全为默认值;休闲档只放缓消耗,不改阶段阈值/盛放窗口 */
    data class GardenProfile(
        val growHoursRate: Float = 1f, // 开花所需时间倍率(0.6 = 快 40%)
        val thirstRate: Float = 1f, // 口渴度增速倍率
        val pestChanceRate: Float = 1f, // 生虫/长草概率倍率
        val qualityDryRate: Float = 0.5f, // 干透时品质每小时衰减
        val qualityPestRate: Float = 0.25f, // 带虫时品质每小时衰减
    )

    val GARDEN_PROFILES = mapOf(
        GardenDifficulty.STANDARD to GardenProfile(),
        // 2026-12-11 批次 4 暂定值:开花时间/渴速 ×0.6、虫草概率 ×0.4、品质衰减同步放缓;数值集中在这里,好调
        GardenDifficulty.CASUAL to GardenProfile(
            growHoursRate = 0.6f,
            thirstRate = 0.6f,
            pestChanceRate = 0.4f,
            qualityDryRate = 0.3f,
            qualityPestRate = 0.15f,
        ),
    )

    fun gardenDifficulty(key: String?): GardenDifficulty =
        GardenDifficulty.entries.firstOrNull { it.key == key } ?: GardenDifficulty.STANDARD

    fun gardenProfile(key: String?): GardenProfile =
        GARDEN_PROFILES.getValue(gardenDifficulty(key))

    // 花园动作名(garden_log.action;冷却查询与 TA 活动判定按它比对)
    const val ACT_SOW = "sow"
    const val ACT_WATER = "water"
    const val ACT_WEEP = "weeding"
    const val ACT_FERTILIZE = "fertilize"
    const val ACT_HARVEST = "harvest"
    const val ACT_TIDY = "tidy"
    const val ACT_REPLANT = "replant"
    const val ACT_BLOOM = "bloom"
    const val ACT_WILT = "wilt"
    const val ACT_GIFT = "gift"
    const val ACTOR_GARDEN = "garden" // 花园自己的事件(开花/凋谢),不是谁做的

    // ---------- 碎碎念 ----------
    // 11 心情词表(七问拍板):key = DB 存储,词/emoji 给页面渲染
    val MOODS = linkedMapOf(
        "happy" to ("开心" to "☀"),
        "miss" to ("想念" to "🌙"),
        "calm" to ("平静" to "🍃"),
        "sad" to ("难过" to "🌧"),
        "expect" to ("期待" to "✨"),
        "shy" to ("害羞" to "🌷"),
        "aggrieved" to ("委屈" to "💧"),
        "lazy" to ("慵懒" to "🐈"),
        "content" to ("满足" to "🌿"),
        "excited" to ("兴奋" to "⚡"),
        "emo" to ("emo" to "🌌"),
    )

    // ---------- 留灯 ----------
    const val LIGHT_KEEP_DAYS = 30 // 熄灯保留天数,过期惰性清理(亮灯永留)

    // ---------- 粮仓/通用 ----------
    const val GRANARY_PER_ROUND = 1 // 每聊一轮粮仓 +1
    const val HUNGRY_AFTER_HOURS = 8L // 距上次喂食超过此时长=饿了(页面状态派生)
    const val DEDUPE_WINDOW_MS = 30_000L // 日记去重窗口:同 actor+action 连续点只记一条
    const val DIARY_LIMIT = 20 // 宠物日记/小园日记回显条数
}
