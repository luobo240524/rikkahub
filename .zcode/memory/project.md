---
summary: RikkaHub 二改维护:目标、结构与任务状态
created: 2026-11-01 22:09
updated: 2026-11-27
status: active
---

# 项目状态

## 目标

维护 luobo240524/rikkahub 二改版(上游 rikkahub/rikkahub,v2.5.6 基础):消息分条(按助手开关)、
MD3 Expressive 风格、安全模式急救等自定义功能;GitHub Actions 云端构建 APK 发布供手机覆盖安装。

## 结构

- 工作分支 `custom-2.5.6`(master 仅上游参考);push 该分支自动触发 `.github/workflows/custom-build.yml`
- 多模块:app(UI/逻辑)、ai(厂商抽象)、common、document、search、speech、web、workspace 等
- `app/src/dist/` 源集:应用名"RikkaHub X"、X 角标图标、包名 me.rerere.rikkahub.debug
- 根目录 `HANDOFF_IMGGEN_FREEZE.md`:生图卡死事故完整交接(按节追加,勿重写旧节)
- `.zcode/skills/` meow-handoff/meow-recall;`.zcode/memory/` 本记忆库
- 发现页主题 tokens 在 `ui/pages/discover/DiscoverTheme.kt`;预览稿在 `.zcode/v2/visualizations/`
- 四期新增:时间轴(ui/pages/timeline/)+语音通话(ui/pages/call/,路由 Screen.VoiceCall/Timeline);
  语音条=utils/VoiceRecorder+ui/components/message/VoiceMessageBubble;主动来电=voice_call_ring 工具
- 五期新增:气泡共享光学库(ui/components/message/BubbleOptics.kt:neumorphShadow/
  liquidGlassShadow/liquidGlassEdge);气泡材质含液态玻璃(清透/烟灰=Assistant.bubbleLiquidStyle)
- 六期新增:静音守卫(speech/.../asr/SilenceGuard.kt)+send_voice 语音条工具(tools/local/
  SendVoiceTool.kt,VoiceBlock 渲染)+GenerationLoop.extraSystemPrompt 通道(通话口语化注入)
- 七期新增:通话收纳便签卡(ChatList.kt buildCallDisplayItems/CallRecordCard)+通话生命周期告知
  (ChatService.notifyCallEnded/notifyCallDeclined,isSynthetic 事实备注)+hang_up_call 工具
  (tools/local/HangUpCallTool.kt,AppEvent.VoiceCallHangupRequest)+静默提醒(service/
  IdleNotifyWorker.kt+ChatService.runIdleNotifyCheck;注意唤醒八期又给静默提醒加了每助手开关)
  +Assistant.voiceCallSkipThinking(通话轮 reasoning OFF)+VoiceSessionController.speak 签名
  (String,Boolean)续句 flush=false
- 八期后新增(其他窗口 r282-r322):vitals 生命体征系统(data/vitals/:VitalsEngine computePulse/decay+
  VitalsTagParser+VAD 词典 assets/vitals_vad.json 302 词+VitalsReportTransformer 流式自评+
  VitalsFallbackAnalyzer 小模型兜底+VitalsPage/VM+聊天顶栏迷你角标;DB v34→35→36 vitals_state/vital_pulse);
  FallbackDns(系统 DNS 失败→DoH 兜底);称呼统一(助手下昵称→全局→TA,自称「我」,只改模型副本);
  voiceServiceEnabled 每助手开关;DeepSeek 官方搜索;ASR 错误静默化;角标 LED 流动
- 本窗口新增(r323-r326):编辑思考内容(ui/hooks/ChatInputState.kt editingReasoning+ChatInput 横幅+
  FullScreenEditor TextFieldState 重载,守卫放宽=忽略工具部件)/自评协议转纯后台
  (VitalsReminderInputTransformer 已删,VitalsFallbackAnalyzer 每轮转正,⚠️脉冲保留)/思考链静默化
  分组门控裸词(VitalsReasoningScrubTransformer)/顶栏角标定宽反转(ChatPage 标题行,VitalsMiniBadge 未动)/
  四项目技能(.zcode/skills/{ui-preview,ui-impl,deliver,rootcause}/SKILL.md)

