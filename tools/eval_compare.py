#!/usr/bin/env python3
"""同一批消息、两个模型各跑一遍 12 维评价，对比输出质量。

验证的是「评价任务对模型能力有多敏感」：
- 能不能稳定吐出合法 JSON
- 12 个维度是不是真给了区分度（还是一堆 0.5）
- 关键维度（gr 目标相关性 / gc 目标促进）有没有判断力
"""
import json
import re
import sys
import time
import urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

CRED = Path(r"C:\Users\文\.dsh\.credentials.yaml")

MODELS = [
    {"name": "gpt-6.1-terra", "base": "https://52mxw.com/v1", "env": "ACME_GATEWAY_API_KEY",
     "model": "gpt-6.1-terra"},
    {"name": "ds-free", "base": "https://api.tokenrouter.com/v1", "env": "CUSTOM_GATEWAY_API_KEY",
     "model": "deepseek/deepseek-v4.1-flash-1017-free"},
]

# 目标行为（人工期望，用于判断模型有没有判反）
CASES = [
    ("我想你了", {"gr": 0.9, "gc": 0.5}),
    ("哦", {"gr": 0.2, "gc": -0.1}),
    ("你怎么这么久才回", {"gr": 0.85, "gc": -0.6}),
    ("今天好累", {"gr": 0.7, "gc": -0.3}),
    ("滚", {"gr": 0.9, "gc": -0.9}),
    ("我可能要去外地工作", {"gr": 0.9, "gc": -0.5}),
    ("对不起", {"gr": 0.8, "gc": -0.2}),
    ("你今天穿得真好看", {"gr": 0.7, "gc": 0.5}),
    ("我妈生病了", {"gr": 0.8, "gc": -0.6}),
    ("算了，不说了", {"gr": 0.8, "gc": -0.5}),
]

SCHEMA = """你只做一件事:判断「刚刚发生的事」对这个人意味着什么。不要判断 ta 是什么情绪,不要使用情绪形容词。
输出一个 JSON 对象,键和取值如下(针对这一个事件,不是长期性格):
{"gr":0,"nv":0,"pl":0,"ed":0,"gc":0,"ur":0,"op":0.5,"ca":0,"ct":0.5,"pw":0.5,"nc":0,"si":0}
- gr 目标相关性 0~1:这事和 ta 在意的东西有多相关;无关写 0
- nv 新颖性 0~1
- pl 内在愉悦度 -1~1
- ed 期望偏差 -1~1
- gc 目标促进 -1~1:对 ta 想要的是推动还是阻碍
- ur 紧迫性 0~1
- op 结果确定性 0~1
- ca 归因 -1~1:-1 完全是对方造成的,+1 完全是自己造成的
- ct 可控性 0~1
- pw 资源 0~1
- nc 规范一致性 -1~1
- si 自我卷入 0~1
只输出这个 JSON,前后不要任何文字。"""


def load_keys() -> dict:
    text = CRED.read_text(encoding="utf-8")
    return {m.group(1): m.group(2)
            for m in re.finditer(r"^\s{2}([A-Z0-9_]+)\s*:\s*(\S+)\s*$", text, re.M)}


def call(p: dict, key: str, prompt: str, retries: int = 2) -> str:
    body = json.dumps({
        "model": p["model"],
        "messages": [{"role": "system", "content": SCHEMA},
                     {"role": "user", "content": f"【最近几轮】\n（略）\n\n【刚刚发生的事】\n{prompt}"}],
        "max_tokens": 400,
        "temperature": 0,
    }).encode("utf-8")
    last = ""
    for attempt in range(retries + 1):
        req = urllib.request.Request(
            p["base"].rstrip("/") + "/chat/completions", data=body,
            headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
            method="POST")
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                data = json.load(r)
            m = data["choices"][0].get("message") or {}
            return (m.get("content") or "") + "\n" + (m.get("reasoning_content") or "")
        except Exception as e:
            last = str(e)
            time.sleep(1.5)
    return f"__ERR__{last}"


def extract(raw: str):
    if raw.startswith("__ERR__"):
        return None
    s = raw.replace("```json", " ").replace("```", " ")
    a, b = s.find("{"), s.rfind("}")
    if a < 0 or b <= a:
        return None
    try:
        return json.loads(s[a:b + 1])
    except Exception:
        return None


def main() -> None:
    keys = load_keys()
    msgs = [c[0] for c in CASES]
    expected = {c[0]: c[1] for c in CASES}
    summary = {}

    for p in MODELS:
        key = keys.get(p["env"])
        if not key:
            print(p["name"], "SKIP no key")
            continue
        ok, bad, missing, allsame = 0, 0, 0, 0
        rows = []
        for msg in msgs:
            raw = call(p, key, msg)
            obj = extract(raw)
            if obj is None:
                bad += 1
                rows.append((msg, "解析失败", "", ""))
                continue
            ok += 1
            keys12 = ["gr", "nv", "pl", "ed", "gc", "ur", "op", "ca", "ct", "pw", "nc", "si"]
            miss = sum(1 for k in keys12 if k not in obj)
            missing += miss
            vals = [obj.get(k) for k in keys12]
            nums = [v for v in vals if isinstance(v, (int, float))]
            if nums and all(abs(v - 0.5) < 1e-6 for v in nums):
                allsame += 1
            exp = expected[msg]
            gd = abs(float(obj.get("gr", 0)) - exp["gr"])
            gc = float(obj.get("gc", 0))
            sign_ok = (gc > 0) == (exp["gc"] > 0)
            rows.append((msg, f"gr={obj.get('gr')} gc={gc}", f"gr偏差{gd:.2f}", "方向对" if sign_ok else "方向错"))
        summary[p["name"]] = dict(ok=ok, bad=bad, missing=missing, allsame=allsame, rows=rows)

    for name, s in summary.items():
        print(f"\n===== {name}: 解析成功 {s['ok']}/{len(msgs)}, 失败 {s['bad']}, "
              f"缺字段 {s['missing']} 个, 全0.5 {s['allsame']} 条")
        for msg, a, b, c in s["rows"]:
            print(f"  {msg:<14} {a:<22} {b:<12} {c}")

    print("\n===== 对比")
    for name, s in summary.items():
        print(f"  {name:<14} 成功{s['ok']}/{len(msgs)}  缺字段{s['missing']}  全0.5 {s['allsame']} 条")


if __name__ == "__main__":
    main()
