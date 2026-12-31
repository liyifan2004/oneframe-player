---
meta:
  mode: Q14 播放队列总时长批次（G-37）交付说明
  branch: redesign/q14-queue-duration
  created: 2026-12-31
---

# Q14 播放队列总时长批次交付说明

依据：`docs/backlog/redesign-2026-12/16-feedback-2026-12-31.md`（G-37 与判据）与 `13-feedback-2026-12-28.md` 第 0 节纪律。只改播放队列面板顶部信息行与头部组件插槽，不改其它屏。

## 1. 根因与修法

- **数据与数值（覆盖当前队列全部条目）**
  1. 新增 `domain/QueueDurationPolicy.kt`：`QueueDurationSummary(totalKnownMs, knownCount, unknownCount)` 及派生展示值 `itemCount/hasItems/totalSeconds/showsHours/hours/minutes/seconds`；`summarize(durationsMs)` 遍历全部传入时长，正时长累加求和（饱和防溢出），非正时长（0 或负值）计为未知数量。
  2. `QueueSheetContent` 通过 `queueDurationRowTrailing(items)` 对参数 `items` 全部条目调用 `QueueDurationPolicy.summarize`，并用 `remember(items)` 绑定队列列表状态；队列增删或替换后立即重算刷新，不依赖 `LazyColumn` 已渲染行，不只在 UI 层临时累加。
  3. 格式由界面资源模板输出（中英齐全）：`player_queue_total_duration_hours_format`「总时长 %1$d 小时 %2$d 分」/ `player_queue_total_duration_minutes_format`「总时长 %1$d 分 %2$d 秒」/ `plurals.player_queue_total_duration_unknown_format`「另有 %1$d 项时长未知」。总和 ≥ 1 小时走小时格式（分取余、秒截断），不足 1 小时走分秒格式；毫秒不足整秒向下截断；空队列（`hasItems == false`）不显示总时长与未知标注；存在未知时长条目时按已知项求和并在说明行标注「另有 N 项时长未知」。
- **位置（复用现有信息行，不新增行、不增加顶部高度）**
  1. `PlayerSheetCommon.kt` 的 `PlayerSheetHeader` 与 `PlayerSheetCompactHeader` 通过 `PlayerSheetHeaderSlots` / `PlayerSheetRowTrailing`（新增 `PlayerSheetHeaderSlots.kt`）挂载标题行尾 `title` 与说明行尾 `subtitle` 插槽；有插槽时该行以 `weight(1f)` 留给主文本，行尾固定显示附加信息并保持单行，不新增任何行、不引入衬底/描边/外框。
  2. 竖屏 `PlayerSheetHeader`：标题行「播放队列」行尾显示总时长（`label` 字阶 `textSecondary`），说明行「同文件夹同类型 · 共 N 个」行尾在存在未知时长条目时显示「另有 N 项时长未知」（`caption` 字阶 `textTertiary`）；两行原有高度与间距不变，空队列两插槽均为空、头部与 v0.11.48 完全一致。
  3. 横屏 `PlayerSheetCompactHeader`（仅队列面板使用）：改为标题行与说明行上下紧贴，常规字号（`fontScale ≤ 1f`）约束在 48dp 与右侧关闭按钮同高，头部总高仍为 57dp（与 v0.11.48 实测一致）；大字号自然增高保证可读。行尾插槽分别承载总时长与未知标注，400dp 侧栏下不与标题、说明或关闭按钮重叠。
  4. 头部挂载 `QUEUE_SHEET_HEADER_TEST_TAG` 供 Compose 高度回归测试直接测量。

## 2. 验收截图（绝对路径）

G-37 空队列（不显示总时长 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_empty_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_empty_dark_w400dp.png`

G-37 单项（总时长 42 分 15 秒 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_single_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_single_dark_w400dp.png`

G-37 多项（总时长 3 小时 42 分 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_multiple_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_multiple_dark_w400dp.png`

G-37 含未知时长（总时长 50 分 0 秒 + 另有 2 项时长未知 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_unknown_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_unknown_dark_w400dp.png`

