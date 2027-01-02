---
summary: RikkaHub 二改维护:目标、结构与任务状态
created: 2026-11-01 22:09
updated: 2027-01-02 23:50
status: active
---

# 项目状态

## 目标

维护 luobo240524/rikkahub 二改版(上游 rikkahub/rikkahub,v2.5.6 基础):消息分条(按助手开关)、
MD3 Expressive 风格、安全模式急救等自定义功能;GitHub Actions 云端构建 APK 发布供手机覆盖安装。

## 结构

- 工作分支 `custom-2.5.6`(master 仅上游参考);push 该分支自动触发 `.github/workflows/custom-build.yml`(r413 起直接推主线出包)
- 多模块:app(UI/逻辑)、ai(厂商抽象)、common、document、search、speech、web、workspace 等;`app/src/dist/` 源集=应用名"RikkaHub X"、X 角标、包名 me.rerere.rikkahub.debug
- 发现体系:WakeCapsule.kt 顶栏地球下拉(发现/朋友圈/心里话/打卡)+抽屉 Earth 行;DiscoverTheme.kt 七套主题+装饰 drawBehind;时间轴 ui/pages/timeline/;通话 ui/pages/call/
- 语音:SilenceGuard.kt(静音守卫)+SendVoiceTool(send_voice)+VoiceMessageBubble;VoiceCallSessionManager(Koin 单例)+VoiceCallForegroundService(microphone);通话收纳便签卡+摘要进时间轴
- 气泡光学:ui/components/message/BubbleOptics.kt(neumorphShadow/liquidGlassShadow/liquidGlassEdge)+材质(默认/玻璃/水珠/液态玻璃)
- 三功能:WebDAV 自动备份/纪念日(anniversaries)/社交页顶栏 SocialScrollHeader;提醒=IdleNotifyWorker(静默)+SocialNotifyController
- vitals 生命体征 + 内心世界(data/innerworld:DriveEngine/InnerWorldRecorder/DreamGenerator;assets/inner-world 七页 + InnerWorldJsBridge) + 你世界(data/world,见 facts) + 共读(data/readtogether)+ 信件(WorldLetter*)
- `.zcode/skills/` meow-handoff/meow-recall/ui-preview/ui-impl/deliver/rootcause;`.zcode/memory/` 本记忆库;预览稿 `.zcode/v2/visualizations/`

## 进行中

