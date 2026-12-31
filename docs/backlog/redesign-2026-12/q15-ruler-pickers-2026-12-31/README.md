---
meta:
  mode: Q15 刻度尺组件 + 睡眠定时面板重做 + 倍速面板改刻度尺（G-38/G-39/G-40）交付说明（含 PR #88 看图验收返工）
  branch: redesign/q15-ruler-pickers
  created: 2026-12-31
---

# Q15 刻度尺组件与面板重做批次交付说明

依据：`docs/backlog/redesign-2026-12/17-feedback-2026-12-31-settings.md` 第 2 节选型原则与第 3 节 G-38/G-39/G-40，以及 `13-feedback-2026-12-28.md` 第 0 节纪律。只改刻度尺共享组件、睡眠定时面板与倍速面板；不新增衬底/描边/外框/端帽与实心激活底块，不放宽既有断言或基线数字。

## 0. PR #88 看图验收返工（本轮追加提交）

| 项 | 返工前问题 | 返工后实现 | 实测 / 证据 |
|---|---|---|---|
| 必修一 阻断 | 已选区间左缘恒为面板内容盒左缘 20.0dp，而刻度原点在 44.0dp，非零态出现 23.8dp 空高亮块；0 特判不绘制导致 0→1 突然弹出 | `drawAppRuler` 改为 `appRulerSelectionStartPx` 返回刻度原点 `insetPx`；非零值从刻度原点绘制到当前值游标；值为起点返回 null | 纯规则 `AppRulerTest.selected_range_starts_at_tick_origin_for_non_zero_values` 断言左缘与原点差 0.0dp（≤0.5dp）；像素 `Q15RedesignPixelTest.selected_range_left_edge_starts_at_tick_origin_light/dark` 断言原点左侧无填充、首个可见填充 = 原点 + 主刻度半宽（90px = 45.0dp，原点 88px = 44.0dp） |
| 必修二 阻断 | 圆形标签 1dp `borderControl` 圆环对背景仅 1.33:1（浅）/1.50:1（深）；倍速标签只有灰文字，两面板同组件两套外观 | 圆环改用 `textTertiary`（同 AppCheckbox 未选先例），倍速 `circularLabels = true`，两面板统一 32dp 圆形 + 1dp `textTertiary` 圆环 | 截图圆环像素实测浅 **5.69:1** / 深 **5.26:1**；`PaletteContrastTest` 9 套外观对三级表面最小 4.55:1；`Q15RedesignPixelTest.label_ring_contrast_meets_three_to_one_light/dark`；`Q15RulerLayoutTest.ruler_tokens_and_source_lock_widths_ring_color_and_unified_circle_labels` |
| 应修三 | 相邻 48dp 热区重叠 9dp，命中由绘制顺序决定 | 保持 48dp 热区不变，标签行加统一命中层按指针 x 取最近标签中心（`appRulerNearestMajorTickIndex`），向命中的标签 interactionSource 发送 PressInteraction 保留按压反馈 | `AppRulerTest.nearest_major_tick_uses_pointer_x_not_draw_order`、`AppRulerTest.tapping_overlapping_label_hot_zones_selects_nearest_center_not_draw_order`（局部 x=40dp 命中 0，x=44dp 命中 15） |
| 应修四 | 倍速 0.05 次刻度 2dp 线宽在 312dp 内呈梳状栅格，主次层级弱 | 主刻度保持 2dp，次刻度降为 1dp；0.05 吸附精度与全部功能不变 | token `RulerMajorTickWidth 2dp` / `RulerMinorTickWidth 1dp`；`Q15RulerLayoutTest` 源码/token 断言；倍速 75 根间距 4.16dp 空隙 2.16→3.16dp |
| 应修五 | 副标题下方多出规格未列的 1dp 全宽分隔线 | `PlayerSheetHeaderSlots` 新增 `showDivider`（默认 true），睡眠定时与倍速面板传 false；其余面板不变 | `Q15RedesignPixelTest.timer_header_has_no_one_pixel_divider_light_and_dark`、`speed_header_has_no_one_pixel_divider_light_and_dark` 扫描头部空白带均为 `surface`；`Q15RulerLayoutTest` 源码门禁 |
| 六.1 | 17 号文档 G-39 范围 0.5×–4.0× 与「保留现有范围不得砍功能」自相矛盾 | 17 号文档 G-39 回写为 **0.25×–4.0×**，主刻度标签 0.5/1.0/1.5/2.0/2.5/3.0/3.5/4.0；派发任务第 3 条同步 | `docs/backlog/redesign-2026-12/17-feedback-2026-12-31-settings.md` |
| 六.2 | 运行态游标语义未写明 | 规格与 README 写明：运行态未编辑时游标与已选区间按剩余时间绘制（24:39→24.65 分钟，不在 1 分钟整数吸附网格，属设计意图）；编辑态回到整数分钟草稿 | `SleepTimerSheetContent` 解析 `remainingText` 为剩余分钟并传入 `AppRuler` 原始显示值；`PlayerSleepTimerSheetTest.remaining_text_parses_to_remaining_minutes_without_snapping`；`AppRulerTest.raw_display_value_is_not_snapped_for_cursor_or_semantics`；截图 `q15_g38_timer_countdown_*` |
| 六.3 | 缺「定时到本集结束」开启态截图 | 新增 `q15_g38_timer_end_of_current_light/dark_w400dp.png` 两张 | 见第 2 节 |
| 六.4 | 倍速面板被删字符串/控件未核验 | 见第 3 节删除清单与保留功能核验；倍速生效范围与保持音高开关行未删（仍在播放设置的速度分区 `PlayerSettingsSpeedSection.kt`） | `PlayerSettingsSpeedSection.kt` 代码与 `PlayerSpeedSheetTest.speed_sheet_contains_only_ruler_speed_controls_and_entry_targets_speed_sheet` |
| 六.5 | README 实测表缺返工后实测值 | 第 4 节逐项实测表已补填充左缘、圆环对比度、标签热区命中、次刻度线宽与分隔线像素实测 | `bounds-report.md` |

