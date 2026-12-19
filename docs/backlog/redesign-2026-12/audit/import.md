---
meta:
  scope: ui/importflow/、ui/folder/ 及直接依赖的 data/、domain/ 中导入、合并、移除相关代码
  branch: redesign/w0-foundation
  mode: 只读审计（未修改源码，未运行构建/测试）
  standard: docs/backlog/redesign-2026-12/00-brief.md 第 1 节设计方向、第 2 节 A 段与 E 段
  created: 2026-12-19
---

# 导入与文件夹管理设计审计

## 0. 总览

| 项目 | 数量 |
|---|---|
| 问题总数 | 29 |
| W0 基座 | 7 |
| W4 导入与文件夹 | 20 |
| W5 集成 | 2 |

- 范围：`ui/importflow/` 全部文件、`ui/folder/` 全部文件、`data/` 与 `domain/` 中被它们直接依赖的导入、文件夹整理、移除与快照代码。
- 标准：层级、控件重复、强制弹窗、不可逆操作、图标语义、布局挤压、动效、长按说明、触觉反馈、导入步骤与等待态。
- 只读结论：所有问题均对照源码行号确认，未执行构建与测试。

## 1. 必须确认的事实

### 1.1 把导入的文件夹合并到父级

| 项 | 结论 | 证据 |
|---|---|---|
| 入口 | `MediaRepository.mergeGroupIntoParent` 直接委托 `MediaFolderOrganizationDelegate.mergeGroupIntoParent` | `data/MediaRepository.kt:452-455`；`data/MediaFolderOrganizationDelegate.kt:24-87` |
| 是否事务 | **否**。未包 `folderDao.runImportTransaction`，无 `@Transaction`。按顺序执行 `getAll`、`insert`、`getByFolder`、逐条 `moveToFolder`、逐个子文件夹 `deleteFolderRow` | `data/MediaFolderOrganizationDelegate.kt:30,40,54,62,70`；对比导入事务 `data/MediaImportDelegate.kt:39` |
| 失败后果 | 任一步抛错被捕获后返回 `DATABASE_ERROR`，此前写入不回滚，可能留下半迁移状态（部分条目已迁移、部分子文件夹已删除） | `data/MediaFolderOrganizationDelegate.kt:78-86`；`data/MediaRepositoryModels.kt:87` 注释声称“事务或迁移过程”与实际不符 |
| 是否真删记录 | **是**。删除子文件夹行 `imported_folders`；媒体条目只改归属与路径，不删条目、不动原始文件 | `data/MediaFolderOrganizationDelegate.kt:70`；`data/ImportedFolderDao.kt:44-45`；`data/MediaItemDao.kt:103-107` |
| 涉及的表与 DAO | `imported_folders`（`ImportedFolderDao.getAll/getBySourcePath/insert/deleteFolderRow`）；`media_items`（`MediaItemDao.getByFolder/moveToFolder`） | `data/ImportedFolderDao.kt:29-36,44-45`；`data/MediaItemDao.kt:100-107` |
| 媒体项与进度 | 媒体项仅 `folderId/relativePath/parentPath` 三列被改写，`id` 与 `uri` 不变；因此 `positionMs/lastPlayedAt/isFavorite/isHidden`、`media_tags`、外挂字幕/歌词关联均不变。`media_resume_states` 的 `pathKey`（sourcePath + relativePath）会随路径变化而失配，但代码未处理 | `data/MediaItemDao.kt:103-107`；`data/MediaItemEntity.kt:37-56`；`data/MediaResumeLedger.kt:109` |
| 撤销需要的数据 | ① 被真删的每个子文件夹整行 `ImportedFolderEntity(id,name,sourcePath,importedAt)`；② 每个被迁移条目的旧 `(id, folderId, relativePath, parentPath)`；③ 合并前父文件夹是否存在，以及本次新建父文件夹的 `id`（撤销时若其为空则删除）；④ 事务快照本身（当前无持久化表） | `data/ImportedFolderEntity.kt:18-24`；`data/MediaItemDao.kt:103-107`；`data/MediaFolderOrganizationDelegate.kt:36-51` |

### 1.2 目录批量移除

