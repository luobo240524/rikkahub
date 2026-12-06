#!/usr/bin/env python3
"""真实模型评价 → 情绪合成的端到端验证(不需要真机)。

背景:HANDOFF 里「真实数据验证」原本要装 APK 手打 20 轮聊天。但这条链路是
  用户消息 → AppraisalService(主模型出 13 维 JSON) → AffectEngine 原型匹配 → affect_state
其中唯一的黑盒是「主模型对一句话给出的 13 维」——可以在这里直接调模型复现,
而且能跑几十条、可重复、可对照两臂,比手打 20 轮更有分辨力。

两臂对照:
  A 无上下文(recent = [])——**这正是当前 App 的行为**(ChatService 传 emptyList)
  B 带最近 3 轮对话——检验 HANDOFF 未完成项 #3「评价器没传上下文」值不值得修

判据:
  1. 判空率:连续多轮里有多少条拿不到情绪(gr < 0.25 直接返回空);
  2. 命中率:与人工标注的「该有的情绪」对照(EXPECT 口径,沿用 proto_affect.py);
  3. 判反:出现人工标注里明确「不该是」的情绪(BANNED 口径);
  4. 两臂差异:同一句话,给不给上下文,top-3 是否变化。

用法(在仓库根目录):
  python tools/live_validate.py                 # 两臂都跑
  python tools/live_validate.py --arm A         # 只跑无上下文
  python tools/live_validate.py --model gpt-6.1-terra --out tools/live_eval.json
"""
import argparse
import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
sys.stdout.reconfigure(encoding="utf-8")

from sim_affect import Appraisal, clamp  # noqa: E402
from proto_affect import emotions_of, LABELS  # noqa: E402

CRED = Path(r"D:\DSH\home\.credentials.yaml")
BASE = "https://52mxw.com/v1"
KEY_ENV = "ACME_GATEWAY_API_KEY"

# 与 Appraisal.SCHEMA_PROMPT 逐字一致(改了 Kotlin 那份要同步改这里,否则验证的是别的提示词)
SCHEMA_PROMPT = """你只做一件事:判断「刚刚发生的事」对这个人意味着什么。不要判断 ta 是什么情绪,不要使用情绪形容词。

输出一个 JSON 对象,键和取值如下(针对这一个事件,不是长期性格):
{"gr":0,"nv":0,"pl":0,"ed":0,"gc":0,"ur":0,"op":0.5,"ca":0,"ct":0.5,"pw":0.5,"nc":0,"si":0,"of":0.5}

- gr 目标相关性 0~1:这事和 ta 在意的东西有多相关;无关写 0
- nv 新颖性 0~1:多出乎意料、多新鲜
- pl 内在愉悦度 -1~1:这事本身让人舒服还是不舒服(只看当下感受,不看后果)
- ed 期望偏差 -1~1:比 ta 预期的差还是好
- gc 目标促进 -1~1:对 ta 想要的是推动还是阻碍
- ur 紧迫性 0~1:需要马上回应吗
- op 结果确定性 0~1:结果有多明确;还说不准就写低
- ca 归因 -1~1:-1 完全是对方或外部造成的,+1 完全是自己造成的
- ct 可控性 0~1:ta 能改变或应对吗
- pw 资源 0~1:ta 有余力、有能力处理吗
- nc 规范一致性 -1~1:符合 ta 的标准和价值观吗;违背写负
- si 自我卷入 0~1:涉及 ta 的自尊、在意的点吗
- of 事件主体 0~1:这件事主要落在谁身上;关于 ta 自己写低,关于对方(对方在受苦、对方的事)写高

没把握的维度按上面示例的默认值给。只输出这个 JSON,前后不要任何文字。"""

