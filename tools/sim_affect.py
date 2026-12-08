#!/usr/bin/env python3
"""情感-动机层离线仿真（M0 数值校准）。

目的：在写 Kotlin 之前，先用同一套公式跑 30 天事件流，确认三件事：
  1) PAD / mood 不会长期贴在上下限；
  2) 事件的情绪增量尺度合理（一次事件不该打满）；
  3) 去掉事件后能自然回到 baseline（不会"记仇一辈子"）。

公式与将来的 AffectEngine.kt 保持一致，改这里必须同步改那边。
运行：python tools/sim_affect.py
"""

import math
import random
from dataclasses import dataclass, field

# ---------------- 状态 ----------------

# 衰减时间常数（分钟）
AROUSAL_TAU = 75.0          # 唤醒回落常数：20 分钟太快，两次事件之间直接归零
BASE_AROUSAL = 0.12         # 静息唤醒基线（不为 0，人醒着就有底噪）
VALENCE_HALF_LIFE = 150.0   # 情绪尖峰 2.5h 半衰
MOOD_HALF_LIFE = 480.0      # 心境 8h 半衰
DOMINANCE_HALF_LIFE = 300.0


@dataclass
class State:
    v: float = 0.0          # 核心效价 -1..1
    a: float = 0.0          # 唤醒 0..1
    d: float = 0.0          # 支配感 -1..1
    m: float = 0.0          # 心境 -1..1
    b: float = 0.0          # 气质基线 -1..1（周-月尺度，本仿真固定）


@dataclass
class Appraisal:
    """Scherer SEC 裁剪到 12 维。"""
    goal_relevance: float = 0.0            # 0..1
    novelty: float = 0.0                   # 0..1
    pleasantness: float = 0.0              # -1..1 事件本身的愉悦度
    expectation_discrepancy: float = 0.0   # -1..1 比预期差为负
    goal_conduciveness: float = 0.0        # -1..1 促进/阻碍目标
    urgency: float = 0.0                   # 0..1
    outcome_probability: float = 0.5       # 0..1 确定性
    causal_attribution: float = 0.0        # -1 他人所致 .. +1 自己所致
    controllability: float = 0.5           # 0..1
    power: float = 0.5                     # 0..1 资源/能力
    norm_consistency: float = 0.0          # -1 违背标准 .. +1 符合
    self_involvement: float = 0.0          # 0..1 涉及自我价值
    other_focus: float = 0.5               # 0..1 事件主体/受影响者:0 我 .. 1 对方
                                           # (OCC:对自已有后果 vs 对他人有后果)


def decay(s: State, dt_min: float) -> State:
    if dt_min <= 0:
        return s
    a = BASE_AROUSAL + (s.a - BASE_AROUSAL) * math.exp(-dt_min / AROUSAL_TAU)
    m2 = s.b + (s.m - s.b) * (0.5 ** (dt_min / MOOD_HALF_LIFE))
    v = m2 + (s.v - m2) * (0.5 ** (dt_min / VALENCE_HALF_LIFE))
    d = s.d * (0.5 ** (dt_min / DOMINANCE_HALF_LIFE))
    return State(clamp(v, -1, 1), clamp(a, 0, 1), clamp(d, -1, 1), clamp(m2, -1, 1), s.b)


def clamp(x, lo, hi):
    return max(lo, min(hi, x))


def appraise(s: State, ap: Appraisal) -> tuple[State, list[tuple[str, float, str]]]:
    """评价 → PAD 增量 + 情绪事件列表 (类别, 强度, 行动倾向)。"""
    # 显著性门限：和目标几乎无关的事不该推动状态（0.15 以下压到 0，0.40 以上保持）
    r_raw = clamp(ap.goal_relevance, 0, 1)
    t = clamp((r_raw - 0.15) / 0.25, 0, 1)
    r = r_raw * (t * t * (3 - 2 * t))

    # 效价：目标促进 55% + 内在愉悦 25% + 期望偏差 20%
    dv = r * (0.55 * ap.goal_conduciveness + 0.25 * ap.pleasantness
              + 0.20 * ap.expectation_discrepancy)

    # 唤醒：紧迫（不可控时更高）+ 情绪强度 + 新颖性
    urgency_boost = ap.urgency * (0.6 + 0.4 * (1 - ap.controllability))
    da = r * (0.40 * urgency_boost + 0.25 * min(1.0, abs(dv) * 3.0) + 0.15 * ap.novelty)

    # 支配感：可控 + 有资源 + 自我提升 - 规范违背
    # 关键：日常闲聊不该持续抬高掌控感，用目标一致性强度做门控（显著性）
    sig = 0.25 + 0.75 * min(1.0, abs(ap.goal_conduciveness))
    norm_penalty = 0.25 * max(0.0, -ap.norm_consistency)
    dd = r * sig * (0.25 * ap.controllability + 0.18 * ap.power
                    + 0.10 * ap.self_involvement * sign(ap.goal_conduciveness)
                    - norm_penalty)

    # 软饱和：越接近边界，同样的事件推进越少（人不会"越来越开心"到打满）
    def sat(cur: float, delta: float, lo: float, hi: float) -> float:
        d = clamp(delta, -0.85, 0.85)       # 单次事件幅度封顶
        room = max(0.15, 1.0 - abs(cur))
        return clamp(cur + d * room, lo, hi)

    s2 = State(sat(s.v, dv, -1, 1), sat(s.a, da, 0, 1),
               clamp(s.d + dd, -0.9, 0.9), clamp(s.m + dv * 0.22, -1, 1), s.b)

    return s2, emotions(ap, s2)


