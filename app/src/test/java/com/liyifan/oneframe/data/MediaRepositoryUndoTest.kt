/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、androidx.sqlite.db.SimpleSQLiteQuery、kotlinx.coroutines（runBlocking、Dispatchers、CoroutineScope、SupervisorJob）、test/testing（makeMediaItem）、主源码 data（MediaRepository、MediaLibraryDatabase、ImportedFolderEntity、MediaItemEntity、MediaItemDao、MediaResumeStateDao、TagDao、SubtitleAssociationAccess、LyricsAssociationAccess、RemovedMediaAssociationAccess、UndoSummaryStrings、AndroidUndoSummaryStrings）、data.undo（UndoRepository、UndoResult）与 domain.SubtitleAssociation
[OUTPUT]: 导出 MediaRepositoryUndoTest（可逆方法合并到父级新父级与复用父级撤销恢复并生成含媒体数与目标名的摘要、批量可逆移除撤销与外挂关联保留及过期清理、可逆移除提交前记账使包装层副作用缺失仍能清理过期关联、可逆重置进度/已看/未看/隐藏撤销恢复、批量隐藏写库影响 0 行时如实返回 0 且回滚不写撤销记录、合并与移除中途失败整体回滚且无撤销记录且账本记录可无害修剪、删除文件夹事务失败回滚账本条目与目录、无变化短路不写撤销日志、旧公开方法直写不产生撤销记录、无运行中导入时 cancelImportFolders 返回 false、AndroidUndoSummaryStrings 资源解析含标签撤销文案，17 个用例）
[POS]: test/data 的 MediaRepository 撤销语义 Robolectric 内存 Room 集成测试。用真实 Room 事务、DAO 与 UndoRepository 验证 D1–D3 数据层可逆操作（…Reversible）的前像捕获、跨表恢复、软删除与失败原子性，并锁定旧公开方法不写撤销日志。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
class MediaRepositoryUndoTest {
    private var currentTime: Long = START_TIME
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var scope: CoroutineScope
    private lateinit var subtitleStore: FakeSubtitleStore
    private lateinit var lyricsStore: FakeLyricsStore
    private lateinit var removedStore: InMemoryRemovedAssociationStore
    private lateinit var summaryStrings: RecordingSummaryStrings
    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database, now = { currentTime })
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        subtitleStore = FakeSubtitleStore()
        lyricsStore = FakeLyricsStore()
        removedStore = InMemoryRemovedAssociationStore()
        summaryStrings = RecordingSummaryStrings()
        repository = createRepository(
            mediaItemDao = database.mediaItemDao(),
            folderDao = database.importedFolderDao(),
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    private fun createRepository(
        mediaItemDao: MediaItemDao,
        folderDao: ImportedFolderDao,
    ): MediaRepository = MediaRepository(
        folderDao = folderDao,
        mediaItemDao = mediaItemDao,
        externalScope = scope,
        subtitleAssociationStore = subtitleStore,
        lyricsAssociationStore = lyricsStore,
        tagDao = database.tagDao(),
        resumeStateDao = database.mediaResumeStateDao(),
        associationDispatcher = Dispatchers.Unconfined,
        undoRepository = undoRepository,
        undoSummaryStrings = summaryStrings,
        removedMediaAssociationStore = removedStore,
    )

    @Test
    fun merge_with_new_parent_then_undo_restores_folders_items_and_tags_and_removes_parent() = runBlocking {
        val folderA = insertFolder("A", "Movies/A")
        val folderB = insertFolder("B", "Movies/B")
        val itemA = insertItem(folderA, "content://test/a", "a.mp4", "Season/a.mp4", "Season")
        val itemB = insertItem(folderB, "content://test/b", "b.mp4", "b.mp4", "")
        val tagId = database.tagDao().insertTag(TagEntity(name = "收藏", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(itemA.id, tagId), MediaTagCrossRef(itemB.id, tagId)),
        )
        val foldersBefore = database.importedFolderDao().getAll().sortedBy { it.id }
        val itemsBefore = database.mediaItemDao().getAll().sortedBy { it.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet()

        val result = repository.mergeGroupIntoParentReversible("Movies")

        assertTrue(result.success)
        assertEquals(2, result.foldersChanged)
        assertEquals(2, result.itemsMoved)
        val parent = database.importedFolderDao().getBySourcePath("Movies")
        assertNotNull(parent)
        val movedA = database.mediaItemDao().getById(itemA.id)!!
        assertEquals(parent!!.id, movedA.folderId)
        assertEquals("A/Season/a.mp4", movedA.relativePath)
        assertEquals("A/Season", movedA.parentPath)
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet())

        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_undo_merge_success_format}:2:2,2,Movies", offer.summary)
        val log = requireNotNull(database.undoLogDao().getById(offer.id))
        assertEquals("merge_folder_into_parent", log.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals(foldersBefore, database.importedFolderDao().getAll().sortedBy { it.id })
        assertEquals(itemsBefore, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet())
        assertNull("新建的父文件夹撤销后应消失", database.importedFolderDao().getBySourcePath("Movies"))
    }

    @Test
    fun merge_with_existing_parent_then_undo_keeps_parent_and_restores_children() = runBlocking {
        val parent = insertFolder("Movies", "Movies")
        val folderA = insertFolder("A", "Movies/A")
        val item = insertItem(folderA, "content://test/a", "a.mp4", "a.mp4", "")
        val tagId = database.tagDao().insertTag(TagEntity(name = "动作", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        val foldersBefore = database.importedFolderDao().getAll().sortedBy { it.id }
        val itemsBefore = database.mediaItemDao().getAll().sortedBy { it.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(listOf(item.id)).toSet()

        val result = repository.mergeGroupIntoParentReversible("Movies")
        assertTrue(result.success)
        assertEquals(1, result.foldersChanged)
        assertEquals(1, result.itemsMoved)
        assertEquals("Movies", result.targetName)
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals(foldersBefore, database.importedFolderDao().getAll().sortedBy { it.id })
        assertEquals(itemsBefore, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(listOf(item.id)).toSet())
        assertEquals(parent, database.importedFolderDao().getBySourcePath("Movies")?.id)
    }

    @Test
    fun reversible_removal_keeps_associations_then_undo_restores_items_and_tags() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val first = insertItem(folderId, "content://test/1", "one.mp4", "one.mp4", "")
        val second = insertItem(folderId, "content://test/2", "two.mp4", "two.mp4", "")
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(first.id, tagId), MediaTagCrossRef(second.id, tagId)),
        )
        val subtitle = SubtitleAssociation(
            uri = "content://subtitles/one.srt",
            mimeType = "application/x-subrip",
            language = "zh",
            label = "中文",
        )
        subtitleStore.put(first.uri, subtitle)
        lyricsStore.put(first.uri, "content://lyrics/one.lrc")
        val itemsBefore = database.mediaItemDao().getAll().sortedBy { it.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet()

        val result = repository.removeMediaByIdsReversible(listOf(first.id, second.id), nowMs = currentTime)

        assertEquals(2, result.requestedCount)
        assertEquals(2, result.removedCount)
        assertEquals(listOf(first.id, second.id), result.removedItems.map { it.id })
        assertTrue(database.mediaItemDao().getAll().isEmpty())
        assertTrue(database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).isEmpty())
        assertEquals(subtitle, subtitleStore.get(first.uri))
        assertEquals("content://lyrics/one.lrc", lyricsStore.get(first.uri))
        assertEquals(
            mapOf(first.uri to currentTime, second.uri to currentTime),
            removedStore.readRemovedAt(),
        )
        assertNotNull(database.mediaResumeStateDao().getByPathKey("Movies/one.mp4"))
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_removal_success_format}:2:2", offer.summary)
        assertEquals("remove_media", database.undoLogDao().getById(offer.id)?.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals(itemsBefore, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet())
        assertEquals(subtitle, subtitleStore.get(first.uri))
        assertEquals("content://lyrics/one.lrc", lyricsStore.get(first.uri))
    }

    @Test
    fun expired_removed_associations_are_cleaned_only_after_window_and_when_uri_missing() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val first = insertItem(folderId, "content://test/1", "one.mp4", "one.mp4", "")
        val second = insertItem(folderId, "content://test/2", "two.mp4", "two.mp4", "")
        subtitleStore.put(first.uri, subtitle("one"))
        lyricsStore.put(first.uri, "content://lyrics/one.lrc")
        subtitleStore.put(second.uri, subtitle("two"))
        lyricsStore.put(second.uri, "content://lyrics/two.lrc")

        repository.removeMediaByIdsReversible(listOf(first.id, second.id), nowMs = currentTime)
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        repository.cleanupExpiredRemovedAssociations(currentTime + UndoRepository.UNDO_TTL_MILLIS + 1L)
        assertEquals("已恢复条目的关联必须保留", subtitle("one"), subtitleStore.get(first.uri))
        assertEquals("content://lyrics/one.lrc", lyricsStore.get(first.uri))
        assertTrue("已恢复条目应从账本移除", removedStore.readRemovedAt().isEmpty())

        val secondRemovalTime = currentTime + UndoRepository.UNDO_TTL_MILLIS + 100L
        repository.removeMediaByIdsReversible(listOf(first.id), nowMs = secondRemovalTime)
        repository.cleanupExpiredRemovedAssociations(secondRemovalTime + UndoRepository.UNDO_TTL_MILLIS - 1L)
        assertEquals("未超过撤销窗口不得清理", subtitle("one"), subtitleStore.get(first.uri))
        assertEquals("content://lyrics/one.lrc", lyricsStore.get(first.uri))

        repository.cleanupExpiredRemovedAssociations(secondRemovalTime + UndoRepository.UNDO_TTL_MILLIS)
        assertNull("超过窗口且条目不存在时清理字幕关联", subtitleStore.get(first.uri))
        assertNull("超过窗口且条目不存在时清理歌词关联", lyricsStore.get(first.uri))
        assertEquals("仍在媒体库中的条目关联不受影响", subtitle("two"), subtitleStore.get(second.uri))
        assertTrue(removedStore.readRemovedAt().isEmpty())
    }

    @Test
    fun batch_progress_operations_undo_restore_previous_columns() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val unwatched = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "one.mp4",
                fileName = "one.mp4",
                relativePath = "one.mp4",
                positionMs = 12_000L,
                lastPlayedAt = 500L,
                uri = "content://test/1",
            ),
        )
        val watched = insertItem(folderId, "content://test/2", "two.mp4", "two.mp4", "")
        val unknown = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "three.mp4",
                fileName = "three.mp4",
                relativePath = "three.mp4",
                durationMs = 0L,
                uri = "content://test/3",
            ),
        )

        val resetBefore = database.mediaItemDao().getById(unwatched.id)!!
        assertEquals(1, repository.resetWatchedBatchReversible(listOf(unwatched.id)))
        val afterReset = database.mediaItemDao().getById(unwatched.id)!!
        assertEquals(0L, afterReset.positionMs)
        assertNull(afterReset.lastPlayedAt)
        val resetOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_mark_unwatched_success_format}:1:1", resetOffer.summary)
        assertEquals("reset_watched_batch", database.undoLogDao().getById(resetOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(resetOffer.id))
        assertEquals(resetBefore, database.mediaItemDao().getById(unwatched.id))

        val watchedBefore = database.mediaItemDao().getById(watched.id)!!
        assertEquals(1, repository.setWatchedBatchReversible(listOf(watched.id, unknown.id)))
        assertEquals(60_000L, database.mediaItemDao().getById(watched.id)?.positionMs)
        val watchedOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_mark_watched_success_format}:1:1", watchedOffer.summary)
        assertEquals("mark_watched_batch", database.undoLogDao().getById(watchedOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(watchedOffer.id))
        assertEquals(watchedBefore, database.mediaItemDao().getById(watched.id))
        assertEquals(PlaybackProgressResult.DurationUnknown, repository.markAsWatchedReversible(unknown.id))
    }

    @Test
    fun single_progress_operations_undo_restore_previous_columns() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "one.mp4",
                fileName = "one.mp4",
                relativePath = "one.mp4",
                positionMs = 12_000L,
                lastPlayedAt = 500L,
                uri = "content://test/1",
            ),
        )

        val singleWatchedBefore = database.mediaItemDao().getById(item.id)!!
        assertEquals(PlaybackProgressResult.Success, repository.markAsWatchedReversible(item.id))
        assertEquals(60_000L, database.mediaItemDao().getById(item.id)?.positionMs)
        val singleWatchedOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("mark_watched", database.undoLogDao().getById(singleWatchedOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(singleWatchedOffer.id))
        assertEquals(singleWatchedBefore, database.mediaItemDao().getById(item.id))

        val singleResetBefore = database.mediaItemDao().getById(item.id)!!
        assertEquals(PlaybackProgressResult.Success, repository.resetPlaybackProgressReversible(item.id))
        val singleResetOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("reset_playback_progress", database.undoLogDao().getById(singleResetOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(singleResetOffer.id))
        assertEquals(singleResetBefore, database.mediaItemDao().getById(item.id))
    }

    @Test
    fun hidden_operations_undo_restore_visibility() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(folderId, "content://test/1", "one.mp4", "one.mp4", "")
        val hideBefore = database.mediaItemDao().getById(item.id)!!

        assertEquals(1, repository.setHiddenBatchReversible(listOf(item.id), hidden = true))
        assertTrue(database.mediaItemDao().getById(item.id)!!.isHidden)
        assertEquals(1, repository.setHiddenBatchReversible(listOf(item.id), hidden = false))
        assertFalse(database.mediaItemDao().getById(item.id)!!.isHidden)
        val unhideOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_unhide_success_format}:1:1", unhideOffer.summary)
        assertEquals("unhide_media_batch", database.undoLogDao().getById(unhideOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(unhideOffer.id))
        assertTrue("撤销取消隐藏后恢复为隐藏", database.mediaItemDao().getById(item.id)!!.isHidden)
        val hideOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.folder_hide_success_format}:1:1", hideOffer.summary)
        assertEquals("hide_media_batch", database.undoLogDao().getById(hideOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(hideOffer.id))
        assertEquals(hideBefore, database.mediaItemDao().getById(item.id))

        assertTrue(repository.setHiddenReversible(item.id, hidden = true))
        val singleHideOffer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("hide_media", database.undoLogDao().getById(singleHideOffer.id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(singleHideOffer.id))
        assertFalse(database.mediaItemDao().getById(item.id)!!.isHidden)

        assertEquals(1, repository.setHiddenBatchReversible(listOf(item.id), hidden = false))
        assertFalse("目标状态为取消隐藏", database.mediaItemDao().getById(item.id)!!.isHidden)
        assertNull("已取消隐藏时不产生新的撤销记录", undoRepository.pendingRecovery())
    }

    @Test
    fun hidden_batch_write_failure_returns_zero_and_rolls_back_without_undo_log() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(folderId, "content://test/1", "one.mp4", "one.mp4", "")
        val failingRepository = createRepository(
            mediaItemDao = ZeroAffectSetHiddenDao(database.mediaItemDao()),
            folderDao = database.importedFolderDao(),
        )

        assertEquals(0, failingRepository.setHiddenBatchReversible(listOf(item.id), hidden = true))

        assertFalse("写库影响 0 行时事务回滚，不得改动数据", database.mediaItemDao().getById(item.id)!!.isHidden)
        assertNull("写库影响 0 行不得写入撤销记录", undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun merge_without_undo_repository_moves_children_into_existing_parent() = runBlocking {
        val parent = insertFolder("Movies", "Movies")
        val child = insertFolder("A", "Movies/A")
        val item = insertItem(child, "content://test/a", "a.mp4", "a.mp4", "")
        val plainRepository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = scope,
            tagDao = database.tagDao(),
            resumeStateDao = database.mediaResumeStateDao(),
        )

        val result = plainRepository.mergeGroupIntoParentReversible("Movies")

        assertTrue(result.success)
        assertEquals(1, result.foldersChanged)
        assertEquals(1, result.itemsMoved)
        val moved = database.mediaItemDao().getById(item.id)!!
        assertEquals(parent, moved.folderId)
        assertEquals("A/a.mp4", moved.relativePath)
        assertEquals("A", moved.parentPath)
        assertNull(database.importedFolderDao().getById(child))
        assertNull(undoRepository.pendingRecovery())
    }

    @Test
    fun merge_failure_midway_rolls_back_everything_and_writes_no_undo_log() = runBlocking {
        val folderA = insertFolder("A", "Movies/A", importedAt = 10L)
        val folderB = insertFolder("B", "Movies/B", importedAt = 20L)
        val itemA = insertItem(folderA, "content://test/a", "a.mp4", "a.mp4", "")
        val itemB = insertItem(folderB, "content://test/b", "b.mp4", "b.mp4", "")
        val tagId = database.tagDao().insertTag(TagEntity(name = "动作", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(itemA.id, tagId), MediaTagCrossRef(itemB.id, tagId)),
        )
        val foldersBefore = database.importedFolderDao().getAll().sortedBy { it.id }
        val itemsBefore = database.mediaItemDao().getAll().sortedBy { it.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet()
        val failingRepository = createRepository(
            mediaItemDao = FailingMoveMediaItemDao(database.mediaItemDao(), failSuffix = "a.mp4"),
            folderDao = database.importedFolderDao(),
        )

        val result = failingRepository.mergeGroupIntoParentReversible("Movies")

        assertFalse(result.success)
        assertEquals(FolderOrganizationFailure.DATABASE_ERROR, result.failureReason)
        assertEquals(foldersBefore, database.importedFolderDao().getAll().sortedBy { it.id })
        assertEquals(itemsBefore, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(itemsBefore.map { it.id }).toSet())
        assertNull("失败合并不得写入撤销记录", undoRepository.pendingRecovery())
    }

    @Test
    fun removal_failure_rolls_back_items_tags_ledger_and_writes_no_undo_log() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "one.mp4",
                fileName = "one.mp4",
                relativePath = "one.mp4",
                positionMs = 4_000L,
                lastPlayedAt = 10L,
                uri = "content://test/1",
            ),
        )
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        subtitleStore.put(item.uri, subtitle("one"))
        val itemsBefore = database.mediaItemDao().getAll()
        val failingRepository = createRepository(
            mediaItemDao = FailingDeleteMediaItemDao(database.mediaItemDao()),
            folderDao = database.importedFolderDao(),
        )

        val failure = runCatching {
            failingRepository.removeMediaByIdsReversible(listOf(item.id), nowMs = currentTime)
        }

        assertTrue(failure.isFailure)
        assertEquals(itemsBefore, database.mediaItemDao().getAll())
        assertEquals(1, database.tagDao().getCrossRefsForMedia(listOf(item.id)).size)
        assertNull(database.mediaResumeStateDao().getByPathKey("Movies/one.mp4"))
        assertNull("失败移除不得写入撤销记录", undoRepository.pendingRecovery())
        assertEquals(
            "事务提交前已记录待移除 URI 的账本，失败回滚时由清理分支无害修剪",
            mapOf(item.uri to currentTime),
            removedStore.readRemovedAt(),
        )
        repository.cleanupExpiredRemovedAssociations(currentTime + UndoRepository.UNDO_TTL_MILLIS + 1L)
        assertTrue("仍在媒体库中的 URI 账本记录必须被修剪", removedStore.readRemovedAt().isEmpty())
        assertEquals("失败移除不得删除字幕关联", subtitle("one"), subtitleStore.get(item.uri))
    }

    @Test
    fun removal_ledger_is_recorded_before_commit_so_missing_side_effects_still_clean_expired_associations() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(folderId, "content://test/crash", "crash.mp4", "crash.mp4", "")
        subtitleStore.put(item.uri, subtitle("crash"))
        lyricsStore.put(item.uri, "content://lyrics/crash.lrc")
        val sideEffects = MediaRemovalSideEffects(
            thumbnailStore = null,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            removedMediaAssociationStore = removedStore,
            associationDispatcher = Dispatchers.Unconfined,
        )
        val delegate = MediaRemovalUndoDelegate(
            mediaItemDao = database.mediaItemDao(),
            resumeLedger = MediaResumeLedger(
                folderDao = database.importedFolderDao(),
                mediaItemDao = database.mediaItemDao(),
                tagDao = database.tagDao(),
                resumeStateDao = database.mediaResumeStateDao(),
            ),
            undoRepository = undoRepository,
            summaryStrings = summaryStrings,
            sideEffects = sideEffects,
        )

        val result = delegate.removeMediaByIdsReversible(listOf(item.id), nowMs = currentTime)

        assertEquals(1, result.removedCount)
        assertNull(database.mediaItemDao().getById(item.id))
        assertEquals(
            "事务提交前必须先记录移除 URI 账本，即使包装层副作用未执行",
            mapOf(item.uri to currentTime),
            removedStore.readRemovedAt(),
        )
        assertEquals("字幕关联原地保留", subtitle("crash"), subtitleStore.get(item.uri))
        assertEquals("content://lyrics/crash.lrc", lyricsStore.get(item.uri))

        repository.cleanupExpiredRemovedAssociations(currentTime + UndoRepository.UNDO_TTL_MILLIS)

        assertNull("超过撤销窗口后过期字幕关联被清理", subtitleStore.get(item.uri))
        assertNull("超过撤销窗口后过期歌词关联被清理", lyricsStore.get(item.uri))
        assertTrue(removedStore.readRemovedAt().isEmpty())
    }

    @Test
    fun delete_folder_rolls_back_ledger_items_and_folder_when_transaction_fails() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val item = insertItem(folderId, "content://test/delete", "one.mp4", "one.mp4", "")
        val failingRepository = createRepository(
            mediaItemDao = database.mediaItemDao(),
            folderDao = FailingFolderDeleteDao(database.importedFolderDao()),
        )

        val failure = runCatching { failingRepository.deleteFolder(folderId) }

        assertTrue(failure.isFailure)
        assertEquals(folderId, database.importedFolderDao().getById(folderId)?.id)
        assertEquals(item, database.mediaItemDao().getById(item.id))
        assertNull(
            "同一 Room 事务回滚后恢复账本不得残留",
            database.mediaResumeStateDao().getByPathKey("Movies/one.mp4"),
        )
    }

    @Test
    fun no_change_operations_short_circuit_without_undo_logs() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val unwatched = insertItem(folderId, "content://test/1", "one.mp4", "one.mp4", "")
        val watched = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "two.mp4",
                fileName = "two.mp4",
                relativePath = "two.mp4",
                positionMs = 60_000L,
                lastPlayedAt = 50L,
                isWatchedCompleted = true,
                uri = "content://test/2",
            ),
        )
        val unknown = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "three.mp4",
                fileName = "three.mp4",
                relativePath = "three.mp4",
                durationMs = 0L,
                uri = "content://test/3",
            ),
        )
        assertTrue(repository.mergeGroupIntoParentReversible("Empty").success)
        assertNull(undoRepository.pendingRecovery())

        assertEquals(MediaRemovalResult(requestedCount = 0, removedCount = 0), repository.removeMediaByIdsReversible(emptyList()))
        assertEquals(0, repository.removeMediaByIdsReversible(listOf(999L)).removedCount)
        assertNull(undoRepository.pendingRecovery())

        repository.resetWatchedBatchReversible(listOf(unwatched.id))
        repository.resetPlaybackProgressReversible(unwatched.id)
        repository.setWatchedBatchReversible(listOf(unknown.id))
        repository.setWatchedBatchReversible(listOf(watched.id))
        repository.markAsWatchedReversible(watched.id)
        repository.setHiddenBatchReversible(listOf(unwatched.id), hidden = false)
        repository.setHiddenReversible(unwatched.id, hidden = false)
        assertEquals(PlaybackProgressResult.DurationUnknown, repository.markAsWatchedReversible(unknown.id))
        assertEquals(PlaybackProgressResult.Success, repository.resetPlaybackProgressReversible(unwatched.id))
        assertNull("没有可撤销变化时不得写入撤销记录", undoRepository.pendingRecovery())
        assertEquals("没有可撤销变化时撤销日志表必须为空", 0, undoLogCount())
    }

    @Test
    fun legacy_public_methods_write_directly_without_undo_records() = runBlocking {
        val folderId = insertFolder("Movies", "Movies")
        val progressItem = insertItem(
            folderId,
            makeMediaItem(
                id = 0L,
                folderId = folderId,
                title = "one.mp4",
                fileName = "one.mp4",
                relativePath = "one.mp4",
                positionMs = 12_000L,
                lastPlayedAt = 500L,
                uri = "content://test/1",
            ),
        )
        val hiddenItem = insertItem(folderId, "content://test/2", "two.mp4", "two.mp4", "")

        assertTrue(repository.setHidden(hiddenItem.id, hidden = true))
        assertTrue(database.mediaItemDao().getById(hiddenItem.id)!!.isHidden)
        assertEquals(1, repository.setHiddenBatch(listOf(hiddenItem.id), hidden = false))
        assertFalse(database.mediaItemDao().getById(hiddenItem.id)!!.isHidden)

        assertEquals(PlaybackProgressResult.Success, repository.markAsWatched(progressItem.id))
        assertEquals(60_000L, database.mediaItemDao().getById(progressItem.id)!!.positionMs)
        assertEquals(PlaybackProgressResult.Success, repository.resetPlaybackProgress(progressItem.id))
        val resetProgress = database.mediaItemDao().getById(progressItem.id)!!
        assertEquals(0L, resetProgress.positionMs)
        assertNull(resetProgress.lastPlayedAt)

        assertEquals(1, repository.setWatchedBatch(listOf(progressItem.id)))
        assertEquals(60_000L, database.mediaItemDao().getById(progressItem.id)!!.positionMs)
        assertEquals(1, repository.resetWatchedBatch(listOf(progressItem.id)))
        assertEquals(0L, database.mediaItemDao().getById(progressItem.id)!!.positionMs)

        assertNull("旧公开方法不得产生待恢复撤销记录", undoRepository.pendingRecovery())
        assertEquals("旧公开方法不得写入撤销日志表", 0, undoLogCount())
    }

    @Test
    fun cancel_import_folders_returns_false_when_no_import_is_running() {
        assertFalse(repository.cancelImportFolders())
    }

    @Test
    fun android_summary_strings_resolve_string_and_plural_resources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val strings = AndroidUndoSummaryStrings(context)
        assertTrue(strings.string(R.string.folder_removal_none_found).isNotBlank())
        assertTrue(strings.plural(R.plurals.folder_removal_success_format, 2, 2).contains("2"))
        assertTrue(strings.plural(R.plurals.folder_undo_merge_success_format, 1, 1, 3, "Movies").contains("3"))
        val tagMergeSummary = String.format(
            java.util.Locale.getDefault(),
            strings.string(R.string.tag_undo_merge_success_format),
            "来源",
            "目标",
        )
        assertTrue(tagMergeSummary.contains("来源") && tagMergeSummary.contains("目标"))
        assertTrue(strings.plural(R.plurals.tag_undo_delete_success_format, 2, "动作", 2).contains("动作"))
    }

    private suspend fun insertFolder(name: String, sourcePath: String, importedAt: Long = 10L): Long = database.importedFolderDao().insert(
        ImportedFolderEntity(name = name, sourcePath = sourcePath, importedAt = importedAt),
    )

    private suspend fun insertItem(
        folderId: Long,
        uri: String,
        title: String,
        relativePath: String,
        parentPath: String,
    ): MediaItemEntity = insertItem(
        folderId,
        makeMediaItem(
            id = 0L,
            folderId = folderId,
            title = title,
            fileName = title,
            relativePath = relativePath,
            parentPath = parentPath,
            uri = uri,
        ),
    )

    private suspend fun insertItem(folderId: Long, item: MediaItemEntity): MediaItemEntity {
        val entity = item.copy(id = 0L, folderId = folderId)
        val id = database.mediaItemDao().insertAll(listOf(entity)).single()
        return entity.copy(id = id)
    }

    private fun subtitle(name: String): SubtitleAssociation = SubtitleAssociation(
        uri = "content://subtitles/$name.srt",
        mimeType = "application/x-subrip",
        language = "zh",
        label = "中文",
    )

    private fun undoLogCount(): Int = database.openHelper.readableDatabase
        .query(SimpleSQLiteQuery("SELECT COUNT(*) FROM undo_log"))
        .use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private class FakeSubtitleStore : SubtitleAssociationAccess {
        private val associations = mutableMapOf<String, SubtitleAssociation>()

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            associations[mediaUri] = association
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private class FakeLyricsStore : LyricsAssociationAccess {
        private val associations = mutableMapOf<String, String>()

        override fun get(mediaUri: String): String? = associations[mediaUri]

        override fun put(mediaUri: String, lyricsUri: String): Boolean {
            associations[mediaUri] = lyricsUri
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private class InMemoryRemovedAssociationStore : RemovedMediaAssociationAccess {
        private val entries = LinkedHashMap<String, Long>()

        override fun recordRemoved(mediaUris: Collection<String>, removedAtMs: Long): Boolean {
            mediaUris.filter { it.isNotBlank() }.distinct().forEach { uri -> entries[uri] = removedAtMs }
            return true
        }

        override fun readRemovedAt(): Map<String, Long> = entries.toMap()

        override fun removeRecorded(mediaUris: Collection<String>): Boolean {
            mediaUris.forEach { uri -> entries.remove(uri) }
            return true
        }
    }

    private class RecordingSummaryStrings : UndoSummaryStrings {
        override fun string(resId: Int): String = "s:$resId"

        override fun plural(resId: Int, quantity: Int, vararg args: Any): String = "p:$resId:$quantity:${args.joinToString(",")}"
    }

    private class FailingMoveMediaItemDao(
        private val delegate: MediaItemDao,
        private val failSuffix: String,
    ) : MediaItemDao by delegate {
        override suspend fun moveToFolder(id: Long, folderId: Long, relativePath: String, parentPath: String) {
            if (relativePath.endsWith(failSuffix)) {
                error("move boom")
            }
            delegate.moveToFolder(id, folderId, relativePath, parentPath)
        }
    }

    private class FailingDeleteMediaItemDao(
        private val delegate: MediaItemDao,
    ) : MediaItemDao by delegate {
        override suspend fun deleteByIds(ids: List<Long>): Int = error("delete boom")
    }

    private class FailingFolderDeleteDao(
        private val delegate: ImportedFolderDao,
    ) : ImportedFolderDao by delegate {
        override suspend fun deleteFolderRow(folderId: Long) {
            error("delete folder boom")
        }
    }

    private class ZeroAffectSetHiddenDao(
        private val delegate: MediaItemDao,
    ) : MediaItemDao by delegate {
        override suspend fun setHiddenBatch(ids: List<Long>, hidden: Boolean): Int = 0
    }

    private companion object {
        const val START_TIME: Long = 1_000_000L
    }
}
