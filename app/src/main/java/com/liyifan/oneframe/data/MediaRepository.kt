/*
[INPUT]: 依赖 kotlinx.coroutines；依赖 util.AppLog；依赖 data.undo（UndoRepository、UndoRowKey、UndoScope、UndoSnapshotKind、UndoTable）；依赖同包 ImportedFolderDao、MediaItemDao、TagDao、MediaTagRepository、MediaBackupRepository、ImportedFolderEntity、MediaItemEntity、ThumbnailStore、SubtitleAssociationAccess、SubtitleAssociationStore、LyricsAssociationAccess、LyricsAssociationStore、UndoSummaryStrings、RemovedMediaAssociationAccess、MediaResumeStateDao、MediaAccessChecker、MissingMediaScanResult、MissingMediaAbortReason、scanMissingMediaItems、ImportTaskState、MediaProgressUndoDelegate、MediaHiddenUndoDelegate、MediaRemovalUndoDelegate 与 MediaRemovalSideEffects；以及委托 MediaRepositoryModels、MediaResumeLedger、MediaAssociationDelegate、MediaFolderOrganizationDelegate、MediaImportDelegate、MediaSearchDelegate；依赖 domain 的 PlannedImportFolder、ImportSummary、MediaType、FolderAliasPolicy、MediaTitlePolicy、MediaTitleError、SubtitleAssociation、FolderInput、FolderTotalsInput、LibraryTotalsInput、LibraryStats、LibraryStatsPolicy
[OUTPUT]: 导出媒体库结果与快照模型（见 MediaRepositoryModels.kt）与 MediaRepository（持有 tags: MediaTagRepository、backup: MediaBackupRepository；负责文件夹与条目观察、getFolderNames 全部已导入文件夹 id 到名称映射（单次读取文件夹表）、播放历史观察、收藏条目观察、媒体库统计观察、按 id 列表批量查询、关键词搜索、兄弟条目查询、导入任务启动/取消/终态消费与落库、进度保存、标记已看完与重置观看进度、收藏/隐藏标记更新、清空最近播放、历史条目移除与恢复、文件夹删除（恢复账本与删行同事务、外部清理在提交后）与撤销恢复（restoreRemovedFolder 布尔快捷结果与 restoreRemovedFolderResult 区分外挂关联失败与数据库失败）、合并/拆分/重命名文件夹、重命名媒体标题、批量移除媒体与可逆移除媒体、removeMediaByIdsUndoable 单事务可撤销移除媒体并捕获条目/标签/恢复账本/外挂关联前像、removeMediaByIdsReversible 目录页可逆移除并在事务前记账、保留外挂关联、可逆观看进度/标记已看完/隐藏与合并方法、restoreMediaAssociationsSnapshot 按 MEDIA_ASSOCIATIONS 快照写回外挂字幕/歌词关联与关闭标记、外挂字幕/歌词关联快照与写回、按实体快照恢复媒体条目、清理过期移除媒体关联账本、findMissingMediaIds 失效媒体扫描）
[POS]: data 层的媒体库主入口。Room DAO、ThumbnailStore、SubtitleAssociationStore、LyricsAssociationStore、MediaAccessChecker 与导入任务协作，对 UI 暴露 Flow 观察与挂起写操作；导入通过 MediaImportDelegate 在应用级作用域执行，恢复账本、关联快照、文件夹整理与搜索查询分别委托内部类；观看进度/隐藏/移除的旧方法保持直写不写撤销日志，mergeGroupIntoParentReversible 注入撤销仓库时经 MediaFolderOrganizationDelegate 写含文件夹数、媒体数与目标名的撤销日志、未注入时回落直写，其余目录页专用可逆方法（…Reversible）分别委托 MediaProgressUndoDelegate、MediaHiddenUndoDelegate、MediaRemovalUndoDelegate 在注入撤销仓库时以基座 perform 单事务捕获前像并写撤销日志、无变化短路、未注入时回落直写，可逆移除在事务前记录移除 URI 账本、保留外挂字幕/歌词关联并供 24 小时后清理；removeMediaByIds 与 removeMediaByIdsUndoable 共用纯数据库核心 removeMediaItemsFromDatabase（持久化账本 + 删除媒体行），removeMediaByIdsUndoable(action 默认 ACTION_REMOVE_MISSING_MEDIA，可由其他批量移除调用方覆写撤销日志 action) 在 UndoRepository.perform 单事务内按 id 捕获媒体行与标签关联前像、按 pathKey 捕获已有恢复账本前像并记录新增账本主键、以媒体 id+URI 条目 JSON 捕获外挂关联快照后再执行数据库核心删除，事务成功返回后才经 cleanupRemovedMediaExternalState 清理缩略图与外挂关联（外部清理异常记录 AppLog 但不改变已提交结果，取消异常继续传播），事务内异常整体回滚且不产生不可回滚副作用；MEDIA_ASSOCIATIONS 载荷条目与编解码位于同包 MediaAssociationSnapshot.kt（MediaAssociationSnapshotEntry 与 MediaAssociationSnapshotCodec）；observeLibraryStats 的聚合计算经 flowOn(Dispatchers.Default) 在后台执行，不占用主线程；restoreRemovedFolderResult 先经 MediaAssociationDelegate.applyMediaAssociationsAtomically 写回外挂关联（失败回滚已写条目且数据库未改动，返回 ASSOCIATION_FAILURE），成功后再在单次事务内恢复目录记录、媒体条目与标签关联（事务失败回滚关联与数据库事务，返回 DATABASE_FAILURE）；不删除设备原始文件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoRowKey
import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.FolderInput
import com.liyifan.oneframe.domain.FolderTotalsInput
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.LibraryStats
import com.liyifan.oneframe.domain.LibraryStatsPolicy
import com.liyifan.oneframe.domain.LibraryTotalsInput
import com.liyifan.oneframe.domain.MediaTitlePolicy
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class MediaRepository(
    private val folderDao: ImportedFolderDao,
    private val mediaItemDao: MediaItemDao,
    private val externalScope: CoroutineScope,
    private val thumbnailStore: ThumbnailStore? = null,
    private val subtitleAssociationStore: SubtitleAssociationAccess? = null,
    private val lyricsAssociationStore: LyricsAssociationAccess? = null,
    private val tagDao: TagDao? = null,
    private val mediaAccessChecker: MediaAccessChecker? = null,
    private val resumeStateDao: MediaResumeStateDao? = null,
    private val associationDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val undoRepository: UndoRepository? = null,
    private val undoSummaryStrings: UndoSummaryStrings? = null,
    private val removedMediaAssociationStore: RemovedMediaAssociationAccess? = null,
) {
    init {
        require((undoRepository == null) == (undoSummaryStrings == null)) {
            "撤销仓库与撤销文案提供者必须同时注入"
        }
    }

    /** 标签读写边界：摘要与关联对观察、标签校验与合并、媒体批量关联。 */
    val tags: MediaTagRepository = MediaTagRepository(tagDao)

    /** 媒体库备份边界：导出备份条目与按 uri 导入恢复进度、收藏与标签。 */
    val backup: MediaBackupRepository = MediaBackupRepository(mediaItemDao, tagDao)

    private val resumeLedger = MediaResumeLedger(
        folderDao = folderDao,
        mediaItemDao = mediaItemDao,
        tagDao = tagDao,
        resumeStateDao = resumeStateDao,
    )
    private val associationDelegate = MediaAssociationDelegate(
        subtitleAssociationStore = subtitleAssociationStore,
        lyricsAssociationStore = lyricsAssociationStore,
        associationDispatcher = associationDispatcher,
    )
    private val folderOrganization = MediaFolderOrganizationDelegate(
        folderDao = folderDao,
        mediaItemDao = mediaItemDao,
        undoRepository = undoRepository,
        summaryStrings = undoSummaryStrings,
    )
    private val searchDelegate = MediaSearchDelegate(mediaItemDao = mediaItemDao)
    private val importDelegate = MediaImportDelegate(
        folderDao = folderDao,
        mediaItemDao = mediaItemDao,
        resumeLedger = resumeLedger,
        externalScope = externalScope,
    )
    private val progressUndo = MediaProgressUndoDelegate(mediaItemDao, undoRepository, undoSummaryStrings)
    private val hiddenUndo = MediaHiddenUndoDelegate(mediaItemDao, undoRepository, undoSummaryStrings)
    private val removalCleanupDone = AtomicBoolean(false)
    private val removalSideEffects = MediaRemovalSideEffects(
        thumbnailStore,
        subtitleAssociationStore,
        lyricsAssociationStore,
        removedMediaAssociationStore,
        associationDispatcher,
    )
    private val removalUndo = MediaRemovalUndoDelegate(
        mediaItemDao,
        resumeLedger,
        undoRepository,
        undoSummaryStrings,
        removalSideEffects,
    )

    /** 后台导入任务状态：进行中、成功汇总与来源路径或失败详情；终态保留到页面消费。 */
    val importTaskState: StateFlow<ImportTaskState> = importDelegate.state

    /**
     * 在应用级作用域启动批量导入，离开页面后仍继续执行；重复提交或空计划返回 false。
     * 完成或失败写入 importTaskState，导入页观察状态并在重新进入时消费终态。
     */
    fun startImportFolders(plans: List<PlannedImportFolder>): Boolean = importDelegate.start(plans)

    /** 仅当状态仍等于 expected 时把终态清回 Idle，返回是否消费成功。 */
    fun consumeImportTaskState(expected: ImportTaskState): Boolean = importDelegate.consume(expected)

    /** 向当前运行中的导入任务写入取消标记并返回 true；当前没有运行中的导入时返回 false。 */
    fun cancelImportFolders(): Boolean = importDelegate.cancel()

    /**
     * 扫描媒体库中无法访问的条目（含隐藏媒体），只读不写库。
     * 未注入检查器返回 UNSUPPORTED；权限预检失败返回 PERMISSION_DENIED 且不检查任何条目；
     * 逐条检查时 MISSING 进入 missingIds、UNKNOWN 只计数，无法判断比例过半时清空候选并返回 UNKNOWN_RATIO_TOO_HIGH。
     */
    suspend fun findMissingMediaIds(): MissingMediaScanResult = withContext(Dispatchers.IO) {
        val checker = mediaAccessChecker
            ?: return@withContext MissingMediaScanResult(
                abortReason = MissingMediaAbortReason.UNSUPPORTED,
            )
        val items = mediaItemDao.getAll()
        if (items.isEmpty()) {
            return@withContext MissingMediaScanResult()
        }
        if (!checker.hasRequiredAccess()) {
            return@withContext MissingMediaScanResult(
                totalCount = items.size,
                abortReason = MissingMediaAbortReason.PERMISSION_DENIED,
            )
        }
        scanMissingMediaItems(items = items, checker = checker)
    }

    fun observeFolders(): Flow<List<ImportedFolderEntity>> = folderDao.observeAll()

    fun observeAllItems(): Flow<List<MediaItemEntity>> = mediaItemDao.observeAll()

    fun observeHistory(): Flow<List<MediaItemEntity>> = mediaItemDao.observeHistory()

    /** 最近播放历史的有界 Flow（默认前 20 条，上限 50 条），供动态快捷方式在 SQL 层限定行数。 */
    fun observeRecentHistory(limit: Int = DEFAULT_RECENT_HISTORY_LIMIT): Flow<List<MediaItemEntity>> = mediaItemDao.observeRecentHistory(limit.coerceIn(1, MAX_RECENT_HISTORY_LIMIT))

    /**
     * 最近播放历史的有界快照（默认前 20 条，上限 50 条），供桌面挂件与快捷方式只取所需条目，
     * 避免把整张播放历史表反序列化到内存。
     */
    suspend fun getRecentHistory(limit: Int = DEFAULT_RECENT_HISTORY_LIMIT): List<MediaItemEntity> = mediaItemDao.getRecentHistory(limit.coerceIn(1, MAX_RECENT_HISTORY_LIMIT))

    /** 播放历史完整快照（含隐藏条目），供清空最近播放前快照以完整撤销隐藏条目的播放时间戳。 */
    suspend fun getHistoryIncludingHidden(): List<MediaItemEntity> = mediaItemDao.getHistoryIncludingHidden()

    fun observeFolderById(folderId: Long): Flow<ImportedFolderEntity?> = folderDao.observeById(folderId)

    fun observeItemsByFolder(folderId: Long): Flow<List<MediaItemEntity>> = mediaItemDao.observeByFolder(folderId)

    fun observeFavorites(): Flow<List<MediaItemEntity>> = mediaItemDao.observeFavorites()

    /** 观察全部已隐藏条目，供隐藏管理页恢复显示。 */
    fun observeHiddenItems(): Flow<List<MediaItemEntity>> = mediaItemDao.observeHidden()

    /** 隐藏媒体数量，仅 SELECT COUNT(*)，供设置页入口计数。 */
    fun observeHiddenCount(): Flow<Int> = mediaItemDao.observeHiddenCount()

    /**
     * 轻量媒体库统计：SQL 只返回 COUNT/SUM 聚合与按文件夹分组计数，避免把整表实体读入 UI 内存；
     * 组装与排序复用 LibraryStatsPolicy.computeAggregated，并经 flowOn(Dispatchers.Default) 移出主线程。
     */
    fun observeLibraryStats(): Flow<LibraryStats> = combine(
        folderDao.observeAll(),
        mediaItemDao.observeVisibleTotals(),
        mediaItemDao.observeVisibleFolderSummaries(),
    ) { folders, totals, summaries ->
        LibraryStatsPolicy.computeAggregated(
            folders = folders.map { FolderInput(id = it.id, name = it.name) },
            totals = LibraryTotalsInput(
                totalCount = totals.totalCount,
                videoCount = totals.videoCount,
                audioCount = totals.audioCount,
                totalSizeBytes = totals.totalSizeBytes,
            ),
            folderSummaries = summaries.map {
                FolderTotalsInput(
                    folderId = it.folderId,
                    itemCount = it.itemCount,
                    totalSizeBytes = it.totalSizeBytes,
                )
            },
        )
    }.flowOn(Dispatchers.Default)

    suspend fun getFolderById(folderId: Long): ImportedFolderEntity? = folderDao.getById(folderId)

    /** 全部已导入文件夹 id 到名称的映射；单次查询文件夹表，供播放页标题拼接含已导入文件夹名的完整路径。 */
    suspend fun getFolderNames(): Map<Long, String> = folderDao.getAll().associate { folder -> folder.id to folder.name }

    suspend fun getItemById(mediaId: Long): MediaItemEntity? = mediaItemDao.getById(mediaId)

    /**
     * 按 id 列表批量查询媒体条目，分块查询以避免 SQLite 变量上限；
     * 返回顺序与入参一致，缺失 id 跳过，重复 id 不重复返回。
     */
    suspend fun getItemsByIds(ids: List<Long>): List<MediaItemEntity> {
        if (ids.isEmpty()) return emptyList()
        val uniqueIds = ids.distinct()
        val byId = LinkedHashMap<Long, MediaItemEntity>(uniqueIds.size)
        for (chunk in uniqueIds.chunked(ITEM_QUERY_CHUNK_SIZE)) {
            mediaItemDao.getByIds(chunk).forEach { item -> byId[item.id] = item }
        }
        val seen = HashSet<Long>(uniqueIds.size)
        return buildList(uniqueIds.size) {
            for (id in ids) {
                if (!seen.add(id)) continue
                byId[id]?.let { add(it) }
            }
        }
    }

    /** 多词 AND 子串搜索：标题或文件名需同时包含全部词元且排除隐藏条目，空白查询不访问数据库。 */
    suspend fun searchItems(query: String): List<MediaItemEntity> = searchDelegate.searchItems(query)

    suspend fun getSiblings(item: MediaItemEntity): List<MediaItemEntity> = searchDelegate.getSiblings(item)

    suspend fun importFolders(
        plans: List<PlannedImportFolder>,
        nowMs: Long = System.currentTimeMillis(),
    ): ImportSummary = importDelegate.importFolders(plans = plans, nowMs = nowMs)

    /** 立即写入进度，调用方挂起等待结果。 */
    suspend fun saveProgress(id: Long, positionMs: Long, nowMs: Long = System.currentTimeMillis()) {
        mediaItemDao.updateProgress(id = id, positionMs = positionMs, playedAt = nowMs)
    }

    /** 在应用级作用域写入进度，界面销毁时也能安全调用。 */
    fun saveProgressInBackground(id: Long, positionMs: Long) {
        externalScope.launch {
            try {
                mediaItemDao.updateProgress(
                    id = id,
                    positionMs = positionMs,
                    playedAt = System.currentTimeMillis(),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "后台保存播放进度失败 mediaId=$id positionMs=$positionMs", error)
            }
        }
    }

    /**
     * 标记为已看完：按 id 查条目，时长未知返回 DurationUnknown；
     * 仅写入 positionMs = durationMs，保持 lastPlayedAt 与 isFavorite 不变。
     * 直接写库，不写撤销日志、不发撤销提示。
     */
    suspend fun markAsWatched(mediaId: Long): PlaybackProgressResult = progressUndo.markAsWatched(mediaId)

    /** 目录页可逆标记为已看完：注入撤销仓库时在单事务内捕获前像并写撤销日志，已处于该进度时短路；失败记录 AppLog 返回 Failure。 */
    suspend fun markAsWatchedReversible(mediaId: Long): PlaybackProgressResult = try {
        progressUndo.markAsWatchedReversible(mediaId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "标记已看完失败 mediaId=$mediaId", error)
        PlaybackProgressResult.Failure
    }

    /**
     * 重置观看进度：按 id 查条目后写入 positionMs = 0 且 lastPlayedAt 置空，
     * 不改变 isFavorite；条目移出播放历史并在媒体库中恢复为未观看。
     * 直接写库，不写撤销日志、不发撤销提示。
     */
    suspend fun resetPlaybackProgress(mediaId: Long): PlaybackProgressResult = progressUndo.resetPlaybackProgress(mediaId)

    /** 目录页可逆重置观看进度：注入撤销仓库时在单事务内捕获前像并写撤销日志，已重置时短路；失败记录 AppLog 返回 Failure。 */
    suspend fun resetPlaybackProgressReversible(mediaId: Long): PlaybackProgressResult = try {
        progressUndo.resetPlaybackProgressReversible(mediaId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "重置观看进度失败 mediaId=$mediaId", error)
        PlaybackProgressResult.Failure
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) {
        mediaItemDao.setFavorite(id = id, favorite = favorite)
    }

    /** 批量更新收藏标记；空集合直接返回，去重后按 ITEM_QUERY_CHUNK_SIZE 分块更新避免 SQLite 变量上限。 */
    suspend fun setFavoriteBatch(ids: Collection<Long>, favorite: Boolean) {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return
        for (chunk in distinct.chunked(ITEM_QUERY_CHUNK_SIZE)) {
            mediaItemDao.setFavoriteBatch(ids = chunk, favorite = favorite)
        }
    }

    /** 批量标记为未观看：进度归零并移出历史，去重后按 ITEM_QUERY_CHUNK_SIZE 分块 UPDATE 并汇总受影响行数，不写撤销日志。 */
    suspend fun resetWatchedBatch(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        return try {
            progressUndo.resetWatchedBatch(distinct)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "批量重置观看进度失败 count=${distinct.size}", error)
            0
        }
    }

    /** 目录页可逆批量标记为未观看：注入撤销仓库时由其捕获变化前像并写撤销日志，无变化短路；失败记录 AppLog 返回 0。 */
    suspend fun resetWatchedBatchReversible(ids: Collection<Long>): Int = try {
        progressUndo.resetWatchedBatchReversible(ids)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "批量重置观看进度失败 count=${ids.distinct().size}", error)
        0
    }

    /** 批量标记为已看完：去重后分块 UPDATE 并汇总受影响行数（时长未知条目跳过），不写撤销日志。 */
    suspend fun setWatchedBatch(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        return try {
            progressUndo.setWatchedBatch(distinct)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "批量标记已看完失败 count=${distinct.size}", error)
            0
        }
    }

    /** 目录页可逆批量标记为已看完：注入撤销仓库时跳过时长未知条目并捕获变化前像写日志，无变化短路；失败记录 AppLog 返回 0。 */
    suspend fun setWatchedBatchReversible(ids: Collection<Long>): Int = try {
        progressUndo.setWatchedBatchReversible(ids)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "批量标记已看完失败 count=${ids.distinct().size}", error)
        0
    }

    /** 批量设置隐藏标记：去重后按 ITEM_QUERY_CHUNK_SIZE 分块 UPDATE 并汇总受影响行数，不写撤销日志。 */
    suspend fun setHiddenBatch(ids: Collection<Long>, hidden: Boolean): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        return try {
            hiddenUndo.setHiddenBatch(distinct, hidden)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "批量设置隐藏失败 hidden=$hidden count=${distinct.size}", error)
            0
        }
    }

    /** 目录页可逆批量设置隐藏标记：注入撤销仓库时捕获变化前像并写撤销日志，目标状态未变化时短路；失败记录 AppLog 返回 0。 */
    suspend fun setHiddenBatchReversible(ids: Collection<Long>, hidden: Boolean): Int = try {
        hiddenUndo.setHiddenBatchReversible(ids, hidden)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "批量设置隐藏失败 hidden=$hidden count=${ids.distinct().size}", error)
        0
    }

    /** 单条设置隐藏标记，返回是否成功写入；直接写库，不写撤销日志、不发撤销提示。 */
    suspend fun setHidden(mediaId: Long, hidden: Boolean): Boolean {
        if (mediaId <= 0L) return false
        return try {
            hiddenUndo.setHidden(mediaId, hidden)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "设置隐藏失败 mediaId=$mediaId hidden=$hidden", error)
            false
        }
    }

    /** 目录页可逆单条设置隐藏标记：注入撤销仓库时捕获前像并写撤销日志，目标状态未变化时短路；失败记录 AppLog 返回 false。 */
    suspend fun setHiddenReversible(mediaId: Long, hidden: Boolean): Boolean {
        if (mediaId <= 0L) return false
        return try {
            hiddenUndo.setHiddenReversible(mediaId, hidden)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "设置隐藏失败 mediaId=$mediaId hidden=$hidden", error)
            false
        }
    }

    /** 清空最近播放记录：只把 lastPlayedAt 置空，观看进度 positionMs 保持不变。 */
    suspend fun clearRecentlyPlayed() {
        mediaItemDao.clearRecentPlayed()
    }

    /**
     * 从播放历史移除单条记录：只把 lastPlayedAt 置空，保留观看进度与收藏标记。
     * 条目不存在或 lastPlayedAt 非正时返回 null；成功返回被移除条目的快照供撤销。
     */
    suspend fun removeHistoryEntry(mediaId: Long): RemovedHistoryEntry? {
        val item = mediaItemDao.getById(mediaId) ?: return null
        val playedAt = item.lastPlayedAt
        if (playedAt == null || playedAt <= 0L) return null
        val cleared = mediaItemDao.clearLastPlayedAt(mediaId)
        if (cleared <= 0) return null
        return RemovedHistoryEntry(
            mediaId = item.id,
            title = item.title,
            previousLastPlayedAt = playedAt,
        )
    }

    /** 撤销单条历史移除：按快照写回 lastPlayedAt；时间戳非正或条目已不存在时返回 false。 */
    suspend fun restoreHistoryEntry(entry: RemovedHistoryEntry): Boolean {
        if (entry.previousLastPlayedAt <= 0L) return false
        return mediaItemDao.restoreLastPlayedAt(
            id = entry.mediaId,
            lastPlayedAt = entry.previousLastPlayedAt,
        ) > 0
    }

    /**
     * 从媒体库移除文件夹及其条目，不触碰设备原始文件；删除前快照目录、条目、标签与外挂关联供撤销恢复。
     * 删除前先在同一 Room 事务内持久化恢复账本并级联删除条目与文件夹记录（任一失败整体回滚），
     * 事务提交后才清理缩略图与外挂字幕/歌词关联，外部清理异常记录 AppLog 不改变已提交删除与返回的快照。
     * 文件夹记录不存在时仍清理残留条目并返回 null。
     */
    suspend fun deleteFolder(folderId: Long): RemovedFolderSnapshot? {
        val folder = folderDao.getById(folderId)
        val items = mediaItemDao.getByFolder(folderId)
        val tagIdsByMedia = if (items.isEmpty()) {
            emptyMap()
        } else {
            try {
                tags.getTagIdsForMedia(items.map { it.id })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "读取文件夹标签快照失败 folderId=$folderId", error)
                emptyMap()
            }
        }
        val uris = items.map { it.uri }.distinct()
        val associations = snapshotMediaAssociations(uris).limitedTo(uris)
        val nowMs = System.currentTimeMillis()
        folderDao.runImportTransaction {
            resumeLedger.persistResumeStates(items, nowMs, propagateFailure = true)
            folderDao.deleteFolderItems(folderId)
            folderDao.deleteFolderRow(folderId)
            ImportSummary(
                foldersImported = 0,
                foldersReused = 0,
                filesImported = 0,
                filesSkipped = 0,
            )
        }
        if (items.isNotEmpty()) {
            runCatching { cleanupRemovedMediaExternalState(items) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    AppLog.w(TAG, "清理已移除文件夹的外部状态失败 folderId=$folderId", error)
                }
        }
        return folder?.let { removed ->
            RemovedFolderSnapshot(
                folder = removed,
                items = items,
                tagIdsByMedia = tagIdsByMedia,
                associations = associations,
            )
        }
    }

    /**
     * 按快照撤销文件夹移除：先原子写回外挂字幕/歌词关联（失败或取消时回滚已写条目），
     * 再在单次事务内恢复目录记录、媒体条目（保留原 id、进度、收藏与隐藏）与标签关联；
     * 任一步骤失败均返回 false 且回滚已写入部分，可安全重试。
     */
    suspend fun restoreRemovedFolder(snapshot: RemovedFolderSnapshot): Boolean = restoreRemovedFolderResult(snapshot) == RestoreRemovedFolderResult.SUCCESS

    /**
     * 按快照撤销文件夹移除并区分失败原因：外挂关联写回失败返回 ASSOCIATION_FAILURE 且数据库未改动，
     * 目标路径被其他文件夹占用或写库异常返回 DATABASE_FAILURE 且关联已回滚、数据库事务已回滚；记录 AppLog。
     */
    suspend fun restoreRemovedFolderResult(snapshot: RemovedFolderSnapshot): RestoreRemovedFolderResult {
        val associationUndo = try {
            associationDelegate.applyMediaAssociationsAtomically(snapshot.associations)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.e(TAG, "恢复已移除文件夹外挂关联失败 folderId=${snapshot.folder.id}", error)
            return RestoreRemovedFolderResult.ASSOCIATION_FAILURE
        }
        if (associationUndo == null) {
            AppLog.w(TAG, "恢复已移除文件夹外挂关联失败 folderId=${snapshot.folder.id}")
            return RestoreRemovedFolderResult.ASSOCIATION_FAILURE
        }
        return try {
            folderDao.runImportTransaction {
                restoreFolderRows(snapshot, folderDao, mediaItemDao, tags)
            }
            RestoreRemovedFolderResult.SUCCESS
        } catch (cancelled: CancellationException) {
            associationDelegate.rollbackMediaAssociations(associationUndo)
            throw cancelled
        } catch (error: Exception) {
            AppLog.e(TAG, "恢复已移除文件夹失败 folderId=${snapshot.folder.id}", error)
            associationDelegate.rollbackMediaAssociations(associationUndo)
            RestoreRemovedFolderResult.DATABASE_FAILURE
        }
    }

    /**
     * 合并到父级：注入撤销仓库时于单次事务内捕获子文件夹、迁移条目与新建父级下的标签前像并写含文件夹数、
     * 媒体数与目标名的撤销日志，合并结果可通过全局提示撤销；没有子文件夹或目标不可用时短路不写日志；未注入时走直写路径。
     */
    suspend fun mergeGroupIntoParentReversible(
        parentSourcePath: String,
        nowMs: Long = System.currentTimeMillis(),
    ): FolderOrganizationResult = folderOrganization.mergeGroupIntoParentReversible(parentSourcePath, nowMs)

    /**
     * 把已导入父文件夹按第一层子目录拆分为多个独立导入文件夹：每个子目录复用/新建文件夹并迁入其条目，
     * 父文件夹根目录直属条目保持不动；父文件夹搬空后删除空记录。不触碰原始文件与进度。
     */
    suspend fun expandFolderIntoChildren(
        folderId: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): FolderOrganizationResult = folderOrganization.expandFolderIntoChildren(folderId, nowMs)

    /**
     * 仅更新媒体库中的文件夹显示名称，不改 sourcePath、媒体条目、进度、收藏与标签。
     * 非法 id 返回 NotFound；名称经 FolderAliasPolicy 校验，非法返回 Invalid；更新行数非正或异常返回 Failure。
     */
    suspend fun renameFolder(folderId: Long, newName: String): FolderRenameResult = folderOrganization.renameFolder(folderId, newName)

    /**
     * 仅更新媒体库中媒体的显示标题，不改 fileName、uri、路径、原始文件、进度、收藏与标签。
     * 非法 id 返回 NotFound；标题经 MediaTitlePolicy 校验，非法返回 Invalid；更新行数非正或异常返回 Failure。
     */
    suspend fun renameMediaTitle(mediaId: Long, newTitle: String): MediaTitleRenameResult {
        if (mediaId <= 0L) return MediaTitleRenameResult.NotFound
        val validation = MediaTitlePolicy.validateTitle(newTitle)
        if (validation != null) return MediaTitleRenameResult.Invalid(validation)
        val normalized = MediaTitlePolicy.normalizeTitle(newTitle)
        return try {
            val existing = mediaItemDao.getById(mediaId) ?: return MediaTitleRenameResult.NotFound
            if (existing.title == normalized) return MediaTitleRenameResult.Success
            if (mediaItemDao.updateTitle(mediaId, normalized) > 0) {
                MediaTitleRenameResult.Success
            } else {
                MediaTitleRenameResult.Failure
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "重命名媒体标题失败 mediaId=$mediaId", error)
            MediaTitleRenameResult.Failure
        }
    }

    /**
     * 按 id 批量从媒体库移除条目，不触碰设备原始文件。
     * 空列表直接返回且不访问数据库；删除后按被移除条目的 uri 清理缩略图缓存与外挂字幕关联。
     */
    suspend fun removeMediaByIds(ids: Collection<Long>): MediaRemovalResult {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) {
            return MediaRemovalResult(requestedCount = 0, removedCount = 0)
        }
        cleanupExpiredRemovalsOnFirstAccess(System.currentTimeMillis())
        val items = getItemsByIds(uniqueIds)
        if (items.isEmpty()) {
            return MediaRemovalResult(requestedCount = uniqueIds.size, removedCount = 0)
        }
        val result = removeMediaItemsFromDatabase(uniqueIds, items)
        cleanupRemovedMediaExternalState(items)
        return result
    }

    /**
     * 在单个撤销事务内移除指定媒体条目：事务内只做捕获（媒体行、标签关联、恢复账本前像/新增主键与外挂字幕/歌词关联快照）
     * 与纯数据库核心删除；写 undo_log 与 Room 事务提交成功返回之后，才清理缩略图缓存与外挂字幕/歌词关联等不可回滚副作用，
     * 失败或中途崩溃只留下无害的陈旧关联。summary 为界面本地化后的撤销提示文案；无条目可移除时不捕获也不写撤销日志
     * 并返回 removedCount = 0；事务内异常整体回滚并向上抛出；设备原始文件不动。
     */
    suspend fun removeMediaByIdsUndoable(
        undoRepository: UndoRepository,
        ids: Collection<Long>,
        summary: String,
        action: String = ACTION_REMOVE_MISSING_MEDIA,
    ): MediaRemovalResult {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return MediaRemovalResult(requestedCount = 0, removedCount = 0)
        val result = undoRepository.perform(summary = summary, action = action) {
            val items = getItemsByIds(uniqueIds)
            if (items.isEmpty()) {
                return@perform MediaRemovalResult(requestedCount = uniqueIds.size, removedCount = 0)
            }
            val itemIds = items.map { item -> item.id }
            captureDeletedByIds(UndoTable.MEDIA_ITEMS, "id", itemIds)
            captureDeletedByIds(UndoTable.MEDIA_TAGS, "mediaId", itemIds)
            captureResumeLedgerChanges(items)
            captureSnapshot(UndoSnapshotKind.MEDIA_ASSOCIATIONS, captureMediaAssociationsSnapshot(items))
            val removal = removeMediaItemsFromDatabase(uniqueIds, items)
            check(removal.removedCount > 0) { "移除操作未删除任何条目" }
            removal
        }
        if (result.removedItems.isNotEmpty()) {
            runCatching { cleanupRemovedMediaExternalState(result.removedItems) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    AppLog.w(TAG, "清理已移除媒体的外部状态失败", error)
                }
        }
        return result
    }

    /** 纯数据库核心：持久化恢复账本并删除媒体行（标签关联随外键级联删除），不触碰缩略图与外挂关联存储。 */
    private suspend fun removeMediaItemsFromDatabase(
        uniqueIds: List<Long>,
        items: List<MediaItemEntity>,
    ): MediaRemovalResult {
        resumeLedger.persistResumeStates(items, System.currentTimeMillis())
        var removedCount = 0
        for (chunk in items.map { it.id }.chunked(ITEM_QUERY_CHUNK_SIZE)) {
            removedCount += mediaItemDao.deleteByIds(chunk)
        }
        return MediaRemovalResult(
            requestedCount = uniqueIds.size,
            removedCount = removedCount,
            removedItems = if (removedCount > 0) items else emptyList(),
        )
    }

    /**
     * 事务外清理已移除条目的外挂字幕/歌词关联（含自动匹配关闭标记）与缩略图缓存。
     * 外挂关联清理（快速 SharedPreferences 操作）必须先于可能较慢的缩略图删除：事务提交后撤销提示立即出现，
     * 若用户立刻撤销，先完成的关联写回不会被随后迟到执行的 removeAll 再次删除。
     */
    private suspend fun cleanupRemovedMediaExternalState(removedItems: List<MediaItemEntity>) {
        val removedUris = removedItems.map { it.uri }.distinct()
        subtitleAssociationStore?.removeAll(removedUris)
        lyricsAssociationStore?.removeAll(removedUris)
        thumbnailStore?.remove(removedUris)
    }

    /**
     * 按 MEDIA_ASSOCIATIONS 快照写回外挂字幕/歌词关联与自动匹配关闭标记；载荷格式非法、存储未注入或写入失败时抛出异常，
     * 使撤销事务整体回滚。
     */
    fun restoreMediaAssociationsSnapshot(payload: String) {
        val entries = MediaAssociationSnapshotCodec.decode(payload)
        entries.forEach(::restoreMediaAssociationEntry)
    }

    private suspend fun UndoScope.captureDeletedByIds(
        table: UndoTable,
        column: String,
        ids: List<Long>,
    ) {
        ids.distinct().chunked(ITEM_QUERY_CHUNK_SIZE).forEach { chunk ->
            val placeholders = chunk.joinToString(", ") { "?" }
            captureDeleted(table = table, whereSql = "$column IN ($placeholders)", args = chunk)
        }
    }

    private suspend fun UndoScope.captureResumeLedgerChanges(items: List<MediaItemEntity>) {
        val pathKeys = resumeLedger.resolvePersistPathKeys(items)
        if (pathKeys.isEmpty()) return
        val existingKeys = resumeLedger.existingPathKeys(pathKeys)
        if (existingKeys.isNotEmpty()) {
            captureUpdatedByKeys(
                UndoTable.MEDIA_RESUME_STATES,
                existingKeys.map { key -> UndoRowKey.ofText("pathKey", key) },
            )
        }
        pathKeys.filterNot { key -> key in existingKeys }.forEach { key ->
            noteInsertedByKey(UndoTable.MEDIA_RESUME_STATES, UndoRowKey.ofText("pathKey", key))
        }
    }

    private fun captureMediaAssociationsSnapshot(items: List<MediaItemEntity>): String {
        val entries = items.map { item ->
            MediaAssociationSnapshotEntry(
                mediaId = item.id,
                mediaUri = item.uri,
                subtitle = subtitleAssociationStore?.get(item.uri),
                lyricsUri = lyricsAssociationStore?.get(item.uri),
                subtitleAutoMatchDismissed = subtitleAssociationStore?.isAutoMatchDismissed(item.uri) == true,
                lyricsAutoMatchDismissed = lyricsAssociationStore?.isAutoMatchDismissed(item.uri) == true,
            )
        }
        return MediaAssociationSnapshotCodec.encode(entries)
    }

    private fun restoreMediaAssociationEntry(entry: MediaAssociationSnapshotEntry) {
        entry.subtitle?.let { subtitle ->
            val store = checkNotNull(subtitleAssociationStore) { "未注入外挂字幕存储，无法恢复字幕关联" }
            check(store.put(entry.mediaUri, subtitle)) { "恢复外挂字幕关联失败 mediaId=${entry.mediaId}" }
        }
        if (entry.subtitleAutoMatchDismissed) {
            val store = checkNotNull(subtitleAssociationStore) { "未注入外挂字幕存储，无法恢复字幕自动匹配关闭标记" }
            store.dismissAutoMatch(entry.mediaUri)
        }
        entry.lyricsUri?.let { lyricsUri ->
            val store = checkNotNull(lyricsAssociationStore) { "未注入外挂歌词存储，无法恢复歌词关联" }
            check(store.put(entry.mediaUri, lyricsUri)) { "恢复外挂歌词关联失败 mediaId=${entry.mediaId}" }
        }
        if (entry.lyricsAutoMatchDismissed) {
            val store = checkNotNull(lyricsAssociationStore) { "未注入外挂歌词存储，无法恢复歌词自动匹配关闭标记" }
            store.dismissAutoMatch(entry.mediaUri)
        }
    }

    /**
     * 目录页批量可逆移除：由 MediaRemovalUndoDelegate 在进入撤销事务前先记录被移除 URI 的移除时间账本
     * （失败回滚时仍在库中的 URI 会被清理分支无害修剪），随后在单次撤销事务内分块捕获 media_tags 与 media_items 前像、
     * 写入 media_resume_states 恢复账本并删除条目，提交后清理缩略图缓存并刷新移除时间。
     * 外挂字幕与歌词关联原地保留，超过 24 小时且条目仍不在媒体库时由 cleanupExpiredRemovedAssociations 清理。
     * 空列表或无匹配条目时短路不写撤销记录；写库失败整体回滚并向上抛出，由调用方提示失败。
     */
    suspend fun removeMediaByIdsReversible(
        ids: Collection<Long>,
        nowMs: Long = System.currentTimeMillis(),
    ): MediaRemovalResult {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return MediaRemovalResult(requestedCount = 0, removedCount = 0)
        cleanupExpiredRemovalsOnFirstAccess(nowMs)
        val result = removalUndo.removeMediaByIdsReversible(uniqueIds, nowMs)
        if (result.removedCount > 0) {
            val removedUris = result.removedItems.map { item -> item.uri }.distinct()
            try {
                removalSideEffects.applyRemoved(removedUris, nowMs)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "移除媒体副作用失败 count=${removedUris.size}", error)
            }
        }
        return result
    }

    /**
     * 清理超过撤销窗口（24 小时）且条目仍不在 media_items 中的移除媒体关联：删除其外挂字幕/歌词关联，
     * 并移除已恢复或已清理 URI 的账本记录。无账本、读取或写库失败记录 AppLog 后安全降级。
     */
    suspend fun cleanupExpiredRemovedAssociations(nowMs: Long = System.currentTimeMillis()) {
        try {
            removalUndo.cleanupExpiredRemovedAssociations(nowMs)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "清理移除媒体关联失败", error)
        }
    }

    private suspend fun cleanupExpiredRemovalsOnFirstAccess(nowMs: Long) {
        if (removedMediaAssociationStore == null) return
        if (!removalCleanupDone.compareAndSet(false, true)) return
        try {
            removalUndo.cleanupExpiredRemovedAssociations(nowMs)
        } catch (cancelled: CancellationException) {
            removalCleanupDone.set(false)
            throw cancelled
        } catch (error: Exception) {
            removalCleanupDone.set(false)
            AppLog.w(TAG, "首次清理移除媒体关联失败", error)
        }
    }

    /**
     * 在移除媒体条目前读取外挂字幕与歌词关联快照；空 URI 集合直接返回空快照。
     * 单个 URI 读取异常记录 AppLog 后跳过，不向调用方抛出，写入在 IO 线程执行。
     */
    suspend fun snapshotMediaAssociations(mediaUris: Collection<String>): MediaAssociationSnapshot = associationDelegate.snapshotMediaAssociations(mediaUris)

    /**
     * 按快照写回外挂字幕与歌词关联；空快照返回 true。单条写入失败或存储未注入时记录 AppLog 并返回 false，
     * 其余条目继续写回，不向调用方抛出异常。
     */
    suspend fun restoreMediaAssociations(snapshot: MediaAssociationSnapshot): Boolean = associationDelegate.restoreMediaAssociations(snapshot)

    /**
     * 按移除快照恢复媒体库记录，保留原 id、folderId、进度与收藏字段。
     * 空列表直接返回且不访问数据库；缩略图缓存按需重建，外挂字幕/歌词关联经 restoreMediaAssociations 写回；写库异常向上抛出。
     */
    suspend fun restoreMediaItems(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        mediaItemDao.restoreAll(items)
    }

    internal companion object {
        private const val TAG = "MediaRepository"
        private const val DEFAULT_RECENT_HISTORY_LIMIT = 20
        private const val MAX_RECENT_HISTORY_LIMIT = 50
        const val ITEM_QUERY_CHUNK_SIZE = 400
        const val ACTION_REMOVE_MISSING_MEDIA: String = "remove_missing_media"
    }
}

