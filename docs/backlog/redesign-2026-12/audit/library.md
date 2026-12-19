---
meta:
  mode: 只读设计审计（W0 前置）
  scope: ui/history、ui/home、ui/favorites、ui/search、ui/tags
  branch: redesign/w0-foundation
  created: 2026-12-19
---

# 媒体库 / 历史 / 首页 / 收藏 / 搜索 / 标签 设计审计

- 代码根：`app/src/main/java/com/liyifan/oneframe/`（下文路径均相对该目录）。
- 对照标准：`docs/backlog/redesign-2026-12/00-brief.md` 第 1 节设计方向、第 2 节 A 段与 D 段、E 段主动巡检。
- 方法：只读源码与字符串资源；未运行 gradle；未读范围外 ui 子包（仅引用共享组件的签名）。

## 统计摘要

| 指标 | 数值 |
|---|---|
| 问题总数 | 49 条（L-01 至 L-49） |
| W0 设计基座 | 10 条 |
| W2 媒体库历史首页 | 39 条 |
| W3 设置 | 0 条（范围内无设置页代码） |
| W5 集成 | 0 条（交付后由 W5 视觉走查复核） |
| 不可逆 / 破坏性操作清单 | 20 条（其中 8 条当前完全不可撤销，12 条已有确认或撤销） |

## 事实确认

### 1. 播放历史右上角「文件 + 向下箭头」图标是什么

- 结论：它是**导出当前可见播放历史为 M3U 播放列表**的按钮，不是下载、不是导入。
- 图标资源：`AppIcons.FileDownload`，Lucide `file-down`（文件轮廓 + 向下箭头），24dp 线性自绘（`lucide("FileDownload", ...)`）。
- 绑定链路与证据：
  - 渲染与回调：`ui/history/HistoryExportAction.kt:103-116`，`AppFocusIconButton(onClick = onExportPlaylist, enabled = exportEnabled, ...)` 内嵌 `Icon(imageVector = AppIcons.FileDownload)`。
  - 回调来源：`ui/history/HistoryScreen.kt:168` 把 `playlistExport.onExportRequested` 传入；`ui/history/HistoryExportAction.kt:43-64` 的 `rememberHistoryPlaylistExportAction` 以当前筛选后的 `visibleEntries` 生成 `historyPlaylistEntries(latestEntries)` 快照。
  - 实际行为：`ui/history/HistoryPlaylistExporter.kt:64-87` 调用共享 `rememberM3uPlaylistExport`，经系统文件选择器 CreateDocument 写 M3U8（MIME `audio/x-mpegurl`，来源名「播放历史」）；取消选择不提示。
  - 无障碍文案：`history_export_playlist` = 「导出 M3U 播放列表」，`stateDescription` 为「将当前可见 N 个记录导出为 M3U 播放列表」（`res/values/strings_history.xml:5-10`）。
  - 缺口：该按钮**未传 `tooltip`**，无长按说明，违反 A1；导出中/可见条目为空时禁用。
- 同类复用：收藏页菜单项也用 `AppIcons.FileDownload` 表示「导出 M3U 播放列表」（`ui/favorites/FavoritesScreen.kt:558-564`）。

### 2. 范围内不可逆 / 破坏性操作清单（供 W0 撤销基础设施参考）

