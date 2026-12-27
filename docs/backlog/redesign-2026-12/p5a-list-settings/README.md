---
meta:
  mode: P5a 列表与设置收尾批次交付说明与截图索引
  branch: redesign/p5a-list-settings
  created: 2026-12-28
---

# P5a 列表与设置收尾批次

来源：P3b 复验与历年看图验收累积的列表与设置余项。范围覆盖 8 条：已拍板待办（标签删除与隐藏页「全部恢复」走撤销）、队列空态入口、队列拖动态单强调焦点、大屏 w840 顶栏随内容列居中、关于页隐私说明卡内标题、顶部更新横幅边界对比、底部下载卡多强调色对比断言、P3b README 证据错配修正。

截图目录（绝对路径）：
`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/`

## 逐条说明

| 条目 | 改动与结论 | 浅色 / 深色截图（绝对路径） |
|---|---|---|
| 已拍板待办：标签删除与隐藏页「全部恢复」走 snackbar 撤销 | **main 已落地，本批复验无代码改动**：`21693619`（B4，PR #51）已将 `TagsViewModel.deleteTag` 改为 `repository.tags.deleteTagReversible`、`HiddenMediaViewModel.unhideAll` 改为 `repository.setHiddenBatchReversible`，页面删除按钮与「全部恢复」按钮均直接执行并由 `data.undo` 基座经全局 `AppNoticeHost` 发出带「撤销」的提示，无确认框（`TagsScreenStructureTest`、`TagsComponentsTest`、`TagsUndoRestartTest`、`HiddenMediaUndoTest`、`HiddenUndoRestartTest` 全部通过）。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/tags_delete_undo_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/tags_delete_undo_dark_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/hidden_unhide_all_undo_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/hidden_unhide_all_undo_dark_w400dp.png`（现有 golden 基线） |
| 队列空态补「去媒体库」入口 | `QueueSheetEmptyBlock` 在 `EmptyState` 的 `action` 槽新增 `AppButton(AppButtonVariant.Primary)`「去媒体库」（中英资源 `player_queue_empty_go_library`）；`QueueSheetContent` 新增 `onGoToLibrary` 回调，经 `QueueSheetHostNavigation` 透传 `PlayerQueueSheetHost`：点击后先播退场动画，再回调 `onQueueDismiss` 与 `onGoToLibrary`；`PlayerSheetsBinding` 透传，`PlayerScreen` 将 `onGoToLibrary` 接到 `actions.onBack()`（落盘、停播并退出播放页回媒体库）。新增 `QueueSheetInteractionTest.empty_queue_go_to_library_action_invokes_callback`。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_sheet_empty_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_sheet_empty_dark_w400dp.png` |
| 队列拖动态一屏双强调焦点 | `QueueItemRow` 新增纯规则 `resolveQueueItemHighlight / resolveQueueItemBackground / resolveQueueItemTitleColor`：当前播放行（含正在播放项被拖动）独占 `accentSoft` 底 + `accent` 标题；非当前拖动抬升行改中性 `surfaceSunken` 抬升底 + `textPrimary` 标题；普通行透明。同屏只保留一个强调焦点。新增 `QueueItemRowHighlightTest`（3 模式 × 3 强调色纯规则 + 源码门禁）。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_drag_picked_up_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_drag_picked_up_dark_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_drag_dragging_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/queue_drag_dragging_dark_w400dp.png` |
| 大屏 w840dp 顶栏随 640dp 内容列居中 | `AppTopBar` 新增可选 `contentMaxWidth: Dp? = null`，非空时标题行（返回箭头、标题与操作槽）按该宽度限宽并在页面水平居中，背景仍铺满全宽；`SettingsScreen` 与 `SettingsOverviewPreviewFrame` 传 `AppSettingsLayout.contentMaxWidth`（640dp），与设置列表内容列左右对齐。窄屏（w400/w600）宽度小于 640dp 布局不变。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/settings_overview_w840dp_font1.0.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/settings_overview_dark_w840dp_font1.0.png` |
| 关于页「隐私说明」改为卡内标题 | 移除页面级 `privacy-header` `SectionHeader` item；隐私说明收入 `AppCardContainer`（`surface` 卡、16dp 内边距、`radiusCard`），卡内以 `AppTextStyles.heading` + `heading` 语义的「隐私说明」作卡内标题，下接「本机数据 / 网络与追踪」两组 `PrivacyGroup`，与设置总览页与外观页的卡内标题容器语言一致。同步更新 `AboutContentTypeGateTest`（新增卡内标题源码门禁并补齐五个关键 item 断言）。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/about_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/about_dark_w400dp.png` |
| 顶部更新横幅卡边界对比偏弱 | 新增派生 token `AppDesignPalette.updateBannerBorder`（`borderHairline` 叠 `textPrimary` 4 成，浅色 `#93918D`、深色 `#888682`、纯黑 `#767674`），三模式对页面底分别为 3.04 / 4.79 / 4.61:1、对卡底 3.15 / 4.31 / 4.35:1，`UpdateBannerCard` 边界改用它；不改全局 `borderHairline`（保持拍板 §17 第 11 条 `borderControl` 与 `borderHairline` 同值）。在 `UpdatePromptProgressContrastTest` 新增横幅边界断言（3 模式 × 3 强调色对页面底与卡底均 ≥ 3:1）。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/update_banner_downloading_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/update_banner_downloading_dark_w400dp.png` |
| 底部下载卡多强调色与纯黑主题对比断言 | **main 已满足，本批复验无阈值/配色改动**：`8dec105e`（P3b，PR #66）已在 `UpdatePromptProgressContrastTest.bottom_progress_card_separates_track_from_surface_and_fill_from_track` 遍历 `LIGHT / DARK / BLACK × AppAccentId.entries（AMBER / MOSS / BERRY）`，已播强调色对轨道阈值 `>= 3.0`，任一强调色跌破即失败；实测最小值为 `BLACK/BERRY 3.22`（LIGHT amber 3.45、DARK amber 3.27，与题述一致），全部组合均通过。本批在同一测试文件追加横幅边界断言并复验通过。 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/update_bottom_progress_downloading_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/update_bottom_progress_downloading_dark_w400dp.png`（现有 golden 基线） |
| P3b README U-30 证据错配修正 | `docs/backlog/redesign-2026-12/p3b-suggestions/README.md` 的 U-30 行删除 `hidden_{light,dark}_w400dp.png` 引用（隐藏页顶栏右侧是「全部恢复」文字按钮，无 ⋮ 图标），保留真实含 ⋮ 图标的 `favorites_{light,dark}_w400dp.png`（行尾更多菜单）与 `playback_history_entry_folder_menu_{light,dark}_w400dp.png` 作为证据；`hidden_*` 仅保留在 U-34 对齐行。 | 文档改动，无新截图 |

