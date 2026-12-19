/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（runBlocking、launch、CoroutineStart、yield）、主源码 data（MediaLibraryDatabase、ImportedFolderEntity、MediaItemEntity、MediaTagCrossRef、TagEntity、MediaType）与 data.undo（UndoRepository、UndoScope、UndoTable、UndoLogEntity、UndoOffer、UndoResult）
[OUTPUT]: 导出 UndoRepositoryTest（删除前像逐行恢复、更新前像恢复且不触发外键级联、新增行删除与删除行恢复按外键序、perform 中途失败整体回滚、幂等与 NotFound、24 小时过期与 cleanupExpired、pendingRecovery 最近一条与 offers 发射、损坏载荷返回 Failed，8 个用例）
[POS]: test/data/undo 的撤销仓库 Robolectric 内存 Room 单测。用真实 Room 事务与 DAO 验证跨表快照捕获、单事务原子性、外键顺序恢复与过期语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.MediaType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UndoRepositoryTest {
    private var currentTime: Long = START_TIME
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: UndoRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UndoRepository(database, now = { currentTime })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun perform_captures_deleted_rows_and_undo_restores_them_identically() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val first = database.insertItem(folderId, "content://test/1", "第一项", positionMs = 1_200L, lastPlayedAt = 200L)
        val second = database.insertItem(folderId, "content://test/2", "第二项")
        val tagId = database.tagDao().insertTag(TagEntity(name = "收藏标签", createdAt = 10L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(first.id, tagId), MediaTagCrossRef(second.id, tagId)),
        )
        val beforeItems = database.mediaItemDao().getAll().sortedBy { it.id }
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(first.id, second.id)).toSet()

        repository.perform(summary = "已移除 2 项", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_TAGS, "mediaId IN (?, ?)", listOf(first.id, second.id))
            captureDeleted(UndoTable.MEDIA_ITEMS, "id IN (?, ?)", listOf(first.id, second.id))
            assertEquals(2, database.mediaItemDao().deleteByIds(listOf(first.id, second.id)))
        }

        assertTrue(database.mediaItemDao().getAll().isEmpty())
        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals("已移除 2 项", offer.summary)

        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(beforeItems, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(
            beforeRefs,
            database.tagDao().getCrossRefsForMedia(listOf(first.id, second.id)).toSet(),
        )
        assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
    }

    @Test
    fun undo_restores_updated_rows_without_cascading_child_rows() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项", positionMs = 1_200L, lastPlayedAt = 200L)
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 10L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        val beforeFolder = database.importedFolderDao().getById(folderId)
        val beforeItem = database.mediaItemDao().getById(item.id)
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(item.id))

        repository.perform(summary = "已重置进度", action = "reset_progress") {
            captureUpdated(UndoTable.MEDIA_ITEMS, listOf(item.id))
            captureUpdated(UndoTable.IMPORTED_FOLDERS, listOf(folderId))
            assertEquals(1, database.mediaItemDao().resetPlaybackProgress(item.id))
            database.importedFolderDao().updateName(folderId, "改名后的文件夹")
        }
        assertEquals(0L, database.mediaItemDao().getById(item.id)?.positionMs)
        assertNull(database.mediaItemDao().getById(item.id)?.lastPlayedAt)
        assertEquals("改名后的文件夹", database.importedFolderDao().getById(folderId)?.name)

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(beforeItem, database.mediaItemDao().getById(item.id))
        assertEquals(beforeFolder, database.importedFolderDao().getById(folderId))
        assertEquals(beforeRefs, database.tagDao().getCrossRefsForMedia(listOf(item.id)))
        assertEquals(1, database.mediaItemDao().getAll().size)
    }

    @Test
    fun undo_deletes_inserted_rows_and_restores_deleted_rows_in_foreign_key_order() = runBlocking {
        val oldFolderId = database.insertFolder("旧文件夹", "Movies/Old")
        database.insertItem(oldFolderId, "content://test/old", "旧条目", positionMs = 500L, lastPlayedAt = 50L)
        val beforeItems = database.mediaItemDao().getAll()

        repository.perform(summary = "合并文件夹", action = "merge_folder") {
            captureDeleted(UndoTable.IMPORTED_FOLDERS, "id = ?", listOf(oldFolderId))
            captureDeleted(UndoTable.MEDIA_ITEMS, "folderId = ?", listOf(oldFolderId))
            database.importedFolderDao().deleteFolderWithItems(oldFolderId)
            val newFolderId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "新文件夹", sourcePath = "Movies/New", importedAt = 20L),
            )
            val newItemId = database.mediaItemDao().insertAll(
                listOf(sampleItem(newFolderId, "content://test/new", "新条目")),
            ).single()
            noteInserted(UndoTable.IMPORTED_FOLDERS, newFolderId)
            noteInserted(UndoTable.MEDIA_ITEMS, newItemId)
        }
        assertEquals(listOf("新文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertEquals(listOf("新条目"), database.mediaItemDao().getAll().map { it.title })

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(listOf("旧文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertEquals(beforeItems, database.mediaItemDao().getAll())
    }

    @Test
    fun perform_rolls_back_business_changes_and_log_when_block_throws() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val offers = mutableListOf<UndoOffer>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.offers.collect { offer -> offers += offer }
        }
        val failure = runCatching {
            repository.perform(summary = "失败清理", action = "clear_history") {
                captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
                database.mediaItemDao().deleteByIds(listOf(item.id))
                database.importedFolderDao().insert(
                    ImportedFolderEntity(name = "半迁移", sourcePath = "Movies/Half", importedAt = 30L),
                )
                error("业务失败")
            }
        }
        collector.cancel()

        assertTrue(failure.isFailure)
        assertEquals("业务失败", failure.exceptionOrNull()?.message)
        assertEquals(listOf(item), database.mediaItemDao().getAll())
        assertEquals(listOf("测试文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertNull(repository.pendingRecovery())
        assertTrue(offers.isEmpty())
    }

    @Test
    fun undo_is_idempotent_and_reports_not_found_and_already_restored() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val logId = requireNotNull(database.undoLogDao().getLatestPending(currentTime)).id

        assertEquals(UndoResult.Restored, repository.undo(logId))
        assertEquals(UndoResult.AlreadyRestored, repository.undo(logId))
        assertEquals(UndoResult.NotFound, repository.undo(logId + 100L))
        assertEquals(listOf(item), database.mediaItemDao().getAll())
    }

    @Test
    fun undo_reports_expired_after_24_hours_and_cleanup_removes_only_expired_logs() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val firstLog = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        assertEquals(START_TIME + UndoRepository.UNDO_TTL_MILLIS, firstLog.expiresAt)

        currentTime += UndoRepository.UNDO_TTL_MILLIS
        assertNull(repository.pendingRecovery())
        assertEquals(UndoResult.Expired, repository.undo(firstLog.id))

        repository.perform(summary = "第二次", action = "second") { }
        val secondOffer = requireNotNull(repository.pendingRecovery())
        repository.cleanupExpired()

        assertEquals(UndoResult.NotFound, repository.undo(firstLog.id))
        assertEquals(secondOffer, repository.pendingRecovery())
    }

    @Test
    fun pending_recovery_returns_latest_and_offers_emit_after_successful_perform() = runBlocking {
        val offers = mutableListOf<UndoOffer>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.offers.collect { offer -> offers += offer }
        }
        repository.perform(summary = "第一次", action = "first") { }
        yield()
        val firstOffer = requireNotNull(offers.lastOrNull())
        assertEquals("第一次", firstOffer.summary)

        currentTime += SECOND_OFFSET_MILLIS
        repository.perform(summary = "第二次", action = "second") { }
        yield()

        assertEquals(2, offers.size)
        val secondOffer = requireNotNull(repository.pendingRecovery())
        assertEquals("第二次", secondOffer.summary)
        assertEquals(offers[1].id, secondOffer.id)
        assertEquals(UndoResult.Restored, repository.undo(secondOffer.id))
        val firstPending = requireNotNull(repository.pendingRecovery())
        assertEquals(firstOffer.id, firstPending.id)
        assertEquals(UndoResult.Restored, repository.undo(firstPending.id))
        assertNull(repository.pendingRecovery())
        collector.cancel()
    }

    @Test
    fun undo_returns_failed_for_corrupt_payload_and_keeps_row_unrestored() = runBlocking {
        val logId = database.undoLogDao().insert(
            UndoLogEntity(
                createdAt = currentTime,
                expiresAt = currentTime + UndoRepository.UNDO_TTL_MILLIS,
                action = "broken",
                summary = "损坏的撤销",
                payloadJson = "{not-valid",
            ),
        )

        val result = repository.undo(logId)

        assertTrue(result is UndoResult.Failed)
        assertNotNull((result as UndoResult.Failed).reason)
        assertEquals(false, database.undoLogDao().getById(logId)?.restored)
    }

    private companion object {
        const val START_TIME = 1_000_000L
        const val SECOND_OFFSET_MILLIS = 1_000L
    }
}

private suspend fun MediaLibraryDatabase.insertFolder(name: String, sourcePath: String): Long = importedFolderDao().insert(ImportedFolderEntity(name = name, sourcePath = sourcePath, importedAt = 10L))

private suspend fun MediaLibraryDatabase.insertItem(
    folderId: Long,
    uri: String,
    title: String,
    positionMs: Long = 0L,
    lastPlayedAt: Long? = null,
): MediaItemEntity {
    val entity = sampleItem(folderId, uri, title).copy(
        positionMs = positionMs,
        lastPlayedAt = lastPlayedAt,
    )
    val id = mediaItemDao().insertAll(listOf(entity)).single()
    return entity.copy(id = id)
}

private fun sampleItem(folderId: Long, uri: String, title: String): MediaItemEntity = MediaItemEntity(
    folderId = folderId,
    uri = uri,
    title = title,
    fileName = "$title.mp4",
    mediaType = MediaType.VIDEO,
    durationMs = 60_000L,
    sizeBytes = 1_024L,
    relativePath = "$title.mp4",
    parentPath = "",
    addedAt = 100L,
)