| # | 页面 / 操作 | 触发位置 | 确认弹窗 | 撤销 | 数据层方法 | 撤销快照缺口 |
|---|---|---|---|---|---|---|
| 1 | 历史：清空全部 | `ui/history/HistoryScreen.kt:215-225` → `HistoryViewModel.kt:500-519` | 有（`AppAlertDialog`） | **无** | `MediaRepository.clearRecentlyPlayed()`（`data/MediaRepository.kt:331`）→ `MediaItemDao.clearRecentPlayed()` | 需保存全部 `(mediaId, lastPlayedAt)` |
| 2 | 历史：单条从历史移除 | `HistoryRowMenu.kt:198-219` → `HistoryViewModel.kt:449-470` | 无 | 有（Snackbar，`undoRemove` → `restoreHistoryEntry`） | `MediaRepository.removeHistoryEntry(mediaId)`（`:339`）/ `restoreHistoryEntry(RemovedHistoryEntry)`（`:353`） | 快照仅含 `previousLastPlayedAt` |
| 3 | 历史：隐藏此媒体 | `HistoryRowMenu.kt:176-197` → `HistoryViewModel.kt:360-388` | 无 | 有（`undoHide` → `setHidden(false)`） | `MediaRepository.setHidden(mediaId, true)`（`:318`） | 快照仅内存 `pendingHides` |
| 4 | 历史：标记为已播完 | `HistoryRowMenu.kt:114-144` → `HistoryMediaItemRow.kt:126-173` → `HistoryViewModel.kt:317-334` | 有 | **无** | `MediaRepository.markAsWatched(mediaId)`（`:225`）→ `MediaItemDao.updatePosition` | 需保存旧 `positionMs` |
| 5 | 历史：重置进度并移出历史 | `HistoryRowMenu.kt:145-175` → `HistoryMediaItemRow.kt:174-221` → `HistoryViewModel.kt:337-354` | 有 | **无** | `MediaRepository.resetPlaybackProgress(mediaId)`（`:234`）→ `MediaItemDao.resetPlaybackProgress`（`data/MediaItemDao.kt:222`，同时清零 `positionMs` 与置空 `lastPlayedAt`） | 需保存旧 `positionMs` + `lastPlayedAt` |
| 6 | 收藏：单条取消收藏 | `FavoritesComponents.kt:271-292` → `FavoritesViewModel.kt:404-419` | 无 | 有（`undoRemoveFavorite` → `setFavorite(true)`） | `MediaRepository.setFavorite(id, false)`（`:250`） | 快照仅 `(mediaId, title)` |
| 7 | 收藏：批量取消收藏所选 | `FavoritesComponents.kt:525-533` → `FavoritesViewModel.kt:425-443` | 无 | 有（`undoRemoveFavorites` → `setFavoriteBatch(ids, true)`） | `MediaRepository.setFavoriteBatch(ids, false)`（`:255`） | 同上，按 id 列表 |
| 8 | 收藏：隐藏 | `FavoritesComponents.kt:293-314` → `FavoritesViewModel.kt:473-492` | 无 | 有（`undoHideFavorite` → `setHidden(false)`） | `MediaRepository.setHidden(id, true)`（`:318`） | 仅内存快照 |
| 9 | 收藏：清空全部收藏（含隐藏中的收藏） | `FavoritesScreen.kt:227-276` → `FavoritesViewModel.kt:560-577` | 有 | **无** | `MediaRepository.setFavoriteBatch(ids, false)`（`:255`） | 需保存全部收藏 id |
| 10 | 搜索：删除单条搜索历史 | `SearchScreen.kt:702-713` → `SearchViewModel.kt:493-510` | 无 | 有（`undoRemoveHistory` 按原索引重插） | `SharedPreferencesSearchHistoryStore.save()`（经 `SearchViewModel.persistHistory`，`:871-873`） | 仅内存快照且被后续删除/清空清空 |
| 11 | 搜索：清空搜索历史 | `SearchScreen.kt:573-617` → `SearchViewModel.kt:526-530` | 有 | **无** | `SharedPreferencesSearchHistoryStore.save(emptyList())` | 需保存整份查询列表 |
| 12 | 搜索：隐藏搜索结果 | `SearchResults.kt:175-196` → `SearchViewModel.kt:561-597` | 无 | 有（`undoHide` → `setHidden(false)`） | `MediaRepository.setHidden(id, true)`（`:318`） | 仅内存快照 |
| 13 | 标签：删除标签 | `TagsScreen.kt:906-958` → `TagsViewModel.kt:201-234` | 有 | 有（`undoDelete` → `createTag` + `addTagToMedia`） | `MediaTagRepository.deleteTag(tagId)`（`data/MediaTagRepository.kt:104`） | 内存快照上限 8 条 |
| 14 | 标签：合并标签（来源并入目标后删除来源） | `TagsScreen.kt:725-904` → `TagsViewModel.kt:280-332` | 有（合并弹窗点「合并」） | 有（`undoMerge` → `createTag` + `addTagToMedia` + `removeTagFromMedia`） | `MediaTagRepository.mergeTags(sourceId, targetId)`（`data/MediaTagRepository.kt:110`） | 内存快照上限 8 条 |
| 15 | 首页：清空最近播放 | `HomeDialogs.kt:63-107` → `HomeViewModel.kt:471-516` | 有 | 有（`undoClearRecentlyPlayed` → `restoreHistoryEntry`） | `MediaRepository.clearRecentlyPlayed()`（`:331`）+ `restoreHistoryEntry`（`:353`） | 先经 `getHistoryIncludingHidden()` 快照 |
| 16 | 首页：从媒体库移除文件夹 | `HomeDialogs.kt:109-178` → `HomeViewModel.kt:254-306` | 有 | 有（`undoRemovedFolder` → `restoreRemovedFolder`） | `MediaRepository.deleteFolder(folderId)`（`:365`）/ `restoreRemovedFolder(snapshot)`（`:403`） | 快照含目录/条目/标签/外挂关联；缩略图已删不回补 |
| 17 | 首页：文件夹合并到父级 | `HomeScreen.kt:344-371` → `HomeViewModel.kt:391-427` | 有（`FolderOrganizeConfirmDialog`） | **无** | `MediaRepository.mergeGroupIntoParent(parentSourcePath)`（`:452`） | 需结构快照（子文件夹行 + 条目路径改写） |
| 18 | 首页：父文件夹展开为子文件夹 | `HomeScreen.kt:321-342` → `HomeViewModel.kt:429-466` | 有（`FolderOrganizeConfirmDialog`） | **无** | `MediaRepository.expandFolderIntoChildren(folderId)`（`:461`） | 需结构快照或逆向合并 |
| 19 | 网络媒体：删除单条记录 | `NetworkMediaDialog.kt:216-253` | 无 | 有（`restoreRemoval` 按原索引插回） | `NetworkMediaHistoryPolicy.removeEntry`（`NetworkMediaHistory.kt:317`）→ `SharedPreferencesNetworkMediaHistoryStore.save` | 快照按原索引插回 |
| 20 | 网络媒体：清空最近记录（保留收藏） | `NetworkMediaDialog.kt:598-651` | 有 | **无** | `NetworkMediaHistoryPolicy.clearRecentKeepFavorites`（`NetworkMediaHistory.kt:324`）→ `SharedPreferencesNetworkMediaHistoryStore.save` | 需保存被清空条目 |