| 项 | 结论 | 证据 |
|---|---|---|
| 入口 | `SelectionActionBar` 移除按钮 → `RemoveSelectedMediaDialog` 确认 → `FolderMediaActionController.removeSelectedMedia/removeMediaIds` → `MediaRepository.removeMediaByIds` | `ui/folder/FolderScreen.kt:1229-1239`；`ui/folder/FolderScreen.kt:361-373`；`ui/folder/FolderMediaActionController.kt:226-258`；`data/MediaRepository.kt:501-524` |
| 是否事务 | **否**。按 400 条分块逐块执行 `DELETE`，无外层事务；中途失败会部分删除。删除前先写恢复账本 | `data/MediaRepository.kt:510-514`；`data/MediaItemDao.kt:126-127` |
| 涉及的数据范围 | ① `media_items` 按 id 删除；② `media_tags` 外键级联删除；③ `media_resume_states` 按 pathKey upsert 恢复账本（字段 `pathKey/positionMs/lastPlayedAt/isFavorite/isHidden/tagNames/updatedAt`）；④ 缩略图缓存删除（可重建）；⑤ `subtitle_associations` 与 `lyrics_associations`（SharedPreferences）按 URI 整条删除；⑥ `tags` 表本身不删（可能留下无关联标签） | `data/MediaRepository.kt:506-523`；`data/MediaTagCrossRef.kt:18-28`；`data/MediaResumeLedger.kt:90-129`；`data/ThumbnailStore.kt` 说明；`data/SubtitleAssociationStore.kt`、`data/LyricsAssociationStore.kt` 说明 |
| 撤销快照现状 | ViewModel 内存持有 `MediaUndo`：完整 `MediaItemEntity` 列表、按媒体 id 的标签 id 集合、按 URI 的字幕/歌词关联快照；仅保留最近一批，进程被杀即丢失。撤销分三段恢复，非事务；`restoreMediaAssociations` 返回值被丢弃 | `ui/folder/FolderMediaActionController.kt:28-31,239-283`；`ui/folder/FolderUiState.kt:36-41`；`data/MediaRepository.kt:542-545` |
| 撤销需要的数据 | 完整 `MediaItemEntity`：`id/folderId/uri/title/fileName/mediaType/durationMs/sizeBytes/relativePath/parentPath/addedAt/positionMs/lastPlayedAt/isFavorite/isHidden`；`tagIdsByMedia: Map<Long, Set<Long>>`；`MediaAssociationSnapshot`（`subtitlesByUri: Map<String, SubtitleAssociation>`、`lyricsByUri: Map<String, String>`）；另需清理删除时写入 `media_resume_states` 的账本项 | `data/MediaItemEntity.kt:37-56`；`data/MediaRepositoryModels.kt:24-40`；`ui/folder/FolderUiState.kt:36-41` |

补充对比：移除整个导入文件夹（`deleteFolder`，入口在 `ui/home`，不在本次 UI 范围）在删除前先快照目录、条目、标签与外挂关联，并先删缩略图/字幕/歌词关联，再执行 `@Transaction deleteFolderWithItems`；若删除事务抛错，外挂关联已被提前删除。撤销 `restoreRemovedFolder` 的数据库恢复在单事务内，但外挂关联写回在事务提交后，失败仅记日志仍返回 `true`。证据：`data/MediaRepository.kt:365-397,403-446`；`data/ImportedFolderDao.kt:47-51`。

### 1.3 导入流程步骤、强制弹窗与不可跳过等待

核心步骤 6 步（第 5 步可选）：

