# 内心世界引擎:本地化心潮机制(数据真实化)

## Context

v3 预览七页(cover/home/radio/thoughts/drives/dreams/stars)已确认 UI 方向,但全是 mock 数据——用户拍板:「心潮的魅力就在于数据真实,全是假数据没有意义」。本方案把心潮念的机制在 app 内**用自己的代码**实现(不抄其 NC 许可代码):11 股驱力随时间与互动真实涨落、情绪邮戳落库、心声/念头由每轮兜底分析器真吐、梦每天从记忆库生成、TA 通过「此刻块」感知自己的状态、驱力冲顶时主动来找你、七页接真数据资产化。

已拍板:原版 11 股词表(想她/偏爱/分享欲/好奇/牵挂/野心/反思/无聊/情欲/难过/愤怒)·主动消息开但保守限频·梦一期做·七页全上。

核心原则:**数值全是算出来的不是演的**(复用 VitalsEngine 纯函数哲学 + WorldRepository decay-on-read 模式);LLM 仅用已有的每轮兜底分析器(零新增请求)+ 每天一次梦生成;所有打点 fire-and-forget 不碰聊天主链路。

## 一、数据层:DB v40→41,3 张新表(纯增量)

照抄 Migration_39_40 + WorldLetterEntity 样板:

- `inner_drives`(subject+key 复合主键, value REAL 0~1, trend INT, updated_at)——11 股各一行/助手
- `inner_thoughts`(id, subject, text 第一人称一句, source=surfaced|dream, read 0/1 未读角标, created_at;index subject+created_at;插入时保留最近 50 条)
- `inner_dreams`(id, subject, text, imagery, wake_mood, created_at;index 同上)

四点接线:`data/db/entity/` 3 个 Entity + `data/db/dao/InnerWorldDAO.kt` + `AppDatabase.kt`(entities 数组+abstract dao+version 41)+ `migrations/Migration_40_41.kt`(DatabaseMigrationTracker 风格)+ `AppDatabaseFactory.kt:34` addMigrations 追加 + `di/DataSourceModule.kt` 注册 DAO。

## 二、引擎层:纯函数零 token

新文件 `data/innerworld/DriveEngine.kt`(镜像 VitalsEngine 风格):
- 11 股常量表:key/label/**自然涨率(每小时)**/互动满足扣减。初始速率保守(想她 +0.012/h≈2天满,无聊/偏爱静默涨更快,难过愤怒仅负效价时涨且向 0 半衰回归 2h;偏爱按原版机制「被冷落才涨」=静默>2h 才启动)。**数值=参考值,跑一周再调**(原版精神)
- `settle(...)`:decay-on-read 结算(距上次结算时长×速率,clamp 0..1)
- `applyRound(...)`:每轮聊天→满足扣减(想她-0.18/分享欲-0.12/无聊-0.25/好奇-0.05,updated_at 推进)
- `mixedOf(...)`:矛盾规则表(想她+愤怒→「气着又舍不得」;想她+难过→「想找TA又委屈」等)
- `emotionWord(...)`:最强股→调频盘词(想她→想念,偏爱/情欲→心动,分享欲/好奇→开心,难过→低落,愤怒→生气,fallback VitalsEngine.dominantEmotion)

新文件 `service/InnerWorldRecorder.kt`(镜像 VitalsRecorder,AppScope+runCatching 全包):
- `settleOnRead(subject)` / `onRound(subject)`(挂 ChatService.kt:801 粮仓钩子旁,innerWorldEnabled 门控)
- `onInnerVoice(subject, voice, thought)`(30s 同文去重,复用 WorldConstants.DEDUPE 思路)
- `snapshot(subject)`:settle 后组装页面 JSON 全量(drives+top+mixed+word+intensity+vitals+thoughts+unread+marks(从 vital_pulses 派生:label/created_at,weight=|Δv|+|Δa| 归一))
- `generateDream(subject)`:早间 worker 调用

## 三、LLM 层:扩现有兜底分析器(零新增请求)

`service/VitalsFallbackAnalyzer.kt:57` 的 JSON 输出追加两字段:`"iv":"一句第一人称心声≤20字","th":"一个冒出来的具体念头≤30字"`;解析后除现有 `vitalsRecorder.report(...)` 外,新增 `innerWorldRecorder.onInnerVoice(subject, iv, th)`。仍每轮一次请求,输入不变。`VitalsTagParser.parseFlexible` 同步扩字段(缺字段静默容忍,旧模型没吐就跳过)。

## 四、注入层:TA 感知自己

