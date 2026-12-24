/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking；依赖主源码 data（AndroidUndoSummaryStrings、ImportedFolderEntity、MediaLibraryDatabase、MediaTagCrossRef、MediaTagRepository、MediaType、TagEntity）与 data.undo（UndoRepository、UndoResult、UndoTable）
[OUTPUT]: 导出 TagsUndoRestartTest（删除标签后新建 UndoRepository 实例模拟进程重启仍可撤销并恢复标签行与全部媒体关联，1 个用例）
[POS]: test/ui/tags 的标签删除撤销持久化集成测试。锁定标签删除写入 Room undo_log 后，进程重启（重建 UndoRepository）仍能找回待撤销记录并完整恢复关联。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.AndroidUndoSummaryStrings
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.MediaTagRepository
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.MediaType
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
class TagsUndoRestartTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun delete_tag_undo_after_process_restart_restores_tag_and_associations() = runBlocking {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 10L),
        )
        val itemIds = listOf("content://test/1", "content://test/2").mapIndexed { index, uri ->
            database.mediaItemDao().insertAll(
                listOf(
                    makeMediaItem(
                        id = 0L,
                        folderId = folderId,
                        title = "item$index.mp4",
                        fileName = "item$index.mp4",
                        relativePath = "item$index.mp4",
                        mediaType = MediaType.VIDEO,
                        uri = uri,
                    ),
                ),
            ).single()
        }
        val tagId = database.tagDao().insertTag(TagEntity(name = "纪录片", createdAt = 1L))
        val keeperId = database.tagDao().insertTag(TagEntity(name = "保留", createdAt = 2L))
        database.tagDao().insertCrossRefs(
            itemIds.map { mediaId -> MediaTagCrossRef(mediaId = mediaId, tagId = tagId) } +
                MediaTagCrossRef(mediaId = itemIds.first(), tagId = keeperId),
        )
        val tagBefore = database.tagDao().getById(tagId)
        val refsBefore = database.tagDao().getCrossRefsForMedia(itemIds).toSet()
        val summaryStrings = AndroidUndoSummaryStrings(context)
        val beforeRestartRepository = MediaTagRepository(
            tagDao = database.tagDao(),
            undoRepository = UndoRepository(database),
            undoSummaryStrings = summaryStrings,
        )

        assertTrue(beforeRestartRepository.deleteTagReversible(tagId))
        assertNull(database.tagDao().getById(tagId))

        // 模拟进程重启：新 UndoRepository 实例共享持久化数据库，内存中无任何撤销状态。
        val afterRestartUndo = UndoRepository(database)
        val offer = requireNotNull(afterRestartUndo.pendingRecovery())
        assertEquals(MediaTagRepository.ACTION_DELETE_TAG, database.undoLogDao().getById(offer.id)?.action)
        assertEquals(UndoResult.Restored, afterRestartUndo.undo(offer.id))

        assertEquals("重启后撤销仍恢复同一标签行", tagBefore, database.tagDao().getById(tagId))
        assertEquals("重启后撤销仍恢复全部媒体关联", refsBefore, database.tagDao().getCrossRefsForMedia(itemIds).toSet())
        assertEquals(1, database.tagDao().getCrossRefsForMedia(listOf(itemIds.first())).count { it.tagId == keeperId })
        assertNull("撤销完成后不再有待恢复记录", afterRestartUndo.pendingRecovery())
    }
}