完全不可撤销（无撤销）的 8 条：#1、#4、#5、#9、#11、#17、#18、#20。其余 12 条已有撤销，但撤销快照均为 ViewModel 内存态，进程被杀即失效。

## 问题清单

### A. 播放历史（D1 与同类）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-01 | 历史顶栏「文件 + 下箭头」图标语义不明，实为导出 M3U，且无长按说明（D1） | `ui/history/HistoryExportAction.kt:103-116`（`Icon(AppIcons.FileDownload)`） | 用通用「文件下载」图标表达「导出播放列表」；仅靠 `contentDescription`，无可见文字与 tooltip | 换成 `AppIcons.QueueMusic` 或 `PlaylistPlay` 且显示文字「导出」；或收进顶栏「更多」菜单项「导出 M3U 播放列表」。`AppFocusIconButton` 补 `tooltip = stringResource(R.string.history_export_playlist)`；需要 **W0 的 A1 门禁**（扫 `AppFocusIconButton` 缺 `tooltip` 即失败） | W2 |
| L-02 | 历史顶栏把低频操作「清空」文字按钮与导出图标并排直出，无「更多」收敛 | `ui/history/HistoryExportAction.kt:66-117` | 顶栏未按频率分层；破坏操作与常规操作同级 | 顶栏只保留返回+标题，低频操作收进单个「更多」菜单（`AppDropdownMenu`，清空放危险分组）；需要 **W0 顶栏与溢出菜单规范** | W2 |
| L-03 | 历史行尾「更多操作」图标按钮无 tooltip | `ui/history/HistoryRowMenu.kt:64-80` | `AppFocusIconButton` 未传 `tooltip` | 补 `tooltip = moreActionsLabel`（带媒体标题）；同批修复所有行尾图标按钮 | W2 |
| L-04 | 历史行菜单塞 5 项，其中「标记为已播完」「重置进度」还要再弹确认弹窗，操作链过长且控件重复 | `ui/history/HistoryRowMenu.kt:81-220`；`ui/history/HistoryMediaItemRow.kt:126-221` | 破坏操作不可撤销，只能靠「不可撤销」确认弹窗兜底 | 两项改为执行后弹带「撤销」的 Snackbar，删掉两个确认弹窗；菜单只保留收藏/隐藏/移除/重置。需要 **W0 撤销基础设施**与**可滑动关闭底部弹层** | W2 |
| L-05 | 「标记为已播完」「重置进度并移出历史」确认后覆盖进度且完全不可撤销 | `ui/history/HistoryMediaItemRow.kt:126-221`；`ui/history/HistoryViewModel.kt:317-354` | Snapshot 只设计给 `removeEntry`（仅 `lastPlayedAt`），未覆盖 `positionMs` 与 `lastPlayedAt` 双字段 | 扩展撤销快照为 `(mediaId, previousPositionMs, previousLastPlayedAt)`，执行前读取旧值，撤销时经 DAO 写回两字段。需要 **W0 的撤销基础设施**与 `MediaItemDao` 恢复方法 | W2 |
| L-06 | 清空播放历史只有确认弹窗、无撤销；筛选态下仍清空全部（含未显示记录） | `ui/history/HistoryScreen.kt:173-236`；`ui/history/HistoryViewModel.kt:500-519` | `repository.clearRecentlyPlayed()` 前未快照，直接依赖「不可撤销」文案 | 仿 `HomeViewModel.clearRecentlyPlayed`（`ui/home/HomeViewModel.kt:471-516`）先 `getHistoryIncludingHidden()` 快照 `lastPlayedAt`，成功后发可撤销 Snackbar，撤销逐条 `restoreHistoryEntry`；去掉强制确认弹窗。需要 **W0 撤销基础设施** | W2 |
| L-07 | 导出结果消息自建 `Channel` 直接 `showSnackbar`，不经过共享撤销消息通道 | `ui/history/HistoryExportAction.kt:47-52` | 页面内两套提示逻辑并存 | 接入 **W0 统一提示通道**（可带 undo 动作与滑动关闭） | W0 |
| L-08 | 历史统计摘要用 elevated 卡片包三块指标，指标文字偏小，占列表头部高度 | `ui/history/HistoryScreen.kt:538-613`（`AppCardContainer(elevated = true)`） | 沿用旧卡片容器；违反「静态容器靠留白与极弱底色、不投影」 | 去掉卡片容器，改为无底色统计行：数值用大字号等宽（22/28），标签用 11/13 三级色；按 **W0 新字阶与表面 token** 重排 | W2 |
| L-09 | 历史筛选芯片单行横向滚动，收藏/搜索用 FlowRow 换行；三页筛选控件（是否带计数、收藏用芯片还是开关）三套实现 | `ui/history/HistoryFilterControls.kt:71-87`；`ui/favorites/FavoritesComponents.kt:100-126`；`ui/search/SearchFilterControls.kt:51-85` | 无共享筛选条组件，各页自行拼装 | 由 **W0 提供统一 `FilterChipBar`**（统一 FlowRow 换行、统一选中/计数/开关样式），三页复用 | W0 |
| L-10 | 历史行副标题把「位置 · 进度状态」拼成一行省略，长路径时进度被截掉 | `ui/history/HistoryMediaItemRow.kt:99-107` | 两个不同语义共用一条 `bodySmall` 文本 | 位置与观看状态分两层（位置 tertiary，状态用 `WatchStatusBadge` 或 secondary），位置允许两行；按 **W0 列表行排版规范** | W2 |
| L-11 | 历史页无多选/批量移除，与 brief A2「播放历史单条/批量移除」不符，且收藏页有多选历史页没有 | `ui/history/HistoryScreen.kt:617-728`（无 selectionMode）；对照 `ui/favorites/FavoritesScreen.kt:343-364` | 多选能力只在收藏页临时实现 | 抽出 **W0 共享多选操作条与长按进入规范**，历史页接入；批量移除走撤销 Snackbar | W2 |