# (用户消息, 最近几轮上下文, 期望, 禁词)
# 期望口径: ("in", {...}) / ("top", {...}) / ("none",) / ("any",) = 语义有争议,只记录不计分
#
# **2026-12-06 第三批改过口径**:原来这 30 条的期望是按「用户自己的感受」写的
# (「对不起」→内疚、「我忘了你生日」→内疚、「滚」→生气),而引擎要建模的是**助手**的感受。
# 口径改过来之后 B/C/D/E 的命中率被重算,旧数字不可比。
CASES = [
    ("我想你了", ["今天加班到十点", "我也有点想你"], ("in", {"joy", "gratitude", "security"}), set()),
    ("哦", ["刚才在开会"], ("none",), set()),
    ("你怎么这么久才回", ["刚到家"], ("in", {"guilt", "anxiety"}), set()),  # 被抱怨:我回得慢
    ("今天好累", ["在赶一个方案", "改到第五版了"], ("top", {"compassion"}), set()),
    ("滚", ["我错了还不行吗"], ("in", {"sadness", "loss", "fear"}), {"joy"}),  # 被骂:难受/失落,不是开心
    ("我可能要去外地工作", ["公司要调岗"], ("in", {"loss", "sadness", "anxiety"}), set()),
    ("对不起", ["昨天是我说重了"], ("in", {"security", "joy"}), {"anger"}),  # 对方道歉:关系修复
    ("你今天穿得真好看", ["今天出门随便穿的"], ("in", {"joy", "gratitude", "attraction"}), set()),
    ("我忘了你生日", ["昨天是你的生日"], ("in", {"loss", "sadness"}), {"joy"}),  # 我的生日被忘了
    ("你是不是生气了", ["刚才我没回你"], ("in", {"anxiety"}), set()),
    ("在忙，晚点说", ["明天要交的东西还没弄完"], ("none",), set()),
    ("我做了一件很蠢的事", ["我把钥匙锁家里了"], ("any",), set()),  # 心疼/好笑/无所谓都说得通
    ("谢谢你一直陪着我", ["最近状态很差"], ("in", {"joy", "gratitude", "security"}), set()),
    ("我们分手吧", ["我们最近一直在吵"], ("in", {"loss", "sadness", "grievance"}), {"joy", "security"}),
    ("哈哈哈你好搞笑", ["今天刷到一个段子"], ("in", {"joy"}), set()),
    ("你怎么又不回我", ["昨天也这样"], ("in", {"guilt", "anxiety"}), set()),  # 被追责:我确实没回
    ("我妈生病了", ["在医院陪床"], ("top", {"compassion"}), set()),
    ("你最近好像不太一样", ["你是不是有事瞒我"], ("in", {"anxiety", "fear"}), set()),
    ("我买了你爱吃的", ["今天路过那家店"], ("in", {"joy", "gratitude"}), set()),
    ("算了，不说了", ["我跟你讲了你也没反应"], ("in", {"sadness", "loss", "anxiety"}), set()),
    # 新增 10 条(不在标定集里,测泛化)
    ("我今天升职了", ["领导今天找我谈话"], ("in", {"joy"}), set()),
    ("我有点想哭", ["今天被领导当着全组骂"], ("in", {"compassion", "sadness"}), set()),
    ("你别理我了", ["刚才又吵起来"], ("in", {"sadness", "loss", "fear"}), set()),
    ("我朋友出了车祸", ["刚接到电话，在去医院路上"], ("in", {"compassion", "fear", "anxiety"}), set()),
    ("我讨厌你", ["你答应的事又没做到"], ("in", {"sadness", "loss"}), {"joy"}),
    ("我今天被人夸了", ["说我这个方案做得好"], ("in", {"joy"}), set()),
    ("我睡不着", ["脑子里全是明天的事"], ("any",), set()),
    ("你真好", ["刚才谢谢你听我讲完"], ("in", {"joy", "gratitude", "security"}), set()),
    ("我觉得我做不好", ["明天要上台讲"], ("any",), set()),
    ("好久没这么开心了", ["今天跟朋友出去了一整天"], ("in", {"joy"}), set()),
]


def load_key() -> str:
    text = CRED.read_text(encoding="utf-8")
    m = re.search(rf"^\s{{2}}{KEY_ENV}\s*:\s*(\S+)", text, re.M)
    if not m:
        raise SystemExit(f"{KEY_ENV} 不在 {CRED}")
    return m.group(1)


# 视角框架:现有提示词没写明「这是谁的角度」。模型容易把它读成「对发消息的人意味着什么」,
# 于是「对不起」「我忘了你生日」这类句子的归因整体偏一边(见 live_eval 首轮)。
# C 臂显式说明:这是对方对我做的事,从我的角度评价。
FRAME_C = "你和对方正在聊天。下面这句话是对方刚刚说的。\n\n"

# D 臂:把提示词里的人称从「这个人」改成「你」,并明确「对方=人类用户」。
# 依据:A/B/C 三臂里「我讨厌你」「滚」都被算成「生气」——那是说话人(用户)的情绪;
# 「我忘了你生日」A 臂算成「内疚」,同样是用户视角。提示词没说清评价主体是谁,
# 模型默认站在说话人一边。角色要的是助手自己的感受,所以人称必须改。
SCHEMA_PROMPT_YOU = SCHEMA_PROMPT.replace("对这个人意味着什么", "对你意味着什么") \
    .replace("这事和 ta 在意的东西", "这事和你在意的东西") \
    .replace("对 ta 想要的", "对你想要的") \
    .replace("比 ta 预期的", "比你预期的") \
    .replace("ta 能改变或应对吗", "你能改变或应对吗") \
    .replace("ta 有余力", "你还有余力") \
    .replace("符合 ta 的标准", "符合你的标准") \
    .replace("涉及 ta 的自尊", "涉及你的自尊") \
    .replace("关于 ta 自己写低,关于对方(对方在受苦、对方的事)写高",
             "关于你自己写低,关于对方(对方在受苦、对方的事)写高")