## 1. 实现

### G-40 可复用刻度尺组件 `AppRuler`

- 新增 `ui/components/AppRuler.kt`（组件、手势、绘制、标签按钮）与 `ui/components/AppRulerMath.kt`（纯数值/吸附/像素映射/选区原点/最近标签命中/触觉分级规则）。
- 横向拖动与按下：按 `step` 吸附并连续回调，松手回调 `onValueChangeFinished`；指针手势经 `pointerInput(Unit)` + `rememberUpdatedState` 读取最新 spec，拖动中重组不中断。显示值（游标/语义进度）不再二次吸附，支持运行态剩余时间的非网格游标。
- 主/次刻度：`minorTickStep` 控制次刻度密度；主刻度线 2dp 宽、18dp 高，次刻度线 1dp 宽、10dp 高；刻度线中性灰 `textTertiary`，当前值游标与当前标签 `accent`，左侧已选区间 `accentSoft` 高亮（从刻度原点 24dp 内缩处起绘制到游标，值为起点时不绘制）；无衬底、无外框、无端帽。
- 主刻度标签：48dp 触控热区按钮，统一 32dp 圆形视觉 + 1dp `textTertiary` 圆环（对三级表面 ≥3:1），点击跳值并立即提交；标签行统一命中层按指针 x 取最近标签中心，重叠热区不受绘制顺序影响；按压经 interactionSource 保留 0.98 缩放与共享按压覆盖层。
- 震动两档：每跨一档 `tap`，跨到调用方 `strongHapticValues` 整档（或途中经过）`select`；松手一次 `select` 确认震；点击标签按目标档位 `tap`/`select`。
- 无障碍：标尺节点 `progressBarRangeInfo`（当前分数/范围/步数）、`stateDescription`（当前值文案）、`contentDescription`、`setProgress` 语义；主刻度标签为 `Role.Button` 且具可访问名称。
- 尺寸令牌收口到 `AppComponentTokens`（RulerHorizontalInset 24dp、RulerHeight 48dp、RulerLabelCircleSize 32dp、RulerMajorTickWidth 2dp、RulerMinorTickWidth 1dp、RulerCursorWidth 2dp、主/次刻度高 18/10dp、游标高 36dp、选区高 28dp）。