| 步骤 | 内容 | 是否可跳过/取消 | 证据 |
|---|---|---|---|
| 1 权限门 | 未授权时展示整屏 `PermissionContent`：主按钮“允许访问媒体”、次按钮“跳过”（返回上一页）；永久拒绝改为“打开系统设置” + 跳过。申请结果分 RESCAN/NO_CHANGE/DENIED/PERMANENTLY_DENIED | 必须经过权限页；可点“跳过”离开；系统权限弹窗本身不可绕过 | `ui/importflow/ImportScreen.kt:290-298,361-449`；回调判定 `163-201,335-347` |
| 2 扫描 | 授权后 `LaunchedEffect(permissionLevel)` 调 `loadCandidates()`；首次/强制扫描整屏 `DelayedLoadingIndicator` + 阶段与已读取数 + “取消扫描”按钮；取消后进入“已取消”空态可重扫；已有目录树扫描失败在内容区常驻错误条 + 重试 | 首次扫描全屏等待可取消（`cancelScan`）；已有树时不阻塞页面 | `ui/importflow/ImportScreen.kt:236-240,675-765,838-866`；`ui/importflow/ImportViewModel.kt:247-355` |
| 3 浏览目录 | 顶栏（搜索、刷新）；受限访问横幅；面包屑；当前文件夹卡；子文件夹分组行（勾选 + 进入）；直属媒体只读行；搜索输入/搜索结果 | 非阻塞 | `ui/importflow/ImportScreen.kt:599-629,830-1044` |
| 4 选择文件夹 | 勾选归一化为互不嵌套集合；选中数 >0 时底栏出现：摘要、已选名称预览、“管理”、主按钮“导入到媒体库” | 非阻塞 | `ui/importflow/ImportViewModel.kt:407-429`；`ui/importflow/ImportScreen.kt:631-668`；`ui/importflow/ImportComponents.kt:117-228` |
| 5 已选清单（可选） | 底栏“管理”打开 `AppAlertDialog`，逐行显示相对路径与“移除” | 用户主动打开；居中阻塞弹窗，无下滑关闭 | `ui/importflow/ImportScreen.kt:1048-1122` |
| 6 执行导入 | 主按钮调用 `importSelected` → 应用级作用域 `startImportFolders` → `MediaImportDelegate.importFolders` 单事务落库；期间 `isImporting` 禁用勾选/进入/搜索，底栏按钮 loading；`root == null` 时整屏“正在导入”；成功回调 `onImported` 返回首页 | 不可取消，无进度数，无步骤提示 | `ui/importflow/ImportViewModel.kt:431-459`；`ui/importflow/ImportScreen.kt:250-254,507-516,675-705`；`ui/importflow/ImportComponents.kt:213-225`；`data/MediaImportDelegate.kt:36-92` |

强制弹窗与不可跳过等待汇总：
- 系统媒体权限弹窗：`ImportScreen.kt:280-289`（仅此一处强制系统弹窗）。
- 首次/强制扫描整屏等待（可取消）：`ImportScreen.kt:675-705`，取消按钮 `695-701`。
- 导入执行等待（不可取消、无进度条、无取消入口）：`ImportViewModel.kt:431-459`、`ImportComponents.kt:213-225`。
- 其余弹窗均用户主动触发：已选清单 `ImportScreen.kt:1048-1122`；文件夹侧确认弹窗 `FolderConfirmDialogs.kt:65,125,190`、播放列表确认 `FolderPlaylistImportDialog.kt:122`、重命名 `RenameMediaDialog.kt:97`、标签底部弹层 `FolderTagDialog.kt:146`。

## 2. 问题清单