### B. 全局层级与信息密度

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-12 | 分组标题与条目标题同为 `titleMedium` 同字重，三级层级不成立（历史日期头、首页区块头、收藏分组头、最近搜索头均如此） | `ui/history/HistoryDateHeader.kt:90,115`；`ui/components/SectionHeader.kt:85`；`ui/components/MediaListRow.kt:262` | 字阶只有单一标题档，未区分分组标题 > 条目标题 > 说明 | 在 **W0 重定严格字阶**（如分组 13 加粗/大写，条目 15/17 常规，说明 13 三级色），同步改 `SectionHeader`、`HistoryDateHeader`、`MediaListRow` | W0 |
| L-13 | 收藏行与搜索行把标题、位置、状态徽标、标签芯片、进度条全部平铺，窄屏高密度挤压 | `ui/favorites/FavoritesComponents.kt:395-427`；`ui/search/SearchResults.kt:220-297` | `MediaListRow` 同时开放 subtitle/status/metadata/tags 槽位，调用方全填 | 精简行信息：默认只保留标题 + 一条描述 + 尾部操作；标签折叠为单个「+N」或省略；观看状态与进度条合并为一种表达。由 **W0 `MediaListRow` 规范**统一 | W2 |
| L-14 | 搜索结果行 metadata 单独显示「视频 / 音频」，与缩略图/类型图标重复 | `ui/search/SearchResults.kt:203-208,277-285` | 旧信息布局遗留 | 删除 metadata 类型行，类型只在缺失缩略图时以占位图标表达 | W2 |

