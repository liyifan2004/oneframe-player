/*
[INPUT]: 依赖 androidx.room Dao、Insert、Query 注解；依赖同包 UndoLogEntity
[OUTPUT]: 导出 UndoLogDao（写入撤销日志、按 id 读取、读取最近一条未恢复且未过期记录、按时间倒序读取多条未恢复且未过期记录、标记已恢复、删除过期记录）
[POS]: data/undo 的 undo_log 表访问边界。仅被 UndoRepository 在 perform/undo/pendingRecovery/pendingRecoveries/cleanupExpired 中调用；所有读写均为 suspend 方法并在调用方的 Room 事务或协程中执行。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface UndoLogDao {
    @Insert
    suspend fun insert(entity: UndoLogEntity): Long

    @Query("SELECT * FROM undo_log WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UndoLogEntity?

    @Query(
        "SELECT * FROM undo_log WHERE restored = 0 AND expiresAt > :now " +
            "ORDER BY createdAt DESC, id DESC LIMIT 1",
    )
    suspend fun getLatestPending(now: Long): UndoLogEntity?

    @Query(
        "SELECT * FROM undo_log WHERE restored = 0 AND expiresAt > :now " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit",
    )
    suspend fun getPendingRecoveries(now: Long, limit: Int): List<UndoLogEntity>

    @Query("UPDATE undo_log SET restored = 1 WHERE id = :id")
    suspend fun markRestored(id: Long): Int

    @Query("DELETE FROM undo_log WHERE expiresAt <= :now")
    suspend fun deleteExpired(now: Long): Int
}
