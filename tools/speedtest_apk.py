#!/usr/bin/env python3
"""测速 Release 里的 APK 下载通道。

用法:
    python tools/speedtest_apk.py                # 测最新一版
    python tools/speedtest_apk.py --run r432     # 指定版本
    python tools/speedtest_apk.py --run r432 --save out.apk   # 顺带落盘并算 SHA-256

两条通道依次试:
  1. browser_download_url 直链(github.com 有时通有时不通);
  2. API 取 asset → 拿 302 的 Location(release-assets.githubusercontent.com 签名直链)再下。
用 Range 只下前 4MB 计时,不整包下载(除非 --save)。
需要 danger-full-access 才能读到 git 凭据管理器里的 token。
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

sys.stdout.reconfigure(encoding="utf-8")

OWNER_REPO = "luobo240524/rikkahub"
TAG = "custom-build"


def token() -> str:
    p = subprocess.run(
        ["git", "-c", "credential.helper=", "-c", "credential.helper=manager",
         "credential", "fill"],
        input="protocol=https\nhost=github.com\n\n",
        capture_output=True, text=True, timeout=60,
    )
    for line in p.stdout.splitlines():
        if line.startswith("password="):
            return line.split("=", 1)[1].strip()
    sys.exit("拿不到 github.com 凭据(需要 danger-full-access)")


def api(path: str, tok: str) -> dict:
    req = urllib.request.Request(
        "https://api.github.com" + path,
        headers={"Authorization": "token " + tok, "Accept": "application/vnd.github+json",
                 "User-Agent": "rikkahub-speed"},
    )
    with urllib.request.urlopen(req, timeout=45) as r:
        return json.loads(r.read().decode() or "{}")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def resolve_asset(tok: str, run: str | None) -> dict:
    rel = api(f"/repos/{OWNER_REPO}/releases/tags/{TAG}", tok)
    assets = [a for a in rel.get("assets", []) if a["name"].endswith(".apk")]

    def num(name: str) -> int:
        m = re.search(r"-r(\d+)", name)
        return int(m.group(1)) if m else -1

    if run:
        want = int(run.lstrip("rR"))
        hit = [a for a in assets if num(a["name"]) == want]
        if not hit:
            sys.exit(f"release 里没有 r{want} 的 apk")
        return hit[0]
    if not assets:
        sys.exit("release 里没有 apk")
    return max(assets, key=lambda a: num(a["name"]))


def signed_url(tok: str, asset_id: int) -> str:
    """走 API 拿 302 的 Location,即 release-assets.githubusercontent.com 的签名直链。"""
    opener = urllib.request.build_opener(NoRedirect)
    req = urllib.request.Request(
        f"https://api.github.com/repos/{OWNER_REPO}/releases/assets/{asset_id}",
        headers={"Authorization": "token " + tok, "Accept": "application/octet-stream",
                 "User-Agent": "rikkahub-speed"},
    )
    try:
        opener.open(req, timeout=45)
    except urllib.error.HTTPError as e:
        if e.code in (301, 302, 303, 307, 308):
            return e.headers["Location"]
        raise
    raise SystemExit("API 没有返回 302(可能 asset 形式变了)")


def measure(url: str, nbytes: int = 4 * 1024 * 1024, attempts: int = 2) -> float:
    best = 0.0
    for i in range(attempts):
        req = urllib.request.Request(url, headers={"Range": f"bytes=0-{nbytes - 1}",
                                                   "User-Agent": "curl/8"})
        t0 = time.time()
        got = 0
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                while got < nbytes:
                    chunk = r.read(65536)
                    if not chunk:
                        break
                    got += len(chunk)
        except Exception as e:  # noqa: BLE001
            print(f"  第 {i + 1} 次失败: {str(e)[:90]}")
            continue
        dt = max(time.time() - t0, 1e-6)
        mbps = got / dt / 1048576
        print(f"  第 {i + 1} 次: {mbps:.2f} MB/s · 实下 {got / 1048576:.2f} MB / {dt:.1f}s")
        best = max(best, mbps)
    return best


def download(url: str, path: str) -> str:
    h = hashlib.sha256()
    with urllib.request.urlopen(url, timeout=60) as r, open(path, "wb") as f:
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
            h.update(chunk)
    return h.hexdigest()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--run", help="版本号,如 r432;省略=最新")
    ap.add_argument("--save", help="整包落盘路径(顺带算 SHA-256)")
    args = ap.parse_args()

    tok = token()
    asset = resolve_asset(tok, args.run)
    size = asset["size"]
    print(f"APK: {asset['name']} · {size / 1048576:.1f} MB")

    best_url, best = None, 0.0
    print("[1] 直链")
    mbps = measure(asset["browser_download_url"])
    if mbps > 0:
        best_url, best = asset["browser_download_url"], mbps
    else:
        print("[2] API 302 签名直链")
        try:
            url = signed_url(tok, asset["id"])
            mbps = measure(url)
            if mbps > 0:
                best_url, best = url, mbps
        except Exception as e:  # noqa: BLE001
            print(f"  API 路失败: {str(e)[:120]}")

    if not best_url:
        sys.exit("两条通道都不可用")
    print(f"最快: {best:.2f} MB/s · 整包约 {size / 1048576 / max(best, 0.01):.0f}s")
    print(f"页面直链: {asset['browser_download_url']}")
    if args.save:
        print(f"下载中 → {args.save}")
        print(f"SHA-256: {download(best_url, args.save)}")


if __name__ == "__main__":
    main()
