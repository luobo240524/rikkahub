---
summary: r440对齐与App锁立项
created: 2026-12-09
updated: 2026-12-09
status: absorbed
---

# r440 对齐与 App 锁立项

## Summary

本窗口先把仓库对齐到远端 r440（d7acec89，26 笔，DB v45），随后调研 Operit 插件体系、评估小红书自动化的本地可行性，结论是插件沙箱替代不了 MCP 的浏览器会话层，插件系统暂缓；最后立项 App 锁（无障碍前台监听 + 验证页 + 助手管理名单），留给下个窗口实施。

## Done

- [2026-12-08] 首次对齐：fetch 到 `1cdd3611`，验证本地 4 笔提交内容与远端等价（r418 代码同树、记忆目录逐字节相同），打备份分支 `backup/local-before-align-20261208` 后 reset。
- [2026-12-09] 再次拉取：26 笔快进到 `d7acec89`（r440），工作区 tracked 干净；DB 版本已到 45。
- [2026-12-08] 调研 Operit：toolpkg（manifest + CommonJS + QuickJS）、compose_dsl、`assets/accessibility.apk`、`websession/browser`（WebView 会话宿主）；确认「插件免部署」= 宿主内置无障碍 + 浏览器会话，插件只是编排。
- [2026-12-08] 起草本地 JS 插件系统方案（QuickJS + plugin.json/main.js + zip 安装 + 每助手 pluginIds，零 DB 迁移），未实施。
- [2026-12-09] 评估小红书/抖音自动化：插件 fetch 无法登录/过签名/操作 UI；MCP 服务器价值在云上浏览器 + 登录态；比较了 HF Spaces/Oracle/家里设备/iPad/笔记本，用户决定先放下。
- [2026-12-09] App 锁立项：范围 = 无障碍监听前台包名 + 锁列表 + 全屏验证 + 30s 宽限 + 助手 add/remove/list 工具；先 HTML 预览后 Compose。

## Decisions

- [2026-12-08] **插件系统暂缓** — 用户明确「先不动」；方案留档，不主动开工、不反复推销。
- [2026-12-09] **社交自动化不走插件** — 登录态/浏览器会话必须做成宿主能力；顺序 = 浏览器工具 → 无障碍 → 插件编排，不追求 Operit 全量。
- [2026-12-09] **App 锁独立内置功能** — 最小权限（只监听窗口状态，不读内容）+ 悬浮验证页 + 生物识别/PIN；助手只负责管理名单。
- [2026-12-09] **免费托管结论** — iPad 不能常驻；笔记本不适合 24/7；HF Spaces 最省事但公开/休眠/无持久盘，Oracle 要信用卡且注册常被拒。

## Pitfalls

- [2026-12-09] **侧载包无障碍受限设置** — Android 13+ 对侧载应用的无障碍有「受限设置」拦截，用户需去应用信息手动允许；Operit 单独打包 `accessibility.apk` 可能与此有关。
- [2026-12-09] **App 锁的启动/悬浮限制** — 后台启动 Activity 受限、悬浮窗需权限、OEM 会杀后台；需悬浮窗 + 无障碍组合，并处理分屏/PiP/启动器/输入法豁免。
- [2026-12-09] **插件沙箱替代不了 MCP** — QuickJS 里只有 fetch+KV；登录、签名、页面 UI 操作都不在沙箱能力内。
- [2026-12-09] **免费云跑浏览器门槛** — Chromium 至少 1GB 内存；HF 免费 Space 公开且重启丢登录态；Oracle 免费实例注册易被拒。

## Next

- 新窗口实施 App 锁 MVP：先出「锁列表页 + 全屏验证页」HTML 预览给用户确认，再写 Compose；重点验证无障碍受限设置引导。
- 装 r440 验收：r418–r431 遗留项（花卡/虚线/字体名/时间轴/花园 v3）+ r432–r440（情绪层/数值档案/唤醒台账/设置输入）。
- 插件系统保持搁置；社交自动化不再推进，除非用户主动重提。

## Refs

- 仓库：`custom-2.5.6` @ `d7acec89`（r440），DB version=45；备份分支 `backup/local-before-align-20261208`。
- App 锁落点：`AndroidManifest.xml` 新增 AccessibilityService；锁列表设置页 + 验证 Activity/悬浮窗；`ChatToolFactory` 增名单工具；名单存储建议 Settings/DataStore。
- Operit 参考：`core/tools/javascript`（QuickJS/CommonJS）、`core/tools/packTool`（toolpkg）、`plugins/toolpkg`（hooks）、`assets/accessibility.apk`、`websession/browser`（WebView 会话）。
- 前序：`handoffs/r418手扎花束与落款虚线字体名.memo.md`。
