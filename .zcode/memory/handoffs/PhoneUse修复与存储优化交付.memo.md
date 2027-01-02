---
summary: PhoneUse修复与存储优化交付
created: 2027-01-02 23:45
updated: 2027-01-02 23:45
status: active
---

# PhoneUse修复与存储优化交付

## Summary

本窗口从 `/recall` 载入 r497/r498 快照起步，用户追问「不用旧手机/不租服务器刷小红书」→ 调研官方 RikkaHub Phone Use 并移植进 custom-2.5.6（应用内无障碍服务，硬白名单小红书/抖音/微博 + type/long_press 审批）交付 r499/r500；按用户实测反馈修 r502（审批/结束自动切回 Sonder、press back 自愈、open_app 轮询重试），r501 精简本地工具页 9 处二改说明为一句；r503 交付存储管理优化（引用保护头像/背景/聊天引用、分级清理、手机操作截图分类，HTML 预览经用户确认）。抖音声音/封面问题记录为下一步评估项。

## Done

- **官方 Phone Use 调研**：确认 rikkahub/rikkahub master 已有 Phone Use（commit 25b70392；应用内 `PhoneUseAccessibilityService` + 单个 `phone_use` 工具 + GestureIndicator + LocalToolOption.PhoneUse + AssistantLocalToolPage 开关，仅 github flavor、Android 11+；官方黑名单+悬浮窗前置）。本 fork 有 LocalToolOption/LocalTools/AssistantLocalToolPage/FilesManager，缺 phoneuse 包/flavor/后台悬浮窗。
- **r499 移植（`9383d735`，14 文件 +1261/−1）**：新增 `phoneuse/{PhoneController,PhoneUseAccessibilityService,GestureIndicator}.kt` + `PhoneUseTool.kt` + `res/xml/phone_use_accessibility.xml` + bools（v30 true）+ Manifest service + 中英 strings；LocalToolOption.PhoneUse、LocalTools 21 参数（FilesManager 存 screenshot、PhoneUseManager）、AppModule 单例、AssistantLocalToolPage「手机操作（Phone Use）」开关与无障碍引导；无 flavor，用 ensureNotSelf 替代悬浮窗闸门。
- **白名单与审批**：硬白名单 `com.xingin.xhs`/`com.ss.android.ugc.aweme`/`com.sina.weibo`；open_app/list_apps 只认白名单；所有读屏/操作前检查全部可见窗口包名，非白名单即拒且不返回内容；通知栏/最近任务禁用；`type`/`long_press` 走 `Tool.needsApproval`。
- **r500（`ea7eca3c`）**：审批时用户切回 RikkaHub 点确认后自动 `resumeAllowedAppAfterApproval` 重开被操作应用 + capture 刷新节点，解决 ensureNotSelf 拒绝。
- **r501（`38ad003f`）**：本地工具页 9 处硬编码二改说明改一句（手机操作/语音条/一起听/共同阅读/共读自动学习/纪念日/App 锁名单/定闹钟/心里话），资源类 4 处本来就一句未动。
- **r502（`3e4d5ff9`，5 文件 +92/−10）**：用户实测修复——①审批等待/生成结束自动切回 Sonder（PhoneUseManager markUsed/consumeUsed + ChatService.onSessionGenerationFinished 检测 pending phone_use 或 used 且当前在白名单应用 → controller.openApp(context.packageName)）；②press back 退出到桌面/RikkaHub 时 `reopenLastAllowedApp` 自动重开上一允许应用；③open_app 轮询 `waitForAppVisible`（4s + 重试 2.5s）解决启动途中系统界面/读不到；④审批回应用改用 waitForAppVisible；⑤tool 描述补自动回 RikkaHub/press home。截图 displayName 改 `PHONE_USE_SCREENSHOT_NAME="phone_use_screenshot.jpg"`。
- **r503 存储管理优化（`7ba03a57`，6 文件 +733/−112）**：新增 `FileReferenceScanner`（Koin single；`settingsFlowRaw.first()` 读全局 userAvatar + 各助手 avatar/userAvatar/background → lockedLabels；`MessageNodeDAO.getMessageBlobsContainingAfter` 按 id 游标分页扫 message_node.messages 中 upload/引用）；重写 `SettingFilesPage`（统计卡、筛选 chips 全部/使用中/未引用/手机截图、徽标+🔒锁定不可删、删除确认、清理面板三组：安全未引用/聊天图片二次确认/手机操作截图、扫描失败禁用操作）；Phone Use 新截图归 PHONE_SHOT（旧 screenshot.jpg 仍归聊天图片）。
- **预览稿**：`.zcode/v2/visualizations/storage-optimize/`（preview.html + 3 张 412×860@2x 截图 + gallery）；宿主 `D:/zcode项目存储文件/.zcode/v2/visualizations/storage-optimize-gallery.html`；用户 2027-01-02 确认「预览稿没问题」后落码。
- **交付台账**：r503 CI run#503(id `53274078004`) success；APK `app-arm64-v8a-dist-r503.apk` 68,202,342 B sha256 `d4f3303072c258557ff0b828da8cda3a42eadb373903b16386cb5162521ff3a7`（universal 78,836,270 B sha256 `f6dbb32b…`；x86_64 68,890,694 B sha256 `dc4a4137…`）；测速 direct 154.1KB/s(200)、ghproxy.net 105.8KB/s(200)、gh-proxy.com 35.7KB/s(200)、ghfast 000；本地 compileDistKotlin 4m49s/3m49s。记忆同步 `be821474`。
- **抖音反馈（待办，未改码）**：刷抖音听不到声音、只能截封面页。