补充：400dp 横屏侧栏（多项 / 含未知时长 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_landscape_multiple_light_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_landscape_multiple_dark_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_landscape_unknown_light_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q14-queue-duration/app/src/test/screenshots/q14_g37_landscape_unknown_dark_w800dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q14RedesignScreenshotTest.kt`（Roborazzi record/verify，q14_g37_* 共 12 张）。

## 3. 面板顶部高度前后实测（xhdpi，2px = 1dp）

由同一 `QueueStage` 截图逐行像素扫描（面板顶边、48dp 拖柄区、头部 hairline 分隔线）：
- 竖屏 `w400dp`：v0.11.48 基线（`q2_g11_portrait_light_w400dp.png`）面板内容顶边 659px → hairline 下沿 788px，头部高 **129px（64.5dp）**；Q14 后（`q14_g37_multiple_light_w400dp.png` 等全部 4 态）内容顶边 771px → hairline 下沿 900px，头部高 **129px（64.5dp）**；含拖柄的面板顶边至 hairline 下沿均为 **225px**。**增量 0px**。
- 横屏 400dp 侧栏 `w800dp`：v0.11.48 基线（`q2_g11_landscape_light_w800dp.png`）内容顶边 176px → hairline 下沿 290px，头部高 **114px（57dp）**；Q14 后（`q14_g37_landscape_multiple_light_w800dp.png`、`q14_g37_landscape_unknown_light_w800dp.png`）内容顶边 176px → hairline 下沿 290px，头部高 **114px（57dp）**；含拖柄的面板顶边至 hairline 下沿均为 **210px**。**增量 0px**。

相对边界实测见 `bounds-report.md`。

## 4. 单测与结构验证

- `domain.QueueDurationPolicyTest`（9 用例）：`empty_queue_has_no_items`、`single_item_total_equals_item_duration`、`multiple_items_sum_all_durations`、`long_queue_sums_every_item_beyond_visible_rows`、`over_one_hour_formats_hours_and_minutes`、`boundary_below_and_at_one_hour`、`unknown_durations_sum_known_items_and_count_unknown`、`all_unknown_items_still_have_items_with_zero_known_total`、`sub_second_remainders_are_truncated`。
- `ui.player.Q14QueueDurationTest`（12 用例）：`empty_queue_hides_total_duration`、`single_item_total_equals_item_duration`、`multiple_items_total_is_sum_of_all_items`、`over_one_hour_total_uses_hours_and_minutes`、`unknown_duration_items_sum_known_items_and_show_count`、`all_unknown_duration_items_still_show_zero_total_and_count`、`total_covers_all_queue_items_not_only_visible_rows`、`total_refreshes_immediately_when_queue_items_change`、`portrait_total_and_unknown_labels_do_not_overlap_neighbors`、`landscape_sidebar_labels_do_not_overlap_neighbors`、`header_height_with_duration_matches_v01148_baseline`、`landscape_header_height_with_duration_matches_v01148_baseline`。
- 受影响既有 golden 按最新 main 重录：`QueueSheetScreenshotTest`、`Q2QueueScreenshotTest`（队列头部新增总时长与横屏紧凑头部）；另按最新 main 版本号重录 `Q12RedesignScreenshotTest` 22 张（v0.11.50→v0.11.51 版本文案漂移，非本批功能改动）。其余既有断言与基线阈值未放宽。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（q10_api34 AVD / emulator-5554：Finished 138 tests，1 skipped 既有用例，0 failed）。

## 6. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/domain/QueueDurationPolicy.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetHeaderSlots.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetCommon.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt`（头部 trailing 改走 slots）
- `app/src/main/java/com/liyifan/oneframe/ui/player/VolumeSheets.kt`（头部 trailing 改走 slots）
- `app/src/main/res/values/strings_player.xml`
- `app/src/main/res/values-en/strings_player.xml`
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`

测试与基线：
- `app/src/test/java/com/liyifan/oneframe/domain/QueueDurationPolicyTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q14QueueDurationTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q14RedesignScreenshotTest.kt`（新增）
- `app/build.gradle.kts`（注册 Q14RedesignScreenshotTest）
- `app/src/test/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/test/screenshots/q14_g37_*.png`（新增 12 张）
- `app/src/test/screenshots/queue_sheet_*` / `queue_drag_*` / `q2_*`（受影响 golden 重录）
- `app/src/test/screenshots/q12_*`（最新 main 版本号漂移重录 22 张）

文档：
- `docs/design-system.md`（版本 3.36 与队列总时长规范）
- `docs/backlog/redesign-2026-12/q14-queue-duration-2026-12-31/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q14-queue-duration-2026-12-31/bounds-report.md`
