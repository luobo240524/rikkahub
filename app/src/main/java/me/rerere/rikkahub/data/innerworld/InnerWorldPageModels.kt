package me.rerere.rikkahub.data.innerworld

import kotlinx.serialization.Serializable

/**
 * 内心世界页面 DTO(全量快照,七页共用一份 JSON;桥组装,js 渲染)。
 * 字段命名用页面侧惯用的短名(与预览稿数据形状一致),数值全部来自真实引擎。
 */
@Serializable
data class InnerWorldState(
    val page: String,
    val name: String,
    val sub: String, // 顶部小字:刚刚更新 · 在读书 等
    val asleep: Boolean,
    val theme: String, // DiscoverTheme label(基线 · 亮 / 星空梦夜 / 粉嫩少女 …),页面据此套八套色
    val scale: List<String>, // 调频盘七词刻度
    val at: Int, // 当前情绪词在刻度上的位置(0..6)
    val intensity: Float, // 强度(最强驱力值)
    val bpm: Int,
    val breathText: String, // 呼吸一句话(平稳/深长…)
    val breathPerMin: Int, // 呼吸次数/分(由唤醒派生)
    val mixed: MixedDTO?,
    val sec: Float,
    val conf: Float,
    val mood: Float,
    val valence: Float,
    val arousal: Float,
    val marks: List<MarkDTO>, // 今天亮过的心情(真实脉冲派生)
    val drives: List<DriveDTO>, // 11 股(结算后)
    val top: DriveDTO?,
    val thoughts: ThoughtsDTO,
    val dreams: List<DreamDTO>,
    val dreamToday: Boolean = false, // 今天是否已经有梦(懒生成判断)
    val dreamStatus: String = "idle", // idle / running / done / failed / skipped
    val dreamMessage: String? = null, // 失败/跳过原因,梦境页直接展示
    val say: List<String>, // 最近常说词(最近聊天二元组真统计)
    val planeWords: List<PlaneWordDTO>, // 星云词(邮戳词×VAD词典真实坐标)
    val trail: List<List<Float>>, // 24h 情绪轨迹(脉冲重放)
    val safeTop: Float = 0f, // 状态栏高度(WebView CSS px):顶栏 padding 让位,标题不压时钟/挖孔
)

@Serializable
data class MixedDTO(
    val a: String,
    val b: String,
    val name: String,
)

@Serializable
data class MarkDTO(
    val word: String,
    val at: String,
    val weight: Int,
    val why: String?,
    val n: Int,
    val v: Float, // VAD 词典效价(星云落点)
    val a: Float, // VAD 词典唤醒
)

@Serializable
data class DriveDTO(
    val key: String,
    val label: String,
    val value: Float,
    val trend: Int,
    val note: String,
)

@Serializable
data class ThoughtsDTO(
    val lines: List<String>, // 此刻在想(最近的心声,压辊逐行)
    val thought: String?, // 冒出来的念头
    val unread: Int,
    val count: Int, // 最近共留了多少句
    val wall: List<WallNoteDTO>, // 念头墙
)

@Serializable
data class WallNoteDTO(
    val text: String,
    val t: String,
)

@Serializable
data class DreamDTO(
    val at: String,
    val text: String,
)

@Serializable
data class PlaneWordDTO(
    val w: String,
    val v: Float,
    val a: Float,
    val t: String,
    val cause: String?,
)
