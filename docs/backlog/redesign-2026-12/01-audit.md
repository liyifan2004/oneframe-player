---
title: 一格 OneFrame 重做 2026-12 审计总入口
stage: active
source: docs/backlog/redesign-2026-12/00-brief.md
inputs: docs/backlog/redesign-2026-12/audit/*.md（六份只读审计）
created: 2026-12-19
---

# 一格 OneFrame 重做 2026-12 审计总入口

- 需求事实源：`00-brief.md`（第 1 节设计方向、第 2 节 A–E 问题清单、第 3 节 W0–W5 工作流）。
- 本文件只保存结论、编号与索引，明细见六份原审计。
- 路径约定：代码路径相对 `app/src/main/java/com/liyifan/oneframe/`；`res/` 相对 `app/src/main/res/`；`AndroidManifest.xml` 为 `app/src/main/AndroidManifest.xml`；`docs/` 相对仓库根。原审计省略的包前缀按文件所在包补全。

## 1. 概览

### 1.1 六份明细问题数与编号范围

| 明细 | 审计范围 | 编号范围 | 总数 | 严重度 |
|---|---|---|---:|---|
| [player.md](audit/player.md) | 播放器 | P-01~P-28 | 28 | 未分级 |
| [library.md](audit/library.md) | 媒体库 / 历史 / 首页 / 收藏 / 搜索 / 标签 | L-01~L-49 | 49 | 未分级 |
| [settings.md](audit/settings.md) | 设置 / 关于 / 隐藏 | S-01~S-26 | 26 | 未分级 |
| [import.md](audit/import.md) | 导入与文件夹 | I-01~I-29 | 29 | 未分级 |
| [foundation.md](audit/foundation.md) | 组件与主题（含现有资产清单） | F-01~F-52 | 52 | 未分级 |
| [update.md](audit/update.md) | 自动更新（A6） | U-01~U-18 | 18 | P0 4 / P1 8 / P2 6 |
| **合计** | | | **202** | P0 4 / P1 8 / P2 6 / 未分级 184 |

注：`update.md` 概览与 3.2 节写 P1 9 / P2 5，但明细行 U-10 标 P2；本表以明细行为准，见「6. 数据核对」。

### 1.2 按归属工作流汇总

| 明细 | W0 基座 | W1 播放器 | W2 媒体库 | W3 设置/全局 | W4 导入/文件夹 | W5 集成 | 合计 |
|---|---:|---:|---:|---:|---:|---:|---:|
| player.md | 5 | 20 | 0 | 2 | 0 | 1 | 28 |
| library.md | 10 | 0 | 39 | 0 | 0 | 0 | 49 |
| settings.md | 13 | 2 | 0 | 11 | 0 | 0 | 26 |
| import.md | 7 | 0 | 0 | 0 | 20 | 2 | 29 |
| foundation.md | 52* | 0 | 0 | 0 | 0 | 0 | 52 |
| update.md | 4 | 0 | 0 | 13 | 0 | 1 | 18 |
| **合计** | **91** | **22** | **39** | **26** | **20** | **4** | **202** |

\* F-41 归属「W0 基座 / W3」，按 W0 主归属计入 52；跨流依赖项不重复计数。

### 1.3 严重度分布

| 严重度 | 数量 | 编号 |
|---|---:|---|
| P0 | 4 | U-01、U-02、U-03、U-06 |
| P1 | 8 | U-04、U-05、U-07、U-08、U-11、U-12、U-14、U-15 |
| P2 | 6 | U-09、U-10、U-13、U-16、U-17、U-18 |
| 未分级 | 184 | 其余五份明细全部条目（player 28 / library 49 / settings 26 / import 29 / foundation 52） |

## 2. 已确认的关键事实

### 2.1 播放历史右上角「文件+向下箭头」图标

- 结论：它是**导出当前可见播放历史为 M3U 播放列表**的按钮，不是下载也不是导入；图标为 `AppIcons.FileDownload`（Lucide `file-down`），未传 `tooltip`，无长按说明。
- 证据：`ui/history/HistoryExportAction.kt:103-116`；回调来源 `ui/history/HistoryScreen.kt:168`；导出实现 `ui/history/HistoryPlaylistExporter.kt:64-87`；无障碍文案 `res/values/strings_history.xml:5-10`；收藏页菜单项复用同图标 `ui/favorites/FavoritesScreen.kt:558-564`。

### 2.2 常驻进度条与完整进度条

- 结论：**是**，两者是两个独立 Composable 同时渲染，没有共享状态，也没有同一元素展开/收回过渡。
- 证据：常驻层挂载条件不含 `!ui.controlsVisible`（`ui/player/PlayerScreenLayout.kt:496-515`）；常驻宿主同时渲染标题与进度条（`ui/player/PlayerPersistentChrome.kt:45-46`），标题有隐藏判断（`:55`），进度条无任何显隐判断（`:96-123`）；完整进度条走底栏层（`ui/player/PlayerScreenLayout.kt:173,482-493`；`ui/player/PlayerScreenControlLayers.kt:239-244`；`ui/player/PlayerControls.kt:272-288`）；开关来源 `ui/player/PlayerScreen.kt:997`。

### 2.3 「倍速生效范围」当前定义与重复位置

- 结论：模型规则在 `SpeedApplyScope` / `SpeedScopePolicy`，存储字段 `AppSettings.speedScope`（key `speed_scope`，默认 `REMEMBER_GLOBALLY`）；UI 重复出现在**软件设置播放页**与**播放器倍速弹层**两处，播放设置面板 `PlayerSettingsSheet` 反而没有该项。
- 证据：规则 `domain/SpeedScopePolicy.kt:10-21`；字段 `domain/AppSettings.kt:175`、解析 `:274-278`；key 与读写 `data/AppSettingsRepository.kt:491,142,248,406-412`；重复 UI `ui/settings/SettingsPlaybackPage.kt:64-147` 与 `ui/player/SpeedSheets.kt:125-173`（标签 `ui/player/PlayerSheets.kt:132-155`，绑定 `ui/player/PlayerSheetsBinding.kt:71`，写回 `ui/player/PlayerScreen.kt:1046`）；读取方 `ui/player/PlayerScreen.kt:278`、`ui/player/PlayerViewModel.kt:1104-1106`、`ui/player/PlayerScreenActions.kt:214,412-415`、`ui/player/PlayerBackgroundPlaybackController.kt:197-200`、`widget/ContinueWatchingWidgetProvider.kt:353`、`domain/AppSettingsBackup.kt:84,195,306,341`；设置组件反向依赖播放器 `ui/settings/SettingsComponents.kt:106,145`。

### 2.4 主题与强调色现状

- 结论：共 **9 套整包主题**（4 浅 + 5 深），强调色写死在每套色板内，与主题 **1:1 绑定**，无独立强调色字段、存储 key 或 setter；**纯黑 AMOLED 只是第 9 套深色主题**，外观模式只有跟随系统 / 浅色 / 深色三档；当前无色相为冷蓝。
- 证据：9 个 `AppThemeId` `domain/AppSettings.kt:10-20`；明暗分组 `:23-27`；仅存 `themeId` / `followSystemTheme` `:172-174`；9 套色板与固定 accent `ui/theme/Color.kt:54-243,564-585`（accent 位于 `:66,90,114,138,162,186,210,234,576`）；映射 `ui/theme/Color.kt:588-597`；生效 `ui/theme/Theme.kt:149-168`；外观页仅三模式 `ui/settings/SettingsThemeSection.kt:95-117`、主题网格 `:68-81`；无 accent 存储 `data/AppSettingsRepository.kt:136-138`。

### 2.5 字阶现状与分组/条目标题同级

- 结论：`AppTypography` 定义 **12 个角色、11 个字号**（11/12/13/14/15/16/17/20/24/28/36），3 个字重；**分组标题与条目标题同为 `titleMedium` 17sp SemiBold**，概览分组又退回 `labelMedium` 12sp，选项芯片 12sp 小于说明 13sp，层级不成立。
- 证据：`ui/theme/Type.kt:44-129`（`displayLarge/Medium/headlineLarge` 未定义，回落 M3），字号倍率 `:26-35`；分组与条目同源 `ui/components/SectionHeader.kt:85`、`ui/components/MediaListRow.kt:262`、`ui/components/EmptyState.kt:79`；设置页 `ui/settings/SettingsLibraryPage.kt:98-116` → `ui/settings/SettingsComponents.kt:381-385,398-405,906`；概览倒挂 `ui/settings/SettingsOverviewPage.kt:139-144`；芯片小于说明 `ui/components/ChoiceChip.kt:67-74`、`ui/settings/SettingsComponents.kt:388-392`。

### 2.6 图标按钮长按说明覆盖率

- 结论：全仓 50 处 `AppFocusIconButton` 调用仅 17 处传 `tooltip`（约 **34%**，约 66% 缺失）；`tooltip` 是可选参数默认 null，为空时不包装 `AppTooltip`；其他按钮类型无长按说明机制。
- 证据：`ui/components/AppFocusIconButton.kt:29-71,66-70`；统计见 `audit/foundation.md` 第 9 节；缺失示例 `ui/components/AppTopBar.kt:113-126`、`ui/components/AppSortMenu.kt:84-96`、`ui/components/AppPlayQueueMenu.kt:59-73`；导入范围 12 处仅 2 处传（`ui/importflow/ImportScreen.kt:601,618` 等，见 I-27）；播放页 4 处缺失（见 P-15）。

### 2.7 触觉反馈现状

- 结论：`AppHaptics` 只有 `perform/light/confirm/warning`，`confirm` 与 `warning` 同为 `LongPress`，缺四档语义且不读全局或系统触觉设置；**唯一生产调用方是播放器**；组件基座所有可点击控件 0 触觉；`PlayerSeekBar` 直接调平台 `TextHandleMove` 绕过封装。
- 证据：`ui/components/AppHaptics.kt:13-30`；`ui/player/PlayerHaptics.kt:14-28`（唯一调用 `:19`）；`ui/components/PlayerSeekBar.kt:264,269`；零触觉组件见 `audit/foundation.md` 第 8 节（`ui/components/AppButtons.kt`、`AppFocusIconButton.kt`、`AppClickableSurface.kt`、`AppTextButton.kt`、`ChoiceChip.kt`、`MediaListRow.kt` 等）；触觉开关文案只描述播放手势 `res/values/strings_settings.xml:135-136`。

### 2.8 提示通道现状

- 结论：Snackbar / Toast / AlertDialog / ModalBottomSheet **四套并行**且**全部不可滑动关闭**；Snackbar 有共享宿主但搜索、标签、首页手写宿主；撤销提示默认无关闭按钮；`AppUiMessage` 与 `AppUndoSnackbarMessage` 双消息模型；AlertDialog 全仓 34 处调用、居中模态、默认 tonalElevation，无共享底部弹层；系统 Toast 全仓 12 处（范围内 6 处）。
- 证据：Snackbar `ui/components/AppSnackbarHost.kt:32-93`、`ui/components/AppUndoSnackbar.kt:19-76`、双模型 `ui/components/AppUiMessage.kt:20-99`；手写宿主 `ui/search/SearchScreen.kt:308-344`、`ui/tags/TagsScreen.kt:128-153`、`ui/home/HomeScreen.kt:192-230`；Import 直调 M3 `ui/importflow/ImportScreen.kt:183-192,242-247`；Toast `navigation/DeepLinkNavigator.kt:127`、`navigation/ExternalMediaResolver.kt:34,48,77,90`、`navigation/ShortcutNavigator.kt:79`、`ui/home/NetworkMediaDialog.kt:283-287`；AlertDialog `ui/components/AppAlertDialog.kt:87-92,127-221`；无共享弹层 `ui/components/AppWindowInsets.kt:58-78`；三处直连 M3 ModalBottomSheet（`ui/home/NetworkMediaDialog.kt:341`、`ui/folder/FolderTagDialog.kt:146`、`ui/player/PlayerSheets.kt:84`）。

### 2.9 撤销现状

- 结论：文件夹**合并到父级非事务且真删子文件夹行、无快照无撤销**；目录**批量移除非事务分块真删**，撤销快照只在 ViewModel 内存单槽、进程被杀即失效且恢复分三段非事务；历史 20 条破坏性操作中 **8 条完全不可撤销**，其余 12 条撤销快照也只在内存。
- 证据：合并 `data/MediaFolderOrganizationDelegate.kt:24-87`（真删 `:70`）、`data/MediaRepository.kt:452-455`；批量移除 `data/MediaRepository.kt:501-524`、撤销 `ui/folder/FolderMediaActionController.kt:28-31,239-283`、`ui/folder/FolderUiState.kt:36-41`；失实注释 `data/MediaRepositoryModels.kt:87`；移除文件夹撤销关联写回失败仅记日志仍返回 true `data/MediaRepository.kt:403-446`；不可撤销 8 条见 `audit/library.md` 事实 2 的 #1/#4/#5/#9/#11/#17/#18/#20。

### 2.10 自动更新现状

- 结论：下载在 `UpdateDownloadWorker`（CoroutineWorker）中，已有 WorkManager 与 HTTP Range 续传，但**未运行前台服务**、无 `setExpedited`；**取消或约束丢失会删临时文件**；**进程被杀后状态、目标、进度不恢复且通知先被清掉**；唯一任务用 `REPLACE` 会取消在跑下载；完成校验无整包 SHA-256、安装前不复验。
- 证据：Worker 与策略 `update/UpdateWorkers.kt:50-69,98-121`；状态仅内存 `update/UpdateManager.kt:86-87,157-160,181-209,284-366,527-539`；删临时文件与 416 处理 `update/UpdateDownloader.kt:44,67,80-83,104-115,156-160`；通知 `update/UpdateNotification.kt:202-214,219`；Manifest 无 `FOREGROUND_SERVICE_DATA_SYNC` `AndroidManifest.xml:77-86`；校验 `update/UpdateDownloader.kt:272-327`、`update/UpdateVerification.kt:33-42`、`update/UpdateInstallPolicy.kt:20-28`、`docs/release.md:10`。

## 3. 跨页面根因

六份明细中的跨页面条目归并为六个共同根因。

| 根因 | 一句话本质 | 波及问题编号 |
|---|---|---|
| R1 主题与组件基座结构错位 | 9 套整包主题把明暗、色相与强调色锁死，纯黑不是模式；基座仍以 M3 组件、槽位圆角与描边卡片拼装。 | F-01~F-08、F-16~F-18、F-31~F-39、F-51、F-52、S-08、S-25、S-26、P-24~P-26、I-21 |
| R2 字阶与语义层级不成体系 | 12 角色 11 字号且分组标题与条目标题同级，缺 `sectionTitle`/`itemTitle`/`caption` 语义角色与行排版规范。 | F-09~F-15、S-01~S-07、L-08、L-10、L-12、L-13、I-15、P-10 |
| R3 提示与弹层通道分裂 | Snackbar / Toast / AlertDialog / ModalBottomSheet 各自为政、双消息模型、不可滑动关闭，缺共享底部弹层与全局提示条。 | F-40~F-44、S-13、S-18、P-06、P-16、P-17、L-07、L-25、L-31、L-41、L-44、L-47~L-49、I-07、I-08、U-14~U-16 |
| R4 撤销基础设施缺失 | 破坏性操作没有事务快照与可持久化撤销栈，确认与撤销策略混乱，真删与非事务写入无法可靠恢复。 | P-18、L-04~L-06、L-20、L-24、L-29、L-34~L-37、L-43、I-01~I-06、I-29、S-14~S-17 |
| R5 触觉与动效基座空白 | 触觉只零散服务于播放器且无四档；动效以 M3 tween、双元素交叉淡入与 0.92 缩放为主，无 spring token 与同元素状态过渡。 | F-24~F-30、F-45、F-46、S-09、S-19、P-02、P-19、P-20、L-21、L-45、L-46、I-20、I-25、I-26 |
| R6 图标语义与长按说明缺失 | 无图标语义字典与尺寸档导致一图多义；`tooltip` 可选导致约 66% 图标按钮缺长按说明且无门禁。 | F-19~F-23、F-47、F-48、F-50、P-12~P-15、L-01、L-03、L-15、L-16、L-19、L-23、L-26~L-28、L-32、L-38、L-39、L-42、I-22、I-24、I-27、S-10~S-13 |

## 4. 按工作流分派的行动清单

### 4.1 W0 基座必须提供（91 条）

| 能力 | 交付内容 | 对应条目 |
|---|---|---|
| Token | `ThemeMode(4) × Accent(≤4)` 色板生成工厂与全组合对比度测试；6 档字阶 11/13/15/17/22/28 与语义角色；4 档圆角、发丝描边策略、间距几何 token 收口；图标 4 档尺寸；spring 3 档（120–220ms）与转场预设 | F-01~F-18、F-21、F-24~F-30、S-25 |
| 组件 | 非 M3 的 `AppTopBar`、`AppButton`（4 变体）、`AppTextField`、`AppSearchField`、`AppBottomSheet`、`AppConfirmSheet`、极简 `AppAlertDialog`、`AppDropdownMenu`、`AppTooltip`、`AppStatusBanner`、`AppNoticeHost`、`AppSnackbarHost`、`AppDownloadProgress`、`AppLinearProgress`、`EmptyState`、`FilterChipBar`、`SelectionActionBar`、无描边 `AppCard`、`MediaListRow` 规范、单选与空态规范 | F-31~F-44、P-16、P-24~P-26、L-09、L-18、L-40、L-47、I-07、I-19、S-13、S-18、U-14、U-15、U-17 |
| 触觉 | `AppHaptics` 四档 click/select/primary/destructive，读取系统与应用触觉开关，注入全部共享可点击组件；`PlayerSeekBar` 改走封装 | F-45、F-46、P-19、L-45、I-26、S-19 |
| 提示通道 | 单一消息模型（合并 `AppUiMessage` 与 `AppUndoSnackbarMessage`）；Snackbar 上滑/左右滑关闭、关闭按钮、撤销动作；Toast 总线化；全局 `AppStatusBanner`；共享通知渠道与权限 helper | F-40~F-44、L-07、L-25、L-41、L-48、L-49、I-08、U-15、U-16（兼 S-13、P-16） |
| 撤销基础设施 | 事务快照 API；可持久化撤销栈（SavedState 或快照表，进程重建可恢复）；规则「可逆免确认 / 不可逆先快照再确认」 | I-05、L-04~L-06、L-20、L-24、L-36、L-37、L-43、S-14~S-17、P-18 |
| 长按说明 | `tooltip` 必填或 `contentDescription` 自动 fallback；非图标控件 `Modifier.appLongPressHint`；自建气泡视觉与悬停/长按延迟 token；扫描全部 `AppFocusIconButton` 缺说明即失败 | F-47、F-48、P-15、L-01、L-03、L-15、L-27、L-28、L-38、L-39、L-42、I-27、S-10~S-12 |
| 图标与门禁 | 图标语义字典（一图一义）与未用图标检测；图标显式尺寸门禁；禁止 `Toast.makeText`、裸 `Icon`、字面 dp 与颜色；L2/L3 与设计文档一致性校验；预览与视觉检查样本 | F-06、F-19~F-23、F-49、F-50、P-28 |
| 文档 | 重写 `docs/design-system.md` 与相关 L2/L3；`docs/release.md` 由 W5 更新 | F-06、U-18 |

W0 条目全集：F-01~F-52；P-16、P-19、P-20、P-24、P-25；L-07、L-09、L-12、L-25、L-40、L-45~L-49；S-01~S-06、S-08、S-09、S-12、S-13、S-18、S-19、S-25；I-05、I-07、I-08、I-19、I-25~I-27；U-14~U-17（共 91 条）。

### 4.2 W1 播放器（22 条）

- 条目：P-01~P-15、P-21、P-22、P-23、P-26、P-27；S-20、S-21。
- 要点：进度条单元素展开/收回（P-01）；标题大字文件名、小字完整相对路径（P-02、P-03）；锁定不遮屏（P-04、P-05）；播放设置去重、禁止二级弹页（P-06、P-07、P-09）；倍速范围迁入播放设置并删软件设置旧入口（P-08、S-20）；播放相关设置从软件设置收敛（S-21）；图标语义与说明补齐（P-12~P-15）；底栏挤压、A-B 与均衡器收敛（P-21~P-23）；控件统一（P-26）；媒体信息去重（P-27）。
- 消费 W0 基座：P-16、P-19、P-20、P-24、P-25。

### 4.3 W2 媒体库 / 历史 / 首页 / 收藏 / 搜索 / 标签（39 条）

- 条目：L-01~L-06、L-08、L-10、L-11、L-13~L-24、L-26~L-39、L-41~L-44。
- 要点：D1 历史导出图标换语义并配说明（L-01）；顶栏按频率收敛（L-02）；接入撤销与去双重确认（L-04~L-06、L-20、L-24、L-29、L-34~L-37、L-43）；筛选条统一（L-09 归 W0）；多选操作条改底部（L-18）；列表行精简（L-13、L-14）；合并与拆分可撤销（L-36、L-37，依赖 W4 数据层与 W5 I-29 联调）。
- 不列入 W2 的 W0 条目：L-07、L-09、L-12、L-25、L-40、L-45~L-49。

### 4.4 W3 设置 / 全局机制（26 条）

- 条目：S-07、S-10、S-11、S-14~S-17、S-22~S-24、S-26；P-17、P-18；U-01~U-13。
- 要点：字幕/手势/媒体库页层级与间距重排（S-07）；恢复默认、清缓存、清理失效媒体、备份导入接撤销快照（S-14~S-17）；窄屏与大字号布局降列（S-22~S-24）；静默退出跟随系统提示（S-26）；通知权限改非阻塞（P-17）；播放器破坏操作接入撤销（P-18）；A6 自动更新 13 项：前台服务、保留断点、状态持久化、KEEP 策略、SHA-256 校验、锁与进度节流（U-01~U-13）。

### 4.5 W4 导入与文件夹（20 条）

- 条目：I-01~I-04、I-06、I-09~I-18、I-20~I-24。
- 要点：合并与批量移除事务化并生成快照（I-01~I-03）；重置进度可撤销（I-04）；统一操作策略（I-06）；导入进度、取消与语义错误档（I-09、I-10）；多选、工具栏、底栏布局收敛（I-11~I-18）；双窗格过渡与网格比例统一（I-20、I-21）；图标语义与网格卡可发现性（I-22~I-24）。

### 4.6 W5 集成与验收（4 条 + 配合项）

- 条目：P-28、I-28、I-29、U-18。
- 配合：U-04 发布 `app-release.apk.sha256` 与 `docs/release.md`；P-28 补齐预览样本并接入视觉走查；I-28、I-29 联调首页导入汇总与合并/拆分/移除新快照 API；回归全部 A1~A6 与主题收敛后视觉走查；发版。

## 5. 明细索引

| 文件 | 范围 | 问题编号 | 关键内容 |
|---|---|---|---|
| [audit/player.md](audit/player.md) | 播放器 | P-01~P-28 | 事实 1 进度条、事实 2 倍速范围 |
| [audit/library.md](audit/library.md) | 媒体库 / 历史 / 首页 / 收藏 / 搜索 / 标签 | L-01~L-49 | 事实 1 历史导出图标、事实 2 不可逆操作清单 20 条 |
| [audit/settings.md](audit/settings.md) | 设置 / 关于 / 隐藏 | S-01~S-26 | 事实 3 字号事故实例、事实 4 主题现状 |
| [audit/import.md](audit/import.md) | 导入与文件夹 | I-01~I-29 | 合并与批量移除事务事实、导入 6 步 |
| [audit/foundation.md](audit/foundation.md) | 组件 / 主题 / 导航 / Widget | F-01~F-52 | 第 12 节现有资产清单（逐文件一行） |
| [audit/update.md](audit/update.md) | 自动更新（A6） | U-01~U-18 | 5 项事实与 W3 恢复路径 7 步 |

需求事实源：[00-brief.md](00-brief.md)。

## 6. 数据核对

1. **update.md 严重度不一致**：明细行 U-10 标 P2，但概览与 3.2 节把 U-10 列为 P1，并写 P1 9 / P2 5。按明细口径为 P0 4 / P1 8 / P2 6，总数 18 不变；本入口采用明细口径。
2. **跨审计重复**：player.md P-08 与 settings.md S-20 描述同一问题「倍速生效范围两处重复」，两条均归 W1。两份明细各自保留计数，W1 合计 22 含重复一次；实施按一个任务处理。
3. **工作流归属交叉**（不改变各明细内计数）：
   - L-36、L-37 归 W2，但修法依赖 W4 文件夹数据层（I-01、I-02）；I-29 归 W5 承接首页联调，与 L-36、L-37 范围重叠。
   - S-21 归属 W1，修法写「W1/W3」；P-08 写「W3 配合」。
   - F-41 归属「W0 基座 / W3」，工作流表按 W0 计入 52。
   - U-04 归 W3 并注明「W5 配合发布脚本与文档」；update.md 事实 5 把 U-10、U-16 列为 W0 共享能力对应问题，而 U-10 明细归属 W3（W0 只提供共享渠道与权限基座）。
4. **同文件行号范围差异**：倍速范围软件设置页 player.md 记 `ui/settings/SettingsPlaybackPage.kt:73-137`，settings.md 记 `:64-147`（细分标签 73-84、芯片 96-143）；`ui/player/PlayerScreenActions.kt` 读取位置 player.md 记 `:412-415`，settings.md 记 `:413-414`。两者指向同一处代码，无逻辑冲突，以 settings.md 更细范围为准。
5. **library.md 表述差异**：统计摘要写「12 条已有确认或撤销」，正文写「其余 12 条已有撤销」；数字一致，12 条均为 ViewModel 内存快照。
6. **其余核对通过**：六份总数 28+49+26+29+52+18 = 202；各份工作流分项之和与总数一致；foundation.md 52 条全部标 W0（F-41 兼 W3）；library.md 20 条破坏操作中 8 条完全不可撤销、12 条有内存快照撤销。
