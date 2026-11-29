---
summary: 环境约束、关键路径与可复用命令
created: 2026-11-01 22:09
updated: 2026-11-27
status: active
---

# 事实

## 环境

- [2026-11-01] 工作机只有 C:/D 两盘(无 F 盘,旧交接文档里的 F:\zcode\rikkahub x 是旧机器路径)
- [2026-11-01] 本机原无 Android SDK/JDK(编译验证曾全靠 CI);2026-11-22 起本地编译链已通,见下方命令
- [2026-11-01] github.com 直连间歇阻断(api.github.com 与 raw.githubusercontent 通常可达);推送失败先重试再等等
- [2026-11-01] gh CLI 用 GH_TOKEN 方式调用(GCM 的 gho_ token 缺 read:org,`gh auth login` 会拒)

## 路径与位置

- [2026-11-01] 本地克隆 D:\zcode项目存储文件\rikkahub x;git 在 C:\Program Files\Git
- [2026-11-01] gh CLI 在 C:\Users\文\tools\gh-cli\bin(已入用户 PATH);GH_TOKEN 已设为用户环境变量
- [2026-11-01] Context7 MCP 配在 ~/.zcode/cli/config.json 的 mcp.servers,查 Compose/Material3/Room API 文档用

## 命令与操作

- [2026-11-01] 发布新版本:改动后 `git push origin custom-2.5.6`,CI 自动构建,版本号 rN=run_number
- [2026-11-01] 纯文档/记忆提交不触发构建:custom-build.yml 配了 paths-ignore(**.md、docs/**、tools/**、.zcode/**、.gitignore),commit 68549ed0;代码改动照常构建
- [2026-11-01] 读构建日志:`gh run view --job <job_id> --log-failed -R luobo240524/rikkahub`
- [2026-11-01] 交付下载链接:先实测速度(直连/gh-proxy.com 等),按速度排序给纯文本完整 URL,不用 markdown 链接
- [2026-11-01] 用户手机装 arm64 变体 app-arm64-v8a-dist-rN.apk,来自 custom-build prerelease
- [2026-11-04] HugeIcons 是 jitpack 依赖(com.github.rikkahub:hugeicons-compose),本机无 gradle 缓存,新图标名只能从代码库已用集合验证(已用名含 Earth/InLove/Clock02/Menu03)
- [2026-11-04] 导航是 androidx.navigation3(NavDisplay+Screen:NavKey 类型化路由,非 NavHost);Room 新表用手写 Migration 免 schema json;整库备份自动覆盖新表——细节在 phase2-blueprint.md
- [2026-11-07] **数据库 version=28**:mood_checkins((date,subject) 唯一索引,重复打卡 REPLACE 覆盖)+moments_posts 两表;DAO 已进 DataSourceModule,LocalTools 10 参注入(AppModule)
- [2026-11-07] **发现体系入口**:收纳菜单 WakeCapsule.kt(发现/打卡/朋友圈三项可导航)+抽屉 ChatDrawer Earth 行;路由 Screen.Discover/Moments/MoodCheckin;页面在 ui/pages/{discover,moments,mood}/,VM 走 koinViewModel+ViewModelModule
- [2026-11-07] **安全模式自动通道**:连续 2 次启动失败后冷启直接进 SafeMode(RouteActivity shouldEnterSafeMode),也可长按应用图标;SafeMode 有一键修复(重置词典+清理库+WAL压缩+VACUUM)
- [2026-11-07] 设置页间距滑杆用 CardGroupScope.formItem;气泡颜色预设 BubbleColorPresets 硬编码中文在 AssistantBasicPage.kt L1594(不走 strings)
- [2026-11-08] **DB version=30**:secrets 加 author 列(user/assistant,纯增量 ALTER);发现体系支持助手写心里话(secrets_write 工具)
- [2026-11-08] **发现页主题系统**:tokens 在 ui/pages/discover/DiscoverTheme.kt(七套:BASELINE_LIGHT/DARK,JOURNAL,GREEN,BLUE,EDITORIAL,STARRY);选择存 DisplaySetting.discoverTheme;装饰全 drawBehind(点阵/星点/水彩晕染/叶形/虚线框);心里话便签纸色=DiscoverTheme.noteColors
- [2026-11-08] **后台提醒链路**:SocialNotifyController(选最近会话+15s去抖+无社交工具跳过)→ChatService.triggerSocialNotify→handleMessageComplete(requireVisibleReply=false);通知摘要文案在三个 VM,"用户"已全部改 TA/对方
- [2026-11-08] NAMING_GUIDE 常量在 service/WakeProtocol.kt——助手提示词称呼指引(自定昵称,禁叫「用户」),声明必须在引用它的 const 之前
- [2026-11-08] r204 交付:直连 1.27MB/s(app-arm64-v8a-dist-r204.apk);Actions run_number 跳号,产物无 r203 直接 r204
- [2026-11-08] **DB version=31**:social_interactions 加 reply_to 列(评论回复目标,user/assistant)+mood_checkins 去 (date,subject) 唯一索引(同日多次打卡,Migration_30_31,DAO 改 insert)
- [2026-11-08] **评论回复语义**:reply_to=null=顶层评论渲染「评论者：内容」;非空=「评论者 回复 被回复者：内容」;UI 点评论行进入回复模式(输入框「回复 xxx」);moments/mood/secrets_interact 工具均有 reply_to 参数,回复 actor=assistant 时后台提醒助手
- [2026-11-08] **心里话三件套无条件授权**(secrets_read/write/interact 不依赖本地工具开关,AssistantLocalToolPage 心里话开关已删);便签互动:助手写的且不可见的才掩码,用户自己的不可见便签始终显示内容+互动
- [2026-11-08] **WakeCapsule=顶栏地球常驻**(点按下拉:发现/朋友圈/心里话/打卡;长按唤醒任务;showFeatureHub 旧路径已删);DrawerAction 固定 40dp 盒(Surface(onClick) 48dp 最小尺寸曾挤爆 6 按钮行,见 lessons)
- [2026-11-08] **版本号跟随构建**:工作流 -PversionCode=${{ run_number }} -PversionName="2.5.6-rN",build.gradle.kts findProperty 接收;关于页显示 2.5.6-rN 可确认覆盖安装生效;CI 有 Self-Check compileDistKotlin 快速失败步(任务名已验证)
- [2026-11-08] 心里话排列样式:SecretsLayout(WATERFALL/LIST/GRID)存 DisplaySetting.secretsLayout,顶栏折叠下拉;便签底行两行布局(窄列防 weight 挤压);便签互动点赞评论+回复+红点(secret 类型)
- [2026-11-08] 杂志主题扁平排版:DiscoverTheme 新增 cardFlat/divider/gbLeftBar(帖子无底卡+底部细横线+互动区左红竖线);CardGroupListItem 自绘行(图标垂直居中,M3 ListItem 带 supporting 时 leading 顶对齐)
- [2026-11-08] r206/r207/r209 交付(r206=十三项+反馈四项,r207=二轮四项,r209=顶栏常驻+版本号+便签修复);超长对话里模型会按历史幻觉"没有某工具",重启 app/开新对话测试
- [2026-11-08] **DB version=32**:timeline_events 表(id/event_date/event_time/title/content/type=auto|manual|reminder/author/remind_at/remind_fired=已看过/conversation_id/created_at/updated_at,索引event_date),Migration_31_32 纯增量;TimelineEventDAO 在 DataSourceModule;串联动态=页面层聚合不落表
- [2026-11-08] **四期新增结构**:ui/pages/timeline/{TimelinePage,TimelineVM}.kt+ui/pages/call/{VoiceCallPage,VoiceCallVM}.kt(路由 Screen.Timeline/VoiceCall);语音条=utils/VoiceRecorder(MediaRecorder m4a→filesDir/voice_notes)+ui/components/message/VoiceMessageBubble(Audio part metadata voice=true/duration);工具 timeline_read/write(无条件授权)+voice_call_ring(voiceCallEnabled 才注入);LocalTools 13参
- [2026-11-08] **语音通话链路**:发现页入口→VoiceCallPage 自动挑会话(lastConversationId→当前助手最近)→VoiceSessionController(实时ASR→LLM→流式TTS);ASR 限 OpenAIRealtime/DashScope/Volcengine 三家(服务器VAD);字幕=voice.transcript+会话流最新assistant回复
- [2026-11-08] **r214 交付**:run 42488845567 success,产物 app-arm64-v8a-dist-r214.apk=2.5.6-r214;本轮 gh-proxy/ghfast/llkk/ghproxy 四镜像全挂,直连 33KB/s 起步会爬坡;CI 自检步四轮全部快速失败兜住 6 类编译错(见 lessons)
- [2026-11-08] 四期预览:.zcode/v2/visualizations/1a148d8…/phase4-preview-v2.html(三屏轮播:聊天/通话/时间轴);多屏预览主题变量须遍历所有 .neu-screen 逐一设置(曾只设屏1致竖线隐形)
- [2026-11-09] **五期新增结构**:BubbleOptics.kt(共享气泡光学:neumorphShadow/liquidGlassShadow/liquidGlassEdge,阴影挂 Surface 前、边缘挂 haze 后);Assistant 新字段 bubbleLiquidStyle(clear/smoked)+discoverEnabled+timelineEnabled;VoiceCall=@Serializable data class(assistantId:String?=null),裸引用必须 Screen.VoiceCall() 带括号;LocalTools 仍 13 参(ttsManager/settingsStore 已在)
- [2026-11-10] **六期新增结构**:SilenceGuard.kt(静音守卫,归一化RMS<0.012持续3.5s触发)+SendVoiceTool.kt(send_voice:TtsSynthesizer 合成→filesDir/voice_replies 落盘→{success,url,duration})+LocalToolOption.SendVoice+MessagePartBlock.VoiceBlock(复用 VoiceMessageBubble)+GenerationLoop.generateText/generateInternal 加 extraSystemPrompt+ChatService.VOICE_CALL_SYSTEM_PROMPT(voice_call 元数据触发)+pcmToWav 移为 AudioPlayer.kt 顶层 public+DisplaySetting.showAsrInputButton+ChatInput.SimpleFaceIcon(自绘笑脸)
- [2026-11-10] **r230 交付**:run 42655766584 success,app-arm64-v8a-dist-r230.apk=2.5.6-r230,直连 1.78MB/s 最快(gh-proxy 24KB/s,ghfast 挂);首轮 r229 被自检步兜出 4 类编译错(见 lessons)后 e51f642f 修复
- [2026-11-10] **本地 git 已 ff 对齐 3e56685a(=远端 HEAD;另一窗口并行推进至 r237/DB33)**——断连期间开发模式=tarball 快照+gh api REST 推送仍可用,但 REST 推完**禁止 reset --hard 回旧基**(会删工作区文件,/recall 读不到;正确做法=fetch 恢复后 ff/restore 指定路径)
- [2026-11-10] 用户通话配置:ASR=阿里云 DashScope(qwen3-asr-flash-realtime),TTS 已配(具体供应商未确认);存量 vadThreshold=0.0 由 omit-if-zero 兜底
- [2026-11-10] 五期预览:.zcode/v2/visualizations/0c00f500…/phase5-accept-preview-v1.html(五屏:气泡强度/顶栏下拉/侧边栏通话/助手开关/液态玻璃)
- [2026-11-11] **r240 交付**:run 42853574288 success,app-arm64-v8a-dist-r240.apk=2.5.6-r240,直连最快(ghfast 当次挂);本地 git 已 ff 对齐 52743384(r245,=远端 HEAD;含唤醒八期:静默提醒每助手开关/地球退化时钟/接力去重+背景遮罩开关)
- [2026-11-11] **聊天输入栏结构**:ChatInput.kt 底部行=模型选择+搜索(SearchPickerButton L499-533)+推理按钮|表情包(send_sticker门控)+「+」(onMoreClick→ChatFilesPickerSheet)+语音条(send_voice门控)+ASR按钮+发送;「+」面板=FilesPicker(附件/注入/压缩上下文/语音模式);语音模式=聊天页内嵌连续语音对话(onStartVoiceMode→rememberVoiceModeStarter,需 server-VAD ASR 三家,非流式整段念,区别于全屏通话页)
- [2026-11-11] **document 模块解析能力**:PdfParser.parserPdf/EpubParser.parse/DocxParser/PptxParser 全部返回整篇 String——无分页/章节结构;共同阅读需扩展 EpubParser 按 spine 章节返回+PDF 按页(PdfRenderer)
- [2026-11-11] **九期评估结论**:搜索收纳=半小时级(ChatInput 删按钮+FilesPicker 加入口);共同阅读可做(TXT/EPUB 一期,新表 books/reading_progress/book_annotations+Screen.BookReader);一起听=机控制可做,网易云无官方 API,社区 API 有 VIP/版权/接口失效三风险,须先向用户声明再动工
- [2026-11-14] **r261-r266 交付链**(通话十期):827678ae 挂后台+按住说话+断线自愈→d25b2cd1 指针API修→b3a1ecbb MiMo回退+「用户」→TA全清理→b815ffa0 四项修(思考常驻/心里话门控/唤醒日志/通话剥标记)→9975f957 提速+通话专用模型生效→0ff915f5 记忆工具恢复→e24a0a72 VAD 1200ms→c86e048d 撤销置顶记忆加戏;产物 r265/r266 同内容
- [2026-11-14] **通话新结构**:VoiceCallSessionManager(Koin单例,替代 VoiceCallVM,koinInject 绑定)持有 TTS/ASR 构建+会话流订阅+eventBus 挂断监听;VoiceCallForegroundService(foregroundServiceType=microphone,Manifest 加 FOREGROUND_SERVICE_MICROPHONE);VoiceCallMiniBar 挂 RouteActivity NavHost 后(Navigator 加 currentKey 判断当前路由);ACTION_RESUME_VOICE_CALL 通知回页
- [2026-11-14] **通话轮瘦身参数**:Assistant.voiceCallMode(运行时字段不落库)→ChatToolFactory 跳过 memory 外全部来源;contextMessageLimit 8;VOICE_CALL_SYSTEM_PROMPT 含禁动作描写+禁分条标记;TTS 软切句 SOFT_SENTENCE_ENDERS(≥24字逗号先开口)
- [2026-11-14] 用户 MiMo TTS:voicedesign 模型;音色描述留空自动降级内置音色(白桦),描述非空走设计模式(音色有漂移是模型特性);VAD/断句设置页可调 300-5000
- [2026-11-14] 共同阅读/一起听/省token 已由其他窗口交付(r250-r257,cb7701e7),无交接快照,细节看提交历史与提交信息
- [2026-11-15] **DB version=34**(Migration_33_34:timeline_events 加 ref_id + 新建 anniversaries 表含 target_year);远端 HEAD=d9ff2ccd(r273=run 43614444979);本地=远端已同步
- [2026-11-15] **自动备份链路**:AutoBackupController(RikkaHubApp AppScope 启动 5s 后检查,距上次≥24h 执行)→webDavSync.backup(items=[DATABASE])→listBackupFiles 裁剪保留份数;开关在备份页提醒 tab(BackupReminderConfig.autoBackupEnabled/KeepCount/lastAutoBackupTime);成功同时更新 lastBackupTime 不再弹手动提醒
- [2026-11-15] **DeepSeek 语音能力边界**:TTS=POST /v1/tools/tts 整段 wav/pcm 24kHz,voice_id 仅 stella/tide,不支持语速,1.5元/万字符(限时),自带 filter_markdown;ASR=REST 整段上传最长 120s/8MiB 非流式(0.39元/h),与实时 ASR 架构不匹配不接
- [2026-11-15] **纪念日结构**:anniversaries(name/month/day/target_year/repeat_yearly/note);工具 anniversary_read(倒计时)/anniversary_write(delete_id/update_id 分支);当天注入走 ChatService.handleMessageComplete 的 extraSystemPrompt listOfNotNull(与一起听/共同阅读同通道,本地工具开关门控);管理页已交付(见下条)
- [2026-11-15] **r274-r280 交付链**:3d65d8de(r274 摘要称呼+通话打字+语音条 ExoPlayer)→561e4f02(r276 唤醒无消息治理)→534bfebc+8a3d2c19(r278 纪念日第二波)→47593d0f(r279 imePadding+删除确认+顶栏滚走)→0f3e77e0(r280 顶栏空隙);r275/r277 CI 自败占号;远端 HEAD=0f3e77e0
- [2026-11-15] **纪念日第二波结构**:Screen.Anniversary+AnniversaryPage/VM(ui/pages/anniversary/,ViewModelModule 注册);TimelineVM 叠 anniversaryDAO 流出 TimelineItem.Anniversary(每年=今年那天,单次=目标年,09:00 排序);时间轴顶栏 CalendarAdd01 入口
- [2026-11-15] **社交页顶栏=SocialScrollHeader**(DiscoverTheme.kt,theme 可空回退 onSurface)作列表首项随内容滚走,已替换 9 页固定 LargeFlexibleTopAppBar(发现/朋友圈/心里话/打卡/时间轴/一起听/共同阅读/纪念日);状态栏高度由 Scaffold innerPadding 提供,头部勿再 statusBarsPadding;删除确认走 RikkaConfirmDialog
- [2026-11-15] **通话打字发送链路**:VoiceSessionController.textInputs 通道+Event.TextInput(select 双源)→打断收音 cancelAndJoin→submitUtterance 与语音同管线;VoiceCallSessionManager.sendText(非通话态拒绝);VoiceCallPage 输入框 imePadding
- [2026-11-15] **通话摘要链路**:notifyCallEnded→summarizeCallForTimeline(answered&&rounds>0)→call_id 元数据圈定轮次→fastModel(generateTitle 同款 providerHandler.generateText 模式)→timeline_events(type=call,ref_id=callId 去重);CallRecordCard=方案C 渐变胶囊(展开切明面板)
- [2026-11-15] **AGENTS.md 新增「Workflow Discipline」节**:四条通用硬规则(修bug禁偷懒/写完即查/结果复查/不清楚就问),每个窗口自动加载;用户明令约束一切任务
- [2026-11-15] r281 交付:run 281 success,app-arm64-v8a-dist-r281.apk(语音条靠右修复,b0b74b22);当次直连/ghfast/ghproxy/llkk/moeyy 全挂,gh-proxy ~73KB/s 唯一可用
- [2026-11-21] **本机无 python/py,node 不在 PATH;Electron-as-node 可用**(ELECTRON_RUN_AS_NODE=1 配 "D:/zcode/ZCode.exe",node v24.21.0)——node --check 语法检查、起临时 http 静态服务器均可;browser-use IAB 不支持 file:// goto(须 localhost 服务器再开);IAB fullPage 截图对超高页平铺错乱(用 setViewportSize+clip)
- [2026-11-21] **内心世界三底座**:①WebView 组件(ui/components/webview/WebView.kt)javaScriptEnabled+domStorage+state.interfaces JS 桥(addJavascriptInterface)+Console 日志调试面板;②web 模块=Ktor CIO 服务器(WebServerManager 手动启停,支持 localhostOnly 绑 127.0.0.1)+REST(routes/:conversations/settings/files/events SSE)+web-ui React 工程由 gradle 打进 static 资源;③vitals 数据面=VitalsVM StateFlow(bpm/breath/valence/arousal/dominance/safety/confidence/moodBase/emotion/modelWord/pulses/curve),replayCurve 重放算法可直接产出情感坐标轨迹
- [2026-11-21] **内心世界预览稿**:D:\zcode项目存储文件\.zcode\v2\visualizations\dd03117802b3ef8308310b75811eebef879026c257461c1e476a9e1d5d55cf29\inner-world-preview-v1.html(会话可视化目录,repo 外不入库,实现时先拷进 .zcode/v2/visualizations/);八主题/戳心/点词弹层/睡醒切换浏览器实测通过
- [2026-11-21] 远端 HEAD=5e9a166f(r322),本地已同步;DB v36;r315/316 vitals 自评协议退到纯后台+思考链静默化(草拟标签也不漏)——与内心世界心声协议直接相关;r318-321 角标 LED/限宽 80dp/顶栏 3:2 分宽;r322 ASR 错误静默化
- [2026-11-21] **r323-326 交付链**:f4ced384(r323 编辑思考+协议转后台+静默化扩面)→ce3480d3(r324 通用尾行词)→48d48eae(r325 裸词升级)→55201148(四技能)→8e5dabf4(r326 角标定宽)→982839e4(docs)=远端 HEAD;DB v36;VitalsReminderInputTransformer.kt 已删除;上游 v3.0.0 的编辑思考实现=ChatInputState.editingReasoning(TextFieldState)+横幅按钮+FullScreenEditor(TextFieldState)重载
- [2026-11-21] **四项目技能**:.zcode/skills/{ui-preview,ui-impl,deliver,rootcause}/SKILL.md——热加载即生效(写入后当次会话即可 Skill 调用);ui-preview 含「参数级小改动免预览」豁免条款
- [2026-11-21] **顶栏角标现状**:ChatPage 标题行分配反转(角标无权重先量,VitalsMiniBadge 文本槽 widthIn(max=80.dp) 未动);「你的世界」探讨结论与分期见 decisions [2026-11-21];内心世界心声源转向=VitalsFallbackAnalyzer prompt 扩 inner_voice
- [2026-11-22] **本地编译链全通(本机不再只能靠 CI)**:AS 2026.2.2.9 在 C:\Program Files\Android\Android Studio(jbr=JDK25)+SDK D:\AndroidSdk(local.properties 已写 sdk.dir,gitignore 覆盖)+用户级 C:\Users\文\.gradle\gradle.properties 加 android.overridePathCheck=true(项目路径含中文 AGP 拦);命令=JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ANDROID_HOME="D:/AndroidSdk" ./gradlew :app:compileDistKotlin -x :web:buildWebUi(热缓存 ~10min);web-ui 依赖已装,node/pnpm 便携版 D:\tools\nodejs\node-v22.14.0-win-x64(用户级 .npmrc 已指 npmmirror;bash 里 pnpm 要 cmd //c 调)
- [2026-11-22] **你的世界素材与预览**:.zcode/v2/visualizations/your-world/ 下 cover-v1~v6.html+assets/(frame-green.jpg 928x1232 水彩花框/frame-variants 四色系/sketch-cover;fonts 47MB 已 gitignore,重取=npmmirror fontsource tarballs 解到 assets/fonts/<名>);本地静态服=ELECTRON_RUN_AS_NODE=1 "D:/zcode/ZCode.exe" .zcode/v2/visualizations/serve.mjs(127.0.0.1:8811)
- [2026-11-22] 本地 git HEAD=8a786b0b(be0b253e 封面预览+素材+serve.mjs、8a786b0b schema v36 入库);app/schemas 36.json 由本地构建生成入库(Room exportSchema 活跃,v37 迁移时同理);push 断连后台重试中,成功与否以远端为准
- [2026-11-22] **你的世界预览定稿线四件**:.zcode/v2/visualizations/your-world/ 下 cover-v7/v8/v9+home-v1+thoughts-v3+lights-v1.html;壁纸取色兜底实现参照各页 applyWall(REGIONS 逐区亮度 tone/panelAlpha+全图平均色派生 paper/paper2/paper3/panelbg);细节见 handoffs/你的世界四页预览与壁纸兜底.memo.md
- [2026-11-22] **your-world assets 新增**:bg-butterfly-water/bg-bedroom-dream/bg-window-butterfly.jpg(壁纸,带小红书水印,正式版建议无水印原图)+bulb-blue.png/bulb-yellow.jpg(原图,前者白底不透明 RGBA)+bulb-blue-cut.png(洪泛抠图成品 629x977 透明底,留灯图标用)
- [2026-11-22] 并行窗口 r327=b1c8ab4b(思维链还原原生,删 VitalsReasoningScrubTransformer);本窗口 git 39c73e1c=远端(7 连推全成功,低速超时+后台重试法);INDEX/分层已更新到四页定稿线
- [2026-11-22] **你的世界宠物素材库定案**:assets/pets/ 下 12 webp≈19MB=cove 四件套(cat/dog/egg/room-sprites-light.webp,384px 格 3×2 姿态系,水彩绒毛)+PetDex 10 张(8 列 9 行帧动画系,**已撤销不上页面**,正式版删);正式版只打包 cove 4 张≈460KB;授权=cove-pet-nest(moonlin1213,MIT,NOTICE 四图共享)+PetDex(CodeWithBasu,MIT);原版 Cove app 闭源不可用,VPet 美术独立版权禁商用,OpenPets(MIT)后备
- [2026-11-22] **cove 玩法数据模型(实现注)**:world_pet_state 加 hatch 列+粮仓全局计数(settings 或全局列);garden 需 garden_log 表(actor/action/plant/time)——v37 五表外新增或并入事件表**待新窗口拍板**;「对话攒粮」接 GenerationLoop 每轮+1;TA 共同照顾接唤醒轮工具;孵化池/稀有概率/信号需求做成常量
- [2026-11-22] 本窗口 git 推进:79edc013(花园 v1-v2)+bfa340f0(宠物 v1-v4+assets 13 webp)=HEAD,叠加并行 r330(db6c31a7,思考清理手动一次性);远端同步一次成功
- [2026-11-23] **你的世界代码结构(DB v37)**:data/db 七实体+七 DAO(world_thoughts/world_lights/world_plants 含 waters/world_pet_state 含 hatch_signals+is_golden/world_pet_events/garden_log/world_state 含 granary+wall_key+deco_key)+Migration_36_37+schema 37.json 入库;data/world/{WorldConstants,WorldRepository(decay-on-read/日记30s去重/金蛋12%),WorldPageModels(页面 DTO+今天/昨天时间口径)};ui/pages/world/{WorldPage(全屏无原生顶栏),WorldJsBridge(@JavascriptInterface:getState/nav/back/各操作→返回该页最新状态 JSON)};data/ai/tools/local/WorldTool(world_read/world_write,LocalTools `if(assistant.worldEnabled)` 注册);资产 app/src/main/assets/your-world/(六页+assets 壁纸/灯泡/pets cove 四件套/字体 fzfangsong 84 切片+great-vibes)
- [2026-11-23] **r334/r336 交付链**:b1dd2a18=r334(390a8601 前的实机首包,run 45036899339);390a8601=r336(run 45045655141,六条反馈修复+TA 工具);产物 app-arm64-v8a-dist-r336.apk,直连 222KB/s 当日最快
- [2026-11-23] **本地直装链**:keystore 从 CI 导出(gh workflow run export-keystore.yml→artifact signing-keystore-backup,sha256 27d748c5…27d 开头)→keystore/debug.keystore 落位(与 keystore.properties 一起 gitignored,storeFile=../keystore/debug.keystore);assembleDist 本地 ~20min(R8);手机=荣耀 100 Pro(MAA-AN10,包名 me.rerere.rikkahub.debug);无线调试:adb pair ip:port 码→adb mdns services 拿 _adb-tls-connect 端口→adb connect→install -r(versionCode 335 覆盖 333 保留数据成功)
- [2026-11-23] **字体来源**:中文=cn-fontsource-fz-fang-song-z-02-s-regular@npmmirror(方正仿宋 Z02S 免费商用,84 woff2 切片+font.css,家族名已改 'FangSong');英文花体=@fontsource/great-vibes 5.3.0(files/great-vibes-latin-400-normal.woff2,家族名写 'Segoe Script' 顶替);六页 head 注入 link+style(world-fonts-injected 标记)
- [2026-11-27] **DB version=40**:新增 world_letters(id/assistant_id/author/content/created_at/scheduled_at/notified_at/opened_at,索引 assistant_id+scheduled_at),Migration_39_40+schema 40.json 入库
- [2026-11-27] **信件链路结构**:WorldLetterEntity/DAO、WorldRepository(addLetter/openLetter/markLetterNotified/getDueLetters/getUnnotifiedScheduledLetters)、WorldLetterDeliveryWorker(OneTimeWork + 通知 channel `world_letter` + ACTION_WORLD_LETTER 深链)、WorldJsBridge addLetter/openLetter + envelope/postoffice state、Screen.YourWorld(page/assistantId/letterId);启动重排在 RikkaHubApp.onCreate
- [2026-11-27] **你的世界页面清单(9)**:cover/home/thoughts/lights/garden/pet/music/envelope/postoffice;字体注入与 applyWall 必须齐全;7 壁纸 key=stars/butterfly/bedroom/window/seaside/lemon/seawindow;envelope 入口替代 home 的 lights 卡
- [2026-11-27] **r364/r365 交付**:r364=run 45841513020(留灯卡跳 envelope+角标待送达);r365=`bcadd2ca`(四项验收修复);产物 app-arm64-v8a-dist-r365.apk,sha256 002a4196…1fdb6,测速直连 92KB/s、gh-proxy 67KB/s、ghfast 000
- [2026-11-27] **r366/r367 交付**:r366=`553e89e2`(run 45982070777,宠物页全部物种贴图首帧前就位);r367=`36d5bcf3`(run 45988818038,read_letter+信件送达分流);产物 app-arm64-v8a-dist-r367.apk 51,216,904 B,sha256 419668f0…ab43;测速直连 356918 B/s、gh-proxy 289154 B/s、ghfast 000;DB version=40 不变
- [2026-11-27] **信件读信链路结构**:LocalTools `worldEnabled` 下挂 `read_letter`(buildReadLetterTool);WorldLetterDeliveryWorker `author=user`→SocialNotifyController.notifyLetterDelivered→ChatService.triggerLetterNotify(LETTER_NOTIFY_PROMPT+letter id),`author=assistant`→原系统通知;read 用户信走 WorldRepository.openLetter 标记 opened_at
- [2026-11-27] **r368 交付**:envelope 左卡改回留灯(灯泡图+亮灯数,nav lights);postoffice 写信弹层 430×min(86%,640)、草稿经 WorldJsBridge get/save/clearLetterDraft 存 SharedPreferences(`world_letter_draft`,key=`<assistantId>_text/_at`,commit 同步);commit `cc6039bf`(run 45996685106),产物 app-arm64-v8a-dist-r368.apk 51,220,724 B sha256 `7383d07b…`,测速 gh-proxy 100–115KB/s、直连/ghfast 000
- [2026-11-27] **共读学习结构(r369-r370)**:`data/readtogether/ReadTogetherChaptering.kt`(ChapterMeta/PagedText/chunkIntoPages/标题正则/pageBlock)、`ReadTogetherStudyModels.kt`(ChapterDigest/ReadNote/SkillProposal/StudyPayload)、`StudyResultParser.kt`;`service/ReadTogetherStudyService.kt`(Koin 单例,Mutex+StateFlow,单章聊天模型/整本与自动快速模型,180s 超时,记忆仅 enableMemory);书目录新增 `digests.json/notes.json/skill_proposals.json`(临时文件+rename);`read_together` 新增 list_chapters/get_recap/save_note;`Assistant.readTogetherAutoStudy`;阅读页顶栏 Bookshelf01+MagicWand01 两 sheet+技能确认;ChatService 注入当前章节与摘要状态
- [2026-11-27] **r369/r370 交付**:r369=`ed34cb52`(run 46017581534),r370=`99fc05bb`(run 46017906196,单章失败不中断);产物 app-arm64-v8a-dist-r370.apk 51,263,744 B sha256 `88a371c5…`;测速 gh-proxy 64–87KB/s、直连 22–44KB/s、ghfast 000;DB version=40 不变
- [2026-11-27] **本地单测入口**:`powershell -NoProfile -ExecutionPolicy Bypass -File tools/gradlew-ascii.ps1 :app:testDebugUnitTest [--tests ...]`——脚本用 subst 给项目与 GRADLE_USER_HOME 临时挂 ASCII 盘符(JDK25 中文 Windows 的 worker @argfile UTF-8/GBK 坑);readtogether 12 条测试已全绿
- [2026-11-27] **r371 并入与双线约定**:DeepSeek 窗口的宠物成长批次C 提交在 feat/pet-growth-c 分支(基线=r370,`080689ee`,只动 4 文件刻意避开 r369-r370 在改路径),cherry-pick 为 `5f8d2080` 进 custom-2.5.6 零冲突;其分支 CI run 46018578273 已出 app-arm64-v8a-dist-r371.apk;**双线约定(用户定)= 推版本时顺带推记忆,chore(memory) 提交走 paths-ignore 不触发构建不占号**
- [2026-11-28] **r377 交付(阅读页四件套+PDF 分句修复)**:run 46115066814,产物 app-arm64-v8a-dist-r377.apk 61,579,304 B(比 r376 大 10MB=字体);两笔提交 `f771ff6c`(PDF 视觉行合并 joinPdfVisualLines+5 单测)+ `be7d05f7`(目录抽屉/Aa 字体背景/手选划线);测速直连 000、gh-proxy 151KB/s 唯一可用
- [2026-11-28] **r377 结构**:字体打包=res/font/fz_fangsong.ttf(方正仿宋 Z02S 3.7MB,wordshub/free-font 源)+lxgw_wenkai.ttf(霞鹜文楷 Lite Regular v1.530 13.3MB,OFL 全文与来源说明在 assets/fonts/);阅读偏好=DisplaySetting.readFont/readBg(全局,不分书);手选划线=ParagraphText 内 TextLayoutResult.getCursorRect 定位双手柄,detectDragGestures 按 getOffsetForPosition 吸附字符;annotations 加 kind=custom+sOffset/eOffset(旧 JSON 兼容);目录抽屉=左缘 26dp 手势条(点按或 >30% 宽横拖),Animatable 0→1 滑入
- [2026-11-28] **Compose 引用坑(r377 连踩 6 个)**:`positionInRoot` 是 `androidx.compose.ui.layout` 的 LayoutCoordinates 扩展函数(input.pointer 包没有,PointerInputChange 也没有);组合作用域里 `dp.toPx()` 必须写成 `with(LocalDensity.current){}`;fillMaxHeight 漏 import;UI 扩展 API 拿不准先 grep 仓库既有用法
- [2026-11-28] **r375 记忆召回结构(吸收自 DSH 快照)**:`data/ai/prompts/MemoryRecall.kt` 按行拆条目+最长公共子串匹配(中文≥3字/英文≥4字符,滤虚词,上限 8 条/1200 字,profile/preferences 跳过);`buildMemoryPrompt(files,userText)` 追加 `<memory_recall>` XML 转义块;GenerationLoop 传最后一条 USER 的 toText();MemoryRecallTest 8 例(**仍未跑**,需腾 2GB 内存走 gradlew-ascii);r375 run 46030650058 success,sha256 e2991dc2…;并入主线=91391db3([skip ci] 实测没触发构建)
- [2026-11-28] **r371-r377 号账对齐(吸收自 DSH 快照+本窗口)**:r371=批次C 侧包;r372=批次C 并入主线(a688fec3);r373/r374=废号(DSH 编译失败+推送失败误 dispatch);r375=记忆召回(侧分支);r376=主线整合包(dispatch,032a05c0 含记忆召回合并+批次C);r377=阅读页四件套(be7d05f7)。r376=61,272,304B 附近,run 46103505350
- [2026-11-28] **r376 交付**:主线 dispatch(run 46103505350)= 批次C+记忆召回合并态首包,51,268,860 B sha256 b9e16b10…;当时直连 3.7MB/s 飞起;与 r377 的关系=r377 又加了阅读页四件套与 PDF 修复
- [2026-11-29] **r378 交付(内心世界引擎+七页,run 46246492447 success)**:机制参考心潮·念公开文档本地化(代码/数值全自写,其引擎=PolyForm NC、前端=CC BY-NC 4.0 禁入仓库,参考源在 D:\zcode项目存储文件\tmp-xinchao-ref 只读);①DB v41 三新表(inner_drives 复合主键/inner_thoughts 保留50条/inner_dreams)+Migration_40_41;②DriveEngine 纯函数:原版11股(想她0.012/h/偏爱静默2h才涨/难过愤怒负效价涨+2h半衰回归/无聊闲时翻倍),聊天满足扣减(想她-0.18),矛盾规则表,七词映射;③InnerWorldRecorder decay-on-read 结算,onRound 挂 ChatService:801 粮仓旁;④兜底分析器同请求扩 iv/th 字段(VitalsTagParser.parseFlexible 同步扩,LENIENT_IV/TH 允许逗号);⑤drivePrompt 断言口径注入(低于阈值+无矛盾+无念头不注空话);⑥runDrivePeakCheck 并入 IdleNotifyWorker 15min 周期:想她/牵挂/偏爱≥0.9→triggerDriveNotify(requireVisibleReply=true,每日一次 preference 水位);⑦MorningDreamWorker 07:30 自续期,昨夜23-7无 USER 消息才算睡,快模型180s 超时织梦落库+余韵进念头池;⑧七页 assets/inner-world(iw.js 桥优先+mock 回退,字体引用 ../your-world/assets/fonts/fzfangsong/font.css),InnerWorldJsBridge:getState 全量真实快照(邮戳=vital_pulses self_report 派生/星云词=VAD词典坐标/轨迹=脉冲重放/常说词=聊天二元组词频≥3/poke 真脉冲);⑨Screen.InnerWorld+发现页/下拉/角标三入口+助手页 Switch;测速 gh-proxy 169KB/s 唯一可用;编译坑集已迁 lessons.md
- [2026-11-29] **r379 交付(内心世界六件显示修复+唤醒治理,run 46260239443 success,commit 67728e0d)**:①状态栏让位=InnerWorldPage 算 statusBars inset 换算 CSS px 经桥 safeTop 下发,iw.css 顶栏 padding calc(14px+var(--safe-top)),纸色铺状态栏底深色主题不出异色带;②星云词=⚠️噪音过滤(与VitalsVM同口径)+同词去重+360×280坐标系碰撞避让迭代挤开;③home 调频盘奇偶两行交错(.w.alt top:26px)+非活跃词 ink4→ink3;④minibars 标签 2.8em→3.2em(分享欲不换行);⑤常说词加单字虚词表(的了在你我…)+甜词白名单(想你/想我/陪我/一直/一起/好梦等),刻意不含想/一/好/和/对/跟;⑥home 驱力卡 top3 原来没排序(固定前三股)已修+全0文案「都还在悄悄酝酿」;⑦唤醒治理:runDrivePeakCheck 加 autonomousWake 双门控,innerWorldEnabled 默认 true→false,PreferenceStoreV4Migration 存量一次性置关(⚠️升级后所有助手内心世界被重置关,含温叙安,需手动开);产物 61,650,726 B sha256 95c8f6cf…d561;测速 gh-proxy 157KB/s 唯一可用,直连/ghfast 000
- [2026-11-30] **r381 交付(内心世界三件,commit 1ef44fdf,run 46285781910)**:①聊天心声折叠角标=UIMessageAnnotation 加 InnerVoice 成员(@SerialName inner_voice),TransformerContext 扩 conversationId,GenerationLoop→onGenerationFinish 传入,分析器异步产 iv 后经 ChatService.attachInnerVoice 写回该轮助手消息(生成进行中跳过防覆盖流式,已有不重复挂),ChatMessage 气泡下 ✧心声 角标点开展纸片卡(UI 预览四格定稿:折叠/展开/深色两态);②念头墙=DAO countThoughts 真实总数+latestThoughts 50 全量给页面,thoughts.html 6 条一页「还有 N 条」翻页,mock 补 14 条;③驱力事件标签第三层=分析器同请求扩 ev 字段(10 选 1 或空),DriveEngine.EVENT_RULES 纯函数查表 applyEvent(夸奖→偏爱+0.06 等 10 条,钳 0~1),VitalsTagParser LENIENT_EV,InnerWorldRecorder.onDriveEvent fire-and-forget;DriveEngineTest 19 例全绿(教训:测试断言自相矛盾一处,tail 截断吃日志复踩一次);r380 号被 harness petart 侧分支 dispatch 占走(run 46280571982),本构建=381,提交标签 r380 未改;petart(潮鳞小青龙+五物种成年图集+5 房间壁纸)已并入主线 3a84d7f6
