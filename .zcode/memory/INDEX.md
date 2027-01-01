---
summary: 记忆库索引,活跃任务与最近快照指针
created: 2026-11-01 22:09
updated: 2027-01-01 13:18
status: active
---

# 记忆索引

> 本文件是记忆库唯一入口,≤80 行。只放指针与状态,细节在分层文件与快照里。

## 活跃任务

- [2027-01-01] **r498 唤醒卡片改版与记忆白纸样式已交付，待实机验收** | 唤醒卡片/弹窗改版（三态+新弹窗）；记忆双纸面（原版暖纸/白色类纸，本子设置按助手切）；花体数字日期 12.20/2026.12.20 字号调小；话题分册去「全部」默认首分册 | 提交 `b0ab5049`(父 `f993ce21`)，CI run#498(53122243935) success，APK `app-arm64-v8a-dist-r498.apk` sha256 `8091ec0a…`；direct 1.63MB/s / ghproxy.net 128.8KB/s | facts.md
- [2027-01-01] **r497 启动 ANR 根因修复已交付，待实机验收** | 修 Koin 单例构造死锁：MusicPlayerController 构造期不再 `runBlocking(Main)` 建 ExoPlayer；`settingsFlow` JSON 解码移出主线程（flowOn Default + 两处 `settingsFlowRaw.first()` 后台化）；`APP BUILD` 动态版本、ANR trace 20k→120k | 提交 `e22e3d4e`(父 `0cce59e0`)，CI run#497(53098026633) success，APK `app-arm64-v8a-dist-r497.apk` sha256 `48f4c3f3…`；direct 93.4KB/s / ghproxy.net 77.0KB/s | facts.md
- [2026-12-29] **r496 唤醒确认与取消终态已交付，待实机验收** | 助手新定唤醒（普通聊天 + 唤醒轮接力）先弹窗 + 聊天卡片确认，确认才排程；确认/忽略都写隐藏备注告知助手（`${用户昵称}` 占位）；待确认提议存 `WakeProposalStore`；取消终态屏障：CANCELLED 不可覆盖 + 在途生成 Job 取消 + trigger 各阶段复核回滚；循环自动续期不询问 | 提交 `2fd81658`(父 `7feda3da`)，CI run#496(52551336732) success，APK `app-arm64-v8a-dist-r496.apk` sha256 `1a35066e…`；direct 30.5KB/s / gh-proxy 14.1KB/s | facts.md / handoffs/r496交付与旧手机接入探讨.memo.md
- [2026-12-28] **r495 唤醒解析幂等 + 分条缓存已交付**（absorbed） | 唤醒轮只在 markFired 后解析一次且只看本轮新消息；接力提示可读文案不回显标记；分条 remember + 正则预编译 | 提交 `444a84e1`，CI run#495 success，APK `app-arm64-v8a-dist-r495.apk` | facts.md / handoffs/r495唤醒解析幂等与分条缓存.memo.md
- [2026-12-26] **r494 启动 ANR 防护与诊断：实机反馈暂未再崩溃**（安全模式入口两项待验） | WebServerService 启停移出主线程；ANR 抓栈/启动打点/watchdog/WAL checkpoint；安全模式入口修复 | 旧包 r492/r490/r489/r487/r488/r486/r484/r483/r482/r475/r474 待实机验收 | facts.md / handoffs/r494启动ANR防护与诊断交付.memo.md（absorbed）

## 下一步

- 实机验收 r498：①唤醒卡片三态/弹窗新样式清晰度与交互；②本子设置切「原版/白纸」即时生效且按助手记住（独立文件页同步）；③花体数字日期 `12.20`/`2026.12.20` 字号变小；④话题分册无「全部」chip、默认第一个分册/上次浏览分册。
- 实机验收 r497：①覆盖安装后冷启动不再出现「Sonder 无响应」ANR（IdleNotifyWorker / WebServerService 后台解析与主线程首次组合并发场景）；②设置读写/启动不卡主线程 JSON 解码；③诊断报告 `APP BUILD` 显示真实版本、ANR trace 含全部线程栈。
- 实机验收 r496：①普通聊天让 TA 定唤醒 → 弹窗+卡片，确认前不触发；②忽略 → 卡片变已忽略且下轮 TA 知道；③确认 → 卡片已设置、台账出现 PENDING，取消后不再触发（含在途生成/重试/续期）；④唤醒轮接力也弹确认、循环到期仍自动续期。若模型仍频繁自发输出 `<wake>` → 下一步选项=历史标记对模型输入隐藏（需拍板）。
- 补跑单测（debug 变体缓存混根待清）+ UI 卡顿旧账：静止滑动/切页卡仍需 adb 真机帧数据与 dexopt 状态（分条缓存/正则预编译已出）；`facts.md`/`decisions.md` 超 120 行上限（历史累积）待 `/handoff tidy` 压缩。
- 待确认/后续：r495 旧验收项；记忆日记本 profile.md 滑动条恢复；花园玫瑰随机多色/手扎花束（用户暂缓）；profile 超长文件 LazyColumn；r494 安全模式入口实机验收；旧手机 Agent 接入（抖音/小红书）已探讨未动代码，待用户确认设备/常开电脑/权限口径。

## 最近快照

- [2027-01-01 13:18] handoffs/r496交付与旧手机接入探讨.memo.md — active
- [2026-12-29 23:38] handoffs/r496唤醒确认与取消终态.memo.md — absorbed
- [2026-12-28 00:20] handoffs/r495唤醒解析幂等与分条缓存.memo.md — absorbed
- [2026-12-26 12:52] handoffs/r494启动ANR防护与诊断交付.memo.md — absorbed
- [2026-12-25 22:35] handoffs/r492聊天内生图与小手机模式收纳交付.memo.md — absorbed
