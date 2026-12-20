/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaTagCrossRef、TagEntity、MediaType）与 data.undo（UndoRepository、UndoTable、UndoResult）
[OUTPUT]: 导出 UndoPreconditionTest（合并新建父文件夹在合并后有新增媒体时撤销失败且整体回滚可重试、移除新增媒体后重试撤销成功、父文件夹为空时正常删除父文件夹并撤销成功，3 个用例）
[POS]: test/data/undo 的撤销前校验 Robolectric 内存 Room 单测。锁定第二遍删除新增 imported_folders 行前的 media_items 计数校验只拦截合并后新增内容的目录，失败时事务整体回滚且 undo_log 保持未恢复。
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
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import kotlinx.coroutines.runBlocking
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
class UndoPreconditionTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: UndoRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UndoRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun undo_fails_and_rolls_back_when_merged_parent_has_new_media_items() = runBlocking {
        val merged = performMergeIntoNewParent()
        val newItem = database.insertItem(merged.parentId, "content://test/new", "合并后新增")
        val newTagId = database.tagDao().insertTag(TagEntity(name = "新标签", createdAt = 5L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(newItem.id, newTagId)))

        val result = repository.undo(merged.logId)

        assertTrue(result is UndoResult.Failed)
        assertEquals(
            UndoRepository.FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY,
            (result as UndoResult.Failed).reason,
        )
        assertEquals(newItem, database.mediaItemDao().getById(newItem.id))
        assertEquals(
            listOf(MediaTagPair(newItem.id, newTagId)),
            database.tagDao().getCrossRefsForMedia(listOf(newItem.id)),
        )
        assertEquals(setOf("A"), database.importedFolderDao().getAll().map { it.sourcePath }.toSet())
        assertEquals(merged.parentId, database.mediaItemDao().getById(merged.itemB.id)?.folderId)
        assertEquals(merged.parentId, database.mediaItemDao().getById(merged.itemC.id)?.folderId)
        assertNull(database.importedFolderDao().getById(merged.folderBId))
        assertNull(database.importedFolderDao().getById(merged.folderCId))
        assertEquals(false, database.undoLogDao().getById(merged.logId)?.restored)
        assertEquals(merged.logId, repository.pendingRecovery()?.id)

        val retried = repository.undo(merged.logId)

        assertTrue(retried is UndoResult.Failed)
        assertEquals(newItem, database.mediaItemDao().getById(newItem.id))
        assertEquals(merged.parentId, database.mediaItemDao().getById(merged.itemB.id)?.folderId)
    }

    @Test
    fun undo_succeeds_on_retry_after_new_media_is_removed() = runBlocking {
        val merged = performMergeIntoNewParent()
        val newItem = database.insertItem(merged.parentId, "content://test/new", "合并后新增")
        assertTrue(repository.undo(merged.logId) is UndoResult.Failed)

        database.mediaItemDao().deleteByIds(listOf(newItem.id))

        assertEquals(UndoResult.Restored, repository.undo(merged.logId))
        assertEquals(true, database.undoLogDao().getById(merged.logId)?.restored)
        assertNull(database.importedFolderDao().getById(merged.parentId))
        assertEquals(
            setOf("A/B", "A/C"),
            database.importedFolderDao().getAll().map { it.sourcePath }.toSet(),
        )
        assertEquals(merged.itemB, database.mediaItemDao().getById(merged.itemB.id))
        assertEquals(merged.itemC, database.mediaItemDao().getById(merged.itemC.id))
        assertEquals(
            merged.beforeRefs,
            database.tagDao().getCrossRefsForMedia(listOf(merged.itemB.id, merged.itemC.id)).toSet(),
        )
    }

    @Test
    fun undo_deletes_new_parent_folder_and_succeeds_when_folder_is_empty() = runBlocking {
        val merged = performMergeIntoNewParent()

        assertEquals(UndoResult.Restored, repository.undo(merged.logId))

        assertNull(database.importedFolderDao().getById(merged.parentId))
        assertEquals(
            setOf("A/B", "A/C"),
            database.importedFolderDao().getAll().map { it.sourcePath }.toSet(),
        )
        assertEquals(merged.itemB, database.mediaItemDao().getById(merged.itemB.id))
        assertEquals(merged.itemC, database.mediaItemDao().getById(merged.itemC.id))
        assertEquals(
            merged.beforeRefs,
            database.tagDao().getCrossRefsForMedia(listOf(merged.itemB.id, merged.itemC.id)).toSet(),
        )
        assertEquals(true, database.undoLogDao().getById(merged.logId)?.restored)
    }

    /** 按 MediaFolderOrganizationDelegate 的事务形态执行一次可逆合并到新建父文件夹。 */
    private suspend fun performMergeIntoNewParent(): MergeFixture {
        val folderBId = database.insertFolder("B", "A/B")
        val folderCId = database.insertFolder("C", "A/C")
        val itemB = database.insertItem(folderBId, "content://test/b", "B 视频")
        val itemC = database.insertItem(folderCId, "content://test/c", "C 视频")
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(itemB.id, tagId), MediaTagCrossRef(itemC.id, tagId)),
        )
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(itemB.id, itemC.id)).toSet()
        var parentId = 0L
        repository.perform(summary = "合并文件夹", action = "merge_folder") {
            captureDeleted(UndoTable.IMPORTED_FOLDERS, "id IN (?, ?)", listOf(folderBId, folderCId))
            captureUpdated(UndoTable.MEDIA_ITEMS, listOf(itemB.id, itemC.id))
            parentId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "A", sourcePath = "A", importedAt = 20L),
            )
            noteInserted(UndoTable.IMPORTED_FOLDERS, parentId)
            captureDeleted(UndoTable.MEDIA_TAGS, "mediaId IN (?, ?)", listOf(itemB.id, itemC.id))
            database.mediaItemDao().moveToFolder(itemB.id, parentId, "B/B 视频.mp4", "")
            database.mediaItemDao().moveToFolder(itemC.id, parentId, "C/C 视频.mp4", "")
            database.importedFolderDao().deleteFolderRow(folderBId)
            database.importedFolderDao().deleteFolderRow(folderCId)
        }
        val logId = requireNotNull(repository.pendingRecovery()).id
        assertNotNull(database.importedFolderDao().getById(parentId))
        return MergeFixture(
            folderBId = folderBId,
            folderCId = folderCId,
            itemB = itemB,
            itemC = itemC,
            parentId = parentId,
            logId = logId,
            beforeRefs = beforeRefs,
        )
    }

    private data class MergeFixture(
        val folderBId: Long,
        val folderCId: Long,
        val itemB: MediaItemEntity,
        val itemC: MediaItemEntity,
        val parentId: Long,
        val logId: Long,
        val beforeRefs: Set<MediaTagPair>,
    )
}

private suspend fun MediaLibraryDatabase.insertFolder(name: String, sourcePath: String): Long = importedFolderDao().insert(ImportedFolderEntity(name = name, sourcePath = sourcePath, importedAt = 10L))

private suspend fun MediaLibraryDatabase.insertItem(folderId: Long, uri: String, title: String): MediaItemEntity {
    val entity = sampleItem(folderId, uri, title)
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
