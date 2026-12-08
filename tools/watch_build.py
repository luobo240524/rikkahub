#!/usr/bin/env python3
"""等侧分支的构建跑完,然后报最新 APK 的直链/大小/测速。

gh 在本机没登录,所以全走 REST:先按 branch 找 run,再轮询到 completed,
最后从 tag=custom-build 的 release 里挑最新的 rNNN apk。
"""
import argparse
import json
import os
import re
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
    p = subprocess.run(
        ["git", "-c", "credential.helper=", "-c", "credential.helper=manager",
         "credential", "fill"],
        input="protocol=https\nhost=github.com\n\n",
        capture_output=True, text=True, timeout=60,
    )
    for line in p.stdout.splitlines():
        if line.startswith("password="):
            return line.split("=", 1)[1].strip()
    sys.exit("拿不到 github.com 凭据")


TOK = token()


def api(path: str) -> dict:
    last = ""
    for _ in range(6):
        req = urllib.request.Request(
            "https://api.github.com" + path,
            headers={"Authorization": "token " + TOK, "Accept": "application/vnd.github+json",
                     "User-Agent": "rikkahub-watch"},
        )
        try:
            with urllib.request.urlopen(req, timeout=45) as r:
                return json.loads(r.read().decode() or "{}")
        except Exception as e:  # 网络抖动/半包:重试,不把整个流程打死
            last = str(e)
            time.sleep(5)
    raise SystemExit(f"GitHub API 连续失败:{last[:160]}")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--branch", required=True)
    ap.add_argument("--timeout-min", type=int, default=40)
    args = ap.parse_args()

    run = None
    for _ in range(20):
        runs = api(f"/repos/{OWNER_REPO}/actions/runs?branch={args.branch}&per_page=10").get("workflow_runs", [])
        run = next((r for r in runs if "custom-build" in (r.get("path") or "")), None)
        if run:
            break
        time.sleep(6)
    if not run:
        sys.exit("没找到 run")
    print(f"run #{run['run_number']} · {run['html_url']}", flush=True)

    deadline = time.time() + args.timeout_min * 60
    while time.time() < deadline:
        r = api(f"/repos/{OWNER_REPO}/actions/runs/{run['id']}")
        if r.get("status") == "completed":
            print(f"构建结束:{r.get('conclusion')} · run_number={r.get('run_number')}", flush=True)
            if r.get("conclusion") != "success":
                sys.exit(1)
            break
        time.sleep(15)

    # release 里挑最新的 apk
    rel = api(f"/repos/{OWNER_REPO}/releases/tags/custom-build")
    assets = [a for a in rel.get("assets", []) if a["name"].endswith(".apk")]
    def num(name: str) -> int:
        m = re.search(r"-r(\d+)", name)
        return int(m.group(1)) if m else -1
    assets.sort(key=lambda a: num(a["name"]), reverse=True)
    if not assets:
        sys.exit("release 里没有 apk")
    top = assets[0]
    print(f"最新 APK:{top['name']} · {top['size'] / 1048576:.1f} MB · r{num(top['name'])}", flush=True)
    print(f"直链:{top['browser_download_url']}", flush=True)
    print(f"发布:{top['updated_at']}", flush=True)


if __name__ == "__main__":
    main()