def sign(x: float) -> float:
    return 1.0 if x > 0 else (-1.0 if x < 0 else 0.0)


def emotions(ap: Appraisal, s: State) -> list[tuple[str, float, str]]:
    """可并存：一个事件能同时产生 anger 和 grievance。"""
    r = ap.goal_relevance
    if r < 0.25:
        if ap.novelty < 0.20:
            return [("boredom", 0.35, "explore")]
        return []

    intensity = clamp(0.30 * r + 0.40 * abs(ap.goal_conduciveness) + 0.30 * ap.urgency, 0, 1)
    out = []

    if ap.goal_conduciveness > 0.25:
        if ap.urgency > 0.55:
            out.append(("anticipation", intensity, "explore"))
        elif ap.self_involvement > 0.55 and ap.pleasantness > 0.35:
            out.append(("attraction", intensity, "approach"))
        elif ap.pleasantness > 0.55 and ap.self_involvement < 0.30:
            out.append(("joy", intensity, "share"))
        else:
            out.append(("joy", intensity * 0.85, "share"))

    if ap.goal_conduciveness < -0.25 or ap.norm_consistency < -0.30:
        if ap.causal_attribution < -0.30:
            if ap.controllability > 0.50 and ap.power > 0.45:
                out.append(("anger", intensity, "confront"))
            if ap.self_involvement > 0.40:
                out.append(("grievance", intensity * 0.8, "seek_support"))
        elif ap.causal_attribution > 0.30:
            out.append(("guilt", intensity, "repair"))
        else:
            out.append(("sadness", intensity, "withdraw"))

        if ap.power < 0.30 and ap.urgency > 0.55:
            out.append(("anxiety", intensity, "avoid"))

    if ap.goal_conduciveness > 0.20 and ap.self_involvement > 0.60 and ap.pleasantness > 0.50:
        out.append(("security", intensity * 0.7, "attach"))

    return out


# ---------------- 30 天事件流 ----------------

def day_events(day: int, rng: random.Random) -> list[tuple[float, Appraisal]]:
    """返回 [(当天第几分钟, 评价)]。工作日与周末节奏不同。"""
    ev = []
    weekend = day % 7 in (5, 6)

    # 早晚两次常规聊天
    ev.append((8 * 60 + 20 + rng.randint(-20, 20), Appraisal(
        goal_relevance=0.6, novelty=0.3, pleasantness=0.4,
        goal_conduciveness=0.35, urgency=0.2, controllability=0.8,
        power=0.7, norm_consistency=0.3, self_involvement=0.2)))

    ev.append((21 * 60 + rng.randint(-60, 60), Appraisal(
        goal_relevance=0.7, novelty=0.5, pleasantness=0.5,
        goal_conduciveness=0.45, urgency=0.3, controllability=0.7,
        power=0.6, norm_consistency=0.2, self_involvement=0.4)))

    # 白天的分享（周末更多）
    for _ in range(rng.randint(1, 4) + (2 if weekend else 0)):
        ev.append((rng.randint(9 * 60, 20 * 60), Appraisal(
            goal_relevance=0.5, novelty=0.6, pleasantness=0.45,
            goal_conduciveness=0.30, urgency=0.15, controllability=0.8,
            power=0.6, norm_consistency=0.2, self_involvement=0.25)))

    # 偶发：被冷落 / 小争执 / 和解 / 被夸 / 对方有难处
    if rng.random() < 0.22:
        ev.append((rng.randint(10 * 60, 22 * 60), Appraisal(
            goal_relevance=0.75, novelty=0.2, pleasantness=-0.5,
            goal_conduciveness=-0.5, urgency=0.4, controllability=0.3,
            causal_attribution=-0.70,  # 对方没回，不是我造成的
            power=0.35, norm_consistency=-0.2, self_involvement=0.6)))
    if rng.random() < 0.14:
        ev.append((rng.randint(10 * 60, 22 * 60), Appraisal(
            goal_relevance=0.85, novelty=0.4, pleasantness=-0.7,
            goal_conduciveness=-0.7, urgency=0.8, controllability=0.6,
            causal_attribution=-0.50,  # 双方都有责任 → anger 与 grievance 并存
            power=0.6, norm_consistency=-0.5, self_involvement=0.8)))
        ev.append((rng.randint(10 * 60, 23 * 60) + 45, Appraisal(
            goal_relevance=0.85, novelty=0.3, pleasantness=0.6,
            goal_conduciveness=0.6, urgency=0.5, controllability=0.7,
            causal_attribution=0.2,
            power=0.7, norm_consistency=0.4, self_involvement=0.5)))
    if rng.random() < 0.15:  # 被夸 / 被记得
        ev.append((rng.randint(12 * 60, 22 * 60), Appraisal(
            goal_relevance=0.7, novelty=0.3, pleasantness=0.7,
            goal_conduciveness=0.55, urgency=0.3, controllability=0.4,
            causal_attribution=-0.6, power=0.5,
            norm_consistency=0.5, self_involvement=0.8)))
    if rng.random() < 0.08:  # 对方有难处，自己帮不上
        ev.append((rng.randint(12 * 60, 23 * 60), Appraisal(
            goal_relevance=0.8, novelty=0.3, pleasantness=-0.6,
            goal_conduciveness=-0.6, urgency=0.7, controllability=0.15,
            causal_attribution=-0.8, power=0.15,
            norm_consistency=0.2, self_involvement=0.5)))

    ev.sort(key=lambda x: x[0])
    return ev


