/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines.runBlocking 与主源码 playback.PlaybackSessionRecorder、domain（PlaybackSessionPolicy、PlaybackSessionRecord、PlaybackSessionSource、PlaybackSessionStore、WatchedRange）
[OUTPUT]: 导出 PlaybackSessionRecorderTest（拖动跳跃不产生区间、拖到结尾只播 1 秒不算播完、相邻区间合并、并入上一会话与回头重看/超时新开会话、source 标记）
[POS]: test/playback 的播放会话记录状态机单测。以内存 FakeSessionStore 与可控时钟驱动真实 PlaybackSessionRecorder，锁定观看区间只来自实际连续播放与 §3 会话合并规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSessionStore
import com.liyifan.oneframe.domain.WatchedRange
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionRecorderTest {
    private class FakeSessionStore : PlaybackSessionStore {
        private val sessions = mutableMapOf<Long, PlaybackSessionRecord>()
        private var nextId = 1L
        private var saveCount = 0

        val allSessions: List<PlaybackSessionRecord>
            get() = sessions.values.sortedBy { it.id }

        val saveCalls: Int
            get() = saveCount

        override suspend fun latestSession(mediaId: Long): PlaybackSessionRecord? = sessions.values
            .filter { it.mediaId == mediaId }
            .maxWithOrNull(compareBy<PlaybackSessionRecord> { it.endedAt }.thenBy { it.id })

        override suspend fun sessionsForMedia(mediaId: Long): List<PlaybackSessionRecord> = sessions.values
            .filter { it.mediaId == mediaId }
            .sortedWith(compareByDescending<PlaybackSessionRecord> { it.endedAt }.thenByDescending { it.id })

        override suspend fun createSession(session: PlaybackSessionRecord): Long {
            val id = nextId++
            sessions[id] = session.copy(id = id)
            return id
        }

        override suspend fun saveSession(session: PlaybackSessionRecord) {
            saveCount++
            sessions[session.id] = session
        }

        override suspend fun deleteSessionsForMedia(mediaId: Long) {
            sessions.values.removeAll { it.mediaId == mediaId }
        }
    }

    private var clockMs = 1_000_000L
    private val store = FakeSessionStore()
    private val recorder = PlaybackSessionRecorder(store, nowMs = { clockMs })

    private val durationMs = 600_000L

    @Test
    fun seek_jump_does_not_produce_watched_range_and_starts_new_segment() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onSeek(durationMs, oldPositionMs = 2_000L, newPositionMs = 60_000L)
        recorder.onTick(durationMs, 62_000L)
        recorder.onPlaybackPaused(durationMs, 62_000L)

        val session = store.allSessions.single()
        assertEquals(
            listOf(WatchedRange(0L, 2_000L), WatchedRange(60_000L, 62_000L)),
            session.ranges,
        )
    }

    @Test
    fun seek_jump_mid_chunk_flushes_only_real_played_prefix() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onSeek(durationMs, oldPositionMs = 1_500L, newPositionMs = 300_000L)
        recorder.onTick(durationMs, 301_500L)
        recorder.onPlaybackPaused(durationMs, 301_500L)

        assertEquals(
            listOf(WatchedRange(0L, 1_500L), WatchedRange(300_000L, 301_500L)),
            store.allSessions.single().ranges,
        )
    }

    @Test
    fun adjacent_ranges_within_two_seconds_merge_and_larger_gap_stays_split() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onSeek(durationMs, oldPositionMs = 2_000L, newPositionMs = 3_000L)
        recorder.onTick(durationMs, 5_000L)
        recorder.onSeek(durationMs, oldPositionMs = 5_000L, newPositionMs = 7_001L)
        recorder.onTick(durationMs, 9_001L)
        recorder.onPlaybackPaused(durationMs, 9_001L)

        assertEquals(
            listOf(WatchedRange(0L, 5_000L), WatchedRange(7_001L, 9_001L)),
            store.allSessions.single().ranges,
        )
    }

    @Test
    fun dragging_to_end_and_playing_one_second_is_not_completed() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onSeek(durationMs, oldPositionMs = 2_000L, newPositionMs = 599_000L)
        recorder.onTick(durationMs, 600_000L)
        recorder.onPlaybackPaused(durationMs, 600_000L)

        val session = store.allSessions.single()
        assertEquals(
            listOf(WatchedRange(0L, 2_000L), WatchedRange(599_000L, 600_000L)),
            session.ranges,
        )
        assertFalse(session.completed)
    }

    @Test
    fun watching_tail_for_at_least_five_seconds_marks_session_completed() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 594_000L)
        recorder.onTick(durationMs, 600_000L)
        recorder.onPlaybackPaused(durationMs, 600_000L)

        assertTrue(store.allSessions.single().completed)
    }

    @Test
    fun contiguous_play_within_window_merges_into_previous_session() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 10_000L)
        recorder.onPlaybackPaused(durationMs, 10_000L)
        val firstId = store.allSessions.single().id

        clockMs += 5 * 60_000L
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.AUTO_RESUME, durationMs, 10_000L)
        recorder.onTick(durationMs, 12_000L)
        recorder.onPlaybackPaused(durationMs, 12_000L)

        val session = store.allSessions.single()
        assertEquals(firstId, session.id)
        assertEquals(listOf(WatchedRange(0L, 12_000L)), session.ranges)
        assertEquals("并入会话保留原来源", PlaybackSessionSource.MANUAL, session.source)
        assertEquals(12_000L, session.lastPositionMs)
    }

    @Test
    fun rewinding_earlier_than_previous_end_starts_new_session() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 60_000L)
        recorder.onPlaybackPaused(durationMs, 60_000L)

        clockMs += 60_000L
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onPlaybackPaused(durationMs, 2_000L)

        val sessions = store.allSessions
        assertEquals(2, sessions.size)
        assertEquals(listOf(WatchedRange(0L, 2_000L)), sessions[1].ranges)
    }

    @Test
    fun resuming_after_more_than_thirty_minutes_starts_new_session() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 10_000L)
        recorder.onPlaybackPaused(durationMs, 10_000L)

        clockMs += 30 * 60_000L + 1L
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 10_000L)
        recorder.onTick(durationMs, 12_000L)
        recorder.onPlaybackPaused(durationMs, 12_000L)

        assertEquals(2, store.allSessions.size)
    }

    @Test
    fun source_marker_is_recorded_for_new_session() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.QUEUE_NEXT, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onPlaybackPaused(durationMs, 2_000L)

        assertEquals(PlaybackSessionSource.QUEUE_NEXT, store.allSessions.single().source)
    }

    @Test
    fun media_change_flushes_old_session_and_starts_record_for_new_media() = runBlocking {
        recorder.onPlaybackStarted(1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 4_000L)

        recorder.onMediaChanged(
            newMediaId = 2L,
            source = PlaybackSessionSource.QUEUE_NEXT,
            durationMs = 300_000L,
            positionMs = 0L,
            isPlaying = true,
        )
        recorder.onTick(300_000L, 2_000L)
        recorder.onPlaybackPaused(300_000L, 2_000L)

        val sessions = store.allSessions
        assertEquals(2, sessions.size)
        assertEquals(listOf(WatchedRange(0L, 4_000L)), sessions[0].ranges)
        assertEquals(PlaybackSessionSource.QUEUE_NEXT, sessions[1].source)
        assertEquals(listOf(WatchedRange(0L, 2_000L)), sessions[1].ranges)
    }

    @Test
    fun external_media_with_non_positive_id_is_not_recorded() = runBlocking {
        recorder.onPlaybackStarted(-1L, PlaybackSessionSource.MANUAL, durationMs, 0L)
        recorder.onTick(durationMs, 2_000L)
        recorder.onPlaybackPaused(durationMs, 2_000L)

        assertTrue(store.allSessions.isEmpty())
        assertEquals(0, store.saveCalls)
    }
}
