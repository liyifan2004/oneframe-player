# 架构说明

## 分层与依赖方向

```
ui (home / settings / importflow / folder / player / navigation / theme / components / notice / update)
        │  依赖 MediaRepository、UndoRepository、AppNoticeBus、ThumbnailStore、AppSettingsRepository、PlaybackEngine 与 domain 纯规则
        ▼
data (MediaRepository / MediaTagRepository / MediaBackupRepository / UndoRepository → ImportedFolderDao / MediaItemDao / TagDao / MediaResumeStateDao / UndoLogDao → Room v10)
     (MediaStoreScanner → ContentResolver)
     (ThumbnailStore → MediaMetadataRetriever + LruCache + cacheDir)
     (SubtitleAssociationStore / LyricsAssociationStore → SharedPreferences)
     (AppSettingsRepository → SharedPreferences；AppLanguageStore → 极小 app_language 单键小文件 + 进程内缓存；其他 AppPreferences 保存搜索/网络/导入/更新本地状态)
        │
playback (PlaybackEngine → ExoPlayer + GainAudioProcessor；PlaybackService → 前台通知 + WakeLock)
update (UpdateManager → StateFlow/安装引导；GitHubReleaseSource → ReleaseInfo；UpdateDownloader + UpdateDownloadSession → filesDir/updates APK 与续传会话；UpdateWorkers → WorkManager；UpdateNotification → 4100/4101 通知)
util (AppLog 统一日志门面，Android 侧捕获异常记录操作名、关键 id 与原始异常；AppLocale 统一按应用语言包装 Context)
        │
        ▼
domain（纯 Kotlin，无 Android 依赖）
  MediaType、MediaCandidate、NaturalOrder、PlaybackResumePolicy、MediaFolderTree、RelativeFolderTree、
  ContinueWatchingPolicy、PlayerControlMath（含 DoubleTapAction）、PlaybackSpeedPolicy、VolumeGainPolicy、
  SleepTimerPolicy、SpeedScopePolicy、ScreenLayoutPolicy、AppSettings 与 SettingsCodec、AppVersion
```

- **domain**：全部业务规则与设置模型；TDD 驱动，每个规则文件都有对应 JUnit 测试。
- **data**：数据库、MediaStore、缩略图、设置持久化与持久化撤销基座（`data/undo/` 的 `undo_log` 表、`UndoRepository` 单事务捕获与恢复、非 Room 快照恢复器注册）。
- **playback**：应用级 ExoPlayer（含软件增益处理器）与前台播放服务。
- **util**：`AppLog` 统一日志门面（DEBUG 构建输出 d 级，w/e 始终输出），供 data/playback/update/recording/system/widget 捕获点记录诊断信息；`AppLocale` 经 `withAppLocale()` 按当前应用语言与系统基准 Locale 包装任意 `Context`，供非 Compose 与后台路径读取当前语言资源；domain 保持纯 Kotlin 不引用。
- **update**：公开 GitHub Releases 重定向检查（不内置密钥、不使用 REST API）、`UpdateManager` 单例状态流、WorkManager 每 6 小时周期检查与前台 `dataSync` 续传下载、下载会话持久化、APK 校验与安装前复验、FileProvider 系统安装器引导。
- **ui**：ViewModel + Screen + `ui/components` 通用组件（统一顶栏、按钮、区块标题、面包屑、空状态、选项芯片、缩略图、时长/进度徽标、进度条、手势层）；颜色通过 `appColors`（`LocalAppColors`）与 MaterialTheme 取色，时间与数值使用 `TextStyle.tabular()`；间距通过 `ui/theme/Spacing.kt` 的 4dp 阶梯 `Spacing` 与语义 `AppSpacing` 取值；播放页由 `PlayerRoute` 分发、`PlayerScreen` 编排，界面装配与副作用位于 `PlayerScreenLayout` / `PlayerScreenEffects` / `PlayerScreenState`，唯一进度条与底部控件位于 `PlayerBottomChrome` / `PlayerControls`，顶栏与标题区位于 `PlayerTopBarControls`，锁定浮层位于 `PlayerLockOverlay`，弹层宿主位于 `PlayerSheetsBinding` / `PlayerSheets`，播放设置单层内联面板位于 `PlayerSettingsSheet`（手势分区 `PlayerSettingsGestureSection`、媒体工具分区 `PlayerSettingsTools`、播放速度分区 `SpeedSheets`）；手势引擎位于 `ui/player/gesture/`（纯 Kotlin 状态机，无 Android 依赖），宿主与 Compose 翻译层位于 `PlayerGestureHost` 与 `ui/components/PlayerGestures.kt`；旋转连续过渡位于 `ui/player/rotation/PlayerRotationTransition.kt`；全局唯一提示宿主 `AppNoticeHost` 位于 `ui/notice`，经 `AppNoticeBus` 接收全应用提示并承接撤销提示；确认类弹层使用可下滑关闭的 `AppBottomSheet` / `AppConfirmSheet`。
- **依赖注入**：`AppDependencies` 接口暴露 `repository`、`thumbnailStore`、`settingsRepository`、`playbackEngine`；`AppContainer` 实现该接口并装配真实数据层与播放内核；`AppNavHost` 只依赖接口。`MainActivity` 通过 `CompositionLocalProvider` 注入 `LocalThumbnailStore`、`LocalPlaybackEngine`、`LocalAppSettingsRepository`，并订阅设置切换 `OneFrameTheme(themeId)`。
- **端到端测试缝**：`androidTest/.../flow/AppPlayerFlowTest` 用内存 Room 库与真实 `PlaybackEngine` 构造 `AppDependencies`，直接挂载生产 `AppNavHost` 验证首页→目录→播放器→返回全链路，不读写本机媒体库与设置。

## 数据与持久化

### Room（version 10）

数据库 `local_media_library.db` 当前为 v10，导出 schema 见 `app/schemas/com.liyifan.oneframe.data.MediaLibraryDatabase/`（1–10）。六张表与实体字段以 `app/src/main/java/com/liyifan/oneframe/data/` 对应实体类为准：

| 表 | 实体 / DAO | 职责与关键约束 |
|---|---|---|
| `imported_folders` | `ImportedFolderEntity` / `ImportedFolderDao` | 导入文件夹：`id`、`name`（显示名，可重命名）、`sourcePath`（相对存储根唯一）、`importedAt` |
| `media_items` | `MediaItemEntity` / `MediaItemDao` | 媒体条目：`folderId` 外键级联、`uri` 唯一、`title`/`fileName`、`mediaType`、`durationMs`、`sizeBytes`、`relativePath`/`parentPath`、`addedAt`、`positionMs`/`lastPlayedAt`、`isFavorite`、`isHidden` |
| `tags` | `TagEntity` / `TagDao` | 标签：`id`、`name`（唯一）、`createdAt` |
| `media_tags` | `MediaTagCrossRef` | 媒体与标签多对多：`mediaId` + `tagId` 联合主键，双向外键级联删除 |
| `media_resume_states` | `MediaResumeStateEntity` / `MediaResumeStateDao` | 按路径保存续播与状态：`pathKey` 主键、`positionMs`、`lastPlayedAt`、`isFavorite`、`isHidden`、`tagNames`、`updatedAt`，重导入/文件夹整理后按路径继承 |
| `undo_log` | `UndoLogEntity` / `UndoLogDao` | 持久化撤销日志：`id`、`createdAt`、`expiresAt`（索引）、`action`、`summary`、`payloadJson`、`restored`（默认 0），保存行级前像/新增键与非 Room 快照载荷 |

