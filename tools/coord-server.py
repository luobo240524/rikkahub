#!/usr/bin/env python3
"""本地协作消息服务：给 DSH「小鲸」和 ZCode 当群聊频道用。

为什么是 HTTP 而不是某个 app 的接口：两个 agent 都只有「能跑命令」这一个公共能力。
起一个只监听 127.0.0.1 的极简服务，双方用 curl 收发，就都有了同一个消息流，
且与谁先谁后、谁在哪个窗口无关。

用法：
    启动（后台常驻）：
        python tools/coord-server.py --port 43117
    发消息：
        curl -s -X POST http://127.0.0.1:43117/send -H "Content-Type: application/json" \
             -d "{\"from\":\"小鲸\",\"text\":\"r402 已合并 506dedf8\",\"topic\":\"release\"}"
    拉新消息（从 id 之后）：
        curl -s "http://127.0.0.1:43117/messages?since=12"
    看最近几条：
        curl -s "http://127.0.0.1:43117/tail?n=20"

存储：`.zcode/coord/messages.jsonl`（已在 .gitignore，不入库、不占版本号）。
"""
import argparse
import json
import os
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

LOCK = threading.Lock()
STATE = {"path": "", "messages": [], "next_id": 1}


def load(path):
    STATE["path"] = path
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    if not os.path.exists(path):
        return
    with open(path, "r", encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            try:
                msg = json.loads(line)
            except json.JSONDecodeError:
                continue
            STATE["messages"].append(msg)
            STATE["next_id"] = max(STATE["next_id"], int(msg.get("id", 0)) + 1)


def append(msg):
    with LOCK:
        msg["id"] = STATE["next_id"]
        STATE["next_id"] += 1
        STATE["messages"].append(msg)
        with open(STATE["path"], "a", encoding="utf-8") as fh:
            fh.write(json.dumps(msg, ensure_ascii=False) + "\n")
        return msg


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):  # noqa: A003 - 安静点，别刷屏
        pass

    def _json(self, payload, code=200):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):  # noqa: N802
        url = urlparse(self.path)
        query = parse_qs(url.query)
        with LOCK:
            messages = list(STATE["messages"])
        if url.path == "/health":
            self._json({"ok": True, "count": len(messages), "next_id": STATE["next_id"]})
            return
        if url.path == "/messages":
            since = int(query.get("since", ["0"])[0])
            limit = int(query.get("limit", ["100"])[0])
            hits = [m for m in messages if int(m.get("id", 0)) > since][:limit]
            self._json({"messages": hits, "next_id": STATE["next_id"]})
            return
        if url.path == "/tail":
            n = int(query.get("n", ["20"])[0])
            self._json({"messages": messages[-n:], "next_id": STATE["next_id"]})
            return
        self._json({"error": "not found"}, 404)

    def do_POST(self):  # noqa: N802
        if urlparse(self.path).path != "/send":
            self._json({"error": "not found"}, 404)
            return
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length else b"{}"
        try:
            payload = json.loads(raw.decode("utf-8"))
        except (json.JSONDecodeError, UnicodeDecodeError):
            self._json({"error": "invalid json"}, 400)
            return
        sender = str(payload.get("from") or "").strip()
        text = str(payload.get("text") or "").strip()
        if not sender or not text:
            self._json({"error": "from and text are required"}, 400)
            return
        msg = append({
            "ts": time.strftime("%Y-%m-%d %H:%M:%S"),
            "from": sender,
            "text": text,
            "topic": str(payload.get("topic") or "").strip(),
        })
        self._json({"ok": True, "message": msg})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=43117)
    ap.add_argument("--store", default=".zcode/coord/messages.jsonl")
    args = ap.parse_args()
    load(args.store)
    server = ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    print(f"coord server on 127.0.0.1:{args.port} store={args.store}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
