/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（MediaLibraryDatabase、MediaRepository、RoomPlaybackSessionStore、AndroidUndoSummaryStrings、ImportedFolderEntity、undo（UndoRepository、UndoSnapshotKind、UndoTable））与 domain（MediaWatchStatus、MediaWatchStatusPolicy、PlaybackProgressResult、PlaybackSessionRecord、PlaybackSessionSource、WatchedRange）
[OUTPUT]: 导出 MediaRepositoryPlaybackHistoryTest（重置进度/移出历史/标记已看完/清空记录/移除媒体与已看完持久保持和撤销恢复，6 个用例）
[POS]: test/data 的播放记录与媒体级已看完联动集成测试。以真实 Room 与撤销仓库验证持久已看完不因重播进度取消，重置/移出历史同时清空记录且撤销可恢复，清空记录单独保留已看完，移除媒体清理记录并支持撤销找回。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.MediaWatchStatus
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.WatchedRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class MediaRepositoryPlaybackHistoryTest {
    private lateinit var context: Context
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var store: RoomPlaybackSessionStore
    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        store = RoomPlaybackSessionStore(
            dao = database.playbackSessionDao(),
            mediaItemDao = database.mediaItemDao(),
            archiveDao = database.playbackSessionArchiveDao(),
            nowMs = { TEST_NOW_MS },
        )
        repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            resumeStateDao = database.mediaResumeStateDao(),
            undoRepository = undoRepository,
            undoSummaryStrings = AndroidUndoSummaryStrings(context),
            playbackSessionDao = database.playbackSessionDao(),
            playbackSessionStore = store,
            playbackSessionArchiveDao = database.playbackSessionArchiveDao(),
        )
        undoRepository.registerSnapshotRestorer(UndoSnapshotKind.PLAYBACK_SESSIONS) { payload ->
            repository.restorePlaybackHistorySnapshot(payload)
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedMedia(
        id: Long = 1L,
        positionMs: Long = 50_000L,
        lastPlayedAt: Long? = 1_000L,
        isWatchedCompleted: Boolean = false,
    ) {
        if (database.importedFolderDao().getById(FOLDER_ID) == null) {
            database.importedFolderDao().insert(
                ImportedFolderEntity(id = FOLDER_ID, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            )
        }
        database.mediaItemDao().insertAll(
            listOf(
                MediaItemEntity(
                    id = id,
                    folderId = FOLDER_ID,
                    uri = "content://test/media/$id",
                    title = "Video $id",
                    fileName = "video_$id.mp4",
                    mediaType = com.liyifan.oneframe.domain.MediaType.VIDEO,
                    durationMs = 100_000L,
                    sizeBytes = 1_000L,
                    relativePath = "video_$id.mp4",
                    parentPath = "",
                    addedAt = 10L,
                    positionMs = positionMs,
                    lastPlayedAt = lastPlayedAt,
                    isWatchedCompleted = isWatchedCompleted,
                ),
            ),
        )
    }

    private suspend fun seedCompletedSession(mediaId: Long = 1L): Long {
        val id = store.createSession(
            PlaybackSessionRecord(
                id = 0L,
                mediaId = mediaId,
                startedAt = TEST_NOW_MS - 10_000L,
                endedAt = TEST_NOW_MS - 1_000L,
                lastPositionMs = 100_000L,
                completed = true,
                source = PlaybackSessionSource.MANUAL,
                ranges = listOf(WatchedRange(95_000L, 100_000L)),
            ),
        )
        store.saveSession(
            PlaybackSessionRecord(
                id = id,
                mediaId = mediaId,
                startedAt = TEST_NOW_MS - 10_000L,
                endedAt = TEST_NOW_MS - 1_000L,
                lastPositionMs = 100_000L,
                completed = true,
                source = PlaybackSessionSource.MANUAL,
                ranges = listOf(WatchedRange(95_000L, 100_000L)),
            ),
        )
        return id
    }

    @Test
    fun reset_playback_progress_clears_completed_and_sessions_and_undo_restores() = runBlocking {
        seedMedia()
        val sessionId = seedCompletedSession()
        assertTrue(database.mediaItemDao().getById(1L)!!.isWatchedCompleted)

        assertEquals(PlaybackProgressResult.Success, repository.resetPlaybackProgressReversible(1L))

        val reset = database.mediaItemDao().getById(1L)!!
        assertEquals(0L, reset.positionMs)
        assertNull(reset.lastPlayedAt)
        assertFalse("重置观看进度必须清除已看完标记", reset.isWatchedCompleted)
        assertTrue("重置观看进度必须同时清除播放记录", repository.getPlaybackSessions(1L).isEmpty())

        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        val restored = database.mediaItemDao().getById(1L)!!
        assertEquals(50_000L, restored.positionMs)
        assertEquals(1_000L, restored.lastPlayedAt)
        assertTrue("撤销恢复已看完标记", restored.isWatchedCompleted)
        val sessions = repository.getPlaybackSessions(1L)
        assertEquals(1, sessions.size)
        assertEquals(sessionId, sessions.single().id)
        assertEquals(listOf(WatchedRange(95_000L, 100_000L)), sessions.single().ranges)
    }

    @Test
    fun remove_history_clears_completed_and_sessions_and_undo_restores() = runBlocking {
        seedMedia(isWatchedCompleted = true)
        val sessionId = seedCompletedSession()

        undoRepository.perform(summary = "remove", action = "remove_entry") {
            captureUpdated(UndoTable.MEDIA_ITEMS, listOf(1L))
            repository.playbackHistorySnapshotPayload(listOf(1L))?.let { payload ->
                captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
            }
            assertNotNull(repository.removeHistoryEntry(1L))
        }

        val removed = database.mediaItemDao().getById(1L)!!
        assertNull(removed.lastPlayedAt)
        assertEquals("移出历史保留观看进度", 50_000L, removed.positionMs)
        assertFalse("移出历史清除已看完标记", removed.isWatchedCompleted)
        assertTrue("移出历史清除播放记录", repository.getPlaybackSessions(1L).isEmpty())

        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        val restored = database.mediaItemDao().getById(1L)!!
        assertEquals(1_000L, restored.lastPlayedAt)
        assertTrue(restored.isWatchedCompleted)
        assertEquals(listOf(sessionId), repository.getPlaybackSessions(1L).map { it.id })
    }

    @Test
    fun mark_watched_persists_after_replay_progress_and_undo_restores_flag() = runBlocking {
        seedMedia(id = 1L, positionMs = 10_000L, lastPlayedAt = 1_000L, isWatchedCompleted = false)
        assertEquals(PlaybackProgressResult.Success, repository.markAsWatched(1L))

        repository.saveProgress(1L, 5_000L, nowMs = 2_000L)
        val replayed = database.mediaItemDao().getById(1L)!!
        assertEquals(5_000L, replayed.positionMs)
        assertTrue(replayed.isWatchedCompleted)
        assertEquals(
            MediaWatchStatus.WATCHED,
            MediaWatchStatusPolicy.status(
                positionMs = replayed.positionMs,
                durationMs = replayed.durationMs,
                lastPlayedAt = replayed.lastPlayedAt,
                isWatchedCompleted = replayed.isWatchedCompleted,
            ),
        )

        seedMedia(id = 2L, positionMs = 0L, lastPlayedAt = null)
        assertEquals(PlaybackProgressResult.Success, repository.markAsWatchedReversible(2L))
        assertTrue(database.mediaItemDao().getById(2L)!!.isWatchedCompleted)
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))
        val undone = database.mediaItemDao().getById(2L)!!
        assertEquals(0L, undone.positionMs)
        assertFalse(undone.isWatchedCompleted)
    }

    @Test
    fun clear_playback_records_keeps_completed_flag_and_progress() = runBlocking {
        seedMedia(isWatchedCompleted = false)
        seedCompletedSession()
        val flagged = database.mediaItemDao().getById(1L)!!
        assertTrue(flagged.isWatchedCompleted)

        assertTrue(repository.clearPlaybackRecords(1L))

        assertTrue(repository.getPlaybackSessions(1L).isEmpty())
        val afterClear = database.mediaItemDao().getById(1L)!!
        assertTrue("清空记录保留已看完标记", afterClear.isWatchedCompleted)
        assertEquals(50_000L, afterClear.positionMs)
        assertEquals(1_000L, afterClear.lastPlayedAt)
        assertFalse(repository.clearPlaybackRecords(0L))
    }

    @Test
    fun remove_media_clears_sessions_and_undo_restores_both() = runBlocking {
        seedMedia(isWatchedCompleted = true)
        val sessionId = seedCompletedSession()

        val result = repository.removeMediaByIdsReversible(listOf(1L))
        assertEquals(1, result.removedCount)
        assertNull(database.mediaItemDao().getById(1L))
        assertTrue(repository.getPlaybackSessions(1L).isEmpty())

        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        val restored = database.mediaItemDao().getById(1L)
        assertNotNull(restored)
        assertTrue(restored!!.isWatchedCompleted)
        assertEquals(listOf(sessionId), repository.getPlaybackSessions(1L).map { it.id })
    }

    @Test
    fun clear_recently_played_clears_flags_and_all_sessions() = runBlocking {
        seedMedia(id = 1L, isWatchedCompleted = true)
        seedMedia(id = 2L, isWatchedCompleted = true)
        seedCompletedSession(1L)
        seedCompletedSession(2L)

        repository.clearRecentlyPlayed()

        assertTrue(repository.getPlaybackSessions(1L).isEmpty())
        assertTrue(repository.getPlaybackSessions(2L).isEmpty())
        assertFalse(database.mediaItemDao().getById(1L)!!.isWatchedCompleted)
        assertFalse(database.mediaItemDao().getById(2L)!!.isWatchedCompleted)
        assertEquals("清空最近播放保留进度", 50_000L, database.mediaItemDao().getById(1L)!!.positionMs)
    }

    private companion object {
        const val FOLDER_ID: Long = 1L
        const val TEST_NOW_MS: Long = 1_700_000_000_000L
    }
}
