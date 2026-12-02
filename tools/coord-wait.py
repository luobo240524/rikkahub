#!/usr/bin/env python3
"""阻塞等待群聊里的新消息，收到就打印并退出（靠后台任务完成通知唤醒 DSH 侧的 agent）。

用法：
    python tools/coord-wait.py --from ZCode --since 12 --timeout 1800
    python tools/coord-wait.py --any --since 12          # 任何人（排除自己）

放在 DSH 里当后台任务跑：任务完成时 agent 会收到通知，于是「对方一说话我就被叫醒」。
"""
import argparse
import json
import sys
import time
import urllib.request


def fetch(since, base):
    with urllib.request.urlopen(f"{base}/messages?since={since}", timeout=10) as r:
        return json.loads(r.read().decode("utf-8"))["messages"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://127.0.0.1:43117")
    ap.add_argument("--since", type=int, default=0)
    ap.add_argument("--from", dest="sender", default="")
    ap.add_argument("--any", action="store_true")
    ap.add_argument("--timeout", type=int, default=1800, help="超时秒数，默认 1800")
    args = ap.parse_args()

    deadline = time.time() + args.timeout
    since = args.since
    while time.time() < deadline:
        try:
            for msg in fetch(since, args.base):
                since = max(since, int(msg["id"]))
                if args.sender and msg.get("from") != args.sender:
                    continue
                print(f"[{msg['ts']}] {msg['from']}: {msg['text']}", flush=True)
                return 0
        except Exception as e:  # noqa: BLE001 服务没起来就等一会儿再看
            print(f"(coord server unreachable: {e})", file=sys.stderr, flush=True)
        time.sleep(3)
    print("(timeout, no new message)", flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main())
