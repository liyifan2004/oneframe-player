module: domain/
level: L2
parent: ../CLAUDE.md
members:
  InteractionTiming.kt: 交互停留、重试与轮询时序纯常量真相源（步长键长按 350ms 延迟/150ms 间隔、HUD 停留 1100ms、控制层自动隐藏 5000ms、更新提示横幅无操作自动收起 5000ms、锁层隐藏 3000ms、弹层焦点归还等待 240ms、手势提示停留 4000ms、播放页手势撤销入口停留 4000ms、弹层初始焦点重试 120ms、轨道切换确认 1200ms、焦点重试 80ms、帧预览防抖 12ms、进度快照轮询 200ms、弹层退场轮询 16ms、重置手势引导内联提示停留 2000ms）
  UserFacingStrings.kt: 领域层用户文案注入点（DomainStringKey/DomainPluralKey 资源键与 resourceName、UserFacingStrings 接口、UserFacingText.install/resetForTest/string/plural；未注入返回键名占位，由 data.AndroidUserFacingStrings 注入当前语言资源实现与测试注入中文资源）
  AbRepeatPolicy.kt: A-B 循环点校验、循环触发与显示格式化纯规则
  AppAppearance.kt: 主题外观模型与旧九套存储迁移唯一入口：AppThemeMode（SYSTEM/LIGHT/DARK/BLACK 与 storageKey、resolve(systemDark) 把 SYSTEM 解析为 LIGHT 或 DARK），AppAccentId（AMBER/MOSS/BERRY 与 storageKey），AppAppearance（mode + accent，默认 LIGHT + AMBER），AppAppearancePolicy（KEY_THEME_MODE="theme_mode"、KEY_ACCENT="accent"、KEY_LEGACY_THEME_ID="theme_id"、KEY_LEGACY_FOLLOW_SYSTEM_THEME="follow_system_theme"，parseMode/parseAccent 非法回退默认，migrateLegacy(themeIdKey, followSystemTheme) 按旧九套主题与跟随系统开关映射新外观），LegacyThemeId 九套旧存储键（只保留 storageKey 与 toAppearance(followSystemTheme) 映射：跟随系统→SYSTEM，其余 ZINC_LIGHT/PAPER_CINNABAR/ROSE_PLUM/MOON_BAMBOO→LIGHT、ZINC_DARK/INK_GILT/PINE_PERSIMMON/NIGHT_BERRY→DARK、AMOLED_BLACK→BLACK；强调色 ZINC_*/INK_GILT/PINE_PERSIMMON/AMOLED_BLACK→AMBER、MOON_BAMBOO→MOSS、PAPER_CINNABAR/ROSE_PLUM/NIGHT_BERRY→BERRY）
  AppIconStyle.kt: 桌面图标样式枚举与解析
  AppSettings.kt: 应用设置模型（seekForwardStepMs 默认 10 秒、seekBackwardStepMs 默认 5 秒，可选 1/3/5/10/15/30 秒，缺失或非法回退默认；persistentPlayerProgress 默认开启，缺失解析回退 true，显式 false 保持关闭（旧 persistentPlayerTitle 已移除）；enhancedMotionEnabled 与 longMotionEnabled 默认关闭（键 enhanced_motion_enabled / long_motion_enabled，缺失或非法回退 false））、应用语言枚举 AppLanguage/AppLanguagePolicy（system/zh/en，默认 SYSTEM）与存储键编解码，首选音轨/字幕语言支持跟随默认与 zh/en/ja/ko/fr/de/es/ru/pt/it 并接受语言别名与区域变体归一；AppSettings 持有 appearance（AppAppearance，默认 LIGHT + AMBER）；FontScaleOption.label 与 PlayerOrientationOption.label 经 UserFacingText 读取资源
  AppSettingsBackup.kt: 设置备份 JSON 编解码与校验（seekForwardStepMs/seekBackwardStepMs 与 persistentPlayerProgress 导出并兼容旧键 doubleTapSeekStepMs（回退为快进步长）与 persistentPlayerChrome（旧 persistentPlayerTitle 字段忽略），先拒绝含媒体库 items 的文件，再校验版本 v1/v2 与至少一个已识别设置字段，否则返回 NOT_SETTINGS_BACKUP 且不覆盖现有设置；导出写 themeMode 与 accent，导入同时接受新键与旧键 themeId/followSystemTheme（旧键经 AppAppearancePolicy.migrateLegacy 迁移），appLanguage 字段可选，缺失/非法回落 SYSTEM，类型错误触发 FIELD_TYPE_ERROR；Failure.message 经 UserFacingText 读取 settings_backup_detail_* 资源）
  AppVersion.kt: 版本标签规范化与语义版本比较
  AudioEqualizerPolicy.kt: 均衡器预设表、频段映射、自定义 5 段增益规则与频段滑杆常量（BAND_SLIDER_STEPS 29 对应 1 dB 离散、BAND_CENTER_GAIN_DB 0、BAND_MAGNETIC_RANGE_DB 1）；presetLabel 经 UserFacingText 读取 player_eq_preset_* 资源
  AutoPipPolicy.kt: 自动画中画进入判定（含配置重建与应用内主动启动外部 Activity 否决、API 31+ 旧回调边界）与宽高比换算入口
  BackupJson.kt: 手写 JSON 解析与转义基础设施
  ContinueWatchingPolicy.kt: 首页继续观看建议与快捷方式目标规则（主条目恒为最近播放条目，候选与目标只按 lastPlayedAt 选取且模型不携带 isWatchedCompleted、不调用 MediaWatchStatusPolicy；primaryIsResume 仅表示当前正进度未落入片尾 3 秒阈值用于区分继续播放与重新播放，nextItemId 为同目录同类型自然排序下一项；快捷方式 latestResumable 取最近有效历史条目）
  DeepLinkPolicy.kt: oneframe:// 深链解析与目标校验（Player/PlayerSession/Folder；oneframe://player/external 会话深链与 playerSessionDeepLink）
  DynamicShortcutPolicy.kt: 动态快捷方式条目选择、标题清洗（空标题经 MediaTitlePolicy 本地化回退）、HISTORY_FETCH_LIMIT 历史映射上限与深链生成
  ExternalFilePolicy.kt: 外部打开/分享 URI 校验（content:// 要求非空 authority；file:// 仅接受 /sdcard/、/storage/、/mnt/sdcard/ 共享存储根下的绝对路径并拒绝 authority、查询/片段与 .、.. 路径段含编码穿越）、selectIncomingUris 上限截断与丢弃计数、经 UserFacingText 读取资源的标题回退与媒体类型推断
  FileNameEllipsisPolicy.kt: 长文件名码点安全中间省略
  FoldablePosturePolicy.kt: 折叠屏姿态分区纯规则（FoldDisplayState FLAT/HALF_OPENED、FoldDisplayOrientation HORIZONTAL/VERTICAL、FoldDisplayFeature 与 FoldTabletopPartition；resolveTabletopPartition(features, windowHeightPx) 仅在 HALF_OPENED 且水平铰链时返回 avoidHinge=true 与夹取后的铰链带上下边界及上下分区高度，零厚度折痕仍分区，边缘/整窗覆盖/非法窗口高度回退 avoidHinge=false）
  FolderAliasPolicy.kt: 文件夹显示名规范化与校验（displayName 支持本地化回退名、isRootFolder 判定空路径根文件夹；回退名、错误与成功文案经 UserFacingText 读取资源）
  FolderListMetaPolicy.kt: 目录列表元信息格式化（日期/大小/回退/百分比，进度元信息经 UserFacingText 读取 folder_list_meta_* 资源：未播放/播放中 N%/已播完）
  FolderRescanPolicy.kt: 单文件夹重新扫描计划与失效条目筛选规则（buildPlan、staleMediaIds/ExistingMediaIdentity；提示文案与结果复数经 UserFacingText 读取 home_rescan_* 资源）
  FolderSearchPolicy.kt: 目录内搜索范围与查询匹配规则
  FolderTreeSearchPolicy.kt: 导入文件夹树搜索与祖先链保留
  FrameStepPolicy.kt: 逐帧步进帧率清洗与帧时长计算
  HistoryGroupingPolicy.kt: 播放历史日期分组规则；日期标签经 UserFacingText 读取 history_date_* 资源
  HistoryPolicy.kt: 播放历史过滤、统计与进度比例规则（接受 isWatchedCompleted 持久已看完）
  HomeLibraryPolicy.kt: 首页与收藏页区块过滤、排序与分组规则；收藏目录标签去除与文件夹名重复的前缀，目录与类型元信息标签经 UserFacingText 读取 home_favorite_* 资源
  ImportSelectionPreviewPolicy.kt: 导入已选数量/大小预览规则
  ImportedFolderMarkerPolicy.kt: 导入页已导入文件夹标记与祖先匹配；标记标签经 UserFacingText 读取 import_marker_* 资源
  ImportedFolderOrganizationPolicy.kt: 已导入文件夹 pathKey、分组与 mergeTargetName 本地化根名参数
  IncognitoPolicy.kt: 无痕播放进度落盘与位置记录禁止规则
  LibraryBackup.kt: 媒体库备份 v1-v4 编解码与合并规则（v4 增加 isWatchedCompleted，v1-v3 缺省 false，重复 URI 已看完按任一为真合并）；Failure.message 经 UserFacingText 读取 library_backup_detail_* 资源
  LibraryStatsPolicy.kt: 媒体库统计纯规则（FolderInput/MediaInput/LibraryTotalsInput/FolderTotalsInput/FolderStats/LibraryStats；compute 汇总总数/视频/音频/总大小夹取负值/文件夹数与每文件夹统计，computeAggregated 从 SQL 聚合值组装并复用同一排序与去重规则，未知文件夹条目计入总量不归属文件夹，文件夹按占用/条目数/名称自然序/id 稳定排序；topFolders 取前 N；重复文件夹保留首个）
  LyricsPolicy.kt: LRC 歌词解析、当前行与下一行规则
  M3uPlaylistPolicy.kt: M3U 播放列表生成、解析与条目匹配规则；回退标题与文件名词干经 UserFacingText 读取资源
  MediaBrowsePolicy.kt: 目录浏览筛选、排序与进度归一规则（MediaSortField 含 NAME 与 NATURAL_DIGITS，后者委托 NumeralOrder）
  MediaCandidate.kt: 媒体扫描候选与导入汇总值对象
  MediaCapturePolicy.kt: 视频截图文件名、尺寸缩放与格式规则；回退标题经 UserFacingText 读取 player_capture_fallback_title 资源
  MediaFileSharePolicy.kt: 媒体分享/外部打开 MIME 规范化与通用 MIME（空白、`*/*`、`application/octet-stream`）按类型回退及主题文案规则；分享主题与选择器标题经 UserFacingText 读取资源
  MediaFolderTree.kt: 系统文件夹树构建、面包屑与导入计划（build/planImport 支持传入本地化根目录名；STORAGE_ROOT_NAME 经 UserFacingText 读取 home_internal_storage 资源）
  MediaScanProgressPolicy.kt: 媒体扫描进度纯规则（MediaScanStage VIDEO/AUDIO、MediaScanProgress 阶段与已读取数量、initial/video/audio 构造与 REPORT_INTERVAL=50 的 shouldReport 节流判定）
  MediaInfoPolicy.kt: 媒体大小/时长/编码/声道与技术行展示规则；未知/声道/时长/分隔符文案经 UserFacingText 读取资源
  MediaSearchPolicy.kt: 搜索纯规则（isUnfinished 委托 MediaWatchStatusPolicy；tokenizeQuery 按空白拆词/大小写不敏感去重/最多 MAX_QUERY_TOKENS=8 词，buildLikePattern 生成已转义前后通配 LIKE 子串模式，matchesQuery 多词 AND 跨标题与文件名匹配；MediaSearchFilter 全部/视频/音频/未看完/仅收藏；matchesFilter 兼容重载与组合筛选（单选 filter + favoritesOnly + allowedMediaIds 标签集合）；sortSearchResults 复用 MediaBrowsePolicy.compareMedia 按字段与方向排序（默认名称自然升序、兜底稳定）；matchRanges 多词忽略大小写匹配区间合并用于高亮；MatchRange 半开区间与 matchRanges 将查询按空白拆词、Locale.ROOT 大小写不敏感匹配所有不重叠出现、按 start 排序合并重叠与相邻区间且保持码点边界；normalizeQuery 去首尾空白、escapeLikePattern 转义 %/_/\\、buildLikePattern 生成前后通配模式、matchesQuery 标题/文件名不区分大小写匹配、matchesFilter 按类型与未播完筛选（UNFINISHED 排除已看完、包含未看零进度与观看中，可传 lastPlayedAt 识别自然播完归零）、buildLocationLabel 组装文件夹与相对目录标签；搜索历史规则 MAX_QUERY_LENGTH=200/MAX_HISTORY_STORAGE_LENGTH=4096、normalizeQuery 与 normalizeHistoryQuery 截断超长输入、normalizeHistoryQuery 空白返回 null、updateHistory 置顶/大小写不敏感去重/截断默认 10 条、removeHistory 忽略大小写删除、encodeHistory/decodeHistory 转义文本单行编解码），供 SearchViewModel、MediaRepository、HighlightedText 与 FolderMediaItems 使用；根位置回退标签经 UserFacingText 读取 search_location_root 资源
  MediaSelectionPolicy.kt: 目录页多选、全选与批量操作规则
  MediaTitlePolicy.kt: 媒体显示标题规范化、校验与回退规则；回退标题与校验/结果文案经 UserFacingText 读取资源
  MediaType.kt: 媒体类型枚举 VIDEO/AUDIO
  MediaWatchStatusPolicy.kt: 媒体观看状态权威判定规则（可选 isWatchedCompleted 持久已看完标记优先判定 WATCHED）；unfinishedProgressFraction 仅观看中条目返回进度比例，已看完与未看返回 0 用于目录缩略图进度条；currentPlaybackPositionMs 提供不读取完成标签的当前播放进度位置（正进度夹取全长、零进度有播放时间按自然播完取全长）供目录外展示
  NaturalOrder.kt: 文件名自然排序比较器
  NumeralOrder.kt: 阿拉伯数字与中文数字统一按数值比较的自然排序比较器 NumeralOrder 与纯函数 parseChineseNumeral（解析十二/一百零五/一〇二/两/万/亿，同值按原文字兜底，单个中文数字后紧跟量词起个次样些点般时不视为数字，无法解析片段回退文字比较）
  NetworkMediaPolicy.kt: 网络媒体 HTTPS 直链校验与音视频类型推断；回退标题与 URL 错误文案经 UserFacingText 读取资源
  PipAspectPolicy.kt: PiP 宽高比约分、范围夹取与 16:9 回退
  PlaybackErrorPolicy.kt: 播放错误分类、友好文案、isRetryable 重试准入与详情截断规则（FILE_UNAVAILABLE/UNSUPPORTED_FORMAT 两类不可重试，其余五类可重试；MESSAGE_* 经 UserFacingText 读取 player_error_* 资源，关键词表为内部匹配键）
  PlaybackQueuePolicy.kt: 播放队列上一首/下一首、循环、移除、撤销与拖动排序下标重算规则（moveQueueItem 返回 QueueMoveResult/QueueMoveRejection）；RepeatMode.label 经 UserFacingText 读取 player_repeat_* 资源
  PlaybackRestartPolicy.kt: 播放器播放前准备纯规则（PlaybackRestartAction NONE/PREPARE/SEEK_TO_START，resolve(isIdle, isEnded) 空闲优先 prepare、结束态回到开头、其余无需准备），供挂件与磁贴在非播放态调用 play() 前使用
  PlayerLaunchRoutePolicy.kt: 挂件/磁贴回退打开页面路由与会话通知路由纯规则（PlayerLaunchRoute：LibraryMedia(mediaId)/ExternalMedia(uri)/AppHome；resolve(mediaId, mediaUri) 正 id 优先库内深链，null/外部媒体才取受支持外部 URI，否则首页；sessionActivityDeepLink 正 id 走库内深链、外部/空 id 走 oneframe://player/external；deepLinkForLibraryMedia 委托 DynamicShortcutPolicy.deepLinkFor，mediaIdFromPlayerString 仅解析正库内 id）
  ResourceLocalePolicy.kt: 资源语言解析纯规则（resolveResourceLocaleOverride(locale, appLanguage)：CHINESE→Locale.SIMPLIFIED_CHINESE、ENGLISH→Locale.ENGLISH，SYSTEM 维持非 zh/en 系统语言返回 Locale.ENGLISH 覆盖、中/英返回 null 保留系统解析，供 Application 与 MainActivity attachBaseContext 使用）
  PlaybackResumePolicy.kt: 续播起点、进度落盘阈值与立即落盘准入规则
  PlaybackSharePolicy.kt: 播放时间点分享文本构建规则；正文、主题、回退标题与未知时长经 UserFacingText 读取资源
  PlaybackShufflePolicy.kt: 播放队列洗牌与原始索引恢复规则
  PlaybackSpeedPolicy.kt: 倍速范围、步进、预设与格式化规则；刻度尺主刻度与强震整档 RULER_MAJOR_SPEEDS=0.5 的倍数 0.5–4.0，刻度尺次刻度步长 RULER_MINOR_TICK_STEP=0.25（仅绘制密度，0.05 吸附不变）
  PlaybackTrackPolicy.kt: 轨道标签、语言偏好匹配、排序与 id 解析规则（常见语言码与 ISO 别名归一含 zh/en/ja/ko/fr/de/es/ru/pt/it，首选语言本地化标签覆盖同一集合；标签经 UserFacingText 读取 player_language_*/player_channel_* 等资源，LEGACY_LANGUAGE_NAMES 仅保留旧存储标签前缀解析）
  PlaybackTransportPolicy.kt: 网络 URI 判定与播放超时/重试/缓冲阈值常量
  PlayerControlMath.kt: 双击区域、长按重复、手势进度、磁吸与亮度音量计算
  PlayerGesturePolicy.kt: 手势开关生效判定
  PlayerLockPolicy.kt: 播放页触控锁定拦截与解锁规则
  QueueDurationPolicy.kt: 播放队列总时长汇总纯规则（QueueDurationSummary 持有 totalKnownMs/knownCount/unknownCount 及 itemCount/hasItems/totalSeconds/showsHours/hours/minutes/seconds 派生展示值，summarize 遍历全部传入时长：正时长累加求和，非正时长计为未知，溢出饱和；供 QueueSheetContent 在顶部标题行显示总时长、说明行显示未知时长数量）
  QueuePlaybackPolicy.kt: 目录可见列表播放顺序、洗牌与起始媒体解析
  RelativeFolderTree.kt: 相对目录树索引与计数（含 FolderCover 封面来源模型（uri、isVideo）、FolderDirectoryNode.covers、normalizePath 与 isWithinDirectory 子树归属判定，供目录隐藏空态统计）
  ScreenLayoutPolicy.kt: 横竖屏与宽度分级纯规则（ScreenWidthClass COMPACT<600/MEDIUM 600–840/EXPANDED≥840；contentMaxWidthDp 宽屏 840dp；recentCardWidthDp 随字体倍率放大；themeGridColumns(widthDp, fontScale) 默认 2 列/expanded 4 列、字体倍率 ≥ THEME_GRID_LARGE_FONT_SCALE(1.5f) 降为单列避免英文标题截断；gridColumns(widthDp, minTileWidthDp, horizontalPaddingDp, spacingDp, fontScale) 按字体倍率放大最小瓦片宽度，常规字号最少两列、字体倍率 ≥ GRID_LARGE_FONT_SCALE(1.3f) 允许降为单列；audioArtworkSizeDp）
  SeekPreviewPolicy.kt: 进度条缩略图时间桶与预加载采样规则
  SleepTimerPolicy.kt: 定时停止截止、倒计时、渐弱与自定义分钟规则；刻度尺常量 RULER_MAX_MINUTES=120、RULER_STRONG_STEP_MINUTES=5、RULER_MAJOR_MINUTES=0/15/30/45/60/90/120、RULER_STRONG_MINUTES=5 的倍数与 rulerMinutesFor(option, customMinutes) 将定时状态映射为 0–120 分钟（播完当前与未开启为 0）
  SpeedScopePolicy.kt: 倍速作用域与持久化规则（新媒体初始倍速与手动调速即时持久化裁决 ManualSpeedUpdate）
  StartupThemePolicy.kt: 启动主题纯规则，按 AppAppearance 与系统明暗经 AppThemeMode.resolve 解析出启动期生效外观（SYSTEM 解析为 LIGHT 或 DARK，强调色不变）
  SubtitleAutoMatchPolicy.kt: 同目录同名外挂字幕/歌词自动匹配纯规则（路径坐标统一为存储根相对目录：storageRelativeDirectory 合成导入文件夹 sourcePath 与条目 parentPath、normalizeDirectory 统一斜杠并丢弃首尾斜杠/空段/`.` 段（根目录为空串）、directoryKey 规范化后小写供策略与扫描器共用；MAX_SUBTITLE_DIRECTORY_SCAN_SDK_INT=29 与 isSubtitleDirectoryScanSupported 仅放行 API ≤ 29 的 MediaStore.Files 非媒体扫描，MIN_AUTHORIZED_TREE_SCAN_SDK_INT=30 与 isAuthorizedTreeScanSupported 仅放行 API ≥ 30 的 SAF 目录树扫描，treeRootDirectory 从目录树文档 ID 剥离卷前缀得到存储根相对目录，relativeDirectoryWithinTree 按目录段大小写不敏感判定媒体目录是否在授权树内并返回树内相对层级（树外返回 null）；mediaStem 去目录去扩展名；select 按大小写不敏感媒体主干匹配候选并严格比较目录键（根目录空键仅匹配根目录候选，目录不符跳过），接受 `.zh`/`.forced`/`.sdh` 等语言与标记后缀组合，字幕扩展名白名单 srt/ass/ssa/vtt/ttml 与歌词 lrc 分池，确定性优先级为语言后缀优先于纯标记后缀优先于无后缀、同后缀下 srt 优先于其余字幕格式、再以名称与 URI 字典序兜底保证输入顺序无关；返回 SubtitleAutoMatchSelection（subtitle/lyrics/skipped）并给出 MISSING_MEDIA_NAME/EMPTY_FILE_NAME/DIRECTORY_MISMATCH/UNSUPPORTED_EXTENSION/NOT_SAME_NAME 跳过原因，selectFromFileNames 将同目录文件名列表包装为候选并复用 select），供 data.SubtitleCandidateScanner 与播放页字幕/歌词自动附加使用；另提供 isPrimaryVolumeTree
  SubtitleFilePolicy.kt: 外挂字幕 MIME/语言/标签、关联编解码、BOM/UTF-8/UTF-16/GB18030 内容解码与 SRT/VTT/SSA/TTML 结构校验；displayLabel 回退与语言标签经 UserFacingText/PlaybackTrackPolicy 本地化
  SubtitleStylePolicy.kt: 字幕字号、位置、背景与文字颜色规则（NONE/OUTLINE 背景真透明、OUTLINE 黑描边、SEMI 85% 黑底、SOLID 实底；WHITE/YELLOW/AMBER/GREEN 暖调中性色，旧 cyan 存储值映射 AMBER；各枚举 displayLabel 经 UserFacingText 读取 settings_subtitle_* 资源）
  TagPolicy.kt: 媒体标签校验、匹配、切换与合并规则；错误与合并说明文案经 UserFacingText 读取 tags_* 资源
  TileStatePolicy.kt: 快速设置磁贴状态、仅播放中激活、PLAY/PAUSE/APP 图标语义与文案规则；默认标签经 UserFacingText 读取 tile_state_* 资源
  VolumeGainPolicy.kt: 0–300% 应用音量映射、刻度尺常量（RULER_STEP 0.05、RULER_MINOR_TICK_STEP 0.25、RULER_MAJOR_LEVELS/RULER_STRONG_LEVELS 0–3.0 每 0.5）、PCM16/Float 增益与软限幅规则（增益 ≤1 时采样原样直通不经软限幅，增益 0 输出静音）
  WidgetPlaybackPolicy.kt: 桌面小组件播放按钮状态与动作规则
  WidgetPolicy.kt: 桌面小组件展示纯规则（含 COMPACT_WIDGET_MIN_HEIGHT_DP=120 与 isCompactWidgetHeight 紧凑高度判定）；displayTitle 折叠空白并按码点截断标题（默认总长 18 含省略号，空白回退 widget_unknown_title）、progressPercent 夹取 0–100、isResumable 判断正进度且距片尾超过 3 秒、formatClock、progressLabel 按 widget_progress_format 资源（未知时长回退 widget_unknown_duration）、formatUpdatedLabel 按 widget_updated_* 资源生成相对文案、emptyTitle/emptySubtitle 读取 widget_continue_watching_empty_* 资源，回退与标签文案均经 UserFacingText 注入，不依赖 Android
  RotationTransition.kt: 全屏旋转过渡模式枚举 RotationTransition（INSTANT 即时 / SMOOTH 连续过渡与 storageKey；经 SettingsCodec 编解码持久化，由 AppSettings 持有并供播放页旋转接线使用）
  PlaybackHistoryPolicy.kt: 播放记录详情纯规则（COVERAGE_COMPLETION_PERCENT=90、MAX_SESSIONS_PER_MEDIA=50、SESSION_RETENTION_MS=365 天；isEntryAvailableForMedia 仅正 mediaId、unionRanges/rangeUnionCoverageMs/unionCoverageMs 精确区间并集与覆盖率、qualifiesForCompletion 任一播完或 ≥90%、isCompleted 持久或会话成立、sessionsToTrim 按结束时间倒序保留最近 50 次且不早于 1 年）
  PlaybackSessionPolicy.kt: 播放会话模型与纯规则（PlaybackSessionSource MANUAL/AUTO_RESUME/QUEUE_NEXT、WatchedRange、PlaybackSessionRecord 与 PlaybackSessionStore 边界；mergeRanges 排序并合并间隔 ≤2 秒的相邻区间、shouldMergeSession 位置容差 10 秒且时间窗 30 分钟、completionTailThresholdMs 取 3% 与 10 秒较大值、isSessionCompleted 要求尾段实际播放 ≥5 秒）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
