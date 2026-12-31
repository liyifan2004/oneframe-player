---
meta:
  mode: Q15 刻度尺组件 + 睡眠定时面板重做 + 倍速面板改刻度尺（G-38/G-39/G-40）交付说明
  branch: redesign/q15-ruler-pickers
  created: 2026-12-31
---

# Q15 刻度尺组件与面板重做批次交付说明

依据：`docs/backlog/redesign-2026-12/17-feedback-2026-12-31-settings.md` 第 2 节选型原则与第 3 节 G-38/G-39/G-40，以及 `13-feedback-2026-12-28.md` 第 0 节纪律。只改刻度尺共享组件、睡眠定时面板与倍速面板；不新增衬底/描边/外框/端帽与实心激活底块，不放宽既有断言或基线数字。

## 1. 实现

### G-40 可复用刻度尺组件 `AppRuler`

- 新增 `ui/components/AppRuler.kt`（组件、手势、绘制、标签按钮）与 `ui/components/AppRulerMath.kt`（纯数值/吸附/像素映射/触觉分级规则）。
- 横向拖动与按下：按 `step` 吸附并连续回调，松手回调 `onValueChangeFinished`；指针手势经 `pointerInput(Unit)` + `rememberUpdatedState` 读取最新 spec，拖动中重组不中断。
- 主/次刻度：`minorTickStep` 控制次刻度密度；`majorTicks` 为带标签主刻度；刻度线中性灰 `textTertiary`，当前值游标与当前标签 `accent`，左侧已选区间 `accentSoft` 高亮（值为起点时不绘制）；无衬底、无外框、无端帽。
- 主刻度标签：48dp 触控热区按钮，可选圆形视觉（32dp 圆 + 1dp `borderControl` 圆环），点击跳值并立即提交；压缩比 0.98 + 共享按压层。
- 震动两档：每跨一档 `tap`，跨到调用方 `strongHapticValues` 整档（或途中经过）`select`；松手一次 `select` 确认震；点击标签按目标档位 `tap`/`select`。
- 无障碍：标尺节点 `progressBarRangeInfo`（当前分数/范围/步数）、`stateDescription`（当前值文案）、`contentDescription`、`setProgress` 语义；主刻度标签为 `Role.Button` 且具可访问名称。
- 尺寸令牌收口到 `AppComponentTokens`（RulerHorizontalInset 24dp、RulerHeight 48dp、RulerLabelCircleSize 32dp、刻度/游标 2dp、主/次刻度高 18/10dp、游标高 36dp、选区高 28dp）。

### G-38 睡眠定时面板重做

- 标题改为「睡眠定时」；标题行右侧状态：未开启「关」中性色，已开启实时倒计时强调色等宽数字；播完当前显示「播完停止」。
- 倒计时与呼出控件同源：`PlayerSheetsBindingContext` 经 `PlayerSleepTimerBinding(state, remainingText State)` 把 `PlayerSleepTimerCoordinator.remainingText` 同一 `StateFlow` 传入面板；面板内每秒实时刷新。
- 刻度尺：范围 0–120 分钟、步长 1 分钟、次刻度每 5 分钟；主刻度标签 0/15/30/45/60/90/120 为圆形可点按钮；5 的倍数强震；左侧已选区间 `accentSoft` 高亮 + `accent` 游标。
- 开始/关闭合并为刻度尺唯一控制：拖动只更新本地草稿（标题预览目标时长），松手或点击标签时提交；提交 0 即清除定时，提交 1–120 启动 `SleepTimerPolicy.startCustom`；面板保持打开显示倒计时，不再有分散的开始/关闭按钮。
- 保留「定时到本集结束」独立开关行（`AppSwitch`），打开替换为 END_OF_CURRENT，关闭清除定时。
- `PlayerSleepTimerActions` 改为 `selectSleepTimerMinutes` 与 `setSleepTimerEndOfCurrent`，保留 HUD 反馈与 wall-clock 持久化。

### G-39 倍速面板改刻度尺

