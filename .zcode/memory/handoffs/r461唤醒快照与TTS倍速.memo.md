---
summary: r461唤醒快照与TTS倍速
created: 2026-12-12 18:28
updated: 2026-12-12 18:28
status: absorbed
---

# r461 唤醒快照与 TTS 倍速

## Summary

本窗口交付 r461：唤醒每轮注入「当前待触发」登记表快照、修正取消文案、空取消诚实化；排查 TTS 播放倍速，修 TA 语音条不跟随全局倍速与朗读复位打回 x1.0。github.com git 通道 20 次全败，改 GitHub Data API 推送出包，CI run 48954690935 success。

## Done

- [2026-12-12] **唤醒待触发快照**：`WakeProtocol.buildWakeTasksPrompt(records)` 生成「【当前待触发唤醒】系统记录的真实状态」，列 PENDING/RETRYING 的 note/类型/触发时间（最多 10 条）；`ChatService` 在尾部状态块注入（cacheFriendly 开/关两条路径都加），仅 `autonomousWake && !isLongFormMode && assistantOverride==null`。
- [2026-12-12] **取消文案**：`prettifyWakeTag` 的取消卡片「已取消循环唤醒」→「已取消唤醒」；一次性任务取消也走同一文案，旧文案误导。
- [2026-12-12] **空取消诚实化**：`handleWakeSchedule` 的 Cancel 分支若 `markCancelled` 未命中（任务已 FIRED/已被台账取消/note 措辞不一致），把原始 `<wake cancel .../>` 从尾部助手消息替换为「（没有找到待触发的唤醒：…）」并 `postCancelMissNote` 回注系统备注，界面不再假报已取消。
- [2026-12-12] **提示词**：`AUTONOMOUS_WAKE_PROMPT` 规则 3 补「对方只是回消息/想换时间不算取消；换时间用同一 note 重发即可替换，不要先取消」。
- [2026-12-12] **单测**：新增 `WakeTasksPromptTest` 6 例（空表/四类型/重试中/截断/取消文案/一次性文案），全过。
- [2026-12-12] **TTS 排查结论**：DeepSeek TTS API 只有 `text/voice_id/format`，无合成语速参数；全局「默认播放速度」是本地 ExoPlayer 倍速，主朗读链路（settings→`rememberCustomTtsState`→`TtsController.setSpeed`→`AudioPlayer`）本已接通。
- [2026-12-12] **语音条倍速**：`VoiceMessageBubble` 自建 ExoPlayer 不读全局倍速；`ChatMessage` 渲染 TA 语音条时加 `tts=true` 元数据，气泡仅对 TTS 语音条应用 `settings.defaultTTSPlaybackSpeed`（用户录音保持原速），播放中变化实时同步。
- [2026-12-12] **倍速复位保真**：`TtsController.internalReset()/stop()` 改为 `idleState()` 保留 `audio.playbackState.value.speed`，不再把界面倍速打回 x1.0。
- [2026-12-12] **每分片重设**：`AudioPlayer.play()` 在 `setMediaSource` 后按当前 speed 重设 `playbackParameters`；`setSpeed` 加 `TtsAudioPlayer` 日志（排查用）。
- [2026-12-12] **编译**：`compileDistKotlin -x :web:buildWebUi` 首次 7m18s、TTS 增量 1m40s，均 BUILD SUCCESSFUL；`WakeTasksPromptTest` 6/6。
- [2026-12-12] **推送与出包**：git push 20 次全败（timeout/Connection reset）；用 node + `gh api` 建 blob/tree/commit/PATCH ref，远端 `1d502880`（tree 与本地 `6088cacc` 相同）；ref 更新自动触发 CI，未再 dispatch；run 48954690935 success，r461 APK 66,406,932 B sha256 `f478f774…`。
- [2026-12-12] **对齐**：fetch 成功后 `git reset --soft origin/custom-2.5.6`，本地=远端 `1d502880`，工作区不变。

## Decisions