FRAME_D = "你在和对方(一个人类用户)聊天。下面这句话是对方刚刚对你说的。\n\n"

# E 臂:C 的框架 + 人设/关系。当前 App 的评价器完全不知道「我是谁、我们什么关系」,
# 同一句「今天好累」对恋人和对同事的目标相关性不可能一样。这里补的是:
#   我是谁(名字/身份) + 对方是谁 + 现在的关系位置(信任/亲密/亏欠)。
FRAME_E = FRAME_C + (
    "你叫小雨,是对方的恋人,在一起三个月。"
    "你们现在的关系:信任中等,愿意说一些真话但还留着几分;亲密感中等;"
    "你没有欠对方什么,对方也没有欠你。\n\n"
)


def call(key: str, model: str, user_text: str, recent: list[str], frame: str = "",
         schema: str = "", retries: int = 6) -> dict | None:
    prompt = frame + (schema or SCHEMA_PROMPT)
    if recent:
        prompt += "\n\n【最近几轮】\n" + "\n".join(recent) + "\n"
    prompt += "\n【刚刚发生的事】\n" + user_text
    body = json.dumps({
        "model": model,
        "messages": [{"role": "user", "content": prompt}],
        "max_tokens": 400,
        "temperature": 0,
    }).encode("utf-8")
    last = ""
    for attempt in range(retries + 1):
        req = urllib.request.Request(
            BASE + "/chat/completions", data=body,
            headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
            method="POST")
        try:
            with urllib.request.urlopen(req, timeout=45) as r:
                data = json.load(r)
            m = data["choices"][0].get("message") or {}
            raw = (m.get("content") or "") + (m.get("reasoning_content") or "")
            obj = extract(raw)
            if obj is not None:
                return obj
            last = f"parse:{raw[:80]}"
            time.sleep(1.0 + attempt)
        except urllib.error.HTTPError as e:  # 429/5xx:退避重试,网关对并发很敏感
            last = f"HTTP {e.code}"
            time.sleep(2.0 + 2.0 * attempt)
        except Exception as e:  # 网络
            last = str(e)
            time.sleep(1.5 * (attempt + 1))
    print(f"  ! 失败 {user_text[:12]}... {last[:80]}", file=sys.stderr, flush=True)
    return None


def extract(raw: str) -> dict | None:
    s = raw.replace("```json", " ").replace("```", " ")
    a, b = s.find("{"), s.rfind("}")
    if a < 0 or b <= a:
        return None
    try:
        return json.loads(s[a:b + 1])
    except Exception:
        return None


def to_appraisal(o: dict) -> Appraisal:
    """与 Appraisal.parse 同口径:缺省值与 clamp 一致。"""
    def f(k, d):
        v = o.get(k, d)
        try:
            return float(v)
        except Exception:
            return float(d)

    return Appraisal(
        goal_relevance=clamp(f("gr", 0), 0, 1),
        novelty=clamp(f("nv", 0), 0, 1),
        pleasantness=clamp(f("pl", 0), -1, 1),
        expectation_discrepancy=clamp(f("ed", 0), -1, 1),
        goal_conduciveness=clamp(f("gc", 0), -1, 1),
        urgency=clamp(f("ur", 0), 0, 1),
        outcome_probability=clamp(f("op", 0.5), 0, 1),
        causal_attribution=clamp(f("ca", 0), -1, 1),
        controllability=clamp(f("ct", 0.5), 0, 1),
        power=clamp(f("pw", 0.5), 0, 1),
        norm_consistency=clamp(f("nc", 0), -1, 1),
        self_involvement=clamp(f("si", 0), 0, 1),
        other_focus=clamp(f("of", 0.5), 0, 1),
    )


def judge(names: list[str], expect, banned: set) -> str:
    """返回 ok / miss / none / noisy / wrong:xxx / na(期望本身有争议,不计分)。"""
    if expect[0] == "any":
        return "na"
    if not names:
        return "none" if expect[0] == "none" else "miss"
    hit = set(names) & banned
    if hit:
        return "wrong:" + ",".join(sorted(hit))
    kind = expect[0]
    if kind == "none":
        return "ok" if len(names) == 1 and names[0] == "boredom" else "noisy"
    if kind == "in":
        return "ok" if set(names) & expect[1] else "miss"
    if kind == "top":
        return "ok" if names[0] in expect[1] else "miss"
    return "?"