- [2027-01-02] **r503 Phone Use 实测修复 + 存储管理优化已交付、待实机验收**：Phone Use 审批/结束自动切回 Sonder、press back 自愈重开、open_app 轮询重试；存储管理新增 `FileReferenceScanner` 引用扫描（头像/用户头像/聊天背景锁定 + message_node 引用），页重写统计卡/筛选 chips/徽标/三组清理（未引用安全清理、聊天图片二次确认、手机操作截图单列），新 Phone Use 截图标记 `phone_use_screenshot.jpg`。r502 `3e4d5ff9` + r503 `7ba03a57`，CI run#503(53274078004) success，APK `app-arm64-v8a-dist-r503.apk` 68,202,342 B sha256 `d4f33030…`（direct 154.1KB/s / ghproxy.net 105.8KB/s / gh-proxy.com 35.7KB/s） | facts.md
- [2027-01-02] **r501 本地工具页二改说明精简为一句话已交付**：手机操作/语音条/一起听/共同阅读/共读自动学习/纪念日/App 锁名单/定闹钟/心里话 9 处硬编码长说明改一句；资源类 4 处（发送表情包/消息搜索/心情打卡/朋友圈）本来就一句未动。commit `38ad003f`，CI run#501(53259381219) success，APK `app-arm64-v8a-dist-r501.apk` 68,189,826 B sha256 `08071913…`（direct 116.3KB/s / ghproxy.net 56.9KB/s） | facts.md
- [2027-01-02] **r500 Phone Use 移植与操作白名单已交付、待实机验收**：移植官方应用内无障碍 Phone Use（`phoneuse/` 包：PhoneUseAccessibilityService/GestureIndicator/PhoneController/PhoneUseManager + PhoneUseTool + 助手本地工具页开关）；本版改为硬白名单仅小红书（com.xingin.xhs）/抖音（com.ss.android.ugc.aweme）/微博（com.sina.weibo），非白名单可见即拒读/拒操作；`type`/`long_press` 走 Tool.needsApproval 审批，确认后自动切回被操作应用并刷屏；通知栏/最近任务禁用；open_app 白名单外报错；Android 11+（values-v30 bools）。r499 `9383d735` + r500 `ea7eca3c`，CI run#500(53165744190) success，APK `app-arm64-v8a-dist-r500.apk` 68,190,226 B sha256 `0b8a28a8…`（gh-proxy 29.3KB/s / ghproxy.net 13.9KB/s） | facts.md
- [2027-01-01] **r498 唤醒卡片改版/记忆白纸样式/数字花体日期已交付、待实机验收**：WakeProposalCard 与 WakeProposalDialog 改近白实底卡片三态+新弹窗；Assistant.memoryDiaryStyle（warm/white）+ MemoryDiaryStyle 双调色板 + 本子设置「纸面样式：原版/白纸」分段；花体日期改数字 MM.dd / yyyy.MM.dd 并调小字号（20/25/15sp）；话题分册去掉「全部」chip 默认首分册（根目录未归册文件显示「未分册」兜底）。commit `b0ab5049`（父 `f993ce21`），CI run#498(53122243935) success，APK `app-arm64-v8a-dist-r498.apk` 68,164,613 B sha256 `8091ec0a…`（direct 1.63MB/s / ghproxy.net 128.8KB/s） | facts.md
- [2027-01-01] **r497 启动 ANR 根因修复已交付、待实机验收**：`MusicPlayerController` 构造期不再 `runBlocking(Main)` 建 ExoPlayer（移到主线程 `scope.launch`），解除「主线程首次组合 koinInject VoiceCallSessionManager 等 ChatService 锁 ↔ 后台线程构造 ChatService 到 MusicPlayerController 等主线程」死锁（IdleNotifyWorker / WebServerService 后台解析触发）；`settingsFlow` 解码 `.flowOn(Dispatchers.Default)` + 主线程 `settingsFlowRaw.first()` 调用点挪后台（AppScope=Main）；诊断修 `APP BUILD` 动态版本与 ANR trace 20k→120k。commit `e22e3d4e`（父 `0cce59e0`），CI run#497(53098026633) success，APK `app-arm64-v8a-dist-r497.apk` 68,157,237 B sha256 `48f4c3f3…`（direct 93.4KB/s / ghproxy.net 77.0KB/s） | facts.md
- [2026-12-29] **r496 唤醒确认与取消终态已交付、待实机验收**：助手新定唤醒（普通聊天 + 唤醒轮接力）不再直接排程——先落 `WakeProposalStore` 待确认提议 + 聊天卡片，回复完成弹窗汇总，用户确认才入队；忽略/确认都写隐藏备注告知助手（`${用户昵称}` 占位）；循环续期不询问。`WakeRegistry` CANCELLED 终态不可覆盖 + `activeWakeJobs` 取消在途生成 + trigger 各阶段复核回滚。commit `2fd81658`（父 `7feda3da`），CI run#496(52551336732) success，APK `app-arm64-v8a-dist-r496.apk` 68,157,645 B sha256 `1a35066e…`（direct 30.5KB/s / gh-proxy 14.1KB/s） | facts.md / handoffs/r496交付与旧手机接入探讨.memo.md
- [2026-12-28] **旧手机 Agent 接入（仅探讨未动代码）**：目标让 RikkaHub 助手操作旧手机已登录的抖音/小红书；可行路线=旧手机无线调试 + PC/NAS 跑 Android 自动化 MCP（mobile-mcp 等，stdio 经 mcp-proxy/supergateway 转 Streamable HTTP，App 仅支持 SSE/Streamable HTTP），或旧手机端无障碍自动化；风险=视频需录屏+ASR、FLAG_SECURE 黑屏、锁屏/支付不可、平台风控（只读为主、写操作确认、低频）。待用户给旧手机型号/Android 版本、是否有常开 PC/NAS、只读或可写、是否主号/无锁屏 | facts.md / handoffs/r496交付与旧手机接入探讨.memo.md
- [2026-12-28] **r495 唤醒解析幂等 + 分条缓存已交付、待实机验收**：唤醒轮只在 `markFired` 后解析一次且只看本轮新消息（`wakeSourceText`/`excludeIds`）；接力提示改可读文案不再回显 `<wake …/>`、打 `wake_handoff_notice` 元数据；同轮重复标记/提示/回执去重；`MessagePartsBlock` 分条结果 remember、`forceSplitText` 正则预编译。提交 `444a84e1`（父 `dcecfdc6`），CI run#495(52134078911) success，APK `app-arm64-v8a-dist-r495.apk`（68,138,725 B sha256 `3d72ca5b…`，ghproxy.net 12–27KB/s） | facts.md / handoffs/r495唤醒解析幂等与分条缓存.memo.md（absorbed）
- [2026-12-26] **r494 启动 ANR 防护与诊断已交付、待实机验收**：`WebServerService` 的 Koin 重依赖/Ktor 启停移出主线程；诊断导出 ANR 主线程堆栈 + 启动耗时打点 + 主线程卡顿 watchdog + 最大消息行/DB 统计；启动 WAL checkpoint + `journal_size_limit=16MB`；修复安全模式入口（`SAFE_MODE` intent-filter + 快捷方式图标 + 设置→关于长按 Logo）。远端 commit `878d8893`（tree `1ead7412`，本地 `21543670` 同 tree），CI run#494(51897669365) success，APK `app-arm64-v8a-dist-r494.apk`(68,137,821 B sha256 `4e18ae44…`，ghproxy.net ~186–304KB/s) | facts.md / handoffs/r494启动ANR防护与诊断交付.memo.md
- [2026-12-25] **待确认/暂缓**：记忆日记本 profile.md 滑动条恢复（FastScrollbar 预览已出待确认，未落码）；UI 卡顿审计（候选热点未实测未改码，待设备/特效开关信息）；花园玫瑰随机多色/自然手扎花束/world_read 附花卉图预览（用户暂缓，未改资产/DB/HTML） | facts.md / handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- [2026-12-25] **r492 聊天内生图与小手机模式收纳已交付、待实机验收**：每助手新增生图开关（默认关，仅小手机模式）；用户侧输入栏生图按钮→聊天内生图面板（全局生图模型/提示词/比例/取消立即中断）→提示词+图片作为用户消息插入（answer=false）；助手侧 generate_image 工具→独立助手图片气泡（图+提示词，Image Part 留上下文）；消息分条/语音波纹按钮收进小手机模式、长文强制关；抽屉旧图像生成入口按小手机+开关门控。commit `5041a6b0`（父 `95f1a201`），CI run#492(51798491535) success，APK `app-arm64-v8a-dist-r492.apk`(68,134,949 B sha256 `189df43e…`，gh-proxy 20.0KB/s) | facts.md / handoffs/r492聊天内生图与小手机模式收纳交付.memo.md
- [2026-12-24] **r490 五项反馈修复已交付、待实机验收**：日记本去悬浮红书签 + 条目空白格线/悬挂缩进/间距；修点击 Who the user is（profile.md 超长正文 394926px）闪退（`matchParentSize`→`drawBehind`）；修未设助手模型时新对话选模型不生效（override 先写内存态）；游戏室新增助手 `game_room_end` 工具、聊天记录卡「结束游戏」按钮、离开世界页 `endActiveGame` 兜底；潮汐蛟龙成熟体/放归卡回退幼年图集。远端 commit `71a77651`（tree `678fea97`，父 `6a1f1e1e`），CI run#490(51376141841) success，APK `app-arm64-v8a-dist-r490.apk`(68,124,173 B sha256 `7b8ac367…`，gh-proxy 18.2KB/s) | facts.md / handoffs/r490五项反馈修复交付.memo.md
- [2026-12-20] **r489 记忆界面改版为日记本已交付、待实机验收**：去掉封面直入目录；目录/分册 HorizontalPager + 右侧索引签（你/话题/事务/人物）+ 目录话题分册子项；分册内按日期时间线（今天/昨天/星期）+ 32sp 严格行网格对齐横线；日期用英文花体 Great Vibes（`res/font/great_vibes.ttf`）；话题分册 chips（全部/文件夹/＋分册，选中可删）；条目「…」移动/删除；「写一页」纸页编辑器；齿轮进「本子设置」附页（原设置页签收编）；页内阅读/编辑 + 同分册左右滑翻篇；`MemoryFilePage` 工具入口复用同一套组件。commit `c57b4839`，CI run#489(50640897822) success，APK `app-arm64-v8a-dist-r489.apk`(68,124,037 B sha256 `8a0d1c90…`，直连 ~60KB/s) | facts.md
- [2026-12-19] **r488 真心话大冒险骰子改版 + 游戏页卡顿/进页空白修复已交付、待实机验收**：问题卡拿掉改骰子舞台（你先掷→TA 自动接着掷，平局重掷，点数小者选真心话/大冒险；用户输→TA 出题/挑战只在聊天框一次→用户回答→点评→下一轮；TA 输→`td_host_penalty` 自选自答）；进页启动壳先画/历史缓存单次、gameLog/gameEnd/开局备注改 `Channel` 串行队列、AI 超时 25s + 兜底解除 busy。commit `ac18aa67`，远端 `5a4d59d9`，CI run#488(50504655983) success，APK `app-arm64-v8a-dist-r488.apk`(67,879,753 B sha256 `76770710…`)，直连 ~22–44KB/s | facts.md / handoffs/r487群聊修复与r488骰子游戏室交付.memo.md
- [2026-12-19] **r487 群聊 host 回复归属修复已交付、待实机验收**：`GenerationLoop` 新增 `startNewAssistantMessage`（群聊 host 轮强制新建助手消息，不再并进上一条 guest 消息）；`StreamChunkHandler.handleTextGenerationResult` 同步加参；`ChatService` 群聊元数据打标无 Text part 时补空 `Text("", group_meta)` 载体（纯表情包工具回复也带头像昵称）。本地 `5bdf9307`→远端 `6e7ef66b`，CI run#487(50481374033) success，APK `app-arm64-v8a-dist-r487.apk`(67,877,433 B sha256 `73463507…`) | facts.md / handoffs/r487群聊修复与r488骰子游戏室交付.memo.md
- [2026-12-19] **r486 加载图标改流光彗尾已交付、待实机验收**：`RabbitLoadingIndicator` 改方案 A（底环 alpha 0.2 + 五角星 2.4s 呼吸 1→1.06 + 120° 渐隐彗尾 sweepGradient 光点 1.6s/圈）；通知/灵动岛 8 帧 `ic_stat_sonder_0..7` 加 6 段 20° 渐隐弧彗尾（底环 0.3）。远端 `92920152`，CI run#486(50449235048) success，APK `app-arm64-v8a-dist-r486.apk`(67,877,065 B sha256 `49a0032e…`)，直连 ~856KB/s | facts.md
- [2026-12-19] **r484 六项新需求已交付、待实机验收**：①群聊用户表情包（笑脸入口+StickerPanel+sticker-only 轮）②群聊模型/助手/用户引用回复（quote_* 元数据+`[[quote:作者|摘录]]`+气泡引用块）③星轨旋转加载指示器 + 生成/灵动岛通知小光点按帧旋转④群聊轮结束快模型自动标题（写 repo JSON，TopBar/记录卡/继续弹窗显示）⑤guest 在 host 输入转 USER 加【名字】前缀 + 主聊天按 guest 模型显示（头像名字+说话人分组）⑥游戏邀请收纳为单项入口+选择面板。远端 `edfe734d`+`506c182f`（head），CI run#485(50438093908) success，APK `app-arm64-v8a-dist-r485.apk`(67,874,237 B sha256 `3fd31510…`)，直连测速 ~1.47 MB/s | facts.md / handoffs/r484六项需求交付.memo.md
- [2026-12-18] **r483 群聊外观跟随助手已出包、待验收**：移除群聊独立的聊天背景预设与逐成员气泡颜色；群聊气泡直接复用 `ChatMessage`，材质（默认/磨砂/玻璃/水珠/液态玻璃）/最大宽度/形状/配色/字体/美化与聊天背景（壁纸/渐变/透明度/遮罩）全部跟随当前助手设置。commit `e47409fa`，CI run#483(50323868128) success，APK `app-arm64-v8a-dist-r483.apk`(67,860,149 B sha256 `98f9b85d…`)已测速交付 | facts.md
- [2026-12-18] **r482 群聊/游戏室续接与图标/闪退已出包、待验收**：群聊 archived 续接/新会话、自动@接话循环、停止按钮、踢人、背景/气泡色、Markdown/SVG/分条/共用表情包、`group_chat_start` 唤醒自发群聊、状态备注；游戏室邀请卡(我/助手发起,双方接受/拒绝)+`game_room_invite/accept/decline` 工具+当前对话接续/续玩+聊天记录气泡；通知/灵动岛图标换 Sonder 星轨；Compose animation-core 1.13.1 修 NaN 闪退。远端 `cc22731b`，CI run#482(50304945940) success，APK `app-arm64-v8a-dist-r482.apk`(67,863,709 B sha256 `bcbc5aa4…`)已测速交付 | facts.md
- [2026-12-18] **r475 改稿**：群聊改当前对话内绑定（消息带 group_chat/group_id 元数据、结束折叠群聊卡进上下文、host=助手本人、guest 零 system prompt 只传带名字记录、TA 邀请卡+用户选成员、顺序三模式+成员主动性四档+点名）；撤模型身份守卫（删 ModelRouteGuard 并回退 10 文件）；游戏室每助手开关 gameRoomEnabled（默认关/小手机内）+聊天 ✨ 菜单入口+游戏记录写进对话成 GameRecordCard+页面用助手名/头像；发现页/顶栏下拉共用 discoverEntries、侧栏 6 项。远端 head 由另一窗口推进并合入品牌修复（`54ff7e05`，CI run#481 success），本窗口 r482 在其之上 | archive/r475群聊改稿与游戏室交付.memo.md
- [2026-12-17] **r474 改稿预览待确认**：群聊改当前对话内开启/结束折叠成卡片进上下文、零提示词（host=助手本人昵称头像、其余模型名+模型头像）、TA 邀请卡+用户选成员、顺序三模式+成员四档主动性；撤掉模型身份守卫；游戏室改每助手开关（小手机内默认关）、聊天 ✨ 菜单发起、记录写进当前对话成卡、页面用助手名；群聊入口移发现页、顶栏下拉与发现页条目一致。HTML 预览已出待确认（`.zcode/v2/visualizations/r474-rework/`，宿主 gallery `D:/zcode项目存储文件/.zcode/v2/visualizations/r474-rework-gallery.html`），业务代码未动 | archive/r474改稿预览待确认.memo.md
- [2026-12-17] **r474 五项优化已出包、待验收**：宠物成熟期放归自然/自然栖息地纪念卡、模型群聊独立页、游戏室(game.html 真心话大冒险+大富翁)、模型身份守卫、上下文用量构成；commit `1ff22ca8` 已推主线，CI run#474 success，APK `app-arm64-v8a-dist-r474.apk`(67,498,605 B sha256 `35ca70d2…`)已测速交付；五项均无 DB 迁移（文件持久化；群聊/游戏室/守卫将由上条改稿取代） | archive/r474五项优化落地待验收.memo.md（archived）
- [2026-12-14] **r463–r467 已推、待实机验收**：另一窗口的唤醒协议与消息流修复——快照只在唤醒触发轮注入且排除刚触发项、空取消静默化、唤醒操作回执隐藏备注、isSynthetic 落库持久化、updateCurrentMessages 错位根治；远端 `eacb68e2`，本地已快进对齐；CI 结果本窗口未核实 | facts.md
- [2026-12-14] **优化排查 1/6**：聊天落盘与生成管线一路完成，三条发现——流式每个分块全量重跑显示转换、每轮整会话重写 3–5 次并全量重建全文索引、每个请求把全部记忆文件正文读两遍（缓存友好注入时）；剩余五路（界面渲染/启动与数据层/世界页/后台任务/共读语音）中断，待新窗口重做 | facts.md
- [2026-12-12] **r462 已交付，待实机验收**：强制分条保护代码——`forceSplitText` 把围栏代码块（含流式未闭合）、行内代码、裸 SVG 换占位符后再分条，代码块单独成条、行内代码按真实字数计 60 字预算；正文/表格/裸 SVG 规则不变；分条在渲染层，旧消息重开对话即恢复。`BubbleSplitterCodeTest` 5 例。commit `d411a666`，run 48993626075 success，APK 66,407,408 B sha256 `1c7ac987…` | handoffs/r462分条保护代码块.memo.md
- [2026-12-12] **r461 已交付，待实机验收**：唤醒每轮注入当前待触发快照（登记表事实）、取消文案改「已取消唤醒」、空取消不再假报并回注备注；TTS 语音条跟随全局播放倍速、朗读复位保真、每分片重设+日志；远端 `1d502880`（API 推送，tree=本地 `6088cacc`），run 48954690935 success，APK 66,406,932 B sha256 `f478f774…` | handoffs/r461唤醒快照与TTS倍速.memo.md
- [2026-12-12] **r460 已出包，待验收**：批次 4——宠物页首屏只载现有宠物图集、App 模式不建壁纸缩略图；召回 topics 及子文件夹标题兜底；花园休闲/标准难度（DB v46，默认标准；休闲=开花时间/渴速×0.6、虫草概率×0.4）；共读学习面板（已读进度/继续读、调用次数与费用预估、PDF 5/10/20 粒度、全局单价）；commit `4f4e2ae5`，run 48819435841 success，APK 66,406,580 B sha256 `82e3f648…` | facts.md
- [2026-12-11] **r459 已交付，待实机验收**：世界页转场——池复用先隐藏旧页（修开屏跳屏）+ 新页 500ms 贺卡轻弹；9 个世界页淡出 170ms；commit `705c7275`，run 48775939208 success，APK 66,388,952 B sha256 `6488776e…` | facts.md
- [2026-12-10] **r456 已交付，待实机验收**：时间轴 3b（类型 chips/全部助手/点按跳来源/14 天分页）+ 唤醒台账 3c（待触发取消/快捷改期/搜索筛选）；远端 `959bc287`，run 48576033611 success，APK 66,387,748 B sha256 `26c4789d…` | facts.md
- [2026-12-10] **r454 已交付，待实机验收**：App 锁控制闭环——当前解锁卡（剩余分钟/立即锁定）、宽限期 0/15/30/60、每应用 TA 默认解锁时长 5/15/30/60/120、服务掉线提示；commit `1a8656d9`，run 48565143971 success，APK 66,372,968 B sha256 `bd858fc1…` | handoffs/r453App锁持久化与r454控制闭环.memo.md
- [2026-12-10] **r453 已交付，待实机验收**：App 锁授权持久化（重启/杀进程不丢）+ 每包独立到期任务 + 自适应轮询；共读/唤醒台账纳入备份；commit `2aad98dc`，run 48561939349 success，APK 66,368,220 B sha256 `24c9ba06…` | facts.md
- [2026-12-10] **r452 已交付，待实机验收**：App 锁 TA 解锁时长不设上限（去掉 1–30 钳制，仅保底 1 分钟、默认 5 分钟；到期强制重锁不变），工具/系统提示/页面文案同步；commit `54694b27`，run 48544999350 success，APK 66,364,384 B sha256 `aaff5cac…` | facts.md
- [2026-12-09] **r442 已交付，待实机验收**：App 锁（无障碍只读前台包名 + TYPE_ACCESSIBILITY_OVERLAY 全屏验证 + PIN/生物识别 + 30s 宽限 + 每应用解锁方 我/TA/都可以 + TA 临时解锁 + 助手 add/remove/list/unlock 工具）+ 唤醒同 note 仅最新生效；commit e352d6b5，run#442 success，APK 66,362,344 B | handoffs/r442App锁与唤醒去重.memo.md
- [2026-12-09] **r432–r440 已合入，待验收**：情绪层/数值变动档案（AffectLedger）/唤醒台账独立页/冲顶限频/静默时长可自定/顶栏角标固定生命体征/r440 设置输入草稿态与唤醒上限 0=不限修复；DB version=45（情绪三表+关系账本，迁移改号让位花园 v3）；远端 head `e352d6b5`
- [2026-12-08] **远端 r420–r431 内容已在 d7acec89 内**：贺卡册/引号取色/虚线美化/时间注入/贴纸排序/唤醒修复/GIF 抽帧；细节见 facts
- [2026-12-06] **r418 已交付，待实机验收**：花卡花束改手扎花束（细缎带蝴蝶结、枝数=花朵数、>3 支全显示、叶子沿茎、薰衣草接茎、薄荷去底叶）；碎碎念落款「—— 名字」；引号内文字虚线独立开关；自定义字体下拉显示导入名（旧数据读字体家族名）。远端 API commit `ead3f96f`（父 `2d5f77f7`），run#418 success，APK 64,679,015 B sha256 `77083896…`
- [2026-12-11] **分支状态**：r459 与记忆交接已推送；交接时 github.com 断连，本地与远端 SHA 分叉但 tree 相同（记忆走 API 推送）。下次 `git fetch` 成功后 `git reset --soft origin/custom-2.5.6` 对齐（树一致不改工作区）；对齐前的本地提交已备份在 `backup/local-before-align-20261208`；共享分支禁 force push
- [2026-12-06] **r417 已交付，待实机验收**：助手页新增小手机/长文模式下拉（默认小手机，服从现有单开关）；长文模式整组收纳发现体系开关与自主唤醒，顶栏地球/时钟、侧栏发现/语音通话、输入栏语音/ASR、消息 TTS、社交语音工具与后台通知/唤醒全部停用，字段值保留。commit 2d5f77f7，run#417 success，APK 66,095,099 B sha256 `e501a5e7…`
- [2026-12-06] **r416 已交付，待实机验收**：时间轴接入碎碎念/留灯/写信（只取当前助手）+ 吸顶日期筛选（日历选单日、可回全部、默认全部）；纪念日补「已经×天」（年度双值、单次过期只显示已经）；「每日心情打卡」改名「心情打卡」。本地编译绿、纪念日 6 条单测通过，commit 2f2d18d5，run#416 success，APK 66,092,079 B sha256 `91969a57…`
- [2026-12-06] **r415 已交付，待看气泡效果**：液态玻璃气泡关闭边缘色散（`chromaticAberration=false`，Backdrop 2.0.1 的 RGB 分离无强度参数），折射立体感/形状保留；commit f71c1b3b，APK 65,940,563 B sha256 `aa7321ec…`。若仍嫌扭曲，下一版减 refractionAmount 24→14dp、height 12→8dp
- [2026-12-06] **r414 已交付，待实机验收**：花图截断修复（切图改连通域整株回收）、薄荷/多肉按真实花形重画、送花贺卡（`world_flowers.gift_note`，v43 已有列）、押花册点花飘花卡。用户看过 gallery 预览后确认；提交 9517f1b5（花图）+ 0a6a154d（贺卡/花卡），run#414 success，APK 65,940,831 B sha256 `f9509bdc…`。验收=升级后旧花、五态页面、TA 自主剪花/施肥/送花、贺卡落库与 TA 可见、押花册花卡
- [2026-12-05] **r413 花园 v3 已交付，待实机验收**：成长按时间(2–6 天一茬、六段/品质/盛放 48h)、换种选种二次确认、收成全套(剪花+花瓶+押花册+送 TA ≤3 支)、堆肥施肥、64 张写实水彩花图+花语、DB v43(world_flowers/新四列/Migration_42_43 旧花档位平移+计时重置)。提交 cf467eaf，run#413 success，资产 66,139,531 B sha256 `5cb9e64d…`。验收=升级后旧花、五态页面、TA 自主剪花/送花
- [2026-12-03] **r401–r412 已交付**(记忆文件夹/做梦/召回补漏、液态玻璃+SVG 预览+官方草图、r404 整合包、SVG 分条修复、切页回退、用量统计折叠等),细节见 facts 与 handoffs/*(r401/r403/r406/r409-r412 快照已 absorbed);待验收项=玻璃折射/草图附件/内心世界四卡/记忆文件夹/梦懒生成/聊天气泡用量与心声折叠
- [2026-12-03] **观察/欠账**:虫草节奏(20h 后 30%/h)对花园 2–6 天节奏是否过密;共读整本摘要质量与成本、PDF 章节粒度、read_together 目录不进备份;ASR 录音态卡死观察(编辑模式按钮门控);r280/r316-r336 老验收欠账;候选池=通话轮工具白名单/免提静音/来电通知直达/纪念日早晨问候;你的世界封面可选音乐(mp3/ogg)素材仍待用户提供
- [2026-11-25] **「你的世界」基线**:r336 实机落地(六页 WebView+JS 桥本地闭环/worldEnabled/TA world_read+world_write/全屏化+仿宋字体),已迭代到 r413 页 9 个(cover/home/thoughts/lights/garden/pet/music/envelope/postoffice)+assets/flowers 64 图
- [2026-11-15] DeepSeek TTS=备用通道(仅两音色);ASR 维持 DashScope;边界升级候选=通话静音/免提、提醒推送、来电通知直达

## 已验收里程碑

- [2026-11-08] r209 验收通过;[2026-11-09] 四期 r214 验收:7 条反馈全部转为五期/六期迭代完成;[2026-11-23] r334/r336 你的世界实机首装

## 历史章节索引(细节在快照,分层已吸收)

- [2026-11-22→23] 你的世界一期:DB v37 七表+data/world 三层+六页资产化+TA 工具+字体/直装链(快照:你的世界r336交付与TA工具接入)
- [2026-11-27] 留灯恢复/写信页/共读学习(r368-r370)+本地单测 ascii 脚本(r370)
- [2026-11-28] r377 阅读页四件套(PDF 视觉行合并/目录抽屉/字体背景/手选划线)
- [2026-11-29] r378 内心世界七页+DB v41 三表+DriveEngine(快照:r378内心世界引擎与七页交付)
- [2026-11-30] r379-r381 内心世界三批(星云词噪音过滤/念头墙/驱力事件)+r388 世界页入口失效修复
- [2026-12-01/02] r390/r391 驱力识别与自主活动;r401 记忆文件夹+做梦;r402 召回标题兜底
