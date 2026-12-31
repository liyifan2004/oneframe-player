---
meta:
  mode: Q17 继续播放逻辑修复与卡片遮罩批次（G-42–G-45）交付说明
  branch: redesign/q17-continue-fix
  created: 2026-12-31
---

# Q17 继续播放逻辑修复与卡片遮罩批次交付说明

依据：`docs/backlog/redesign-2026-12/18-feedback-2026-12-31-continue.md`（G-42–G-45）与 `18-continue-play-bug-2026-12-31.md`。只改继续播放判定、目录外进度标签与 Hero 卡片遮罩，不改其它屏视觉与交互流程。

## 1. 根因与修法

### G-42 「已播完」污染继续播放（严重功能缺陷）

1. **数据层事实（D1 既有语义，本次不改）**：`RoomPlaybackSessionStore` 在任一播完会话或累计覆盖率 ≥90% 时把 `media_items.isWatchedCompleted` 持久置 1；`MediaItemDao.updateProgress` 只写 `positionMs` 与 `lastPlayedAt`，重播不清除该标记（`PlaybackSessionStoreTest` 明确锁定「持久已看完标记且重播不清除」）。
2. **缺陷链路**：`HomeViewModel.toContinueCandidate()` 把 `isWatchedCompleted` 传入 `ContinueCandidate` → `ContinueWatchingPolicy.suggest()` 调用 `MediaWatchStatusPolicy.isUnfinished()` → `MediaWatchStatusPolicy.status()` 第一分支 `isWatchedCompleted -> WATCHED`，第二轮开头即使 `positionMs=15s` 也判为已看完 → `suggest()` 的 `suggestionFor()` 走「已看完」分支把 `primaryItemId` 设为同目录下一项（1.5）且 `primaryIsResume=false` → `HomeHeroCard` 据此渲染「接下来播放 / 播放下一个 / 上次「1.4」已播完，接着播放同文件夹的下一个」并隐藏进度与进度条。用户因此无法继续刚看了开头的 1.4。
3. **修法（从模型上切断，不是改文案）**：
   - `ContinueCandidate` 与 `ResumeHistoryEntry` 移除 `isWatchedCompleted` 字段；`ContinueWatchingPolicy` 只依赖最近播放时间与同目录自然排序，不再调用 `MediaWatchStatusPolicy` / `isUnfinished` / `isWatched`（`ContinueWatchingPolicyTest.policy_decision_source_never_reads_watched_completed_flag_or_watch_status` 源码断言锁定）。
   - `suggest()` 主条目恒为最近播放条目本身（不再推进下一项、不再回退旧未看完）；`nextItemId` 恒为同目录同类型自然排序下一项；`primaryIsResume` 仅由当前进度决定：正进度且未落入片尾 3 秒阈值 → 续播；零进度（含自然播完归零）、片尾阈值内、未知时长零进度 → 重播。历史进度停在结尾时 `PlaybackResumePolicy.startPositionMs()` 本就从从头播放，不切换到下一视频。
   - 快捷方式 `latestResumable()` 同步只按有效 `lastPlayedAt` 取最近条目，不再跳过已播完/零进度条目。

### G-43 「已播完」标签只保留在已导入文件夹视图

1. `MediaWatchStatusPolicy.currentPlaybackPositionMs(positionMs, durationMs, lastPlayedAt)` 新增纯规则：正进度夹取到已知全长；零进度但有播放时间与时长（自然播完归零）取全长；其余 0。它不读取 `isWatchedCompleted`。
2. `MediaItemEntity.progressFraction()` 改为先取当前播放进度位置再委托 `HistoryPolicy.progressFraction`，目录外进度条随之显示当前进度。
3. 新增 `PlaybackProgressBadge`（`ui/components/MediaStatusIndicators.kt`，micro 等宽 `surfaceSunken` + `textPrimary`，显示「播放到 时间」，无有效进度不渲染，不描边），替换搜索与收藏行原先的 `WatchStatusBadge`；首页最近播放 `RecentCard` 恒显示「播放到 时间」与当前进度条；历史行副标题与行菜单 `stateDescription` 改为「看到 时间」或「已播放」。
4. 已导入文件夹的网格卡/列表行仍使用 `WatchStatusBadge` 与 `folder_list_meta_watched`「已播完」；历史菜单的「标记为已播完」动作、历史统计卡「已播完」计数与筛选芯片属于操作/聚合标签，保留；播放记录详情页的会话完成徽标属于会话事实，D1 不变。

