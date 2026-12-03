---
summary: r406SVG分条与API出包
created: 2026-12-03
updated: 2026-12-03
status: absorbed
---

# r406 SVG 分条与 API 出包

## Summary

r404 实机验收反馈五项，本窗口全部落地并直接推主线出包 r405（用户明确「harness 那边没提交，直接提交主线出包」）：
裸 `<svg>` 气泡空白修复、内心世界图标去重、内心世界/我的世界内部切页交叉淡入、话题记忆文件夹默认收起、目录锚点只借动效不做新目录。
本地 `:app:compileDistKotlin` BUILD SUCCESSFUL（7m48s）；commit `2b5a4857`，run 46921181305 success；产物 `app-arm64-v8a-dist-r405.apk` 64,653,427 B。
随后用户验收 r405 反馈「裸 SVG 在分条模式下被拆碎；内联图很小、空白多」→ 本窗口补 r406：`BubbleSplitter` 把裸 `<svg>` 当原子块（force/标记/清理三路径），`MarkdownNew` 按 viewBox 定内联容器尺寸；新增两组单测并本机跑绿（11m26s）。github.com git 端口全断，改走 GitHub API 在远端 `dd48eabe` 之上生成 `c957541a` 更新主线，push 触发 run #406 success，资产 64,653,451 B sha256 `435c26e5…`；误 dispatch 的 #407 已取消。远端随后被 harness 推到 789df85a(r407，含本修复)，记忆提交 2bafed0f 在其上。

## Done

- [2026-12-03] **裸 SVG 渲染**：`MarkdownNew` 新增 `HtmlSvgBlock`，`HtmlBlockElement` 的 `"svg"` 分支、`HtmlParagraphContent` 的 `hasSvg` FlowRow 分支、`HtmlInlineAsComposable` 的 `tag == "svg"` 三分支统一接管；`element.outerHtml()` 补 `xmlns`（缺省时）→ Base64 data URI → `ZoomableAsyncImage`（项目已注册 Coil `SvgDecoder`）内联渲染，点击进 `SvgPreviewDialog`。修「模型直接输出裸 `<svg>` 时落到 else 分支只取文本子节点 → 空白气泡」。```svg 代码块眼睛、图片消息、`.svg` 文件三条旧入口不动。
- [2026-12-03] **内心世界图标去重**：`WakeCapsule` 下拉与 `DiscoverPage` 的内心世界入口 `HugeIcons.InLove` → `HugeIcons.Brain02`；朋友圈继续用 `InLove`。
- [2026-12-03] **切页交叉淡入**：新增 `ui/components/webview/WebViewCrossfade.kt`（`rememberWebViewCrossfade` / `WebViewCrossfadeOverlay`）——nav/back 前 `webView.draw()` 抓旧页快照盖在上层，`WebViewState.isLoading` 翻 false（onPageFinished）后 200ms 淡出，1500ms 兜底；`InnerWorldPage`/`WorldPage` 的 `onNav`/`onBack`/`BackHandler` 全部接入。
- [2026-12-03] **去掉空等**：`inner-world/iw.js` 的 `IW.nav`/`IW.back` 与 `your-world` 9 页的 `AW.nav` 包装器不再先 `opacity 0` 等 170/300ms，改为立即走原生（`_navLock` 1.2s 自动复位兜底）；新页淡入 `.36s` → `.24s`。
- [2026-12-03] **话题记忆文件夹收起**：`AssistantMemoryPage` 增加 `expandedFolders` 状态，话题文件夹（显式表∪路径派生）默认收起；标题行 chevron（ArrowRight/ArrowDown）+ 文件数 + 原删除按钮，点击整行展开/收起；Profile//topics//areas//people 等普通分组保持原样。
- [2026-12-03] **验证/交付**：本地编译绿；commit `2b5a4857` 直接推 `custom-2.5.6`（run_number 405）；CI run 46921181305 success；资产 sha256 `eea201d7c4c8532f45b771be138beef952ca27d4b4fda83d1d0e62fb0b6dd624`；测速 direct 34.5KB/s（90s 3.1MB），ghproxy.net 500、gh-proxy 182B/s、ghfast/gitclone 失败，推荐直连。

## Decisions

- [2026-12-03] **裸 SVG 走内联 Coil 矢量渲染，不新增 WebView**：聊天里每条消息一个 WebView 太重；Coil SvgDecoder 已在 `RouteActivity` 注册，`data:image/svg+xml;base64` 可直接解码，点击仍复用 `SvgPreviewDialog` 的 WebView 全屏预览。
- [2026-12-03] **切页只借「目录锚点」的动效，不新增目录/不合并页面**（用户拍板）：保留每个 HTML 独立页，用原生旧页快照交叉淡入消除整页重载空窗。
- [2026-12-03] **话题文件夹默认收起**（用户拍板）：文件夹行显示文件数，点标题展开；普通分组不折叠。
- [2026-12-03] **直接提交主线出包**（用户 2026-12-03 明确）：harness 侧未提交，不建侧分支、不做 merge-back；本次版本号=直接 push 触发的 run_number 405。

## Pitfalls

- [2026-12-03] **裸 `<svg>` ≠ ```svg 代码块**：GFM 原样透传裸 HTML，Jsoup 得到 `svg` 元素，旧 `HtmlBlockElement` 落到 else 只递归文本子节点 → 空白气泡；r403 的三种入口都不覆盖这种情况。
- [2026-12-03] **`element.outerHtml()` 直接给 AndroidSVG/WebView 时补 xmlns**：模型常省略 `xmlns="http://www.w3.org/2000/svg"`；`svgToDataUri` 在缺省时注入。
- [2026-12-03] **WebView 快照 capture 用 `webView.draw(Canvas(bitmap))`**：个别机型/硬解场景可能抓不到，`runCatching` 静默跳过 → 退化为新页淡入，不会更差；不要因为看不到交叉淡入就判定代码没生效。
- [2026-12-03] **本地编译缓存混根复发**：之前 `tools/gradlew-ascii.ps1` 的 `R:\`/`S:\` 增量缓存会让直连 `./gradlew` 报 `this and base files have different roots`；本轮清 `app/build/kotlin/compileDistKotlin` + `.gradle/configuration-cache` + `~/.gradle/daemon/9.6.0/registry.bin*` 后全量编译绿。
- [2026-12-03] **Git Bash 下 `gh --jq` 的 `//` 会被 MSYS 当路径**：`.conclusion//""` 报 `cannot add: string ... and array`；轮询用 `--jq .status` 分开取 conclusion。

