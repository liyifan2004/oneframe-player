---
meta:
  mode: P2b 批次交付说明与截图索引
  branch: redesign/p2b-consistency
  created: 2026-12-27
---

# P2b 一致性批次（UI 审计第二批下半）

来源：`docs/backlog/redesign-2026-12/10-ui-audit-2026-12-26.md` 的 U-05、U-06、U-13、U-14、U-15、U-22，外加 P2a 验收遗留四条非阻断观察。

截图目录（绝对路径）：
`/Users/liyifan/Projects/oneframe-player/docs/backlog/redesign-2026-12/p2b-consistency/screenshots/`

## 逐条说明

| 条目 | 改动 | 浅色 / 深色截图 |
|---|---|---|
| U-05 更新提示卡 | 横幅底色改 `surface`，进度条换新 `AppLinearProgress(fraction)` 整行轨道并按百分比填充，百分比在轨道下方；主操作改 `AppButton` Primary 强调实底；每态右上角加关闭图标（只收起横幅，不取消下载）；等待 Wi-Fi 两动作并排（横幅 FlowRow + 设置卡一行 Row，主操作为 Primary）；下载/等待仍保留「取消下载 / 取消自动下载」文字按钮 | `u05_update_banner_downloading_{light,dark}.png`、`u05_update_banner_ready_{light,dark}.png`、`u05_update_banner_waiting_{light,dark}.png`、`u05_update_card_waiting_{light,dark}.png` |
| U-06 底部下载进度线 | 改成导航栏上方的独立下载进度卡（`surfaceSunken` 卡 + 整行轨道 + 「正在下载 N%」文案），与导航栏选中胶囊留出间距，不再贴在导航分隔线上 | `u06_bottom_progress_downloading_{light,dark}.png`、`u06_bottom_progress_completed_{light,dark}.png` |
| U-13 收藏页 | 行副标题删除已由分组标题给出的位置路径，只保留进度徽标与标签 | `u13_favorites_{light,dark}.png` |
| U-14 导入页 | 「当前文件夹」卡标题由 `title` 22/600 降为 `heading` 17/600；未勾选复选框描边由 `borderControl` 改 `textTertiary`（对三级表面 ≥3:1）；复选框与标题行顶部对齐 | `u14_import_{light,dark}.png` |
| U-15 孤字孤词换行 | 隐藏页空态文案缩短为单行；标签撤销 Snackbar 数量与单位用不换行空格保护，断行为「移除」/「3 个媒体关联」；播放设置「保持音高」与「双击快进 / 快退」说明缩短为单行；关于页「导出设置」隐私说明缩短为单行 | `u15_hidden_empty_{light,dark}.png`、`u15_tag_undo_snackbar_{light,dark}.png`、`u15_player_settings_pitch_{light,dark}.png`、`u15_player_settings_gesture_{light,dark}.png`、`u15_about_privacy_{light,dark}.png` |
| U-22 关于页版本卡 | 拆成两块卡（版本更新 / 通知权限）；通知权限入口压成一行提示 + `textSecondary` 文字按钮，两块卡总高约 192dp（≤ 800dp 屏高四分之一） | `u22_about_update_cards_{light,dark}.png` |
| P2a 观察 ① | 全局提示（含隐藏页「撤销」）动作文字由 `accent` 改中性 `textSecondary` | `obs1_undo_neutral_hidden_{light,dark}.png`、`obs1_undo_neutral_tags_{light,dark}.png` |
| P2a 观察 ② | 目录网格卡 ⋮ 统一处理：视频与音频卡一律衬 `scrimSoft` 圆底 + `OverlayTextPrimary` 图标 | `obs2_folder_grid_more_{light,dark}.png` |
| P2a 观察 ③ | 列表页时长角标使用紧凑横向内边距、底部只让出进度条总高 + 2dp，贴在缩略图右下角，不再盖住中央类型图标 | `obs3_list_duration_badge_history_{light,dark}.png`、`obs3_list_duration_badge_favorites_{light,dark}.png` |
| P2a 观察 ④ | 收藏页与文件夹页顶栏的播放队列菜单（右端三点线图标）由强调色改中性 `textSecondary` | `obs4_topbar_queue_icon_{light,dark}.png` |

## 关于观察 ④「顶栏右端图标强调橙」的截图说明

- 收藏页 / 文件夹页顶栏最右端图标为播放队列菜单（`AppPlayQueueMenu` 的 QueueMusic），原属固定强调色，**不是筛选激活态**；本批已改为中性 `textSecondary`。见 `obs4_topbar_queue_icon_{light,dark}.png`（收藏页顶栏右端现为灰色）。
- 页面内仍保留的强调色属于**筛选 / 搜索激活态**，不是本次改色对象：
  - 收藏页筛选行的「全部 4」选中芯片为 `accentSoft` 底 + `accent` 描边（`obs4_topbar_queue_icon_*.png` 内可见）。
  - 文件夹页筛选入口 `FolderFilterToggle` 在有激活筛选时取 `accentSoft` 底 + `accent` 描边与强调色图标；搜索按钮仅在搜索展开时取 `accent`，收起态为中性。

## 验证

- `scripts/preflight.sh` 通过（含文档同构、设计采用度、UX 静态审计、单元测试与 lint）。
- `./gradlew :app:testReleaseUnitTest`、`./gradlew :app:verifyRoborazziDebug`、`./gradlew :app:connectedDebugAndroidTest`（medium_phone AVD，130 项）全部通过。
- 所有截图均为本分支基于最新 `main` 重录后的 Roborazzi golden 拷贝；浅深均为 w400dp、默认琥珀强调色、1.0× 字体。