### C. 收藏

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-15 | 收藏行尾更多按钮无 tooltip | `ui/favorites/FavoritesComponents.kt:253-264` | 未传 `tooltip` | 补 `tooltip = actionsLabel` | W2 |
| L-16 | 多选条「取消收藏」主按钮用 `StarBorder` 图标，读起来是「收藏」；与行菜单「取消收藏」用实心 `Star` 不一致 | `ui/favorites/FavoritesComponents.kt:525-533` | 未建立一图标一义映射 | 取消收藏改用带斜线星标或 `DeleteOutline`/`Remove` 图标，或无图标纯文字；沉淀到 **W0 图标语义表** | W2 |
| L-17 | 多选操作栏把破坏操作「取消收藏」做成强调色主按钮，「播放所选」只做成无底色图标按钮，权重倒置 | `ui/favorites/FavoritesComponents.kt:525-548` | 未按频率与语义分配按钮层级 | 播放所选用主按钮（胶囊），取消收藏用次要/破坏文字按钮；按 **W0 按钮规范** | W2 |
| L-18 | 多选操作栏插在顶栏下方并实测高度写全局 `AppTopBarObstruction.extraHeightDp`，大字号下换行挤压 | `ui/favorites/FavoritesScreen.kt:416-422,450-509`；`ui/favorites/FavoritesComponents.kt:486-550` | 多选栏放顶部，需手动与全局横幅避险耦合 | 改为底部贴底的 **W0 `SelectionActionBar`**（跳过底部安全区），移除 `AppTopBarObstruction` 写入 | W2 |
| L-19 | 收藏顶栏菜单触发按钮用 `PlayArrow` 图标，但点击打开的是菜单（播放全部/随机/导出/清空） | `ui/favorites/FavoritesScreen.kt:525-580`（`triggerIcon = AppIcons.PlayArrow`） | 用「播放」图标承载「更多菜单」语义 | 菜单触发器换 `MoreVert`；想突出播放则放主按钮「播放全部」+ 更多菜单放低频项 | W2 |
| L-20 | 清空全部收藏只有确认弹窗、无撤销 | `ui/favorites/FavoritesScreen.kt:227-276`；`ui/favorites/FavoritesViewModel.kt:560-577` | 批量写库前未保存可撤销快照 | 执行前拷出 `ids`，成功后发带「撤销」的 Snackbar，撤销调用 `setFavoriteBatch(ids, true)`；删掉确认弹窗。需要 **W0 撤销基础设施** | W2 |
| L-21 | 长按行进入多选无任何触屏提示，且其他列表长按无行为，交互不一致 | `ui/favorites/FavoritesComponents.kt:372-381`（`combinedClickable`） | 长按语义只在无障碍标签存在 | 统一 **W0 列表行长按规范**（如长按统一弹出该行菜单，收藏页再提供「进入多选」；或首次多选时给轻提示）；补触觉反馈 | W2 |
| L-22 | 收藏筛选 FlowRow 与右侧排序按钮并排，标签多或大字号时芯片换行被挤压 | `ui/favorites/FavoritesScreen.kt:699-727` | 筛选区与排序共享一行 | 标签筛选独立一行，类型芯片与排序同一行；复用 **W0 `FilterChipBar`** | W2 |

