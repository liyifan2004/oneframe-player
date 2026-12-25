/*
[INPUT]: 依赖 androidx.room Dao/Query 与同包 PlaybackSessionEntity
[OUTPUT]: 导出 PlaybackSessionArchiveDao（按媒体列表读取会话、按会话 id 列表删除、按媒体列表删除会话、删除全部会话）
[POS]: data 层的播放会话快照与批量清理访问边界。由 PlaybackSessionArchive 使用；单会话与区间读写仍归 PlaybackSessionDao。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Dao
import androidx.room.Query

@Dao
interface PlaybackSessionArchiveDao {
    @Query("SELECT * FROM playback_sessions WHERE mediaId IN (:mediaIds) ORDER BY endedAt DESC, id DESC")
    suspend fun getSessionsForMediaIds(mediaIds: List<Long>): List<PlaybackSessionEntity>

    @Query("DELETE FROM playback_sessions WHERE id IN (:sessionIds)")
    suspend fun deleteSessionsByIds(sessionIds: List<Long>): Int

    @Query("DELETE FROM playback_sessions WHERE mediaId IN (:mediaIds)")
    suspend fun deleteSessionsForMediaIds(mediaIds: List<Long>): Int

    @Query("DELETE FROM playback_sessions")
    suspend fun deleteAllSessions(): Int
}
