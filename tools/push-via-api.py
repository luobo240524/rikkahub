#!/usr/bin/env python3
"""在 github.com:443 不通、但 api.github.com 可用时，用 GitHub Git Data API 推送提交。

本地 `git push` 依赖 github.com:443（本机经常被 reset/超时）；`api.github.com` 一直是通的，
所以走 Git Data API：建 blob → 建 tree（base 为远端最新主线）→ 建 commit → 建/更新 ref。
顺带可以触发 workflow_dispatch（因为侧分支构建靠手动 dispatch）。

用法（先提权：沙箱下 HTTPS 取不到凭据）：
    python tools/push-via-api.py --branch feat/xxx --msg-file .git/COMMIT_MSG [--dispatch]
    python tools/push-via-api.py --branch feat/xxx --msg-file msg.txt --files a.kt b.kt

凭据：优先 GH_TOKEN 环境变量；否则用 git credential fill 从凭据管理器取（github.com）。
注意：文件内容取自**当前工作区**，不是某个提交；推送前先 `git status` 确认工作区就是你要推的状态。
远端 base 默认 `custom-2.5.6`；本地仓库落后于远端也安全（tree 以远端为 base，不会回退别人的改动）。
"""
import argparse
import base64
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

OWNER, REPO = "luobo240524", "rikkahub"
API = f"https://api.github.com/repos/{OWNER}/{REPO}"


def token():
    tok = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if tok:
        return tok
    try:
        out = subprocess.run(
            ["git", "-c", "credential.helper=", "-c", "credential.helper=manager",
             "credential", "fill"],
            input="protocol=https\nhost=github.com\n\n", capture_output=True, text=True, timeout=60)
    except Exception:  # noqa: BLE001
        sys.exit("GH_TOKEN missing and git credential fill failed")
    for line in out.stdout.splitlines():
        if line.startswith("password="):
            return line[len("password="):]
    sys.exit("GH_TOKEN missing and no stored credential for github.com")


class Api:
    def __init__(self):
        self.h = {"Authorization": f"token {token()}",
                  "Accept": "application/vnd.github+json",
                  "User-Agent": "dsh-push-api",
                  "Content-Type": "application/json"}

    def call(self, method, url, body=None):
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        req = urllib.request.Request(url, data=data, headers=self.h, method=method)
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                raw = r.read().decode("utf-8")
                return json.loads(raw) if raw.strip() else {}
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")[:500]
            raise SystemExit(f"{method} {url} -> {e.code}: {detail}")


def changed_files():
    out = subprocess.run(["git", "diff", "--name-only", "HEAD~1", "HEAD"],
                         capture_output=True, text=True, check=True).stdout
    files = [f.strip() for f in out.splitlines() if f.strip()]
    if not files:
        sys.exit("HEAD 没有改动文件；用 --files 明确指定，或先提交")
    return files


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--branch", required=True)
    ap.add_argument("--onto", default="custom-2.5.6", help="远端 base 分支")
    ap.add_argument("--msg-file", required=True)
    ap.add_argument("--files", nargs="*", default=None)
    ap.add_argument("--dispatch", default=None, help="workflow 文件名，如 custom-build.yml")
    ap.add_argument("--force", action="store_true", help="分支已存在时强制覆盖")
    args = ap.parse_args()

    api = Api()
    base = api.call("GET", f"{API}/git/ref/heads/{args.onto}")["object"]["sha"]
    base_commit = api.call("GET", f"{API}/git/commits/{base}")
    print("base:", base[:12], "onto", args.onto)

    files = args.files or changed_files()
    items = []
    for path in files:
        rel = path.replace(os.sep, "/")
        if not os.path.exists(path):
            # Git Data API 用 sha=null 表示删除该路径;tree 以远端为 base,不影响别人的改动
            items.append({"path": rel, "mode": "100644", "type": "blob", "sha": None})
            print("delete", path)
            continue
        with open(path, "rb") as fh:
            content = fh.read()
        sha = api.call("POST", f"{API}/git/blobs",
                       {"content": base64.b64encode(content).decode("ascii"),
                        "encoding": "base64"})["sha"]
        items.append({"path": rel, "mode": "100644",
                      "type": "blob", "sha": sha})
        print("blob", path, sha[:12])

    tree = api.call("POST", f"{API}/git/trees",
                    {"base_tree": base_commit["tree"]["sha"], "tree": items})
    message = open(args.msg_file, encoding="utf-8").read().strip()
    commit = api.call("POST", f"{API}/git/commits",
                      {"message": message, "tree": tree["sha"], "parents": [base]})
    print("commit:", commit["sha"], commit["html_url"])

    try:
        api.call("GET", f"{API}/git/ref/heads/{args.branch}")
        if not args.force:
            sys.exit(f"分支 {args.branch} 已存在；加 --force 覆盖")
        api.call("PATCH", f"{API}/git/refs/heads/{args.branch}",
                 {"sha": commit["sha"], "force": True})
        print("ref force-updated:", args.branch)
    except SystemExit as e:
        if "-> 404" not in str(e):
            raise
        api.call("POST", f"{API}/git/refs",
                 {"ref": f"refs/heads/{args.branch}", "sha": commit["sha"]})
        print("ref created:", args.branch)

    cmp = api.call("GET", f"{API}/compare/{args.onto}...{commit['sha']}")
    print(f"diff vs {args.onto}: +{cmp['ahead_by']}")
    for f in cmp["files"]:
        print("  ", f["status"], f["filename"], "+", f["additions"], "-", f["deletions"])

    if args.dispatch:
        api.call("POST", f"{API}/actions/workflows/{args.dispatch}/dispatches",
                 {"ref": args.branch})
        print("dispatched", args.dispatch, "on", args.branch)
        time.sleep(10)
        runs = api.call("GET", f"{API}/actions/runs?branch={args.branch}&per_page=3")
        for run in runs.get("workflow_runs", [])[:2]:
            print("run", run["id"], run["status"], run["html_url"])


if __name__ == "__main__":
    main()
