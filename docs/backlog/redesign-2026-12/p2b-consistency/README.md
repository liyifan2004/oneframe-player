---
meta:
  mode: P2b 批次交付说明与截图索引
  branch: redesign/p2b-consistency
  created: 2026-12-27
---

# P2b 一致性批次（UI 审计第二批下半）

来源：`docs/backlog/redesign-2026-12/10-ui-audit-2026-12-26.md` 的 U-05、U-06、U-13、U-14、U-15、U-22，外加 P2a 验收遗留四条非阻断观察。

截图目录（绝对路径）：
`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/p2b-consistency/docs/backlog/redesign-2026-12/p2b-consistency/screenshots/`

## 逐条说明

| 条目 | 改动 | 浅色 / 深色截图 |
|---|---|---|
| U-05 更新提示卡 | 横幅底色改 `surface`，进度条换新 `AppLinearProgress(fraction)` 整行轨道并按百分比填充；下载态已下载百分比与「取消下载 / 取消自动下载」同行分居左右（消除右重左空并压低卡高）；主操作改 `AppButton` Primary 强调实底；每态右上角加关闭图标（只收起横幅，不取消下载）；等待 Wi-Fi 两动作并排（横幅 FlowRow + 设置卡一行 Row，主操作为 Primary） | `u05_update_banner_downloading_{light,dark}.png`、`u05_update_banner_ready_{light,dark}.png`、`u05_update_banner_waiting_{light,dark}.png`、`u05_update_card_waiting_{light,dark}.png` |
| U-06 底部下载进度线 | 改成导航栏上方的独立下载进度卡（`surface` 卡底 + `borderHairline` 边界 + 整行轨道（`surfaceSunken` 未播轨道 / `accent` 已播段）+ 「正在下载 N%」文案），与导航栏选中胶囊留出间距；下载完成或取消后底部卡按设计消失，改由顶部就绪横幅 / 设置卡承载（见下方「U-06 完成态说明」） | `u06_bottom_progress_downloading_{light,dark}.png`、`u06_bottom_progress_completed_{light,dark}.png` |
| U-13 收藏页 | 行副标题删除已由分组标题给出的位置路径，只保留进度徽标与标签 | `u13_favorites_{light,dark}.png` |
| U-14 导入页 | 「当前文件夹」卡标题由 `title` 22/600 降为 `item` 15/500（低于页面标题与区块标题 `heading` 17/600）；未勾选复选框描边由 `borderControl` 改 `textTertiary`（对三级表面 ≥3:1）；复选框与标题行顶部对齐 | `u14_import_{light,dark}.png` |
| U-15 孤字孤词换行 | 隐藏页空态文案缩短为单行；标签撤销 Snackbar 数量与单位用不换行空格保护，断行为「移除」/「3 个媒体关联」；播放设置「保持音高」与「双击快进 / 快退」说明缩短为单行；关于页「导出设置」隐私说明缩短为单行 | `u15_hidden_empty_{light,dark}.png`、`u15_tag_undo_snackbar_{light,dark}.png`、`u15_player_settings_pitch_{light,dark}.png`、`u15_player_settings_gesture_{light,dark}.png`、`u15_about_privacy_{light,dark}.png` |
| U-22 关于页版本卡 | 拆成两块卡（版本更新 / 通知权限）；通知权限入口压成一行提示 + `textSecondary` 文字按钮；两卡间距 12dp，总高约 197.5dp（≤ 800dp 屏高四分之一） | `u22_about_update_cards_{light,dark}.png` |
| P2a 观察 ① | 全局提示（含隐藏页「撤销」）动作文字由 `accent` 改中性 `textPrimary`（与正文同色系但更高前景层级，避免读成禁用态） | `obs1_undo_neutral_hidden_{light,dark}.png`、`obs1_undo_neutral_tags_{light,dark}.png` |
| P2a 观察 ② | 目录网格卡 ⋮ 统一处理：视频与音频卡一律衬 `scrim`（60% 黑）圆底 + `OverlayTextPrimary` 图标，白点对浅色封面 ≥5:1 | `obs2_folder_grid_more_{light,dark}.png` |
| P2a 观察 ③ | 列表页缩略图占位类型图标改 `CenterStart` 左对齐（24dp 图标 + 8dp 横向内边距），时长角标保持紧凑并贴缩略图右下角，两者水平零重叠 | `obs3_list_duration_badge_history_{light,dark}.png`、`obs3_list_duration_badge_favorites_{light,dark}.png` |
| P2a 观察 ④ | 收藏页与文件夹页顶栏的播放队列菜单（右端三点线图标）由强调色改中性 `textSecondary` | `obs4_topbar_queue_icon_{light,dark}.png` |