### 2.1 不可逆操作与数据事务

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-01 | 合并导入文件夹到父级非事务、直接真删子文件夹行、无快照无撤销 | `data/MediaFolderOrganizationDelegate.kt:24-87`（关键 `70`）；`data/MediaRepository.kt:452-455` | 多次 DAO 调用未包事务；没有合并快照模型 | 在单事务内执行并生成 `MergedFolderSnapshot`（子文件夹整行、迁移条目旧 folderId/relativePath/parentPath、父文件夹是否新建）；返回可撤销提示；撤销时重插文件夹、恢复三项字段、删除新建且为空的父文件夹；依赖 W0 事务化快照/撤销存储 | W4 |
| I-02 | 批量移除非事务、分块删除；撤销分段恢复且忽略关联恢复失败 | `data/MediaRepository.kt:501-524`；`ui/folder/FolderMediaActionController.kt:239-283` | 分块删除无外层事务；撤销按“条目→标签→关联”三次写库；未清理 `media_resume_states` | 删除放入单事务；撤销用单事务快照恢复；检查并反馈 `restoreMediaAssociations` 结果；清理删除前写入的账本项 | W4 |
| I-03 | 移除导入文件夹与撤销存在非原子步骤：删记录前已清外挂关联；撤销时关联写回失败仍报成功 | `data/MediaRepository.kt:383-388,403-446`（`436-440`） | 快照清理与数据库删除顺序倒置；恢复返回值被日志吞掉 | 先提交删除事务再清缓存/关联，或统一在事务快照内完成；关联恢复失败应返回失败并保留可重试快照 | W4 |
| I-04 | 重置观看进度、标记已看直接覆盖进度且无撤销；重置更会清空 `lastPlayedAt` | `ui/folder/FolderMediaActionController.kt:101-162`；`data/MediaItemDao.kt:209-214`；`ui/folder/FolderScreen.kt:1240-1261` | 只做了确认弹窗，没有进度快照；A2 明确要求“重置观看进度”可真正恢复 | 操作前快照每条的 `positionMs/lastPlayedAt`；成功后发可撤销提示，撤销写回原值；依赖 W0 撤销通道与仓库批量恢复 API | W4 |
| I-05 | 撤销快照只在 ViewModel 内存单槽，仅保留最近一批，进程重建即丢失；恢复非事务 | `ui/folder/FolderMediaActionController.kt:28-31,264-283`；`ui/folder/FolderUiState.kt:36-41` | 撤销是页面级内存状态，没有可持久化撤销管理器 | W0 提供可持久化撤销栈（SavedState 或数据库快照表 + 统一 UndoManager，按快照 N 条 TTL，进程重建可恢复） | W0 |
| I-06 | 破坏性操作确认与撤销策略不一致：移除既确认又撤销，隐藏只撤销，标记已看只确认无撤销，合并无确认无撤销 | `ui/folder/FolderScreen.kt:1229-1261,361-373`；`ui/folder/FolderMediaActionController.kt:180-199` | 没有全局“可逆即免确认、不可逆必确认且可恢复”的规则 | W0 定统一操作策略并抽组件；W4 按策略收敛：可撤销操作直接执行 + 撤销，不可逆操作先快照再确认 | W4 |

### 2.2 弹窗、提示与等待态

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-07 | 本范围 6 处对话框全部是 Material3 `AppAlertDialog` 居中阻塞样式，只能点外部/返回关闭，无下滑或左右滑关闭，且用 `MaterialTheme.shapes.extraLarge` | `ui/folder/FolderConfirmDialogs.kt:65,125,190`；`ui/folder/FolderPlaylistImportDialog.kt:122`；`ui/folder/RenameMediaDialog.kt:97`；`ui/importflow/ImportScreen.kt:1050` | 没有按 A3 建立可下滑关闭的底部弹层基座，直接复用 M3 AlertDialog | W0 提供统一 `AppBottomSheet`/`AppConfirmSheet`（支持下滑/左右滑关闭、非阻塞、统一圆角与发丝描边）；确认类、管理类、列表类改底部弹层，输入类保留但统一容器；W4 替换本范围 6 处 | W0 |
| I-08 | 提示通道双轨：Import 直接调 M3 `snackbarHostState.showSnackbar`，Folder 走 `showAppUndoSnackbar` 映射层；两套时长、动作与关闭手势不统一 | `ui/importflow/ImportScreen.kt:183-192,242-247`；`ui/folder/FolderMessages.kt:18-39` | 没有统一通知宿主与撤销动作模型 | W0 提供统一 `AppNoticeHost`（可滑走、支持撤销回调、队列与时长 token、纯文本与资源双入口）；Import 全部接入 | W0 |
| I-09 | 导入执行期只有按钮 loading，无进度数、无步骤提示、无取消导入；无目录树时整屏“正在导入”无法退出 | `ui/importflow/ImportScreen.kt:675-705`；`ui/importflow/ImportViewModel.kt:431-459`；`ui/importflow/ImportComponents.kt:213-225` | 后台导入没有进度回调与取消令牌；等待态缺少可感知反馈 | W0 提供统一进度组件；`MediaImportDelegate` 按文件夹/条目上报进度并支持取消；W4 接入按钮与整屏等待态 | W4 |
| I-10 | 扫描失败条、导入失败、权限永久拒绝统一用中性 `Info` 图标 + `textSecondary`，与提示/成功无视觉区分；权限软拒绝却用 WARNING，标签错误用 ERROR | `ui/importflow/ImportComponents.kt:89-114`；`ui/importflow/ImportScreen.kt:409-412,423-427,838-866,659` | 错误严重度被压平为单一中性消息组件 | W0 定义错误/警告/提示/成功四档语义 token（图标、颜色、liveRegion）；W4 按语义选用，错误与不可恢复状态使用错误档 | W4 |

