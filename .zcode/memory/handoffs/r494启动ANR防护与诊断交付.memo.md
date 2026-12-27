---
summary: r494 启动 ANR 防护与诊断交付
created: 2026-12-26 12:52
updated: 2026-12-26 13:00
status: absorbed
---

# r494 启动 ANR 防护与诊断交付

## Summary

用户反馈 r490 早上多次冷启动卡死/崩溃（约 5 次），安全模式「修复」后 WAL 从 301MB 降到 0.7MB 但仍会卡；诊断只有退出原因，没有 ANR 主线程堆栈。r494 做三件事：①把 `WebServerService` 启动时的 `WebServerManager`（连带整张 ChatService Koin 图）解析与 Ktor 启停移出主线程；②诊断增强：导出 ANR/CRASH 主线程堆栈、启动阶段耗时打点、主线程卡顿 watchdog、最大消息行/DB 统计、启动 WAL checkpoint；③修复安全模式入口（补 `SAFE_MODE` intent-filter + 快捷方式图标 + 设置→关于长按 Logo 隐藏入口）。本地编译通过，CI run#494 success，APK 已交付，待实机验收。

## Done

- **WebServerService 主线程卸载**：`onStartCommand` 中 `startForegroundCompat()` 仍在主线程；`webServerManager`（lazy Koin，首次解析会构造 ChatService 全图）与 `settingsStore.update`/`stopSelf` 移到 `Dispatchers.Default`；`WebServerManager.start/stop` 的端口探测、Ktor `start(wait=false)`/`stop` 移到 `Dispatchers.IO`，`server` 加 `@Volatile`；加 startForeground/resolve/portCheck/ktorStart 耗时日志。
- **诊断**：`SafeModeActivity.exportDiagnostics` 对 reason=ANR/CRASH/CRASH_NATIVE 读 `ApplicationExitInfo.traceInputStream`（20KB 截断）写入报告；新增「最大消息行」前 5（`message_node` 按 `length(messages)` 倒序，带会话标题/part 构成，含 Tool/ServerTool 嵌套大小）；`RikkaHubApp` 启动时若最近退出是 ANR，读取 trace 落 `crash-safe.log`（按时间戳只记一次）；新增 `MainThreadWatchdog`（主线程 >6s 抓主线程栈，10s 冷却）；启动打点 `StartupTiming`（restore/startKoin/total/startWebServer）；`ChatService.initializeConversation` 记录慢加载/大对话；`RouteActivity` 记录首屏 createNew/lastConversationId；启动 IO 线程 `PRAGMA wal_checkpoint(TRUNCATE)`；`AppDatabaseFactory.onOpen` 设 `PRAGMA journal_size_limit=16777216`（query 执行，避免 execSQL 抛错）。
- **安全模式入口**：`RouteActivity` 补 `me.rerere.rikkahub.action.SAFE_MODE` 的 intent-filter（部分桌面只按 action 解析，缺它报“未安装应用”）；`shortcuts.xml` 的 safe_mode 补 `@drawable/ic_stat_sonder` 图标；`SettingAboutPage` 顶部 Logo 改 `combinedClickable`，长按进入 `SafeModeActivity`（不改可见布局）。
- **交付**：远端 commit `878d8893`（父 `8510ab64`，tree `1ead7412`；本地 `21543670` 同 tree，因 GitHub 侧签名/规范化 SHA 不同）；CI run#494（id `51897669365`）success；APK `app-arm64-v8a-dist-r494.apk` 68,137,821 B sha256 `4e18ae44333f49ea5c5804324fba4bd0cc8b09f7aa8d4a71c6096cdcf7384e77`；universal 78,771,749 B sha256 `128efe89b44cd7a61213b88ff0607c0a8a9b2a5d9a6ec844dec332b46abc2f0e`；x86_64 68,826,169 B sha256 `30e5661054bd46aba097b56374bff70c7f6111714eaecfa22bb6aad12f717b58`；测速 ghproxy.net ~186–304KB/s、gh-proxy ~44–103KB/s、ghproxy.cn ~4.3KB/s、direct/ghfast 000；本地 `:app:compileDistKotlin -x :web:buildWebUi` BUILD SUCCESSFUL 4m6s（仅既存 Coil opt-in 警告）。run#493 已取消（诊断 SQL 表名 `conversation`→`ConversationEntity` 修正后重跑）。

## 关键排查结论

