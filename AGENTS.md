# Repository Guidelines

## Project Overview

RikkaHub is a native Android LLM chat client that supports switching between different AI providers
for conversations.
Built with Jetpack Compose, Kotlin, and follows Material Design 3 principles.

## Build, Test, and Development Commands

```bash
./gradlew assembleDebug          # 构建 Debug APK
./gradlew test                   # 运行所有模块的 JVM 单元测试
./gradlew lint                   # 运行 Android Lint
```

本地单测注意：项目目录或 Gradle 缓存路径含中文时，JDK 在 zh-CN Windows（`sun.jnu.encoding=GBK`）下会用 GBK 解码 Gradle 写入的 UTF-8 测试 worker classpath 文件，报「找不到 GradleWorkerMain」。改用 ASCII 盘符运行：

```bash
powershell -NoProfile -ExecutionPolicy Bypass -File tools/gradlew-ascii.ps1 :app:testDebugUnitTest
```

脚本用 `subst` 临时给项目目录与 `GRADLE_USER_HOME` 各挂一个 ASCII 盘符，退出自动清理；路径本来就是 ASCII 时等同于直接调用 `gradlew`。普通编译任务不受该问题影响。

**本地编译必须盯进度（2026-12-06 卡死 155 分钟的教训）**：构建输出重定向到文件，禁止 `| tail` 之类的管道——管道会缓冲到进程结束，中途看不到任何输出。长构建每 1–2 分钟看一次日志尾部：连续 3 分钟没有新的 `> Task`，或日志出现 `Cannot create directory 'S:\daemon\9.6.0'`，说明 Gradle 守护进程的家目录还挂在脚本已删除的临时盘符上，必须 `taskkill` 掉 java 进程、确认 `subst` 无残留映射后用 `--no-daemon` 重跑，不许「再等等」。脚本现已默认注入 `--no-daemon`（显式传 `--daemon` 才保留守护进程），避免脚本退出后留下坏守护进程。

远端构建与 APK 分发：本地无需 JDK。代码推送后运行 `pwsh -File tools/publish-remote-build.ps1`；脚本会重试推送、等待对应提交的 GitHub Actions 构建、从 Release 读取 ARM64 APK，并测速直链和镜像后报告最快可用下载链接及 SHA-256。每次远端构建完成后都应提供测速结果和最快 APK 链接。

### 双线出包与记忆同步（2026-11-27 起，方案 A）

- **侧分支出包拿号**：版本提交照旧推侧分支，用 `workflow_dispatch` 触发构建，该号即版本号
  （`custom-build.yml` 的 push 触发只监听 `custom-2.5.6`，侧分支 push 不构建）。
- **整合推送带 `[skip ci]`**：cherry-pick/merge 回 `custom-2.5.6` 时，**最顶上那笔 commit message 必须带
  `[skip ci]`**（GitHub 按被推送的 HEAD commit 判断）。否则同一份代码会再构建一次、多占一个号（r372 教训）。
  习惯写法：`chore(memory): rNNN 并入 [skip ci]`。工具：
  `powershell -NoProfile -ExecutionPolicy Bypass -File tools/merge-back.ps1 -Version rNNN`。