### G-44 继续播放卡片按钮语义去重

- `HomeHeroCard` 主按钮：`isResume=true` →「继续播放」；本次播到结尾/满进度/零进度 →「重新播放」（新增 `home_replay` 中英资源）。移除 `home_play_next`、`home_up_next`、`home_next_up_description_format` 三处旧文案引用并删除资源。
- 次按钮恒为「下一个」（`home_action_next`），仅当存在下一项时出现。删除旧「已播完→主按钮播放下一个」分支后，主卡片恒展示当前条目封面/标题/进度/进度条，任何状态下不再出现两个同义按钮，也不再出现「上次 X 已播完，接着播放同文件夹…」。

### G-45 继续播放卡片遮罩覆盖整卡且不过黑

1. **根因**：`ContinueHeroCard` 外层 Box 使用 `heightIn(min = heroMinHeightPortrait)`；首页 LazyVerticalGrid 项传入的 maxHeight 为无界，内层内容容器使用 `fillMaxSize()` 在无界高度下只包裹 Column 内容高度（用户截图中约 464px），外层 Box 由 min 高度约束撑到 483px；渐变遮罩挂在内层容器 `matchParentSize()` 上只覆盖 464px，底部约 10dp 露出原始封面白条（用户截图中卡片底部 22px 为原始白 254，上一行遮罩后为 31）。
2. **修法**：根 Box 与内容容器均加 `propagateMinConstraints = true`，使高度仅设 min 时内容容器与 Column 同被最小高度撑满，遮罩 `matchParentSize()` 随之覆盖整卡（含底部进度条与按钮区域）。
3. **强度**：`MediaOverlayTokens.HeroScrimStops` 由 `scrimStrong 78% → scrimDense 88%` 调整为 `scrim 60% → scrimStrong 78%`（0/0.30 → 0.60；0.60/1.0 → 0.78），仍为设计系统四档纯黑遮罩 token，自顶向下单调加深，对比度门禁按新最低 60% 重算仍全部 ≥4.5:1/3:1。

## 2. 验收截图（浅深两套，绝对路径）

