/*
[INPUT]: 依赖同包 PlaybackSessionDao、PlaybackSessionEntity、PlaybackSessionRangeEntity 与 domain（PlaybackSessionRecord、PlaybackSessionSource、PlaybackSessionStore、WatchedRange）
[OUTPUT]: 导出 RoomPlaybackSessionStore（PlaybackSessionStore 的 Room 实现，负责实体与领域模型互转）
[POS]: data 层的播放会话存储实现。由 AppContainer 构造并注入 PlaybackEngine，经 PlaybackSessionRecorder 读写 playback_sessions 与 playback_session_ranges；未知 source 字符串回退 MANUAL。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSessionStore
import com.liyifan.oneframe.domain.WatchedRange

class RoomPlaybackSessionStore(
    private val dao: PlaybackSessionDao,
) : PlaybackSessionStore {
    override suspend fun latestSession(mediaId: Long): PlaybackSessionRecord? {
        val entity = dao.getLatestSession(mediaId) ?: return null
        return toRecord(entity)
    }

    override suspend fun sessionsForMedia(mediaId: Long): List<PlaybackSessionRecord> = dao.getSessionsForMedia(mediaId).map { entity ->
        toRecord(entity)
    }

    override suspend fun createSession(session: PlaybackSessionRecord): Long = dao.insertSession(session.toEntity())

    override suspend fun saveSession(session: PlaybackSessionRecord) {
        dao.replaceSession(
            session = session.toEntity(),
            ranges = session.ranges.map { range ->
                PlaybackSessionRangeEntity(
                    sessionId = session.id,
                    startMs = range.startMs,
                    endMs = range.endMs,
                )
            },
        )
    }

    override suspend fun deleteSessionsForMedia(mediaId: Long) {
        dao.deleteSessionsForMedia(mediaId)
    }

    private suspend fun toRecord(entity: PlaybackSessionEntity): PlaybackSessionRecord {
        val ranges = dao.getRanges(entity.id).map { WatchedRange(it.startMs, it.endMs) }
        return PlaybackSessionRecord(
            id = entity.id,
            mediaId = entity.mediaId,
            startedAt = entity.startedAt,
            endedAt = entity.endedAt,
            lastPositionMs = entity.lastPositionMs,
            completed = entity.completed,
            source = parseSource(entity.source),
            ranges = ranges,
        )
    }

    private fun parseSource(value: String): PlaybackSessionSource = runCatching {
        PlaybackSessionSource.valueOf(value)
    }.getOrDefault(PlaybackSessionSource.MANUAL)

    private fun PlaybackSessionRecord.toEntity(): PlaybackSessionEntity = PlaybackSessionEntity(
        id = id,
        mediaId = mediaId,
        startedAt = startedAt,
        endedAt = endedAt,
        lastPositionMs = lastPositionMs,
        completed = completed,
        source = source.name,
    )
}