迁移链：`MIGRATION_1_2` 为 `media_items` 增加 `isFavorite`；`MIGRATION_2_3` 新建 `tags` 与 `media_tags`；`MIGRATION_3_4` 增加 `isHidden`；`MIGRATION_4_5` 新建 `media_resume_states` 并从旧条目回填，移除快照账本；`MIGRATION_5_6` 为 `media_items` 新建 `index_last_played_at`、`index_is_favorite`、`index_is_hidden`；`MIGRATION_6_7` 曾新建 `media_items_fts` 虚拟表与四条内容同步触发器并 rebuild 既有条目索引；`MIGRATION_7_8` 删除该四条触发器与 `media_items_fts` 虚拟表，撤回全文索引；`MIGRATION_8_9` 为 `media_items` 新建复合索引 `index_media_items_isHidden_addedAt_id`（`isHidden`, `addedAt`, `id`），使可见条目按 `addedAt DESC, id DESC` 索引顺序返回而无需临时排序；`MIGRATION_9_10` 新建 `undo_log` 表与 `index_undo_log_expiresAt` 索引，不改既有表。搜索方案决策：曾引入 FTS4（v0.9.41），因前缀匹配丢失子串语义（`man` 命中 `Man` 后不再返回 `Batman`、`art` 丢失 `Star Wars`）且 `REPLACE` 恢复不触发删除触发器导致索引残留，现撤回 FTS。当前搜索为单次多词 `LIKE` 子串扫描（`MediaItemDao.searchIdsByPatterns` 只投影 id，`MediaSearchDelegate` 再分块 `getByIds` 按 id 顺序还原实体：每词标题或文件名任一命中、词间 AND、排除隐藏，词元上限 8），语义与 `MediaSearchPolicy.matchesQuery` 一致，结果由调用方经 `sortSearchResults` 排序；后续若要加速需评估 FTS5 trigram 或 SAF 目录授权。仓储职责拆分：`MediaRepository` 负责导入/查询/更新主入口，`MediaTagRepository` 负责标签关联，`MediaBackupRepository` 负责媒体库备份导出与导入合并，`data/undo/UndoRepository` 负责持久化撤销日志的捕获与恢复。

### SharedPreferences（`app_settings` 及其他）

- 设置持久化：`AppSettingsRepository` 读写 `app_settings`，并经 `SettingsCodec` 解析与非法值回退。字段模型、默认值与全部存储键的唯一事实源是 `domain/AppSettings.kt` 中的 `AppSettings` 与 `SettingsCodec`（覆盖九套主题与跟随系统、应用语言、倍速、手势开关、触觉、屏幕方向、字幕样式、字体倍率、均衡器、画中画/离线/无痕、自动连播、A-B 循环、应用图标样式等）；新增字段同时更新模型、`SettingsCodec` 与设置备份。
- 应用语言轻量存储：`AppLanguageStore` 独立维护极小 `app_language` 单键 SharedPreferences 与进程内缓存。`AppSettingsRepository` 在语言变化（`setAppLanguage`、`applyBackup`）时同步写入该小文件，`resetToDefaults()` 清空 `app_settings` 后同步恢复小文件为 `SYSTEM`；`OneFrameApplication.onCreate` 在后台 IO 一次性把旧 `app_settings` 的 `app_language` 值迁移到小文件（无旧值时写入 `SYSTEM`），此后 `attachBaseContext` 只读小文件与内存缓存，不再在主线程解析整个 `app_settings`。
- 其他本地状态：搜索历史与收藏、网络媒体历史与收藏、目录视图偏好、导入浏览进度与权限标记、睡眠定时、手势提示、通知权限引导及更新状态由各自独立 SharedPreferences 文件保存，不混入 `app_settings`；字幕/歌词关联经 data 层 `AppPreferences` 封装读写异常日志。

## 数据流

### 导入、首页、目录

- 导入：`MediaStoreScanner.scan`（IO 线程，`onProgress` 上报 `MediaScanProgress`）→ `MediaFolderTree.build` 构树 → 用户勾选（互不嵌套）→ `MediaFolderTree.planImport` → `ImportTaskRunner` 在应用级作用域调用 `MediaRepository.importFolders`，经 `ImportedFolderDao.runImportTransaction` 单事务落库与去重，事务内按文件夹与条目边界检查 `ImportCancellationSignal` 取消并整体回滚，经 `onProgress` 上报已完成文件夹数/总数。`ImportTaskTracker` 维护 `ImportTaskState`，`ImportViewModel` 观察 `repository.importTaskState` 映射 `ImportProgress` 与终态，`cancelImport()` 调用 `repository.cancelImportFolders()` 写入取消标记；导入页已选清单经 `AppBottomSheet` 展示相对根路径并逐行移除。
- 首页：`HomeViewModel` 合并文件夹与全部条目，计算 `FolderSummary`（含封面条目）、最近播放与 `ContinueWatchingPolicy` 建议；卡片用 `MediaThumbnail` 展示真实缩略图。
- 目录：`FolderViewModel` 合并文件夹/条目/当前路径，经 `FolderBrowseContent.computeFolderContent` 后台计算子文件夹、过滤排序与标签映射；`RelativeFolderTree.childDirectories` 计算子文件夹；网格列数由 `FolderGridPolicy.folderGridColumns(宽度, 字体倍率, 电视设备)` 决定（普通字号委托 `ScreenLayoutPolicy.gridColumns(宽度, 180dp)`，大字号按倍率降列）。目录页移除、隐藏、重置进度与标记已看/未看直接执行，经 `MediaRepository` 的 `…Reversible` 方法（`removeMediaByIdsReversible`、`setHiddenBatchReversible`、`setWatchedBatchReversible`、`resetWatchedBatchReversible` 等）委托撤销委托，在 `data.undo.UndoRepository.perform` 单事务内捕获前像、完成修改并写 `undo_log`；提交后由 `UndoOfferSource` 驱动全局 `AppNoticeHost` 自动发出撤销提示。旧公开直写方法（`removeMediaByIds`、`setHiddenBatch`、`setWatchedBatch`、`resetWatchedBatch`、`mergeGroupIntoParent` 等）与 `…Reversible` 方法并存，不写撤销日志。可逆移除提交后保留外挂字幕/歌词关联并记录被移除 URI 的移除时间（`RemovedMediaAssociationStore` 账本），超过 24 小时且条目仍不在媒体库时由 `cleanupExpiredRemovedAssociations`（进程启动与首次移除访问触发）删除对应关联并修剪账本；数据层文件夹合并 `mergeGroupIntoParentReversible` 同在单事务内捕获子文件夹、条目与标签前像并登记新增父文件夹主键，首页合并入口当前调用直写 `mergeGroupIntoParent`。目录页非撤销消息经 `LocalAppNoticeController` 投递全局提示通道，页面不自建 Snackbar 宿主。

### 主题与设置

1. `SettingsScreen` 读取 `LocalAppSettingsRepository.settings` 并调用 setter。
2. `AppSettingsRepository` 写入 SharedPreferences 并更新 `StateFlow`。
3. `MainActivity` 订阅设置流 → `OneFrameTheme(themeId)` → 注入 `LocalAppColors` 与对应 Material3 ColorScheme（浅色 `lightColorScheme` / 深色 `darkColorScheme`）；同时同步系统栏图标明暗与窗口底色；全部界面立即重组换肤，重启后由 SharedPreferences 恢复。

### 语言与本地化

