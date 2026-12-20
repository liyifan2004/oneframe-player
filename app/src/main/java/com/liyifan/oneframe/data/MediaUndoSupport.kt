/*
[INPUT]: 依赖同包 MediaItemDao、MediaItemEntity、UndoSummaryStrings、PlaybackProgressResult、MediaRemovalResult 与 MediaRepository.ITEM_QUERY_CHUNK_SIZE
[OUTPUT]: 导出 internal 常量 MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE，internal 辅助函数 loadUndoMediaItems、requireUndoSummaryStrings、abortProgress、abortCount、abortBool、abortRemoval 与内部中断异常 ProgressUndoAbort、CountUndoAbort、BoolUndoAbort、RemovalUndoAbort
[POS]: data 层可逆媒体写委托的共享支撑。按 400 分块保序查询条目、校验撤销文案提供者并在无变化或失败时用专用异常回滚撤销事务且不写日志。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

internal const val MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE: Int = MediaRepository.ITEM_QUERY_CHUNK_SIZE

/** 去重后按 SQLite 变量上限分块查询条目，按入参首次出现顺序返回存在的条目。 */
internal suspend fun loadUndoMediaItems(mediaItemDao: MediaItemDao, ids: List<Long>): List<MediaItemEntity> {
    if (ids.isEmpty()) return emptyList()
    val uniqueIds = ids.distinct()
    val byId = LinkedHashMap<Long, MediaItemEntity>(uniqueIds.size)
    for (chunk in uniqueIds.chunked(MEDIA_UNDO_ITEM_QUERY_CHUNK_SIZE)) {
        mediaItemDao.getByIds(chunk).forEach { item -> byId[item.id] = item }
    }
    return ids.mapNotNull { id -> byId[id] }
}

internal fun requireUndoSummaryStrings(strings: UndoSummaryStrings?): UndoSummaryStrings = checkNotNull(strings) {
    "撤销文案提供者未注入"
}

internal fun abortProgress(result: PlaybackProgressResult): Nothing = throw ProgressUndoAbort(result)

internal fun abortCount(result: Int): Nothing = throw CountUndoAbort(result)

internal fun abortBool(result: Boolean): Nothing = throw BoolUndoAbort(result)

internal fun abortRemoval(result: MediaRemovalResult): Nothing = throw RemovalUndoAbort(result)

internal class ProgressUndoAbort(val result: PlaybackProgressResult) : RuntimeException()

internal class CountUndoAbort(val result: Int) : RuntimeException()

internal class BoolUndoAbort(val result: Boolean) : RuntimeException()

internal class RemovalUndoAbort(val result: MediaRemovalResult) : RuntimeException()
