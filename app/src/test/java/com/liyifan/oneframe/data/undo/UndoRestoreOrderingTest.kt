/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaTagCrossRef、TagEntity、MediaType）与 data.undo（UndoRepository、UndoTable、UndoResult）
[OUTPUT]: 导出 UndoRestoreOrderingTest（合并到未导入新父级后撤销标签关联一条不少、新建父文件夹与新增子行再加被删旧行的混合撤销，2 个用例）
[POS]: test/data/undo 的撤销恢复顺序 Robolectric 内存 Room 单测。锁定两遍恢复顺序在新建父文件夹与条目迁移/新增/删除混合场景下不因外键级联丢失标签关联。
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UndoRestoreOrderingTest {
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
    fun undo_merge_into_unimported_parent_keeps_tag_associations() = runBlocking {
        val folderBId = database.insertFolder("B", "A/B")
        val folderCId = database.insertFolder("C", "A/C")
        val itemB = database.insertItem(folderBId, "content://test/b", "B 视频")
        val itemC = database.insertItem(folderCId, "content://test/c", "C 视频")
        val tagB1 = database.tagDao().insertTag(TagEntity(name = "标签B1", createdAt = 1L))
        val tagB2 = database.tagDao().insertTag(TagEntity(name = "标签B2", createdAt = 2L))
        val tagC = database.tagDao().insertTag(TagEntity(name = "标签C", createdAt = 3L))
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(itemB.id, tagB1),
                MediaTagCrossRef(itemB.id, tagB2),
                MediaTagCrossRef(itemC.id, tagC),
            ),
        )
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(itemB.id, itemC.id)).toSet()

        repository.perform(summary = "合并文件夹", action = "merge_folder") {
            captureDeleted(UndoTable.IMPORTED_FOLDERS, "id IN (?, ?)", listOf(folderBId, folderCId))
            val parentId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "A", sourcePath = "A", importedAt = 20L),
            )
            noteInserted(UndoTable.IMPORTED_FOLDERS, parentId)
            captureUpdated(UndoTable.MEDIA_ITEMS, listOf(itemB.id, itemC.id))
            database.mediaItemDao().moveToFolder(itemB.id, parentId, "B/B 视频.mp4", "")
            database.mediaItemDao().moveToFolder(itemC.id, parentId, "C/C 视频.mp4", "")
            database.importedFolderDao().deleteFolderRow(folderBId)
            database.importedFolderDao().deleteFolderRow(folderCId)
        }
        assertEquals(setOf("A"), database.importedFolderDao().getAll().map { it.sourcePath }.toSet())
        assertEquals(2, database.mediaItemDao().getAll().size)

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(setOf("A/B", "A/C"), database.importedFolderDao().getAll().map { it.sourcePath }.toSet())
        assertEquals(folderBId, database.mediaItemDao().getById(itemB.id)?.folderId)
        assertEquals(folderCId, database.mediaItemDao().getById(itemC.id)?.folderId)
        assertEquals(beforeRefs, database.tagDao().getCrossRefsForMedia(listOf(itemB.id, itemC.id)).toSet())
        assertEquals(3, beforeRefs.size)
    }

    @Test
    fun undo_restores_deleted_rows_when_new_parent_and_new_child_rows_are_inserted() = runBlocking {
        val oldFolderId = database.insertFolder("旧文件夹", "Movies/Old")
        val oldItem = database.insertItem(oldFolderId, "content://test/old", "旧条目")
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(oldItem.id, tagId)))

        repository.perform(summary = "整理媒体库", action = "organize") {
            captureDeleted(UndoTable.MEDIA_TAGS, "mediaId = ?", listOf(oldItem.id))
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(oldItem.id))
            database.mediaItemDao().deleteByIds(listOf(oldItem.id))
            val newFolderId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "新文件夹", sourcePath = "Movies/New", importedAt = 20L),
            )
            val newItemId = database.mediaItemDao().insertAll(
                listOf(sampleItem(newFolderId, "content://test/new", "新条目")),
            ).single()
            noteInserted(UndoTable.IMPORTED_FOLDERS, newFolderId)
            noteInserted(UndoTable.MEDIA_ITEMS, newItemId)
        }
        assertNull(database.mediaItemDao().getById(oldItem.id))
        assertEquals(
            setOf("Movies/Old", "Movies/New"),
            database.importedFolderDao().getAll().map { it.sourcePath }.toSet(),
        )

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(listOf("Movies/Old"), database.importedFolderDao().getAll().map { it.sourcePath })
        assertEquals(oldItem, database.mediaItemDao().getById(oldItem.id))
        assertEquals(1, database.mediaItemDao().getAll().size)
        assertEquals(
            listOf(MediaTagPair(oldItem.id, tagId)),
            database.tagDao().getCrossRefsForMedia(listOf(oldItem.id)),
        )
    }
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