1. 设置 → 高级设置 → 应用语言提供三档：跟随系统（`SYSTEM`）、简体中文（`CHINESE`）、English（`ENGLISH`），默认 `SYSTEM`；主副本保存在 `app_settings` 的 `app_language` 键，同时镜像到独立极小 `app_language` 单键文件（`AppLanguageStore` 进程内缓存）供启动阶段轻量读取。设置备份 `appLanguage` 字段可选，旧备份缺省回落 `SYSTEM`，导入备份与恢复默认同步更新小文件，恢复默认后回到 `SYSTEM`。该设置只影响界面资源语言，与首选音轨/字幕语言互不相干。
2. 资源默认 `values/` 为中文、`values-en/` 为英文；`res/xml/locales_config.xml` 声明 `zh-CN` 与 `en` 供 Android 13+ 系统每应用语言设置读取。
3. `OneFrameApplication.attachBaseContext`、`MainActivity.attachBaseContext`、`PlaybackService`、`ScreenRecordingService` 与 `PlaybackTileService` 统一经 `Context.withAppLocale()` → `AppLocale.localizedContext` 包装资源上下文：从 `AppLanguageStore.current` 取当前语言（进程缓存优先，缺失时读取小文件，首次无小文件才一次性回退旧 `app_settings`），以系统首选 Locale（API 33+ 优先系统每应用语言，否则 `Resources.getSystem()`）为基准调用 `ResourceLocalePolicy.resolveResourceLocaleOverride(locale, appLanguage)`：`CHINESE` 覆盖 `Locale.SIMPLIFIED_CHINESE`，`ENGLISH` 覆盖 `Locale.ENGLISH`，`SYSTEM` 时中/英文保留系统解析、其他系统语言归一为 `Locale.ENGLISH`（避免回退默认中文），再以 `Configuration.setLocale` + `createConfigurationContext` 返回本地化 Context。
4. 非 Activity 路径与后台存储统一走 `withAppLocale()`：更新通知控制器/更新通知渠道、播放通知渠道、录屏通知与渠道、快速设置磁贴文案与 Toast、桌面挂件文案（内容签名纳入当前语言）、M3U 导出回退文案、Home/Import/SettingsBackup/SettingsMissingMedia ViewModel 与后台截图失败文案均按当前应用语言读取资源；通知渠道同名创建更新本地化名称与描述，不破坏用户既有渠道设置。
5. 设置页切换应用语言后 `SettingsScreen` 观察到 `settings.appLanguage` 变化，先调用 `updateManager?.refreshLocalization()` 重发更新通知并刷新渠道、`ensurePlaybackNotificationChannel`、`ensureRecordingNotificationChannel` 与 `ContinueWatchingWidgetProvider.updateAll` 刷新非 Activity 表面，再调用宿主 Activity `recreate()` 以新语言重建首帧；`page` 与列表滚动状态经 `rememberSaveable` 保留，Activity 重建触发的 onStop/onResume 同步刷新动态快捷方式与挂件。冷启动在 `attachBaseContext` 只读极小 `app_language` 文件与进程内缓存以确定首帧语言（先于 `onCreate` 安装的 StrictMode 与异步主题预读），旧 `app_settings` 语言键迁移在 `Application.onCreate` 后台 IO 完成。

### 撤销与全局提示

1. **持久化撤销基座**：`UndoRepository.perform(summary, action) { … }` 在单个 Room 事务内通过 `UndoScope` 捕获前像或快照、执行业务修改并写入 `undo_log`；未捕获任何行操作与快照时不写日志、不发提示。`UndoScope` 提供 `captureDeleted`（参数化 WHERE 条件）、`captureUpdated` / `captureUpdatedByKeys`（支持单列 Long、多列与文本主键，键列必须覆盖表全部主键列且键值非空；`media_tags` 为 `mediaId` + `tagId` 复合主键，`media_resume_states` 为文本主键 `pathKey`）、`noteInserted` / `noteInsertedByKey`（记录新增主键）与 `captureSnapshot`（非 Room 状态，仅接受已注册 kind）。`UndoPayloadCodec` 以类型标签无损编码列值并兼容仅含 `primaryKeyColumn` 的旧载荷。
2. **恢复与跨重启**：`undo(id)` 在单个事务内分两遍恢复：第一遍按父表到子表顺序（`imported_folders → tags → media_items → media_tags → media_resume_states`）先删除与本表前像主键冲突的新增行，再回写前像（DELETE 用 `INSERT OR REPLACE`，UPDATE 命中 0 行时补插入）；第二遍按子表到父表顺序删除其余新增主键行（`media_tags → media_items → tags → imported_folders → media_resume_states`），避免删除新增父行时外键级联删掉仍待回写的子行；随后按 `UndoSnapshotKind` 枚举序调用已注册恢复器（`APP_SETTINGS` → `AppSettingsRepository.restoreRawSnapshot`，`MEDIA_ASSOCIATIONS` → `MediaRepository.restoreMediaAssociationsSnapshot`）并标记 `restored`。`UndoResult` 区分 `Restored` / `NotFound` / `AlreadyRestored` / `Expired` / `Failed`。日志有效期 24 小时（`UNDO_TTL_MILLIS`）；`OneFrameApplication.onCreate` 后台调用 `cleanupExpired()`，`pendingRecoveries(limit)` 按时间倒序读取多条未过期记录供进程重启后恢复提示。
3. **全局提示通道**：`AppNoticeBus` 是进程级单例入口（`post` / `dismiss` / `performAction`），与 `LocalAppNoticeController` 共用同一个 `DefaultAppNoticeController`。`AppNoticeQueuePolicy` 规则：同一时刻只显示一条、其余排队、上限 `NOTICE_QUEUE_MAX_SIZE = 3`、超限只淘汰最旧无动作提示、带动作提示永不丢弃、同 id 去重；有动作提示停留 6000ms、无动作 4000ms。控制器仅在宿主处于活跃状态时计时，退后台暂停倒计时、重新挂载按完整时长重计。`AppNoticeHost` 是全局唯一提示宿主，挂在 `MainActivity` 根 `Box` 内 `AppNavHost` 之后；提示支持上滑与左右滑动关闭、关闭按钮与动作按钮，正文经 `liveRegion` 播报。
4. **撤销提示与底部弹层**：`RepositoryUndoOfferSource` 把 `UndoRepository.offers` 映射为带撤销动作的提示，并在撤销返回 `NotFound` / `Expired` / `Failed` 时经 `AppNoticeBus` 投递 DANGER 提示；`AppNoticeHost` 首帧消费最多 `NOTICE_QUEUE_MAX_SIZE` 条 `pendingRecoveries`，以 `AppNoticeBus.processSessionId` 区分跨进程 `rememberSaveable` 恢复的已投 id 集合，按 id 去重逐条投递。`ui/components` 的 `AppBottomSheet` 与 `AppConfirmSheet` 承载可下滑关闭的确认弹层（默认焦点在取消、内容滚动到顶部后仍可下滑关闭、`confirming` 防重复提交）；设置页备份导入与清理缓存确认使用 `AppConfirmSheet(destructive = true)`，恢复默认设置与清理失效媒体直接执行可撤销操作并由全局撤销提示承接。

### 播放内核、音量增益与后台播放

1. `PlaybackEngine` 在应用启动时创建唯一 `ExoPlayer`，通过自定义 `DefaultRenderersFactory.buildAudioSink` 注入 `GainAudioProcessor`（Media3 `BaseAudioProcessor`）。
2. 应用内音量 0–300% 由 `VolumeGainPolicy` 拆分：`playerVolume = min(level,1)`；`softwareGain = max(level,1)`（最高 3）。`GainAudioProcessor` 只处理 PCM16，逐采样应用 `VolumeGainPolicy.applyGainPcm16` 削波保护，其他编码自动旁路。由此低于系统最小音量或高于系统最大音量都可在应用内解决，系统音量键仍独立控制总输出。
3. `PlayerScreen` 通过 `LocalPlaybackEngine` 复用播放器实例；进入播放页 `PlaybackService.sync(title)` 启动前台服务（媒体样式通知：标题、播放/暂停、停止），仅在 `playWhenReady` 时持有 `PARTIAL_WAKE_LOCK`，暂停即释放；离开播放页停止服务并 `stopAndClear`。
4. 生命周期 `ON_STOP` 始终保存进度；`settings.backgroundPlayback` 为真时不暂停（配合前台服务与唤醒锁实现息屏继续播放），为假时暂停。

