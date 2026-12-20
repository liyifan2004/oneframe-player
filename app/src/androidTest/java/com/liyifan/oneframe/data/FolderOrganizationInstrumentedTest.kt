/*
[INPUT]: 依赖 AndroidJUnit4、ApplicationProvider、Room.inMemoryDatabaseBuilder；依赖 data（MediaLibraryDatabase、MediaRepository、ImportedFolderEntity、MediaItemEntity、TagEntity、MediaTagCrossRef）、domain（MediaCandidate、PlannedImportFolder、PlannedImportItem、MediaType）与 kotlinx.coroutines.runBlocking
[OUTPUT]: 导出 FolderOrganizationInstrumentedTest（合并到父级、按子文件夹展开、删除后重新导入继承进度/收藏/标签三组仪器测试）
[POS]: androidTest 数据层的文件夹整理与移除恢复账本回归测试。使用真实 Room 内存库与 MediaRepository。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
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

@RunWith(AndroidJUnit4::class)
class FolderOrganizationInstrumentedTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: MediaRepository
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = scope,
            tagDao = database.tagDao(),
            resumeStateDao = database.mediaResumeStateDao(),
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun merge_group_into_parent_moves_items_and_removes_children() = runBlocking {
        val a = insertFolder("Movies/A", "A")
        val b = insertFolder("Movies/B", "B")
        insertItem(a, "content://m/a1", "a1.mp4", "Season1/a1.mp4")
        insertItem(b, "content://m/b1", "b1.mp4", "b1.mp4")

        val result = repository.mergeGroupIntoParentReversible("Movies")
        assertTrue(result.success)
        assertEquals(2, result.foldersChanged)
        assertEquals(2, result.itemsMoved)
        assertEquals("Movies", result.targetName)

        val folders = database.importedFolderDao().getAll()
        assertEquals(listOf("Movies"), folders.map { it.sourcePath })
        val items = database.mediaItemDao().getAll()
        assertEquals(2, items.size)
        val aItem = items.first { it.uri == "content://m/a1" }
        val bItem = items.first { it.uri == "content://m/b1" }
        assertEquals("A/Season1/a1.mp4", aItem.relativePath)
        assertEquals("A/Season1", aItem.parentPath)
        assertEquals("B/b1.mp4", bItem.relativePath)
        assertEquals("B", bItem.parentPath)
    }

    @Test
    fun expand_folder_into_children_splits_subfolders_and_keeps_root_items() = runBlocking {
        val folder = insertFolder("Movies", "Movies")
        insertItem(folder, "content://m/a1", "a1.mp4", "A/01.mp4")
        insertItem(folder, "content://m/b1", "b1.mp4", "B/deep/02.mp4")
        insertItem(folder, "content://m/root", "root.mp4", "root.mp4")

        val result = repository.expandFolderIntoChildren(folder)
        assertTrue(result.success)
        assertEquals(2, result.foldersChanged)
        assertEquals(2, result.itemsMoved)

        val folders = database.importedFolderDao().getAll()
        assertEquals(setOf("Movies", "Movies/A", "Movies/B"), folders.map { it.sourcePath }.toSet())
        val items = database.mediaItemDao().getAll()
        val aItem = items.first { it.uri == "content://m/a1" }
        assertEquals("01.mp4", aItem.relativePath)
        assertEquals("", aItem.parentPath)
        val bItem = items.first { it.uri == "content://m/b1" }
        assertEquals("deep/02.mp4", bItem.relativePath)
        assertEquals("deep", bItem.parentPath)
        val rootItem = items.first { it.uri == "content://m/root" }
        assertEquals(folder, rootItem.folderId)
    }

    @Test
    fun delete_then_reimport_restores_progress_favorite_and_tags_by_path() = runBlocking {
        val plan = PlannedImportFolder(
            sourcePath = "Movies/A",
            name = "A",
            items = listOf(
                plannedItem("01.mp4", "content://m/01"),
            ),
        )
        repository.importFolders(listOf(plan))
        val folder = database.importedFolderDao().getBySourcePath("Movies/A")
        assertNotNull(folder)
        val original = database.mediaItemDao().getByFolder(folder!!.id).single()
        repository.saveProgress(original.id, 42_000L, nowMs = 1234L)
        repository.setFavorite(original.id, true)
        val tagId = database.tagDao().insertTag(TagEntity(name = "收藏夹", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(original.id, tagId)))

        repository.deleteFolder(folder.id)
        assertNull(database.importedFolderDao().getBySourcePath("Movies/A"))
        assertTrue(database.mediaItemDao().getAll().isEmpty())

        repository.importFolders(listOf(plan))
        val restored = database.mediaItemDao().getAll().single()
        assertEquals(42_000L, restored.positionMs)
        assertEquals(1234L, restored.lastPlayedAt)
        assertTrue(restored.isFavorite)
        assertFalse(restored.isHidden)
        val restoredTagId = database.tagDao().getByName("收藏夹")?.id
        assertEquals(tagId, restoredTagId)
        val refs = database.tagDao().getCrossRefsForMedia(listOf(restored.id))
        assertEquals(listOf(MediaTagPair(mediaId = restored.id, tagId = tagId)), refs)
    }

    private suspend fun insertFolder(sourcePath: String, name: String): Long = database.importedFolderDao().insert(
        ImportedFolderEntity(name = name, sourcePath = sourcePath, importedAt = 1L),
    )

    private suspend fun insertItem(
        folderId: Long,
        uri: String,
        fileName: String,
        relativePath: String,
    ) {
        val parent = relativePath.substringBeforeLast('/', "")
        database.mediaItemDao().insertAll(
            listOf(
                MediaItemEntity(
                    folderId = folderId,
                    uri = uri,
                    title = fileName,
                    fileName = fileName,
                    mediaType = MediaType.VIDEO,
                    durationMs = 60_000L,
                    sizeBytes = 1024L,
                    relativePath = relativePath,
                    parentPath = parent,
                    addedAt = 1L,
                ),
            ),
        )
    }

    private fun plannedItem(fileName: String, uri: String): PlannedImportItem {
        val candidate = MediaCandidate(
            uri = uri,
            fileName = fileName,
            title = fileName,
            directoryPath = "Movies/A",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1024L,
            dateModifiedMs = 1L,
        )
        return PlannedImportItem(
            candidate = candidate,
            relativePath = fileName,
            parentPath = "",
            fileName = fileName,
        )
    }
}
