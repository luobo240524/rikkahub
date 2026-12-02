# Context

这次有 6 项：①内心世界去封面（入口即四功能，我的世界封面不动）②内心世界/我的世界等 WebView 页切换不跳屏、更丝滑 ③气泡接 Kyant0/AndroidLiquidGlass ④「话题」记忆可建文件夹、助手能收纳 ⑤修「模型从来不做梦」⑥助手能抽信箱碎碎念、能读留灯内容。

调研结论：内心世界封面是 `inner-world/cover.html`，入口默认 `cover`；两套世界都是「多 HTML + loadUrl」，内心世界没有 WebView 池、主题/安全区在首帧后才注入、固定浅色底，是跳屏主因。当前气泡玻璃是 Haze 2.0（`BubbleOptics.kt` 已在 r231 删除）；AndroidLiquidGlass 已重构为 Maven Central 的 `io.github.kyant0:backdrop:2.0.1`，折射仅 API 33+。「话题」目前只是 `/topics` 目录分组，没有文件夹实体。做梦 Worker 有三处硬伤：冷启动可能读到 `Settings.dummy()` 后静默 return、每次启动 `REPLACE` 会取消到点任务、快速模型没配/JSON 解析失败都无日志静默跳过。`world_read` 只给灯数和碎碎念条数，读不到正文，也没有抽信箱动作。

你没回答选型问题，按推荐默认执行：新增独立「液态玻璃」材质、梦注入聊天上下文、文件夹做成一等实体（DB 41→42）。

# 0. UI 预览先行（项目硬规则）

先出 2 张 HTML 高保真预览到 `.zcode/v2/visualizations/r400-folder-glass/`：
- 记忆页「话题」文件夹：+ 菜单（新建记忆/新建文件夹）、文件夹分组、空文件夹、新建文件夹弹窗、文件「移动到文件夹」弹层。
- 气泡液态玻璃：浅色/深色聊天页各一组（CSS 近似折射+高光+色散），标明「实机由 Backdrop AGSL 渲染，图仅定版式/浓淡」。
用本机 Edge 无头起 localhost 截图自检后贴给你；**确认后才写 Compose 代码**。去封面与切换动效不单独出静态图，随 APK 验收。

# 1. 内心世界去封面

- 删 `app/src/main/assets/inner-world/cover.html`，清理 `iw.css` 的 `.iw3-cover*` 死样式。
- 默认入口 `cover` → `home`：`RouteActivity.kt` 的 `Screen.InnerWorld.page`、`InnerWorldPage.kt` 的 `initialPage`。
- `home.html:14` 返回按钮去掉 `href="cover.html"`，`aria-label` 改「返回」；`iw.js` 无桥兜底不再 `IW.nav('cover')`（改为无历史时 no-op）。
- `home` 是四张卡聚合页（心潮·调频/念头/驱力·键盘/TA 的梦）+ 情绪星图长卡，即「入口即四功能」；「我的世界」`cover` 与 `WorldPage` 一律不动。

# 2. 切换丝滑不跳屏

**内心世界**
- 新增 `InnerWorldWebViewPool`（照 `WorldPage.kt` 的单槽池）：离开路由只 detach 回池，再进直接复用渲染画面；桥的 `themeLabel/safeTopCss` 改为可更新字段，主题/安全区变化时同步。
- 首帧前注入主题：内层 URL 带 `?theme=<label>&safeTop=<px>`，`iw.js` 在 `<head>` 阶段同步 `applyTheme()` 并写 `--safe-top`，不再等 `getState` 返回才上色/下移顶栏。
- 底色跟随主题：`InnerWorldPage` 的 Box/WebView 背景从固定 `#EDF2FA` 改为 `rememberDiscoverTheme().scaffoldBg`，深色主题不再闪浅蓝。
- 页内淡出/淡入：`iw.js` 的 `IW.nav/back` 加 180ms body 淡出 + 150ms 去抖锁；新页 body 从 0 双 rAF 淡入；CSS 支持 `prefers-reduced-motion` 时直切；系统返回分支补淡入恢复。
- `getState` 按页裁剪：`say/trail` 只给 `stars`，`marks` 只给 `radio/stars`，其余页不再扫 3 个会话词频与 24h 脉冲轨迹，缩短空白期。

**我的世界**
- 只补过渡缺口：`envelope.html`、`postoffice.html` 加与其它页同款的 280ms body 淡出/淡入；路由进入/退出改淡入淡出，不再整页滑入+缩放到 0.7。
- `WorldPage` 的池化/深链/返回逻辑不动。

**路由**
- `RouteActivity.kt` 给 `Screen.YourWorld`、`Screen.InnerWorld` 单独加 `NavDisplay.transitionSpec` + `popTransitionSpec`（fade 180–220ms），全局转场保持不动，避免影响全 App。

# 3. 液态玻璃气泡（Backdrop）

- 依赖：`gradle/libs.versions.toml` + `app/build.gradle.kts` 引入 `io.github.kyant0:backdrop:2.0.1`（Maven Central，Apache-2.0）；先跑 `:app:dependencies` 确认 Compose 未被抬到与 BOM/material3 冲突的版本。
- 新材质 `bubbleMaterial = "backdrop"`（界面名「液态玻璃」）：`AssistantBasicPage` 下拉加一项 + 中英文字符串；旧 frost/glass/droplet 完全不动。
- 渲染：`ChatPage` 建 `rememberLayerBackdrop()` 挂在 `AssistantBackground` 上，经 `ChatList` 传到 `ChatMessage`/`MessagePartsBlock`；`backdrop` 材质且 API 33+ 时用 `Modifier.drawBackdrop(shape = 气泡形状, effects = { vibrancy(); blur(...); lens(...) })`，低版本/API<33 自动回退现有 `hazeGlass` 水珠样式。保留现有气泡形状、`animateContentSize`、点击/引用/编辑、美化描边与贴纸；Backdrop 的 Highlight/Shadow 与现有扫掠亮边二选一，避免双边框。
- 性能保护：沿用 `blurAllowed`/`lowPerfAutoDowngrade`；backdrop 只采样聊天背景层，不采样列表自身；长列表/流式生成时仍可降级。