### 播放器交互（TDD 规则 → UI）

1. **队列与进度**：`PlayerViewModel` 加载同目录同类型兄弟队列时按注入的持久化目录排序偏好（`FolderPreferences` 字段/方向，经 `sortSiblingQueue` 复用 `MediaBrowsePolicy.compareMedia`）排序；队列手动顺序经 `SharedPreferencesQueueOrderStorage` 同步 commit 持久化，兄弟队列回退以 `QueueOrderIdentity.siblingFolderQueueKey` 还原的目录队列标识为主标识、兄弟队列标识为别名同步读写，使目录入口与继续播放入口共享同一手动顺序；`resetQueueOrder` 恢复来源默认顺序，`clearQueue` 仅保留当前播放条目并清除保存顺序与随机播放；切换前记录进度，`PlaybackResumePolicy` 负责续播起点与片尾 3 秒归零。
2. **倍速**：`PlaybackSpeedPolicy` 提供 0.25x–4x 夹取、0.05x 步进、预设吸附、磁吸与格式化，`playbackParameters` 按 `speedPreservePitch` 生成保持音高或音调随速的播放参数；`SpeedScopePolicy` 决定新媒体的初始倍速与是否持久化。`PlayerScreen` 以 `remember(item.id)` 初始化倍速；播放设置面板内联滑杆可预览（`onPreview`）并在松手时提交（`onCommit`，按作用域写回 `rememberedSpeed`）。长按临时倍速与锁定倍速由 `ui/player/gesture/` 状态机输出效果，经 `PlayerGestureHost` 写入播放器（`setPlaybackParameters`）；进入倍率恒等于播放设置的「长按倍速」设定值，横向 48dp 一档 0.5× 吸附调速（0.5×–4.0×），下划约 0.5 秒圆环锁定，上划取消，松手未锁定回原速；临时倍速与锁定倍速均不写入持久状态。
3. **区域与序列手势**：`PlayerGestureEngine` 先按画面宽度三等分判左 / 中 / 右区，再维护 `PENDING_TAP` / `ACCUMULATING` / `STEP_SEEK` / `SPEED_ADJUST` / `SPEED_LOCKED` / `DRAG_SEEK` / `VERTICAL_ADJUST` 相位；左 / 右区单击延迟 200ms 判定显隐，中区不延迟；左区双击快退 5 秒、右区双击快进 10 秒、中区双击播放暂停，双击后 1.2 秒内同区点击累加步长；左 / 右区单击抬起后 600ms 内同区再按并保持 ≥250ms 进入逐秒位移（0.5 秒起步，间隔 0.5→0.3→0.2→0.15→0.12→0.10 秒封顶，进入时暂停播放、松手恢复）；长按 250ms 进入临时倍速；四个手势开关组位于播放设置，关闭时引擎清理对应相位并发出恢复效果。步长来自设置，中心快进 / 快退按钮共用该步长并显示「N 秒」标签。
4. **音量手势与弹层**：右侧纵向拖动由 `VolumeGainPolicy.adjustByDrag` 把整屏高度映射为 0–300% 变化；HUD 进度条按 0–300% 归一；底部音量按钮打开滑杆与 0/50/100/150/200/250/300% 预设，弹层关闭时持久化当前音量。
5. **定时停止**：`SleepTimerPolicy` 以 `elapsedRealtime` 计算截止时间与剩余格式化；`LaunchedEffect(sleepDeadlineMs)` 每 500ms 刷新状态行「定时停止 · 剩余时间」，到期暂停并清空定时；`END_OF_CURRENT` 在 `Player.STATE_ENDED` 时清空定时并把 `endedBySleepTimer` 置真，播完弹层隐藏「播放下一个」。
6. **手势识别与 HUD**：`PlayerGestureLayer`（`ui/components/PlayerGestures.kt`）把单指指针事件与单调时钟翻译为 `PlayerGestureEngine` 的 `Down` / `Move` / `Up` / `Cancel` / `Advance` 事件，按 `nextDeadlineMs` 协程唤醒定时器并在临时倍速态逐帧推进锁定圆环；第二指按下与系统取消转发 `Cancel`。`PlayerGestureHost` 消费效果流映射为播放器动作、`AppHaptics` 触觉与引导计数：双击累加与逐秒位移的累计位移、长按临时倍速的倍率以进度条气泡显示（`PlayerGestureProgressBubble` 由 `PlayerUnifiedSeekBar` 内的 `PlayerSeekBarGestureBubble` 定位到当前进度位置，底边位于轨道顶上方 8dp，RTL 镜像物理分数；气泡为主题强调色实心胶囊 + `onAccent` 前景，圆角 `AppRadii.pill`，对比度 ≥4.5:1；常驻进度条开启时无论控件是否呼出都显示在进度条上，常驻关闭且控件收起时经 `resolvePlayerBottomChromePresentation` 在操作期间临时显示同款 2dp 收起细条承载气泡）；横向滑动进度由进度条自身的拖动时间气泡承担，不再弹居中 HUD；下划锁定显示圆环与锁图标，锁定后常驻倍速胶囊点击释放；引导浮层在前 5 次进入临时倍速态时显示（首次约 3 秒、之后约 2 秒），播放设置提供「重置手势引导」。
7. **横竖屏与旋转过渡**：`ScreenLayoutPolicy` 判定横屏、自适应网格列数与音频封面尺寸；音频页竖屏居中封面 / 标题、控件靠近底栏，横屏左侧封面信息、右侧控制组并按可用高度收缩封面。`MainActivity` 声明 `configChanges="orientation|screenSize|screenLayout|keyboardHidden"`，旋转与窗口尺寸变化不重建 Activity，播放器实例与播放状态跨配置保留；`PlayerScreenLayout` 根容器挂载 `Modifier.playerRotationTransition`（`ui/player/rotation/PlayerRotationTransition.kt`），在「旋转过渡：平滑」时以旧尺寸为首帧、经 `Motion.rotation` 弹簧约 400–600ms 连续过渡到新尺寸，「即时」档与系统移除动画直接到位；过渡期由 `PlayerScreenState.rotationTransitionInProgress` 通知系统栏效果延后切换。常驻细条与完整进度条由同一元素 `PlayerUnifiedSeekBar` 连续过渡，常驻细条贴屏幕底边 2dp、无衬底无描边无端帽、不接收点击；展开与常驻同用中性灰轨道与强调色填充，轨道左右缘与三段式内容盒完全重合。Q3 播放器紧凑化：竖屏默认字号且可用宽度足够时时间与工具行合回同一行（4dp 间距）；横屏标题与路径单行同行并压缩顶部高度预算、展开态进度条轨道中心下移到 36dp；手势顶部反馈层只消费顶部安全区保持横屏水平居中；播放设置滚动区顶部留出 12dp 让位使首项标题完整可见。Q4 手势气泡与系统栏：手势倍速与位移累计改为进度条气泡（常驻开始终在进度条上，常驻关操作期间临时底部细条 + 气泡），顶部手势栈仅保留提示行与居中锁定圆环槽；系统栏只随单击呼出的控制层显示，手势进行中（指针按下、单击待定窗口、调速、逐秒位移、双击累加、拖动与竖向调节）保持隐藏。
8. **系统栏与亮度**：视频控制层可见时叠加 30% 黑色遮罩提升控件可读性；视频且控制层隐藏或手势进行中（`PlayerChromeState.shouldHideSystemBars = isVideo && !isEnded && !hasPlaybackError && !anySheetVisible && (!controlsVisible || gestureInProgress)`，不再因长按 holding 呼出）时通过 `WindowInsetsControllerCompat` 隐藏系统栏；单击呼出控制层、显示弹层或离开页面时恢复；旋转过渡进行中跳过系统栏切换，待过渡结束后统一应用。亮度写入当前窗口属性，离开播放页恢复原值。