## Decisions

- 放弃旧手机/外接 PC MCP（无常开笔记本、不租服务器），采用主手机内嵌无障碍 Phone Use（直接移植官方实现）。
- 官方黑名单不满足「不开放全部界面」→ 硬白名单仅小红书/抖音/微博，所有动作前校验可见窗口包名；`type`/`long_press` 走工具审批，通知栏/最近任务禁用。
- 审批/任务结束自动切回 Sonder：pending phone_use 无条件切；正常结束/取消仅当前在白名单应用才切（不抢用户别的 App）；审批确认后自动回被操作应用继续；press back 误退自动重开；open_app 轮询等待重试；press home 仅回手机桌面。
- 存储清理第一版（用户确认预览）：引用保护+分级清理+手机截图手动分类；不做自动删历史消息、不压缩图片、不迁移头像背景；头像/背景锁定永不可删；未引用安全清理；聊天图片清理保留头像背景但旧消息图失效且二次确认；手机操作截图一键清全部；新截图以 displayName `phone_use_screenshot.jpg` 归类，旧 `screenshot.jpg` 归聊天图片。
- 抖音：无障碍+takeScreenshot 无音频能力；需 MediaProjection AudioPlaybackCapture+ASR（系统授权、抖音可能禁内录），视频帧疑似视频层抓不到；本轮只记录待评估。

## Pitfalls