根目录：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q17-continue-fix/app/src/test/screenshots/`

- 第二轮开头继续播放卡片：`q17_g42_continue_start_light_w400dp.png`、`q17_g42_continue_start_dark_w400dp.png`
- 第二轮中段继续播放卡片：`q17_g42_continue_mid_light_w400dp.png`、`q17_g42_continue_mid_dark_w400dp.png`
- 播到结尾重新播放卡片：`q17_g44_continue_end_light_w400dp.png`、`q17_g44_continue_end_dark_w400dp.png`
- 最近播放项标签：`q17_g43_recent_progress_light_w400dp.png`、`q17_g43_recent_progress_dark_w400dp.png`
- 文件夹视图已播完标签：`q17_g43_folder_watched_light_w400dp.png`、`q17_g43_folder_watched_dark_w400dp.png`
- G-45 白底缩略图遮罩覆盖：`q17_g45_scrim_light_w400dp.png`、`q17_g45_scrim_dark_w400dp.png`

受本批影响重录的既有 golden：`home_*`（首页 Hero 遮罩/进度/按钮与最近播放）、`home_*_amber/moss/berry`、`search_*`、`favorites_{light,dark}`、`history_{light,dark}`、`q5_*`、`q10_g29_*`、`q10_g35_hero_*`。未重录本批无关基线。

## 3. 逐项实测表

| 项 | 判据 | 实测结果 |
|---|---|---|
| G-42 第二轮候选 | 第一轮全播完后第二轮任意进度候选=当前视频 | `ContinueWatchingPolicyTest` 14 用例通过；第二轮开头/中段卡片标题均为「1.4-思考的真相-因果」，主按钮「继续播放」，次按钮「下一个」 |
| G-42 主按钮文案 | 第二轮进行中为「继续播放」 | 截图 `q17_g42_continue_start_*` / `mid_*` 主按钮文字「继续播放」；`Q17ContinueCardTest` 断言 `primaryLabel == "继续播放"` |
| G-42 副标题 | 不出现「已播完，接着播放同文件夹」 | 源码移除 `home_next_up_description_format` 及旧分支；`Q17ContinueCardTest` 断言全部文本不含「已播完」「接着播放同文件夹」「播放下一个」「接下来播放」 |
| G-42 根因锁定 | 判定分支不读取已播完状态 | `ContinueCandidate`/`ResumeHistoryEntry` 已无 `isWatchedCompleted` 字段；源码断言 `ContinueWatchingPolicy.kt` 不含 `isWatchedCompleted`/`MediaWatchStatusPolicy`/`isUnfinished`/`isWatched(` |
| G-43 最近播放标签 | 显示当前播放进度而非「已播完」 | 截图 `q17_g43_recent_progress_*`：1.4 显示「播放到 00:15」，自然播完归零的 1.5 显示「播放到 05:30」；全树无「已播完」 |
| G-43 收藏/搜索 | 进度徽标不显示「已播完」 | golden `favorites_{light,dark}`、`search_*` 显示「播放到 05:10 / 04:05 / 12:34 / 25:42」；`Q17ContinueCardTest` 源码门禁：搜索/收藏只含 `PlaybackProgressBadge(`，不含 `WatchStatusBadge(` |
| G-43 历史 | 展示当前播放进度 | golden `history_{light,dark}` 行副标题「看到 12:34 / 05:10 / 02:30 / 05:10」；行菜单 stateDescription 同步为当前进度；`HistoryMediaItemRow.kt` 不含 `history_progress_finished` |
| G-43 文件夹视图 | 仍显示「已播完」标签 | 截图 `q17_g43_folder_watched_*` 两张网格卡左上角均为「✓ 已播完」；目录网格与列表源码仍保留 `WatchStatusBadge(` |
| G-44 主次按钮不重复 | 主按钮继续当前视频/重新播放；次按钮下一个 | 开头/中段主按钮「继续播放」+ 次按钮「下一个」；结尾满进度主按钮「重新播放」+ 次按钮「下一个」；主标题仍为 1.4；无「播放下一个」「接下来播放」 |
| G-45 遮罩覆盖 | 整卡无亮条、四角连续 | `Q17RedesignPixelTest` 读取 `q17_g45_scrim_*`：卡片 y=32..444、x=32..767（736×413px），顶部 (48,72) 实测 `rgb(102,102,102)`，底部 (48,432) 实测 `rgb(56,56,56)`，左右底角内侧同为 `102/56`；x=48 自上而下逐行亮度范围 56..102 单调不升，无亮条 |
| G-45 强度 | 与设计系统一致、不过黑 | 顶部 `102 = 255×(1-0.60)` 对应 `scrim` 60%，底部 `56 = 255×(1-0.78)` 对应 `scrimStrong` 78%；`HeroScrimStops` 上下界单测 + 既有对比度门禁通过；浅色页面底 (251,251,250)、深色页面底 (27,26,24) 下数值一致 |
| G-45 旧缺陷对照 | 修复前底部未覆盖 | 用户截图实测：y≤726 遮罩合成 `rgb(31,31,31)`，y=730–748 原始封面 `rgb(254,254,254)`（约 10dp 亮条）；修复后同位置为 `rgb(56,56,56)` |

## 4. 单元测试与门禁

新增/更新单测：

- `ContinueWatchingPolicyTest`（14 个用例）：第二轮开头仍续播当前条目、主条目在满进度/片尾阈值/零进度时改用重新播放语义、阈值边界 56,999/57,000ms、未知时长正进度续播、不再回退旧未看完、时间戳并列取大 id、目录/路径/类型隔离、判定源码不读取已播完标记门禁。
- `ContinueWatchingShortcutPolicyTest`（7 个用例）：仍取最近条目不受已播完与进度影响、有效时间戳过滤、去重与并列兜底。
- `MediaWatchStatusConsistencyTest`（新增 `current_playback_position_uses_positive_progress_even_when_watched_completed_flag_is_set`、`current_playback_position_handles_natural_completion_and_unknown_duration`）。
- `MediaItemProgressTest`（新增 `progressFraction_uses_current_playback_position_ignoring_watched_flag`）。
- `Q17ContinueCardTest`（5 个用例）：开头/中段/结尾卡片按钮与文案、最近播放进度文案、目录外 PlaybackProgressBadge / 目录内 WatchStatusBadge 源码门禁。
- `Q17RedesignPixelTest`（2 个用例）：G-45 整卡遮罩逐像素与 HeroScrimStops 边界。
- `PaletteContrastTest.hero_scrim_stops_are_monotonic_and_meet_minimum_opacity` 更新为锁定 60%→78% 上下界（保留单调与对比度断言）。

门禁结果：

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit 基线未放宽、ux-static-audit、testDebugUnitTest、lintDebug 全绿）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（全部 golden 一致）。
- `./gradlew :app:ktlintCheck :app:detekt`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（API 34 只读模拟器 `emulator-5560` 实跑 `Finished 138 tests`，1 skipped、0 failed，`BUILD SUCCESSFUL in 10m 59s`；CI 掉线复验见第 5 节）。

设计规范已升至 3.35（Hero 遮罩色标与 G-43 标签规则写入 `docs/design-system.md`）。


## 5. CI 仪器测试掉线复验（PR #85 CI run 52907567630）

- **CI 现象与判断依据**：job 163796946157 的日志在 05:20:04Z 先出现 `adb: device offline` 与 `[EmulatorConsole]: Failed to start Emulator console for 5554`；05:23:41Z 只完成 `12/137`（0 failed）；05:24:22Z 报 `AppPlayerFlowTest > home_to_folder_to_player_play_pause_back_and_progress_persist FAILED`（无断言正文）；05:24:24Z `AndroidTestApkInstallerPlugin.onAfterAll` 抛 `com.android.ddmlib.AdbCommandRejectedException: device offline`，随后 `Test run failed to complete. Expected 137 tests, received 12`。判断为**模拟器掉线导致测试进程被中断**，不是 Q17 功能回归。
- **本地复验（rebase 到最新 origin/main `e5f1e5c5` 后；API 34 只读模拟器 q6_api34 / emulator-5560）**：
  - 单用例 `AppPlayerFlowTest#home_to_folder_to_player_play_pause_back_and_progress_persist` 连续 3 次：每次 `Finished 1 tests`、`BUILD SUCCESSFUL`（28s / 18s / 15s）。
  - 完整 `./gradlew :app:connectedDebugAndroidTest` 连续 2 次 post-rebase：每次 `Finished 138 tests`、1 skipped、0 failed、`BUILD SUCCESSFUL`（7m 7s / 7m 41s）。
  - 加上 rebase 前同代码完整 1 次：`Finished 138 tests`、1 skipped、0 failed（10m 59s）；合计**完整套件 3 次全绿、单用例 3 次全绿**。
  - 未删用例、未改断言、未改超时。
- **门禁复跑**：`scripts/preflight.sh` exit 0；`./gradlew :app:testReleaseUnitTest` exit 0。