### G-38 睡眠定时面板重做

- 标题「睡眠定时」；标题行右侧状态：未开启「关」中性色，已开启实时倒计时强调色等宽数字；播完当前显示「播完停止」；头部不绘制 1dp 分隔线。
- 倒计时与呼出控件同源：`PlayerSheetsBindingContext` 经 `PlayerSleepTimerBinding(state, remainingText State)` 把 `PlayerSleepTimerCoordinator.remainingText` 同一 `StateFlow` 传入面板；面板内每秒实时刷新。
- 运行态游标：未编辑且定时运行中时，游标与已选区间按 `remainingText` 解析的剩余分钟绘制（24:39 → 24.65 分钟，不在 1 分钟整数吸附网格上，属设计意图）；用户拖动或点击标签进入编辑态时回到整数分钟草稿，松手/点击提交；无障碍状态描述显示「剩余 24:39」。
- 刻度尺：范围 0–120 分钟、步长 1 分钟、次刻度每 5 分钟；主刻度标签 0/15/30/45/60/90/120 为 32dp 圆形可点按钮；5 的倍数强震；左侧已选区间 `accentSoft` 高亮 + `accent` 游标。
- 开始/关闭合并为刻度尺唯一控制：提交 0 即清除定时，提交 1–120 启动 `SleepTimerPolicy.startCustom`；面板保持打开显示倒计时，不再有分散的开始/关闭按钮。
- 保留「定时到本集结束」独立开关行（`AppSwitch`），打开替换为 END_OF_CURRENT，关闭清除定时。
- `PlayerSleepTimerActions` 使用 `selectSleepTimerMinutes` 与 `setSleepTimerEndOfCurrent`，保留 HUD 反馈与 wall-clock 持久化。

### G-39 倍速面板改刻度尺

- 刻度尺范围沿用 OneFrame 现有 `PlaybackSpeedPolicy.MIN_SPEED..MAX_SPEED`（0.25×–4.0×）与 `FINE_STEP` 0.05 吸附，不砍功能；主刻度标签 0.5/1.0/1.5/2.0/2.5/3.0/3.5/4.0（`RULER_MAJOR_SPEEDS`），圆形外观与定时面板统一，0.5 的倍数强震。
- 标题行右侧显示当前倍速（强调色等宽数字）；说明副标题写明范围与步长；头部不绘制 1dp 分隔线；拖动实时 `onSpeedPreview`，松手/点击标签 `onSpeedCommit` 持久化；点击 1.0× 标签即可恢复 1.0×。
- 去掉 8 个档位胶囊堆、±0.05 加减按钮、旧滑杆、大号数值与旧恢复按钮；不再叠加进度条；不新增衬底/描边/外框。

## 2. 验收截图（绝对路径，共 20 张）

睡眠定时面板（关闭 / 开启 / 倒计时中 / 定时到本集结束 × 浅深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_off_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_off_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_on_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_on_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_countdown_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_countdown_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_end_of_current_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15-ruler-pickers/app/src/test/screenshots/q15_g38_timer_end_of_current_dark_w400dp.png`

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

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignScreenshotTest.kt`（20 张）。

## 3. 倍速面板删除项与功能保留核验（六.4）

删除的字符串（中英同步删除，零其他引用）：
- `player_speed_step_decrease`（降低倍速 0.05×）
- `player_speed_step_increase`（提高倍速 0.05×）
- `player_speed_reset_one`（恢复 1.0×）
- `player_speed_slider_description` 键保留，值由「播放速度调节」更新为「播放速度刻度尺」；新增 `player_speed_sheet_description`。