说明：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p5a-list-settings/docs/backlog/redesign-2026-12/p5a-list-settings/screenshots/` 表示与同格首个绝对路径相同的前缀目录。

## 改动文件清单

生产代码：
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppTopBar.kt`（新增可选 `contentMaxWidth`，标题行居中限宽）
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsScreen.kt`、`SettingsOverviewContent.kt`（顶栏传 `AppSettingsLayout.contentMaxWidth`）
- `app/src/main/java/com/liyifan/oneframe/ui/about/AboutScreen.kt`（隐私说明收入 `AppCardContainer` 卡内标题）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`（新增派生 token `updateBannerBorder`）
- `app/src/main/java/com/liyifan/oneframe/ui/update/UpdatePrompt.kt`（`UpdateBannerCard` 边界改用 `updateBannerBorder`）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheet.kt`（空态「去媒体库」`AppButton(primary)` 与 `onGoToLibrary` 参数）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheetHost.kt`（`QueueSheetHostNavigation` 透传选择与去媒体库，退场动画后回调）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueItemRow.kt`（当前播放行强调 / 拖动抬升行中性，纯规则函数）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetsBinding.kt`（`PlayerSheetsCallbacks.onGoToLibrary` 透传）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreen.kt`（`onGoToLibrary` 接 `actions.onBack()`）
- `app/src/main/res/values/strings_player.xml`、`app/src/main/res/values-en/strings_player.xml`（`player_queue_empty_go_library`）
- 相关模块 L2 `CLAUDE.md` 与修改文件 L3 文件头同步

测试与门禁：
- `app/src/test/java/com/liyifan/oneframe/ui/player/QueueItemRowHighlightTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/QueueSheetInteractionTest.kt`（新增空队列「去媒体库」回调用例）
- `app/src/test/java/com/liyifan/oneframe/ui/update/UpdatePromptProgressContrastTest.kt`（新增顶部横幅边界三模式 × 三强调色断言）
- `app/src/test/java/com/liyifan/oneframe/ui/about/AboutContentTypeGateTest.kt`（五个关键 item 断言 + 隐私卡内标题源码门禁）
- `config/detekt/baseline.xml`（`AppTopBar` / `PlayerSheetsCallbacks` / `PlayerQueueSheetHost` / `QueueSheetContent` 两重载的参数列表与长方法旧条目签名重键，条目总数不增）
- `app/src/test/screenshots/` 基于最新 `main`（`7d142350`，PR 前 rebase 到 `origin/main` `7473ca0e` 仅文档提交）重录受影响 golden：`about_{light,dark}_w400dp.png`、`queue_drag_{picked_up,dragging}_{light,dark}_w400dp.png`、`queue_sheet_empty_{light,dark}_w400dp.png`、`queue_sheet_empty_{light,dark}_w800dp_land.png`、`settings_overview_{dark,light}_w840dp_font{1.0,1.5}.png`、`update_banner_{downloading,ready,waiting_wifi}_{light,dark}_w400dp.png`、`update_bottom_progress_completed_{light,dark}_w400dp.png`、`update_cancel_copy_{auto,manual}_{light,dark}_w400dp.png`；未改动或重录任何播放器 chrome 基线。

文档：
- `docs/design-system.md`（版本 3.19、§1.3 派生 token `updateBannerBorder`、§13 `AppTopBar`、§17 第 17 条、§18 3.19 变更记录）
- `docs/backlog/redesign-2026-12/p3b-suggestions/README.md`（U-30 证据修正）
- `docs/backlog/redesign-2026-12/p5a-list-settings/`（本说明与 18 张交付截图）

## 验证

- `scripts/preflight.sh` 通过（docs-gate、design-adoption-audit、UX 静态审计与单测自测、`testDebugUnitTest` 3419 项、`lintDebug`）。
- `./gradlew :app:detekt :app:ktlintCheck` 通过。
- `./gradlew :app:testReleaseUnitTest` 通过。
- `./gradlew :app:verifyRoborazziDebug` 通过（全部 golden 一致）。
- `./gradlew :app:connectedDebugAndroidTest` 通过（medium_phone AVD，130 项，0 失败）。