- 审批自动跳 Sonder 的挂点在 `ChatService.onSessionGenerationFinished`：GenerationLoop 停在 pending 后该回调仍触发（currentMessages 含 pending tool），此时用 `controller.openApp(context.packageName)` 经无障碍服务把 RikkaHub 拉回前台；审批确认后 RikkaHub 在前台会使 ensureNotSelf 拒绝，必须 `resumeAllowedAppAfterApproval` 重开应用+等待可见+重新 capture（旧 AccessibilityNodeInfo 会失效）。
- `open_app` 固定 1.5s 延迟不够：启动途中可能是桌面/系统界面/无窗口，必须轮询 `visiblePackages` 等目标白名单包稳定（4s + 重试 2.5s）；`press back` 退出到桌面/RikkaHub 需自动重开 lastAllowedPackage。
- 存储页原 `deleteAll/deleteOlderThan/delete` 不看引用会误删同目录头像/背景/聊天图；逐文件调用 `hasFileReference` 全表扫描太慢，改用 `MessageNodeDAO` 按 id 游标分页扫描一次；锁定的头像/背景引用取 `settingsFlowRaw.first()` 而非未加载的 settingsFlow.value；扫描未完成/失败禁用删除清理。
- 新 Phone Use 截图必须用 `PHONE_USE_SCREENSHOT_NAME` displayName 才会归 PHONE_SHOT；旧文件仍归聊天图片；删除已引用文件不回写旧消息（旧消息裂图，已二次确认）。
- HTML 预览主界面筛选 chips 会被下方网格 flex 压缩消失：`.summary/.chips` 加 `flex: 0 0 auto`；无头 Edge 截图需轮询落盘 + ASCII 工作目录。
- 本窗口 git commit 时有 `error: Could not read 74b6c7cd…` 提示但提交成功且内容完整（非致命）。

## Next

1. 实机验收 r503：①Phone Use 刷小红书审批自动跳 Sonder、确认后回 XHS 继续；刷完/取消自动回 Sonder；按返回自愈；打开应用遇系统界面自动重试；②文件管理页统计卡/筛选 chips/徽标；头像背景带🔒不可删；清理未引用文件、全部手机操作截图、聊天图片（二次确认，旧消息图失效）；③旧 screenshot.jpg 归聊天图片、新截图归手机操作截图。
2. 抖音待办：听不到声音/只能截封面页 → 评估 MediaProjection 抓帧 / AudioPlaybackCapture+ASR（系统授权、抖音可能禁内录）；短期靠文案/评论/字幕，可先试 tap 播放→wait→screenshot。
3. 旧验收与旧账：r501 本地工具一句说明、r498（唤醒卡片/白纸/日期/话题）、r497（ANR）、r496（唤醒确认/取消终态）；荣耀 100 Pro 掉帧需 adb 帧数据；补跑单测（debug 缓存混根）、UI 静止滑动帧数据、profile 滑动条、花园玫瑰暂缓、r494 安全模式入口；facts/decisions/lessons 超 120 行待 `/handoff tidy`。

## Refs

- 提交：r499 `9383d735`、r500 `ea7eca3c`、r501 `38ad003f`、r502 `3e4d5ff9`、r503 `7ba03a57`；记忆同步 `f993ce21`/`becbe163`…`be821474`。
- CI：run#499 id `53164910387`；run#500 id `53165744190`；run#501 id `53259381219`；run#502 id `53272999211`；run#503 id `53274078004`（均 success）。
- APK：https://github.com/luobo240524/rikkahub/releases/download/custom-build/app-arm64-v8a-dist-r503.apk （68,202,342 B sha256 `d4f3303072c258557ff0b828da8cda3a42eadb373903b16386cb5162521ff3a7`）。
- 预览稿：`.zcode/v2/visualizations/storage-optimize/`（preview.html、shots.mjs、make-gallery.mjs、shot-main/clean/confirm.png、gallery.html）；宿主 `D:/zcode项目存储文件/.zcode/v2/visualizations/storage-optimize-gallery.html`。
- 关键文件：`app/.../phoneuse/{PhoneController,PhoneUseAccessibilityService,GestureIndicator}.kt`、`data/ai/tools/local/PhoneUseTool.kt`、`data/ai/tools/local/LocalTools.kt`、`data/db/dao/MessageNodeDAO.kt`、`data/files/FileReferenceScanner.kt`、`ui/pages/setting/SettingFilesPage.kt`、`ui/pages/assistant/detail/AssistantLocalToolPage.kt`、`service/ChatService.kt`、`di/AppModule.kt`、`res/xml/phone_use_accessibility.xml`、`res/values{-v30,}/bools.xml`。
- 旧快照：`handoffs/r497 ANR修复与r498界面改版.memo.md`（本次标 absorbed）；归档 r482/r483/r484/r486（absorbed 超 14 天）。
