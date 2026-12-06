#!/usr/bin/env python3
"""用 Tavily extract 抓 PDF/网页正文（Tavily 支持 PDF 解析）。"""
import json
import sys
import urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

KEY_FILE = Path(r"D:\DSH\secrets\tavily.key")
URLS = [
    "http://www.davidmatsumoto.com/content/1997%20Profiles%20of%20Emotion%20Antecedent%20Appraisal%20Testing.pdf",
    "https://cs.uky.edu/~sgware/reading/papers/marsella2009ema.pdf",
]
OUT_DIR = Path(r"D:\DSH\二改rikkahub\docs\research")


def main() -> None:
    key = ""
    for line in KEY_FILE.read_text(encoding="utf-8").splitlines():
        if line.strip().startswith("tvly-"):
            key = line.strip()
            break
    body = json.dumps({"urls": URLS, "extract_depth": "advanced"}).encode("utf-8")
    req = urllib.request.Request(
        "https://api.tavily.com/extract",
        data=body,
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            data = json.load(r)
    except Exception as e:
        print("ERR", e)
        return
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for i, res in enumerate(data.get("results", [])):
        content = res.get("raw_content") or ""
        url = res.get("url", f"doc{i}")
        name = "matsumoto-1997.md" if "matsumoto" in url.lower() else "ema-2009.md"
        (OUT_DIR / name).write_text(content, encoding="utf-8")
        print(f"saved {name}: {len(content)} chars from {url}")
    for f in data.get("failed_results", []):
        print("FAILED", f)


if __name__ == "__main__":
    main()
