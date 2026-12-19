/*
[INPUT]: 依赖 androidx.room ColumnInfo、Entity、Index、PrimaryKey 注解
[OUTPUT]: 导出 UndoLogEntity（持久化撤销日志行）
[POS]: data/undo 的 Room 实体，对应 undo_log 表；每行保存一次破坏性操作的 action、summary、可 24 小时恢复的 payloadJson 与 restored 标记；expiresAt 建普通索引服务过期清理与最近未恢复查询，undo_log 自身不参与 UndoTable 捕获。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "undo_log",
    indices = [Index(value = ["expiresAt"])],
)
data class UndoLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val createdAt: Long,
    val expiresAt: Long,
    val action: String,
    val summary: String,
    val payloadJson: String,
    @ColumnInfo(defaultValue = "0")
    val restored: Boolean = false,
)
