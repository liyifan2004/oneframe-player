module: test/data/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  MissingMediaScanPolicyTest.kt: 失效媒体扫描安全策略测试（UNKNOWN 比例过半中止阈值边界）
  AppLanguageStoreTest.kt: 应用语言轻量存储源码门禁（独立极小 app_language 单键文件与进程内缓存优先、缺失回退旧 app_settings 的 app_language、写入同步缓存、仓库语言变化/applyBackup/重置同步小文件与 attach 委托读取、Application 在后台 IO 迁移旧键，3 个用例）
  ImportTaskTest.kt: 导入任务状态机与应用级执行/事务回滚测试（防重复启动、进度更新与取消信号、终态消费、并发 tryStart 仅单一成功、空计划拒绝且不进入 Running、调用方取消不影响应用作用域、失败与取消整体回滚、后台导入进度上报、取消令牌在事务内取消整体回滚、后台导入状态流转）
  ThumbnailCachePolicyTest.kt: 缩略图磁盘缓存淘汰纯规则测试（上限内不淘汰、超限按最旧修改时间淘汰至 85% 目标、同时间戳按名称稳定排序、默认上限常量）
  ThumbnailDecodePolicyTest.kt: 缩略图解码尺寸与 OOM 降级测试（4K/8K 缩放目标尺寸、未知源方形包围、降半降级阶梯至最小值停止、磁盘采样率边界与 ThumbnailStore/FrameCache 缩放抽帧、采样解码与 OutOfMemoryError 捕获源码门禁）
  MediaAccessPermissionPolicyTest.kt: 媒体读取权限断言纯规则测试（Android 8–14 SDK 分支、Android 14 部分视频授权 READ_MEDIA_VISUAL_USER_SELECTED 计入视频可读但不判完整授权、hasMediaTypeReadAccess 按类型映射权限、仅视频或仅音频授权允许按已授权类型扫描且不判完整授权、无任何权限拒绝扫描、调用方委托与按类型跳过未授权源码门禁）
  MediaRepositoryBatchItemsTest.kt: getItemsByIds 保序、缺失跳过、重复去重与跨 400 分块批量查询测试；收藏/隐藏/观看/移除批量 IN 操作按 400 分块并汇总受影响行数（分块记录双测）
  MediaAssociationSnapshotTest.kt: 移除前外挂字幕/歌词关联快照、空输入与缺失存储回退、按 URI 过滤、移除后清理与撤销写回、读取/写回失败记录 AppLog 且不外泄异常的纯 JVM 测试（6 个用例）
  MediaRepositoryRecentHistoryTest.kt: getRecentHistory 按 lastPlayedAt/id 倒序、排除隐藏与未播放条目、limit 截断与默认上限测试；getHistoryIncludingHidden 保留隐藏已播条目顺序测试
  MediaItemProgressTest.kt: MediaItemEntity.progressFraction() 扩展单测（正常比例、越界夹取、未播放/未知时长回退 0、零进度有播放时间按自然播完取全长、第二轮正进度忽略 isWatchedCompleted，4 个用例）
  MediaLibrarySchemaGateTest.kt: 纯 JVM 迁移/索引源码门禁（校验 schema 11.json 版本 11 与 identityHash 闭环、playback_sessions 与 playback_session_ranges 建表 SQL 与 index_playback_sessions_mediaId 索引且既有六表保留、MIGRATION_10_11 注册且仅新建会话两表与索引不含 INSERT/ALTER 不回填旧进度；校验 schema 10.json 版本 10 与 identityHash 闭环、undo_log 建表字段与 index_undo_log_expiresAt 索引且既有五表保留；校验 schema 9.json 版本 9 与 identityHash 闭环、四个 media_items 索引含复合搜索索引 index_media_items_isHidden_addedAt_id 的列顺序、不含 media_items_fts 与 FTS 触发器；校验 8.json 历史基线无 FTS 与 7.json 仍保留 FTS4 配置；校验数据库 version 11、MIGRATION_9_10 新建 undo_log 与 expiresAt 索引且不修改既有表并注册、MIGRATION_8_9 新建复合索引并注册、MIGRATION_7_8 删除触发器与虚拟表、MIGRATION_6_7 历史保留、FTS 实体文件已删与 DAO 含 searchIdsByPatterns 且无 FTS 查询）
  MediaRepositorySearchTest.kt: MediaRepository.searchItems 搜索路径单测（单次多模式 id 查询后批量取实体保序与多词 AND/隐藏过滤/排序、man 同时命中 Man 与 Batman、tar 命中 Star Wars 词中子串且 art 不误命中的子串语义、词元跨标题与文件名命中、LIKE 通配符转义与空格查询不查库、与 matchesQuery 语义一致）
  PlaybackStateSnapshotStoreTest.kt: 进程内播放状态快照单测（初始未观测、noteEngineObserved、record 写入并标记观测、覆盖旧快照、noteEngineObserved 保留既有快照、resetForTest 清空快照与观测标记、并发读写快照配对一致）
  SubtitleCandidateQueryTest.kt: 同目录字幕候选扫描查询参数纯 JVM 单测（真实存储根相对目录样例下 API 29 RELATIVE_PATH = `目录/` 查询与 LIKE 通配符转义、API 26–28 DATA 前缀回退、Android 11+ 与根目录/空目录/空主干不构造查询、共享平台能力判定矩阵，5 个用例）
  FrameCacheTest.kt: 帧缓存共享内核纯 JVM 单测（SHA-1 文件名与 seek 预览目录/桶文件命名、flat/recursive 收集与用量统计、clearFlat/clearRecursive 清理、trimToLimits 最旧优先字节/文件数淘汰、trimSelected 策略淘汰、最大宽度等比高度计算、bindOrRelease 绑定成功不释放与绑定失败先释放再原样抛出且释放异常不掩盖原始错误）
  FrameCacheConvergenceGateTest.kt: ENG-10 共享帧缓存源码门禁（ThumbnailStore 与 PlayerSeekPreview 不直接构造 MediaMetadataRetriever/LruCache/createScaledBitmap，共享内核保留 OOM 捕获、缩放抽帧、释放、createRetriever 绑定失败先安全释放再抛出、SHA-1/JPEG 落盘与目录/上限/质量常量）
  AppPreferencesTest.kt: SharedPreferences 统一封装纯 JVM 单测（惰性获取一次、apply 异步与 commit 同步语义、类型读写与默认回退、remove/removeAll/clear、readAll 全键读取失败返回 null 与 replaceAll 清空后全类型写回含 putStringSet、类型校验与提交失败安全降级、IO 读写 helper 与异常记录 AppLog 及安全降级、歌词/字幕关联存储与授权目录树存储经注入假偏好后端可替换、授权目录树去重与非法 URI 拒绝）
  AppSettingsRepositoryTest.kt: 设置仓库纯 JVM 单测（内存 PreferenceFile 后端与 languageSync 记录器驱动真实 AppSettingsRepository：空后端默认值、非法/未知存储值读取回退（旧 persistent_player_title 键忽略）、旧 theme_id/follow_system_theme 键迁移写回 theme_mode/accent 并保留旧键、全部 setter 持久化与 StateFlow 更新且仅语言变化同步（含增强动效与长动效开关重建仓库后保持）、倍速作用域全局记住重开保持与仅当前媒体不持久化、applyBackup 清洗与语言同步、resetToDefaults 清空偏好/恢复默认/失败保留状态、读写异常记录 AppLog 并安全降级，9 个用例）
  AppSettingsSnapshotTest.kt: Robolectric 设置快照与可撤销重置测试（恢复默认设置撤销还原未知键类型、语言与 theme_mode/accent 外观、重启新建仓库实例后仍可撤销、重置失败不产生记录、快照解析与写回失败保持原值、Context 快照存储第二文件写失败回滚、回滚失败记录日志、拒绝不支持类型与非字符串集合、恢复器抛异常返回 false、捕获读失败中止重置不留记录、恢复读原值失败不改偏好、撤销日志写入失败回滚偏好、回滚失败记录日志，12 个用例）
  SettingsSnapshotCodecTest.kt: 设置原始快照编解码纯 JVM 单测（String/Boolean/Int/Long/Float/Set<String> 与特殊浮点往返、非法 JSON 与类型拒绝、不支持值类型拒绝，3 个用例）
  MediaRepositoryImportRestoreTest.kt: 导入恢复账本单测（importFolders 按 pathKey 恢复进度/最近播放/收藏/隐藏并复用或新建标签且忽略非法标签名、复用既有文件夹与已存在 URI 跳过不覆盖、空计划不建目录不读账本、450 条恢复键按 400 分块读取、单条恢复异常记录日志并继续其余条目，5 个用例）
  MediaRepositoryMissingMediaUndoTest.kt: 失效媒体清理可逆性 Robolectric 真实 Room + UndoRepository 单测（一次捕获并撤销恢复媒体行/标签关联/恢复账本前像与新增行/外挂字幕与歌词关联及自动匹配关闭标记、两次清理各自独立撤销且重复撤销幂等（含自定义 action 写入撤销日志）、删除注入失败事务回滚且无撤销记录、删库后 undo_log 写入失败回滚且外挂关联保持完整、无条目时不写撤销记录、关联快照编解码往返与非法载荷拒绝、外挂关联清理先于缩略图删除顺序门禁、可逆移除 applyRemoved 先记账后删缩略图顺序门禁、外部清理失败不影响已提交结果与撤销记录，9 个用例）
  MediaRepositoryFolderSnapshotTest.kt: 文件夹移除撤销快照单测（deleteFolder 快照目录/条目/标签/字幕歌词关联并清理与持久化恢复账本、关联快照 limitedTo 过滤、缺失目录仍清理残留条目返回 null、提交后外部清理失败不阻止已提交删除且快照可恢复、恢复账本写入失败整体回滚目录条目与账本、restoreRemovedFolder 事务恢复目录/条目/标签/外挂关联且可重复恢复并返回 RESTORED、关联写回失败返回 ASSOCIATIONS_INCOMPLETE 且数据库已恢复、路径冲突返回 FAILED 不写回关联并记录日志、同 id 目录存在时复用原 id，8 个用例）
  MediaRepositoryWritesTest.kt: MediaRepository 单条写操作单测（saveProgress 条件更新时间戳与后台写库异常日志、markAsWatched/resetPlaybackProgress 缺失/未知时长/成功/失败边界、收藏与隐藏写库及异常降级、历史单条移除撤销与清空最近播放保留进度、文件夹/媒体标题校验规范化与仅目标列更新、移除条目持久化恢复账本与缺失计数、批量观看/隐藏写库异常返回 0 并记录日志，6 个用例）
  MediaRepositoryUndoTest.kt: MediaRepository 撤销语义 Robolectric 内存 Room 集成测试（可逆方法合并到父级新父级与复用父级撤销恢复子文件夹/条目/标签且新建父级消失并生成含媒体数与目标名的摘要、批量可逆移除撤销恢复与提交前记账及外挂关联保留与 24 小时过期清理、可逆重置进度/标记已看/未看/隐藏/取消隐藏撤销恢复字段、批量隐藏写库影响 0 行时如实返回 0 且回滚不写撤销记录、合并与移除中途失败整体回滚且无撤销记录（失败回滚保留待修剪的移除 URI 账本）、删除文件夹事务失败回滚账本条目与目录、无变化短路不写撤销日志、旧公开方法直写不写撤销日志且撤销日志表为空、无运行中导入时 cancelImportFolders 返回 false、AndroidUndoSummaryStrings 资源解析含标签撤销文案与未注入撤销仓库的可逆合并直写回落，17 个用例）
  RemovedMediaAssociationStoreTest.kt: 可逆移除媒体关联账本纯 JVM 单测（记录/读取/覆盖/删除往返、空集合短路、损坏行跳过、读取失败回退空、写入失败返回 false、清空最后条目删除偏好键，6 个用例）
  MediaTagRepositoryTest.kt: 标签职责仓库单测（未注入 DAO 空流与空查询回退、摘要自然序与关联对观察、按媒体查标签 id 去重补空键并 900 分块、新建标签校验规范化重名、重命名 NotFound/同名短路/重名/成功、删除标签级联关联、合并校验与统计、批量添加去重忽略已存在、移除关联 900 分块、覆盖设置替换/清空与 900/500 分块写入，11 个用例）
  MediaTagRepositoryUndoTest.kt: 标签可逆删除/合并 Robolectric 内存 Room + 真实 UndoRepository 单测（删除后撤销恢复同 id 标签行与全部关联、合并后撤销恢复来源标签与关联并只移除新增目标关联保留原有目标关联、删除与合并中途抛错或合并返回 null 整体回滚且无撤销记录、缺失标签与合并校验失败不写撤销记录、标签在校验后消失返回来源或目标缺失、删除 0 行回滚返回 false 不写记录、旧直写方法不写撤销记录、删除或合并后新建同名标签再撤销返回 Failed(tag_name_taken) 且数据不变、未注入撤销仓库回落直写，10 个用例）
  MediaBackupRepositoryTest.kt: 媒体库备份仓储单测（导出仅含进度/收藏/标签/隐藏条目并按 URI 排序与标签自然序、导入写回进度/时间/收藏/隐藏并按 URI 新建或复用标签且未知 URI 跳过、空条目零统计、未注入 TagDao 全部标签关联计入失败、标签创建异常记录日志并按关联计失败、重复 URI 合并与空标签过滤，6 个用例）
  MissingMediaScannerTest.kt: 失效媒体扫描执行器与仓库入口单测（三态分类保序、检查异常计 UNKNOWN 并记录日志、UNKNOWN 过半中止清空候选、缺少权限原因、恰好半数不中止、固定 4 并发上限、取消异常重抛、findMissingMediaIds 未注入/空库/无权限预检/含隐藏条目扫描，11 个用例）
  PreferencesConvergenceGateTest.kt: ENG-11 偏好存储源码门禁（AppPreferences 惰性获取/异常记录/安全编辑/可注入后端、AppSettingsRepository 与歌词/字幕关联存储统一走 AppPreferences、AppLanguageStore 保留 attach 上下文直接读取例外、ui 层目录偏好/网络媒体历史/导入浏览/通知权限/搜索/播放器存储统一经 AppPreferences 且无直接 getSharedPreferences）
  undo/CLAUDE.md: 撤销基础设施单元测试子包（载荷编解码类型无损、多列主键与快照、旧格式复合键推断兼容与非法载荷拒绝、合并到未导入新父级保留标签关联、合并后新增内容时撤销前校验拒绝并整体回滚、通用撤销前校验注册点的通过/拒绝/异常/取消/未注册/幂等语义、行键构造与类型归一、Robolectric 内存 Room 删除/更新/新增主键撤销恢复、事务回滚、过期清理、offers 不丢、多条待恢复与损坏载荷）
  PlaybackSessionStoreTest.kt: Robolectric 内存 Room 播放会话存储测试（会话与区间往返、按媒体最新会话排序、replaceSession 替换区间、按媒体级联删除区间、重复主键区间致插入失败时新建会话与替换事务整体回滚保留旧区间、保存后持久已看完标记且重播不清除、累计覆盖率 ≥90% 标记已看完、50 次与 1 年保留策略裁剪）
  MediaRepositoryPlaybackHistoryTest.kt: Robolectric 内存 Room + 撤销仓库播放记录集成测试（重置观看进度清除已看完全部会话且撤销恢复、移出历史清除并撤销恢复、标记已看完在重播进度后保持且撤销恢复、清空播放记录保留已看完与进度、移除媒体清理会话且撤销恢复、清空最近播放清标记与全部会话）
  PlaybackSessionMigrationTest.kt: Robolectric v10→v12 文件库迁移测试（既有媒体进度保留、新建 playback_sessions 与 playback_session_ranges 表及列结构、不回填旧进度不伪造历史会话或区间、增加 isWatchedCompleted 列并按片尾进度/自然播完归零回填）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
