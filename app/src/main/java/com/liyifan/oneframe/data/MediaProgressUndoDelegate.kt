/*
[INPUT]: 依赖 R.plurals 的进度摘要资源、data.undo（UndoRepository、UndoSnapshotKind）、同包 MediaItemDao、PlaybackSessionArchive、UndoSummaryStrings、MediaUndoSupport、UndoCaptureSupport 与 UndoCapture 扩展
[OUTPUT]: 导出 internal 类 MediaProgressUndoDelegate（markAsWatched、markAsWatchedReversible、resetPlaybackProgress、resetPlaybackProgressReversible、resetWatchedBatch、resetWatchedBatchReversible、setWatchedBatch、setWatchedBatchReversible）
[POS]: data 层进度与观看状态的撤销委托。直写方法只写库不写撤销日志；标记已看完写入持久已看完标记；重置观看进度同步清除已看完标记并删除该媒体的播放会话；可逆方法注入撤销仓库时在单事务内捕获实际变化条目的 media_items 前像与 PLAYBACK_SESSIONS 快照并写撤销日志，无变化短路、失败回滚，未注入时回落同一写库逻辑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoSnapshotKind

internal class MediaProgressUndoDelegate(
    private val mediaItemDao: MediaItemDao,
    private val undoRepository: UndoRepository?,
    private val summaryStrings: UndoSummaryStrings?,
    private val playbackArchive: PlaybackSessionArchive? = null,
) {
    /** 直接标记为已看完：写入 positionMs = durationMs 与持久已看完标记，不写撤销日志。 */
    suspend fun markAsWatched(mediaId: Long): PlaybackProgressResult {
        if (mediaId <= 0L) return PlaybackProgressResult.NotFound
        val item = mediaItemDao.getById(mediaId) ?: return PlaybackProgressResult.NotFound
        if (item.durationMs <= 0L) return PlaybackProgressResult.DurationUnknown
        val positionUpdated = mediaItemDao.updatePosition(id = mediaId, positionMs = item.durationMs) > 0
        val flagUpdated = mediaItemDao.markWatchedCompleted(mediaId) > 0
        return if (positionUpdated && flagUpdated) {
            PlaybackProgressResult.Success
        } else {
            PlaybackProgressResult.Failure
        }
    }

    /** 目录页可逆标记为已看完：注入撤销仓库时捕获前像并写撤销日志，已处于该进度时短路。 */
    suspend fun markAsWatchedReversible(mediaId: Long): PlaybackProgressResult {
        val item = if (mediaId > 0L) mediaItemDao.getById(mediaId) else null
        val undo = undoRepository
        return when {
            item == null -> PlaybackProgressResult.NotFound
            item.durationMs <= 0L -> PlaybackProgressResult.DurationUnknown
            undo == null -> markAsWatched(mediaId)
            item.positionMs == item.durationMs && item.isWatchedCompleted -> PlaybackProgressResult.Success
            else -> try {
                val summary = requireUndoSummaryStrings(summaryStrings).plural(
                    R.plurals.folder_mark_watched_success_format,
                    1,
                    1,
                )
                undo.perform(summary = summary, action = ACTION_MARK_WATCHED) {
                    val current = mediaItemDao.getById(mediaId) ?: abortProgress(PlaybackProgressResult.Failure)
                    if (current.durationMs <= 0L) abortProgress(PlaybackProgressResult.DurationUnknown)
                    if (current.positionMs == current.durationMs && current.isWatchedCompleted) {
                        abortProgress(PlaybackProgressResult.Success)
                    }
                    captureUpdatedMediaItems(listOf(mediaId))
                    val result = markAsWatched(mediaId)
                    if (result != PlaybackProgressResult.Success) abortProgress(result)
                    result
                }
            } catch (aborted: ProgressUndoAbort) {
                aborted.result
            }
        }
    }

    /** 直接重置观看进度：positionMs 归零、lastPlayedAt 置空、清除已看完标记并删除该媒体播放记录，不写撤销日志。 */
    suspend fun resetPlaybackProgress(mediaId: Long): PlaybackProgressResult {
        if (mediaId <= 0L) return PlaybackProgressResult.NotFound
        mediaItemDao.getById(mediaId) ?: return PlaybackProgressResult.NotFound
        val reset = mediaItemDao.resetPlaybackProgress(mediaId) > 0
        if (!reset) return PlaybackProgressResult.Failure
        playbackArchive?.deleteForMedia(listOf(mediaId))
        return PlaybackProgressResult.Success
    }

    /** 目录页可逆重置观看进度：注入撤销仓库时捕获前像并写撤销日志，已重置时短路。 */
    suspend fun resetPlaybackProgressReversible(mediaId: Long): PlaybackProgressResult {
        val item = if (mediaId > 0L) mediaItemDao.getById(mediaId) else null
        val undo = undoRepository
        return when {
            item == null -> PlaybackProgressResult.NotFound
            undo == null -> resetPlaybackProgress(mediaId)
            !item.hasWatchState() -> PlaybackProgressResult.Success
            else -> performResetPlaybackProgress(mediaId, undo)
        }
    }

    private suspend fun performResetPlaybackProgress(
        mediaId: Long,
        undo: UndoRepository,
    ): PlaybackProgressResult {
        val summary = requireUndoSummaryStrings(summaryStrings).plural(
            R.plurals.folder_mark_unwatched_success_format,
            1,
            1,
        )
        return try {
            undo.perform(summary = summary, action = ACTION_RESET_PROGRESS) {
                val current = mediaItemDao.getById(mediaId) ?: abortProgress(PlaybackProgressResult.Failure)
                if (!current.hasWatchState()) abortProgress(PlaybackProgressResult.Success)
                captureUpdatedMediaItems(listOf(mediaId))
                capturePlaybackSessions(playbackArchive, listOf(mediaId))
                val result = resetPlaybackProgress(mediaId)
                if (result != PlaybackProgressResult.Success) abortProgress(result)
                result
            }
        } catch (aborted: ProgressUndoAbort) {
            aborted.result
        }
    }

    /** 直接批量标记为未观看：进度归零、清空历史与已看完标记并删除播放记录，按块 UPDATE 并汇总受影响行数，不写撤销日志。 */
    suspend fun resetWatchedBatch(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        var affected = 0
        for (chunk in distinct.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
            affected += mediaItemDao.resetWatchedBatch(chunk)
        }
        playbackArchive?.deleteForMedia(distinct)
        return affected
    }

    /** 目录页可逆批量标记为未观看：只捕获实际变化条目前像，无变化短路；未注入撤销仓库时直写。 */
    suspend fun resetWatchedBatchReversible(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        val undo = undoRepository
        val existing = if (distinct.isNotEmpty() && undo != null) {
            loadUndoMediaItems(mediaItemDao, distinct)
        } else {
            emptyList()
        }
        val changedBefore = existing.filter { item -> item.hasWatchState() }
        return when {
            distinct.isEmpty() -> 0
            undo == null -> resetWatchedBatch(distinct)
            existing.isEmpty() -> 0
            changedBefore.isEmpty() -> existing.size
            else -> performResetWatchedBatch(distinct, undo, changedBefore.size)
        }
    }

    private suspend fun performResetWatchedBatch(
        distinct: List<Long>,
        undo: UndoRepository,
        changedCount: Int,
    ): Int {
        val summary = requireUndoSummaryStrings(summaryStrings).plural(
            R.plurals.folder_mark_unwatched_success_format,
            changedCount,
            changedCount,
        )
        return try {
            undo.perform(summary = summary, action = ACTION_RESET_WATCHED_BATCH) {
                val current = loadUndoMediaItems(mediaItemDao, distinct)
                val changedIds = current.filter { item -> item.hasWatchState() }.map { item -> item.id }
                if (changedIds.isEmpty()) abortCount(current.size)
                captureUpdatedMediaItems(changedIds)
                capturePlaybackSessions(playbackArchive, changedIds)
                val affected = resetWatchedBatch(changedIds)
                if (affected == 0) abortCount(current.size)
                current.size
            }
        } catch (aborted: CountUndoAbort) {
            aborted.result
        }
    }

    /** 直接批量标记为已看完：时长未知条目跳过，按块 UPDATE 并汇总受影响行数，不写撤销日志。 */
    suspend fun setWatchedBatch(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        var affected = 0
        for (chunk in distinct.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
            affected += mediaItemDao.setWatchedBatch(chunk)
        }
        return affected
    }

    /** 目录页可逆批量标记为已看完：跳过时长未知条目并只捕获实际变化条目前像，无变化短路。 */
    suspend fun setWatchedBatchReversible(ids: Collection<Long>): Int {
        val distinct = ids.distinct()
        val undo = undoRepository
        val candidates = if (distinct.isNotEmpty() && undo != null) {
            loadUndoMediaItems(mediaItemDao, distinct).filter { item -> item.durationMs > 0L }
        } else {
            emptyList()
        }
        val changedBefore = candidates.filter { item -> item.positionMs != item.durationMs || !item.isWatchedCompleted }
        return when {
            distinct.isEmpty() -> 0
            undo == null -> setWatchedBatch(distinct)
            candidates.isEmpty() -> 0
            changedBefore.isEmpty() -> candidates.size
            else -> try {
                val summary = requireUndoSummaryStrings(summaryStrings).plural(
                    R.plurals.folder_mark_watched_success_format,
                    changedBefore.size,
                    changedBefore.size,
                )
                undo.perform(summary = summary, action = ACTION_MARK_WATCHED_BATCH) {
                    val current = loadUndoMediaItems(mediaItemDao, distinct).filter { item -> item.durationMs > 0L }
                    val changedIds = current
                        .filter { item -> item.positionMs != item.durationMs || !item.isWatchedCompleted }
                        .map { item -> item.id }
                    if (changedIds.isEmpty()) abortCount(current.size)
                    captureUpdatedMediaItems(changedIds)
                    val affected = setWatchedBatch(changedIds)
                    if (affected == 0) abortCount(current.size)
                    current.size
                }
            } catch (aborted: CountUndoAbort) {
                aborted.result
            }
        }
    }

    private companion object {
        const val ACTION_MARK_WATCHED = "mark_watched"
        const val ACTION_RESET_PROGRESS = "reset_playback_progress"
        const val ACTION_RESET_WATCHED_BATCH = "reset_watched_batch"
        const val ACTION_MARK_WATCHED_BATCH = "mark_watched_batch"
    }
}

private fun MediaItemEntity.hasWatchState(): Boolean = positionMs != 0L || lastPlayedAt != null || isWatchedCompleted

private suspend fun UndoScope.capturePlaybackSessions(
    playbackArchive: PlaybackSessionArchive?,
    mediaIds: Collection<Long>,
) {
    playbackArchive?.snapshotPayload(mediaIds)?.let { payload ->
        captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
    }
}