## Next

- **实机验收 r405**：让 TA 直接输出裸 `<svg>`（不要 ``` 包裹）看气泡内出图、点击全屏；再验 ```svg 眼睛、`.svg` 文件/图片、重启不丢；入口图标是否与朋友圈区分；内心世界/我的世界内部切页是否还有空窗（重点：旧页→新页是否连续，不再先停一下）；记忆页话题文件夹默认收起、点标题展开、文件数正确。
- 回归 r404 未验项：液态玻璃（Android13+ 折射/低版本水珠）、「+→草图」全流程、内心世界四卡、r401 记忆文件夹/做梦、r402 召回问法、r400 潮鳞待机。
- 观察：草图手写笔延迟；Backdrop 长列表/流式掉帧；带脚本/外链 SVG 兼容；WebView 快照在个别机型抓不到时 Crossfade 静默退化。

## Refs

- 提交：`2b5a4857`（r405，直接主线）
- CI：run 46921181305 success（run_number 405）
- 资产：`app-arm64-v8a-dist-r405.apk` 64,653,427 B sha256 `eea201d7c4c8532f45b771be138beef952ca27d4b4fda83d1d0e62fb0b6dd624`
- 直链：https://github.com/luobo240524/rikkahub/releases/download/custom-build/app-arm64-v8a-dist-r405.apk
- 关键文件：`ui/components/richtext/MarkdownNew.kt`、`ui/components/webview/WebViewCrossfade.kt`、`ui/pages/innerworld/InnerWorldPage.kt`、`ui/pages/world/WorldPage.kt`、`ui/pages/assistant/detail/AssistantMemoryPage.kt`、`ui/pages/chat/WakeCapsule.kt`、`ui/pages/discover/DiscoverPage.kt`、`assets/inner-world/iw.js`、`assets/your-world/*.html`

## r406 补记 (2026-12-03 00:45)

- 验收反馈:裸 SVG 在分条模式下被拆碎;内联图过小、卡片空白多(像缩略图)。
- 修复:`BubbleSplitter` 把裸 `<svg>` 块作原子区域(force 分条/`<split/>` 分条/标记清理三路径都不拆);`MarkdownNew.HtmlSvgBlock` 按 `viewBox` 或数字宽高计算容器宽高比,图片填满卡片;新增 `BubbleSplitterSvgTest`/`SvgMarkupTest`,本机 `testDebugUnitTest` BUILD SUCCESSFUL(11m26s)。
- 交付:github.com git 端口全断(10 次 push 失败),改走 GitHub API(blob/tree/commit/ref)在远端 `dd48eabe`(harness coord 提交)之上生成 `c957541a` 并更新 `custom-2.5.6`;push 事件触发 run **#406**(46927977699)构建中;脚本误判未触发又 dispatch 的 run **#407**(46928013308)已取消。
- 本地 git HEAD 仍是 `3ab93831`(内容与 `c957541a` 相同、SHA 不同),`origin/custom-2.5.6` 本地 ref 仍停 `2b5a4857`;下次窗口先 fetch 对齐,**不要 reset --hard**(会丢本文件与 INDEX/facts/project 的未提交修改)。