- [2026-12-12] **唤醒状态注入取登记表事实** — 历史 `<wake>` 标记只反映模型写过什么，台账手动取消/已触发/失败都不留痕；每轮注入 PENDING 快照比让模型翻历史可靠。
- [2026-12-12] **空取消不谎报** — 没命中任何待触发任务时不显示「已取消」，替换为说明并回注备注让模型 `query_wake_records` 核对；避免用户以为撤掉了实际还挂着。
- [2026-12-12] **DeepSeek 无合成语速** — 官方 API 不支持 speed；只提供全局本地播放倍速，语音条仅 TA TTS（`tts` 标记）跟随，用户录音不加速。
- [2026-12-12] **API 推送后不再 dispatch** — Git Data API 更新 ref 本身会触发 push workflow，重复 dispatch 会双跑占号。

## Pitfalls

- [2026-12-12] **唤醒取消文案一律「循环」** — `prettifyWakeTag` 对一次性任务的取消也渲染「已取消循环唤醒」，用户以为有循环任务；取消卡片不应带类型词。
- [2026-12-12] **取消命中为空仍显示已取消** — `markCancelled` 只取消 PENDING/RETRYING 且 note 用 `contains` 匹配；任务已触发或措辞不同就空操作，但 UI 照显示卡片。
- [2026-12-12] **TTS 语音条不走全局倍速** — `VoiceMessageBubble` 自己 new ExoPlayer，不接 `defaultTTSPlaybackSpeed`；用户录音与 TA 语音条共用气泡，必须加标记区分。
- [2026-12-12] **朗读复位打回 x1.0** — `internalReset()` 直接 new `PlaybackState()`（speed=1.0），实际 ExoPlayer 参数还在；界面与真实速度不一致。
- [2026-12-12] **git push 长挂** — 单次 push 可挂 >180s 无输出；必须 `timeout 120` + 低俗断流参数，失败重试；20 次仍失败改 API。
- [2026-12-12] **gh api 首次调用超时** — 同一命令第 3 次重试成功；API 推送脚本要包重试。
- [2026-12-12] **API commit 与本地历史分叉** — API 用远端 head 作父重建 commit，tree 相同但 SHA 不同；fetch 后 `reset --soft` 对齐，共享分支禁 force push。

## Next

- 装 r461 验收：唤醒卡片只显示「已取消唤醒」；空取消显示「没有找到待触发的唤醒」；模型不再反复取消/重设同一事项；TA 语音条跟随全局默认播放速度。
- 若朗读悬浮窗 x1.0 仍不生效：抓 logcat `TtsAudioPlayer` 的 `setSpeed=` 行确认指令是否到达播放器。
- 旧账：r460（宠物首屏/花园难度/共读面板）、r459（世界页转场）、r456、r454、r442/r432–r440、r418–r431 实机验收；ASR 卡死观察；封面音乐素材。
- 批次 4 尾项：按模型记价（当前仅全局单价）、已导入 PDF 重新分章（当前只影响新导入）。

## Refs

- 提交：本地 `6b34ba6b`（唤醒）+ `6088cacc`（TTS）→ API 远端 `1d502880`；CI run `48954690935`。
- r461 APK：`app-arm64-v8a-dist-r461.apk` 66,406,932 B sha256 `f478f774c78873709258a1d9b836555bb6a16b92afe70a36de868c03a1c2983a`；测速 direct 206 约 90KB/s、ghproxy.net 约 11.7KB/s、ghproxy.cn 约 6.7KB/s、ghfast 000。
- 关键文件：`service/WakeProtocol.kt`、`service/ChatService.kt`、`app/src/test/.../WakeTasksPromptTest.kt`、`ui/components/message/{ChatMessage,VoiceMessageBubble}.kt`、`speech/src/main/java/me/rerere/tts/controller/{TtsController,AudioPlayer}.kt`。
- 推送脚本：`.zcode/tmp/push-api-r461.mjs`（node + gh api，未跟踪）。
