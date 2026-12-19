/*
[INPUT]: 依赖 data.undo（UndoScope、UndoTable）
[OUTPUT]: 导出 internal 扩展 UndoScope.captureDeletedByIds(table, column, ids) 与 UndoScope.captureUpdatedMediaItems(ids)
[POS]: data 层撤销前像分块捕获辅助。按 SQLite 变量上限 400 分块调用基座 captureDeleted 与 captureUpdated，供文件夹合并、媒体可逆移除与批量字段更新复用；whereSql 仅包含列名与占位符，主键值全部走 params。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoTable

internal const val UNDO_SQL_CHUNK_SIZE: Int = 400

/** 按主键列值分块捕获将被删除的整行前像；空集合不访问数据库。 */
internal suspend fun UndoScope.captureDeletedByIds(
    table: UndoTable,
    column: String,
    ids: Collection<Long>,
) {
    val distinct = ids.distinct()
    if (distinct.isEmpty()) return
    distinct.chunked(UNDO_SQL_CHUNK_SIZE).forEach { chunk ->
        val placeholders = chunk.joinToString(", ") { "?" }
        captureDeleted(table, "$column IN ($placeholders)", chunk)
    }
}

/** 按主键列表分块捕获 media_items 修改前整行前像；空集合不访问数据库。 */
internal suspend fun UndoScope.captureUpdatedMediaItems(ids: Collection<Long>) {
    val distinct = ids.distinct()
    if (distinct.isEmpty()) return
    distinct.chunked(UNDO_SQL_CHUNK_SIZE).forEach { chunk ->
        captureUpdated(UndoTable.MEDIA_ITEMS, primaryKeys = chunk)
    }
}
