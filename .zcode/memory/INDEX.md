---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2026-12-28 23:00
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2026-12-28] **r495 唤醒解析幂等 + 分条缓存已交付，待实机验收** | 唤醒轮只在 markFired 后解析一次且只看本轮新消息(`wakeSourceText`/`excludeIds`)；接力提示改可读文案、不再回显 `<wake …/>` 并打 `wake_handoff_notice` 元数据；同轮重复标记/提示/回执去重；`MessagePartsBlock` 分条结果 remember + `forceSplitText` 正则预编译 | 提交 `444a84e1`(父 `dcecfdc6`)，CI run#495(52134078911) success，APK `app-arm64-v8a-dist-r495.apk` sha256 `3d72ca5b…`；安装后务必开新窗口验 | facts.md / handoffs/r495唤醒解析幂等与分条缓存.memo.md
- [2026-12-26] **r494 启动 ANR 防护与诊断：实机反馈暂未再崩溃**（安全模式入口两项待验） | WebServerService 启停移出主线程；ANR 抓栈/启动打点/watchdog/WAL checkpoint；安全模式入口修复 | 旧包 r492/r490/r489/r487/r488/r486/r484/r483/r482/r475/r474 待实机验收 | facts.md / handoffs/r494启动ANR防护与诊断交付.memo.md（absorbed）

## 下一步

- 实机验收 r495：开新窗口用；看唤醒轮是否还刷「已自动续接」、正常轮是否还每轮输出标记；若模型仍每轮输出 `<wake>` → 下一步选项=历史标记对模型输入隐藏（需拍板）。
- 补跑单测（debug 变体缓存混根待清）+ UI 卡顿旧账：静止滑动/切页卡仍需 adb 真机帧数据与 dexopt 状态（分条缓存/正则预编译已出）；`facts.md`(221)/`decisions.md`(142) 超 120 行上限（历史累积）待 `/handoff tidy` 压缩。
- 待确认/后续：记忆日记本 profile.md 滑动条恢复；花园玫瑰随机多色/手扎花束（用户暂缓）；profile 超长文件 LazyColumn；r494 安全模式入口实机验收。

## 最近快照

- [2026-12-28 00:20] handoffs/r495唤醒解析幂等与分条缓存.memo.md — active
- [2026-12-26 12:52] handoffs/r494启动ANR防护与诊断交付.memo.md — absorbed
- [2026-12-25 22:35] handoffs/r492聊天内生图与小手机模式收纳交付.memo.md — absorbed
- [2026-12-24 00:14] handoffs/r490五项反馈修复交付.memo.md — absorbed
- [2026-12-23 23:16] handoffs/r489记忆日记本界面交付.memo.md — absorbed
