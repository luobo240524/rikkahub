#!/usr/bin/env python3
"""只触发一次 workflow_dispatch(不推代码)——给侧分支出包用。

为什么单独写:gh 在本机未登录,而 push-via-api.py 是「建 blob/tree/commit + 触发」的整套,
代码已经普通 git push 上去了,这时只需要一个 dispatch。token 同样从 git 凭据管理器取。

用法:
  python tools/dispatch_build.py --branch feat/affect-layer
  python tools/dispatch_build.py --branch feat/affect-layer --workflow custom-build.yml --wait
"""
import argparse
import json
import os
import subprocess
import sys
import time
import urllib.request

sys.stdout.reconfigure(encoding="utf-8")

OWNER_REPO = "luobo240524/rikkahub"


def token() -> str:
    tok = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if tok:
        return tok.strip()
    env = dict(os.environ, GIT_TERMINAL_PROMPT="0")
    p = subprocess.run(
        # 和 push-via-api.py 同口径:清空默认 helper,只让 manager 出手(否则本机拿不到)
        ["git", "-c", "credential.helper=", "-c", "credential.helper=manager",
         "credential", "fill"],
        input="protocol=https\nhost=github.com\n\n",
        capture_output=True, text=True, env=env, timeout=60,
    )
    for line in p.stdout.splitlines():
        if line.startswith("password="):
            return line.split("=", 1)[1].strip()
    sys.exit("拿不到 github.com 凭据(git credential fill 为空)")


def api(path: str, method: str = "GET", body: dict | None = None) -> tuple[int, str]:
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        "https://api.github.com" + path, data=data, method=method,
        headers={
            "Authorization": "token " + token(),
            "Accept": "application/vnd.github+json",
            "Content-Type": "application/json",
            "User-Agent": "rikkahub-dispatch",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=45) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--branch", required=True)
    ap.add_argument("--workflow", default="custom-build.yml")
    ap.add_argument("--wait", action="store_true")
    args = ap.parse_args()

    code, body = api(
        f"/repos/{OWNER_REPO}/actions/workflows/{args.workflow}/dispatches",
        "POST", {"ref": args.branch},
    )
    if code not in (204, 201):
        sys.exit(f"dispatch 失败 HTTP {code}: {body[:300]}")
    print(f"已触发 {args.workflow} @ {args.branch}")

    if not args.wait:
        return

    # 等这次运行出现,再轮询到结束(GitHub 有几十秒延迟才建出 run)
    run = None
    for _ in range(30):
        time.sleep(6)
        c, b = api(f"/repos/{OWNER_REPO}/actions/runs?branch={args.branch}&per_page=5")
        if c == 200:
            runs = json.loads(b).get("workflow_runs", [])
            run = next((r for r in runs if r.get("name") and args.workflow.split(".")[0] in (r.get("path") or "")), None)
            if run:
                break
    if not run:
        print("没找到对应的 run(可能还在排队),去网页看吧")
        return
    print(f"run #{run['run_number']} {run['html_url']}")
    for _ in range(120):
        c, b = api(f"/repos/{OWNER_REPO}/actions/runs/{run['id']}")
        if c == 200:
            r = json.loads(b)
            st, con = r.get("status"), r.get("conclusion")
            if st == "completed":
                print(f"构建结束:{con} · run_number={r.get('run_number')}")
                return
        time.sleep(15)
    print("等超时了,去 Actions 页面看")


if __name__ == "__main__":
    main()
