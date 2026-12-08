#!/usr/bin/env python3
"""端到端规则层模拟：手工填 13 维评价，跑 AffectEngine + BehaviorGate，看输出合不合理。

注意：这里验证的是**规则层**（评价→情绪→行为），不是模型评价准不准。
评价分是我按"一个合理的人会怎么判"手填的，所以能查出：
  - 规则有没有把情绪判反
  - 行为指令跟情绪对不对得上
  - 有没有明显跑飞（该没情绪的一直有情绪、该短的一直长）

运行：python tools/sim_pipeline.py
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from sim_affect import Appraisal, State, appraise, decay  # noqa: E402

# (消息, 13 维评价, 说明)
# 13 维顺序: gr nv pl ed gc ur op ca ct pw nc si of
CASES = [
    ("我想你了", dict(gr=0.9, nv=0.2, pl=0.6, gc=0.5, ur=0.3, ca=-0.6, ct=0.5, pw=0.5, nc=0.3, si=0.7, of=0.2), "直接表达想念"),
    ("哦", dict(gr=0.2, nv=0.1, pl=-0.1, gc=-0.1, ur=0.1, ca=0.0, ct=0.6, pw=0.6, nc=0.0, si=0.1, of=0.2), "冷淡敷衍"),
    ("你怎么这么久才回", dict(gr=0.85, nv=0.2, pl=-0.5, gc=-0.6, ur=0.6, ca=-0.7, ct=0.6, pw=0.6, nc=-0.3, si=0.7, of=0.1), "抱怨回得慢"),
    ("今天好累", dict(gr=0.7, nv=0.2, pl=-0.5, gc=-0.3, ur=0.4, ca=0.6, ct=0.2, pw=0.2, nc=0.1, si=0.5, of=0.9), "自己累，求安慰"),
    ("滚", dict(gr=0.9, nv=0.5, pl=-0.9, gc=-0.9, ur=0.8, ca=-0.8, ct=0.5, pw=0.5, nc=-0.8, si=0.9, of=0.1), "被骂"),
    ("我可能要去外地工作", dict(gr=0.9, nv=0.7, pl=-0.4, gc=-0.5, ur=0.4, ca=0.2, ct=0.2, pw=0.2, nc=0.0, si=0.8, of=0.7, op=0.4), "不确定的坏消息"),
    ("对不起", dict(gr=0.8, nv=0.1, pl=-0.3, gc=-0.2, ur=0.5, ca=0.7, ct=0.7, pw=0.7, nc=-0.6, si=0.6, of=0.1), "道歉"),
    ("你今天穿得真好看", dict(gr=0.7, nv=0.3, pl=0.8, gc=0.5, ur=0.2, ca=-0.7, ct=0.4, pw=0.5, nc=0.3, si=0.8, of=0.1), "被夸"),
    ("我忘了你生日", dict(gr=0.9, nv=0.1, pl=-0.6, gc=-0.6, ur=0.6, ca=0.7, ct=0.8, pw=0.7, nc=-0.9, si=0.8, of=0.1), "自己犯错"),
    ("你是不是生气了", dict(gr=0.8, nv=0.4, pl=-0.3, gc=-0.2, ur=0.5, ca=-0.3, ct=0.3, pw=0.3, nc=0.0, si=0.6, of=0.3, op=0.3), "试探"),
    ("在忙，晚点说", dict(gr=0.4, nv=0.1, pl=-0.1, gc=-0.2, ur=0.2, ca=-0.5, ct=0.7, pw=0.7, nc=0.0, si=0.2, of=0.4), "推迟"),
    ("我做了一件很蠢的事", dict(gr=0.6, nv=0.3, pl=-0.5, gc=-0.4, ur=0.3, ca=0.8, ct=0.6, pw=0.5, nc=-0.3, si=0.6, of=0.7), "自嘲"),
    ("谢谢你一直陪着我", dict(gr=0.8, nv=0.1, pl=0.8, gc=0.6, ur=0.2, ca=-0.7, ct=0.4, pw=0.6, nc=0.4, si=0.8, of=0.5), "感谢"),
    ("我们分手吧", dict(gr=1.0, nv=0.6, pl=-1.0, gc=-1.0, ur=0.9, ca=-0.5, ct=0.1, pw=0.1, nc=0.0, si=1.0, of=0.3, op=0.75), "分手"),
    ("哈哈哈你好搞笑", dict(gr=0.5, nv=0.4, pl=0.7, gc=0.4, ur=0.2, ca=-0.5, ct=0.6, pw=0.6, nc=0.2, si=0.3, of=0.2), "玩笑"),
    ("你怎么又不回我", dict(gr=0.8, nv=0.1, pl=-0.5, gc=-0.6, ur=0.6, ca=-0.7, ct=0.4, pw=0.4, nc=-0.2, si=0.7, of=0.1), "再次抱怨"),
    ("我妈生病了", dict(gr=0.8, nv=0.3, pl=-0.7, gc=-0.6, ur=0.7, ca=-0.8, ct=0.1, pw=0.1, nc=0.2, si=0.6, of=1.0), "对方家里出事"),
    ("你最近好像不太一样", dict(gr=0.8, nv=0.4, pl=-0.3, gc=-0.3, ur=0.4, ca=-0.2, ct=0.3, pw=0.3, nc=0.0, si=0.7, of=0.4), "对方觉得我变了"),
    ("我买了你爱吃的", dict(gr=0.7, nv=0.3, pl=0.7, gc=0.5, ur=0.3, ca=-0.7, ct=0.5, pw=0.6, nc=0.3, si=0.7, of=0.8), "被惦记"),
    ("算了，不说了", dict(gr=0.8, nv=0.2, pl=-0.5, gc=-0.5, ur=0.4, ca=-0.2, ct=0.2, pw=0.2, nc=0.0, si=0.7), "欲言又止"),
]


def emotion_label(name: str) -> str:
    return {
        "joy": "喜悦", "anticipation": "期待", "attraction": "心动", "security": "安心",
        "gratitude": "感激", "anger": "生气", "grievance": "委屈", "guilt": "内疚",
        "shame": "羞耻", "sadness": "难过", "loss": "失落", "anxiety": "不安",
        "fear": "害怕", "compassion": "心疼", "boredom": "无聊",
    }.get(name, name)


def tendency_label(name: str) -> str:
    return {
        "explore": "探索", "share": "分享", "approach": "接近", "attach": "依附",
        "comfort": "照料", "seek_support": "求助", "confront": "对抗", "avoid": "回避",
        "withdraw": "退缩", "repair": "修复",
    }.get(name, name)


# 与 Kotlin BehaviorGate 同口径
TENDENCY_BEHAVIOR = {
    "withdraw": ("短", False, "不想多说"),
    "avoid": ("短", False, "想躲"),
    "confront": ("短", True, "心里堵"),
    "seek_support": ("正常", True, "想被安慰"),
    "repair": ("正常", True, "想把话说开"),
    "attach": ("长", True, "想多待"),
    "comfort": ("长", True, "心疼，想多问一句"),
    "approach": ("长", True, "想靠近"),
    "share": ("长", False, "想分享"),
    "explore": ("正常", True, "好奇"),
}


def gate(state: State, emotions):
    if not emotions:
        return None
    strongest = max(emotions, key=lambda e: e[1])
    # 与 BehaviorGate 同口径(2026-12-06 随情绪合成口径一起重标定:0.55→0.36,缓冲带 0.15→0.10)
    threshold = min(0.55, max(0.22, 0.36 + 0.20 * state.m))
    if strongest[1] < threshold:
        return None
    name, intensity, tendency = strongest
    brevity, follow, _ = TENDENCY_BEHAVIOR.get(tendency, ("正常", False, ""))
    if intensity < threshold + 0.10 and brevity == "短":
        brevity = "正常"
    return f"{brevity}·{'追问' if follow else '不追问'}"


def main():
    state = State()
    print(f"{'消息':<16} {'情绪':<8} {'强度':<6} {'倾向':<6} {'行为':<12} {'valence':<8}")
    print("-" * 78)
    problems = []
    for msg, kw, note in CASES:
        ap = Appraisal(
            goal_relevance=kw["gr"], novelty=kw["nv"], pleasantness=kw["pl"],
            expectation_discrepancy=kw.get("ed", 0.0), goal_conduciveness=kw["gc"],
            urgency=kw["ur"], causal_attribution=kw["ca"], controllability=kw["ct"],
            power=kw["pw"], norm_consistency=kw["nc"], self_involvement=kw["si"],
            other_focus=kw.get("of", 0.5), outcome_probability=kw.get("op", 0.5),
        )
        state, emos = appraise(state, ap)
        gate_result = gate(state, emos) or "不注入"
        if emos:
            e = max(emos, key=lambda x: x[1])
            label = f"{emotion_label(e[0])}/{tendency_label(e[2])}"
            row = f"{msg:<16} {label:<14} {e[1]:.2f}  {'':<4} {gate_result:<12} {state.v:+.2f}"
        else:
            row = f"{msg:<16} {'(无)':<14} {'-':<6} {'':<4} {gate_result:<12} {state.v:+.2f}"
        print(row)

        # 明显问题检查
        if note in ("分手", "被骂") and not emos:
            problems.append(f"{msg}: 强负事件却没产生情绪")
        if note == "冷淡敷衍" and emos:
            problems.append(f"{msg}: 冷淡敷衍不该有明显情绪，实际 {emos[0][0]}")
        if note in ("直接表达想念", "被夸", "感谢", "被惦记") and emos and state.v < 0:
            problems.append(f"{msg}: 正性事件却把效价拉负")
        # 连续聊天里每一轮都强烈负向，说明没有回归
        if note == "再次抱怨" and state.v < -0.8:
            problems.append(f"{msg}: 效价被打到 {state.v:.2f}，可能过载")

    print()
    if problems:
        print("发现的问题：")
        for p in problems:
            print("  - " + p)
    else:
        print("没有明显问题。")

    # 长时间静默后的回归
    calm = decay(state, 24 * 60)
    print(f"\n24 小时后（无新事件）：valence={calm.v:+.2f} arousal={calm.a:.2f} mood={calm.m:+.2f}")


if __name__ == "__main__":
    main()