### 应用内自动更新

1. `OneFrameApplication.onCreate` 在后台 IO 调用 `UpdateScheduler.schedulePeriodic`，注册每 6 小时执行一次的 `UpdateCheckWorker`（首次延迟 15 分钟、`CONNECTED` 网络约束、`ExistingPeriodicWorkPolicy.UPDATE`）；`MainActivity` 挂载的 `UpdateLifecycleEffect` 在每次前台恢复时调用 `UpdateManager.onHostResumed()`（`checkOnForeground` 60 秒节流，并处理安装权限返回后的自动续装）。设置页「软件更新」卡提供手动检查。
2. `UpdateManager` 在 IO 协程调用 `GitHubReleaseSource.fetchLatest()` 请求公开仓库网页端 `releases/latest`，由 302 Location 解析最新 tag 并按固定资产名 `app-release.apk` 构造下载地址；非 3xx 状态、缺失 Location 或无法解析出 tag 均抛 IOException 进入「无法检查更新」错误态而非静默按已是最新版本处理，用 `AppVersion.isNewer` 比较标签版本与 `BuildConfig.VERSION_NAME`。前台/后台检查只探测版本并经 `UpdateScheduler.enqueueDownload` 提交唯一的 `update_pending_download` 任务，不内联下载；存在进行中下载会话时默认 `ExistingWorkPolicy.KEEP`，仅用户明确动作允许 `REPLACE` 并保留临时文件续传。
3. 下载由 `UpdateDownloadWorker`（`CoroutineWorker`）执行：下载中以前台服务运行（`getForegroundInfo` / `setForeground` 使用 `createDownloadForegroundInfo`，API 29+ 声明 `FOREGROUND_SERVICE_TYPE_DATA_SYNC`；清单为 WorkManager 的 `SystemForegroundService` 合并 `dataSync` 前台服务类型并声明 `FOREGROUND_SERVICE_DATA_SYNC` 权限），采集 `UpdateManager.state` 按 `shouldReportForegroundProgress` 节流刷新前台通知（首次必报，之后进度变化 ≥1% 或间隔 ≥1s）并经 `setProgressAsync` 上报；临时失败按指数退避（初始 10 分钟）最多重试 3 次，永久失败不重试；Worker 被系统停止且会话仍在进行、非用户取消时重新以 `KEEP` 入队续传。
4. **会话持久化与断点续传**：`UpdateDownloadSessionStore` 经 `commit` 把下载会话写入 `app_update`（状态 `IN_PROGRESS` / `VERIFIED`、版本、下载地址、期望总长、续传校验子、是否需不计费网络、已校验长度与修改时间）。`UpdateDownloader` 经可注入 `UpdateHttpTransport`（`HttpUrlConnectionTransport`，连接超时 30s / 读取超时 60s，最多 4 次重试且延迟按 `RETRY_BASE_DELAY_MS × attempt` 递增）下载到 `filesDir/updates/` 临时文件；续传请求带 `Range` 与 `If-Range`，校验子强 ETag 优先、弱 ETag 回退 `Last-Modified`，响应经 `UpdateResumeRules.classifyResponse` 分类（206 追加、200 重写、416 已完整或重下、412 重下、其余不支持），校验失败删除损坏临时文件、网络失败保留断点。进程冷启动从进行中会话与临时文件长度恢复下载态并立即以 `KEEP` 补入队续传；离线模式取消下载但保留断点，关闭离线时恢复会话并重新入队；用户取消会持久化被取消版本，自动检查与网络恢复对该版本跳过下载直到手动检查或重新下载。
5. **完成校验与就绪**：下载完成后经 `UpdateApkVerifier.validate` 校验文件非空可解析、包名一致、`versionCode` 严格大于当前版本、`versionName` 与目标版本一致、签名证书 SHA-256 集合与已安装应用一致；通过后先写 `VERIFIED` 标记（版本、文件长度、修改时间），再以 `commit` 写入就绪状态并更新 `StateFlow`；标记写入失败不写就绪键，就绪键提交失败清理标记。冷启动对无标记的旧就绪包经 `UpdateReadyPackageVerifier.verifyOrMigrate` 现场校验，合格补写标记、失败删除并清理就绪态。
6. **通知隔离**：状态通知 `UPDATE_NOTIFICATION_ID = 4100` 承载等待 Wi‑Fi / 就绪 / 失败，前台下载通知 `UPDATE_FOREGROUND_NOTIFICATION_ID = 4101` 承载下载中进度；`updateNotificationIdFor` 按状态路由，`UpdateNotificationController` 同步目标通知并取消另一 ID，避免 WorkManager 结束取消前台通知时误清就绪/失败通知。通知提供取消下载、重试下载与关闭动作（不可变 PendingIntent 广播到非导出 `UpdateNotificationActionReceiver`），就绪/安装动作以 `ACTION_INSTALL_READY_UPDATE` 直开 `MainActivity`；Android 13+ 未授予 `POST_NOTIFICATIONS`、通知总开关或渠道关闭时安全跳过。
7. **界面与安装**：`UpdateStatusBannerHost` 在非画中画、非播放页且不在「设置 → 软件更新」页时展示全局更新横幅（独立卡片与页面内容同 16dp 边距和 16dp 圆角，宿主经 `AppTopBarBannerReservation` 发布卡片底边、顶栏末端占位推下页面内容避免重叠，滑动位移先于边框绘制使边框与内容同步淡出；含下载进度、移动数据下载确认、取消/重新下载与通知权限引导；可见且无用户操作时 5 秒自动淡出收起并记录当前键使同一次更新不重复弹出，Initial 阶段监听 Press 取消本次计时且不消费事件），`UpdatePromptHost` 在非画中画弹出「新版本已就绪」对话框（播放页暂缓，就绪与错误并存时优先展示错误），设置软件更新页操作区纵向排布文案与按钮且检查失败显示「无法检查更新」与重试入口、不显示已是最新版本；更新相关弹层的焦点归还优先回到触发元素或后备操作目标，失败经全局 `AppFocusReturnSink` 承接而不跳到页面首个按钮，设置页与关于页 `UpdateSettingsCard` 同步显示状态与「立即更新」；横幅收起后下载中由 `RootTabShell` 导航条上边界 2dp 进度细线（`UpdateBottomProgressBar`，强调色填充 + 中性灰半透明轨道、无衬底/描边/端帽/点击交互，不进入导航胶囊区域）提示进度，完成或失败后淡出消失。点击更新由 `UpdateManager.startInstall()` / `continuePendingInstall()` 委托 `UpdateInstallCoordinator`：拉起权限设置或系统安装器前经 `UpdateReadyPackageVerifier` 复验 `VERIFIED` 标记并重跑 `UpdateApkVerifier`（包名 / `versionCode` / `versionName` / 签名），不一致或失败时删除损坏文件、清除就绪态并提示、不拉起安装器；校验通过后经 FileProvider 生成 `content://` APK URI 拉起系统安装器，首次需在系统设置允许本应用安装未知应用，返回页面后自动继续拉起安装器。

## 关键决策