- 本窗口新增(11-22):本地编译链全通(AS 2026.2.2.9+SDK D:\AndroidSdk+node/pnpm 便携版,
  compileDistKotlin 本地绿,命令见 facts);你的世界一期预览 v1-v6+素材/字体在
  .zcode/v2/visualizations/your-world/(fonts 47MB 已 gitignore)

- 本窗口新增(11-22 下午):你的世界 UI 预览定稿线四件——cover-v9(蓝星空+动效+花线)/
  home-v1(四悬牌照卡+灯泡抠图图标)/thoughts-v3(词云泡泡+抽取信箱)/lights-v1(亮熄两态);
  壁纸取色兜底(paper/panelbg 派生)+物件/壁纸文字二分;素材三壁纸+灯泡抠图入库 assets;
  细节见 handoffs/你的世界四页预览与壁纸兜底.memo.md

- 本窗口新增(11-22 晚):七问拍板(用户授权 AI 定)+花园页 v2 定稿(收起态小花园+园务
  三件套+小园日记)+宠物页 v4 定稿(**cove-pet-nest 玩法全套**:房间场景/粮仓/TA 共同
  照顾/神秘蛋孵化+12% 稀有金蛋/档案改名/多宠上限 6);素材调研定案=cove 四件套
  (room/cat/dog/egg,MIT),PetDex 撤;细节见 handoffs/你的世界拍板与花园宠物页定稿.memo.md

## 进行中

