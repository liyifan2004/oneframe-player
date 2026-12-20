/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineScope、Dispatchers.Default、ExperimentalCoroutinesApi、SupervisorJob、delay、runBlocking、withContext、withTimeout）、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher、advanceUntilIdle、runCurrent、runTest）、主源码 data（ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaRepository、SubtitleAssociationAccess、LyricsAssociationAccess、TagEntity、MediaTagCrossRef）、data.undo（UndoRepository、UndoResult、UndoSnapshotKind）、domain（ImportedFolderOrganizationPolicy、MediaType、SubtitleAssociation）、ui.home.HomeViewModel 与 testing（MainDispatcherRule、cancelAndJoinScope、cancelViewModelScopeAndJoin）
[OUTPUT]: 导出 HomeFolderRestoreTest（HomeViewModel 移除文件夹经撤销仓库持久化摘要与跨进程恢复、外挂关联写回部分失败返回部分恢复并可只重试部分快照、路径冲突撤销失败整体回滚保留撤销记录，3 个用例）
[POS]: test/ui/home 的文件夹移除持久撤销 Robolectric 内存 Room 单测。移除走 deleteFolderReversible 写撤销日志与 IMPORTED_FOLDER_ASSOCIATIONS 部分快照，覆盖重启后撤销恢复目录/条目/标签/外挂关联、部分失败只重试关联以及冲突回滚；夹具结束先 cancelViewModelScopeAndJoin() 再 cancelAndJoinScope() 并关闭数据库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AndroidUndoSummaryStrings
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationAccess
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.SubtitleAssociationAccess
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class HomeFolderRestoreTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var repository: MediaRepository
    private lateinit var repositoryScope: CoroutineScope
    private lateinit var subtitleStore: FakeSubtitleStore
    private lateinit var lyricsStore: FakeLyricsStore

    private class FakeSubtitleStore : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = mutableMapOf()
        var failPut: Boolean = false

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            if (failPut) return false
            associations[mediaUri] = association
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private class FakeLyricsStore : LyricsAssociationAccess {
        val associations: MutableMap<String, String> = mutableMapOf()
        var failPut: Boolean = false

        override fun get(mediaUri: String): String? = associations[mediaUri]

        override fun put(mediaUri: String, lyricsUri: String): Boolean {
            if (failPut) return false
            associations[mediaUri] = lyricsUri
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private data class SeededFolder(
        val folderId: Long,
        val firstItemId: Long,
        val secondItemId: Long,
        val tagId: Long,
        val subtitle: SubtitleAssociation,
        val lyricsUri: String,
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        val testDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler)
        repositoryScope = CoroutineScope(SupervisorJob() + testDispatcher)
        subtitleStore = FakeSubtitleStore()
        lyricsStore = FakeLyricsStore()
        repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = repositoryScope,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            tagDao = database.tagDao(),
            resumeStateDao = database.mediaResumeStateDao(),
            associationDispatcher = testDispatcher,
            undoRepository = undoRepository,
            undoSummaryStrings = AndroidUndoSummaryStrings(context),
        )
        undoRepository.registerPartialSnapshotRestorer(UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS) { payload ->
            repository.restoreImportedFolderAssociationsSnapshot(payload)
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedFolder(): SeededFolder {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Show", sourcePath = "Show", importedAt = 1L),
        )
        val first = insertItem(folderId, "content://media/1", "Episode 1") {
            copy(positionMs = 10_000L, lastPlayedAt = 200L, isFavorite = true)
        }
        val second = insertItem(folderId, "content://media/2", "Episode 2") {
            copy(isHidden = true)
        }
        val tagId = database.tagDao().insertTag(TagEntity(name = "Fav", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(mediaId = first.id, tagId = tagId)),
        )
        val subtitle = SubtitleAssociation(
            uri = "content://subs/1.srt",
            mimeType = "application/x-subrip",
            language = "zh",
            label = "中文",
        )
        val lyricsUri = "content://lyrics/1.lrc"
        subtitleStore.associations[first.uri] = subtitle
        lyricsStore.associations[first.uri] = lyricsUri
        return SeededFolder(
            folderId = folderId,
            firstItemId = first.id,
            secondItemId = second.id,
            tagId = tagId,
            subtitle = subtitle,
            lyricsUri = lyricsUri,
        )
    }

    private suspend fun insertItem(
        folderId: Long,
        uri: String,
        title: String,
        configure: MediaItemEntity.() -> MediaItemEntity = { this },
    ): MediaItemEntity {
        val relativePath = "${title.lowercase().replace(' ', '_')}.mp4"
        val base = MediaItemEntity(
            folderId = folderId,
            uri = uri,
            title = title,
            fileName = relativePath,
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1_024L,
            relativePath = relativePath,
            parentPath = "",
            addedAt = 100L,
        )
        val entity = base.configure()
        val id = database.mediaItemDao().insertAll(listOf(entity)).single()
        return entity.copy(id = id)
    }

    @Test
    fun home_delete_folder_persists_undo_and_restores_after_process_restart() = runTest(mainDispatcherRule.testDispatcher) {
        val seeded = seedFolder()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val viewModel = HomeViewModel(
            repository = repository,
            application = application,
            undoRepository = undoRepository,
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        try {
            viewModel.deleteFolder(seeded.folderId)
            runCurrent()
            awaitCondition {
                database.importedFolderDao().getById(seeded.folderId) == null &&
                    database.mediaItemDao().getByFolder(seeded.folderId).isEmpty()
            }
            advanceUntilIdle()

            assertTrue("移除文件夹需清理外挂字幕关联", subtitleStore.associations.isEmpty())
            assertTrue("移除文件夹需清理外挂歌词关联", lyricsStore.associations.isEmpty())
            assertNull(
                "撤销成功的提示由撤销仓库统一发出，不写页面级消息",
                viewModel.rescanState.value.message,
            )
            val offer = requireNotNull(undoRepository.pendingRecovery())
            assertEquals(
                application.resources.getString(R.string.home_delete_folder_success_format, "Show"),
                offer.summary,
            )

            // 模拟进程重启：新的撤销仓库实例仍可从数据库恢复该文件夹。
            val restarted = UndoRepository(database)
            restarted.registerPartialSnapshotRestorer(UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS) { payload ->
                repository.restoreImportedFolderAssociationsSnapshot(payload)
            }
            assertEquals(UndoResult.Restored, restarted.undo(offer.id))
            assertFolderRestored(seeded)
            assertNull("恢复后不应再有待恢复撤销记录", restarted.pendingRecovery())
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    private suspend fun assertFolderRestored(seeded: SeededFolder) {
        val restoredFolder = database.importedFolderDao().getById(seeded.folderId)
        assertEquals("Show", restoredFolder?.name)
        assertEquals("Show", restoredFolder?.sourcePath)
        val restoredItems = database.mediaItemDao().getAll().associateBy { it.id }
        assertEquals(setOf(seeded.firstItemId, seeded.secondItemId), restoredItems.keys)
        assertEquals(10_000L, restoredItems.getValue(seeded.firstItemId).positionMs)
        assertEquals(200L, restoredItems.getValue(seeded.firstItemId).lastPlayedAt)
        assertTrue(restoredItems.getValue(seeded.firstItemId).isFavorite)
        assertTrue(restoredItems.getValue(seeded.secondItemId).isHidden)
        assertEquals(
            mapOf(
                seeded.firstItemId to setOf(seeded.tagId),
                seeded.secondItemId to emptySet(),
            ),
            repository.tags.getTagIdsForMedia(listOf(seeded.firstItemId, seeded.secondItemId)),
        )
        assertEquals(seeded.subtitle, subtitleStore.associations["content://media/1"])
        assertEquals(seeded.lyricsUri, lyricsStore.associations["content://media/1"])
        val ledgerKeys = listOf(
            ImportedFolderOrganizationPolicy.pathKey("Show", "episode_1.mp4"),
            ImportedFolderOrganizationPolicy.pathKey("Show", "episode_2.mp4"),
        )
        assertTrue(
            "撤销后恢复账本新增行应一并回滚",
            database.mediaResumeStateDao().getByPathKeys(ledgerKeys).isEmpty(),
        )
    }

    @Test
    fun partial_association_restore_returns_partial_and_retry_only_restores_associations() = runBlocking {
        val seeded = seedFolder()
        try {
            val deleted = repository.deleteFolderReversible(
                undoRepository = undoRepository,
                folderId = seeded.folderId,
                summary = "已从媒体库移除「Show」",
            )
            assertTrue(deleted)
            val offer = requireNotNull(undoRepository.pendingRecovery())
            subtitleStore.failPut = true
            lyricsStore.failPut = true

            val result = undoRepository.undo(offer.id)

            assertEquals(
                UndoResult.PartialRestored(UndoRepository.FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE),
                result,
            )
            assertEquals("Show", database.importedFolderDao().getById(seeded.folderId)?.name)
            assertEquals(
                setOf(seeded.firstItemId, seeded.secondItemId),
                database.mediaItemDao().getAll().map { it.id }.toSet(),
            )
            assertTrue("关联写回失败不得记入存储", subtitleStore.associations.isEmpty())
            assertTrue("关联写回失败不得记入存储", lyricsStore.associations.isEmpty())
            assertEquals(false, database.undoLogDao().getById(offer.id)?.restored)

            subtitleStore.failPut = false
            lyricsStore.failPut = false
            assertEquals(UndoResult.Restored, undoRepository.retryPartialSnapshots(offer.id))

            assertEquals(seeded.subtitle, subtitleStore.associations["content://media/1"])
            assertEquals(seeded.lyricsUri, lyricsStore.associations["content://media/1"])
            assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
            assertEquals("重复恢复只保留一份条目", 2, database.mediaItemDao().getAll().size)
        } finally {
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun undo_folder_fails_and_keeps_record_when_source_path_is_reoccupied() = runBlocking {
        val seeded = seedFolder()
        try {
            assertTrue(
                repository.deleteFolderReversible(
                    undoRepository = undoRepository,
                    folderId = seeded.folderId,
                    summary = "已从媒体库移除「Show」",
                ),
            )
            val offer = requireNotNull(undoRepository.pendingRecovery())
            database.importedFolderDao().insert(
                ImportedFolderEntity(name = "Other", sourcePath = "Show", importedAt = 2L),
            )

            val result = undoRepository.undo(offer.id)

            assertTrue("路径冲突时撤销必须失败", result is UndoResult.Failed)
            assertEquals(listOf("Other"), database.importedFolderDao().getAll().map { it.name })
            assertTrue("冲突失败不得恢复条目", database.mediaItemDao().getAll().isEmpty())
            assertEquals("冲突失败保留撤销记录以供修复后重试", false, database.undoLogDao().getById(offer.id)?.restored)
        } finally {
            repositoryScope.cancelAndJoinScope()
        }
    }

    private suspend fun TestScope.awaitCondition(condition: suspend () -> Boolean) {
        withContext(Dispatchers.Default) {
            withTimeout(AWAIT_TIMEOUT_MS) {
                while (!condition()) {
                    delay(AWAIT_POLL_MS)
                }
            }
        }
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val AWAIT_POLL_MS = 10L
    }
}
