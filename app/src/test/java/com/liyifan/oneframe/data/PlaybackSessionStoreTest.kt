/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（MediaLibraryDatabase、PlaybackSessionEntity、PlaybackSessionRangeEntity、RoomPlaybackSessionStore）与 domain（PlaybackSessionRecord、PlaybackSessionSource、WatchedRange）
[OUTPUT]: 导出 PlaybackSessionStoreTest（会话与区间写入读取、最新会话排序、replaceSession 替换区间、按媒体级联删除、事务失败回滚不留下半条会话与区间）
[POS]: test/data 的播放会话 Room 存储测试。以真实内存 Room 验证 DAO 事务原子性与 RoomPlaybackSessionStore 映射，锁定 session 与 ranges 同步写入及失败整体回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.WatchedRange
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
        store = RoomPlaybackSessionStore(database.playbackSessionDao())
    }

    @After
    fun tearDown() {
        database.close()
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
}
