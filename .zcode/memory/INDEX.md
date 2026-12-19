---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2026-12-19 18:50
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2026-12-19] **r487 群聊 host 回复归属已修复，待实机验收** | host 回复强制新建助手消息（不再并入上一条 guest 消息）；纯工具表情包回复补空群元数据 Text 块 | 远端 `6e7ef66b`，CI run#487(50481374033) success，APK `app-arm64-v8a-dist-r487.apk` sha256 `73463507…`，直连 ~75KB/s | facts.md
- [2026-12-19] **r486 流光彗尾加载图标已交付，待实机验收** | RabbitLoadingIndicator 改方案 A（底环 0.2 + 五角星 2.4s 呼吸 + 120° 渐隐彗尾 sweepGradient 光点 1.6s/圈）；通知/灵动岛 `ic_stat_sonder_0..7` 重画（底环 0.3 + 每帧 6 段 20° 渐隐弧 + 光点） | commit `92920152`，CI run#486(50449235048) success，APK `app-arm64-v8a-dist-r486.apk` sha256 `49a0032e…`，直连 ~856KB/s | facts.md / handoffs/r486星轨加载图标改流光彗尾交付.memo.md
- [2026-12-19] **r484 六项需求已交付，待实机验收** | ①群聊用户表情包 ②模型/助手/用户引用回复 ③星轨旋转加载+生成/灵动岛通知小光点按帧旋转 ④群聊轮结束自动生成标题 ⑤guest 不串到 host(输入转 USER+主聊天 guest 头像名字/说话人分组) ⑥游戏邀请单入口选择 | 远端 `edfe734d`+`506c182f`，CI run#485(50438093908) success，APK `app-arm64-v8a-dist-r485.apk` sha256 `3fd31510…`，直连 ~1.47 MB/s | facts.md
- [2026-12-18] **r474–r483 旧包已交付，待实机验收** | r483 群聊外观跟随助手（`e47409fa`，run#483，sha256 `98f9b85d…`）；r482 续接/自动@/游戏室/图标/闪退（`cc22731b`，run#482，sha256 `bcbc5aa4…`）；r475 改稿（`54ff7e05`，run#481）；r474 宠物放归等（`1ff22ca8`，run#474，sha256 `35ca70d2…`） | facts.md

## 下一步

- 实机验收 r487 群聊归属修复（温叙安/各模型发言各有头像昵称；host 纯表情包回复带头像昵称）
- 实机验收 r486 流光彗尾加载图标（RabbitLoadingIndicator 28/32dp 加载行 + 通知/灵动岛 8 帧每 250ms 旋转）
- 实机验收 r484 六项需求（细节见 facts.md 或 handoffs/r484六项需求交付.memo.md）
- 实机验收旧账 r483/r482/r475/r474；批次 4 尾项 + 封面音乐素材；离开游戏页后游戏会话残留可加页面销毁兜底 endGameRoom

## 最近快照

- [2026-12-19 18:50] handoffs/r486星轨加载图标改流光彗尾交付.memo.md — active
- [2026-12-19] handoffs/r484六项需求交付.memo.md — absorbed
- [2026-12-19] handoffs/r483交付与六项需求待开工.memo.md — absorbed
- [2026-12-18 22:21] handoffs/r482群聊游戏室续接与图标闪退.memo.md — absorbed
- [2026-12-18 00:32] handoffs/r475群聊改稿与游戏室交付.memo.md — absorbed