删除的控件（对照 `origin/main` 的 `PlayerSpeedSheet.kt`）与替代：
- 8 个档位胶囊堆 `SpeedPresetChips` + `ChoiceChip` → 规范 G-39 要求删除；常用档位改为刻度尺拖动或点击主刻度标签（0.5/0.75/1.0/1.25/1.5/2.0/3.0 均可通过 0.05 吸附或标签到达）。
- ±0.05 加减按钮 `SpeedStepButtons` / `SpeedStepButton`（含 `seekPressRepeat` 长按加速）→ 规范 G-39 要求删除；0.05 精度保留于拖动吸附、点击标签、无障碍 `setProgress`。
- 旧滑杆 `AppSlider` 与区间标签 `SpeedRangeLabels` → 替换为 `AppRuler`；0.25×–4.0× 范围完整保留（拖到最左 0.25×、最右 4.0× 均有单测）。
- 大号数值 `SpeedValueText` → 移至标题行右侧（强调色等宽数字）。
- 「恢复 1.0×」Ghost 按钮 → 点击主刻度标签 `1.0×` 跳值并提交（`PlayerSpeedSheetTest.major_tick_label_click_jumps_and_commits_including_reset_to_normal`）。
- 面板职责边界：仍只负责倍速，不含设置面板条目（单测断言无 `player_settings_title` / `settings_speed_scope_title` / `player_settings_speed_preserve_pitch`）。

确认未删功能：
- 「只对当前视频生效 / 只应用到当前节目」类开关行：OneFrame 中对应「倍速生效范围」分段（仅当前媒体 / 全局记住）与「保持音高」开关，位于共享播放设置面板的速度分区 `PlayerSettingsSpeedSection.kt`（`settings_speed_scope_title`、`settings_speed_scope_current`、`settings_speed_scope_global`、`player_settings_speed_preserve_pitch`）与本轮改动前完全一致，未删除；当前倍速入口 `SpeedEntryRow` 仍经 `onOpenSpeedSheet` 打开倍速专属面板。
- 倍速持久化：`PlayerSpeedSheetContent` 的 `onSpeedPreview` / `onSpeedCommit` 链路未变，`SpeedScopePolicyTest` 与 `PlaybackSpeedPolicyTest` 全部通过。

## 4. 逐项判据实测表

