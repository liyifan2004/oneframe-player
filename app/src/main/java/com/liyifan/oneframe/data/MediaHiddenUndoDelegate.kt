/*
[INPUT]: 依赖 R.plurals 的隐藏/取消隐藏摘要资源、data.undo.UndoRepository、同包 MediaItemDao、UndoSummaryStrings、MediaUndoSupport、UndoCaptureSupport 与 UndoCapture 扩展
[OUTPUT]: 导出 internal 类 MediaHiddenUndoDelegate（setHiddenBatch、setHiddenBatchReversible、setHidden、setHiddenReversible）
[POS]: data 层媒体隐藏标记的撤销委托。直写方法只写库不写撤销日志；可逆方法注入撤销仓库时在单事务内捕获实际变化条目的 media_items 前像并写撤销日志，目标状态未变化时短路，写库影响 0 行时回滚并如实返回 0，未注入时回落同一写库逻辑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository

internal class MediaHiddenUndoDelegate(
    private val mediaItemDao: MediaItemDao,
    private val undoRepository: UndoRepository?,
    private val summaryStrings: UndoSummaryStrings?,
) {
    /** 直接批量设置隐藏标记：按块 UPDATE 并汇总受影响行数，不写撤销日志。 */
    suspend fun setHiddenBatch(ids: Collection<Long>, hidden: Boolean): Int {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return 0
        var affected = 0
        for (chunk in distinct.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
            affected += mediaItemDao.setHiddenBatch(ids = chunk, hidden = hidden)
        }
        return affected
    }

    /** 目录页可逆批量设置隐藏标记：只捕获实际变化条目前像，无变化短路；未注入撤销仓库时直写。 */
    suspend fun setHiddenBatchReversible(ids: Collection<Long>, hidden: Boolean): Int {
        val distinct = ids.distinct()
        val undo = undoRepository
        val existing = if (distinct.isNotEmpty() && undo != null) {
            loadUndoMediaItems(mediaItemDao, distinct)
        } else {
            emptyList()
        }
        val changedBefore = existing.filter { item -> item.isHidden != hidden }
        return when {
            distinct.isEmpty() -> 0
            undo == null -> setHiddenBatch(distinct, hidden)
            existing.isEmpty() -> 0
            changedBefore.isEmpty() -> existing.size
            else -> try {
                val summary = hiddenSummary(hidden = hidden, quantity = changedBefore.size)
                undo.perform(
                    summary = summary,
                    action = if (hidden) ACTION_HIDE_MEDIA_BATCH else ACTION_UNHIDE_MEDIA_BATCH,
                ) {
                    val current = loadUndoMediaItems(mediaItemDao, distinct)
                    val changedIds = current
                        .filter { item -> item.isHidden != hidden }
                        .map { item -> item.id }
                    if (changedIds.isEmpty()) abortCount(current.size)
                    captureUpdatedMediaItems(changedIds)
                    val affected = setHiddenBatch(changedIds, hidden)
                    if (affected == 0) abortCount(0)
                    current.size
                }
            } catch (aborted: CountUndoAbort) {
                aborted.result
            }
        }
    }

    /** 直接单条设置隐藏标记：返回是否成功写入，不写撤销日志。 */
    suspend fun setHidden(mediaId: Long, hidden: Boolean): Boolean {
        if (mediaId <= 0L) return false
        return mediaItemDao.setHidden(id = mediaId, hidden = hidden) > 0
    }

    /** 目录页可逆单条设置隐藏标记：目标状态未变化时短路；未注入撤销仓库时直写。 */
    suspend fun setHiddenReversible(mediaId: Long, hidden: Boolean): Boolean {
        val item = if (mediaId > 0L) mediaItemDao.getById(mediaId) else null
        val undo = undoRepository
        return when {
            item == null -> false
            undo == null -> setHidden(mediaId, hidden)
            item.isHidden == hidden -> true
            else -> try {
                val summary = hiddenSummary(hidden = hidden, quantity = 1)
                undo.perform(
                    summary = summary,
                    action = if (hidden) ACTION_HIDE_MEDIA else ACTION_UNHIDE_MEDIA,
                ) {
                    val current = mediaItemDao.getById(mediaId) ?: abortBool(false)
                    if (current.isHidden == hidden) abortBool(true)
                    captureUpdatedMediaItems(listOf(mediaId))
                    val result = setHidden(mediaId, hidden)
                    if (!result) abortBool(false)
                    result
                }
            } catch (aborted: BoolUndoAbort) {
                aborted.result
            }
        }
    }

    private fun hiddenSummary(hidden: Boolean, quantity: Int): String = requireUndoSummaryStrings(summaryStrings).plural(
        if (hidden) R.plurals.folder_hide_success_format else R.plurals.folder_unhide_success_format,
        quantity,
        quantity,
    )

    private companion object {
        const val ACTION_HIDE_MEDIA = "hide_media"
        const val ACTION_UNHIDE_MEDIA = "unhide_media"
        const val ACTION_HIDE_MEDIA_BATCH = "hide_media_batch"
        const val ACTION_UNHIDE_MEDIA_BATCH = "unhide_media_batch"
    }
}