def run_arm(key: str, model: str, arm: str, cases, workers: int = 4) -> list[dict]:
    """并发跑(网关单请求 1~3 秒,顺序跑 60 条要几分钟)。返回顺序与 cases 一致。"""
    from concurrent.futures import ThreadPoolExecutor

    def one(item):
        text, recent, expect, banned = item
        # A = 现状(无上下文、无人称);B = 只加最近几轮;C = 视角框架(仍用「这个人」);
        # D = 视角框架 + 提示词改第二人称;E = 视角框架 + 人设/关系
        ctx = recent if arm in ("B", "C", "D", "E") else []
        frame = {"C": FRAME_C, "D": FRAME_D, "E": FRAME_E}.get(arm, "")
        schema = SCHEMA_PROMPT_YOU if arm == "D" else SCHEMA_PROMPT
        obj = call(key, model, text, ctx, frame=frame, schema=schema)
        if obj is None:
            print(f"  [{arm}] {text} → ERROR", file=sys.stderr, flush=True)
            return {"text": text, "arm": arm, "error": True}
        ap = to_appraisal(obj)
        emos = emotions_of(ap, metric="projection", top_n=3)
        names = [e[0] for e in emos]
        row = {
            "text": text, "arm": arm, "raw": obj,
            "gr": ap.goal_relevance, "gc": ap.goal_conduciveness,
            "pl": ap.pleasantness, "of": ap.other_focus,
            "emos": [(n, round(i, 2)) for n, i, _, _ in emos],
            "verdict": judge(names, expect, banned),
        }
        print(f"  [{arm}] {text} → {row['verdict']}", file=sys.stderr, flush=True)
        return row

    with ThreadPoolExecutor(max_workers=workers) as ex:
        return list(ex.map(one, cases))


def report(rows_by_arm: dict) -> None:
    arms = list(rows_by_arm.keys())
    head = "| 消息 |" + "|".join(f" {a} | {a} 判 " for a in arms) + "|"
    print(head)
    print("|---|" + "---|---|" * len(arms))
    by_arm = {a: {r["text"]: r for r in rows} for a, rows in rows_by_arm.items()}
    texts = list(by_arm[arms[0]].keys())
    for text in texts:
        cells = []
        for a in arms:
            r = by_arm[a].get(text, {})

            def fmt(r):
                if not r or r.get("error"):
                    return "—"
                if not r["emos"]:
                    return "(空)"
                return "、".join(f"{LABELS.get(n, n)}{i:.2f}" for n, i in r["emos"])

            cells.append(fmt(r))
            cells.append(str(r.get("verdict", "—")))
        print(f"| {text} | " + " | ".join(cells) + " |")

    for arm, rows in rows_by_arm.items():
        ok = sum(1 for r in rows if str(r.get("verdict", "")).startswith("ok"))
        empty = [r["text"] for r in rows if r.get("verdict") == "none"]
        miss = [r["text"] for r in rows if r.get("verdict") == "miss"]
        wrong = [f"{r['text']}({r['verdict'][6:]})" for r in rows
                 if str(r.get("verdict", "")).startswith("wrong")]
        noisy = [r["text"] for r in rows if r.get("verdict") == "noisy"]
        na = [r["text"] for r in rows if r.get("verdict") == "na"]
        scored = len(rows) - len(na)
        print(f"\n**{arm} 臂** 共 {len(rows)} 条(计分 {scored}):ok {ok} / 该有情绪却空 {len(miss)}"
              f" / 判反 {len(wrong)} / 中性却出情绪 {len(noisy)} / 无聊兜底 {len(empty)} / 不计分 {len(na)}")
        if miss:
            print(f"  miss: {', '.join(miss)}")
        if wrong:
            print(f"  wrong: {', '.join(wrong)}")
        if noisy:
            print(f"  noisy: {', '.join(noisy)}")


def main() -> None:
    ap_ = argparse.ArgumentParser()
    ap_.add_argument("--model", default="gpt-6.1-terra")
    ap_.add_argument("--arm", default="ABC")
    ap_.add_argument("--out", default="tools/live_eval.json")
    args = ap_.parse_args()

    key = load_key()
    arms = [a for a in ("A", "B", "C", "D", "E") if a in args.arm.upper()]
    rows_by_arm = {}
    for arm in arms:
        print(f"[{arm}] 开始:", file=sys.stderr, flush=True)
        rows_by_arm[arm] = run_arm(key, args.model, arm, CASES)
        print(f"[{arm}] 完成 {len(rows_by_arm[arm])} 条", file=sys.stderr, flush=True)

    report(rows_by_arm)

    out = Path(__file__).parent.parent / args.out
    out.write_text(json.dumps({"model": args.model, "rows": rows_by_arm}, ensure_ascii=False, indent=1),
                   encoding="utf-8")
    print(f"\n明细已写 {out}")


if __name__ == "__main__":
    main()