## U-06 完成态说明

`u06_bottom_progress_completed_{light,dark}.png` 展示的是**下载完成后**的正确设计行为：
`shouldShowUpdateBottomProgress` 只在 `downloading == true` 且横幅被收起时显示底部卡；
下载完成或取消后底部卡立即消失，改由顶部「新版本已下载完成 / 立即更新」就绪横幅承载后续操作（设置卡同步更新）。因此完成态截图底部导航栏上方是页面底色、没有底部卡，这是设计意图而不是缺失证据。

## 验收阻断项修正（第二轮）

- **观察③ 零重叠**：列表缩略图占位类型图标从居中改为 `CenterStart` + 8dp 横向内边距，时长角标仍在右下角；音符符头与场记板右框与角标底不再相交（`obs3_*`、`u13_*` 已重出）。
- **U-06 可见轨道**：底部下载进度卡改 `surface` 卡底 + `borderHairline` 边界，`AppLinearProgress` 未播轨道 `surfaceSunken` 与卡底可辨，已播 `accent` 明显高于未播；新增 `UpdatePromptProgressContrastTest.bottom_progress_card_separates_track_from_surface_and_fill_from_track` 对 3 模式 × 3 强调色断言轨道/卡底可辨、强调色对轨道 ≥3:1 且已播 > 未播（`u06_*` 已重出）。
- **U-06 完成态**：见上方「U-06 完成态说明」。

## 非阻断观察处理（N1–N9）

- **N1 已处理**：更新横幅 downloading 态的百分比与取消按钮改为同行左右分布，卡片高度降到与 ready / waiting 一致，消除左下留空。
- **N3 已处理**：导入页「当前文件夹」卡标题降为 `item` 15/500，低于区块标题 `heading` 17/600，恢复层级。
- **N4 已处理**：关于页两张更新相关卡间距由 8dp 调为 12dp，总高约 197.5dp 仍 ≤ 屏高 1/4。
- **N5 已处理**：提示动作文字改 `textPrimary`（中性但对比更高），不再与正文撞色。
- **N6 已处理**：目录网格卡 ⋮ 圆底由 `scrimSoft` 40% 黑改 `scrim` 60% 黑，白点对浅色封面 ≥5:1。
- **N7 已处理**：底部下载进度卡使用 `surface` 卡底 + `borderHairline` 边界，并在页面底色上保留 8dp 间隙。
- **N8 说明**：`u13_favorites_*.png` 中分组标题「电影收藏 / 原声带」与行内标签芯片「原声带」同名，属 **测试 fixture 数据**（同一批样例媒体既位于该文件夹又被打了同名标签），非界面重复渲染；行副标题路径已删除。
- **N9 说明**：提示条正文 `weight(1f)` 自适应、动作与关闭按钮靠右排列，短正文时正文到动作间空白较大属既定布局（动作与关闭间距固定 8dp），本轮未改为居中/均分，避免长文案时挤占正文。

## 关于观察 ④「顶栏右端图标强调橙」的截图说明

- 收藏页 / 文件夹页顶栏最右端图标为播放队列菜单（`AppPlayQueueMenu` 的 QueueMusic），原属固定强调色，**不是筛选激活态**；本批已改为中性 `textSecondary`。见 `obs4_topbar_queue_icon_{light,dark}.png`（收藏页顶栏右端现为灰色）。
- 页面内仍保留的强调色属于**筛选 / 搜索激活态**，不是本次改色对象：
  - 收藏页筛选行的「全部 4」选中芯片为 `accentSoft` 底 + `accent` 描边（`obs4_topbar_queue_icon_*.png` 内可见）。
  - 文件夹页筛选入口 `FolderFilterToggle` 在有激活筛选时取 `accentSoft` 底 + `accent` 描边与强调色图标；搜索按钮仅在搜索展开时取 `accent`，收起态为中性。

## 验证

- `scripts/preflight.sh` 通过（含文档同构、设计采用度、UX 静态审计、单元测试与 lint）。
- `./gradlew :app:testReleaseUnitTest`、`./gradlew :app:verifyRoborazziDebug`、`./gradlew :app:connectedDebugAndroidTest`（medium_phone AVD，130 项）全部通过。
- 所有截图均为本分支基于最新 `main` 重录后的 Roborazzi golden 拷贝；浅深均为 w400dp、默认琥珀强调色、1.0× 字体。