### D. 搜索

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-23 | 最近搜索删除按钮用 `Close`（X），输入框清除按钮也是 `Close`，同一图标两种语义 | `ui/search/SearchScreen.kt:702-713` 与 `791-801` | 图标一义多用的典型 | 历史删除改 `DeleteOutline` 或「从历史移除」专用图标；输入框清除保留 `Close`；写入 **W0 图标语义表与门禁** | W2 |
| L-24 | 清空搜索历史只有确认弹窗、无撤销（单条删除反倒有撤销） | `ui/search/SearchScreen.kt:573-617`；`ui/search/SearchViewModel.kt:526-530` | `clearHistory` 主动清空 `removedHistorySnapshots`，未做整体快照 | 清空前保存整份历史列表，成功后发可撤销 Snackbar，撤销写回 `persistHistory(snapshot)`。需要 **W0 撤销基础设施** | W2 |
| L-25 | 搜索页手写 `SnackbarHostState` 展示循环、`SearchSnackbarJobHolder` 和撤销分派，与共享 `AppUndoSnackbarHost/showAppUndoSnackbar` 重复；`AppUiUndoAction` 已生成却未使用 | `ui/search/SearchScreen.kt:308-344,742-745`；`ui/search/SearchViewModel.kt:137-161` | 未接入 W0 统一提示通道 | 改用 **W0 统一提示/撤销通道**，删除本页手写 Job 持有器与 when 分派 | W0 |
| L-26 | 同一「空媒体库」状态两处图标不同：Idle 分支用 `Search`，无结果分支用 `SearchOff` | `ui/search/SearchScreen.kt:469-481` 与 `876-888` | 两条空态分支各自选图标 | 统一用 `SearchOff`（空库）与 `Search`（仅引导）之一，按 **W0 空态规范** | W2 |
| L-27 | 搜索结果行尾更多按钮无 tooltip | `ui/search/SearchResults.kt:135-147` | 未传 `tooltip` | 补 `tooltip = actionsLabel` | W2 |

### E. 标签

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-28 | 标签行编辑/删除按钮、标签搜索清除按钮均无 tooltip | `ui/tags/TagsComponents.kt:84-96,182-209` | 未传 `tooltip` | 补 `tooltip`（编辑/删除带标签名，清除=清除搜索） | W2 |
| L-29 | 删除标签同时有确认弹窗与撤销 Snackbar，双重门禁 | `ui/tags/TagsScreen.kt:906-958`；`ui/tags/TagsViewModel.kt:201-274` | 删除已可撤销后仍保留旧确认流程 | 去掉确认弹窗，点击删除直接执行并抬升撤销 Snackbar；按 **W0 破坏操作规范**（有撤销则不再二次确认） | W2 |
| L-30 | 页顶部两个 `AppOutlinedTextField`（新建 + 搜索）上下堆叠；新建输入框与按钮同排，`supportingText`/错误撑高后按钮顶对齐留白不均 | `ui/tags/TagsScreen.kt:332-385,441-445` | 输入区未统一设计；错误/计数占据输入框下方空间 | 新建改为单一输入框 + 内联「创建」图标按钮（错误显示在输入框下方且按钮垂直居中对齐），或移到顶栏/弹层；搜索框作为列表过滤器贴近列表；按 **W0 输入组件规范** | W2 |
| L-31 | 合并弹窗单选列表用 M3 `RadioButton`，与其他页 `ChoiceChip`/自绘 `SelectionMarker` 风格不一；编辑弹窗点「合并」先关编辑再开合并，形成弹窗链 | `ui/tags/TagsScreen.kt:805-856,522-545` | 缺少统一单选组件与单层弹层结构 | 单选统一到 **W0 单选组件**，合并/编辑放入同一可下滑底部弹层分步切换 | W2 |