- [2026-12-03] **r412 已交付（用量统计折叠 + 心声默认展开）**：`ChatMessageNerdLine` 默认折叠一行 `模型 · 上下文K(缓存%)`（例 `deepseek-v4.1-flash-1017 · 114.5K(缓存36%)`），点开完整明细（模型/供应商、输入 token+缓存%、输出 token、tok/s、耗时），再点收起；`Assistant.showFooterModelInfo` 默认 false=折叠、true=默认展开，`PreferenceStoreV5Migration` 存量置 false（false 不是隐藏）；`InnerVoiceChip` 默认展开、点整块折叠，删掉「收起心声」行。HTML 预览在 `.zcode/v2/visualizations/r410-chat-compact/`。API 推 `832cccc9`，run 47129156303 success，资产 64,659,791 B sha256 `8487d14d…`，测速 direct 39KB/s、gh-proxy 23.6KB/s。见 handoffs/r412用量统计折叠与心声展开.memo.md
- [2026-12-03] **r409 已交付（切页回退 + 梦懒生成）**：回退 r405 `WebViewCrossfade`，恢复 iw.js/your-world 九页旧淡入淡出（跳屏比旧版更严重）；新增 `DreamGenerator`，05:00 后打开梦境页/当天首次真实聊天时若今天没梦即时生成，不看 23–7 夜聊硬门，页面显示「正在织梦/失败原因/再试一次」；`MorningDreamWorker` 复用 generator，自续期任务名带日期修 KEEP 丢弃次日任务；合并远端 r407 ChatService 连发消息插点。API 推 `b73532f6`（基于 `c749801b`），run 47105122753 success，run_number 409（跳号，提交信息写 r408），资产 64,657,783 B sha256 `487e1f2f…`，直连 95KB/s 最快。见 handoffs/r409切页回退与梦懒生成.memo.md
- [2026-12-03] **r406 修复已推（裸 SVG 分条+内联尺寸）**：`BubbleSplitter` 把裸 `<svg>` 当原子块（force/标记/清理三路径不拆）；`MarkdownNew.HtmlSvgBlock` 按 viewBox 定容器，图片填满卡片；新增 `BubbleSplitterSvgTest`/`SvgMarkupTest` 本机绿；因 github.com git 端口全断，改 API 在 `dd48eabe` 上生成 `c957541a` 推主线，run **#406** success，资产 64,653,451 B sha256 `435c26e5…`（误 dispatch #407 已取消）。见 handoffs/r406SVG分条与API出包.memo.md
- [2026-12-03] **r405 已交付（裸 SVG 渲染+切页交叉淡入+话题文件夹收起）**：`MarkdownNew` 新增 `HtmlSvgBlock` 接管裸 `<svg>`（补 xmlns→data URI→Coil 内联渲染，点击进 `SvgPreviewDialog`）；内心世界入口图标 InLove→Brain02；新增 `WebViewCrossfade`（旧页快照 200ms 交叉淡入）+ 去掉 iw.js/your-world 9 页 170/300ms 先淡出空等；记忆页话题文件夹默认收起（标题行 chevron+文件数）。commit 2b5a4857 直接推主线，run 46921181305 success，资产 64,653,427 B sha256 `eea201d7…`，direct 34.5KB/s 唯一可用。见 handoffs/r406SVG分条与API出包.memo.md
- [2026-12-02] **r404 整合包已交付（r402+r403 全量）**：r403 侧分支基线 c359a146，构建期间 r402 才并入主线，故 r403 APK 不含 r402；从主线 c8025ec2 dispatch 出 r404，run 46901483747 success，资产 64,650,663 B sha256 `9afeecc6…`，推荐实机装这个（r403 可跳过）。见 handoffs/r403玻璃SVG草图与r404整合包.memo.md
- [2026-12-02] **r403 已交付（液态玻璃+SVG 预览+官方草图+内心世界丝滑）**：气泡新增「液态玻璃」材质（Backdrop 2.0.1，API33+ AGSL 折射，低版本回退 Haze 水珠）；新增 `SvgPreviewDialog` 统一渲染助手 SVG（代码块眼睛/图片消息/.svg 文件），修 base64 SVG 栅格化丢图；官方 `ui/sketch` 11 文件 + androidx.ink 移植，输入栏「+」新增「草图」；应用 `inner-world-smooth.patch`。commit 72b51c0e（侧分支），run 46886391979 success，资产 64,649,795 B sha256 `33c80d2a…7175d`，已并回 0b815c76（[skip ci]）。见 handoffs/r403液态玻璃SVG草图.memo.md
- [2026-12-02] **r402 已交付（记忆召回标题兜底+两字通道）**：`/people`/`/areas` 的 title 参与别名召回，正文两字实体词降档通道，口语噪音过滤；25 问法回归 25/25；commit 4b0d4e04，run 46883006351 success，资产 63,769,997 B sha256 `abe6f2c5…`；并入 506dedf8（[skip ci]）。见 handoffs/r402记忆召回标题兜底与两字通道.memo.md
- [2026-12-02] **r401 已交付（记忆文件夹+做梦+碎碎念/留灯）**：DB 41→42 新增 `memory_folder`（空夹/标题/排序，文件仍按 path 归属）；记忆页 + 菜单建夹/移文件/删空夹，助手 `memory_folder_create`/`memory_move`/`memory_list` folders；`MorningDreamWorker` 修 settings dummy/REPLACE 取消/快速模型缺失/JSON 静默失败并加 07:30–12:00 补跑，最近梦注入聊天；`world_read` 新增 `thoughts/lights/mailbox_draw`。commit 96a550af，run 46872687914 success，资产 63,770,757 B sha256 `2b2bd4fb…f6fcf6`；已并回 4eb3a660（[skip ci]）。见 handoffs/r401记忆文件夹与做梦修复.memo.md
- [2026-12-01] **驱力识别与自主活动已落地(r390/r391)**:全 0 根因=每轮 11 股一起扣+后台静默提醒轮也被当见面扣+速率太低;改为模型 ev/conf+本地高精度关键词(宁可漏判)、聊天只精准满足 7 股、静默分档加速、活动过线自主看书/花园/宠物/日记(抑制输出、真实工具成功才解压、source=act 留痕);r391 含 harness 389 记忆召回,run 46457781893 success;r390 单版未对外;主线后续到 r399(其他窗口:缓存友好注入/r399 移除 driveNowPrompt 聊天注入);待实机验收驱力与活动。
- [2026-11-30] **r388 已交付**:修世界页「返回后再点同一入口没反应」——根因=回退不改 `webViewState.content`,重复 loadUrl 同一 URL 被 data class 结构相等吞掉,WorldPage/InnerWorldPage 自写 update 未读 forceReload;两处补读并复位;run 46425667176 success,产物 app-arm64-v8a-dist-r388.apk 63,724,369 B sha256 2f084402…9d23;测速 gh-proxy 105KB/s 唯一稳定
- [2026-11-30] **r381 已交付+r382-r387 心声链修复(harness 接手)**:r381 三件=聊天心声折叠角标/念头墙 6 条一页翻页+真实总数/驱力事件标签第三层;r382 引用计数误显/r383 编辑丢注解/r384 头像位置 top·side 每助手可选+心声对助手可见/r385 side 头像+心声外泄正文修复/r386 心声每轮必产(节流只拦 vitals)/r387 去掉 attachInnerVoice job-active 误吞;全部构建绿,最新=r387;⚠️升级后所有助手内心世界被 V4 重置为关需手动开;验收清单详见 handoffs/r379-r381内心世界三批与唤醒治理.memo.md
- [2026-11-28] **r377 已出包**:阅读页四件套+PDF 分句修复+记忆召回+共读学习+留灯写信+宠物批次C;验收项并入 r381 清单;详见 handoffs/r377阅读页四件套与双线出包.memo.md(absorbed)
- [2026-11-27] **共读后续观察**:整本摘要质量与成本(N+1 次快速模型)、PDF 章节粒度(10 页块)、`read_together` 目录未进备份;实机验收后再决定是否扩备份/细化 PDF 章节
- [2026-11-25] **「你的世界」一期:已实机落地,r336 为交付基线**(DB v37 七表/六页 WebView+JS 桥
  本地闭环/worldEnabled 开关/TA world_read+world_write 工具/全屏化+仿宋字体/壁纸浮层);
  详见 handoffs/你的世界r336交付与TA工具接入.memo.md;harness 已补 petart(潮鳞小青龙+五物种成年图集+5 房间壁纸,3a84d7f6 并入主线)
