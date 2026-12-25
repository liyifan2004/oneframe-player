/*
[INPUT]: 依赖 R.plurals 的移除摘要资源、data.undo（UndoRepository、UndoSnapshotKind、UndoTable）、同包 MediaItemDao、MediaResumeLedger、UndoSummaryStrings、MediaRemovalSideEffects、PlaybackSessionArchive、MediaUndoSupport、UndoCaptureSupport、PlaybackProgressResult 与 MediaRemovalResult
[OUTPUT]: 导出 internal 类 MediaRemovalUndoDelegate（removeMediaByIdsReversible、cleanupExpiredRemovedAssociations）
[POS]: data 层目录批量可逆移除的撤销委托。进入不可回滚点前先经 MediaRemovalSideEffects.recordRemoved 记录已加载条目的移除 URI（失败回滚时仍在库中的 URI 由清理分支无害修剪），注入撤销仓库时于单次 perform 事务内分块捕获 media_tags 与 media_items 前像、PLAYBACK_SESSIONS 快照、写恢复账本并删行与播放会话，提交后由 MediaRepository 包装层经 MediaRemovalSideEffects.applyRemoved 清缩略图并刷新记账；外挂字幕/歌词关联原地保留；空列表或无匹配条目短路，写库失败整体回滚并向上抛出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable

internal class MediaRemovalUndoDelegate(
    private val mediaItemDao: MediaItemDao,
    private val resumeLedger: MediaResumeLedger,
    private val undoRepository: UndoRepository?,
    private val summaryStrings: UndoSummaryStrings?,
    private val sideEffects: MediaRemovalSideEffects,
    private val playbackArchive: PlaybackSessionArchive? = null,
) {
    /**
     * 目录页批量可逆移除：事务提交前先记录待移除 URI 的移除时间，再在单事务内捕获 media_tags 与 media_items 前像、
     * 写恢复账本并删行，提交后由包装层清理缩略图并刷新记账；空列表或无匹配条目短路不写日志；写库失败整体回滚并向上抛出。
     */
    suspend fun removeMediaByIdsReversible(
        ids: Collection<Long>,
        nowMs: Long = System.currentTimeMillis(),
    ): MediaRemovalResult {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return MediaRemovalResult(requestedCount = 0, removedCount = 0)
        val initialItems = loadUndoMediaItems(mediaItemDao, uniqueIds)
        if (initialItems.isEmpty()) return MediaRemovalResult(requestedCount = uniqueIds.size, removedCount = 0)
        val undo = undoRepository
        val summary = if (undo == null) {
            null
        } else {
            removalSummaryText(
                strings = requireUndoSummaryStrings(summaryStrings),
                foundCount = initialItems.size,
                missingCount = uniqueIds.size - initialItems.size,
            )
        }
        sideEffects.recordRemoved(initialItems.map { item -> item.uri }.distinct(), nowMs)
        if (undo == null) return removeMediaByIdsReversibleDirect(uniqueIds, initialItems, nowMs)
        return try {
            removeItemsInUndoTransaction(undo, uniqueIds, nowMs, checkNotNull(summary))
        } catch (aborted: RemovalUndoAbort) {
            aborted.result
        }
    }

    private fun removalSummaryText(strings: UndoSummaryStrings, foundCount: Int, missingCount: Int): String {
        val missing = missingCount.coerceAtLeast(0)
        return if (missing > 0) {
            strings.plural(R.plurals.folder_removal_partial_format, foundCount, foundCount, missing)
        } else {
            strings.plural(R.plurals.folder_removal_success_format, foundCount, foundCount)
        }
    }

    private suspend fun removeItemsInUndoTransaction(
        undo: UndoRepository,
        uniqueIds: List<Long>,
        nowMs: Long,
        summary: String,
    ): MediaRemovalResult = undo.perform(summary = summary, action = ACTION_REMOVE_MEDIA) {
        val items = loadUndoMediaItems(mediaItemDao, uniqueIds)
        if (items.isEmpty()) abortRemoval(MediaRemovalResult(requestedCount = uniqueIds.size, removedCount = 0))
        val itemIds = items.map { item -> item.id }
        captureDeletedByIds(UndoTable.MEDIA_TAGS, "mediaId", itemIds)
        captureDeletedByIds(UndoTable.MEDIA_ITEMS, "id", itemIds)
        playbackArchive?.snapshotPayload(itemIds)?.let { payload ->
            captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
        }
        resumeLedger.persistResumeStates(items, nowMs, propagateFailure = true)
        var removed = 0
        for (chunk in itemIds.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
            removed += mediaItemDao.deleteByIds(chunk)
        }
        if (removed == 0) abortRemoval(MediaRemovalResult(requestedCount = uniqueIds.size, removedCount = 0))
        playbackArchive?.deleteForMedia(itemIds)
        MediaRemovalResult(
            requestedCount = uniqueIds.size,
            removedCount = removed,
            removedItems = items,
        )
    }

    private suspend fun removeMediaByIdsReversibleDirect(
        uniqueIds: List<Long>,
        items: List<MediaItemEntity>,
        nowMs: Long,
    ): MediaRemovalResult {
        resumeLedger.persistResumeStates(items, nowMs)
        var removedCount = 0
        for (chunk in items.map { it.id }.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
            removedCount += mediaItemDao.deleteByIds(chunk)
        }
        if (removedCount > 0) playbackArchive?.deleteForMedia(items.map { it.id })
        return MediaRemovalResult(
            requestedCount = uniqueIds.size,
            removedCount = removedCount,
            removedItems = if (removedCount > 0) items else emptyList(),
        )
    }

    /** 清理超过 24 小时且条目仍不在媒体库中的移除媒体外挂字幕/歌词关联，并修剪已恢复 URI 账本记录。 */
    suspend fun cleanupExpiredRemovedAssociations(nowMs: Long = System.currentTimeMillis()) {
        val entries = sideEffects.readRemovedAt().takeIf { it.isNotEmpty() } ?: return
        val existingUris = mediaItemDao.getAll().map { item -> item.uri }.toSet()
        val restoredUris = entries.keys.filter { uri -> uri in existingUris }
        val expiredUris = entries.filter { (uri, removedAt) ->
            uri !in existingUris && removedAt + UndoRepository.UNDO_TTL_MILLIS <= nowMs
        }.keys.toList()
        if (expiredUris.isNotEmpty()) sideEffects.removeExpiredAssociations(expiredUris)
        sideEffects.pruneRemoved((restoredUris + expiredUris).distinct())
    }

    private companion object {
        const val ACTION_REMOVE_MEDIA = "remove_media"
    }
}