# 4. 「话题」记忆文件夹

- 新表 `memory_folder`（`assistant_id + path` 主键，`title/sort_order/created_at`），DB `41`→`42`，新增 `MemoryFolderEntity`、`MemoryFolderDAO`、`Migration_41_42`，注册进 `AppDatabase`/`AppDatabaseFactory`，构建导出 `42.json`。备份是整库快照，自动包含。
- `MemoryRepository`：`getFoldersFlow/getFolders/createFolder/deleteFolder(仅空夹)/moveFile(带 ifVersion 乐观锁，目标存在则冲突)`；文件夹路径只允许 `/topics/<名称>`（可多级），与现有 `.md` 路径校验分开。
- UI：顶栏 + 改为菜单「新建记忆 / 新建文件夹」；`AssistantMemoryPage` 分组改为「文件夹表 ∪ 文件目录」，空文件夹显示占位；文件操作菜单加「移动到文件夹」（可选已有夹或新建）；文件夹组可删除空夹。
- 助手工具：`memory_folder_create(path,title?)`、`memory_move(from_path,to_path,if_version)`；`memory_list` 同时返回 folders；`MemoryPrompts` 布局说明补 `/topics/<folder>/<file>.md` 与「同类话题先建夹再收纳」。
- `AssistantDetailVM` 增加 folders StateFlow 与 create/move/delete 方法。

# 5. 做梦 Bug

- `MorningDreamWorker`：
  - 设置读取改 `settingsFlow.first { !it.init }`（带 15s 超时+日志），杜绝冷启动拿到 dummy 后静默 return。
  - 快速模型 `fastModelId` 找不到时回退 `chatModelId`；仍无模型则打日志。
  - 调度改 `ExistingWorkPolicy.KEEP`；新增「启动补跑」：07:30–12:00 之间启动且今天没梦→立即跑一次，自续期仍排下一个 07:30（避免启动时把到点任务 REPLACE 掉）。
  - 睡眠窗口固定为「昨天 23:00–今天 07:00」，不再用执行时刻反推；只看最近 5 个会话的判定保留。
  - 模型输出先剥 ```json 围栏/前后解释再取 `{...}` 解析；解析失败/空文本打日志，不再静默；所有 skip 原因（开关关/已梦/夜里醒着/无原料）加 debug 日志。
- 梦注入：`InnerWorldRecorder` 加 `latestDream(subject)`；`ChatService` 在尾部动态块（cacheFriendly）与旧 system 注入分支都加「【昨夜的梦】」，24h 内有效，措辞要求被问起才自然讲、不主动复述。

# 6. 信箱碎碎念与留灯读取

- `world_read` 扩参数：`action = snapshot | thoughts | lights | mailbox_draw`（默认 snapshot）、`limit`(1–50)、`author = all|user|assistant`、`include_drawn`(bool)。
- `thoughts`：返回 id/作者/内容/心情/时间/是否已抽，按时间倒序；`lights`：返回亮/熄灯及内容、作者、点灯/熄灭时间；`mailbox_draw`：调用现有 `drawFromMailbox`（随机未抽、抽完重置），返回抽到的碎碎念，并在提示词里约束「用户让你抽/你确实想翻信箱时才用，别刷」。
- `WorldRepository` 补 `getLightsSnapshot`（DAO 已有 `getByAssistant`）；`WORLD_PROMPT`/工具 description 同步说明可读正文、可抽信箱。

# 关键文件

- 内心世界：`assets/inner-world/{cover,home,iw.js,iw.css}`、`ui/pages/innerworld/{InnerWorldPage,InnerWorldJsBridge}.kt`、`RouteActivity.kt`
- 我的世界：`assets/your-world/{envelope,postoffice}.html`、`ui/pages/world/WorldPage.kt`
- 气泡：`ChatPage.kt`、`ChatList.kt`、`ChatMessage.kt`、`AssistantBasicPage.kt`、`Assistant.kt`、`gradle/libs.versions.toml`、`app/build.gradle.kts`
- 记忆：`data/db/{AppDatabase,AppDatabaseFactory}.kt`、新 `MemoryFolderEntity/DAO/Migration_41_42`、`MemoryRepository.kt`、`MemoryTools.kt`、`MemoryPrompts.kt`、`AssistantDetailVM.kt`、`AssistantMemoryPage.kt`
- 梦/世界工具：`MorningDreamWorker.kt`、`ChatService.kt`、`InnerWorldRecorder.kt`、`WorldTool.kt`、`WorldRepository.kt`

# 验证

1. 预览图自检后交你确认（文件夹 UI、玻璃气泡）。
2. `powershell -NoProfile -ExecutionPolicy Bypass -File tools/gradlew-ascii.ps1 :app:compileDistKotlin` 编译通过。
3. `... :app:testDebugUnitTest`：新增文件夹路径/移动冲突、梦境 JSON 解析的单测；现有 Drive/MemoryRecall 测试保持全绿。
4. 实机/模拟器清单：内心世界进入即四卡、返回直接退出；两世界切页无白闪/顶栏不跳；DB 升级 41→42 后旧记忆正常且可建夹/移动；做梦 Worker 日志出现且梦页有内容；助手 `world_read` 能读碎碎念/留灯正文并抽信箱；液态玻璃在 Android 13+ 生效、低版本回退正常。
5. 你点头后再按项目流程提交/出包（不擅自 push）。