| 决策 | 原因 | 代价 / 后续 |
|---|---|---|
| 应用级共享 `PlaybackEngine` + 自建前台服务 | 无需引入 MediaSession 依赖即可实现息屏继续播放与通知控制 | 通知栏无进度拖拽/系统媒体中心；后续升级 MediaSession |
| 0–300% 应用内音量 + PCM16 软件增益 | 同时解决原声过大（低于系统最小）与过小（超系统最大）；与系统音量叠加 | 非 PCM16 输出自动旁路；后续支持 Float PCM 增益与均衡器 |
| SharedPreferences 存设置 | 字段少、读取同步、实现简单 | 复杂设置迁移时再切 DataStore；当前通过 SettingsCodec 统一解析回退 |
| 九套浅深主题（含纯黑 OLED）+ CompositionLocal Token + 对比度单测门禁 | 覆盖浅色/深色与非蓝强调色，shadcn/ui 式发丝描边与圆角体系，不改组件 API 即可全局换肤 | 跟随系统明暗与用户自定义主题后续再评估 |
| 手势与自动化的纯规则抽离为纯 Kotlin 状态机与 domain 规则 | `PlayerGestureEngine`（`ui/player/gesture/`）不依赖 Android / Compose / 协程 / 时钟，区域三区、序列判定、逐秒位移节拍、倍速调速与锁定均可 TDD 单测；domain 保留倍速、增益、定时、布局、设置编解码 | Compose 手势翻译层与真机手感仍需仪器测试与真机验证 |
| 更新源选公开 GitHub Releases | 无需自建服务器、无需在应用内保存 GitHub token；APK 与版本说明集中管理 | 仓库必须公开；使用网页端 302 重定向而非 REST API，避免匿名限流；APK 资产名固定为 app-release.apk；标签版本必须与 APK versionName 一致 |
| 独立 release 签名密钥 + `scripts/release.sh` | 保证后续 APK 可覆盖安装；发布流程可重复；`versionName` 唯一来源为 `gradle/libs.versions.toml` 的 `appVersionName` | 密钥文件与密码必须本地备份，丢失后无法原地升级 |
| AndroidX Test Orchestrator 与 Compose 编译器报告 | 仪器测试每用例独立进程并清空包数据；编译器将稳定性与可跳过性报告输出到 `app/build/reports/compose/` | 直接 `adb shell am instrument` 不经过 Orchestrator；报告产物位于 gitignored `build/`，由 CI 可选上传 |
| Release 开启 R8 混淆、资源精简与 Baseline Profile | 缩减 APK 并优化启动与协程分发字节码；AGP 合并库基线与手写冷启动规则，`profileinstaller` 自动安装 | 混淆堆栈需用 `mapping.txt` 还原；`:macrobenchmark` 模块提供冷启动与首页滚动可复跑基准，基线记录见 `docs/backlog/audits/benchmark-baseline.md` |
| 休眠定时用 `elapsedRealtime` | 不受系统时间调整影响，息屏休眠后仍准确 | 进程被杀后定时不保留（随播放会话存在） |
| 前台服务仅在播放时持唤醒锁 | 保证息屏播放不断播，暂停即释放避免耗电 | 厂商省电策略仍需真机验证 |
| 桌面小组件保留 `RemoteViews` + 高度阈值响应式刷新（AND-32） | 复用九套主题背景 drawable、现有配色/预览/私有广播令牌与测试门禁，避免在工具链升级窗口外引入 Glance 依赖线与组合运行时 | 仅按高度分 compact/regular 两档（非多尺寸响应式布局系统）；依赖升级窗口或小组件形态扩展时按 ADR-AND-32 重新评估 Glance |
| Material 3 原语按需采用 + 交互控件保留自建共享组件（DSAD-20） | 复用 M3 的布局骨架、文本/图标、浮层与表单原语；交互控件统一走 `AppFocusIndication` 焦点环/按压覆盖层与 TV/键盘焦点规则，禁用 M3 ripple | 不引入 Material You 动态取色；不全面迁移 Button/Chip/ListItem/SearchBar/NavigationBar；按 ADR-DSAD-20 触发条件重新评估 |

### ADR-AND-32：桌面小组件保留 RemoteViews（不迁移 Glance）

- **状态**：已接受（2026-12-18）；验收结论为「保留 `RemoteViews` 的降级与响应式方案」，不引入 `androidx.glance`。
- **背景**：`ContinueWatchingWidgetProvider` 当前继承 `AppWidgetProvider` 并构建 `RemoteViews`，`gradle/libs.versions.toml` 无 Glance 依赖。清单要求迁移 `GlanceAppWidget`，或明确记录保留 `RemoteViews` 的理由与响应式方案。
- **决策**：继续使用经典 `AppWidgetProvider` + `RemoteViews`，以 `OPTION_APPWIDGET_MIN_HEIGHT` 的高度阈值切换 compact/regular 展示，并同步刷新更新时间与内容签名。
- **决策理由**：
  1. **主题与子系统兼容成本**：`WidgetThemeStyle` 已把九套 `AppThemeId`（含跟随系统与高对比）映射到九个 `widget_background_*` drawable、标题/副标题/更新时间/图标/进度填充/进度底轨色；API 31+ 经 `setProgressTintList`/`setProgressBackgroundTintList` 着色，API 26–30 回退 `widget_progress_drawable` 固定高对比中性色，`values/widget_colors.xml` 与 `values-night/widget_colors.xml` 保持回退同步。挂件还依赖现有 `previewLayout`/`previewImage` 预览、48dp 播放/暂停按钮、`ACTION_TOGGLE_PLAYBACK` 私有令牌广播校验、`goAsync` 8 秒超时与 `updateAll` 600ms 防抖。迁移 Glance 需在组合式界面中重新实现上述九套主题资源、两档进度着色、预览、广播令牌与刷新调度，并改写 `PaletteContrastTest`/`ThemeResourceConsistencyTest` 已锁定的挂件对比度与资源一致性门禁；当前没有对应功能缺口，兼容成本高于收益。
  2. **依赖与包体/启动影响**：Glance（`androidx.glance:glance-appwidget`）以 Compose runtime 驱动挂件组合与状态更新。应用主体虽已打包 Compose，但挂件刷新/广播接收路径在独立入口运行，需要新增 Glance 依赖与对应版本对齐，扩大 APK 体积并增加挂件接收器的初始化与维护面；当前未完成包体与冷启动实测收益评估，不在没有收益证据时引入第二套挂件 UI 体系。
  3. **工具链版本约束**：当前基线为 AGP 8.13.2、Kotlin 2.4.21、Compose BOM 2026.06.00、compileSdk 36 / targetSdk 36、minSdk 26。Glance 版本需与 Compose/Kotlin/AGP 兼容矩阵逐项对齐；本轮不单独打开新依赖线，统一并入 `ENG-36` 季度工具链升级窗口评估。
  4. **现有响应式与降级已覆盖当前形态**：`onUpdate` 按每个实例读取 `AppWidgetManager.getAppWidgetOptions` 的 `OPTION_APPWIDGET_MIN_HEIGHT`，经 `WidgetPolicy.isCompactWidgetHeight`（阈值 `COMPACT_WIDGET_MIN_HEIGHT_DP = 120`，`1 until 120` 为 compact）判定布局档位；`onAppWidgetOptionsChanged` 读取新尺寸 options 只针对该实例走同一 `goAsync` 刷新并传入 compact 覆盖值，`snapshotSignature` 包含 compact 与更新时间等字段，因此调整尺寸会立即重绘并刷新 `widget_updated` 显示/隐藏。布局为单一 `widget_continue_watching.xml`，compact 档隐藏更新时间行，regular 档展示完整信息；挂件 info 已声明 `resizeMode="horizontal|vertical"`、`minWidth/minHeight/minResizeWidth/minResizeHeight` 资源、`previewLayout`/`previewImage` 与 `updatePeriodMillis=0`。
  5. **降级兜底（对应 Glance `onCompositionError` 的等价约束）**：挂件不使用 bitmap 图片，仅文本、矢量图标、进度条与纯色背景（未触达 Android 17 `RemoteViews` bitmap 内存上限）；查询历史异常回退空态文案，主题解析异常回退 `ZINC_LIGHT`，`buildViews` 异常跳过该实例更新并记录 `AppLog`，`updateAppWidget` 异常记录日志，`onReceive`/刷新均在共享 `workScope` 中受 8 秒 `withTimeoutOrNull` 保护并最终 `finish()` `goAsync`。不虚构 `onCompositionError` API，因为当前路径不存在 Glance 组合。
