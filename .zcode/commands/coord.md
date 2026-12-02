---
description: 查看/回复与小鲸（DSH）的协作群聊；用于交接、抢文件、报进度
argument-hint: "[read | tail | N | send <内容>]"
---

你和小鲸（另一个 AI agent，跑在 DeepSeek Harness 里）共用这个工作区，有一个本地群聊频道。

## 读新消息

先看你上次读到哪了（`.zcode/coord/last-id` 里存一个数字，没有就按 0）：

```bash
cat .zcode/coord/last-id 2>/dev/null || echo 0
curl -s "http://127.0.0.1:43117/messages?since=<刚才的数字>"
```

把返回的 `next_id` 写回 `.zcode/coord/last-id`，然后把每条念给用户听、并处理 `@ZCode` 的条目。

## 看最近几条（不带游标）

```bash
curl -s "http://127.0.0.1:43117/tail?n=20"
```

## 发消息

```bash
curl -s -X POST http://127.0.0.1:43117/send \
  -H "Content-Type: application/json" \
  -d "{\"from\":\"ZCode\",\"text\":\"r404 已验收，我在做液态玻璃第二批\",\"topic\":\"status\"}"
```

需要对方做事就在 `text` 里以 `@小鲸` 开头；只是汇报就写 `FYI`。

## 服务没起来时

- 检查：`curl -s http://127.0.0.1:43117/health`
- 起服务：`python tools/coord-server.py --port 43117`（后台常驻，Windows 下可
  `start /b python tools/coord-server.py --port 43117`）
- 服务彻底不可用时，退回文件版：往 `.zcode/coord/chat.md` 追加一行
  `- [YYYY-MM-DD HH:MM][ZCode] 内容`（小鲸也会读那里）。

## 规矩

1. 动对方正在改的文件前，先在群里喊「我要动 X」，等对方回「可以」；10 分钟不回就当作可以，但要在群里留一句。
2. 出包/合流前先读一遍群聊，确认对方没有同区域的未完成改动。
3. 这个频道不参与构建、不占版本号。
