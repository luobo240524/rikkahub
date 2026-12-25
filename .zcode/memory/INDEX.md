---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2026-12-25 22:35
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2026-12-25] **r492 聊天内生图与小手机模式收纳已交付，待实机验收** | 每助手新增生图开关（默认关，仅小手机模式）：用户面板写提示词在当前对话生图（提示词+图片作为用户消息插入，answer=false）、助手 generate_image 工具（独立助手图片气泡带提示词）；消息分条/语音波纹按钮设置移入小手机模式且长文强制关闭；旧独立生图页入口随小手机+开关门控 | commit 5041a6b0（父 95f1a201），CI run#492(51798491535) success，APK app-arm64-v8a-dist-r492.apk sha256 189df43e…，gh-proxy 20.0KB/s | facts.md / handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- [2026-12-24] **r490 五项反馈修复已交付，待实机验收** | 日记本去红书签 + 条目空白格线/悬挂缩进/间距；修 Who the user is（profile.md 超长正文 394926px）闪退（matchParentSize→drawBehind）；修未设助手模型时新对话选模型不生效（override 先写内存态）；游戏室结束状态清理 + 助手 `game_room_end` 工具 + 聊天记录卡「结束游戏」按钮 + 离页兜底；潮汐蛟龙成熟体/放归卡回退幼年图集 | commit `71a77651`，CI run#490(51376141841) success，APK `app-arm64-v8a-dist-r490.apk` sha256 `7b8ac367…`，gh-proxy 18.2KB/s | facts.md / handoffs/r490五项反馈修复交付.memo.md
- [2026-12-20] **r489 记忆界面改版为日记本已交付，待实机验收** | 去封面直入目录；目录/分册 HorizontalPager + 右侧索引签；分册内按日期时间线 + 32sp 行网格对齐横线；英文花体 Great Vibes 日期；话题分册 chips；纸页阅读/编辑（页内完成）+ 同分册文件左右翻篇；齿轮进「本子设置」附页；MemoryFilePage 工具入口复用同一套组件 | commit `c57b4839`，CI run#489(50640897822) success，APK `app-arm64-v8a-dist-r489.apk` sha256 `8a0d1c90…`，直连 ~60KB/s | facts.md / handoffs/r489记忆日记本界面交付.memo.md
- [2026-12-19] **r487 群聊 host 回复归属 + r488 真心话大冒险骰子改版已交付，待实机验收** | r487 host 回复强制新建助手消息 + 纯表情包补空元数据 Text；r488 骰子舞台轮流掷骰、点数小选真心话/大冒险、游戏页启动壳/串行队列/超时 25s | CI run#487/#488 success，APK r487/r488 已交付 | facts.md
- [2026-12-19] **r486 流光彗尾加载图标与 r484 六项需求已交付，待实机验收** | r486 加载/通知星轨彗尾图标方案 A；r484 群聊用户表情包/引用回复/星轨旋转/自动标题/guest 分组/游戏邀请单入口 | CI run#486/#485 success | facts.md
- [2026-12-18] **r474–r483 旧包已交付，待实机验收** | r483 群聊外观跟随助手（`e47409fa`，run#483）；r482 续接/自动@/游戏室/图标/闪退（`cc22731b`，run#482）；r475 改稿（`54ff7e05`，run#481）；r474 宠物放归等（`1ff22ca8`，run#474） | facts.md

## 下一步

- 实机验收 r492 聊天内生图（用户/助手生图、提示词+图片消息、助手独立图卡、取消中断、长文收纳与旧入口门控）——详见 handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- 实机验收 r490 五项（日记本排版/无红书签、Who the user is 不闪退、未设模型可选模型、游戏室结束与按钮、潮汐幼年图）——详见 handoffs/r490五项反馈修复交付.memo.md
- 实机验收 r489 记忆日记本、r487/r488、r486、r484 及旧账 r483/r482/r475/r474（facts.md）
- 若 profile.md 等超长文件打开仍卡顿可评估 `MemoryDiaryBody` 改 LazyColumn；批次 4 尾项 + 封面音乐素材

## 最近快照

- [2026-12-25 22:35] handoffs/r492聊天内生图与小手机模式收纳交付.memo.md — active
- [2026-12-24 00:14] handoffs/r490五项反馈修复交付.memo.md — active
- [2026-12-23 23:16] handoffs/r489记忆日记本界面交付.memo.md — absorbed
- [2026-12-20 20:26] handoffs/r487群聊修复与r488骰子游戏室交付.memo.md — absorbed
- [2026-12-19 18:50] handoffs/r486星轨加载图标改流光彗尾交付.memo.md — absorbed
- [2026-12-19] handoffs/r484六项需求交付.memo.md — absorbed
- [2026-12-19] handoffs/r483交付与六项需求待开工.memo.md — absorbed
