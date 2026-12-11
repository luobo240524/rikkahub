---
summary: r442App锁与唤醒去重
created: 2026-12-09
updated: 2026-12-09
status: absorbed
---

# r442 App 锁与唤醒去重

## Summary

本窗口先对齐远端 r441，随后完成 App 锁 MVP（无障碍前台包名监听 + 全屏验证 + PIN/生物识别 + 30 秒宽限 + 每应用解锁方「我/TA/都可以」+ TA 5 分钟临时解锁），并给唤醒加「同一 note 只保留最新一条」的去重与提示词约束；r442 已出包。

## Done

- [2026-12-09] fetch 重试第 4 次成功，快进 `bacbfa9c..a2f310ce`（r441），与 App 锁改动无文件重叠。
- [2026-12-09] Settings 增 `appLockEnabled / appLockPackages / appLockPinHash / appLockPinLength / appLockOwners`；无 Room 迁移，DB 仍 v45。
- [2026-12-09] 无障碍服务 `AppLockAccessibilityService`：只监听 `TYPE_WINDOW_STATE_CHANGED` 取包名；桌面、输入法、系统权限弹窗豁免；`TYPE_ACCESSIBILITY_OVERLAY` 全屏验证；30 秒宽限；熄屏亮屏重验；切回 RikkaHub 撤悬浮层。
- [2026-12-09] 验证页：PIN PBKDF2（12 万次/盐/256 位）+ 生物识别（透明 `AppLockBiometricActivity`，先撤悬浮层再拉指纹，取消/失败恢复验证页）；连续错 5 次冷却 30 秒。
- [2026-12-09] 每应用解锁方 user/assistant/both；assistant 时验证页显示「由 TA 保管」，TA 用 `app_lock_unlock` 给 5 分钟窗口（1–30 可调）；user 时 TA 工具返回 `assistant_not_authorized`。
- [2026-12-09] 助手工具 `app_lock_list/add/remove/unlock`，跟 `LocalToolOption.AppLock` 每助手开关（默认关）。
- [2026-12-09] 唤醒去重：同会话同 note（精确匹配）的新安排先取消旧 PENDING/RETRYING 并撤 WorkManager；一次性任务 key 改为按 note 固定；`AUTONOMOUS_WAKE_PROMPT` 与 `WAKE_TRIGGER_PROMPT` 双处约束。
- [2026-12-09] 本地最终 `:app:compileDistKotlin` 通过（增量 1m49s）；commit `e352d6b5`，推送成功；CI run 48323139059 success，run_number 442。

## Decisions

- [2026-12-09] **App 锁解锁方=我/TA/都可以** — TA 解锁窗口默认 5 分钟、不弹确认；助手不持有 PIN、不能关闭 App 锁，用户可随时把解锁方改回「我」。
- [2026-12-09] **唤醒去重按 note 精确匹配** — 换时长/换时间点也算同一事项，仅最新生效；不做模糊合并（用户要求「完全一样」）。
- [2026-12-09] **静默语义维持现状** — 静默提醒（IdleNotify）`requireVisibleReply=false`，可真空闲；定时唤醒事项 `requireVisibleReply=true`，不能静默（用户确认不改）。

## Pitfalls

- [2026-12-09] **ComposeView 是 final，不能继承** — 无障碍悬浮层的 Compose 宿主用 `FrameLayout` 包 `ComposeView`，并手动提供 Lifecycle/ViewModel/SavedState 三个 owner（`OverlayComposeView`）。
- [2026-12-09] **生物识别弹窗会被无障碍悬浮层盖住** — `BiometricPrompt` 是 Activity 子窗口；拉指纹前必须先撤 `TYPE_ACCESSIBILITY_OVERLAY`，取消/失败再凭 `AppLockVerifyBus.cancelled` 把验证页盖回来。
- [2026-12-09] **切回 RikkaHub 自身包名时必须撤悬浮层** — 否则用户无法回 App 找 TA 解锁；但拉指纹期间（悬浮层已撤）不能改 `foregroundPackage`，否则成功回调的兜底匹配失效。
- [2026-12-09] **唤醒去重与「终态不复活」的顺序** — 去重要在 fromWake 检查前做，但必须 `exceptTaskKey=本次 key`，否则同 key 被标 CANCELLED 会把合法接力误判成用户取消。
- [2026-12-09] **设置 PIN 不要无条件开总开关** — 从「PIN 码」行进入设置时保持原开关状态，只有从总开关进入才在设置完成后启用。

## Next

- 装 r442 验收 App 锁：Android 13+ 侧载「允许受限设置」→ 开无障碍 → 设 PIN → 加应用 → 验 PIN/生物识别/30 秒宽限/切回 RikkaHub 撤层/TA 解锁 5 分钟。
- 装 r442 验收唤醒去重：同一 note 连排两次，旧任务变「已取消」，只留最新待触发。
- 旧账：r440 及 r418–r431 遗留项验收；r412/r404、r377/r378、ASR 录音态观察、封面可选音乐素材。

## Refs

- 仓库 `custom-2.5.6` @ `e352d6b5`（r442）；CI run `48323139059` success；APK `app-arm64-v8a-dist-r442.apk` 66,362,344 B。
- 关键文件：`data/applock/`、`service/AppLockAccessibilityService.kt`、`ui/applock/`、`ui/activity/AppLockBiometricActivity.kt`、`SettingAppLockPage.kt`、`SettingAppLockPickerPage.kt`、`data/ai/tools/local/AppLockTools.kt`、`WakeRegistry.markCancelledExactNote`、`ChatService.handleWakeSchedule`。
- 预览：`.zcode/v2/visualizations/app-lock/preview.html`（5 屏，未提交）。
- 前序：`handoffs/r440对齐与App锁立项.memo.md`（absorbed）。