| 批次 | 判据 | 结果 | 证据（测试名 / 实现 / 截图） |
|---|---|---|---|
| G-38② | 面板内实时倒计时且与呼出控件同源 | 通过 | `PlayerSleepTimerSheetTest.active_timer_shows_live_countdown_from_shared_source`（25:39→25:38 即时刷新，状态描述「剩余 25:39」）；`PlayerSleepTimerBinding` 与呼出控件读取同一 `remainingText` StateFlow；截图 `q15_g38_timer_countdown_*` |
| G-38① | 任意 1–120 分钟精确选中 | 通过 | `AppRulerTest.every_minute_from_one_to_hundred_twenty_is_reachable_exactly`（遍历 1..120）；`PlayerSleepTimerSheetTest.accessibility_set_progress_selects_exact_minutes`（1/59/120）；`drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control`（0/45） |
| G-38③ | 0/15/30/45/60/90/120 标签明确可点且点击生效 | 通过 | `PlayerSleepTimerSheetTest.major_tick_labels_are_clickable_buttons_and_jump_value`；圆形标签 32dp + 1dp `textTertiary` 圆环（浅实测 **5.69:1**、深 **5.26:1**）与 48dp 热区（`Q15RulerLayoutTest`、`Q15RedesignPixelTest.label_ring_contrast_*`）；截图 `q15_g38_timer_*` |
| G-38④ | 开始/关闭只有一个控制、状态一致 | 通过 | `PlayerSleepTimerSheetTest.drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control` 断言无「开始」按钮与可点「关闭定时」文字；`PlayerEleventhRoundStructureTest.timerPanelUsesRulerCountdownAndEndOfCurrentSwitch` 门禁；开关行 `end_of_current_switch_row_toggles_and_shows_end_status`；新增 `q15_g38_timer_end_of_current_*` |
| G-38⑤ | 震动分级（每跨 1 分钟轻震、5 的倍数更强、松手确认） | 通过 | `PlayerSleepTimerSheetTest.timer_ruler_uses_strong_haptic_on_multiples_of_five_and_light_otherwise`（`[TAP, SELECT, TAP, SELECT]`）；`AppRulerTest.haptic_tier_pure_rules_cover_light_strong_and_release` |
| G-39① | 可拖动并吸附到步长 | 通过 | `PlayerSpeedSheetTest.ruler_drag_previews_snaps_to_five_hundredths_and_commits_on_release` |
| G-39② | 0.5 的倍数震感更强 | 通过 | `PlayerSpeedSheetTest.haptics_are_strong_on_half_multiples_and_light_otherwise`（`[TAP, SELECT, TAP, SELECT]`） |
| G-39③ | 面板内去掉胶囊堆与加减按钮 | 通过 | `PlayerSpeedSheetTest.speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`；`PlayerEleventhRoundStructureTest.speedRulerRetainsExistingRangeAndDropsLegacyControls`；截图 `q15_g39_speed_*` |
| G-39④ | 现有倍速功能与持久化不回退 | 通过 | `PlayerSpeedSheetTest.speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`（拖到最左 0.25×、最右 4.0× 并提交）；`major_tick_label_click_jumps_and_commits_including_reset_to_normal`（1.5× 跳值与 1.0× 重置）；`PlaybackSpeedPolicyTest`、`SpeedScopePolicyTest` 通过；范围 0.25×–4.0× 完整保留 |
| G-39 视觉 | 标题右侧显示当前值；与定时面板统一圆形标签 | 通过 | `PlayerSpeedSheet.kt` 标题行右侧 `formatDisplay(draftSpeed)` accent；`circularLabels = true`；截图 `q15_g39_speed_*`；`Q15RulerLayoutTest`、`AppRulerTest.tapping_*` |
| G-40 | 组件单测覆盖拖动吸附、点击标签跳值、震动分级、无障碍语义 | 通过 | `AppRulerTest`（12 用例）：拖动吸附、标签跳值、5 倍数强震/轻震/松手确认、`progressBarRangeInfo/stateDescription/setProgress`、纯触觉规则、1–120 每分钟、0.25–4.0/0.05、像素位置、最近标签中心命中、重叠热区点击按最近中心、非吸附原始值游标与语义、非零已选区间左缘等于刻度原点（±0.5dp） |
| 返工一 | 已选区间左缘 = 刻度原点（±0.5dp） | 通过 | 纯规则 `appRulerSelectionStartPx` + `AppRulerTest.selected_range_starts_at_tick_origin_for_non_zero_values`（差 0.0dp）；像素实测原点 44.0dp（88px），首个可见填充 45.0dp（90px，主刻度 2dp 覆盖原点 86–89px），原点左侧无填充；`Q15RedesignPixelTest.selected_range_left_edge_starts_at_tick_origin_light/dark` |
| 返工二 | 圆形标签圆环对三级表面 ≥3:1 | 通过 | 浅 `textTertiary` 对 surface/bg/surfaceSunken = 5.69/5.49/4.96；深 = 5.26/5.84/4.55；9 套外观 ≥4.55:1；截图圆环像素实测 5.69:1 / 5.26:1；`PaletteContrastTest`、`Q15RedesignPixelTest.label_ring_contrast_*`、`Q15RulerLayoutTest` 源码门禁 |
| 返工三 | 48dp 热区尺寸不变，重叠区按最近中心命中 | 通过 | 热区仍 48×48dp（`Q15RulerLayoutTest`）；中心距 39dp（重叠 9dp），局部 x=40dp → 标签 0、x=44dp → 标签 15；`AppRulerTest.nearest_major_tick_uses_pointer_x_not_draw_order`、`tapping_overlapping_label_hot_zones_selects_nearest_center_not_draw_order` |
| 返工四 | 次刻度线宽 1dp、主刻度保持 2dp | 通过 | token `RulerMajorTickWidth=2dp`/`RulerMinorTickWidth=1dp`；`Q15RulerLayoutTest.ruler_tokens_and_source_lock_widths_ring_color_and_unified_circle_labels`；倍速 0.05 刻度空隙 2.16→3.16dp；0.05 吸附精度单测保持通过 |
| 返工五 | 删除副标题下 1dp 分隔线 | 通过 | `PlayerSheetHeaderSlots.showDivider=false`；`Q15RedesignPixelTest.timer_header_has_no_one_pixel_divider_light_and_dark` / `speed_header_has_no_one_pixel_divider_light_and_dark` 逐行扫描内容顶边 +56..84dp 均为 `surface`；头部高度减 1dp、内容上移 1dp（bounds-report） |
| 视觉红线 | 无衬底/描边/外框/端帽、无实心激活底块 | 通过 | 刻度区仅 `accentSoft` 已选区间 + 中性灰 2dp/1dp 刻度线与 accent 游标；圆形标签仅 1dp `textTertiary` 圆环与文字颜色表选中；截图逐张查看 |

