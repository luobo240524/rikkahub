import hashlib
import json
import re
import sys
import time
import urllib.request

sys.stdout.reconfigure(encoding="utf-8")

URL = "https://github.com/luobo240524/rikkahub/releases/download/custom-build/app-arm64-v8a-dist-r418.apk"


def head_size(url: str) -> int:
    req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "curl/8"})
    with urllib.request.urlopen(req, timeout=45) as r:
        return int(r.headers.get("Content-Length") or 0)


def ranged(url: str, nbytes: int) -> tuple[float, int]:
    req = urllib.request.Request(url, headers={"Range": f"bytes=0-{nbytes - 1}", "User-Agent": "curl/8"})
    t0 = time.time()
    got = 0
    with urllib.request.urlopen(req, timeout=60) as r:
        while got < nbytes:
            chunk = r.read(65536)
            if not chunk:
                break
            got += len(chunk)
    dt = max(time.time() - t0, 1e-6)
    return got / dt / 1048576, got


size = head_size(URL)
print(f"大小: {size / 1048576:.1f} MB")
best = 0.0
for i in range(3):
    try:
        mbps, got = ranged(URL, 4 * 1024 * 1024)
        print(f"第 {i + 1} 次(4MB 分段): {mbps:.2f} MB/s · 实际 {got / 1048576:.2f} MB")
        best = max(best, mbps)
    except Exception as e:  # noqa: BLE001
        print(f"第 {i + 1} 次失败: {e}")
print(f"最快: {best:.2f} MB/s · 估算下载 {size / 1048576 / max(best, 0.01):.0f}s")
