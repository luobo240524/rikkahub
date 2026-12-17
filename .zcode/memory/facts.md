---
summary: 环境约束、关键路径与可复用命令
created: 2026-11-01 22:09
updated: 2026-12-13
status: active
---

# 事实

## 环境

- [2026-11-01] 工作机 C/D 两盘;本地克隆 D:\zcode项目存储文件\rikkahub x(含中文路径);git 在 C:\Program Files\Git
- [2026-11-01] github.com 直连间歇阻断(api.github.com 与 raw 通常可达);gh CLI 用 GH_TOKEN(gho_ token 缺 read:org,已登录),位于 C:\Users\文\tools\gh-cli\bin
- [2026-11-21] 本机无 python/py 且 node 不在 PATH:用 `ELECTRON_RUN_AS_NODE=1 "D:/zcode/ZCode.exe"`(node v24.21.0)做脚本/语法检查/静态服务器;2026-12-05 起系统 node 也可用(v26)
- [2026-11-22] 本地编译链:AS 2026.2.2.9(jbr=JDK25)+SDK D:\AndroidSdk(local.properties)+用户级 gradle.properties `android.overridePathCheck=true`;命令 `JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ANDROID_HOME="D:/AndroidSdk" ./gradlew :app:compileDistKotlin -x :web:buildWebUi`(热缓存 ~8-10min)
- [2026-11-27] 单测统一 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/gradlew-ascii.ps1 :app:testDebugUnitTest [--tests ...]`(subst 挂 ASCII 盘符绕过 JDK25 中文路径 @argfile 坑;需危险全权限);单跑 `:app:kspDistKotlin -x :web:buildWebUi` 约 1 分 20 秒,适合二分
- [2026-12-06] 直跑 `./gradlew` 或复用旧守护进程可能撞 `Cannot create directory 'S:\daemon\9.6.0'`(ascii 脚本退出后留下的守护进程家目录在已删除的临时盘符);症状=构建零进展、daemon 日志每分钟同一句。处置=taskkill java + 确认 subst 无映射 → 用 ascii 脚本(已默认 `--no-daemon`)重跑;构建输出落文件并每 1–2 分钟盯日志,禁止 `| tail`(缓冲到结束)
- [2026-11-01] Context7 MCP 配在 ~/.zcode/cli/config.json 的 mcp.servers;HugeIcons 是 jitpack 依赖,新图标名只能用代码库已用集合验证
- [2026-12-06] ZCode `::visualize` 的 HTML 必须放宿主输出根 `D:\zcode项目存储文件\.zcode\v2\visualizations`(env `ZCODE_GEN_UI_OUTPUT_ROOT`);放仓库 `.zcode` 会报「Gen UI file is outside the host output directory」;图片用 data URI 内嵌(本地路径与 Markdown 图片在客户端不显示)。
- [2026-12-12] 本机无 pwsh 7(只有 Windows PowerShell 5.1):`tools/publish-remote-build.ps1` 的推送重试、构建等待、Release 读取可用,但测速遇 curl 报错会中断(见 lessons);手动补测速:`curl -L --max-time 20 --range 0-4194303 -o /dev/null -w "%{http_code} %{size_download} %{speed_download}" <url>`;digest 用 `gh api repos/luobo240524/rikkahub/releases/tags/custom-build --jq '.assets[]|select(.name=="…")|.digest'`
- [2026-12-14] **本地对齐 eacb68e2**：另一窗口推送 r463–r467 后本地 `6f5d2129..eacb68e2` 快进（FF，tracked 工作区干净）；远端未改记忆库。
- [2026-12-06] Edge headless `--window-size` 小于约 500 会被钳宽(412,860 → 实际约 484×768);手机预览用 `--window-size=800,1000` + 注入 `.phone{width:412px;height:860px}` 再 sharp 裁 824×1720。

## 发布与交付

- [2026-11-01] push `custom-2.5.6` 自动触发 `.github/workflows/custom-build.yml`;版本号 rN=run_number,工作流注入 versionCode=run_number/versionName=2.5.6-rN;run_number 失败/取消不退号(跳号以 release 实际资产名为准)
- [2026-11-01] 纯文档/记忆/工具提交不触发构建:paths-ignore 覆盖 `**.md`、`docs/**`、`tools/**`、`.zcode/**`、`.github/workflows/**`、`.gitignore`(与代码混推则整次构建)
- [2026-11-01] 交付=测速(直连 + gh-proxy/ghproxy/ghfast/gitclone 镜像,4MB range)后给纯文本完整 URL 按速度排序;手机装 arm64 `app-arm64-v8a-dist-rN.apk`(custom-build prerelease)
- [2026-11-14] gh 轮询用 `gh run view <id> --json status,conclusion`(run watch 会吞退出码/误报);失败日志 `gh run view --job <job_id> --log-failed -R luobo240524/rikkahub`
- [2026-11-08] 断连兜底:后台重试 `git -c http.version=HTTP/1.1 ... push`(10s 步进);仍不通→`tools/push-via-api.py`(Git Data API 建 blob/tree/commit/ref + dispatch);**API 推前必须 compare 远端**,旧 base 拼 tree 会覆盖别人改动
- [2026-12-06] **无 Python 的 API 推送**:本机 `python` 是 Store 占位(exit 49),改用 PowerShell 5.1 + `gh.exe api` 建 blob→tree→commit→PATCH ref;大 base64/中文 commit message 写 UTF-8 JSON 文件喂 `--input`;脚本样例 `.zcode/v2/visualizations/r418-fixes/push-api.ps1`(未跟踪);`gh api` 与 `api.github.com` 可用时比 git push 稳
- [2026-12-12] **API 推送(node 版)**:`gh` 已登录 GH_TOKEN,node 可 `execFileSync('gh', ...)` 走 `gh api` 建 blob/tree/commit/PATCH ref;脚本 `.zcode/tmp/push-api-r461.mjs`(未跟踪,可复用);推前校验远端 head==本地 base;`gh api` 首次调用可能超时,重试 2-3 次即过
- [2026-11-23] 本地直装链:keystore 从 export-keystore.yml 导出落 `keystore/debug.keystore`(与 keystore.properties 一起 gitignored);手机=荣耀 100 Pro MAA-AN10(包名 me.rerere.rikkahub.debug),无线调试 adb pair+mDNS;降级拦截用 `adb install -r -d`
- [2026-12-09] 交付台账 r442:66,362,344 B(commit e352d6b5,run#442 success;direct 43–56KB/s,gh-proxy 10–20KB/s,ghfast 000;APK `app-arm64-v8a-dist-r442.apk`)
- [2026-12-10] 交付台账 r452:66,364,384 B sha256 `aaff5cace45e232d654aa76181068990c9c1c47564f59f904c5533136b5f5015`(commit `54694b27`,run 48544999350 success;直连 65KB/s,gh-proxy 34KB/s,ghfast 000;APK `app-arm64-v8a-dist-r452.apk`;r449–r451 被 r443–r448 的构建占用)
- [2026-12-10] 交付台账 r453:66,368,220 B sha256 `24c9ba06225938252770e979767c012780e9d39aab9877a319f948c71760ee47`(commit `2aad98dc`,run 48561939349 success;直连 49KB/s,gh-proxy 4.9KB/s,ghfast 000;APK `app-arm64-v8a-dist-r453.apk`)
- [2026-12-10] 交付台账 r454:66,372,968 B sha256 `bd858fc17eac06fe472497fb39e044391de43dc7dafcbe5afb5750311805d4f8`(commit `1a8656d9`,run 48565143971 success;交付时 github.com/release 下载全通道 000 或 0 速,未测到有效速度;APK `app-arm64-v8a-dist-r454.apk`)
- [2026-12-12] 交付台账 r460:66,406,580 B sha256 `82e3f648c26fdac80622073ef4839a56c426f7aee7f60de70a3562579bb6eb9e`(commit `4f4e2ae5`,run 48819435841 success;交付时 github.com 与主流镜像短时全 000,随后直连恢复 206 约 40KB/s、ghproxy.cn 约 6.5KB/s、api.github.com 资产通道约 34.6KB/s;APK `app-arm64-v8a-dist-r460.apk`)
- [2026-12-12] 交付台账 r461:66,406,932 B sha256 `f478f774c78873709258a1d9b836555bb6a16b92afe70a36de868c03a1c2983a`(远端 API commit `1d502880`,run 48954690935 success;直连 206 约 90KB/s、ghproxy.net 约 11.7KB/s、ghproxy.cn 约 6.7KB/s、ghfast 000;APK `app-arm64-v8a-dist-r461.apk`)
- [2026-12-12] 交付台账 r462:66,407,408 B sha256 `1c7ac987a70a57aa0c05909d826807838f6d7d90dd0a32af46888e61c74c3359`(commit `d411a666`,run 48993626075 success;交付时直连 206 约 27–33KB/s、ghproxy.net 约 9.7KB/s、gh-proxy.com 206 但 30s 零字节、ghfast 000、ghproxy.cn 约 0.5KB/s、gitclone 500;APK `app-arm64-v8a-dist-r462.apk`)
- [2026-12-06] 交付台账(近期,历史见快照):r418 64,679,015 B sha256 `77083896351c9eabc9ae6a7fe6bcd088d08d7de32b2652624fa92f97912741ed`(远端 API commit ead3f96f,run#418 success;本机直连/镜像测速 000 或很慢);r417 66,095,099 B sha256 `e501a5e7dc62bc84573ff1b63624d7ded91b712a764c9679acf440963ef20cf7`(commit 2d5f77f7,run#417 success;交付时 direct/ghfast 000,gh-proxy 约 116–260KB/s);r416 66,092,079 B sha256 `91969a571863f64084834c52c53f32c55aec9c2b564fc8ca2ad68165af79e943`(commit 2f2d18d5,run#416 success;交付时 github.com 断续阻断,恢复后直连采样约 155KB/s);r415 65,940,563 B sha256 `aa7321ec8ccfec65d18bce8297b7de39e20a35b402f1d61b25e1ebc52b56f613`(commit f71c1b3b,直连 2.0MB/s;仅关液态玻璃色散);r414 65,940,831 B sha256 `f9509bdca5313f6b936d7fc2a7812669075e7a0cdce392dac03cbe24a33036a2`(commit 0a6a154d,run#414 success,direct 456KB/s;交付中途 github.com 整域阻断约 20 分钟,api/objects 正常,git push 靠重试第 4 次通过);r413 66,139,531 B sha256 `5cb9e64d…`(direct 74KB/s);r412 64,659,791 B sha256 `8487d14d…`;r409 64,657,783 B sha256 `487e1f2f…`

## 数据库与结构

- [2026-12-11] **DB version=46**;版本史 28→30→31→32→34→35→36→37→40→42→43→44→45→46(46=花园难度 world_state.garden_difficulty,纯增量默认 standard);`app/schemas/<db>/N.json` 全部入库;迁移只做纯增量(CREATE/加列不碰旧数据),手写 SQL 的 DEFAULT 必须与实体 `@ColumnInfo(defaultValue)` 一致
- [2026-12-05] **Room 实体 `@Entity(...)` 必须单行**:KSP 2.3.10 + Room 2.8.5 下多行 `@Entity(indices=[...])` 曾误报「Entity class must be annotated with @Entity」+DAO 全部 no such table;改单行后 0 错误(两实体已留注释)
- [2026-11-04] 导航=androidx.navigation3(NavDisplay+Screen:NavKey 类型化路由,非 NavHost);新表可手写 Migration;整库备份会自动覆盖新表
- [2026-11-08] 版本号/自检:CI 有 Self-Check compileDistKotlin 快速失败步;`versionCode=run_number` 后回退=真降级,需 `-d` 或卸载

## 功能模块(关键路径)

- [2026-12-09] **App 锁(r442)**:`data/applock/`(Crypto/Apps/Policy/VerifyBus)+`service/AppLockAccessibilityService.kt`(只监听 TYPE_WINDOW_STATE_CHANGED,`TYPE_ACCESSIBILITY_OVERLAY`)+`ui/applock/`(悬浮验证页/键盘/图标)+`ui/activity/AppLockBiometricActivity.kt`;Settings 字段 `appLockEnabled/appLockPackages/appLockPinHash/appLockPinLength/appLockOwners`(无 Room 迁移);解锁方 user/assistant/both,TA 用 `app_lock_unlock` 临时解锁(时长自定,默认 5 分钟,不设上限);工具 `app_lock_list/add/remove/unlock` 跟 `LocalToolOption.AppLock` 每助手开关(默认关)。
- [2026-12-09] **唤醒同事项去重(r442)**:`WakeRegistry.markCancelledExactNote(conversationId,note,exceptTaskKey)` 取消同会话 note 精确相同的 PENDING/RETRYING;`ChatService.handleWakeSchedule` 在 fromWake 终态检查前调用(except=本次 key),一次性 taskKey 改为 note 固定(`once`);提示词 `AUTONOMOUS_WAKE_PROMPT`/`WAKE_TRIGGER_PROMPT` 加同一事项约束。
- [2026-12-09] **静默语义**:静默提醒 `requireVisibleReply=false`,可真空闲;定时唤醒事项默认 `requireVisibleReply=true`,空回复/仅工具会判失败重试,不能静默(用户确认维持)。
- [2026-12-10] **远端 r443–r448(本窗口 fetch 合入)**:r443 悬浮验证窗 `FLAG_NOT_FOCUSABLE` 修持续闪屏 + own-package 只认 Activity 类窗口;r444 `alarm_set` 定闹钟(`LocalToolOption.Alarm`,ACTION_SET_ALARM,Manifest SET_ALARM);r445 `app_lock_add` 默认 owner=assistant + 解锁到期强制重锁(GrantStore.grants→scheduleForceLock);r446 唤醒台账 5 处补传 `KEY_NOTE` + `resolveWakeNote`;r447 分屏/小窗绕过修复(`canRetrieveWindowContent` 只读窗口归属包名+600ms 复检);r447b 窗口归属包名改 `w.root?.packageName`;r448 TA 送花不限支(`VASE_GIFT_MAX=Int.MAX_VALUE`)+ `flagRetrieveInteractiveWindows` + 2s 周期复检。远端 head `5d8a99f3`。
- [2026-12-10] **r452 App 锁解锁时长不设上限**:`app_lock_unlock` 的 minutes 与 `AppLockGrantStore.grant` 去掉 1–30 钳制,仅保底 ≥1(默认 5 分钟);`remainingMinutes` 加 Int 溢出保护;工具描述/系统提示/验证页/设置页/助手工具页文案同步改「时长由 TA 自定」。commit `54694b27`,run 48544999350 success,APK 66,364,384 B sha256 `aaff5cac…`。
- [2026-12-10] **r453 App 锁持久化与调度**:授权改存 `Settings.appLockGrants`(包名→到期 epoch 毫秒,wall clock;`PreferencesStore` 键 `app_lock_grants`),进程/手机重启后仍有效;`AppLockPolicy` 的 `AppLockGrantStore` 变纯函数(`isGranted/remainingMinutes/withGrant(保底1/不设上限)`);服务端 `reconcileForceLockJobs` 每包独立 Job,`grants` SharedFlow 删除;周期复检自适应(未启用/空名单/熄屏挂起,锁定前台/验证层 2s,其余 5s);`read_together`(递归)与 `wake_ledger` 纳入备份白名单;`AppLockGrantStoreTest` 7 例通过。commit `2aad98dc`,run 48561939349 success,APK 66,368,220 B sha256 `24c9ba06…`。
- [2026-12-10] **r454 App 锁控制闭环**:Settings 新增 `appLockGraceSeconds`(0/15/30/60,默认 30)与 `appLockDefaultMinutes`(包→分钟,默认 5);设置页新增「当前解锁」卡(剩余分钟 + 立即锁定),宽限期弹窗,解锁方式弹窗(解锁方 + 默认时长 5/15/30/60/120,「完成」写回);无障碍已开启但 `AppLockAccessibilityService.connected=false` 时显示黄色掉线提示;`app_lock_unlock` 未传 minutes 时用每应用默认;移除应用清理 owner/default/grants;revoke 用 `lastGrants` 差集识别,前台正是该应用时立即盖回验证层。commit `1a8656d9`,run 48565143971 success,APK 66,372,968 B sha256 `bd858fc1…`。
- [2026-12-10] **r455/r456 时间轴 3b + 唤醒台账 3c**:时间轴 7 个 DAO 新增时间窗查询(`flowSince`/`flowByAssistantSince`/`flowAllSince`,`created_at >= since`;light 用 `lit_at/out_at`),首屏 14 天、「加载更早」前推 14 天,选旧日期自动扩窗;类型 chips 八类 + 「全部助手」聚合世界三源;动态卡点按跳来源(moment→Moments、checkin→MoodCheckin、secret→Secrets、thought/light/letter→YourWorld 页+assistantId)。唤醒台账新增待触发区(PENDING/RETRYING):取消=`WakeRegistry.markCancelledByTaskKey`+`ChatService.cancelPendingWake`(同步 cancelUniqueWork),改期=`ChatService.reschedulePendingWake`(markPending 写 fireAt + REPLACE 重排;循环任务按 fireAt 反推 spec;过期任务「明天同一时间」从今天起算),历史区加搜索 + 来源/失败 chips。r455 commit `8baa8072`(run 455 因边界修复取消);r456 远端 `959bc287`/本地 `1f45d9a6`(tree 相同),run 48576033611 success,APK 66,387,748 B sha256 `26c4789d…`。
- [2026-12-11] **r459 世界页转场**:新增 `ui/components/webview/PageTransition.kt`(纸色幕布+贺卡轻弹:500ms,alpha 0→1、scale .96→1、translateY 18dp→0、rotate -1.2°→0,Overshoot .55;`onPageCommitVisible` 触发,1.2s 兜底,`areAnimatorsEnabled=false` 直显);`MyWebViewClient` 增加可选 commit 回调;`WorldPage`/`InnerWorldPage` 池复用时目标 URL 不一致先在 factory 里 alpha=0 再 load(修开屏旧页硬切),页内 nav/back 前 `prepareForNav`,onRelease reset;9 个 your-world 页面淡出 .28s/300ms→.16s/170ms、淡入 .36s→.18s。commit `705c7275`,run 48775939208 success,APK 66,388,952 B sha256 `6488776e…`。
- [2026-12-11] **r460 批次 4**:`pet.html` 首屏只等现有宠物图集(按 stage 选 base/adult、去重),App 模式不建 7 张壁纸缩略图,`renderAll` 缺图补载重绘,`loadImage` 失败重试 1 次;`MemoryRecall` 标题兜底目录扩到 `/topics` 及子文件夹(回归 9+17 例通过);`WorldConstants.GardenDifficulty/GardenProfile`(休闲=开花时间/渴速×0.6、虫草概率×0.4、品质衰减×0.6),`world_state.garden_difficulty` + `Migration_45_46`,`GardenEngine.settle(profile=)`、桥 `setGardenDifficulty`、TA 快照显示难度,garden.html 难度选择器(确认弹层+种子天数按难度折算);共读 `ChapterDigest/ReadNote` 落 token 用量、`StudyProgress` 落 `study_progress.json`、`import(pdfPagesPerChapter)`、学习面板(已读/继续读/调用与费用预估)与阅读设置(PDF 5/10/20、全局输入/输出单价)。commit `4f4e2ae5`,run 48819435841。
- [2026-12-12] **r461 唤醒快照与空取消诚实化**:`WakeProtocol.buildWakeTasksPrompt` 生成当前 PENDING/RETRYING 快照(note/类型/时间,最多 10 条),`ChatService` 尾部状态块注入(cacheFriendly 两路径),仅自主唤醒开/非长文/非通话轮;`prettifyWakeTag` 取消文案改「已取消唤醒」;Cancel 未命中时 `hideNoOpCancelTag` 替换标记为说明 + `postCancelMissNote` 回注系统备注;`AUTONOMOUS_WAKE_PROMPT` 规则 3 补「回消息不算取消」;`WakeTasksPromptTest` 6 例。commit `6b34ba6b`。
- [2026-12-12] **r461 TTS 播放倍速**:DeepSeek TTS 无 speed 参数;`VoiceMessageBubble` 对 `tts=true` 的 TA 语音条应用 `settings.defaultTTSPlaybackSpeed`(用户录音原速),播放中实时同步;`TtsController.internalReset()/stop()` 用 `idleState()` 保留倍速;`AudioPlayer.play()` 每分片重设 `playbackParameters`,`setSpeed` 加 `TtsAudioPlayer` 日志。commit `6088cacc`。
- [2026-12-12] **r462 强制分条保护代码**:`BubbleSplitter.FORCE_SPLIT_PROTECTED`(围栏代码块 | 行内代码 | 裸 SVG,顺序敏感)先把三者换成 `\u0000BLK{n}\u0000` 占位符再按空行/句子分条,分完还原;围栏口径与 `splitByMarker` 一致(行首 ``` 到下一个行首 ``` 或文末,流式未闭合也保住);代码块前后补空行单独成条,行内代码占位符补足原长度;`splitByMarker`/`stripSplitMarkersOutsideSvg` 未动;调用点 `ChatMessage.kt` 的 `splitDisplaySegments`(渲染层,数据只存一条)。`BubbleSplitterCodeTest` 5 例。commit `d411a666`。
- [2026-12-14] **远端 r463–r467（另一窗口）**:r463 唤醒设置/取消被接受后回注 isSynthetic 隐藏回执(同名只留最新)+send_sticker 幻觉文本显示层剥除+快照 footer 措辞;r464 空取消未命中直接剥标记、界面不再显示内部说明;r465 唤醒快照只在唤醒触发轮注入(hiddenInput!=null),普通轮不再常驻;r466 快照只列 fireAt 未到点任务(排除刚触发项,修循环断链);r467 isSynthetic 落库持久化+生成流只剔「在途」合成消息(保留已落库合成备注节点,修用户/助手消息互窜与 2/2 假分支)。文件:`ai/ui/Message.kt`、`service/{ChatService,BubbleSplitter,WakeProtocol}.kt`;CI 结果本窗口未核实。
- [2026-11-08] 发现体系:WakeCapsule.kt 顶栏地球下拉(发现/朋友圈/心里话/打卡)+抽屉 ChatDrawer Earth 行;DiscoverTheme.kt 七套主题+装饰 drawBehind;心里话 SecretsLayout 三样式;时间轴 ui/pages/timeline/,通话 ui/pages/call/(VoiceCallPage/VM)
- [2026-12-06] **助手模式**:`Assistant.assistantMode`(AssistantMode.SMALL_PHONE/LONG_FORM,默认 SMALL_PHONE)+ `isLongFormMode`;长文模式在 LocalTools/ChatService/GenerationLoop/VitalsReportTransformer/SocialNotifyController/WorldLetterDeliveryWorker/DreamGenerator/MorningDreamWorker/ReadTogetherStudyService 与 ChatPage/ChatDrawer/ChatInput/ChatMessage/TTSAutoPlay 整组门控;设置页「社交与通话」只留模式+已收纳,对话行为里自主唤醒整组隐藏;字段值全部保留,切回恢复。
- [2026-11-10] 语音:SilenceGuard.kt(归一化 RMS<0.012 持续 3.5s)+SendVoiceTool(send_voice)+VoiceMessageBubble;VoiceCallSessionManager(Koin 单例,后台保活)+VoiceCallForegroundService(microphone)+通话专用模型/工具清理(voiceCallMode 运行时)
- [2026-11-15] 三功能:WebDAV 自动备份(AutoBackupController,每天一次设置+DB)/纪念日(anniversaries 表+anniversary_read/write+当天注入)/通话摘要进时间轴(call_id 元数据去重);社交页顶栏=SocialScrollHeader 随内容滚走
- [2026-11-21] vitals 生命体征:VitalsEngine computePulse/decay+VitalsTagParser+VAD 词典 assets/vitals_vad.json 302 词+VitalsFallbackAnalyzer 兜底+VitalsReportTransformer 流式自评;DB v34→36 vitals_state/vital_pulse
- [2026-11-29] 内心世界:DB v41 三表(inner_drives/inner_thoughts/inner_dreams)+DriveEngine 纯函数(11 股/满足/矛盾表)+InnerWorldRecorder decay-on-read+DriveLexicon 关键词;七页 assets/inner-world(iw.js 桥优先+mock);DreamGenerator 懒生成(05:00 后开页/当天首次聊天);入口发现页/下拉/角标
- [2026-11-27] 共读:data/readtogether/{ReadTogetherChaptering,StudyModels,StudyResultParser}+service/ReadTogetherStudyService(单章聊天模型/整本快速模型,180s)+digests/notes/skill_proposals.json;read_together 增 list_chapters/get_recap/save_note
- [2026-11-27] 信件:WorldLetterEntity/DAO+WorldLetterDeliveryWorker(channel world_letter)+addLetter/openLetter/read_letter;预约信按收件人分流;写信草稿 SharedPreferences(`world_letter_draft`,`<assistantId>_text/_at`)
- [2026-11-23] 字体:方正仿宋 Z02S(免费商用,84 切片 @font-face 家族名 "FangSong")+Great Vibes(OFL,"Segoe Script");注入 `assets/fonts/fzfangsong/font.css`;新页必须带 `world-fonts-injected`+`AW.getWall()`+REGIONS 取色
- [2026-11-22] 你的世界素材:壁纸 7 张 key=stars/butterfly/bedroom/window/seaside/lemon/seawindow;pets cove 四件套(cat/dog/egg/room-sprites,MIT,cove-pet-nest);预览在 `.zcode/v2/visualizations/your-world/`

## 花园 v3(2026-12-05,r413)

- [2026-12-05] DB:world_plants 加 settled_at/quality/bloom_at/cycle,world_state 加 compost(默认 2),新表 world_flowers;Migration_42_43 旧 growth 按档位平移(≥26 盛放/≥14 打苞/≥6 发芽)并重置 thirst=0、last_care_at=settled_at=升级时刻
- [2026-12-05] 引擎 data/world/GardenEngine.kt:settle/stageOf/tierOf/harvestCount/stageProgress/bloomLeftMs/canRegrow/leftText;growth 0~1000 六段,有水分才长、干透暂停、虫×0.5/草×0.7、渴 +4/h、品质干透-0.5/h 带虫-0.25/h、盛放 48h 凋谢
- [2026-12-05] 数值:2–6 天(48/60/72/72/84/96/120/144h);施肥 +150、同盆 6h 冷却、1 堆肥;堆肥初始 2、剪花/归土 +1;多年生剪后回 550 再开、最多 3 茬;送礼 ≤3 支
- [2026-12-05] 结构:data/world/{WorldConstants,WorldPageModels,WorldRepository}+ui/pages/world/WorldJsBridge(失败原因码 not_empty/all_watered/not_thirsty/no_pest/cooldown/no_compost/not_blooming)+WorldTool(fertilize/harvest/tidy/give_flowers);页面 garden.html 用 64 张写实 webp(assets/flowers,8 种×8 格,1.6MB),生成管线 tools/gen_flower_art.mjs(写实水彩,/images/generations 真透明底)
- [2026-12-05] 花语:向日葵「沉默的爱」/风铃草「远方来的祝福」/薄荷「愿与你再次相逢」/郁金香「爱的告白」/雏菊「深藏在心底的爱」/薰衣草「等待爱情」/玫瑰「我爱你」/多肉「坚韧的心」
- [2026-12-06] **花图 2.0(r414)**:切图改整图连通域取整株(回收顶出格子的花头,bbox 中心在格内 80% + 格内像素≥最大 25%),生成 prompt 要求每格顶部留 10%;除郁金香外 7 种 bloom 原被切(薄荷 68/雏菊 36/薰衣草 21/风铃草 21/玫瑰 15/向日葵 12/多肉 7px);薄荷=轮伞小穗、多肉=细长花葶+小瓮形粉橙花已重画,头图保留旧版。
- [2026-12-06] **花卡(r414)**:`world_flowers.gift_note`(v43 已有列,80 字上限)存祝福;user→TA 与 TA→user 都可带;TA `world_read` 快照新增「对方最近送你的花+卡片」;页面花瓶弹层用草书显示 TA 的祝福;押花册点已收集行飘出花卡(`#ovCard`)。
- [2026-12-06] **花束 3.0/r418**:`garden.html` 的 `vaseSvg` 改为手扎花束——花茎从扎带点 (36,48) 发散到花朵、扎带下收成一束,细缎带 + 双耳镂空蝴蝶结 + 窄垂带;枝数=花朵数(删除 `slice(0,3)`),`SPECIES` 的 bell/suc `hang:true` 按茎角 `180+a` 翻转,其他花 `a*0.42` 微倾;叶子在外侧花茎 t=0.28/0.38 取点(靠近缎带),不再固定坐标;熏衣草叶下移、薄荷用 `mint-head-clean.png`(去底叶)且 `baseY=0.20size`。
- [2026-12-06] **送花上限(r418)**:页面勾选去掉 3 支上限,`WorldRepository.gift()` 去掉 `.take(VASE_GIFT_MAX)`;TA 自主 `giveFromVase` 仍 `coerceIn(1,3)`。
- [2026-12-06] **引号虚线/字体名(r418)**:`Assistant.quoteDashUnderline` 独立开关,`QuoteHighlighter.quoteRanges()` 抽区间,`QuoteText.kt` 用 `TextLayoutResult` 逐行 `drawLine` + `PathEffect.dashPathEffect` 画虚线;`Assistant.chatCustomFontName` 存导入名,`FontNameReader` 解析 TTF/OTF/TTC name 表兜底旧数据。
- [2026-12-09] **分支状态**:远端与本地均为 `e352d6b5`(r442,含 r420–r442);对齐前本地提交备份在 `backup/local-before-align-20261208`;tracked 工作区干净,共享分支禁 force push。
- [2026-12-08] **远端后续 r420–r431(另一窗口,记忆库未同步)**:r420 送花贺卡册(`PageGiftRecord`+`gifts`+`#book`);r421 引号颜色自定义取色(`BorderColorEditor`,hex 存 `quoteHighlightColor`);r423 引号虚线美化(基线+4dp、`getBoundingBox` 防溢出);r424 时间感知注入 `nowTimeLine()`;r425 `TimeReminderTransformer` 跳过合成注入块;r426 贴纸拖动排序 `moveTo`;r428 贴纸面板批量粘贴框收成一行;r429 `WakeRegistry` 裁剪方向修复+原子改名;r430 每日唤醒上限接通;r431 GIF 抽帧胶片条。远端 head `de153477`。
- [2026-12-09] **r432–r440(已合入 d7acec89)**:r432 情绪层合入(feat/affect-layer 分支 merge);r434 顶栏迷你角标固定回生命体征页;r435 数值变动档案 AffectLedger(逐 key before→after+来源标记、清零回归);r436 唤醒台账 WakeLedger+驱力冲顶每股每天 3 次/同股冷却 1h+静默阈值 idleNotifyMinutes 可自定;r437 台账置顶;r438 唤醒台账独立页 `Screen.WakeLedger`+行为链按消息节点数回填;r440 设置输入草稿态修复(「30」拼成「3015」)+唤醒上限 0=不限+阈值 ≤1440 保护。DB version=45。
- [2026-11-28] 记忆行级召回:中文≥3 字/英文≥4 字符、最多 8 条/1200 字,跳过 profile/preferences,以 `<memory_recall>` 注入并提示勿重复 memory_read。
- [2026-12-02] 召回标题兜底别名仅限 `/people`、`/areas`;两字实体走 18 分降档通道 + NOISE_MATCHES 滤口语词(回归 25/25)。
- [2026-12-01] 驱力:ev 取 1–2 标签、conf<0.6 忽略;聊天只精准满足 7 股;静默 1h/3h/8h/24h 分档;活动阈值 0.5、主动找你 0.9。
- [2026-11-30] 驱力事件标签=10 选 1 白名单(夸奖/关心/想念/邀约/分享/暧昧/承诺/倾诉/冷落/争吵)。
- [2026-11-29] 驱力速率参考:想她 0.012/h≈3.4 天满、聊天 -0.18;跑一周按体感调 DriveEngine.DRIVES。
- [2026-12-02] 做梦四根因:Settings.dummy `init=true` 取到空模型、REPLACE 取消到点任务、快速模型缺失、JSON 裸围栏解析失败;改 KEEP+`morning_dream_catchup`,睡眠窗 23:00–07:00。
- [2026-11-27] `getDueLetters()` 只返回 `notified_at` 为空;升级前已送达旧信不会补提醒,验收必须写新预约信。
- [2026-11-27] 信件后台唤醒依赖 WorkManager+会话;助手删除/世界关闭视为已处理,无会话则下次启动重试。
- [2026-12-02] 双窗口并发跑 gradle 会抢共享 subst 盘/污染 daemon 注册表;临时用独立 `GRADLE_USER_HOME` 规避;本机 `R:`/`S:` 残留映射需 `subst R: /d` 清理;单测需 danger-full-access 写 `.gradle` 并挂 ASCII 盘。
- [2026-12-06] 生图实际返回 1448×1086(请求 1536×1024),切格仍按 W/4、H/2 可用。
- [2026-11-29] 共读:`chapterSourceHash` 跳过未变章、单章正文截断 16k、300 章≈301 次调用须先成本确认、旧书章节只能从已存页文本重建、记忆写入依赖 `enableMemory`。

## 备份与文件管理(2026-12-14)

- [2026-12-13] **`upload/` 不只聊天附件**:助手头像(`UIAvatar.saveAvatarImage`)、聊天背景(`BackgroundPicker`)、TA 生成图片、用户发的图片/视频/录音/文件都存这里;文件管理页的单删与清理都不看引用,全删会丢头像(「我的世界」封面回退名字首字)。贴纸库在 `files/stickers/`,删除路径对它单独保护。
- [2026-12-13] **备份范围**:自动备份(每天一次)只备设置+数据库、明确不备文件(`AutoBackupController`);手动备份勾「文件」才含 `upload/`、`skills/`、`fonts/`、`read_together/`、`wake_ledger/`;恢复任何选项都会用备份的 `settings.json` 覆盖当前设置,勾「聊天记录」才回滚数据库;自动备份跑完按 `autoBackupKeepCount` 删云端最旧备份。

## r474 五项优化(2026-12-17)

- [2026-12-17] **r470 合流**:主线 merge `537dece4`（`chore(memory): r470 并入 [skip ci]`，父 `67b02f2c`+`d26fc166`）；push 被重置走 API 建合并提交，本地重建同 SHA 对齐。
- [2026-12-17] **放归**:`WorldConstants.PET_RELEASE_MIN_STAGE=2`（有效成长≥100 且陪伴≥14 天）；栖息地 `forest/highland/moonfield/stream/starfield`，`habitatOf` 映射（cove-cat/forest→forest，cove-dog/tide→highland，moon→moonfield，otter→stream，stardust→starfield）；`WorldRepository.releasePet/getReleasedPets` 用 `filesDir/world_released/<assistantId>.json`（ReleasedPetRecord/PageReleasedPet，无 DB 迁移），删宠物行+记 `release` 日志；`WorldRepository` 构造新增 `context`（DI 已补）；`WorldJsBridge.releasePet`、`WorldTool` `release_pet`（note 告别语）；`PetState.released`；`pet.html` 顶部 `#habEntry`/`#habov` 栖息地浮层、档案卡 `#srelease` 放归块（stage≥2）、`#relov` 确认弹层（精灵整格 384×384、background 300% 200% position 0 0 放圆角方框）。
- [2026-12-17] **群聊**:`ModelConsultService`(Koin：settingsStore/providerManager/memoryRepository；`assistantModelNickname`/`assistantSystemPrompt`/`generate` 流式 onPartial/`gameGenerate`)；`ModelGroupRepository` 文件 `filesDir/model_group/<assistantId>.json`；`ModelGroupChatVM/Page`；`Screen.ModelGroupChat(assistantId?)` + `entry`；聊天抽屉「拉群聊」；ViewModelModule 参数化注册；host=当前助手人设+记忆（模型昵称显示），顾问=已配置 Model 无记忆，一问→host 流式→顾问逐个流式，成员可增删/清空记录。`ModelConsultService` 需 `import me.rerere.rikkahub.data.repository.memoryId`。
- [2026-12-17] **游戏室**:`app/src/main/assets/your-world/game.html`（大厅/真心话大冒险/大富翁三视图；`.phone{width:100vw;max-width:412px}` 居中）；发现页「游戏室」→`Screen.YourWorld(page="game")`；真心话大冒险=问题卡+输入框，发送后点评再出下一题，答不上来才弹「真心话/大冒险」二选一；大富翁 16 格、用户/TA 回合、`monopoly_decide` 模型返回 JSON `{buy,say}` 有兜底；桥新增 `getGameMeta()`（返回 `{name,userAlias}`，name 用模型昵称）与 `gameAsk(reqId,scene,context)`（协程→`window.__gameReply(reqId, jsonString)`）；WorldPage 注入 ModelConsultService 并设 `bridge.evalJs`。无桥浏览器走 `mockAsk`。
- [2026-12-17] **模型守卫**:`ai/.../provider/ModelRouteGuard.kt`（`ModelRouteGuardException` 文案「检测到模型被路由替换，已拦截：请求 X，实际返回 Y（端点 Z 疑似中转站换模型）」；normalize 去 `provider/` 前缀、`.`→`-`、`chatgpt-`→`gpt-`、迭代去日期/版本/latest-preview-exp 后缀；不做包含匹配）。接入 OpenAI ChatCompletions（非流式+decoder 首个带 model 分块）、ResponseAPI（非流式+decoder accept 早期 response.model/model+终态）、Claude（非流式+decoder message.model）、Google（非流式 modelVersion+GoogleStreamDecoder 每块）、InteractionsAPI（非流式结果+decoder captureInteraction）；异常经 flow close 上抛 ChatService onFailure 错误卡，不重试。
- [2026-12-17] **上下文用量构成**:`UIMessageAnnotation.ContextUsage(prompt,memory,skills,tools,history,other)`(@SerialName context_usage，落 JSON)；`ContextUsageEstimator`（CJK 1 token/字、其余 4 字符/token；estimateToolSchema）；`GenerationLoop.generateInternal` 返回 ContextUsage（skill 工具名 `use_skill`；system 未归类进 other，合成消息进 other；非 system 非 synthetic 进 history），generateText 在 visualTransforms 前把 annotation 覆盖挂到最新 assistant 消息；`ChatMessageNerdLine` 展开态加「构成」chip → `ContextUsageBreakdownDialog`（六色堆叠条+明细+复制明细，按 `usage.promptTokens` 折算总量）。本地无 tokenizer，数值为估算。
- [2026-12-17] **交付状态/台账 r474**:`1ff22ca8 feat(r474)` 已推 `origin/custom-2.5.6`;CI run#474(run id 50061480370)`success`;APK `app-arm64-v8a-dist-r474.apk` 67,498,605 B sha256 `35ca70d298c651b4094da256f5f5d7d703fb1c864365bad71739eac857e102f5` 已测速交付(直连 000/超时、gh-proxy.com ~23.6KB/s 206、ghproxy.cn ~1.2KB/s、ghfast.top DNS 失败、ghproxy.net 000、api 资产通道需 token ~22.7KB/s);本地编译 BUILD SUCCESSFUL 8m39s。推送注意:`timeout 45 git push` exit 124 仍可能成功,重试前先 API 查 head;`gh` 已登录 luobo240524。
- [2026-12-17] **r474 改稿(预览待确认)**:群聊改为当前对话内开启、结束折叠成卡片进上下文、host 用助手昵称头像、其余模型名+模型头像(AutoAIIcon)、零提示词(guest 只传带名字的群聊记录)、TA 邀请卡+用户选人、顺序三模式+成员主动性四档;撤掉模型守卫;游戏室改 `Assistant.gameRoomEnabled`(小手机内默认关)、聊天 ✨ 菜单入口、记录写进当前对话成卡、页面用助手名;群聊入口移发现页、顶栏下拉=发现页条目。预览在 `.zcode/v2/visualizations/r474-rework/`(宿主 gallery `D:/zcode项目存储文件/.zcode/v2/visualizations/r474-rework-gallery.html`),业务代码未动。
- [2026-12-17] **优化排查 1/6 发现**:①流式每个分块全量重跑显示转换(`GenerationLoop.kt:129/139`→`RegexOutputTransformer.visualTransform`);②每轮整会话重写 3–5 次并全量重建 FTS(`ConversationRepository.updateConversation:307-320`、`MessageFtsManager.indexConversation:55-76`);③每请求从库读全部记忆文件正文,缓存友好注入时同一请求读两遍(`ChatService.kt:1177/1247`,行号以 `eacb68e2` 为准)。