## 5. 相对边界实测摘要（400dp 宽，返工后）

- 睡眠定时：标题右缘 281.5 → 状态左缘 289.5（8.0）；状态右缘 332.0 = 关闭按钮热区左缘 332.0；刻度尺 20.0–380.0（宽 360.0、高 48.0），顶边 135.5（分隔线删除后较返工前上移 1.0）；标签行 87.5–135.5，中心 x：44/83/122/161/200/278/356；开关行文字右缘（说明 189.0）→ 开关热区左缘 332.0（143.0）。
- 倍速：标题右缘 291.0 → 当前值左缘 299.0（8.0）；当前值右缘 332.0 = 关闭按钮热区左缘 332.0；刻度尺 20.0–380.0，顶边 127.5；标签行 79.5–127.5，中心 x：65.0/106.5/148.0/189.5/231.0/273.0/314.5/356.0（中心距 41.5–42.0）。
- 详见 `bounds-report.md`。

## 6. 单测名称

- `ui.components.AppRulerTest`（12）：`drag_snaps_to_integer_minute_and_commits_on_release`、`tapping_major_tick_label_jumps_value_and_commits`、`haptic_strength_is_strong_on_multiples_of_five_and_light_otherwise`、`semantics_expose_current_value_step_and_set_progress_action`、`haptic_tier_pure_rules_cover_light_strong_and_release`、`every_minute_from_one_to_hundred_twenty_is_reachable_exactly`、`speed_range_keeps_existing_bounds_and_five_hundredths_step`、`position_mapping_matches_inset_and_clamps_edges`、`nearest_major_tick_uses_pointer_x_not_draw_order`、`tapping_overlapping_label_hot_zones_selects_nearest_center_not_draw_order`、`raw_display_value_is_not_snapped_for_cursor_or_semantics`、`selected_range_starts_at_tick_origin_for_non_zero_values`。
- `ui.player.PlayerSleepTimerSheetTest`（8）：`off_state_shows_off_status_and_ruler_at_zero`、`active_timer_shows_live_countdown_from_shared_source`、`major_tick_labels_are_clickable_buttons_and_jump_value`、`drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control`、`timer_ruler_uses_strong_haptic_on_multiples_of_five_and_light_otherwise`、`accessibility_set_progress_selects_exact_minutes`、`end_of_current_switch_row_toggles_and_shows_end_status`、`remaining_text_parses_to_remaining_minutes_without_snapping`。
- `ui.player.PlayerSpeedSheetTest`（5）：`ruler_drag_previews_snaps_to_five_hundredths_and_commits_on_release`、`major_tick_label_click_jumps_and_commits_including_reset_to_normal`、`haptics_are_strong_on_half_multiples_and_light_otherwise`、`speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range`、`speed_sheet_contains_only_ruler_speed_controls_and_entry_targets_speed_sheet`。
- `ui.player.Q15RulerLayoutTest`（5）：`ruler_tokens_and_source_lock_widths_ring_color_and_unified_circle_labels`、`timer_header_title_status_and_close_do_not_overlap`、`timer_major_tick_labels_keep_spacing_and_visual_gap`、`timer_end_of_current_row_text_does_not_overlap_switch`、`speed_header_and_major_labels_do_not_overlap`。
- `ui.screenshots.Q15RedesignPixelTest`（6）：`selected_range_left_edge_starts_at_tick_origin_light`、`selected_range_left_edge_starts_at_tick_origin_dark`、`label_ring_contrast_meets_three_to_one_light`、`label_ring_contrast_meets_three_to_one_dark`、`timer_header_has_no_one_pixel_divider_light_and_dark`、`speed_header_has_no_one_pixel_divider_light_and_dark`。
- `ui.theme.PaletteContrastTest` 新增：`ruler_label_ring_text_tertiary_meets_three_to_one_on_all_three_surfaces`。
- `domain.SleepTimerPolicyTest` 新增：`ruler_range_major_ticks_and_strong_steps_match_spec`、`ruler_minutes_mapping_covers_every_timer_option`。
- `domain.PlaybackSpeedPolicyTest` 新增：`rulerMajorSpeeds_are_half_step_labels_from_half_to_four`。
- 受影响既有单测更新：`ui.player.PlayerEleventhRoundStructureTest`、`ui.player.PlayerFifteenthRoundStructureTest`、`androidTest.ui.player.PlayerSheetsTest`。
- 截图证据：`ui.screenshots.Q15RedesignScreenshotTest`（20 张 q15_*）。

