---
meta:
  mode: P3b 批次交付说明与截图索引
  branch: redesign/p3b-suggestions
  created: 2026-12-27
---

# P3b 建议项与更新卡观察批次

来源：`docs/backlog/redesign-2026-12/10-ui-audit-2026-12-26.md` 的 U-24 – U-34，外加 P2b 四条非阻断观察与 P3a 五条非阻断观察。

截图目录（绝对路径）：
`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p3b-suggestions/docs/backlog/redesign-2026-12/p3b-suggestions/screenshots/`

## 逐条说明

| 条目 | 改动 | 浅色 / 深色截图 |
|---|---|---|
| U-24 播放记录详情 | 顶部卡只保留累计覆盖率单一结论（移除并置的「已看到结尾/未看到结尾」徽标 `CompletedBadge`）；会话卡播完状态与时间行按 `alignByBaseline` 基线对齐；清空该媒体播放记录改为中性 Ghost 文字按钮（无图标）并保留 AppConfirmSheet 二次确认 | `playback_history_detail_{light,dark}_w400dp.png`、`playback_history_clear_confirm_{light,dark}_w400dp.png` |
| U-25 队列空态 | 空队列隐藏「播放顺序」芯片区与切换说明，改为 `EmptyState` 图标 + 标题「当前队列为空」+ 引导说明（中英资源 `player_queue_empty_description`），底部留白收敛 | `queue_sheet_empty_{light,dark}_w400dp.png` |
| U-26 播放设置面板裁切 | 共享 `PlayerSheetHeader` 固定头部下方加内缩 20dp 的 `borderHairline` 分隔线，滚动区顶部叠 12dp surface 渐隐遮挡滚动残行 | `player_settings_sheet_scrolled_{light,dark}_w400dp.png` |
| U-27 队列当前行与时长 | 当前播放行保留行尾 × 槽位并禁用（`removeEnabled=false`），禁用 × 取 55% 透明度 `disabledIcon` 与启用态 `textSecondary` 可辨（单测断言两态颜色不同），点击无效；所有条目时长列统一中性 `textSecondary` | `queue_sheet_long_{light,dark}_w400dp.png` |
| U-28 设置页分割线与摘要 | 无横向内边距的设置卡（概览 / 关于 / 标签隐藏卡）分割线从文字起点内缩；概览摘要分隔符统一间隔号（外观 / 跟随系统 / 分类摘要），播放与手势摘要状态写全为「已开启 / 已关闭」并补全「后台播放」 | `settings_overview_{light,dark}_w400dp_font1.0.png`、`about_{light,dark}_w400dp.png` |
| U-29 大屏设置页限宽 | `AppSettingsLayout.contentMaxWidth`（640dp）用于设置页 LazyColumn 与概览预览，大屏单列居中；w600 保持占满可用宽度，w840 居中限宽 | `settings_overview_{light,dark}_w600dp_font1.0.png`、`settings_overview_{light,dark}_w840dp_font1.0.png` |
| U-30 顶栏图标与更多点径 | `ArrowBack` / `ArrowForward` 按 24dp 光学网格扩至 18 单位占位，`MoreVert` 改为三个 4dp 实心圆点（仍统一 24dp 视口）；删除图标保持语义 `danger` 并在 `03-visual-rules.md` 写明破坏性语义色豁免 | `hidden_{light,dark}_w400dp.png`、`favorites_{light,dark}_w400dp.png`、`playback_history_entry_folder_menu_{light,dark}_w400dp.png` |
| U-31 设置容器语言统一 | 设置概览分组标题迁入 `SettingsCard` 内（与外观等次级设置页卡内标题一致），预览同步；外观页保持卡内标题 | `settings_appearance_{light,dark}_amber_w400dp.png`、`settings_overview_{light,dark}_w400dp_font1.0.png` |
| U-32 音轨字幕选中行 | 选中行文字保持 `textPrimary` 前景色，仅行尾对勾取 `accent` | `track_selection_linked_subtitle_w400dp_font1.0.png`、`track_selection_linked_subtitle_dark_w400dp_font1.0.png` |
| U-33 关于页品牌图标 | 关于页品牌标记保持强调色实底（Canvas App 图标），在 `03-visual-rules.md` 写明品牌图标豁免 | `about_{light,dark}_w400dp.png` |
| U-34 杂项对齐 | 隐藏页顶栏（16dp 水平内边距 + 零内容内边距文字按钮）、搜索框、列表行与分隔线右边缘统一对齐 16dp 栅格；自然排序夹具标题去 `.mp4` 扩展名（与真实扫描一致）；排序菜单文字左右内边距对称（右侧取 `MenuItemLeadingSlotEndPadding` 44dp）；收藏页顶栏队列触发器改 `PlaylistPlay` 与排序箭头语义区分；收藏页标签筛选独占首行，与历史页一致 | `hidden_{light,dark}_w400dp.png`、`natural_sort_results_{light,dark}_w400dp.png`、`natural_sort_menu_{light,dark}_w400dp.png`、`favorites_{light,dark}_w400dp.png`、`history_{light,dark}_w400dp.png` |
| P2b 观察一 顶部更新横幅边界 | `UpdateBannerCard` 增加 1dp `borderHairline` 边界，与底部卡一致 | `update_banner_downloading_{light,dark}_w400dp.png` |
| P2b 观察二与三 底部下载进度卡对比度 | 新增逆向表面 token `updateBottomCardSurface` / `updateBottomCardContent` / `updateBottomCardTrack`（浅色深墨卡、深色与纯黑暖白卡）与 `AppInverseLinearProgress`；浅深三模式 × 三强调色下卡底对页面底、未填充轨道对卡底、已播强调色对轨道均 ≥3:1，内容对卡底 ≥4.5:1，并写入增强断言 | `update_bottom_progress_downloading_{light,dark}_w400dp.png` |
| P2b 观察四 文档路径 | `p2b-consistency/README.md` 截图绝对路径补全 `.claude/worktrees/p2b-consistency/` 段 | 文档改动 |
| P3a 观察一 固定头部裁切 | 同 U-26，共享 `PlayerSheetHeader` 下方 hairline 分隔线对播放设置、音轨字幕、音量、定时、倍速、队列等固定头部面板统一生效 | `player_settings_sheet_scrolled_{light,dark}_w400dp.png` |
| P3a 观察二 队列插入指示线 | 拖动偏移为 0（仅拿起）时不绘制插入线；拖动中指示线经 `graphicsLayer scaleX` 跟随卡片 1.04 抬升宽度 | `queue_drag_picked_up_{light,dark}_w400dp.png`、`queue_drag_dragging_{light,dark}_w400dp.png` |
| P3a 观察三 面板底部圆角缺口 | 新增共享 `AppSheetShape`（仅顶部 24dp 圆角），`PlayerBottomSheetHost`、`QueueSheetHost`、`AppBottomSheet`、设计系统预览与截图舞台/真实宿主统一使用，底边贴合屏幕底不再露角 | `player_settings_sheet_{light,dark}_w400dp.png`、`queue_sheet_real_host_{light,dark}_w400dp.png` |
| P3a 观察四 真实宿主 golden | `QueueSheetScreenshotTest` 新增 `capture_real_queue_sheet_host_light_and_dark`，以真实 `PlayerQueueSheetHost`（真实 `ModalBottomSheet` 窗口）渲染浅深 golden 基线确认与舞台形状一致 | `queue_sheet_real_host_{light,dark}_w400dp.png` |
| P3a 观察五 竖屏长队列渐隐证据 | `QueueSheetScreenshotTest` 新增 `capture_queue_long_scrolled_fade_evidence`，滚动到第 17 集位于底部 32dp 渐隐带内且可辨渐隐 | `queue_sheet_long_scrolled_{light,dark}_w400dp.png` |

