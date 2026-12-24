/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（Dispatchers、CoroutineScope、SupervisorJob、cancel、runBlocking）；依赖主源码 data（AndroidUndoSummaryStrings、ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaRepository）与 data.undo（UndoRepository、UndoResult）
[OUTPUT]: 导出 HiddenUndoRestartTest（全部恢复写库后新建 UndoRepository 实例模拟进程重启仍可撤销并恢复原隐藏状态，1 个用例）
[POS]: test/ui/hidden 的隐藏状态撤销持久化集成测试。锁定隐藏页全部恢复经 setHiddenBatchReversible 写入 Room undo_log 后，进程重启（重建 UndoRepository）仍能撤销回原隐藏状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.AndroidUndoSummaryStrings
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
class HiddenUndoRestartTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var context: Context
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun unhide_all_undo_after_process_restart_restores_hidden_state() = runBlocking {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 10L),
        )
        val items: List<MediaItemEntity> = listOf("content://test/1", "content://test/2").mapIndexed { index, uri ->
            val id = database.mediaItemDao().insertAll(
                listOf(
                    makeMediaItem(
                        id = 0L,
                        folderId = folderId,
                        title = "hidden$index.mp4",
                        fileName = "hidden$index.mp4",
                        relativePath = "hidden$index.mp4",
                        mediaType = MediaType.VIDEO,
                        uri = uri,
                        isHidden = true,
                    ),
                ),
            ).single()
            requireNotNull(database.mediaItemDao().getById(id))
        }
        val repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = scope,
            tagDao = database.tagDao(),
            resumeStateDao = database.mediaResumeStateDao(),
            undoRepository = UndoRepository(database),
            undoSummaryStrings = AndroidUndoSummaryStrings(context),
        )

        assertEquals(2, repository.setHiddenBatchReversible(items.map { it.id }, hidden = false))
        assertTrue(items.all { item -> !database.mediaItemDao().getById(item.id)!!.isHidden })

        // 模拟进程重启：新 UndoRepository 实例共享持久化数据库，内存中无任何撤销状态。
        val afterRestartUndo = UndoRepository(database)
        val offer = requireNotNull(afterRestartUndo.pendingRecovery())
        assertEquals("unhide_media_batch", database.undoLogDao().getById(offer.id)?.action)
        assertEquals(UndoResult.Restored, afterRestartUndo.undo(offer.id))

        assertTrue(
            "重启后撤销全部恢复仍恢复原隐藏状态",
            items.all { item -> database.mediaItemDao().getById(item.id)!!.isHidden },
        )
        assertNull("撤销完成后不再有待恢复记录", afterRestartUndo.pendingRecovery())
    }
}