### 2.3 层级、布局与重复控件

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-11 | 多选态同时隐藏顶栏目录名、列表头面包屑与双窗格左栏面包屑，用户不知道在哪个目录多选 | `ui/folder/FolderScreen.kt:609-610,683-693`；`ui/folder/FolderDualPane.kt:205-218` | 多选顶栏把标题整体替换为“已选 N 项”，面包屑只在非多选显示 | 多选顶栏副标题保留当前目录相对路径，或列表头保留精简面包屑；单栏与双窗格一致 | W4 |
| I-12 | 文件夹工具栏把排序菜单、视图切换图标、筛选按钮（含“筛选 · N”）与“选择”文字挤在固定单行，窄屏/大字号英文下会挤压截断 | `ui/folder/FolderScreen.kt:874-948` | 低频与高频操作平铺一行，无换行策略 | 排序/视图/筛选收进一个“排序与筛选”入口或改用 `FlowRow` 换行；高频仅留搜索、“选择” | W4 |
| I-13 | 多选操作栏同时出现全选、时长、收藏主按钮、重命名、标签、更多、移除 7 类元素，`FlowRow` 换行使高度变化并实时改写顶栏避让高度，顶栏会随选择状态抖动 | `ui/folder/FolderSelectionActionBar.kt:116-346`；`ui/folder/FolderScreen.kt:459-465,697-704` | 操作未按频率收敛，操作栏高度不固定 | 主操作直出（收藏/标签/移除），低频（重命名、标记已看/未看、隐藏）收进更多；固定栏高或使用稳定的两行布局 | W4 |
| I-14 | 导入底栏同时堆叠文件夹数、媒体数、预计大小、已选名称预览、“管理”与主按钮；“管理”弹窗又重复展示同一清单 | `ui/importflow/ImportComponents.kt:130-226`；`ui/importflow/ImportScreen.kt:1048-1122` | 底栏承载汇总与清单入口双层信息，未做减法 | 底栏只留一行“已选 N 个文件夹 · M 项媒体 · 大小”，移除名称预览行；清单入口与内容改为底部弹层 | W4 |
| I-15 | 导入页“当前文件夹”卡与普通子文件夹行使用同一标题字阶（`titleMedium`）和副标题字阶（`bodySmall`），仅靠底色区分层级；计数在卡内为双行大数字、在行内为 meta 文本，控件不统一 | `ui/importflow/ImportComponents.kt:415-511,539-663` | 缺少统一字阶 token 与列表项变体规范 | 当前文件夹提升为页面级标题（如 22 档）或并入 SectionHeader；子行降一级；计数统一为同一元信息槽；依赖 W0 字阶 token | W4 |
| I-16 | 受限访问提示在横幅内给“选择更多视频”和“去设置”，无媒体空态再给“选择更多视频 / 去设置 / 重新扫描”三按钮并列；横幅在列表与搜索结果重复实现 | `ui/importflow/ImportComponents.kt:232-288`；`ui/importflow/ImportScreen.kt:797-816,940-949`；`ui/importflow/ImportSearchResults.kt:129-137` | 同一问题多处补救，按钮层级未收敛 | 横幅只保留主操作“选择更多视频”和次级“去设置”；空态保留一个主操作 + 一个次级链接；抽取单一横幅组件复用 | W4 |
| I-17 | 单栏列表头与双窗格右栏在筛选面板展开时，同时显示筛选摘要行与已高亮的筛选芯片，信息重复 | `ui/folder/FolderScreen.kt:621-630,639-665,949-965` | 摘要行与芯片面板无互斥逻辑 | 筛选面板展开时隐藏摘要行；收起时才显示摘要 | W4 |
| I-18 | 进入多选存在两套入口：工具栏“选择”按钮与条目菜单“进入多选”，且菜单项名为“进入多选”却同时选中当前条目 | `ui/folder/FolderScreen.kt:932-947`；`ui/folder/FolderMediaItemMenu.kt:114-120`；`ui/folder/FolderMediaGridTile.kt:184-191` | 长按菜单与多选入口各自演化 | 统一为“选择”进入空多选 + 条目菜单项改名“选择此项”并说明会进入多选；或移除其中一套 | W4 |
| I-19 | 导入页与目录页各自实现一套搜索输入组件，自动聚焦、清除、IME 提交与焦点归还逻辑复制两份 | `ui/importflow/ImportSearchBar.kt:56-151`；`ui/folder/FolderSearchBar.kt:71-161` | 缺少共享搜索输入组件 | W0 提供 `AppSearchField`（label/placeholder/clear/autoFocus/IME/焦点归还）；两页复用，仅保留各自选项行 | W0 |
| I-20 | 双窗格在进入无子目录的叶目录时整块左栏消失，内容区宽度突变；搜索展开/激活时也整块消失 | `ui/folder/FolderScreen.kt:441-444` | 双窗格显隐条件绑定“当前目录是否有子文件夹”且无过渡 | 展开宽度下保持左栏（显示祖先/返回上级导航），或给宽度变化加 spring 过渡；依赖 W0 动效 token | W4 |
| I-21 | 网格视图里文件夹封面 16:9、媒体缩略图 16:10，相邻卡片同行高度不齐，视觉节奏不一致 | `ui/folder/FolderMediaItems.kt:82,130-136`；`ui/folder/FolderMediaGridTile.kt:203` | 两处比例常量各自独立，无统一卡片比例 token | 统一为同一卡片媒体比例 token（16:10 或 16:9），文件夹封面跟随 | W4 |