## 改动文件清单

生产代码：
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（新增 `AppSheetShape`、`AppSettingsLayout.contentMaxWidth` 640dp、`AppSettingsLayout.dividerInsetWithLeadingIcon` 56dp、`AppComponentTokens.MenuItemLeadingSlotEndPadding` 44dp）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Spacing.kt`（`AppSize.ScrollHintTopFadeHeight` 12dp）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`（新增底部下载进度卡逆向表面三级 token 与 `disabledIcon`）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/AppIcons.kt`（`ArrowBack`/`ArrowForward` 18 单位光学占位、`MoreVert` 4dp 点径）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/DesignSystemPreviews.kt`（弹层预览使用 `AppSheetShape`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppBottomSheet.kt`（复用 `AppSheetShape`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppLinearProgress.kt`（抽出私有绘制内核，新增 `AppInverseLinearProgress`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppSortMenu.kt`（菜单项左右内边距对称）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppTextButton.kt`（可选 `minWidth`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppTopBar.kt`（可选 `horizontalPadding`）
- `app/src/main/java/com/liyifan/oneframe/ui/playbackhistory/PlaybackHistoryScreen.kt`、`PlaybackHistorySessionCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheet.kt`、`QueueItemRow.kt`、`QueueSheetHost.kt`、`PlayerSheets.kt`、`PlayerSheetCommon.kt`、`PlayerSettingsSheet.kt`、`TrackSelectionSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsOverviewPage.kt`、`SettingsOverviewContent.kt`、`SettingsScreen.kt`、`SettingsComponents.kt`、`SettingsAboutPage.kt`、`SettingsLibraryPage.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/favorites/FavoritesComponents.kt`、`FavoritesScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/hidden/HiddenMediaScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/update/UpdatePrompt.kt`
- `app/src/main/res/values/strings_player.xml`、`values-en/strings_player.xml`（队列空态引导）
- `app/src/main/res/values/strings_settings.xml`、`values-en/strings_settings.xml`（摘要分隔符与全状态文案）

测试与门禁：
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/QueueSheetScreenshotTest.kt`（长队列渐隐证据、真实宿主 golden）
- `app/src/test/java/com/liyifan/oneframe/ui/player/QueueItemRowRemoveTintTest.kt`（禁用态与启用态 × 颜色不同单测）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/GoldenScreenshotTest.kt`（音轨字幕弹层深色两态）、`NaturalSortScreenshotTest.kt`（标题去扩展名）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/PlayerSettingsScreenshotTest.kt`、`PlaybackHistoryScreenshotTest.kt`（舞台 `AppSheetShape`、清空二次确认弹层浅深 2 张）
- `app/src/test/java/com/liyifan/oneframe/ui/update/UpdatePromptProgressContrastTest.kt`（底部卡四组对比阈值提高）
- `app/src/test/java/com/liyifan/oneframe/ui/settings/AppLanguageSettingsTest.kt`、`SettingsRound14GateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/theme/DesignSystemGateTest.kt`、`app/src/test/java/com/liyifan/oneframe/ui/favorites/FavoritesUxRegressionTest.kt`
- `app/src/androidTest/java/com/liyifan/oneframe/ui/player/PlayerSheetsTest.kt`（当前行 × 改为存在且禁用）
- `config/detekt/baseline.xml`（`AppTextButton` / `AppTopBar` / `QueueItemRow` 旧条目签名重键，条目数不增）
- `app/src/test/screenshots/*.png`（基于最新 main 重录的受影响 golden；新增 6 张队列与音轨字幕深色基线）

文档：
- `docs/design-system.md`（版本 3.17 与变更记录）
- `docs/backlog/redesign-2026-12/03-visual-rules.md`（破坏性语义色与品牌图标豁免、24dp 光学网格说明）
- `docs/backlog/redesign-2026-12/p2b-consistency/README.md`（截图绝对路径补全 worktree 段）
- 相关模块与测试目录 `CLAUDE.md`（L2 同步）与修改文件 L3 文件头
- `docs/backlog/redesign-2026-12/p3b-suggestions/`（本说明与 48 张交付截图）

## 验证

- `scripts/preflight.sh` 通过（docs-gate、design-adoption-audit、UX 静态审计、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest` 通过。
- `./gradlew :app:verifyRoborazziDebug` 通过（全部 golden 一致）。
- `./gradlew :app:ktlintCheck :app:detekt` 通过。
- `./gradlew :app:connectedDebugAndroidTest` 通过（medium_phone AVD，130 项）。