- 用户确认生图入口是**独立生图页**，图片作为附件发到聊天：`createChatFilesByContents` 复制到 `files/upload` 并存 `file://` URL，`gen_media` 只存相对路径；**不写 base64 进 `message_node`**，与 DB 膨胀无直接关系。
- 12:11 诊断（安全模式导出）显示：DB 395.8MB，WAL 已 0.7MB（修复生效），`message_node` rows=40149、maxRowLen=281726（275KB）；此前 301MB WAL 是异常大写入/未 checkpoint。275KB 行的构成待 r494 诊断的「最大消息行」确认（可能是大文本/工具输出，不一定是 base64）。
- ANR 记录：`WebServerService` 启动执行 20002ms 超时（10:06:10→10:06:30），10:06:37 关闭、10:06:39 重启后不复现；当时主线程卡点缺堆栈，r494 的 ANR-TRACE/MainStall/StartupTiming 将给出直接证据。

## Decisions

- **主线程卸载**：`WebServerService` 的 `WebServerManager` 解析（连带 ChatService 全图）与 Ktor 启停移到后台线程；`startForeground` 仍留主线程，避免违反 FGS 时限。
- **诊断优先于猜测**：ANR 原因未定位前，不继续盲改业务路径；用 `ApplicationExitInfo.traceInputStream`、`MainStall` watchdog、`StartupTiming` 打点、最大消息行统计拿到直接证据再动刀。
- **安全模式入口不依赖桌面**：补 `SAFE_MODE` intent-filter + 快捷方式图标，并加设置→关于长按 Logo 的隐藏入口；桌面兼容问题不应再阻断急救通道。
- **数据库不自动 VACUUM**：启动只在 IO 线程做 `wal_checkpoint(TRUNCATE)` 并设 `journal_size_limit=16MB`；VACUUM 仍只在安全模式手动执行，避免冷启动额外卡顿。

## Pitfalls

- **`*>` 重定向不要用**：从 Git Bash 调 PowerShell 时 `*>` 会被展开成当前目录文件列表，Gradle 把 `ADAPTATION.md` 等当任务报 `Task not found`；用 `> log 2>&1`。
- **`PRAGMA journal_size_limit` 会返回结果行**：必须 `query(...).use { moveToFirst() }`，`execSQL` 会抛 “Queries can be performed using query or rawQuery methods only”。
- **Room 表名**：`ConversationEntity` 未显式 `tableName`，实际表名就是 `ConversationEntity`，诊断 SQL 不能写 `conversation`。
- **API 推送**：直连/`git fetch` 都被 reset/Empty reply 时，走 `api.github.com` Git Data API；本地 `python` 是商店占位，用现成 Node 脚本 `.zcode/tmp/push-api.mjs`/`push-api-multi.mjs`；推送前 compare 远端 base 确认同名文件未被其他窗口改过。GitHub 侧 commit 带签名/规范化，按原始字段重建 SHA 对不上；tree 一致即可。
- **安全模式入口**：部分桌面（用户实测）长按快捷方式报“未安装应用”；根因之一是 `RouteActivity` 没声明 `SAFE_MODE` intent-filter，已补；另加设置→关于长按 Logo 的隐藏入口。

## Next

1. 实机验收 r494：冷启动/完全杀进程重开是否还 ANR；长按图标能否进安全模式；设置→关于长按 Logo 能否进安全模式。
2. 若再卡/崩：进安全模式导出诊断，发回含 `ANR-TRACE`、`MainStall`、`StartupTiming`、`ChatLoad`、`最大消息行` 的报告；据此决定是否需要：
   - 对 275KB 大行做显示层折叠/截断（大文本/工具输出渲染卡顿）；
   - 对大对话首屏做分页/延迟加载；
   - 进一步拆 `ChatService` Koin 图（若 trace 指向 ChatVM 构造而非 WebServerService）。
3. 旧账：r492 聊天内生图、r490 五项、r489/r487/r488/r486/r484/r483/r482/r475/r474 待实机验收（facts.md）。

## Refs

- 远端 commit：`878d88930459eab1b949a97c980aa25c64896762`（父 `8510ab642d6eabdac5c2ebf88be035e803b7c77b`，tree `1ead7412b8c29c342fad97131a3c8eab6fe426a2`）；本地 `21543670` 同 tree。
- CI：run#494 id `51897669365` https://github.com/luobo240524/rikkahub/actions/runs/51897669365
- APK：https://github.com/luobo240524/rikkahub/releases/download/custom-build/app-arm64-v8a-dist-r494.apk
- 关键文件：`WebServerService.kt`、`WebServerManager.kt`、`MainThreadWatchdog.kt`、`RikkaHubApp.kt`、`SafeModeActivity.kt`、`AppDatabaseFactory.kt`、`ChatService.kt`、`RouteActivity.kt`、`SettingAboutPage.kt`、`AndroidManifest.xml`、`shortcuts.xml`。
