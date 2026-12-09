---
summary: 踩坑记录:现象、根因与规避方式
created: 2026-11-01 22:09
updated: 2026-12-08
status: active
---

# 教训

- [2026-11-01] **工具/安装/日志基础坑**:Room `SupportSQLiteDatabase` 只有 query()/execSQL()(PRAGMA 返回行一律 query());普通 shell 无管理员权限装不了 MSI(Start-Process -Verb RunAs 提权);未认证 API 读不到 Actions 日志(403),用 gh CLI + GH_TOKEN
- [2026-11-02] **类型猜错的坑**:`UIMessage.modelId` 是 `Uuid?`(`?.toString()`);`UIMessage.createdAt` 是 kotlinx.datetime LocalDateTime(进 java.time 先 toJavaLocalDateTime);`assistantId` 是 Uuid(三处都要 .toString(),否则 ARGUMENT_TYPE_MISMATCH);`Tool.execute` 必须返回 List<UIMessagePart>(String 要包 listOf(Text));`WebDavBackupItem` 字段是 displayName 不是 name——用外部类型前先读定义
- [2026-11-04] **Compose/DrawScope API 现状**:BOM 2026.09 移除 drawscope ClipMode/drawOutline(用 drawPath+arcTo/drawRoundRect/drawLine);drawArc 只有 topLeft+size(drawCircle 才有 center+radius);RoundRect 无四裸 Float 重载;Offset 在 ui.geometry、StrokeCap 在 ui.graphics;`positionInRoot` 在 ui.layout;`PointerInputChange` 无 isCancelled(用 isConsumed),awaitFirstDown 在 foundation.gestures;形状圆角一律从 shape.createOutline 的 RoundRect 取(矮气泡系统钳制)
- [2026-11-07] **本项目 DSL/扩展坑**:本地工具 args 是 JsonElement(先 `args as? JsonObject`);PaddingValues.plus 是项目自定义扩展(import me.rerere.rikkahub.utils.plus);设置页列表是 CardGroup DSL 无尾 lambda(滑杆用 formItem);Screen 定义在 RouteActivity.kt 文件级(import me.rerere.rikkahub.Screen);ChatPage 顶栏 actions 独立作用域(拿不到外层 vm)
- [2026-11-08] **M3 布局坑合集**:Surface(onClick) 内置 48dp 最小触摸(密集按钮行用固定 40dp 容器+clickable);ListItem 带 supporting 时 leading 顶对齐(垂直居中自绘行);窄列 Row 的 weight(1f) 会被非 weight 内容挤到 0 宽(拆两行/固定内容 maxLines);权重配额叠加内部限宽=双重压缩(先想「谁先量、谁吃剩余」);fillMaxWidth 子项撑满 wrap-content 父 Column 挤偏兄弟(r281 语音条靠左根因)
- [2026-11-06] **图标显小不一定是容器小** — Settings03 glyph 自带视口留白,换图标才治本;HugeIcons 必须双 import(object+stroke.X),新图标名只能用代码库已用集合验证
- [2026-11-08] **Kotlin 语言坑合集**:const val 禁前向引用;顶层 const 跨包不能「文件名.属性」寻址(import 直引);`$var` 直接接中文会并成中文标识符(必须 `${var}`,审计 grep -P '\$[a-zA-Z][a-zA-Z0-9_]*[\x{4e00}-\x{9fa5}]');KDoc 内写 `*/` 会提前闭合;sealed class 加成员必须 grep 全部穷尽 when 与 X::class(编译失败兜出);局部变量先声明后使用;runCatching 是 stdlib;launch/import 忘导最常见;`joinToString` 的 transform 非内联(不能调 @Composable);buildJsonObject 里 put(Boolean/Int) 需 import kotlinx.serialization.json.put
- [2026-11-08] **写完即查的边界**:新建/重写文件要「符号→导入清单」逐个核对(重读改动区盯不出丢导入);Edit replace_all 缩进陷阱(grep -c 核对处数);AppDatabase 加 DAO 漏 import→KSP MissingType 不指名类型
- [2026-11-15] **Room/迁移坑**:手写迁移 SQL 不能带 DEFAULT 子句(除非实体 @ColumnInfo(defaultValue)),否则 schema 校验崩;实体列与迁移注册必须一致
- [2026-12-05] **Room 实体 `@Entity(...)` 必须单行** — KSP 2.3.10 + Room 2.8.5 下多行 `@Entity(indices=[...])` 会让 Room 误报「Entity class must be annotated with @Entity」+该实体 DAO 全部 `no such table`;清 KSP 缓存/关增量/KDoc/行注释/列数/字节偏移都排除了,老实体同写法却正常(触发条件未完全摸清);改单行立即 0 错误
- [2026-11-08] **CI/推送/编号坑**:Actions run_number 会跳号(以 release 实际资产名为准);CI 失败/取消也占号;push 成功但 workflow 偶发未触发(45s 查 gh run list,没触发手动 workflow run);gh run watch 经管道吞 --exit-status 误报(轮询 run view --json status,conclusion 最稳);bash 管道吞退出码(`| tail && echo OK` 永远 OK);heredoc+sed 拼多行 commit message 会炸
- [2026-11-08] **断连处置**:直连间歇断(push 第 8 次成功、fetch 12 次全败都出现过);后台重试循环(10-60s 步进,HTTP/1.1)通常能过;REST/API 兜底已验证,但推前必须 compare 远端;推送失败先核 remote ref 再动(曾白建 orphan commit);`GIT_HTTP_LOW_SPEED_LIMIT=1000 TIME=15 timeout 45` 让失败秒级暴露
- [2026-11-08] **文件编码/写入**:PowerShell Set-Content 会把 UTF-8 YAML 写成 GBK+NEL(workflow 0 秒失败),yml/xml 只用 Edit 工具并 file 验编码;预览/内联 HTML 必须首行 meta charset(否则按 1252 解码中文乱码),引用路径用正斜杠
- [2026-11-14] **共享解析点加无条件「最优先」覆盖=劫持所有调用方** — r264 把 voiceCallModelId 放进全局模型链首,普通聊天/唤醒/后台全被劫持;修法=按触发条件分支;全局链路改动先问「不触发的场景走哪条分支」
- [2026-11-14] **通话链路不走消息标记管线** — TTS/字幕/收纳卡会裸露 <split/>/<wake>,用 stripChatControlMarkers 剥离;唤醒保留可见回复前必须 finishInterruptedPendingTools 收尾(残缺回复带 pending 工具会被 checkInvalidMessages 整条删除);只认用户可见内容(纯思考/工具调用不算)
- [2026-11-14] **通话「我在听」三根因** — VOICE_COMMUNICATION 静音无检测+空转写静默无限循环+DashScope 阈值 0.0/重连 errorMessage 自杀;静音守卫+空转写计数+omit-if-zero 三招;共享 TtsController 被抢占会卡「正在说」
- [2026-11-15] **edge-to-edge 输入区** — adjustResize 不生效,必须 .imePadding();Scaffold 无顶栏时 innerPadding 已含状态栏,自绘头部再加 statusBarsPadding=双重空隙
- [2026-11-18] **弹层/坐标/装饰图**:popover 必须实底色(半透明主题卡会透视);主题系统要同时给 card(可半透明)与 card-solid;同一坐标换算双轨拆开(SVG 几何吃 viewBox 数值,HTML 覆盖层吃百分比);固定比例装饰图硬拉全屏=变形/裁花(四角取材+mask 羽化,暗色下 brightness+sepia+hue-rotate)
- [2026-11-18] **::visualize 内联卡片同样要首行 meta charset + 正斜杠路径** — 宿主无 charset 线索按 1252 解码乱码;经带 charset 头的本地服务器测不出,内联宿主才暴露
- [2026-11-22] **HTML/JS 页面新文件三类半死**:引用不存在的 id=整脚本中断(自查每个 getElementById 目标存在);少一个闭合 div=后续卡片嵌进前卡(截图过一眼);参数化函数没人传参=NaN(默认值写函数体内);另:SVG rect fill:none=透明主体、clip-path 封盖+同色纸=隐形、--c-line 禁用于物件描线
- [2026-11-22] **PNG 带 RGBA≠透明**(canvas 像素探测);水彩图真抠图=边缘洪泛清外围近白区(内部白保留);透明 PNG 边缘脏 RGB 要 decontaminate
- [2026-11-27] **新增世界页必须三件套** — 字体注入(fzfangsong link+GreatVibes+world-fonts-injected)+AW.getWall 壁纸跟随+REGIONS 取色;浏览器看不出来,实机才暴露;验收用 document.fonts.check 与 bg computed style 探针
- [2026-11-27] **WebView 合成层 background-image 首屏可能不重绘** — 带 glow 动画的 .ava 头像空白,点一下才出现;用真实 `<img>` 子节点+reflow
- [2026-11-27] **动态物种贴图未解码完就 renderAll=头像首屏空白** — boot 只 await 初始 PETS;修法=首帧前 await 全部 SPECIES 并 catch 单图失败;复现要延迟图片响应
- [2026-11-27] **disabled 按钮不派发 click** — 冷却提示要重复点出剩余分钟,去掉 disabled 保留外观
- [2026-11-27] **中文路径下 testDebugUnitTest 必失败** — JDK25 sun.jnu.encoding=GBK 读 UTF-8 @argfile 报 GradleWorkerMain 找不到;环境变量改不动;用 tools/gradlew-ascii.ps1(subst)
- [2026-12-05] **直跑 gradlew 报 `S:\daemon` 不存在** — 别的窗口 ascii 脚本留下的守护进程家目录在临时盘符;改用 ascii 脚本或 gradlew --stop
- [2026-11-22] **本地工具链坑**:corepack 会往 package.json 写 packageManager(用 COREPACK_ENABLE_AUTO_PIN=0);pnpm12 首跑从 GitHub 拉二进制(用户级 .npmrc 指 npmmirror);pnpm.cmd shim 用 Write 工具写(printf 的 \n 吃路径);winget --disable-interactivity 装 GUI=假成功(必须让 UAC 弹「是」)
- [2026-11-23] **HONOR USB 无 ADB 接口** — PnP 只见 MTP+HDB 时 USB 调试没暴露;USB 调试开关+仅充电↔传输文件切一次重枚举;仍不行走无线调试(adb pair+mDNS,配对码随弹窗失效);dist 包非 debuggable(BuildConfig.DEBUG=false 无 chrome inspect,console 走 logcat WebView);keystore.properties storeFile 相对 app/ 目录
- [2026-11-21] **IAB（浏览器自动化）截图/标签页坑合集** — fullPage/超高页平铺错乱(固定 412×860 小视口整页截);clip 内部滚动容器出重复伪影(DOM 探针定真伪);渲染滞后(等 600-900ms 补截);标签页随时释放(tabs.list→claimTab);file:// goto 不支持(起本地 http);改临时 CSS 必须还原+reload
- [2026-11-22] **git/gh API 细节**:gh api 拉大二进制用 `-H "Accept: application/vnd.github.raw"`(contents base64 对大文件为空);勿用空 GH_TOKEN 覆盖环境变量;REST 推 blob 大 base64 超 Windows 32KB 参数上限(--input 文件),更新 ref 必须 PATCH,孤儿 commit 是 -p parents= 传字符串所致
- [2026-11-15] **用户发来的导出文件先验归属** — 头像/路径包名(.debug=X)一验便知;「官方版」settings.json 实为 X 备份
- [2026-12-05] **纯函数测试的断言本身也会错** — stageOf(779) 是抽枝段末尾(门槛 780 进打苞),首轮 20 条就它挂;门槛断言把每段起止摆出来核对
- [2026-12-06] **4×2 生成图切格硬裁会切平花头** — 模型会把植株/花穗顶出格子上边界,按格 extract 会在边界切平(薄荷 68px、雏菊 36px…);改为整图连通域取整株,并让生成 prompt 每格顶部留 10%,双保险。
- [2026-12-06] **Edge headless 小窗口会被钳宽** — `--window-size=412,860` 实际视口约 484×768,截图右侧被裁/错位;手机预览用大窗口 + 注入 `.phone{width:412px;height:860px}` 再 sharp 裁。
- [2026-12-06] **`::visualize` 只认 ZCODE_GEN_UI_OUTPUT_ROOT** — 放仓库 `.zcode/v2/visualizations` 会报「Gen UI file is outside the host output directory」;必须放 `D:\zcode项目存储文件\.zcode\v2\visualizations`。用户客户端不显示 Markdown 本地图片与 `nodeRepl.emitImage`;传图用 `::visualize` + data URI 内嵌 HTML。
- [2026-12-06] **`::visualize` 要的是 HTML 片段,不是完整文档** — 带 `<!DOCTYPE>/<html>/<body>` 的文件客户端报 `Gen UI requires an HTML fragment`;改为首行 `<meta charset="utf-8">` + 单个带作用域 id 的 `<div>` 片段(样式全部 `#id` 前缀)即可正常渲染,宽屏并排、窄屏自动换行。
- [2026-12-06] **Gradle 守护进程绑在临时盘符 = 编译假死(155 分钟,复发第 3 次)** — `gradlew-ascii.ps1` 退出时删掉 subst 盘符,但守护进程家目录记在 `S:\`,下次复用它每分钟报 `Cannot create directory 'S:\daemon\9.6.0'`,构建零进展;`tasklist` 里 java 仍在、内存缓慢涨,但 `app/build/tmp/kotlin-classes/dist` 始终不出现,`daemon-*.out.log` 全是同一句。处置=`taskkill //PID <java> //F` + `subst` 确认无映射 → 加 `--no-daemon` 重跑。**预防已落地**:脚本默认注入 `--no-daemon`;构建输出必须重定向到文件(禁止 `| tail`,管道会缓冲到进程结束),长构建每 1–2 分钟看日志尾部,连续 3 分钟无新 `> Task` 或出现 `S:\daemon` 报错立即 kill 重跑,不许「等它自己好」。
- [2026-12-06] **推送重试循环禁止 `if git push | tail; then`** — 管道判断的是 tail 的退出码,永远为 0,会把失败误报成成功(本轮实际发生一次);必须 `out=$(git push 2>&1); code=$?` 再判 `$code`。
- [2026-12-01] **增量编译缓存混根** — 直连 `D:\` 与 ascii `R:\` 跑同一 variant 报 different roots(r406/r413 复发);清 `compileDistKotlin`+configuration-cache+`registry.bin*` 重编。
- [2026-12-03] **WorkManager 同名 KEEP 自续期会丢次日任务** — worker 运行中自续期被丢弃;唯一名必须带日期。
- [2026-12-03] **CI runner 的 NDK 28.2 下载偶发坏包** — 报 `Archive is not a ZIP archive`;rerun/预装重试,不是代码问题。
- [2026-12-02] **SVG 不能进 BitmapFactory** — decode null 后压缩崩;无宽高 SVG 在 ImagePreviewDialog 空白;Backdrop 采样层只能包背景,包到列表会自采样反馈。
- [2026-12-03] **裸 `<svg>` ≠ ```svg** — GFM 透传 svg 元素,旧分支只取文本致空白;`outerHtml()` 需补 xmlns;WebView 抓帧失败会静默退化为新页淡入。
- [2026-11-29] **JS 对象没有 forEach** — 数组才有,预览脚本会整页崩;HTML 预览必须 browser-use 实测。
- [2026-11-29] **JS TDZ 静默炸** — `let` 必须声明在 initPage/onData 回调引用之前(radio 页针不滑根因)。
- [2026-11-27] **subst 不接受尾反斜杠盘符;PowerShell 读无 BOM UTF-8 `.ps1` 按 GBK 乱码** — 脚本须存 with BOM;CI 不跑测试,改签名要 grep 测试调用点。
- [2026-11-28] **先确认推送成功并经 API 校验远端 sha 再 dispatch** — 否则跑到旧 sha 废号(#373/#374);github 直连可用 `http.curloptResolve` 固定 IP。
- [2026-11-30] **异步写回消息用整会话 read-modify-write 会覆盖流式内容** — 生成进行中必须跳过。
- [2026-12-01] **`isSynthetic` 是 @Transient 不落库** — 活动轮必须在落库路径过滤,不能只打标记。
- [2026-11-27] **池化 WebView 同 URL 复用不会重载** — 深链须显式强制重载一次;`WorldJsBridge.letterId` 须改可变字段。
- [2026-11-27] **通知 worker 必须先查通知权限再 `markNotified`** — 否则无权限时信被静默吞掉。
- [2026-12-06] **`TextOverflow` 的包是 `androidx.compose.ui.text.style`** — 写成 `androidx.compose.ui.text.TextOverflow` 编译报 Unresolved reference;`QuoteText.kt` 首次编译即此错(12m43s 后失败)。
- [2026-12-06] **花头图自带叶子会造成"花长在叶子上"** — 薄荷 `mint-head.webp` 底部两大叶、薰衣草紫穗下也有叶;茎接在叶子下面视觉上就是花长在叶上。处理=花束内用去叶图(`mint-head-clean.png` 抠绿/裁底)或把叶子下移到缎带附近,让茎完整露出。
- [2026-12-06] **PowerShell 5.1 读无 BOM UTF-8 脚本按 GBK 解码 + 自定义 `function Gh` 遮蔽 `gh.exe`** — 含中文路径的 `.ps1` 报"找不到路径 D:\zcode椤圭洰…";必须 UTF-8 with BOM。`& gh @cmd` 会递归调用同名函数报 CallDepthOverflow;用 `gh.exe` 或唯一函数名,数组参数用 `-cmd @(...)` 命名传参。
- [2026-12-06] **GitHub API 推送会造出与本地不同的 commit** — API 用远端 head 作父重建 commit,本地分支仍指向原提交;两者树内容可一致但历史分叉,共享分支不能直接 push;下次先 fetch/rebase 对齐。API 更新 ref 是 fast-forward(parent=远端 head)时无需 force。
- [2026-12-09] **iPad 不能当常驻服务器** — iPadOS 不允许后台常驻进程、没有 Docker/完整 Node、跑不了 Playwright/Chromium,只能当客户端;笔记本合盖休眠也不适合 24/7,个人使用按需开机 + Tailscale 即可。
- [2026-12-09] **免费云跑浏览器有硬门槛** — Chromium 至少 1GB 内存;HF 免费 Space 公开、闲置休眠、无持久盘(登录态会丢);Oracle 免费 ARM 额度足但要信用卡且注册常被拒;Render/Fly 免费层内存不够。
- [2026-12-09] **侧载包 Android 13+ 无障碍受限** — 用户需去应用信息里允许「受限设置」才能开无障碍;App 锁/UI 自动化的引导流程必须包含这一步,否则服务开了也不生效。
- [2026-12-09] **Operit「插件免部署」的本质** — 宿主内置 `accessibility.apk`(AIDL 无障碍)与 WebView 会话(`websession/browser`),toolpkg 只是 JS 编排;没有这两层宿主能力,插件沙箱无法登录/操作 App。