- **每出完一个版本就同步一次记忆**：构建出包后立刻把 `.zcode/memory/` 的更新（INDEX/facts/handoffs/log）
  提交并**单独推送**一次，另一台设备、另一个窗口 `pull` 就能拿到同样的结论与上下文。
  用 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/push-memory.ps1`：脚本只允许 `**.md`、
  `.zcode/`、`docs/`、`tools/`、`.gitignore` 进提交，发现代码/资源文件混入就中止。
- **为什么必须拆开推**：`paths-ignore` 覆盖 `**.md`、`docs/**`、`tools/**`、`.zcode/**`、
  `.github/workflows/**`、`.gitignore`，只含这些文件的 push 不构建、不占号；一旦和代码混在同一次 push，
  整个 push 就会触发构建。
- `run_number` 在触发瞬间即 +1，**取消或失败都不退号**，所以触发前先确认远端 sha 与本地一致。

### 本机沙箱与网络兜底（2026-12-02 起）

- **本机跑单测要提权**：`tools/gradlew-ascii.ps1` 需要写 `C:\Users\文\.gradle`（工程目录之外）并用
  `subst` 挂 ASCII 盘符，DSH 的 `workspace-write` 沙箱两者都拒（表现为 `找不到可用盘符` 或
  `AccessDeniedException ... .lck`）。跑单测的命令要带 `danger-full-access`（会弹一次审批）；
  只做编译不走 test worker 的任务不受影响。
- **直跑 `gradlew` 报 `Cannot create directory 'S:\daemon\9.6.0'`**：不是磁盘问题。别的窗口用 `gradlew-ascii.ps1`
  跑过构建后,留下的 Gradle 守护进程把家目录记在临时盘符 `S:\`,脚本退出删了映射,直跑的客户端复用它就崩。
  改用同一个脚本跑编译(`… gradlew-ascii.ps1 :app:compileDistKotlin -x :web:buildWebUi`,映射存续期间路径有效),
  或先 `gradlew --stop`。单跑 `:app:kspDistKotlin -x :web:buildWebUi` 约 1 分 20 秒,适合做二分实验(2026-12-05)。
- **`github.com:443` 时通时不通**：典型报错 `Recv failure: Connection was reset` / `Empty reply from server` /
  `Failed to connect ... after 21 s`；而 `api.github.com` 一直可用（`curl --http1.1` 2 秒内 200）。
  注意 `gh` 本机**未登录**，别指望 `gh run list` 那类命令。
- 推送按三条通道依次试：
  1. `git -c http.version=HTTP/1.1 -c credential.helper= -c credential.helper=manager push`，
     重试 20+ 次、每次间隔 10 秒左右；`git fetch` 往往比 push 先成功，fetch 通了通常 push 也快了。
  2. 仍不通 → `tools/push-via-api.py --branch <侧分支> --msg-file <文件> --dispatch custom-build.yml`
     走 GitHub Git Data API 建 blob/tree/commit/ref 并触发构建（token 自动从凭据管理器取）。
  3. `workflow_dispatch` 同样走 `api.github.com`（脚本已带），不必等 push 通道。
- **走 API 推送前必须先对齐远端**：ZCode 也在推主线，本地仓库可能落后好几笔；用旧 base 拼 tree 会
  悄悄覆盖别人改过的同名文件（r401 的 `/topics/<folder>/<domain>.md` 就被覆盖过一次，靠
  `compare/<本地base>...<远端head>` 才发现）。推送前先看 compare 的文件清单，冲突文件要用远端版本
  重新合并，别直接拿工作区旧内容拼。


## Module Structure

- **app**: Main application module with UI, ViewModels, and core logic
- **ai**: AI SDK abstraction layer for different providers (OpenAI, Google, Anthropic)
- **common**: Common utilities and extensions
- **document**: Document parsing module for handling PDF, DOCX, PPTX, and EPUB files
- **highlight**: Code syntax highlighting implementation
- **material3**: Material color utility extensions used by the app UI
- **search**: Search functionality SDK for multiple providers (Exa, Tavily, Zhipu, Bing, Brave, SearXNG, and others)
- **speech**: Speech module for TTS and ASR implementations
- **web**: Embedded web server module that provides Ktor server startup function and hosts static frontend build files (
  built from web-ui/ React project)
- **workspace**: Sandboxed per-workspace file system and shell execution environment exposed to the AI as tools.

## Concepts

- **Assistant**: An assistant configuration with system prompts, model parameters, and conversation isolation. Each
  assistant maintains its own settings including temperature, context size, custom headers, tools, memory options, regex
  transformations, and prompt injections (mode/lorebook). Assistants provide isolated chat environments with specific
  behaviors and capabilities. (app/src/main/java/me/rerere/rikkahub/data/model/Assistant.kt)

- **Conversation**: A persistent conversation thread between the user and an assistant. Each conversation maintains a
  list of MessageNodes in a tree structure to support message branching, along with metadata like title, creation time,
  update time, pin status, chat suggestions, optional conversation-level system prompt, and prompt injection bindings. (
  app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt)

- **UIMessage**: A platform-agnostic message abstraction that encapsulates chat messages with different types of content
  parts (text, images, documents, reasoning, tool calls/results, etc.). Each message has a role (USER, ASSISTANT,
  SYSTEM, TOOL), creation timestamp, model ID, token usage information, and optional annotations. UIMessages support
  streaming updates through chunk merging. (ai/src/main/java/me/rerere/ai/ui/Message.kt)

- **MessageNode**: A container holding one or more UIMessages to implement message branching functionality. Each node
  maintains a list of alternative messages and tracks which message is currently selected (selectIndex). This enables
  users to regenerate responses and switch between different conversation branches, creating a tree-like conversation
  structure. (app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt)

- **Message Transformer**: A pipeline mechanism for transforming messages before sending to AI providers (
  InputMessageTransformer) or after receiving responses (OutputMessageTransformer). Transformers can modify message
  content, add metadata, apply templates, handle special tags, convert formats, and perform OCR. Common transformers
  include:
  - TemplateTransformer: Apply Pebble templates to user messages with variables like time/date
  - ThinkTagTransformer: Extract `<think>` tags and convert to reasoning parts
  - RegexOutputTransformer: Apply regex replacements to assistant responses
  - DocumentAsPromptTransformer: Convert document attachments to text prompts
  - Base64ImageToLocalFileTransformer: Convert base64 images to local file references
  - OcrTransformer: Perform OCR on images to extract text

  Output transformers support `visualTransform()` for UI display during streaming and `onGenerationFinish()` for final
  processing after generation completes.
  (app/src/main/java/me/rerere/rikkahub/data/ai/transformers/Transformer.kt)

## Workflow Discipline(通用硬规则,适用于一切任务——修 bug、加功能、重构均约束;用户 2026-11-14 明令)

- **认真完整,禁止偷懒**:动手前查清全部影响面(grep 调用点;全局/共享链路——模型解析、消息管线、
  工具工厂等——上还有谁、各在什么条件下走);改动严格限定在需求范围内——不用波及无关路径的省事
  做法,不"顺手"夹带需求之外的东西,不只修表层不查根因;改完核对"不该变的路径确实没变"。
- **写完代码立即自查,不是构建前才查**:每完成一个改动批次当场核对——①import 完整性(协程/
  composable 最易漏)②跨文件重命名/签名变更 grep 全部调用点③YAML/XML 用 Edit 工具改并验 UTF-8
  ④Room 实体列与迁移注册一致,且 `@Entity(...)` 保持**单行**——KSP 2.3.10 下多行写法(尤其带 `indices`)会让 Room 误报
「Entity class must be annotated with @Entity」+ 该实体 DAO 全部 `no such table`,老实体同样写法却没事,触发条件未完全摸清
(2026-12-05 花园 v3 实测,改成单行立即 0 错误)⑤新 API 对照踩坑记录⑥括号/代码块平衡重读关键段;CI 只是最后防线。
- **两条线并行时必须先对齐 Room 迁移号**:侧分支和主线各自都在 bump `AppDatabase.version`。动手加迁移或
  出包前先 `git fetch`,核对远端 `AppDatabase.version` 与 `data/db/migrations/` 目录;同一段号两边内容不同
  (r425 实测:一边 42→43=花园 v3,一边 42→43=情绪三表)合流后编译/升级必炸,r418 装机闪退就是这么来的。
  撞号时**后加的一方整套改号**(迁移类 + 类内版本号 + version + schema 导出),不要删或改写远端那条;
  合流后按 43→44→45 顺序验证一遍旧库升级链。历史 schema 允许有洞(仓库里 26–35 本来就缺),不必补造。
- **结果复查,严格确认按要求完成**:任务收尾前对照原始需求复核——重读需求 → 重读 diff → 推演受影响
  路径(命中/未命中需求的场景各走一遍,列出行为变化)→ 回复里明确报告"要求是什么/改了什么/各路径
  新行为";编译过 ≠ 完成,与需求对不上就是没做完。
- **不清楚随时问,不擅自动手**:需求含糊、影响面存疑、多种做法拿不准时,停下来说明疑点询问用户,
  拍板后再动手;禁止按自己的猜测决定行为语义。
- **UI 改动先出图,用户确认后才落代码**(用户 2026-11-28 明令:不改图他没法敲定方案)。凡是动
  `app/src/main/assets/your-world/*.html` 或任何可见版式/配色/布局的改动:先用
  `python tools/preview_web.py <页面>` 渲染 412×860 截图(本机 Edge 无头,离线;需要真实数据形态时用
  `--state state.json` 注入假桥),把图贴给用户;改完再出一次改后图做对照。Compose 页面本地无法渲染,
  用同尺寸 HTML 高保真稿代替出图,并说明这是代理稿。
- **生图能力不存在于本工具链**:需要"重新生成美术"时必须由用户提供 OpenAI 兼容的
  `/images/generations`(或 `/images/edits`,持续蜕变需要参考图)endpoint + model + key;
  不要假设自己有出图能力。原作契约见 `docs/HANDOVER-pet-stage-art.md`(待补)与
  https://github.com/moonlin1213/cove-pet-nest 的 `docs/images.md`。

## 工具调用播报纪律(2026-12-19 用户明令,硬约束)

- **调用工具前必须先播报**：每次调用工具前，必须在普通回复正文里用一句话说明当前步骤和目标，不能只放在思考中。
- **禁止静默批处理**：禁止连续静默批处理多个命令；每步工具调用后先输出简短进度汇报，再继续下一步。

## Internationalization

- String resources are usually located in `app/src/main/res/values*/strings.xml`; feature modules such as `search`
  may also maintain their own `values*/strings.xml`
- Use `stringResource(R.string.key_name)` in Compose
- Page-specific strings should use page prefix (e.g., `setting_page_`)
- If the user does not explicitly request localization, prioritize implementing functionality without considering
  localization. (e.g `Text("Hello world")`)
- For `locale-tui` operations, use the `locale-tui-localization` skill.