## 7. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本与 UX 静态审计、商店素材、版本一致性、3591 个 debug 单测、`lintDebug`）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（Q15 20 张 q15_*；重录 `player_speed_sheet*` 2 张；`Q12RedesignScreenshotTest` 22 张按 v0.11.52 版本号漂移重录，非本批功能改动）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（onewake_verify(AVD) - 15 / emulator-5564，Finished 138 tests，1 skipped，0 failed）。

## 8. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRuler.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRulerMath.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（刻度尺尺寸 token，主/次线宽拆分）
- `app/src/main/java/com/liyifan/oneframe/domain/SleepTimerPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/BrightnessTimerSheets.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSleepTimerActions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenActions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheets.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetsBinding.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetCommon.kt`（头部 1dp 分隔线可选）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetHeaderSlots.kt`（showDivider）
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
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignPixelTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheetTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerEleventhRoundStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerFifteenthRoundStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/domain/SleepTimerPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/theme/PaletteContrastTest.kt`
- `app/src/androidTest/java/com/liyifan/oneframe/ui/player/PlayerSheetsTest.kt`
- `app/build.gradle.kts`（注册 Q15RedesignScreenshotTest）
- `app/src/test/screenshots/q15_*.png`（新增 20 张）、`player_speed_sheet*`（重录 2 张）、`q12_*`（版本漂移重录 22 张）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/ui/components/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`、`app/src/test/java/com/liyifan/oneframe/domain/CLAUDE.md`

文档：
- `docs/design-system.md`（版本 3.37、AppRuler 组件规范与返工修正）
- `docs/feature-ledger.md`
- `docs/backlog/redesign-2026-12/17-feedback-2026-12-31-settings.md`（G-38 运行态游标说明、G-39 范围 0.25×–4.0× 回写、G-40 视觉补充）
- `docs/backlog/redesign-2026-12/q15-ruler-pickers-2026-12-31/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q15-ruler-pickers-2026-12-31/bounds-report.md`
