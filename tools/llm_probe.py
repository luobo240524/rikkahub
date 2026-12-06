#!/usr/bin/env python3
"""用 DSH 配置里的网关 key 直接调模型，验证可用性（不打印 key）。"""
import json
import re
import sys
import urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

CRED = Path(r"C:\Users\文\.dsh\.credentials.yaml")

PROVIDERS = [
    {
        "name": "acme-gateway",
        "base": "https://52mxw.com/v1",
        "env": "ACME_GATEWAY_API_KEY",
        "model": "gpt-6.1-terra",
    },
    {
        "name": "custom-gateway",
        "base": "https://api.tokenrouter.com/v1",
        "env": "CUSTOM_GATEWAY_API_KEY",
        "model": "deepseek/deepseek-v4.1-flash-1017-free",
    },
]


def load_keys() -> dict:
    text = CRED.read_text(encoding="utf-8")
    keys = {}
    for m in re.finditer(r"^\s{2}([A-Z0-9_]+)\s*:\s*(\S+)\s*$", text, re.M):
        keys[m.group(1)] = m.group(2)
    return keys


def probe(p: dict, key: str) -> None:
    body = json.dumps({
        "model": p["model"],
        "messages": [{"role": "user", "content": "只回复两个字：可用"}],
        "max_tokens": 16,
        "temperature": 0,
    }).encode("utf-8")
    req = urllib.request.Request(
        p["base"].rstrip("/") + "/chat/completions",
        data=body,
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=45) as r:
            data = json.load(r)
        choice = data["choices"][0]
        msg_obj = choice.get("message") or {}
        msg = (msg_obj.get("content") or msg_obj.get("reasoning_content") or "")
        if not msg:
            print(f"{p['name']:<16} EMPTY choice={json.dumps(choice, ensure_ascii=False)[:300]}")
            return
        print(f"{p['name']:<16} OK   model={p['model']} reply={msg.strip()[:40]!r}")
    except Exception as e:
        detail = ""
        if hasattr(e, "read"):
            try:
                detail = e.read().decode("utf-8", "ignore")[:200]
            except Exception:
                pass
        print(f"{p['name']:<16} FAIL {e} {detail}")


def main() -> None:
    keys = load_keys()
    print("keys found:", ", ".join(sorted(keys)))
    for p in PROVIDERS:
        k = keys.get(p["env"])
        if not k:
            print(f"{p['name']:<16} SKIP no key")
            continue
        probe(p, k)


if __name__ == "__main__":
    main()