/** 在撤销恢复事务内写回文件夹记录、媒体条目与标签关联；路径被占用或插入失败抛出异常使事务回滚。 */
private suspend fun restoreFolderRows(
    snapshot: RemovedFolderSnapshot,
    folderDao: ImportedFolderDao,
    mediaItemDao: MediaItemDao,
    tags: MediaTagRepository,
): ImportSummary {
    val existingById = folderDao.getById(snapshot.folder.id)
    val restoredFolderId = if (existingById != null) {
        existingById.id
    } else {
        val conflicting = folderDao.getBySourcePath(snapshot.folder.sourcePath)
        if (conflicting != null) {
            error("目标路径已被其他文件夹占用 sourcePath=${snapshot.folder.sourcePath}")
        }
        val insertedId = folderDao.insert(snapshot.folder)
        if (insertedId == -1L) {
            error("恢复文件夹记录失败 folderId=${snapshot.folder.id}")
        }
        insertedId
    }
    mediaItemDao.restoreAll(
        snapshot.items.map { item ->
            if (item.folderId == restoredFolderId) item else item.copy(folderId = restoredFolderId)
        },
    )
    snapshot.tagIdsByMedia.forEach { (mediaId, tagIds) ->
        if (tagIds.isNotEmpty()) {
            tags.setTagsForMedia(listOf(mediaId), tagIds)
        }
    }
    return ImportSummary(
        foldersImported = if (existingById == null) 1 else 0,
        foldersReused = if (existingById == null) 0 else 1,
        filesImported = snapshot.items.size,
        filesSkipped = 0,
    )
}