def run(days: int = 30, seed: int = 7) -> dict:
    rng = random.Random(seed)
    s = State()
    dt_min = 10.0
    samples = []
    cats = {}
    max_gap = 0.0

    clock = 0.0
    for day in range(days):
        events = day_events(day, rng)
        cursor = 0.0
        for at, ap in events:
            # 推进到事件时刻
            while cursor + dt_min <= at:
                s = decay(s, dt_min)
                samples.append((s, clock))
                clock += dt_min
                cursor += dt_min
            s, emos = appraise(s, ap)
            for name, inten, tend in emos:
                cats[name] = cats.get(name, 0) + 1
            samples.append((s, clock))
            clock += dt_min
            cursor += dt_min
        # 睡过当晚到次日
        while cursor < 24 * 60:
            s = decay(s, dt_min)
            samples.append((s, clock))
            clock += dt_min
            cursor += dt_min

    vs = [x.v for x, _ in samples]
    ms = [x.m for x, _ in samples]
    as_ = [x.a for x, _ in samples]
    ds = [x.d for x, _ in samples]

    def stats(xs):
        return (sum(xs) / len(xs), min(xs), max(xs))

    # 连续贴边（≥0.95 或 ≤-0.95）的样本比例，判断是否长期钉死
    pinned = sum(1 for v in vs if abs(v) > 0.95) / len(vs)

    return {
        "n": len(samples),
        "valence": stats(vs),
        "mood": stats(ms),
        "arousal": stats(as_),
        "dominance": stats(ds),
        "pinned_ratio": pinned,
        "cats": dict(sorted(cats.items(), key=lambda kv: -kv[1])),
        "final": s,
    }


def recovery_trace() -> list[tuple[int, float, float]]:
    """一次负性事件后，情绪多久回到基线（分钟）。"""
    s = State()
    s, _ = appraise(s, Appraisal(goal_relevance=0.85, novelty=0.4, pleasantness=-0.7,
                                 goal_conduciveness=-0.7, urgency=0.8,
                                 controllability=0.5, power=0.5,
                                 norm_consistency=-0.4, self_involvement=0.8))
    out = [(0, s.v, s.a)]
    for i in range(1, 25):
        s = decay(s, 30)
        out.append((i * 30, s.v, s.a))
    return out


if __name__ == "__main__":
    for seed in (7, 11, 23):
        r = run(days=30, seed=seed)
        print(f"=== seed {seed}  samples={r['n']}  pinned={r['pinned_ratio']:.3%}")
        print("  valence  mean/min/max = %.2f / %.2f / %.2f" % r["valence"])
        print("  mood     mean/min/max = %.2f / %.2f / %.2f" % r["mood"])
        print("  arousal  mean/min/max = %.2f / %.2f / %.2f" % r["arousal"])
        print("  domin    mean/min/max = %.2f / %.2f / %.2f" % r["dominance"])
        print("  emotions:", r["cats"])
        print()

    print("=== 负性事件后恢复曲线（分钟, valence, arousal）")
    for t, v, a in recovery_trace():
        print(f"  {t:5d}  v={v:+.2f}  a={a:.2f}")
