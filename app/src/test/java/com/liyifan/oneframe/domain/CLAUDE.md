module: test/domain/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  QueueDurationPolicyTest.kt: 播放队列总时长纯规则测试（QueueDurationPolicy.summarize 空队列无条目、单项总时长等于该项时长、多项求和、30 条长队列覆盖全部条目、超过 1 小时取小时与分钟、59 分 59 秒与 1 小时边界、未知时长条目按已知项求和并计数、全部未知时总时长为零且计数正确、毫秒不足一秒向下截断，9 个用例）
  FoldablePosturePolicyTest.kt: 折叠屏 tabletop 分区纯规则与接线门禁（非折叠/平坦/竖直返回不避让、半折水平返回上下分区与铰链带边界、零厚度折痕分区、越界/反向边界夹取、边缘铰链回退与首个匹配 feature 生效；WindowInfoTracker/FoldingFeature 读取、播放页与音频页 tabletop 分支接线及 androidx.window 1.3.0 依赖声明门禁，5 个用例）
  AbRepeatPolicyTest.kt: A-B 循环片段规则测试：空状态与清除、A 点 0 与正位置、A 点负位置与超出已知时长、未知时长允许设置、重设 A 清空 B、B 点缺 A 拒绝、最小间隔 1 秒与早于 A 拒绝、已知时长越界与未知时长允许、替换既有 B 点、到达 B 触发与 B 前不触发、仅单点或倒序范围不激活、格式占位回退（13 个用例）
  AppVersionTest.kt: 版本标签规范化、语义版本比较、多位数字段与非法输入回退测试（7 个用例）
  PlayerLaunchRoutePolicyTest.kt: 挂件/磁贴回退路由测试（正 mediaId 深链优先、null/负外部 id 回退受支持 URI、非法/缺失 URI 回首页、深链与 DynamicShortcutPolicy 契约、媒体 id 字符串仅解析正 id 5 个用例）
  PlaybackResumePolicyTest.kt: 续播起点（含向前回退、回退不低于 0、首次播放与已看完不应用回退、时长未知、负回退忽略）、进度落盘规则与 shouldPersistImmediately 暂停/seek 准入（正 mediaId、时长已知、非无痕）测试（16 个用例）
  PlaybackTransportPolicyTest.kt: 播放传输纯规则测试：HTTP/HTTPS 判定网络传输、content/file/android.resource/裸路径/ftp/null/空白判定本地、超时/重试/缓冲阈值正数与顺序约束（3 个用例）
  PlaybackShufflePolicyTest.kt: 播放队列洗牌纯规则测试：空/单/越界、当前项索引保留、元素完整性、注入随机源确定性与越界夹取、重复调用、originalIndexOf 与关闭洗牌恢复定位（12 个用例）
  QueuePlaybackPolicyTest.kt: 整目录播放队列纯规则测试：过滤非法/去重保序、空输入、顺序不调用随机源、Fisher-Yates 注入随机源确定性/越界/完整置换/首项可变、起始媒体解析与下标（17 个用例）
  PlaybackQueuePolicyTest.kt: 播放队列顺序规则测试：手动下一首、播放结束自动前进、OFF/ALL/ONE 循环、单条目、空队列、越界索引与本地化标签（经 DomainStringsTestRule 注入中文资源）；resolveEndAction 与 autoPlayNext 组合；removeQueueItem 移除当前项/前后项/单条目/越界/下标调整与 restoreQueueItem 撤销恢复；moveQueueItem 拖动排序重算当前下标与非法规格拒绝（39 个用例）
  ContinueWatchingShortcutPolicyTest.kt: 继续观看快捷方式目标选择测试：空/无效时间戳/乱序/仍取最近条目不受已播完与进度影响/同 id 去重/并列 id 兜底（7 个用例）
  ContinueWatchingPolicyTest.kt: 首页继续观看建议规则测试（14 个用例：第二轮播放仍指向当前条目、片尾阈值与零进度改用重新播放语义、主次条目不重复、未知时长正进度续播、不再回退旧未看完、目录隔离与自然排序、判定源码不读取 isWatchedCompleted/MediaWatchStatusPolicy 门禁）
  HomeLibraryPolicyTest.kt: 首页区块顺序、可见区块过滤、空态判断、最近播放排序截断与兜底、收藏目录/类型标签与按文件夹分组、收藏筛选与类型计数、标签过滤与叠加、组内排序升降序与稳定兜底、按位置分组测试（29 个用例）
  LyricsPolicyTest.kt: LRC 歌词解析纯规则测试（各种时间格式/多标签/offset 正负与夹取/BOM/元数据/坏行/间奏空行/当前行与下一行边界，16 个用例）
  TileStatePolicyTest.kt: 快速设置磁贴纯规则测试（三态判定、仅播放中激活、PLAY/PAUSE/APP 图标互异、opensApp、本地化 label 优先与空白/null 回退、默认标签互异，9 个用例）
  FrameStepPolicyTest.kt: 逐帧步进纯规则测试（帧率清洗/帧时长/正负与 0 方向/多帧/边界夹取/未知时长/溢出，10 个用例）
  DynamicShortcutPolicyTest.kt: 动态快捷方式纯规则测试（空/无效/已完成过滤、3 秒边界、倒序去重、上限、标题清洗回退截断、深链一致性、签名与确定性，15 个用例）
  DeepLinkPolicyTest.kt: DeepLink 纯规则测试（player/folder 有效与无效 id/大小写/路径编解码/控制字符/超长/userinfo/端口/片段/畸形 URI/编码往返，12 个用例）
  ExternalFilePolicyTest.kt: 外部文件接收纯规则测试：URI scheme 校验（content:// 非空 authority；file:// 仅共享存储根绝对路径并拒绝 /data、/etc、/proc 私有系统路径、.. 与编码穿越、authority、查询片段）、首个有效与 supportedIncomingUris 顺序去重、selectIncomingUris 上限截断与丢弃计数、displayName 清洗与 URI 解码回退截断、MIME/扩展名类型推断（14 个用例）
  NetworkMediaPolicyTest.kt: 网络媒体 URL 纯规则测试：空/超长/格式/http/ftp/缺主机、合法 HTTPS 查询片段端口 IPv6 中文、标题解码回退截断与音视频类型识别（13 个用例）
  M3uPlaylistPolicyTest.kt: M3U 播放列表纯规则测试：build 空/单/多条目、标题清洗与 emoji 截断、URI 跳过、时长转换、文件名净化；parse 标准 EXTINF/BOM/CRLF/注释/无 EXTINF/负与小数时长/坏行/超长行/2000 上限/往返；matchEntries 顺序/空库/trim/大小写/重复去重与计数（33 个用例）
  HistoryGroupingPolicyTest.kt: 历史日期分组纯规则测试：今天/昨天/同月/跨月/跨年、闰年、午夜边界、时区差异、空列表、非法时间与组内保序（9 个用例）
  HistoryPolicyTest.kt: 播放历史 lastPlayedAt 有效性、空状态判断、去重保留最新与倒序兜底、进度分组与进度比例夹取、五种筛选维度匹配与过滤保序、未看完边界、累计观看时长夹取与统计摘要求值测试（12 个用例）
  MediaScanProgressPolicyTest.kt: 媒体扫描进度纯规则测试（初始视频阶段、视频负值夹取、音频累计视频与音频数量、每 50 条上报节流边界，4 个用例）
  MediaFolderTreeTest.kt: 系统文件夹树构建、面包屑、勾选归一化与导入计划测试（8 个用例）
  RelativeFolderTreeTest.kt: 导入文件夹内部相对目录索引与计数测试（4 个用例）
  ImportedFolderMarkerPolicyTest.kt: 导入页已导入标记纯规则测试：精确匹配、祖先导入包含多层子目录、上级目录不匹配、相似前缀排除、大小写一致、根目录、首尾斜杠、多文件夹与空集合（10 个用例）
  LocalizedFallbackPolicyTest.kt: 网络/外部/M3U/分享回退标题可注入本地化值测试（4 个用例）
  MediaFileSharePolicyTest.kt: 媒体文件分享纯规则测试：MIME 规范化、空白/`*/*`/`application/octet-stream` 回退、标题/文件名回退、空白折叠、80 码点截断与 emoji 代理对安全（10 个用例）
  StartupThemePolicyTest.kt: 启动主题纯规则测试：固定模式直用且不受系统明暗影响、SYSTEM 按系统明暗解析为 LIGHT/DARK 且强调色不变、解析结果永不为 SYSTEM 且不进入 BLACK（3 个用例）
  AppAppearancePolicyTest.kt: 外观模型与旧主题迁移唯一入口单测（默认 LIGHT+AMBER、存储键与枚举数量、SYSTEM 解析永不进入 BLACK、parseMode/parseAccent 合法键与非法回退、LegacyThemeId 九套旧主题 9 × 2 迁移表与未知旧键回退，6 个用例）
  AppIconStylePolicyTest.kt: 应用图标样式存储键解析、大小写空白归一与非法回退默认（3 个用例）
  ImportedFolderOrganizationPolicyTest.kt: 文件夹整理纯规则测试（pathKey 合并/拆分稳定、根路径、分组顺序、子目录提取与自然序，4 个用例）
  SeekPreviewPolicyTest.kt: 缩略图时间轴纯规则测试（400ms 时间桶、短/长视频预加载采样、最近缓存桶，4 个用例）
  AppSettingsDefaultsTest.kt: 设置默认值一致性（外观默认 LIGHT + AMBER、应用语言默认 SYSTEM 与常驻进度条默认开启）、默认对象备份往返（导出 themeMode/accent 与 appLanguage=system）与清键解析回退测试（3 个用例）
  ResourceLocalePolicyTest.kt: 资源语言解析纯规则与宿主接线门禁（中/英保留系统解析、其他系统语言回退英文、显式 CHINESE/ENGLISH 覆盖系统 Locale、SYSTEM 保持回退策略、OneFrameApplication/MainActivity attachBaseContext 经 withAppLocale 与 AppLocale 助手读取 AppLanguageStore 并 resolveResourceLocaleOverride + 仅 Locale 增量 Configuration + createConfigurationContext，4 个用例）
  PlaybackSharePolicyTest.kt: 播放时间点分享纯规则测试：正常文本、标题回退文件名与未命名、未知/零/负时长、小时级、相对路径空/有、空白换行折叠、超长按码点截断、emoji 代理对安全与分享主题（10 个用例）
  FolderListMetaPolicyTest.kt: 目录列表元信息纯规则测试：五种排序字段输出、日期时区与非法值、大小格式化、目录/文件名回退、百分比夹取与时长未知（13 个用例）
  FileNameEllipsisPolicyTest.kt: 长文件名中间省略测试（短名原样、扩展名与集数保留、emoji 码点安全、路径与非法上限边界，4 个用例）
  MediaTitlePolicyTest.kt: 媒体标题纯规则测试：空白折叠、中文/Emoji 码点、控制字符与斜杠允许、错误文案、displayTitle 回退（10 个用例）
  FolderAliasPolicyTest.kt: 文件夹显示名纯规则测试：空白折叠、中文与 Emoji、40 码点边界、控制字符/斜杠拒绝、错误与成功文案、displayName 回退（10 个用例）
  LibraryStatsPolicyTest.kt: 媒体库统计纯规则测试：空库、音视频汇总、负大小夹取、零条目文件夹、未知 folderId、五层排序、topFolders 上下界、重复文件夹去重与总量一致（9 个用例）
  FolderRescanPolicyTest.kt: 单文件夹重新扫描规则测试：精确目录匹配、子目录递归、相似前缀排除、存储根、空候选、斜杠与大小写规范化、名称回退、与首次导入计划一致、staleMediaIds 失效条目与空扫描全部失效及结果文案（11 个用例）
  FolderSearchPolicyTest.kt: 目录内搜索纯规则测试：查询规范化与空白非激活、空白关键词不过滤、标题/文件名大小写不敏感匹配、直属与递归目录归属、目录前缀相似边界（dir/directory2/Season1/Season10）、根目录直属与递归、路径首尾斜杠规范化、组合匹配与空白查询仅按范围过滤（11 个用例）
  NaturalOrderTest.kt: 自然排序规则测试（3 个用例）
  NumeralOrderTest.kt: F-33 中文数字自然排序规则测试（第1集/第一集/第十集/第100集、一百零五、一〇二、中阿混合、同值原文字兜底、解析失败回退、量词排除、单位解析与大数比较，9 个用例）
  TagPolicyTest.kt: 媒体标签纯规则测试：名称空白折叠与空串、空名拒绝、按码点限制与 emoji 代理对不切坏、首尾空白不计长度、控制字符/换行/制表符/斜杠拒绝、超长校验、错误文案可读性、查询空白与大小写不敏感匹配、自然序排序与 id 兜底、三态 ALL/SOME/NONE 判定、缺失媒体条目与重复 id、空媒体集合返回 NONE、applyToggle 全选移除与部分/未选添加、全选状态逐媒体切换后归零、标签合并校验 SAME_TAG/SOURCE_NOT_FOUND/TARGET_NOT_FOUND、合并目标过滤与说明文案、TagMergeStats 统计、filterSummaries 过滤保序与空白/大小写/无匹配（25 个用例）
  PlayerControlMathTest.kt: 双击区域、长按连续跳转阈值/边界/步数、手势进度、进度边缘磁吸、亮度与音量计算规则测试（9 个用例）
  InteractionTimingTest.kt: 交互时序常量（含弹层焦点/手势提示/轨道确认/焦点重试/帧预览防抖/进度快照/弹层退场轮询/更新提示横幅自动收起 5000ms）与 PlayerControlMath 长按常量引用一致性测试（2 个用例）
  PlaybackSpeedPolicyTest.kt: 倍速范围、步进、预设、预设磁吸、长按 2x、格式化、刻度尺主刻度 0.5–4.0 与次刻度 0.25× 抽稀 pitch ≥8dp 测试（8 个用例）
  VolumeGainPolicyTest.kt: 应用内音量 0–300% 映射、拖拽、关键档位磁吸、1x 采样原样直通、0 增益静音、PCM16/PCM Float 线性区与软限幅、softLimit 单调不硬削波与非有限值保护测试（11 个用例）
  AudioEqualizerPolicyTest.kt: 音频均衡器纯规则测试：六种预设固定 5 段增益表与范围、5 个中心频率升序、增益格式化、默认与自定义边界夹取及上下界颠倒、归一化越界夹取与错长度/null 回退、5 段范围校验、预设解析大小写与非法回退 FLAT、资源化预设标签、可选项不含 CUSTOM、默认常量、5→3/1/10 段与非法段数映射、resetCustom/normalizeBandValues/updateBand 编辑夹取与非法长度回退、assignedPresetAfterManualEdit 归属识别为预设或 CUSTOM、frequencyLabel/customLabel 频段标签（20 个用例）
  SleepTimerPolicyTest.kt: 定时停止截止、到期判断、倒计时格式、播完停止、自定义分钟夹取上下界/0/负数/超大值、startCustom 截止时间与 customMinutes、CUSTOM 不触发播完停止、刻度尺 0–120 范围/主刻度/强震整档/状态映射、渐弱因子线性/越界夹取/单调性/暂停判定/常量一致性测试（14 个用例）
  SpeedScopePolicyTest.kt: 倍速作用域切换、手动调速即时持久化裁决、默认倍速 1.0 与临时/锁定倍速不写持久设置门禁测试（5 个用例）
  PlaybackTrackPolicyTest.kt: 语言代码本地化映射与未知回退、语言标签归一、等价与偏好匹配（空偏好不覆盖默认）、偏好标签（含 zh/en/ja/ko/fr/de/es/ru/pt/it 别名）、声道标签、音轨/字幕标签组合、排序去重与重名后缀、关闭字幕选项、设置语言偏好解析与 id 解析测试（16 个用例）
  SubtitleFilePolicyTest.kt: 外挂字幕文件规则测试：MIME/语言/标签推断、关联编解码边界、UTF-8/UTF-16/GB18030 编码识别与 SRT/VTT/SSA/TTML 结构校验（23 个用例）
  SubtitleAutoMatchPolicyTest.kt: 同目录同名字幕/歌词自动匹配纯规则测试：同名大小写不敏感与语言/标记后缀接受、语言后缀优先于标记与无后缀、srt 优先于其余字幕格式、候选顺序无关确定性、字幕/歌词分池与不支持扩展名跳过、异名/非法后缀/目录不符/空文件名/缺媒体名跳过原因、mediaStem 去目录去扩展名、存储根相对目录键与规范化/合成（根目录空键仅匹配根目录）、API ≤ 29 目录扫描能力矩阵、SAF 目录树文档 ID 卷前缀剥离与根目录、媒体目录在授权树内/树外相对层级判定、selectFromFileNames 复用 select 与跳过原因、API ≥ 30 授权树扫描能力矩阵（19 个用例）
  ScreenLayoutPolicyTest.kt: 横竖屏判断、扣除页面内边距与列间距的自适应列数（含 1280dp 6 列与最小瓦片校验）、主题网格列数与字体倍率 ≥1.5× 降单列与音频封面尺寸测试（5 个用例）
  SettingsCodecTest.kt: 外观默认 LIGHT + AMBER、模式与强调色存储键解析与互不联动、增强动效与长动效键默认 false 与解析、旧主题键迁移回退、长按倍速选项、倍速作用域/双击步长/布尔与速度/应用内音量解析回退、常驻进度条默认开启且显式 false 保持关闭（常驻标题已移除）、字幕文字颜色 amber 与旧 cyan 映射 amber 测试
  AutoPipPolicyTest.kt: 自动画中画纯规则测试：进入条件与各否决条件（含配置重建与应用内主动启动外部 Activity）、API 31+ 旧回调边界、宽高比回退与夹取（12 个用例）
  BackupJsonTest.kt: 共享手写 JSON 解析器测试（嵌套对象/数组/标量、转义与 Unicode 代理对、长字符串、重复键、深度上限、畸形输入与 parseObject 根类型，8 个用例）
  AppSettingsBackupTest.kt: 设置备份 JSON 编解码测试（含字幕文字颜色、均衡器、屏幕方向、手势开关、自动连播、常驻进度条默认开启与显式 false 保留（已移除的 persistentPlayerTitle 忽略）等字段 round-trip/旧备份缺省/非法回退/类型错误/字段特征校验拒绝任意 v1/v2 JSON 与媒体库备份，31 个用例）：v2 全字段（含首选音轨/字幕语言及扩充语言码 fr/ko 与 ger/por 别名、续播回退、仅离线模式、无痕播放、自动画中画与字幕大小/背景）与非默认设置 round-trip、12 套外观与默认值 round-trip、新外观键 themeMode/accent 解析与优先级及类型错误、v1 旧备份兼容导入且新字段用默认值、离线/无痕/自动画中画布尔解析、默认 false 及类型错误、字幕大小/背景存储键解析、未知值回退 STANDARD/SEMI 与字段类型错误、续播回退仅接受 0/3/5/10 与非法回退 0、语言偏好规范化与回退（未知码 ar/xx 回退空串）、未知字段与嵌套值忽略、非法/缺失版本失败、坏 JSON 失败、字段类型错误、旧主题键回退 LIGHT + AMBER、缺失字段默认值、越界值夹取与不支持选项回退、Unicode 转义解析、超 64KB 拒绝（16 个用例）
  SubtitleStylePolicyTest.kt: 字幕样式纯规则测试：四档字号 fractionalTextSize、NONE/OUTLINE 真透明底与黑色描边/85% 半透明底/实底、WHITE/YELLOW/AMBER/GREEN 文字颜色 ARGB（旧 cyan 映射 AMBER）、resolve 组合、存储键解析与未知值回退 STANDARD/SEMI/WHITE、默认值与资源化显示标签、4 色 × SEMI/SOLID × 白/中灰/黑帧合成对比度 ≥4.5:1 门禁与不透明度递进（19 个用例）
  IncognitoPolicyTest.kt: 无痕播放纯规则测试：进度落盘与最近播放更新禁止、非无痕正常记录、位置记录需非无痕且时长为正、无痕标识显示、开启无痕时全部规则一致性（5 个用例）
  MediaBrowsePolicyTest.kt: 观看状态边界、媒体类型过滤、仅收藏过滤、标签过滤 mediaIdsForTag/matchesTag（null/存在/不存在/重复对去重）、进度归一化、六种排序字段与升降序及兜底顺序测试（22 个用例）
  PlayerOrientationPolicyTest.kt: 播放器屏幕方向偏好纯规则测试：解析忽略大小写与非法回退 AUTO、存储键/标签/选项顺序（3 个用例）
  FontScalePolicyTest.kt: 字体大小四档存储键/标签/倍率、resolve/parse 合法值与非法值回退、storageKey/label 重载与主题倍率 0.8–1.4 夹取测试（5 个用例）
  MediaSelectionPolicyTest.kt: 目录页多选规则测试：选择模式派生、切换选中、非媒体目标忽略、仅媒体全选、全选/取消全选切换、可见保留、选中媒体 id 提取（过滤文件夹/未选/未知 id、去重、空输入）、部分/全选汇总与总时长夹取、批量收藏目标推导与空选择（23 个用例）
  MediaInfoPolicyTest.kt: 媒体信息纯规则测试：文件大小单位、时长 mm:ss/h:mm:ss 与本地化详述、分辨率非法值、编码 MIME 映射与后缀回退、码率/采样率、声道标签、流摘要、画面/声音技术行、轨道摘要与轨道选取规则（16 个用例）
  LibraryStatsAggregateTest.kt: computeAggregated 从 SQL 聚合输入组装媒体库统计、缺失文件夹汇总补零、重复文件夹保留首次、排序与去重一致及负值夹取（2 个用例）
  MediaSearchQueryLimitsTest.kt: 搜索查询与历史长度上限测试：normalizeQuery tokenizeQuery 截断到 MAX_QUERY_LENGTH=200、normalizeHistoryQuery 与 updateHistory 截断、encodeHistory 总存储长度不超过 MAX_HISTORY_STORAGE_LENGTH=4096 且保留最新条目、转义换行不突破总上限（4 个用例）
  MediaSearchPolicyTest.kt: 查询规范化、LIKE 通配符转义、标题/文件名不区分大小写匹配、未看完与类型筛选、仅收藏与标签组合筛选叠加、目录标签组装、匹配区间（空白查询、单次多次不重叠、忽略大小写、多词拆分、重叠与相邻合并、正则元字符字面量、emoji 代理对与长文本边界、大小写折叠长度变化）、多词 tokenizeQuery/AND 匹配与上限测试、搜索历史规范化/置顶/大小写去重/条数限制/删除/转义编解码与坏数据回退测试（41 个用例）
  ImportSelectionPreviewPolicyTest.kt: 导入已选总大小纯规则测试：空/单/多选择、父子归一防重复、负值夹取、根目录、无媒体与未知路径、大小格式化边界与进位（13 个用例）
  FolderTreeSearchPolicyTest.kt: 导入文件夹树搜索纯规则测试：空白恢复全量、子节点命中保留祖先链、父名不带动子节点、大小写、共享祖先去重、斜杠路径匹配、多命中保序、根节点命中、无匹配与空白不命中（14 个用例）
  PlayerGesturePolicyTest.kt: 播放手势开关纯规则测试（横向滑动/双击/长按开关与锁定状态判定，3 个用例）
  PlaybackErrorPolicyTest.kt: 播放错误分类纯规则测试：文件/格式/网络连接/网络超时/网络 HTTP/IO/未知 code 映射、message 关键词兜底、空白与详情截断（18 个用例）
  PlayerLockPolicyTest.kt: 播放页触控锁定纯规则测试：手势拦截、锁徽标显示、返回键解锁与默认放行、切集与进入 PiP 解锁（8 个用例）
  PipAspectPolicyTest.kt: 画中画宽高比规则测试：标准横屏约分、竖屏保留、超宽/超窄夹取至 0.418410–2.39、未知/非法尺寸回退 16:9 与全样本范围内正数分子分母（6 个用例）
  WidgetPlaybackPolicyTest.kt: 桌面小组件播放按钮纯规则测试（无媒体无历史/播放中/暂停/无媒体有历史/当前媒体优先/按钮可见性与图标互斥，7 个用例）
  PlaybackRestartPolicyTest.kt: 挂件/磁贴播放前准备纯规则测试（空闲态 PREPARE、结束态 SEEK_TO_START、就绪/缓冲态 NONE、空闲优先于结束态，4 个用例）
  WidgetPolicyTest.kt: 桌面小组件展示规则测试：短标题与空白折叠、超长中文按 18 码点含省略号截断、空白/非法上限/emoji 代理对安全、进度百分比夹取与四舍五入、片尾 3 秒未看完边界、时钟 mm:ss 与 h:mm:ss 及负值、进度副文案与未知时长、空态文案、更新时间空值与刚刚/分钟/小时/天边界（12 个用例）
  LibraryBackupTest.kt: 媒体库备份 JSON 编解码与合并规则测试：v1/v2/v3 编解码 round-trip、v3 隐藏标记 round-trip 与 v2 默认 false、isHidden 类型错误、v1 旧备份兼容 tags 为空、tags 缺失/null/空数组、非法标签过滤去重排序与 32 上限、tags 类型错误、字符串转义与 Unicode、未知字段忽略、版本校验与坏 JSON、字段类型/整数范围错误、URI 与条目结构错误、超 2MB 拒绝与 MAX_BYTES/MAX_SIZE_LABEL 常量断言、字段默认与归零、合并匹配与跳过统计、重复 URI 标签合并与保留最近播放时间、未匹配不产生孤立标签、sanitizeTags/shouldExport（27 个用例）
  SearchSortPolicyTest.kt: 搜索结果排序纯规则测试：五种字段升降序、空列表、稳定兜底、先筛选后排序、类型/收藏/标签组合筛选后排序（13 个用例）
  MediaCapturePolicyTest.kt: 视频截图纯规则测试：非法字符去除与控制字符转空格、首尾空白与点修剪、空/非法标题回退、固定 UTC/Asia/Shanghai 时间戳文件名、PNG/JPEG 扩展名与 MIME、60 码点截断且不拆分代理对、尺寸上限内不变与超 8192 等比缩放到 4096 且至少 1 像素、非法尺寸与非法上限返回 null、路径与 MIME 常量（12 个用例）
  PlaybackHistoryPolicyTest.kt: 播放记录详情纯规则测试（区间并集精确覆盖与夹取、90% 覆盖率边界与播完会话已看完、持久已看完、50 次与 1 年保留裁剪先到先删、入口仅正 mediaId，7 个用例）
  LibraryBackupMergeTest.kt: 媒体库备份合并与导出范围纯规则测试（按 URI 匹配合并统计、重复 URI 保留最近时间与标签并集、已看完合并、空 URI 跳过、sanitizeEntry/sanitizeTags/shouldExport，9 个用例）
  PlaybackSessionPolicyTest.kt: 播放会话纯规则测试（区间排序合并与 2 秒间隔阈值边界、空区间丢弃、10 秒位置容差与 30 分钟时间窗并入/重看/超时新开会话、3% 与 10 秒尾阈值、尾段实际播放 ≥5 秒才算播完且拖到结尾播 1 秒不算）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
  MediaWatchStatusConsistencyTest.kt: 观看状态权威规则跨策略一致性测试（自然播完归零后状态徽标、目录筛选、搜索未看完、历史分组与列表进度统一）