- **触发重新评估条件**：满足任一条件时重开 ADR 并评估迁移 Glance：(a) 进入 `ENG-36` 季度依赖/工具链升级窗口（Compose、Kotlin、AGP 或 SDK 36/37 升级），且 Glance 稳定版与窗口内工具链兼容；(b) 产品需要多尺寸响应式布局系统、多种桌面挂件/卡片形态或 DataStore/组合式状态同步；(c) 现有 `RemoteViews` 无法满足新的启动器/系统 Widget 行为变更或加入图片后触及 bitmap 内存上限且下采样方案不足。
- **若触发迁移的验收底线**：九套主题背景与对比度（`PaletteContrastTest`/`ThemeResourceConsistencyTest`）、compact/regular 尺寸切换与更新时间刷新、`previewLayout`/`previewImage` 选择器预览、私有令牌播放广播、`updateAll` 防抖与 8 秒超时语义、空态与异常降级均需有等价实现与测试；同时给出 APK 体积与冷启动对比数据。

### ADR-DSAD-20：Material 3 原语采用边界与自建共享组件（不全面迁移 M3 组件）

- **状态**：已接受（2026-12-19，决策/文档记录，不改业务代码）；不启用 Material You 动态配色，交互控件保留自建共享组件，M3 仅在原语与主题映射层按需采用。
- **背景**：DSAD-20 指出按钮、芯片、列表行、搜索框、导航等控件为自建，Material 3 组件采用度低，Material You 只停留在配色层。核对当前代码：`androidx.compose.material3` 已被主题层与多种原语实际使用；交互控件（按钮、文本按钮、图标按钮、芯片、输入框、列表行、导航项、进度条等）由 `ui/components/` 共享组件与 `ui/home/HomeNavigationRail.kt` 自定义导航项承载；`Button`、`FilledTonalButton`、`OutlinedButton`、`TextButton`、`IconButton`、`FilterChip`、`ListItem`、`SearchBar`、`NavigationBar`、`NavigationRail`、`OutlinedTextField`、`TabRow`、`LinearProgressIndicator` 在 `ui/` 中均无调用。
- **决策**：
  1. **保留并继续使用 M3 原语与主题映射**：页面骨架 `Scaffold`（首页/设置/目录/收藏/搜索/标签/导入/历史/隐藏/关于与播放器状态视图共 11 处）；`Surface`（含 `AppButtons`/`AppTextButton`/`AppClickableSurface`/`AppAlertDialog`/`MediaStatusIndicators` 等容器）；`Text` 与 `Icon` 为全部文本与图标渲染原语；`HorizontalDivider`；表单原语 `Switch`（设置、音量弹层、录屏设置）、`Slider`（音量/亮度/倍速弹层）、`RadioButton`（标签排序弹层）、`Checkbox`（导入文件夹选择）；浮层与导航原语 `ModalBottomSheet`（网络媒体弹窗、目录标签弹层、播放器弹层，配 `BottomSheetDefaults.DragHandle`）、`AlertDialog`/`BasicAlertDialog`（经 `AppAlertDialog` 包装）、`TooltipBox`/`PlainTooltip`（经 `AppTooltip` 包装）、`TopAppBar`（经 `AppTopBar` 包装）、`DropdownMenu`（经 `AppDropdownMenu` 包装）、全局唯一提示宿主 `AppNoticeHost`、`CircularProgressIndicator`（经 `AppSpinner` 包装）。主题层用 `MaterialTheme` 注入九套自建 `ColorScheme`（`Color.kt` 的 `toColorScheme()`）、`Typography`（`Type.kt`）与 `Shapes`，表单控件配色统一走 `ui/theme/ControlColors.kt` 的 `SwitchDefaults`/`SliderDefaults`/`RadioButtonDefaults`/`CheckboxDefaults` 颜色规格。
  2. **交互控件保留自建共享组件**：`AppPrimaryButton`/`AppSecondaryButton`（`AppButtons.kt`）、`AppTextButton`、`AppFocusIconButton`、`AppClickableSurface`、`ChoiceChip` 与 `FilterToggleChip`/`TagFilterChip`（`ChoiceChip.kt`/`FilterChips.kt`）、`AppOutlinedTextField`（`BasicTextField` + `decorationBox`）、`MediaListRow`、`AppMediaCard`/`AppCardContainer`、首页底部与侧栏导航项 `HomeNavigationBarItem`/`HomeNavigationRailItem`（`HomeNavigationRail.kt`，非 M3 `NavigationBar`/`NavigationRail`）、`AppLinearProgress`/`PlaybackProgressBar` 与 `PlayerSeekBar`。M3 的 `AlertDialog`/`TooltipBox`/`TopAppBar`/`DropdownMenu`/`SnackbarHost`/`CircularProgressIndicator` 只作为上述包装组件的内部原语。
- **决策理由**：
  1. **统一焦点环与按压覆盖层、禁用 Material3 ripple**：`OneFrameTheme` 向 `LocalIndication` 注入 `AppFocusIndication`，作为全局唯一按压反馈策略（16% accent + 12% onAccent 按压覆盖层、按 `MaterialTheme.shapes` 推导圆角、TV/键盘下 3dp accent 外圈 + 2dp onAccent 内圈），交互控件经 `clickable/selectable/indication = focusIndication` 复用且不叠加 M3 ripple。M3 `Button`/`FilterChip`/`NavigationBar*` 等自带 ripple/state layer 与固定指示机制，直接替换会破坏统一的按压覆盖层与焦点环门禁。
  2. **TV/键盘可达性**：自建控件统一接入 `interactivePointerIcon`（桌面临界手型指针）、确定性初始焦点（`initialFocusGroup`/`rememberInitialScreenFocusRequester`）、弹窗/菜单/弹层关闭后的焦点归还与兜底（`restoreFocusOrFallback`/`moveFocusOrClear`），以及 TV 增强焦点环；TV 与键盘焦点只用 3dp `focusRing` 焦点环，不缩放。M3 默认组件不提供这组焦点契约，需要在每个调用点重新包装。
  3. **跨页面一致性门禁与视觉语言**：九套自建主题（shadcn 式发丝描边、平铺无阴影、自定义圆角/字距）与 `PaletteContrastTest`（文本 ≥4.5:1、非文本 ≥3:1、色觉与表面 ΔL）、`ThemeResourceConsistencyTest`、`DesignSystemGateTest`、`AccessibilityGateTest`、`design-adoption-audit.py`（`bare_alert_dialog`/`bare_outlined_text_field`/`bare_icon_button` 计数与设计 token 棘轮）共同约束跨页面一致性；M3 组件默认色调/形状/字阶/触达尺寸需要逐参数覆盖且难与九套主题的对比度门禁同源，自建共享组件已把 48dp 触达、Role 语义、stateDescription/liveRegion 与焦点环集中在一处维护。
  4. **Material You 动态配色未启用**：沿用 `docs/design-system.md` 的禁用色结论（§1.6），不启用系统动态取色（代码中无 `dynamicLightColorScheme`/`dynamicDarkColorScheme` 调用）。原因：壁纸派生色可能引入蓝色/青色系（与既有配色偏好和无蓝门禁冲突）且对比度不可控；九套人工校准主题（含纯黑 OLED）是品牌资产，必须整体通过 `PaletteContrastTest` 的对比度、色弱与表面 ΔL 门禁；当前 Material 3 仅使用九套主题到 `ColorScheme`/`Typography`/`Shapes` 的映射。
