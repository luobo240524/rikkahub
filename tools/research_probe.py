#!/usr/bin/env python3
"""用 Tavily 批量查证数值依据，结果落成 markdown 供人工核对。

注意：Tavily 的 `answer` 字段是它自己 LLM 生成的摘要，**可能幻觉**；
只有 `results[].content` 是抓到的网页原文片段。核对时以 results 为准，answer 只作线索。
"""
import json
import sys
import urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

KEY_FILE = Path(r"D:\DSH\secrets\tavily.key")
OUT = Path(r"D:\DSH\二改rikkahub\docs\research\affect-probe.md")

QUERIES = [
    ("arousal-decay", "affective chronometry duration of emotional response arousal half-life"),
    ("arousal-physio", "how long does physiological arousal last after an emotional stimulus minutes"),
    ("mood-duration", "how long does a mood last hours days mood dynamics research"),
    ("dominance-dynamics", "pleasure arousal dominance PAD model temporal dynamics decay"),
    ("core-affect-baseline", "core affect baseline set point individual differences affective chronometry"),
    ("verduyn-table", "Verduyn Lavrijsen 2014 duration of 27 emotions table sadness fear shame anger guilt"),
    ("anger-duration", "how long does anger last minutes hours experience sampling study"),
    ("anxiety-duration", "how long does anxiety last hours study duration"),
    ("appraisal-weights", "appraisal dimensions predict valence arousal regression weights emotion"),
    ("occ-intensity", "OCC model emotion intensity rules variables intensity"),
    ("ema-model", "EMA process model of appraisal dynamics equations Marsella Gratch"),
    ("scherer-sec", "Scherer stimulus evaluation checks appraisal dimensions emotion differentiation"),
    ("rumination-duration", "rumination prolongs emotional duration mechanism perseverative cognition"),
    ("emotional-inertia", "emotional inertia autoregressive coefficient daily life Kuppens values"),
    ("homeostatic-drive", "homeostatic drive accumulation satiation rate computational model agent"),
]


def tavily(query: str) -> dict:
    key = ""
    for line in KEY_FILE.read_text(encoding="utf-8").splitlines():
        if line.strip().startswith("tvly-"):
            key = line.strip()
            break
    if not key:
        raise SystemExit("no key")
    body = json.dumps({
        "query": query,
        "max_results": 5,
        "include_answer": True,
        "search_depth": "advanced",
    }).encode("utf-8")
    req = urllib.request.Request(
        "https://api.tavily.com/search",
        data=body,
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def main() -> None:
    OUT.parent.mkdir(parents=True, exist_ok=True)
    lines = ["# 情感-动机层 数值依据核查（Tavily 抓取）", "",
             "> `answer` 是 Tavily 的 LLM 摘要，可能幻觉；`results` 是网页原文片段，以它为准。", ""]
    for tag, q in QUERIES:
        print("querying", tag, flush=True)
        lines.append(f"## {tag}")
        lines.append(f"**query**: `{q}`")
        try:
            data = tavily(q)
        except Exception as e:
            lines.append(f"**ERROR**: {e}")
            lines.append("")
            continue
        ans = (data.get("answer") or "").strip()
        if ans:
            lines.append("")
            lines.append("**Tavily answer（需核）**: " + ans.replace("\n", " ")[:900])
        for i, r in enumerate(data.get("results", [])[:5]):
            content = " ".join((r.get("content") or "").split())
            lines.append("")
            lines.append(f"- [{i}] {r.get('title','')}")
            lines.append(f"  {r.get('url','')}")
            lines.append(f"  {content[:700]}")
        lines.append("")
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print("written", OUT)


if __name__ == "__main__":
    main()
