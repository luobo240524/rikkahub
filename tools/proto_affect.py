#!/usr/bin/env python3
"""情绪合成的原型匹配版(在写 Kotlin 之前的验证)。

旧做法(AffectEngine.emotionsOf)是 if 条件匹配:命中一个输出一个,像查表。
用户 2026-12-06 指出「人本来就是很多种情绪」,所以改成:

  每个情绪一条原型(profile),原型来自 Scherer SEC 的「情绪 × 维度」模式表
  (docs/AFFECT-NUMBERS.md 4.1),每条维度带一个「该情绪是否依赖这项」的权重;
  评价向量与每条原型算加权相似度,**所有情绪同时得到强度**,取 top-3。

为什么权重是必须的:Scherer 的表里大量格子是「开放」(多种评价结果都能产生该情绪)。
「开放」不等于「目标值是 0」——它等于「这项不参与判断」。用权重 0 表示,不是拍一个数。

维度口径与 Appraisal 一致,另外新增 of(other focus):
  of = 事件的主体/受影响者是谁。0 = 主要是我,1 = 主要是对方。
  依据:OCC 里 joy/distress 是「对自已有后果」,happy-for/pity 是「对他人有后果」——
  同情/心疼(compassion)与难过(sadness)在其余 12 维上几乎无法区分,差别就在这一维。

数值口径见 docs/AFFECT-NUMBERS.md;标「无依据」的常数不要当文献值用。
运行:python tools/proto_affect.py
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from sim_affect import Appraisal, State, appraise, clamp  # noqa: E402

# 评价器给不出方向性信息时的「弃权带」:0..1 维映射到 -1..1 后,±0.10 以内当作没表态。
# 这样 op 缺省 0.5(不确定/未知)不会把「不安/害怕」的原型硬顶上去,也不会硬压下去。
NEUTRAL_BAND = 0.10


def _s01(x: float) -> float:
    """0..1 → -1..1,0.5 变 0(中性)。"""
    return clamp(2.0 * float(x) - 1.0, -1.0, 1.0)


def vector(ap: Appraisal) -> dict:
    return {
        "nv": _s01(ap.novelty),
        "pl": clamp(ap.pleasantness, -1, 1),
        "ed": clamp(ap.expectation_discrepancy, -1, 1),
        "gc": clamp(ap.goal_conduciveness, -1, 1),
        "ur": _s01(ap.urgency),
        "op": _s01(ap.outcome_probability),
        "ca": clamp(ap.causal_attribution, -1, 1),
        "ct": _s01(ap.controllability),
        "pw": _s01(ap.power),
        "nc": clamp(ap.norm_consistency, -1, 1),
        "si": _s01(ap.self_involvement),
        "of": _s01(getattr(ap, "other_focus", 0.0)),
    }


class Prototype:
    """一条情绪原型:维度 → (目标值, 权重)。权重 0 的维度不要写进来(Scherer 的「开放」)。

    gate: 必要条件维度。该维度的有向值 v(-1..1)会按 coeff = base + (1-base)·v 乘到强度上。
    只有「心疼」用它:事在不在对方身上,直接决定这份心疼成不成立;评价器没给 of(0.5)时
    不能默认成立。用连续系数而不是 if,of 越低系数越小,不会在阈值处跳变。
    """

    def __init__(self, name: str, zh: str, tendency: str, profile: dict,
                 gate: tuple | None = None):
        self.name = name
        self.zh = zh
        self.tendency = tendency
        self.profile = profile  # dim -> (target, weight)
        self.gate = gate        # (dim, base)

    def __repr__(self) -> str:
        return f"<{self.name}>"


# 原型表。目标值是我按 Scherer 表 4.1 的「高/低/极低/外部/内部」量化到 -1..1 的,
# 权重按该维度在 Scherer 表里是「明确预测」还是「开放」:
#   1.0 = 表里明确写了方向;0.5~0.8 = 表里提了但属于中/高这种程度词;不进表 = 开放。
# 这不是文献给的数值,是**把文献的方向量化**,属「结构有据、数值无依据」——
# 与旧版 if 阈值同类,但好处是每条原型可单独审:改一条只影响这一种情绪。
PROTOTYPES = [
    # ---- 正性 ----
    Prototype("joy", "喜悦", "share", {
        "pl": (0.6, 0.9),     # 不愉悦度低
        "gc": (0.6, 1.0),     # 目标阻碍极低 → 促进高
        "ct": (0.3, 0.4),     # 应对能力中
        "ur": (-0.3, 0.3),
    }),
    Prototype("anticipation", "期待", "explore", {
        "gc": (0.5, 0.8),
        "op": (-0.4, 0.8),    # 结果还没定(EMA:hope = desirability>0 且 likelihood<1)
        "ur": (0.3, 0.6),
        "nv": (0.3, 0.5),
        "pl": (0.2, 0.4),
    }),
    Prototype("attraction", "心动", "approach", {
        "si": (0.5, 0.9),     # 涉及自我价值
        "pl": (0.5, 0.7),
        "nv": (0.4, 0.6),
        "gc": (0.4, 0.5),
        "ur": (0.4, 0.5),
    }),
    Prototype("security", "安心", "attach", {
        "ur": (-0.6, 0.8),    # 不急
        "gc": (0.4, 0.7),
        "pl": (0.4, 0.6),
        "nv": (-0.4, 0.5),    # 熟悉、无新事
        "ct": (0.3, 0.4),
    }),
    Prototype("gratitude", "感激", "attach", {
        "pl": (0.6, 0.8),
        "si": (0.4, 0.7),
        "ct": (-0.2, 0.3),
        "gc": (0.3, 0.5),
    }),
    # ---- 负性 ----
    Prototype("anger", "生气", "confront", {
        "gc": (-0.6, 1.0),    # 目标阻碍高
        "ca": (-0.6, 0.9),    # 外部归因
        "nc": (-0.5, 0.7),    # 不道德性高
        "ct": (0.4, 0.7),     # 应对能力高
        "pw": (0.4, 0.7),
        "ur": (0.5, 0.6),
        "si": (0.3, 0.3),
    }),
    Prototype("grievance", "委屈", "seek_support", {
        "gc": (-0.6, 1.0),
        "ca": (-0.5, 0.8),    # 也是外部归因,但…
        "ct": (-0.5, 0.7),    # …我改变不了
        "pw": (-0.5, 0.7),
        "si": (0.5, 0.8),
        "nc": (0.2, 0.5),     # 我没做错
        "pl": (-0.5, 0.5),
    }),
    Prototype("guilt", "内疚", "repair", {
        "ca": (0.7, 1.0),     # 内部归因
        "nc": (-0.7, 1.0),    # 不道德性极高
        "gc": (-0.4, 0.7),
        "si": (0.5, 0.7),
        "of": (-0.4, 0.5),    # 后果在我
        "pl": (-0.4, 0.4),
    }),
    Prototype("shame", "羞耻", "withdraw", {
        "ca": (0.7, 0.9),
        "nc": (-0.8, 1.0),
        "si": (0.7, 1.0),     # 自我一致性极低 → 自我价值被牵动
        "pw": (-0.6, 0.8),
        "of": (-0.5, 0.6),
        "pl": (-0.5, 0.5),
        "ct": (-0.3, 0.5),
    }),
    Prototype("sadness", "难过", "withdraw", {
        "gc": (-0.6, 1.0),
        "pl": (-0.6, 0.7),
        "op": (0.5, 0.7),     # 已经是事实(EMA:sadness = desirability<0 且 likelihood=1)
        "ct": (-0.5, 0.7),
        "pw": (-0.4, 0.6),
        "si": (0.4, 0.5),
        "of": (-0.3, 0.6),    # 主要是我自己的丧失
        "ur": (-0.3, 0.4),
    }),
    Prototype("loss", "失落", "withdraw", {
        "gc": (-0.7, 1.0),
        "pl": (-0.7, 0.8),
        "op": (0.6, 0.8),     # 已成事实、没有转圜余地
        "ct": (-0.6, 0.8),
        "pw": (-0.5, 0.7),
        "si": (0.7, 0.9),
        "ur": (-0.4, 0.4),
    }),
    Prototype("anxiety", "不安", "avoid", {
        "op": (-0.7, 1.0),    # 结果不确定(EMA:fear 需要 likelihood<1)
        "gc": (-0.4, 0.8),
        "ct": (-0.5, 0.8),
        "pw": (-0.4, 0.7),
        "ur": (0.4, 0.7),
        "nv": (0.3, 0.4),
    }),
    Prototype("fear", "害怕", "avoid", {
        "ur": (0.8, 1.0),     # 迫在眉睫
        "ct": (-0.7, 0.9),
        "pw": (-0.6, 0.8),
        "gc": (-0.6, 0.8),
        "nv": (0.6, 0.7),
        "ca": (-0.6, 0.7),    # 威胁来自外部
        "op": (-0.4, 0.5),
    }),
    Prototype("compassion", "心疼", "seek_support", {
        "of": (0.7, 1.0),     # 事在对方身上(OCC:pity = 对他人不利的后果)
        "pl": (-0.6, 0.8),
        "gc": (-0.4, 0.7),
        "ct": (-0.4, 0.6),
        "pw": (-0.3, 0.5),
        "si": (0.5, 0.7),
    }, gate=("of", 0.5)),
]

# 无聊不用原型:它定义在「目标相关性低」上,不是某个评价组合。
BOREDOM = ("boredom", "无聊", "explore")


def _pairs(vec: dict, proto: Prototype):
    """只在「评价器表了态」的维度上配对。返回 [(w, v, t), ...]。"""
    out = []
    for dim, (t, w) in proto.profile.items():
        v = vec.get(dim, 0.0)
        if abs(v) < NEUTRAL_BAND:
            continue  # 弃权:评价器没给方向性信息,不拿它判情绪
        out.append((w, v, t))
    return out


def cosine(vec: dict, proto: Prototype) -> float:
    num = s_v = s_p = 0.0
    for w, v, t in _pairs(vec, proto):
        num += w * v * t
        s_v += w * v * v
        s_p += w * t * t
    if s_v <= 1e-9 or s_p <= 1e-9:
        return 0.0
    return num / math.sqrt(s_v * s_p)


def manhattan(vec: dict, proto: Prototype) -> float:
    """1 = 完全贴合,0 = 完全相反。加权平均的归一化距离。"""
    num = den = 0.0
    for w, v, t in _pairs(vec, proto):
        num += w * abs(v - t) / 2.0
        den += w
    if den <= 1e-9:
        return 0.0
    return clamp(1.0 - num / den, 0.0, 1.0)


def projection(vec: dict, proto: Prototype) -> float:
    """加权投影(当前采用的口径)。

    score = Σ w·(v · t) / Σ w·|t|

    - 评价与原型同向 → 加分;反向 → **扣分**。扣分是必须的:否则「滚」这种外部归因的
      怒骂会仅凭「规范被违背」这一项给「内疚」攒出高分(实测 0.51,仅次于生气)。
    - 分母是原型自身的加权幅度,所以不同原型可比:投影 / 该原型的满幅。
    - 为什么不用余弦:余弦把「评价向量的长度」除掉,稀疏原型上会饱和——实测 20 条消息
      的 top-3 相似度全在 0.9 以上,连「分手」都被判成恐惧/委屈,没有任何分辨力。
      改这个函数时请重跑 tools/proto_affect.py 对照表,别只看公式好看。
    """
    num = den = 0.0
    for dim, (t, w) in proto.profile.items():
        v = vec.get(dim, 0.0)
        num += w * v * t
        den += w * abs(t)
    if den <= 1e-9:
        return 0.0
    return num / den


METRICS = {"projection": projection, "cosine": cosine, "manhattan": manhattan}


def salience(ap: Appraisal) -> float:
    """这件事对我有多重:相关 + 目标受影响的幅度 + 紧迫。
    权重沿用旧版(无依据,30 天仿真校准过),换算法也保持同一把尺子。"""
    return clamp(0.30 * ap.goal_relevance
                 + 0.40 * abs(ap.goal_conduciveness)
                 + 0.30 * ap.urgency, 0.0, 1.0)


def emotions_of(ap: Appraisal, metric: str = "evidence", top_n: int = 3):
    """返回 [(类别, 强度, 倾向, 相似度)]，按强度降序，最多 top_n 个。"""
    if ap.goal_relevance < 0.25:
        if ap.novelty < 0.20:
            return [(BOREDOM[0], 0.35, BOREDOM[2], 1.0)]
        return []

    fn = METRICS[metric]
    vec = vector(ap)
    sal = salience(ap)
    scored = []
    for p in PROTOTYPES:
        sim = clamp(fn(vec, p), 0.0, 1.0)
        if p.gate is not None:
            dim, base = p.gate
            sim *= clamp(base + (1.0 - base) * vec[dim], 0.0, 1.0)
        scored.append((p, sal * sim, sim))
    scored.sort(key=lambda x: (-x[1], -x[2]))

    out = []
    for p, intensity, sim in scored[:top_n]:
        if intensity <= 0.02:
            continue
        out.append((p.name, intensity, p.tendency, sim))
    return out


LABELS = {
    "joy": "喜悦", "anticipation": "期待", "attraction": "心动", "security": "安心",
    "gratitude": "感激", "anger": "生气", "grievance": "委屈", "guilt": "内疚",
    "shame": "羞耻", "sadness": "难过", "loss": "失落", "anxiety": "不安",
    "fear": "害怕", "compassion": "心疼", "boredom": "无聊",
}

# 20 条消息的期望结论(人工标注,标定用)。写的是「必须命中」的最小要求:
#   ("in", {...})  集合里任一出现在 top-3
#   ("top", {...}) 集合里任一必须是 top-1
#   ("none",)     不该有明显情绪(最高强度 < 0.40)
EXPECT = [
    ("in", {"joy", "gratitude", "security"}),       # 我想你了
    ("none",),                                       # 哦
    ("in", {"anger", "grievance"}),                  # 你怎么这么久才回
    ("top", {"compassion"}),                         # 今天好累 → 心疼
    ("in", {"anger", "grievance", "sadness"}),       # 滚(不能是内疚)
    ("in", {"loss", "sadness", "anxiety"}),          # 我可能要去外地工作
    ("in", {"guilt"}),                               # 对不起
    ("in", {"joy", "gratitude", "attraction"}),      # 你今天穿得真好看
    ("top", {"guilt"}),                              # 我忘了你生日
    ("in", {"anxiety"}),                             # 你是不是生气了(不确定→不安)
    ("none",),                                       # 在忙，晚点说
    ("in", {"guilt", "shame"}),                      # 我做了一件很蠢的事
    ("in", {"gratitude", "joy"}),                    # 谢谢你一直陪着我
    ("in", {"loss", "sadness"}),                     # 我们分手吧(不能是不安)
    ("in", {"joy"}),                                 # 哈哈哈你好搞笑
    ("in", {"grievance", "anger"}),                  # 你怎么又不回我
    ("top", {"compassion"}),                         # 我妈生病了
    ("in", {"anxiety", "sadness", "loss"}),          # 你最近好像不太一样
    ("in", {"gratitude", "joy"}),                    # 我买了你爱吃的
    ("in", {"sadness", "grievance", "loss"}),        # 算了，不说了
]

BANNED = {
    "滚": {"guilt"},
    "我们分手吧": {"anxiety"},
}


def check(msg: str, emos, expect) -> bool:
    names = [e[0] for e in emos]
    ok = True
    if expect[0] == "none":
        ok = not emos or emos[0][1] < 0.40
    elif expect[0] == "top":
        ok = bool(names) and names[0] in expect[1]
    else:
        ok = any(n in expect[1] for n in names)
    if ok and msg in BANNED:
        ok = not (names and names[0] in BANNED[msg])
    return ok


def main():
    from sim_pipeline import CASES, gate

    print(f"{'消息':<16} {'top-3(强度/投影)':<44} {'行为':<12} {'valence'}  结果")
    print("-" * 104)
    state = State()
    passed = 0
    for (msg, kw, _note), expect in zip(CASES, EXPECT):
        ap = Appraisal(
            goal_relevance=kw["gr"], novelty=kw["nv"], pleasantness=kw["pl"],
            expectation_discrepancy=kw.get("ed", 0.0), goal_conduciveness=kw["gc"],
            urgency=kw["ur"], causal_attribution=kw["ca"], controllability=kw["ct"],
            power=kw["pw"], norm_consistency=kw["nc"], self_involvement=kw["si"],
            other_focus=kw.get("of", 0.5), outcome_probability=kw.get("op", 0.5),
        )
        state, _ = appraise(state, ap)
        emos = emotions_of(ap, "projection")
        gate_result = gate(state, [(e[0], e[1], e[2]) for e in emos]) or "不注入"
        if emos:
            detail = " ".join(f"{LABELS[e[0]]}{e[1]:.2f}/{e[3]:.2f}" for e in emos)
        else:
            detail = "(无)"
        ok = check(msg, emos, expect)
        passed += ok
        print(f"{msg:<16} {detail:<44} {gate_result:<12} {state.v:+.2f}  {'OK' if ok else 'FAIL'}")
    print(f"\n期望命中:{passed}/{len(EXPECT)}")


if __name__ == "__main__":
    main()
