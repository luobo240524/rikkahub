---
summary: r403液态玻璃+SVG预览+官方草图
created: 2026-12-02
updated: 2026-12-02
status: archived
---

> [2026-12-02] 已被「r403玻璃SVG草图与r404整合包」吸收——r403 交付细节与 r404 整合包、
> 侧分支合并审计、r399→r404 验收清单均在新快照。

# r403 液态玻璃 + SVG 预览 + 官方草图

## Summary

本窗口承接「下版:液态玻璃」并追加两项需求,交付四块:①气泡新增「液态玻璃」材质(`io.github.kyant0:backdrop:2.0.1`,API33+ AGSL 真折射,低版本/长列表回退 Haze 水珠);②助手 SVG 统一走新对话框 `SvgPreviewDialog` 原样矢量渲染(代码块眼睛/图片消息/.svg 文件三入口),并修 base64 SVG 被 BitmapFactory 栅格化丢图;③官方 RikkaHub「草图」整套移植(`ui/sketch` 11 文件 + androidx.ink 1.1.0-alpha10,输入栏「+」第 6 项);④应用 r400 存档的 `inner-world-smooth.patch`(内心世界去封面/池化/首帧主题/淡入淡出/路由 fade)。commit `72b51c0e`(侧分支 `feat/glass-svg-sketch`),r403 run 46886391979 success,资产 64,649,795 B sha256 `33c80d2a…7175d`,已并回 `0b815c76`([skip ci])。

## Done

- [2026-12-02] **液态玻璃**:toml/app 加 backdrop 2.0.1;Assistant `bubbleMaterial` 新增 `backdrop`;助手页下拉新增「液态玻璃」;ChatPage `rememberLayerBackdrop()` 挂在「底色+壁纸/渐变」采样层(不采样消息列表),经 ChatList 下传 ChatMessage/MessagePartsBlock;API33+ 用 `drawBackdrop(shape, effects{vibrancy;blur(3dp);lens(12dp,24dp,depth,色散)}, highlight)`;API<33 或 blurAllowed=false 自动回退 haze 水珠;扫掠亮边与 Backdrop highlight 二选一。
- [2026-12-02] **SVG 对话框**:新增 `ui/components/richtext/SvgPreviewDialog.kt`(白底、`<svg>`/data URI/file URI 统一渲染、WebView 双指缩放);`ZoomableAsyncImage` 检测 SVG 改走该对话框;`HighlightCodeBlock` 的 SVG 眼睛按钮不再跳整页 WebView;`.svg` Document 卡片点击直接开对话框;`isSvgSource` 判 data:image/svg+xml 与 .svg 后缀。
- [2026-12-02] **SVG 保真**:`FilesManager.convertBase64ImagePartToLocalFile` 对 `image/svg+xml` 保存原始字节为 `.svg`(不走 BitmapFactory),兼容非 base64 的 `data:image/svg+xml;utf8,...`;其它图片解码失败时保留原始字节不再 NPE。
- [2026-12-02] **官方草图**:官方 `ui/sketch` 11 文件原样迁入 `app/src/main/java/me/rerere/ui/sketch/`(仅 R 引用改项目);加 androidx.ink 五依赖;20 个 `sketch_dialog_*` 字符串三语;`FilesPicker` 新增「草图」按钮(PaintBoard,官方顺序 拍照→照片→草图),`ChatAttachmentPickerActions.onSketch` + `SketchDialog` 确认后 `createChatFileBySketch` 落成附件;`createChatFilesByByteArrays` 加 displayName/mimeType 参数(默认保持旧行为)。
- [2026-12-02] **内心世界丝滑**:应用 `.zcode/pending/inner-world-smooth.patch`(删 cover.html、入口改 home、WebView 池、首帧主题/安全区、180ms 淡入淡出、YourWorld 路由 fade)。
- [2026-12-02] **验证/交付**:本地 `:app:compileDistKotlin` 两轮均 BUILD SUCCESSFUL(12m58s/12m25s);r403 success;并回 0b815c76。

## Decisions

- 液态玻璃直接上真库,不再用 CSS 预览判断质感(用户 r401 明确);Backdrop Highlight 替代原扫掠亮边,避免双边框。
- 助手 SVG 一律「对话框里原样呈现」,三个入口统一走同一组件;svg 代码块保留内联预览切换。
- 草图按官方实现整套移植,不自己重写交互;按钮位置与官方一致。

## Pitfalls

- SVG base64 不能进 BitmapFactory:返回 null 后 `compressBitmapToPng(null)` 直接炸;必须先判 `image/svg+xml` 存原始字节。
- `ImagePreviewDialog` 用 ImagePager + `intrinsicSize`,无宽高的 SVG 会空白;SVG 预览必须走 WebView/矢量渲染。
- Backdrop 采样层只包背景(底色+壁纸/渐变);包到 Surface/列表会把气泡自身录进去,采样反馈。
- `isRuntimeShaderSupported()` = API 33+;低版本 lens 无效,回退 Haze 水珠。
- androidx.ink 需 5 个 artifact(authoring-compose/brush/geometry/rendering/strokes),minSdk 24,本项目 26 可直接用。

## Next

- 安装 r403 验收:①助手页开「自定义气泡样式→液态玻璃」,在壁纸聊天页看折射/高光(Android13+),低版本应为水珠;长会话滚动看降级;②助手输出 ```svg,点眼睛看对话框;发一张 SVG 图片消息/`.svg` 文件,点开应原样显示;③输入栏「+→草图」画一笔、撤销重做、确认后作为附件发出;④内心世界进页即四卡、切页无白闪、返回直接退出;我的世界切页淡入淡出。
- 待观察:草图在低端机的手写笔延迟;Backdrop 在长列表/流式生成时的掉帧;SVG 对话框对带脚本/外链的 SVG 的兼容。
- 旧账:r401/r402 验收项、r377/r378 阅读页与整本摘要、关于页心潮念/DanKeCompanion 署名致敬。

## Refs

- 提交:`72b51c0e`(功能,侧分支)、`0b815c76`(r403 并入 [skip ci])
- CI:r403 run 46886391979 success
- 资产:`app-arm64-v8a-dist-r403.apk` 64,649,795 B sha256 `33c80d2a0753881ca524da2f621c312edac3e857a39d71284c01e4c672d7175d`;测速 direct 80KB/s、gh-proxy 0.3KB/s、ghfast 失败
- 关键文件:`data/files/FilesManager.kt`、`ui/components/message/ChatMessage.kt`、`ui/components/richtext/{SvgPreviewDialog,HighlightCodeBlock,ZoomableAsyncImage}.kt`、`ui/components/ai/{ChatAttachmentPicker,FilesPicker}.kt`、`ui/sketch/*`、`ui/pages/chat/{ChatPage,ChatList}.kt`、`ui/pages/assistant/detail/AssistantBasicPage.kt`、`ui/pages/innerworld/*`、`gradle/libs.versions.toml`