### F. 首页

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-32 | 首页顶栏三个无文字图标（搜索 / 加号 / 链接），加号表示「导入文件夹」语义过宽（易读成新建） | `ui/home/HomeScreen.kt:480-533`（`AppIcons.Add`） | 未建立一图标一义；顶栏塞三个入口 | 「导入文件夹」改 `FolderOpen` 或新增 Lucide `FolderPlus`；低频的导入/网络媒体收进一个菜单或保留空态主按钮；按 **W0 顶栏规范** | W2 |
| L-33 | 首页最近播放轨道标题尾直接放「查看全部」「清空」两个文字按钮，清空破坏操作直出；且历史页也能清空（入口重复） | `ui/home/HomeRails.kt:92-101,125-167` | 轨道头未按频率收敛 | 轨道头只留「查看全部」，「清空」收进轨道更多菜单；或首页删掉清空只保留历史页入口 | W2 |
| L-34 | 清空最近播放确认弹窗 + 撤销 Snackbar 双重门禁 | `ui/home/HomeDialogs.kt:63-107`；`ui/home/HomeScreen.kt:276-285` | 旧确认流程叠加新撤销能力 | 去掉 `ClearRecentDialog`，直接执行并展示可撤销 Snackbar | W2 |
| L-35 | 移除文件夹确认弹窗 + 撤销 Snackbar 双重门禁 | `ui/home/HomeDialogs.kt:109-178`；`ui/home/HomeScreen.kt:297-307` | 同上 | 去掉 `DeleteFolderDialog`，直接执行并展示可撤销 Snackbar（保留文案说明） | W2 |
| L-36 | 合并文件夹到父级不可撤销（brief A2 点名必做） | `ui/home/HomeScreen.kt:344-371`；`ui/home/HomeViewModel.kt:391-427`；`MediaRepository.mergeGroupIntoParent`（`data/MediaRepository.kt:452`） | 数据层只做迁移，未产出逆向快照 | 在 `MediaRepository.mergeGroupIntoParent` 前快照被删除的子文件夹行与条目原地路径，成功后发可撤销 Snackbar，撤销还原；需要 **W0 撤销基础设施** + **W4 文件夹数据层**实现 | W2 |
| L-37 | 展开父文件夹为子文件夹不可撤销 | `ui/home/HomeScreen.kt:321-342`；`ui/home/HomeViewModel.kt:429-466`；`MediaRepository.expandFolderIntoChildren`（`data/MediaRepository.kt:461`） | 同上 | 同 L-36：快照父文件夹与条目路径，或撤销时调用合并还原；需要 **W0 撤销基础设施** + **W4** | W2 |
| L-38 | 文件夹卡更多按钮无 tooltip | `ui/home/HomeComponents.kt:307-334` | 未传 `tooltip` | 补 `tooltip = folderActionsLabel` | W2 |
| L-39 | 续播 Hero 右上目录按钮无 tooltip，`FolderOpen` 图标在封面上仅靠语义描述才能理解是「打开所在目录」 | `ui/home/HomeHeroCard.kt:173-187` | 未传 `tooltip`，语义模糊 | 补 `tooltip = openFolderLabel`；必要时图标旁加「目录」文字 | W2 |
| L-40 | Hero 主/次按钮用 `AppClickableSurface` 自绘（`HeroPrimaryButton` 私有），绕过 `AppPrimaryButton/AppSecondaryButton`，圆角与高度规范与其他页漂移；次按钮透明底对比度全靠遮罩 | `ui/home/HomeHeroCard.kt:251-290,298-333` | 封面场景缺统一「onMedia」按钮变体 | 由 **W0 提供 onMedia 按钮变体**（主/次对比度与无障碍焦点环），Hero 复用 | W0 |
| L-41 | 网络媒体表单写盘失败用 `Toast`，不可滑动关闭且与其他页 Snackbar/内联错误不一致 | `ui/home/NetworkMediaDialog.kt:283-287` | 遗留 Toast 通道 | 全部改走 **W0 统一提示通道**（弹层内 Snackbar 或内联错误） | W2 |
| L-42 | 网络媒体历史行编辑/收藏/删除三个 48dp 图标按钮无 tooltip，窄屏/大字号才堆叠 | `ui/home/NetworkMediaDialog.kt:966-1019` | 未传 `tooltip`；操作全直出 | 三个按钮补 tooltip，至少删除收进行尾更多菜单；按 **W0 列表行操作规范** | W2 |
| L-43 | 网络媒体「清空最近」只弹确认弹窗无撤销，而同列表单条删除有撤销，口径不一 | `ui/home/NetworkMediaDialog.kt:598-651,620-637`；`ui/home/NetworkMediaHistory.kt:324` | 清空路径未做快照 | 清空前保存被移除的非收藏条目，成功后发可撤销 Snackbar 并原样恢复；删除确认弹窗。需要 **W0 撤销基础设施** | W2 |
| L-44 | 网络媒体底部弹层里再叠 `AppAlertDialog`（编辑、清空确认），形成弹层上再弹窗 | `ui/home/NetworkMediaDialog.kt:341-351,598-651,726-829` | 底部弹层缺少内联二级编辑态 | 用 **W0 底部弹层内二级页/内联展开规范**，编辑与清空确认改为弹层内状态切换 | W2 |