### 2.4 图标语义与可发现性

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-22 | 图标一图多义或语义不明：价签 `Sell` 表示标签；`SearchOff` 表示“扫描已取消”；`PlaylistPlay` 既做队列菜单触发器又表示“全部播放”，菜单内还放本地导出/导入（`FileDownload`/`FileUpload`）；无结果空态在导入用 `Search`、目录用 `SearchOff` | `ui/folder/FolderSelectionActionBar.kt:224`；`ui/importflow/ImportScreen.kt:753`；`ui/folder/FolderScreen.kt:791,800,818,825`；`ui/importflow/ImportSearchResults.kt:108`；`ui/folder/FolderContent.kt:190` | 图标直接取 `AppIcons` 无集中语义映射，播放队列菜单塞入播放列表文件操作 | W0 建立图标语义字典（一义一图标）并纳入门禁；W4 替换：标签用 Tag 图标或带文字按钮；选择/扫描状态用明确图标；把播放列表导出/导入从播放队列菜单拆出；空态图标统一 | W4 |
| I-23 | 网格卡在触屏下不显示收藏与更多操作按钮，只能靠长按弹菜单，操作不可发现；同数据的列表行始终显示行尾更多按钮 | `ui/folder/FolderMediaGridTile.kt:252-279`；`ui/folder/FolderMediaItems.kt:389-403` | 底部操作行仅在 TV/键盘输入显示 | 触屏网格卡也提供可见“更多”入口（角标或卡片底栏），或统一长按可发现性提示；与列表行口径一致 | W4 |
| I-24 | 扫描中顶栏刷新按钮仅禁用并改 contentDescription 为“正在扫描”，图标仍是 `Refresh`，视觉上不像加载中 | `ui/importflow/ImportScreen.kt:616-627` | 缺少加载态图标替换 | 扫描中切换为进度指示或明确禁用态样式（与 W0 进度组件一致） | W4 |