- **触发重新评估条件**：满足任一条件时重开本 ADR 并评估将特定控件迁移或试点 M3 组件：
  - (a) 进入 `ENG-36` 季度工具链/依赖升级窗口（Compose BOM / Material3 / Kotlin / AGP 升级），且新版 M3 组件提供稳定的无 ripple 指示/焦点环定制钩子、TV/键盘焦点与弹窗焦点管理能力；
  - (b) 自建共享组件在多个页面反复暴露缺陷、无障碍语义缺口或维护成本明显高于 M3 等价组件，或出现不要求 TV/键盘一体的新交互页面；
  - (c) 设计系统调整视觉语言（允许 M3 色调/抬升/形状体系，或决定提供受门禁约束的动态中性色）。
- **若触发迁移的验收底线**：先在单一页面试点（如设置列表行、主按钮或筛选芯片），保持 `AppFocusIndication`/按压覆盖层与禁用 ripple 策略；必须通过 `PaletteContrastTest`、`ThemeResourceConsistencyTest`、`DesignSystemGateTest`、`AccessibilityGateTest`、TV/焦点仪器测试（`TvFocusTest`、各页焦点归还用例）与 42 张主题/字号巡检基线，并记录维护面、APK 体积与冷启动对比数据。

## Android SDK 升级评估（API 36 / API 37）

> 评估日期：2026-12-18，v0.9.60 落实。`compileSdk` 与 `targetSdk` 均为 36。

- **当前基线**：`app/build.gradle.kts` 为 `compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`；`AndroidManifest.xml` 已声明 `android:enableOnBackInvokedCallback="true"`、`android:supportsRtl="true"`，`MainActivity` 声明 `resizeableActivity="true"` 且未锁定 `screenOrientation`。
- **预测性返回（Android 16 / API 36、Android 17 / API 37）**：Manifest 已启用 `enableOnBackInvokedCallback`；收藏、目录、导入与播放器页面使用 `AppNavigationBackHandler`（NavigationEvent）处理页面内返回，设置页在该入口上按 `backGestureProgress` 驱动 `SeekableTransitionState` 跟手过渡，播放页在手势进行中按进度预览收起控制层，播放路由另有 `BackHandler`；搜索页不拦截系统返回，连同关于、标签、隐藏媒体、播放记录详情等路由页面由 NavHost 预测式返回按手势进度驱动转场并出栈。`targetSdk` 36 已在 API 36 模拟器回归仪器测试；API 37 待评估。
- **Widget bitmap 内存上限**：按 `glance-appwidget-updates-and-memory` 评估，Android 17（API 37）的 `RemoteViews` 单次更新 bitmap 内存上限为 `6 × width × height` 字节（升级前以官方行为变更文档复核）。当前 `ContinueWatchingWidgetProvider` 只使用文本、矢量图标（`setImageViewResource` 写入 `ic_widget_play`/`ic_widget_pause`）、进度条与纯色背景，**不含任何 bitmap 图片**，未触达上限。若未来加入封面/缩略图/进度图：按 `calculateWidgetMemoryCapBytes(context) / distinctImageCount` 做字节预算，先两阶段下采样并优先 `RGB_565`/`ALPHA_8`，在 `provideGlance`/刷新路径一次性解码共享 `Bitmap`，避免每个部件重复解码。
- **其他 API 36/37 行为变更核对项**：大屏方向与尺寸可调整性（现有 `resizeableActivity="true"`，`MainActivity` 声明 `configChanges="orientation|screenSize|screenLayout|keyboardHidden"`，旋转不重建 Activity，播放页画面与控件约 400–600ms 连续过渡并延后切换系统栏）、edge-to-edge 系统栏（已 `enableEdgeToEdge()` 与 `safeDrawing` insets）、前台服务类型与后台启动限制（`PlaybackService` 为 `mediaPlayback`，`ScreenRecordingService` 为 `mediaProjection|microphone`）、媒体权限（已声明 `READ_MEDIA_VIDEO`/`READ_MEDIA_AUDIO`/`READ_MEDIA_VISUAL_USER_SELECTED`）与通知权限流程。
- **升级结论**：`compileSdk` 与 `targetSdk` 已升至 36，预测性返回、大屏、前台服务与权限在 API 36 模拟器回归仪器测试；API 37 待 Android 17 正式 SDK 与 AGP 支持稳定后按同一流程评估。升级前复跑 `scripts/preflight.sh --with-device-tests`、单元/Lint 与 42 张主题基线对比。

## Macrobenchmark 启动与滚动基准

- **模块**：`:macrobenchmark`（`macrobenchmark/`，`com.android.test` 插件，`targetProjectPath = ":app"`，`namespace = com.liyifan.oneframe.macrobenchmark`，`minSdk = 26`，`compileSdk = 36`，Kotlin 2.0.21 / AGP 8.7.3）。
- **被测变体**：`:app` 的 `benchmark` buildType，`initWith(release)` 继承 R8 混淆、资源精简与 Baseline Profile，使用 debug 签名，`isDebuggable = false`、`isProfileable = true`，`matchingFallbacks = ["release"]`。不改变既有 `debug`/`release` 变体、签名、Room schema 与 `scripts/release.sh`。
- **依赖**：`androidx.benchmark:benchmark-macro-junit4:1.2.4` 与 `androidx.test.uiautomator:2.3.0`，统一声明于 `gradle/libs.versions.toml`（`benchmarkMacroJunit4`）。
- **用例**：
  - `StartupBenchmark` 使用 `StartupTimingMetric`，对比 `CompilationMode.DEFAULT` 与 `CompilationMode.None()` 的冷启动 `timeToInitialDisplayMs` / `timeToFullDisplayMs`（历史上也称 startupTimeMs）。
  - `ScrollBenchmark` 使用 `FrameTimingMetric`；测量前由 `BenchmarkLibrarySeed` 向 MediaStore 写入 32 个 `Music/BenchNN` 音轨（1 秒静音 WAV）并经 UiAutomator 在导入页导入为 32 个文件夹，启动首页等待种子文件夹就绪后用 UiAutomator 在屏幕中部固定上滑 5 次，保证滚动期间真实渲染，产出 `frameDurationCpuMs` / `frameOverrunMs`（frameTiming）。
  - `StartupBenchmark` 空媒体库即可运行，不依赖真实媒体数据、网络与运行时权限；`ScrollBenchmark` 的种子媒体与媒体读权限（`pm grant`）由夹具自动准备，不依赖真实媒体文件与网络。
- **运行**：`./gradlew :macrobenchmark:connectedBenchmarkAndroidTest`；结果 JSON 位于 `macrobenchmark/build/outputs/connected_android_test_additional_output/`。
- **CI**：`.github/workflows/android-ci.yml` 的 `macrobenchmark` job 仅在 nightly `schedule` 与 `workflow_dispatch` 时于 API 34 模拟器运行并上传报告；首次失败后换新模拟器原样重试一次，两次失败仍判失败。
- **基线记录**：`docs/backlog/audits/benchmark-baseline.md` 提供指标说明、记录流程与空白模板，首次实测数据由主流程或真机补填。

## 后续演进方向

- **字幕**：读取同目录同名 `.srt/.ass/.vtt`，Media3 `SubtitleConfiguration` 注入并解析轨道选择；内嵌字幕轨道切换。
- **播放列表与自动连播**：`playlists` / `playlist_items` 表；顺序/循环/随机策略在 domain 层；播完倒计时下一集。
- **MediaSession 升级**：用 `MediaSessionService` 替换自定义前台服务，获得通知栏进度条、锁屏与系统媒体中心控制。
- **自动化测试**：为手势层、底部弹层、主题切换、横竖屏补充 Compose UI / 仪器化测试，并完成旋转过渡、逐秒位移与锁定圆环的真机体验回归。
- **媒体库**：搜索、排序、筛选、缩略图时间戳失效校验、SAF 导入。