- 刻度尺范围沿用 OneFrame 现有 `PlaybackSpeedPolicy.MIN_SPEED..MAX_SPEED`（0.25×–4.0×）与 `FINE_STEP` 0.05 吸附，不砍功能；主刻度标签 0.5/1.0/1.5/2.0/2.5/3.0/3.5/4.0（`RULER_MAJOR_SPEEDS`），0.5 的倍数强震。
- 标题行右侧显示当前倍速（强调色等宽数字）；说明副标题写明范围与步长；拖动实时 `onSpeedPreview`，松手/点击标签 `onSpeedCommit` 持久化；点击 1.0× 标签即可恢复 1.0×。
- 去掉 8 个档位胶囊堆、±0.05 加减按钮、旧滑杆、大号数值与旧恢复按钮；不再叠加进度条；不新增衬底/描边/外框。

## 2. 验收截图（绝对路径）

睡眠定时面板（关闭 / 开启 / 倒计时中 × 浅深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_off_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_off_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_on_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_on_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_countdown_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_countdown_dark_w400dp.png`

倍速面板（1.0× / 1.5× / 4.0× × 浅深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_default_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_default_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_mid_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_mid_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_max_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g39_speed_max_dark_w400dp.png`

刻度尺组件态（定时 0 / 定时 45 / 倍速 1.5× × 浅深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_timer_zero_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_timer_zero_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_timer_mid_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_timer_mid_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_speed_mid_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g40_ruler_speed_mid_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignScreenshotTest.kt`（18 张）。

## 3. 逐项判据实测表

| 批次 | 判据 | 结果 | 证据（测试名 / 实现 / 截图） |
|---|---|---|---|
| G-38② | 面板内实时倒计时且与呼出控件同源 | 通过 | `PlayerSleepTimerSheetTest.active_timer_shows_live_countdown_from_shared_source`：传入 25:39 显示，状态改为 25:38 后面板即时刷新；`PlayerSheetsBindingContext.sleepTimer.remainingText` 与呼出控件读取同一 `PlayerSleepTimerCoordinator.remainingText` StateFlow；截图 `q15_g38_timer_countdown_*` |
| G-38① | 任意 1–120 分钟精确选中 | 通过 | `AppRulerTest.every_minute_from_one_to_hundred_twenty_is_reachable_exactly`（遍历 1..120 精确吸附）；`PlayerSleepTimerSheetTest.accessibility_set_progress_selects_exact_minutes`（1/59/120）；`PlayerSleepTimerSheetTest.drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control`（拖到 0/45）；范围 0–120 步长 1，次刻度 5 分钟 |
| G-38③ | 0/15/30/45/60/90/120 标签明确可点且点击生效 | 通过 | `PlayerSleepTimerSheetTest.major_tick_labels_are_clickable_buttons_and_jump_value`（7 个标签均 `Role.Button` + 点击回调 30/120/0）；32dp 圆形视觉 + 48dp 热区（`Q15RulerLayoutTest.timer_major_tick_labels_keep_spacing_and_visual_gap`）；截图 `q15_g38_timer_*` |
| G-38④ | 开始/关闭只有一个控制、状态一致 | 通过 | 刻度尺为唯一控制：拖到 0 取消、>0 启动；`PlayerSleepTimerSheetTest.drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control` 断言无「开始」按钮与可点「关闭定时」文字；`PlayerEleventhRoundStructureTest.timerPanelUsesRulerCountdownAndEndOfCurrentSwitch` 门禁无旧单选列表/±5 步进/onSelectCustom；开关行 `end_of_current_switch_row_toggles_and_shows_end_status` |
| G-38⑤ | 震动分级（每跨 1 分钟轻震、5 的倍数更强、松手确认） | 通过 | `PlayerSleepTimerSheetTest.timer_ruler_uses_strong_haptic_on_multiples_of_five_and_light_otherwise`（3→4 TAP、4→5 SELECT、5→6 TAP、松手 SELECT = `[TAP, SELECT, TAP, SELECT]`）；`AppRulerTest.haptic_tier_pure_rules_cover_light_strong_and_release` |
| G-39① | 可拖动并吸附到步长 | 通过 | `PlayerSpeedSheetTest.ruler_drag_previews_snaps_to_five_hundredths_and_commits_on_release`（连续预览全部为 0.05 倍数，松手提交最终值） |
| G-39② | 0.5 的倍数震感更强 | 通过 | `PlayerSpeedSheetTest.haptics_are_strong_on_half_multiples_and_light_otherwise`（1.25→1.30 TAP、1.30→1.50 SELECT、1.50→1.55 TAP、松手 SELECT）；`AppRulerTest` 速度范围纯规则 |
| G-39③ | 面板内去掉胶囊堆与加减按钮 | 通过 | `PlayerSpeedSheetTest.speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`（无 selectable 节点、无 0.75×、无 +/−、无「恢复 1.0×」）；`PlayerEleventhRoundStructureTest.speedRulerRetainsExistingRangeAndDropsLegacyControls` 源码门禁无 ChoiceChip/AppSlider/seekPressRepeat；截图 `q15_g39_speed_*` |
| G-39④ | 现有倍速功能与持久化不回退 | 通过 | `PlayerSpeedSheetTest.speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`（拖到最左 0.25×、最右 4.0× 并提交）；`major_tick_label_click_jumps_and_commits_including_reset_to_normal`（1.5× 跳值与 1.0× 重置提交）；`PlaybackSpeedPolicyTest`（范围/吸附/显示格式/主刻度）、`SpeedScopePolicyTest`（持久化裁决）保持通过；不砍 0.25×–0.45× 既有区间 |
| G-39 视觉 | 标题右侧显示当前值（强调色） | 通过 | `PlayerSpeedSheet.kt` 标题行右侧 `Text(formatDisplay(draftSpeed), heading.tabular(), accent)`；截图 `q15_g39_speed_*`；`Q15RulerLayoutTest.speed_header_and_major_labels_do_not_overlap` |
| G-40 | 组件单测覆盖拖动吸附、点击标签跳值、震动分级、无障碍语义 | 通过 | `AppRulerTest`（8 用例）：`drag_snaps_to_integer_minute_and_commits_on_release`、`tapping_major_tick_label_jumps_value_and_commits`、`haptic_strength_is_strong_on_multiples_of_five_and_light_otherwise`、`semantics_expose_current_value_step_and_set_progress_action`、`haptic_tier_pure_rules_cover_light_strong_and_release`、`every_minute_from_one_to_hundred_twenty_is_reachable_exactly`、`speed_range_keeps_existing_bounds_and_five_hundredths_step`、`position_mapping_matches_inset_and_clamps_edges` |
| 视觉红线 | 无衬底/描边/外框/端帽、无实心激活底块 | 通过 | `AppRuler` 刻度区仅绘制 `accentSoft` 已选区间 + 中性灰 `drawLine` 刻度/游标；标签用文字颜色表选中（当前值 `accent`），无实心底块；截图 `q15_g40_ruler_*` 与面板截图逐张查看 |
| 相对边界 | 元素边界与间距 | 通过 | `Q15RulerLayoutTest` 4 用例；完整边界数字见 `bounds-report.md` |

## 4. 相对边界实测摘要（400dp 宽，Compose 语义 bounds，单位 dp）

- 睡眠定时：标题右缘 281.5 → 状态左缘 289.5（间隙 8.0）；状态右缘 332.0 = 关闭按钮热区左缘 332.0（48dp 热区 332.0–380.0，关闭图标 20dp 居中，视觉间隙 14.0）；状态底边 30.5 < 副标题顶边 40.5；刻度尺 20.0–380.0 宽 360.0、高 48.0；主刻度标签 48dp 热区顶边 88.5、底边 136.5 紧邻刻度区；中心 x：44/83/122/161/200/278/356（0–60 相邻中心距 39.0，60→90 与 90→120 78.0），32dp 视觉圆净距 7.0；「定时到本集结束」文字右缘（说明 189.0）→开关热区左缘 332.0 间隙 143.0。
- 倍速：标题右缘 291.0 → 当前值左缘 299.0（间隙 8.0）；当前值右缘 332.0 = 关闭按钮热区左缘 332.0；刻度尺 20.0–380.0 宽 360.0、高 48.0；主刻度标签中心 x：65.0/106.5/148.0/189.5/231.0/273.0/314.5/356.0（相邻中心距 41.5–42.0）。

## 5. 单测名称

- `ui.components.AppRulerTest`（8）：`drag_snaps_to_integer_minute_and_commits_on_release`、`tapping_major_tick_label_jumps_value_and_commits`、`haptic_strength_is_strong_on_multiples_of_five_and_light_otherwise`、`semantics_expose_current_value_step_and_set_progress_action`、`haptic_tier_pure_rules_cover_light_strong_and_release`、`every_minute_from_one_to_hundred_twenty_is_reachable_exactly`、`speed_range_keeps_existing_bounds_and_five_hundredths_step`、`position_mapping_matches_inset_and_clamps_edges`。
- `ui.player.PlayerSleepTimerSheetTest`（7）：`off_state_shows_off_status_and_ruler_at_zero`、`active_timer_shows_live_countdown_from_shared_source`、`major_tick_labels_are_clickable_buttons_and_jump_value`、`drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control`、`timer_ruler_uses_strong_haptic_on_multiples_of_five_and_light_otherwise`、`accessibility_set_progress_selects_exact_minutes`、`end_of_current_switch_row_toggles_and_shows_end_status`。
- `ui.player.PlayerSpeedSheetTest`（5）：`ruler_drag_previews_snaps_to_five_hundredths_and_commits_on_release`、`major_tick_label_click_jumps_and_commits_including_reset_to_normal`、`haptics_are_strong_on_half_multiples_and_light_otherwise`、`speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`、`speed_sheet_contains_only_ruler_speed_controls_and_entry_targets_speed_sheet`。
- `ui.player.Q15RulerLayoutTest`（4）：`timer_header_title_status_and_close_do_not_overlap`、`timer_major_tick_labels_keep_spacing_and_visual_gap`、`timer_end_of_current_row_text_does_not_overlap_switch`、`speed_header_and_major_labels_do_not_overlap`。
- `domain.SleepTimerPolicyTest` 新增：`ruler_range_major_ticks_and_strong_steps_match_spec`、`ruler_minutes_mapping_covers_every_timer_option`。
- `domain.PlaybackSpeedPolicyTest` 新增：`rulerMajorSpeeds_are_half_step_labels_from_half_to_four`。
- 受影响既有单测更新：`ui.player.PlayerEleventhRoundStructureTest`（改为倍速/定时刻度尺与旧控件移除门禁）、`ui.player.PlayerFifteenthRoundStructureTest`（睡眠定时取消语义不使用破坏色）、`androidTest.ui.player.PlayerSheetsTest`（定时弹层刻度尺与开关行）。
- 截图证据：`ui.screenshots.Q15RedesignScreenshotTest`（18 张 q15_*）。

## 6. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本与 UX 静态审计、商店素材、版本一致性、3578 个 debug 单测、`lintDebug`）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过（没有任何包低于基线；ui/components 与 ui/player 覆盖上升）。
- `./gradlew :app:verifyRoborazziDebug`：通过（新增 18 张 q15_*；重录受影响 `player_speed_sheet*` 2 张；另按最新 main 版本号 v0.11.52 漂移重录 `Q12RedesignScreenshotTest` 22 张，非本批功能改动）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（onewake_verify(AVD) - 15 / emulator-5564：Finished 138 tests，1 skipped 既有用例，0 failed）。

## 7. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRuler.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRulerMath.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（刻度尺尺寸 token）
- `app/src/main/java/com/liyifan/oneframe/domain/SleepTimerPolicy.kt`（刻度尺常量与状态映射）
- `app/src/main/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicy.kt`（RULER_MAJOR_SPEEDS）
- `app/src/main/java/com/liyifan/oneframe/ui/player/BrightnessTimerSheets.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSleepTimerActions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenActions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheets.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetsBinding.kt`
- `app/src/main/res/values/strings_player.xml`
- `app/src/main/res/values-en/strings_player.xml`
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`

测试与基线：
- `app/src/test/java/com/liyifan/oneframe/ui/components/AppRulerTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerSleepTimerSheetTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q15RulerLayoutTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheetTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerEleventhRoundStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerFifteenthRoundStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/domain/SleepTimerPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignScreenshotTest.kt`（新增）
- `app/src/androidTest/java/com/liyifan/oneframe/ui/player/PlayerSheetsTest.kt`
- `app/build.gradle.kts`（注册 Q15RedesignScreenshotTest）
- `app/src/test/screenshots/q15_*.png`（新增 18 张）、`player_speed_sheet*`（重录 2 张）、`q12_*`（版本漂移重录 22 张）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/ui/components/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/domain/CLAUDE.md`

文档：
- `docs/design-system.md`（版本 3.37、AppRuler 组件规范、触觉刻度说明、拍板记录 24）
- `docs/feature-ledger.md`（倍速刻度尺与睡眠定时刻度尺条目）
- `docs/backlog/redesign-2026-12/q15-ruler-pickers-2026-12-31/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q15-ruler-pickers-2026-12-31/bounds-report.md`