### 2.5 动效、触觉与长按说明

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-25 | 动效仅 2 处 `animateColorAsState` 使用 `tween(Emphasized)` 改背景色；多选顶栏切换、筛选面板显隐、底栏出现、导入列表状态切换均瞬时完成，无 spring、无位移+淡入、无同元素过渡 | `ui/importflow/ImportComponents.kt:439-443,572-576`；`ui/folder/FolderScreen.kt:683-731,949-965`；`ui/importflow/ImportScreen.kt:631-668` | 无统一动效 token 与过渡组件，直接写死 tween | W0 落地动效 token（spring、120–220ms、位移+淡入）与 `AnimatedContent`/共享显隐组件；W4 应用到多选、搜索、筛选、底栏、列表项 | W0 |
| I-26 | 本范围全部可点击控件无触觉反馈（`grep` 无 haptic 调用）；共享已有 `AppHaptics` 仅在播放器使用 | `ui/folder/FolderSelectionActionBar.kt:116-346`；`ui/folder/FolderMediaGridTile.kt:165-194`；`ui/importflow/ImportComponents.kt:415-663`；`ui/components/AppHaptics.kt` | 基础组件未统一挂触觉，页面各自无法枚举 | W0 将触觉四档（普通点击/选择切换/主操作/破坏操作）挂入 `AppClickableSurface`、`AppFocusIconButton`、`toggleable/combinedClickable` 封装并读取 `haptics_enabled`；W4 仅使用封装 | W0 |
| I-27 | 12 个 `AppFocusIconButton` 中仅 2 个传 `tooltip`；其余 10 个只有 contentDescription，满足读屏但不满足 A1 长按/悬停说明 | 缺 tooltip：`ui/importflow/ImportScreen.kt:601,618`；`ui/importflow/ImportSearchBar.kt:118`；`ui/folder/FolderSearchBar.kt:131`；`ui/folder/FolderSelectionActionBar.kt:186,208,231,325`；`ui/folder/FolderMediaItemMenu.kt:190,221`；已有：`ui/folder/FolderScreen.kt:843,909` | `tooltip` 是可选参数默认 null，没有门禁 | W0 将 `AppFocusIconButton` 的 tooltip 设为必填或通过语义自动取 contentDescription 作为长按提示，并加扫描门禁；W4 补齐以上 10 处 | W0 |

### 2.6 集成项

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| I-28 | 导入完成后的结果汇总由首页承接展示，需与统一提示/撤销样式联调；离开页面的 `ImportNotice` 文案格式化与首页消费路径不在本范围但影响闭环 | `ui/importflow/ImportScreen.kt:242-254`；`ui/importflow/ImportMessages.kt:16-86` | 导入页与首页/导航通过回调交接，样式未联调 | 合并进集成验收：统一 `AppNoticeHost` 展示导入汇总与失败通知，验证旋转/进程重建与返回首页路径 | W5 |
| I-29 | 首页的“合并到父级 / 拆分 / 移除导入”入口（`ui/home`）需接入本次数据层的事务快照与统一撤销提示 | `data/MediaRepository.kt:365-455`；`ui/home/HomeViewModel.kt`（不在本次审计范围） | 数据层改造后 UI 调用方尚未适配 | 在 W5 联调：首页合并、移除导入接入新快照 API 与可撤销提示，验证撤销真正恢复文件夹与条目 | W5 |

## 3. 按归属工作流统计

| 工作流 | 数量 | 编号 |
|---|---|---|
| W0 基座 | 7 | I-05、I-07、I-08、I-19、I-25、I-26、I-27 |
| W4 导入与文件夹 | 20 | I-01、I-02、I-03、I-04、I-06、I-09、I-10、I-11、I-12、I-13、I-14、I-15、I-16、I-17、I-18、I-20、I-21、I-22、I-23、I-24 |
| W5 集成 | 2 | I-28、I-29 |
| 合计 | 29 | |

## 4. 需 W0 基座先行提供的能力清单

| 能力 | 对应问题 | 说明 |
|---|---|---|
| 可持久化撤销管理器与事务化快照 API | I-05 | 支持进程重建恢复、多步栈、单事务恢复带标签与关联的媒体项、文件夹组织快照 |
| 可下滑关闭的底部弹层/确认组件 | I-07 | 替换 Material3 AlertDialog；统一圆角、发丝描边、关闭手势 |
| 统一通知宿主 `AppNoticeHost` | I-08 | 滑动关闭、撤销动作、队列与时长 token；Import 与 Folder 共用 |
| 共享搜索输入组件 `AppSearchField` | I-19 | 自动聚焦、清除、IME 提交、焦点归还一份实现 |
| 动效 token 与过渡组件 | I-25、I-20 | spring 120–220ms、位移+淡入、同元素过渡 |
| 触觉反馈封装与基础组件接入 | I-26 | 四档语义并遵循系统/应用触觉设置 |
| 长按说明必填与图标按钮门禁 | I-27 | 扫描全部 `AppFocusIconButton`，缺 tooltip 即失败 |
| 图标语义字典与语义化错误/状态消息档位 | I-22、I-10 | 一图一义映射；错误/警告/提示/成功四档 token |