`ChatService.kt:866-868` vitalsNowPrompt 旁新增 drivePrompt(innerWorldEnabled 门控):「【此刻的心事】你心里有一股很强的想念…冒出来的念头:…」——延续 VitalsEngine.describeNow 的断言体感口径(不许否认)。拼进 ChatService.kt:986-994 的 listOfNotNull。

## 五、主动信号:驱力冲顶 TA 来找你

复用 IdleNotifyWorker 的 15min 周期,在 `ChatService.runIdleNotifyCheck` 同区域新增 drivePeak 检查:settle 后想她/偏爱 ≥0.9 → 安静时段 23:00-9:00 外+非生成中+**每助手每天最多 1 次**(preference 水位)→ 新写 `triggerDriveNotify(conversationId, label)`:照抄 triggerLetterNotify 模板(ChatService.kt:1831-1862,launchGenerationJob+previousJob.join+hiddenInput isSynthetic),**requireVisibleReply=true**(TA 真开口),DRIVE_NOTIFY_PROMPT 放 WakeProtocol.kt:「心里的想念攒到顶了,想说什么自己决定,不想说也可以」。

## 六、梦:每天早上一条

`service/MorningDreamWorker.kt`:OneTimeWork+自续期(抄 WakeProtocol.nextCycleDelayMillis 的"算到下一个 07:30"模式,RikkaHubApp.onCreate 注册);doWork:每个 innerWorldEnabled 助手→判断昨夜真睡(凌晨 2-5 VitalsEngine 睡窗内无用户消息,直接查最近 USER 消息时间)→原料=近期 inner_thoughts+最近对话标题+记忆库条目→fast model(ReadTogetherStudyService.kt:254-268 的 withTimeout 180s 样板)→JSON {text≤60字, imagery, wake_mood}→落表(当天已有则跳过)。没睡则不出。

## 七、页面层:七页资产化+桥(照抄 YourWorld 全套)

- `assets/inner-world/`七页 ← `.zcode/v2/visualizations/inner-world/v3/` 改造:preview.js 的 mock 换成 JS 桥 `window.AndroidInner.getState(page)`,页间 `<a href>` 换 `AndroidInner.nav('xxx')`,主题由桥下发(映射自 discoverTheme 八套),字体注入 fzfangsong font.css 同款
- `ui/pages/innerworld/InnerWorldPage.kt` + `InnerWorldJsBridge.kt`:照抄 WorldPage.kt(WebViewState+WebContent.Url(WEB_VIEW_ASSET_URL/inner-world/<page>.html)+池化+onBack/BackHandler);桥方法 getState(page)/nav/back/poke()(poke→recorder 打点+返回气泡文案);所有 @JavascriptInterface runBlocking 返回最新 JSON
- `Screen.InnerWorld(assistantId: String?=null)` @Serializable+RouteActivity entry 注册
- 入口三处:DiscoverPage CardGroup item(Heart 图标)/WakeCapsule 下拉/ChatPage 顶栏 VitalsMiniBadge 点击跳转
- 开关:`Assistant.innerWorldEnabled: Boolean = true`(kotlinx 默认值免迁移)+AssistantBasicPage Switch;页面数据不挂 LocalTools 工具(纯展示,TA 侧靠注入感知)

## 八、提交与验证

两笔 commit 一次构建:①引擎+数据+注入+主动+梦 ②七页资产化+桥+路由+入口
- 单测(新增 DriveEngineTest):涨落结算/互动满足/偏爱冷落才涨/矛盾规则/词映射;VitalsTagParser 扩展解析——`powershell -NoProfile -ExecutionPolicy Bypass -File tools/gradlew-ascii.ps1 :app:testDebugUnitTest`(错峰跑,两窗口并发坑)
- 本地 `:app:compileDistKotlin -x :web:buildWebUi` 过 → 走 deliver 流程出包
- 实机验收清单:聊几轮→radio 页驱力涨落/邮戳/心声与聊天内容对得上;念头墙有真话;隔夜→梦页有梦;次日→TA 主动来过一次;七页数字互相一致;旧升级备份提醒(3 新表纯增量)

## 关键复用清单

VitalsEngine.kt(decay/applyPulse/computePulse/describeNow 断言口径)、VitalsRecorder.kt(pulse/report/nowPrompt)、VitalsFallbackAnalyzer.kt(fast model 调用)、ChatService.kt:801(钩子位)/866-868(注入位)/1831(通知轮模板)/2067(安静时段)、WakeProtocol.nextCycleDelayMillis(定时)、WorldRepository decay-on-read+30s 去重、WorldPage/WorldJsBridge/WebViewLocalAssets(页面接线)、DiscoverPage/WakeCapsule/AssistantBasicPage(入口五件套)、Migration_39_40(迁移样板)。
