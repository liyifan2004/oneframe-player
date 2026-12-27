---
meta:
  mode: P3a 批次交付说明与截图索引
  branch: redesign/p3a-panels
  created: 2026-12-27
---

# P3a 面板结构与触控目标批次（UI 审计 U-16 – U-20）

来源：`docs/backlog/redesign-2026-12/10-ui-audit-2026-12-26.md` 的 U-16、U-17、U-18、U-19、U-20。

截图目录（绝对路径）：
`/Users/liyifan/Projects/oneframe-player/docs/backlog/redesign-2026-12/p3a-panels/screenshots/`

## 逐条说明

| 条目 | 改动 | 浅色 / 深色截图 |
|---|---|---|
| U-16 面板固定头部与关闭入口 | 新增共享 `PlayerSheetHeader`（标题 `title` + 可选副标题/行尾槽 + 48dp 触达 20dp `textTertiary` 关闭 ×，标题 `heading` 语义），播放设置、音轨与字幕、音量、定时停止、倍速、播放队列六个面板统一把头部固定在滚动区之外，滚动只作用于内容区；`PlayerSettingsSheetContent` 增加 `onClose` 并由 `PlayerSheetsBinding` 接 `closeSettingsSheet`，滚动到媒体信息区时「播放设置」标题与 × 仍固定可见；全部播放器面板内容最大高改为 90% 窗口高并预留 48dp 拖柄空间（`PlayerBottomSheetHost` 保留拖柄），音量行尾槽保留软件增益徽标、倍速行尾槽保留恢复 1.0× 按钮 | `u16_player_settings_{light,dark}.png`、`u16_player_settings_scrolled_{light,dark}.png`、`u16_media_info_{light,dark}.png` |
| U-17 队列面板横屏限宽、保留说明行与底边渐隐 | 横屏按 `AppPlayerLayout.queueSheetLandscapeMaxWidth`（400dp）限宽并靠右形成侧栏（宿主 `PlayerQueueSheetHost` 与截图舞台同源）；取消横屏把播放顺序标题与芯片合并一行，横竖屏统一按标题、单行芯片组、摘要说明行排列，说明行恒显示；列表区底部可继续滚动时叠 32dp `surface` 渐隐，消除末行被下沿硬切 | `u17_queue_landscape_{light,dark}.png`、`u17_queue_portrait_{light,dark}.png` |
| U-18 目录溢出行菜单右对齐、图标列统一与 48dp 行高 | `FolderMediaActionsMenu` 挂载到行尾 ⋮ 按钮同一 `Box`（列表行经 `FolderRowActions` 的 `menu` 槽，网格卡在封面右上角 ⋮ 按钮同 `Box`），菜单右对齐到 ⋮ 锚点；全部菜单项统一 20dp 前导图标列（Edit / Sell / History / Star·StarBorder / VisibilityOff / CheckBox / DeleteOutline）；`AppMenuItemHeight` 取 `AppComponentTokens.TouchTarget` 48dp，全部共享菜单同步生效 | `u18_folder_menu_{light,dark}.png` |
| U-19 队列拖动插入指示线与统一卡片语言 | 拖动排序时在目标槽位沿拖动方向上/下沿绘制 2dp `accent` 插入指示线（`QueueDragState.isDraggingDown`）；拖起卡片与「正在播放」行共用同一套 `accentSoft` 底 + `accent` 文字卡片语言，保持 1.04× 抬升并移除投影与 `DragShadowElevation` token | `u19_queue_drag_picked_up_{light,dark}.png`、`u19_queue_drag_dragging_{light,dark}.png`、`u19_queue_drag_dropped_{light,dark}.png` |
| U-20 倍速预设胶囊 48dp 与 4×2 均分网格 | `ChoiceChip` 新增可选 `selectedMark`（隐藏勾选线索）与 `minHeight`（预设档 48dp，不改动全局 36dp 芯片基线）；倍速常用档位改为 4 列等宽网格（`chunked(4)` + 等宽占位，两行、末格留空），选中只换描边/底色、无 ✓ 宽度变化 | `u20_speed_presets_{light,dark}.png` |

## 改动文件清单

生产代码：
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetCommon.kt`（新增共享固定头部 `PlayerSheetHeader`）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSettingsSheet.kt`（固定头部 + `onClose`）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheetsBinding.kt`（接线 `closeSettingsSheet`）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSheets.kt`（面板 90% 限高含拖柄预留、关闭回调接线）
- `app/src/main/java/com/liyifan/oneframe/ui/player/TrackSelectionSheet.kt`（固定头部）
- `app/src/main/java/com/liyifan/oneframe/ui/player/VolumeSheets.kt`（固定头部 + 软件增益行尾槽）
- `app/src/main/java/com/liyifan/oneframe/ui/player/BrightnessTimerSheets.kt`（固定头部 + 拆分 `SleepTimerOptionList`）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt`（固定头部 + 恢复按钮行尾槽 + 4×2 48dp 预设网格）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheet.kt`（共享头部、横竖屏统一说明行、底部渐隐、插入指示线、列表头迁入）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueSheetHost.kt`（横屏 400dp 靠右限宽）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueItemRow.kt`（拖起态统一 accent 卡片语言）
- `app/src/main/java/com/liyifan/oneframe/ui/player/QueueDragState.kt`（`isDraggingDown`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/ChoiceChip.kt`（`selectedMark` / `minHeight`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppDropdownMenu.kt`（菜单项最小高 48dp）
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaItemMenu.kt`（全项图标列统一）
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaItems.kt`、`FolderMediaGridTile.kt`（菜单锚定到 ⋮ 按钮同级 Box）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（新增 `AppPlayerLayout.queueSheetLandscapeMaxWidth`，移除 `DragShadowElevation`）

文档与门禁：
- `docs/design-system.md`（版本 3.16、组件规格与拍板/变更记录）
- `app/src/main/java/com/liyifan/oneframe/ui/{components,player,folder,theme}/CLAUDE.md`（L2 同步）
- `config/detekt/baseline.xml`（ChoiceChip 参数签名重键，条目数不增；删除已低于阈值的 SleepTimerSheetContent 旧条目）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/{PlayerSettingsScreenshotTest,QueueSheetScreenshotTest,PlaybackHistoryScreenshotTest}.kt`（截图舞台补拖柄/90% 限高/横屏限宽）
- `app/src/test/screenshots/*.png`（本分支基于最新 main 重录的 Roborazzi golden，共 40 张受影响基线）
- `docs/backlog/redesign-2026-12/p3a-panels/`（本说明与 20 张交付截图）

## 验证

- `scripts/preflight.sh` 通过（docs-gate、design-adoption-audit、UX 静态审计、`testDebugUnitTest` 3412 项、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest` 通过。
- `./gradlew :app:verifyRoborazziDebug` 通过（全部 golden 一致）。
- `./gradlew :app:connectedDebugAndroidTest` 通过（medium_phone AVD，130 项）。
- `:app:ktlintCheck`、`:app:detekt` 通过。