- [2026-11-21] **ASR 录音态卡死观察线**:发送按钮被录音态卡死无声消失(r322 静默化副作用,已自行恢复),
  用户观察复现中;拟案=超时无音频自愈 stop 或编辑模式按钮常显
- [2026-11-21] 验收欠账:r280 九项+r316-r336 全欠(编辑思考/静默化裸词/角标定宽/信件/共读学习等);候选池=通话轮工具白名单/免提静音/来电通知直达/纪念日早晨问候
- [2026-11-15] DeepSeek TTS 已接=备用通道(仅两音色);ASR 维持 DashScope 不变(DeepSeek ASR 非流式不接)
- [2026-11-11] 边界升级候选:通话静音/免提、提醒系统推送、来电通知直达接听(通知按钮直达通话页)
- [2026-11-27] DB version=42;versionName=2.5.6-rN/versionCode=run_number(工作流-P注入);r275/r277 为 CI 自败占号,r363 取消

## 已验收里程碑

- [2026-11-08] r209 验收通过;[2026-11-09] 四期 r214 验收:7 条反馈全部转为五期/六期迭代完成

## 本窗口新增(11-22→11-23 你的世界实机)

- DB v37 七表(world_thoughts/world_lights/world_plants/world_pet_state/world_pet_events/
  garden_log 独立表/world_state 粮仓)+data/world 仓库/映射层+7 DAO;schema 37.json 入库
- 六定稿页资产化 assets/your-world/(4.7MB:壁纸×4+灯泡+cove 四件套)+每页胶水层
  (appmode CSS+AndroidWorld getState/操作桥+壁纸跟随+`.back` 接桥)
- Screen.YourWorld+发现页/顶栏下拉入口(Sparkles「我的世界」)+worldEnabled 每助手开关
- TA 真实参与:world_read/world_write 工具(写碎碎念/留灯/园务/宠物,actor=assistant)
- 字体:方正仿宋 Z02S+GreatVibes 花体(@font-face 顶替 "FangSong"/"Segoe Script" 家族名)
- r334→r336 两包云端交付;HONOR 无线调试直装链+CI keystore 本地落位(签名链打通)
- 细节见 handoffs/你的世界r336交付与TA工具接入.memo.md

## 本窗口新增(11-27)

