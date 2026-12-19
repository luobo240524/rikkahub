---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2026-12-19
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2026-12-19] **r486 流光彗尾加载图标已交付，待实机验收** | RabbitLoadingIndicator 改方案 A（底环 0.2 + 五角星 2.4s 呼吸 + 120° 渐隐彗尾 sweepGradient 光点 1.6s/圈）；通知/灵动岛 `ic_stat_sonder_0..7` 重画（底环 0.3 + 每帧 6 段 20° 渐隐弧 + 光点） | commit `92920152`，CI run#486(50449235048) success，APK `app-arm64-v8a-dist-r486.apk` sha256 `49a0032e…`，直连 ~856KB/s | facts.md
- [2026-12-19] **r484 六项需求已交付，待实机验收** | ①群聊用户表情包 ②模型/助手/用户引用回复 ③星轨旋转加载+生成/灵动岛通知小光点按帧旋转 ④群聊轮结束自动生成标题 ⑤guest 不串到 host(输入转 USER+主聊天 guest 头像名字/说话人分组) ⑥游戏邀请单入口选择 | 远端 `edfe734d`+`506c182f`(head)，CI run#485(50438093908) success，APK `app-arm64-v8a-dist-r485.apk` sha256 `3fd31510…`，直连 ~1.47 MB/s | handoffs/r484六项需求交付.memo.md
- [2026-12-18] **r483 已交付，待实机验收** | 群聊去掉独立背景预设/逐成员气泡色；气泡材质(玻璃/默认等)/宽度/形状/配色/字体与聊天背景全部跟随当前助手(复用 ChatMessage + AssistantBackground)；旧群聊 JSON 字段兼容忽略 | commit `e47409fa`，CI run#483(50323868128) success，APK `app-arm64-v8a-dist-r483.apk` sha256 `98f9b85d…` | facts.md
- [2026-12-18] **r482 已交付，待实机验收** | 群聊续接/自动@接话/停止/踢人/背景气泡色/Markdown+SVG/共用表情包/唤醒自发群聊/状态备注；游戏室邀请卡+接受拒绝+续玩+聊天记录+工具；通知图标换 Sonder；animation-core 1.13.1 修 NaN 闪退 | 远端 `cc22731b`，CI run#482(50304945940) success，APK `app-arm64-v8a-dist-r482.apk` sha256 `bcbc5aa4…` | handoffs/r482群聊游戏室续接与图标闪退.memo.md
- [2026-12-18] **r475 改稿已合入远端** | 群聊当前对话内绑定/邀请卡/结束折叠卡/顺序三模式+主动性四档/零提示词；撤模型守卫；游戏室每助手开关+✨菜单+记录卡；发现页/下拉共用；另一窗口完成 Sonder 改名/星轨图标 v3/dist 修复并合入 | 远端 `54ff7e05`（CI run#481 success） | handoffs/r475群聊改稿与游戏室交付.memo.md（absorbed）
- [2026-12-17] **r474 旧包已交付待验收** | 宠物放归/上下文用量构成等；commit `1ff22ca8`，APK `app-arm64-v8a-dist-r474.apk` sha256 `35ca70d2…` | facts.md

## 下一步

- 实机验收 r486 流光彗尾加载图标（RabbitLoadingIndicator 28/32dp + 通知/灵动岛 8 帧）
- 实机验收 r484 六项需求（先读 handoffs/r484六项需求交付.memo.md）：群聊用户表情包 / 全员引用回复 / 星轨旋转加载与灵动岛图标 / 群聊自动标题 / guest 不串到 host / 游戏邀请收纳
- 实机验收 r483（群聊外观跟随助手）+ r482（续接/自动@/游戏室/图标/闪退）+ r474/r475 旧账
- 批次 4 尾项 + 封面音乐素材；如系统返回离开游戏页后游戏会话残留，可加页面销毁兜底 endGameRoom

## 最近快照

- [2026-12-19] handoffs/r484六项需求交付.memo.md — active
- [2026-12-19] handoffs/r483交付与六项需求待开工.memo.md — absorbed
- [2026-12-18 22:21] handoffs/r482群聊游戏室续接与图标闪退.memo.md — absorbed
- [2026-12-18 00:32] handoffs/r475群聊改稿与游戏室交付.memo.md — absorbed
- [2026-12-17 23:30] handoffs/r474改稿预览待确认.memo.md — absorbed
- [2026-12-17 21:30] handoffs/r474五项优化落地待验收.memo.md — absorbed
