/*
[INPUT]: 依赖 androidx.room Dao/Insert/Query/Transaction/Update 与同包 PlaybackSessionEntity、PlaybackSessionRangeEntity
[OUTPUT]: 导出 PlaybackSessionDao（按媒体读取最新/全部会话、按会话读取区间、插入会话、事务内替换会话与区间、按会话/媒体删除会话）
[POS]: data 层的播放会话持久化访问边界。由 RoomPlaybackSessionStore 调用；replaceSession 与 insertSessionWithRanges 在单事务内完成会话与区间写入，任一步失败整体回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

@Dao
interface PlaybackSessionDao {
    @Insert
    suspend fun insertSession(session: PlaybackSessionEntity): Long

    @Update
    suspend fun updateSession(session: PlaybackSessionEntity)

    @Insert
    suspend fun insertRanges(ranges: List<PlaybackSessionRangeEntity>)

    @Query("DELETE FROM playback_session_ranges WHERE sessionId = :sessionId")
    suspend fun deleteRanges(sessionId: Long)

    @Query(
        "SELECT * FROM playback_sessions WHERE mediaId = :mediaId " +
            "ORDER BY endedAt DESC, id DESC LIMIT 1",
    )
    suspend fun getLatestSession(mediaId: Long): PlaybackSessionEntity?

    @Query(
        "SELECT * FROM playback_sessions WHERE mediaId = :mediaId " +
            "ORDER BY endedAt DESC, id DESC",
    )
    suspend fun getSessionsForMedia(mediaId: Long): List<PlaybackSessionEntity>

    @Query("SELECT * FROM playback_session_ranges WHERE sessionId = :sessionId ORDER BY startMs ASC")
    suspend fun getRanges(sessionId: Long): List<PlaybackSessionRangeEntity>

    @Query("DELETE FROM playback_sessions WHERE mediaId = :mediaId")
    suspend fun deleteSessionsForMedia(mediaId: Long)

    @Transaction
    suspend fun insertSessionWithRanges(
        session: PlaybackSessionEntity,
        ranges: List<PlaybackSessionRangeEntity>,
    ): Long {
        val sessionId = insertSession(session)
        if (ranges.isNotEmpty()) {
            insertRanges(ranges.map { it.copy(sessionId = sessionId) })
        }
        return sessionId
    }

    @Transaction
    suspend fun replaceSession(
        session: PlaybackSessionEntity,
        ranges: List<PlaybackSessionRangeEntity>,
    ) {
        updateSession(session)
        deleteRanges(session.id)
        if (ranges.isNotEmpty()) insertRanges(ranges)
    }
}
