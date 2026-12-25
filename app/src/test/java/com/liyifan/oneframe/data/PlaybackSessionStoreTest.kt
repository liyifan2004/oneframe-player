/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（MediaLibraryDatabase、PlaybackSessionEntity、PlaybackSessionRangeEntity、RoomPlaybackSessionStore）与 domain（PlaybackSessionRecord、PlaybackSessionSource、WatchedRange）
[OUTPUT]: 导出 PlaybackSessionStoreTest（会话与区间写入读取、最新会话排序、replaceSession 替换区间、按媒体级联删除、事务失败回滚不留下半条会话与区间、保存后持久已看完标记且重播不清除、覆盖率 ≥90% 标记、50 次与 1 年裁剪）
[POS]: test/data 的播放会话 Room 存储测试。以真实内存 Room 验证 DAO 事务原子性与 RoomPlaybackSessionStore 映射，锁定 session 与 ranges 同步写入及失败整体回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.WatchedRange
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class PlaybackSessionStoreTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var store: RoomPlaybackSessionStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = RoomPlaybackSessionStore(
            dao = database.playbackSessionDao(),
            mediaItemDao = database.mediaItemDao(),
            archiveDao = database.playbackSessionArchiveDao(),
            nowMs = { TEST_NOW_MS },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private companion object {
        const val TEST_NOW_MS: Long = 10_000_000L
    }

    private fun record(
        id: Long = 0L,
        mediaId: Long = 1L,
        endedAt: Long = 1_000L,
        source: PlaybackSessionSource = PlaybackSessionSource.MANUAL,
        ranges: List<WatchedRange> = listOf(WatchedRange(0L, 10_000L)),
    ) = PlaybackSessionRecord(
        id = id,
        mediaId = mediaId,
        startedAt = endedAt - 5_000L,
        endedAt = endedAt,
        lastPositionMs = ranges.lastOrNull()?.endMs ?: 0L,
        completed = false,
        source = source,
        ranges = ranges,
    )

    private suspend fun seedMedia(id: Long, durationMs: Long) {
        database.importedFolderDao().insert(
            ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
        )
        database.mediaItemDao().insertAll(
            listOf(
                makeMediaItem(
                    id = id,
                    folderId = 1L,
                    durationMs = durationMs,
                    uri = "content://test/media/$id",
                ),
            ),
        )
    }

    @Test
    fun create_and_latest_session_round_trips_ranges_and_source() = runBlocking {
        val id = store.createSession(record(source = PlaybackSessionSource.QUEUE_NEXT, ranges = emptyList()))
        store.saveSession(
            record(
                id = id,
                source = PlaybackSessionSource.QUEUE_NEXT,
                ranges = listOf(WatchedRange(0L, 2_000L), WatchedRange(60_000L, 62_000L)),
            ),
        )

        val latest = store.latestSession(1L)!!
        assertEquals(id, latest.id)
        assertEquals(PlaybackSessionSource.QUEUE_NEXT, latest.source)
        assertEquals(false, latest.completed)
        assertEquals(
            listOf(WatchedRange(0L, 2_000L), WatchedRange(60_000L, 62_000L)),
            latest.ranges,
        )
    }

    @Test
    fun latest_session_picks_most_recent_ended_for_media_only() = runBlocking {
        val older = store.createSession(record(mediaId = 1L, endedAt = 1_000L))
        val newer = store.createSession(record(mediaId = 1L, endedAt = 2_000L))
        val otherMedia = store.createSession(record(mediaId = 2L, endedAt = 3_000L))

        assertEquals(newer, store.latestSession(1L)?.id)
        assertEquals(listOf(newer, older), store.sessionsForMedia(1L).map { it.id })
        assertEquals(otherMedia, store.latestSession(2L)?.id)
    }

    @Test
    fun save_session_replaces_previous_ranges() = runBlocking {
        val id = store.createSession(record(ranges = emptyList()))
        store.saveSession(record(id = id, ranges = listOf(WatchedRange(0L, 2_000L), WatchedRange(8_000L, 10_000L))))
        store.saveSession(record(id = id, ranges = listOf(WatchedRange(0L, 4_000L))))

        assertEquals(listOf(WatchedRange(0L, 4_000L)), store.latestSession(1L)!!.ranges)
    }

    @Test
    fun delete_sessions_for_media_cascades_ranges() = runBlocking {
        val keep = store.createSession(record(mediaId = 2L))
        val removed = store.createSession(record(mediaId = 1L))

        store.deleteSessionsForMedia(1L)

        assertNull(store.latestSession(1L))
        assertTrue(database.playbackSessionDao().getRanges(removed).isEmpty())
        assertEquals(keep, store.latestSession(2L)?.id)
    }

    @Test
    fun failed_range_insert_rolls_back_session_and_previous_ranges() = runBlocking {
        val dao = database.playbackSessionDao()
        val entity = PlaybackSessionEntity(
            id = 0L,
            mediaId = 9L,
            startedAt = 1L,
            endedAt = 2L,
            lastPositionMs = 10L,
            completed = false,
            source = PlaybackSessionSource.MANUAL.name,
        )
        val duplicateRanges = listOf(
            PlaybackSessionRangeEntity(sessionId = 0L, startMs = 0L, endMs = 1_000L),
            PlaybackSessionRangeEntity(sessionId = 0L, startMs = 0L, endMs = 2_000L),
        )
        val failed = runCatching { dao.insertSessionWithRanges(entity, duplicateRanges) }
        assertTrue("重复主键区间应导致写入失败", failed.isFailure)
        assertTrue("失败的新建会话须整体回滚", dao.getSessionsForMedia(9L).isEmpty())

        val id = store.createSession(record(mediaId = 9L, ranges = emptyList()))
        store.saveSession(
            record(
                id = id,
                mediaId = 9L,
                ranges = listOf(WatchedRange(0L, 2_000L)),
            ),
        )
        val replaceFailed = runCatching {
            dao.replaceSession(
                session = entity.copy(id = id, lastPositionMs = 9_999L, completed = true),
                ranges = duplicateRanges.map { it.copy(sessionId = id) },
            )
        }
        assertTrue("重复主键区间应导致替换失败", replaceFailed.isFailure)
        val persisted = store.latestSession(9L)!!
        assertEquals(2_000L, persisted.lastPositionMs)
        assertEquals(false, persisted.completed)
        assertEquals(listOf(WatchedRange(0L, 2_000L)), persisted.ranges)
    }

    @Test
    fun save_session_marks_media_completed_for_completed_session_and_keeps_flag() = runBlocking {
        seedMedia(id = 7L, durationMs = 100_000L)
        val completed = record(
            mediaId = 7L,
            ranges = listOf(WatchedRange(95_000L, 100_000L)),
        ).copy(completed = true)
        val id = store.createSession(completed)
        store.saveSession(completed.copy(id = id))
        assertTrue(database.mediaItemDao().getById(7L)!!.isWatchedCompleted)

        val second = store.createSession(record(mediaId = 7L, endedAt = 50_000L, ranges = listOf(WatchedRange(0L, 1_000L))))
        store.saveSession(record(id = second, mediaId = 7L, endedAt = 50_000L, ranges = listOf(WatchedRange(0L, 1_000L))))
        assertTrue("后续误触或重播不得清除已看完", database.mediaItemDao().getById(7L)!!.isWatchedCompleted)
    }

    @Test
    fun save_session_marks_media_completed_when_union_coverage_reaches_ninety_percent() = runBlocking {
        seedMedia(id = 8L, durationMs = 100_000L)
        val first = store.createSession(record(mediaId = 8L, endedAt = 10_000L, ranges = listOf(WatchedRange(0L, 50_000L))))
        store.saveSession(record(id = first, mediaId = 8L, endedAt = 10_000L, ranges = listOf(WatchedRange(0L, 50_000L))))
        assertTrue(!database.mediaItemDao().getById(8L)!!.isWatchedCompleted)

        val second = store.createSession(record(mediaId = 8L, endedAt = 20_000L, ranges = listOf(WatchedRange(40_000L, 90_000L))))
        store.saveSession(record(id = second, mediaId = 8L, endedAt = 20_000L, ranges = listOf(WatchedRange(40_000L, 90_000L))))
        assertTrue(database.mediaItemDao().getById(8L)!!.isWatchedCompleted)
    }

    @Test
    fun save_session_trims_sessions_beyond_fifty_and_older_than_one_year() = runBlocking {
        seedMedia(id = 9L, durationMs = 100_000L)
        val expiredId = store.createSession(
            record(mediaId = 9L, endedAt = TEST_NOW_MS - PlaybackHistoryPolicy.SESSION_RETENTION_MS - 1_000L),
        )
        val ids = (1..52).map { index ->
            store.createSession(
                record(
                    mediaId = 9L,
                    endedAt = TEST_NOW_MS - index * 60_000L,
                ),
            )
        }
        val newestId = ids.first()
        store.saveSession(record(id = newestId, mediaId = 9L, endedAt = TEST_NOW_MS - 60_000L))

        val kept = store.sessionsForMedia(9L)
        assertEquals(PlaybackHistoryPolicy.MAX_SESSIONS_PER_MEDIA, kept.size)
        assertTrue(kept.none { it.id == expiredId })
        assertEquals((1..50).map { index -> ids[index - 1] }.toSet(), kept.map { it.id }.toSet())
        assertTrue(store.latestSession(9L)?.id in kept.map { it.id })
    }
}
