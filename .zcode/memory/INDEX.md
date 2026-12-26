---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2026-12-25 22:56
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2026-12-26] **r494 启动 ANR 防护与诊断已交付，待实机验收** | WebServerService 依赖/Ktor 启停移出主线程；ANR 主线程堆栈导出、启动打点、主线程 watchdog、最大消息行/DB 统计；启动 WAL checkpoint + journal_size_limit；安全模式入口修复（intent-filter + 图标 + 关于页长按 Logo） | commit 878d8893（tree 1ead7412，本地 21543670 同 tree），CI run#494(51897669365) success，APK app-arm64-v8a-dist-r494.apk sha256 4e18ae44…，ghproxy.net ~186–304KB/s | facts.md / handoffs/r494启动ANR防护与诊断交付.memo.md
- [2026-12-25] **r492 聊天内生图与小手机模式收纳已交付，待实机验收** | 每助手生图开关（默认关，仅小手机模式）：用户面板写提示词在当前对话生图（提示词+图片作为用户消息插入，answer=false）、助手 generate_image 工具（独立助手图片气泡带提示词）；消息分条/语音波纹按钮设置移入小手机模式且长文强制关闭；旧独立生图页入口随小手机+开关门控 | commit 5041a6b0（父 95f1a201），CI run#492(51798491535) success，APK app-arm64-v8a-dist-r492.apk sha256 189df43e…，gh-proxy 20.0KB/s | facts.md / handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- [2026-12-24] **r490 五项反馈修复已交付，待实机验收** | 日记本去红书签+条目格线/悬挂缩进；修 profile.md 超长闪退（matchParentSize→drawBehind）；未设模型选模型生效；游戏室结束入口/兜底；潮汐蛟龙回退幼年图集 | commit 71a77651，CI run#490 success，APK app-arm64-v8a-dist-r490.apk sha256 7b8ac367… | facts.md
- [2026-12-20 及更早] **旧包待实机验收** | r489 日记本界面、r487 host 归属、r488 骰子游戏室、r486 流光彗尾图标、r484 六项群聊体验、r483 外观跟随助手、r482 续接/游戏室、r475/r474 改稿等 | facts.md

## 下一步

- 实机验收 r494：冷启动/完全杀进程重开是否还 ANR；长按图标能否进安全模式；设置→关于长按顶部 Logo 能否进安全模式。若再卡/崩：进安全模式导出诊断，发回含 `ANR-TRACE`、`MainStall`、`StartupTiming`、`ChatLoad`、`最大消息行` 的报告；重点看 275KB 消息行的构成（大文本/工具输出还是 base64）。
- 实机验收 r492 聊天内生图（用户/助手生图、提示词+图片消息、助手独立图卡、取消中断、长文收纳与旧入口门控）——详见 handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- 实机验收 r490 五项及旧账 r489/r487/r488/r486/r484/r483/r482/r475/r474（facts.md）
- 待确认/后续：记忆日记本 profile.md 滑动条恢复（FastScrollbar 预览 `.zcode/v2/visualizations/memory-scrollbar/` 待确认）；花园玫瑰随机多色/自然手扎花束/world_read 附花卉图（用户暂缓，预览 `.zcode/v2/visualizations/r492-garden-bouquet/`）；UI 卡顿待设备/特效信息实测优化；profile 超长文件卡顿可评估 LazyColumn

## 最近快照

- [2026-12-26 12:52] handoffs/r494启动ANR防护与诊断交付.memo.md — active
- [2026-12-25 22:35] handoffs/r492聊天内生图与小手机模式收纳交付.memo.md — absorbed
- [2026-12-24 00:14] handoffs/r490五项反馈修复交付.memo.md — absorbed
- [2026-12-23 23:16] handoffs/r489记忆日记本界面交付.memo.md — absorbed
- [2026-12-20 20:26] handoffs/r487群聊修复与r488骰子游戏室交付.memo.md — absorbed
- [2026-12-19 18:50] handoffs/r486星轨加载图标改流光彗尾交付.memo.md — absorbed