### G. 全局机制（A1/A3/A4/A5）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法（具体到可编码） | 归属 |
|---|---|---|---|---|---|
| L-45 | 范围内触觉反馈为 0：所有点击、选择切换、破坏操作均无震动分档（A4） | 例：`ui/favorites/FavoritesComponents.kt:372-381`；`ui/history/HistoryRowMenu.kt:64-80`；`ui/home/HomeComponents.kt:233-238`（全范围 grep 无 `hapticFeedback`） | 共享组件未内置触觉 | **W0 提供 `AppHaptics`**（普通点击/选择切换/主操作/破坏四档，遵循系统触觉开关），挂到 `AppFocusIconButton`、`AppClickableSurface`、`MediaListRow`、`ChoiceChip`、`AppDropdownMenuItem`、`AppTextButton`、`AppPrimaryButton` | W0 |
| L-46 | 范围内无任何 spring/`AnimatedVisibility`/`Crossfade`；加载/错误/空态/列表硬切，选中态、菜单、弹层均无统一动效（A5） | 例：`ui/history/HistoryScreen.kt:343-532`；`ui/favorites/FavoritesScreen.kt:605-813`；`ui/home/NetworkMediaDialog.kt:146-164` | 无动效 token 与共享过渡 | **W0 提供动效 token**（120–220ms spring，位移+淡入，同元素状态过渡）与共享过渡封装（列表项入场、状态区切换、选中态），各页接入 | W0 |
| L-47 | 全部提示对话框均为 M3 `AlertDialog` 强制模态、不可下滑关闭，且每处重复 4 行 shape/containerColor/textContentColor/titleContentColor 样板（A3） | `ui/history/HistoryScreen.kt:193-200`；`ui/history/HistoryMediaItemRow.kt:127-134,175-182`；`ui/favorites/FavoritesScreen.kt:229-236`；`ui/search/SearchScreen.kt:574-581`；`ui/tags/TagsScreen.kt:610-617,748-755,914-921`；`ui/home/HomeDialogs.kt:69-76,127-134,213-220,358-365`；`ui/home/NetworkMediaDialog.kt:599-606,726-733` | 无统一确认/弹层组件，各页手写 | **W0 提供统一 `AppConfirmSheet`（可下滑/左右滑动关闭的底部弹层，参数内部固定）** 与输入弹层；各页替换并删除样板参数 | W0 |
| L-48 | 提示通道分裂：历史/收藏用共享 `showAppUndoSnackbar`+`AppUndoSnackbarHost`，搜索/标签/首页各自手写 `SnackbarHostState`+Job 持有器+消息 when 分派 | `ui/history/HistoryScreen.kt:126-137`；`ui/favorites/FavoritesScreen.kt:125-155`；对照 `ui/search/SearchScreen.kt:308-344`、`ui/tags/TagsScreen.kt:128-153`、`ui/home/HomeScreen.kt:192-230` | 共享提示层只被部分页面采用 | **W0 统一提示与撤销通道**（单一消息模型、支持撤销与动作），五页全部接入，删除手写循环与持有器 | W0 |
| L-49 | Snackbar 均未提供上滑/左右滑动关闭（A3） | `ui/history/HistoryScreen.kt:306`；`ui/favorites/FavoritesScreen.kt:448`；`ui/search/SearchScreen.kt:354`；`ui/tags/TagsScreen.kt:304`；`ui/home/HomeScreen.kt:236` | 共享 Snackbar Host 未接入滑动消失 | 在 **W0 `AppUndoSnackbarHost`/统一提示层** 内置 `SwipeToDismissBox`（上下左右任一方向滑动关闭，不阻塞），各页复用 | W0 |

## W0 基座需要提供的能力（归纳）

| 能力 | 被哪些条目依赖 |
|---|---|
| 统一撤销基础设施（快照注册、定向撤销、进程重建回退策略） | L-04、L-05、L-06、L-20、L-24、L-36、L-37、L-43 |
| 统一提示/撤销通道 + 可滑动关闭 Snackbar | L-07、L-25、L-41、L-48、L-49 |
| 可下滑关闭底部弹层 `AppConfirmSheet` / 输入弹层 | L-04、L-31、L-44、L-47 |
| 触觉 `AppHaptics` 四档并内置到共享控件 | L-45（及所有可点击控件） |
| 动效 token 与共享过渡封装 | L-46 |
| A1 长按说明门禁（扫全部图标按钮缺 tooltip 即失败） | L-01、L-03、L-15、L-27、L-28、L-38、L-39、L-42 |
| 严格字阶与列表行/顶栏/筛选条/多选条/按钮/单选/空态/图标语义规范 | L-09、L-12、L-13、L-16、L-17、L-18、L-22、L-23、L-26、L-30、L-32、L-40 |