- 留灯页恢复(r368):envelope 左卡由碎碎念改回留灯(灯泡图+亮灯数,nav lights),碎碎念只保留首页入口
- 写信页(r368):弹层 430×min(86%,640)、输入区约 426px;草稿按助手存 SharedPreferences,重开「接着写」恢复正文/时间,寄出成功清、失败保留(WorldJsBridge get/save/clearLetterDraft)
- 共读学习(r369-r370):章节切分(EPUB spine/TXT 标题正则/PDF 10 页块,旧书从页文本惰性重建)+`digests.json/notes.json/skill_proposals.json`+`ReadTogetherStudyService`(单章聊天模型/整本与自动快速模型、单章失败不中断)+阅读页「读这章/读整本」「TA 的笔记」两 sheet+技能确认+`readTogetherAutoStudy`
- 工具/上下文:read_together 新增 `list_chapters/get_recap/save_note`;ChatService 注入当前章节与摘要状态;`socialAuthorName` 兼容 `ai` 署名
- 本地单测(r370 后):中文路径下 JDK25 的 Gradle worker @argfile UTF-8/GBK 坑,新增 `tools/gradlew-ascii.ps1`(subst ASCII 盘符),readtogether 12 条测试全绿
- r366/r367 历史:月团头像首屏竞态、`read_letter`/预约信到点唤醒 TA;旧验收项仍在
- DB version=40 不变;r370 产物 sha256 `88a371c5…`,gh-proxy 64–87KB/s
- r371 宠物成长批次C 并入(DeepSeek 窗口双线并行,feat/pet-growth-c 基线=r370,cherry-pick 为 `5f8d2080`):阶段美术按档缩放/进阶纪念册(stage_up 事件派生,零 DB)/聊天孵化信号接通(incrementGranary 钩子 bumpChatHatchSignal);其分支 CI run 46018578273 已出 r371 APK
- r377 阅读页四件套(f771ff6c+be7d05f7,run 46115066814):PDF 导入视觉行合并(修句子腰斩)+左缘目录抽屉点章直达+Aa 字体四选(方正仿宋/霞鹜文楷打包)/背景五选+长按手选划线(拖手柄字符级);构建成功 61,579,304B,gh-proxy 151KB/s 当日唯一渠道;验收=PDF 重新导入看书排版、抽屉跳章、字体背景切换、手选划线

## 本窗口新增(11-29 内心世界 r378)

- 机制参考心潮·念本地化(引擎 PolyForm NC/前端 CC BY-NC 禁入仓库,代码数值全自写);
  预览三稿定稿线 v1→v2(letterpress 单页)→v3 七页,预览稿按用户规矩只留本地
- DB v41 三新表(inner_drives 复合主键/inner_thoughts 留50条/inner_dreams)+Migration_40_41
- 引擎:DriveEngine 纯函数(11股涨率/聊天满足/偏爱冷落才涨/负情绪2h半衰/矛盾表/七词映射/
  冲顶阈值)+InnerWorldRecorder decay-on-read;onRound 挂 ChatService 粮仓钩子旁
- 心声念头=兜底分析器同请求扩 iv/th(VitalsTagParser LENIENT_IV/TH 允许逗号),零新增请求
- 注入:drivePrompt「此刻的心事」断言口径(低阈值+无矛盾+无念头不注空话)
- 主动:runDrivePeakCheck 并入 IdleNotifyWorker 15min(想她/牵挂/偏爱≥0.9→triggerDriveNotify
  requireVisibleReply=true,每日一次 preference 水位,23-9 安静)
- 梦:MorningDreamWorker 07:30 自续期,昨夜 23-7 无 USER 消息才算睡,快模型 180s,余韵进念头池
- 页面:assets/inner-world 七页(iw.js 桥优先+浏览器 mock 回退,同一份文件实机/设计模式都跑)+
  InnerWorldJsBridge 全量真实快照(邮戳脉冲派生/星云词 VAD 坐标/轨迹重放/常说词真词频/poke 真脉冲)
- 入口三处(发现页/下拉/角标,innerWorldEnabled 开时角标直达内心世界)+助手页 Switch(默认开)
- r378=run 46246492447,61,646,810B;提交 02af21f4+829f050e;DriveEngineTest 14/14;gh-proxy 169KB/s
