---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2027-01-01 20:21
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2027-01-02] **r503 Phone Use 实测修复 + 存储管理优化已交付，待实机验收** | Phone Use：审批/结束自动切回 Sonder、press back 自愈重开应用、open_app 轮询等待重试；存储管理：引用扫描保护头像/背景/聊天引用、统计卡+筛选 chips+徽标、三组清理（未引用/聊天图片二次确认/手机操作截图）、新截图标记 `phone_use_screenshot.jpg` | 提交 `7ba03a57`（含 r502 `3e4d5ff9`），CI run#503(53274078004) success，APK `app-arm64-v8a-dist-r503.apk` sha256 `d4f33030…`；direct 154.1KB/s / ghproxy.net 105.8KB/s / gh-proxy.com 35.7KB/s | facts.md
- [2027-01-02] **r501 本地工具页二改说明精简为一句话已交付** | 手机操作/语音条/一起听/共同阅读/共读自动学习/纪念日/App 锁名单/定闹钟/心里话 9 处硬编码长说明改一句；资源类 4 处本来就一句未动 | 提交 `38ad003f`，CI run#501(53259381219) success，APK `app-arm64-v8a-dist-r501.apk` sha256 `08071913…`；direct 116.3KB/s / ghproxy.net 56.9KB/s | facts.md
- [2027-01-02] **r500 官方 Phone Use 移植（小红书/抖音/微博硬白名单 + 敏感动作审批）已交付，待实机验收** | 应用内无障碍 `phone_use` 工具（observe/screenshot/tap/long_press/swipe/scroll/type/press/open_app/list_apps/wait）；仅小红书/抖音/微博可操作，非白名单可见即拒读拒操作；`type`/`long_press` 走工具审批，确认后自动切回被操作应用继续；通知栏/最近任务禁用；助手详情→本地工具新开关 + 系统无障碍「RikkaHub 手机操作」 | 提交 `ea7eca3c`（含 r499 `9383d735`），CI run#500(53165744190) success，APK `app-arm64-v8a-dist-r500.apk` sha256 `0b8a28a8…`；gh-proxy.com 29.3KB/s / ghproxy.net 13.9KB/s | facts.md
- [2027-01-01] **r498 唤醒卡片改版与记忆白纸样式已交付，待实机验收** | 唤醒卡片/弹窗改版（三态+新弹窗）；记忆双纸面（原版暖纸/白色类纸，本子设置按助手切）；花体数字日期 12.20/2026.12.20 字号调小；话题分册去「全部」默认首分册 | 提交 `b0ab5049`(父 `f993ce21`)，CI run#498(53122243935) success，APK `app-arm64-v8a-dist-r498.apk` sha256 `8091ec0a…`；direct 1.63MB/s / ghproxy.net 128.8KB/s | facts.md / handoffs/r497 ANR修复与r498界面改版.memo.md
- [2027-01-01] **r497 启动 ANR 根因修复已交付，待实机验收** | 修 Koin 单例构造死锁：MusicPlayerController 构造期不再 `runBlocking(Main)` 建 ExoPlayer；settingsFlow 解码移出主线程；APP BUILD 动态版本、ANR trace 20k→120k | 提交 `e22e3d4e`(父 `0cce59e0`)，CI run#497(53098026633) success，APK `app-arm64-v8a-dist-r497.apk` sha256 `48f4c3f3…`；direct 93.4KB/s / ghproxy.net 77.0KB/s | facts.md / handoffs/r497 ANR修复与r498界面改版.memo.md
- [2026-12-29] **r496 唤醒确认与取消终态已交付，待实机验收** | 助手新定唤醒先弹窗+卡片确认、确认/忽略回执、取消终态屏障、循环续期不询问 | 提交 `2fd81658`(父 `7feda3da`)，CI run#496(52551336732) success，APK `app-arm64-v8a-dist-r496.apk` sha256 `1a35066e…` | facts.md / handoffs/r497 ANR修复与r498界面改版.memo.md

## 下一步

- 实机验收 r503：①Phone Use 刷小红书时触发审批会自动切回 RikkaHub，确认后自动回 XHS 继续；刷完/取消自动回 RikkaHub；按返回退出时自动重开应用；重开 App 遇系统界面/读不到时自动重试；②文件管理页看统计卡/筛选/徽标；头像背景🔒不可删；清理未引用文件、清理全部手机操作截图、清理聊天图片（二次确认，旧消息图失效）；③旧 screenshot.jpg 归聊天图片，新截图为手机操作截图。
- 抖音待办（未改码）：听不到声音、只能截封面页 → 评估 MediaProjection 抓帧/内录 AudioPlaybackCapture+ASR（系统授权、抖音可能禁内录），短期靠文案/评论/字幕。
- 实机验收 r500 Phone Use：①助手详情→本地工具开启「手机操作（Phone Use）」→系统无障碍开「RikkaHub 手机操作」（置灰需应用信息→右上角菜单→允许受限设置）；②对话让它刷小红书/抖音/微博，验证 open_app/observe/scroll/tap/screenshot 与内容/链接回传；③切到其他 App 验证白名单拒绝；④触发 type/long_press 确认审批后自动回应用继续；⑤切回 RikkaHub 或按 Home 可停止。
- 实机验收 r498（含 r497 ANR 修复）：①唤醒卡片三态/弹窗新样式；②本子设置切「原版/白纸」按助手记住（独立文件页同步）；③花体数字日期 `12.20`/`2026.12.20` 字号变小；④话题分册无「全部」chip、默认第一个分册/上次浏览分册；⑤冷启动/后台轮询不再「Sonder 无响应」、设置解码不卡主线程、APP BUILD 显示真实版本。
- 实机验收 r496：唤醒弹窗+卡片、忽略/确认回执、取消终态与循环续期；若模型仍频繁自发输出 `<wake>` → 历史标记对模型输入隐藏（需拍板）。荣耀 100 Pro 若整机仍掉帧：强停 Sonder 对照/检查系统更新后台优化，应用内卡顿需真机帧数据。
- 旧账：补跑单测（debug 缓存混根待清）、UI 卡顿静止滑动帧数据、记忆日记 profile 滑动条、花园玫瑰（暂缓）、r494 安全模式入口验收、旧手机 Agent 接入（待用户给设备/常开电脑/权限口径）；facts.md/decisions.md/lessons.md 超 120 行待 `/handoff tidy`。

## 最近快照

- [2027-01-01 20:21] handoffs/r497 ANR修复与r498界面改版.memo.md — active
- [2027-01-01 13:18] handoffs/r496交付与旧手机接入探讨.memo.md — absorbed
- [2026-12-29 23:38] handoffs/r496唤醒确认与取消终态.memo.md — absorbed
- [2026-12-28 00:20] handoffs/r495唤醒解析幂等与分条缓存.memo.md — absorbed
- [2026-12-26 12:52] handoffs/r494启动ANR防护与诊断交付.memo.md — absorbed
