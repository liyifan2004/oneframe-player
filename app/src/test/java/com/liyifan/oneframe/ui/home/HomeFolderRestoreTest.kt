/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（CoroutineScope、SupervisorJob）、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher、advanceUntilIdle、runTest）、同包 HomeViewModel、data（ImportedFolderEntity、LyricsAssociationAccess、MediaRepository、SubtitleAssociationAccess）、domain（MediaType、SubtitleAssociation）、testing（FakeImportedFolderDao、FakeMediaItemDao、MainDispatcherRule、cancelAndJoinScope、cancelViewModelScopeAndJoin、makeMediaItem）与 R 资源
[OUTPUT]: 导出 HomeFolderRestoreTest（外挂字幕/歌词关联写回不完整时撤销恢复输出部分失败消息并移除内存快照，1 个用例）
[POS]: test/ui/home 的文件夹撤销恢复部分失败 JVM 单测。Fake 关联存储注入写回失败，锁定数据库条目已恢复、关联未写回、页面收到 home_delete_folder_restore_partial 且快照已移除；夹具结束等待 viewModelScope 与外部作用域取消完成。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationAccess
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.SubtitleAssociationAccess
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeFolderRestoreTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeSubtitleStore(
        initial: Map<String, SubtitleAssociation> = emptyMap(),
    ) : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = initial.toMutableMap()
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

    private class FakeLyricsStore(
        initial: Map<String, String> = emptyMap(),
    ) : LyricsAssociationAccess {
        val associations: MutableMap<String, String> = initial.toMutableMap()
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

    private class Fixture(
        val viewModel: HomeViewModel,
        val folderDao: FakeImportedFolderDao,
        val mediaDao: FakeMediaItemDao,
        val subtitleStore: FakeSubtitleStore,
        val lyricsStore: FakeLyricsStore,
        val externalScope: CoroutineScope,
    )

    private fun createFixture(): Fixture {
        val mediaDao = FakeMediaItemDao(
            initial = listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    title = "Episode 1",
                    fileName = "ep1.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep1.mp4",
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    title = "Episode 2",
                    fileName = "ep2.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep2.mp4",
                ),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(ImportedFolderEntity(id = 1L, name = "Show", sourcePath = "Show", importedAt = 1L)),
            mediaDao = mediaDao,
        )
        val subtitleStore = FakeSubtitleStore(
            mapOf(
                "content://media/1" to SubtitleAssociation(
                    uri = "content://subs/1.srt",
                    mimeType = "application/x-subrip",
                    language = "zh",
                    label = "中文",
                ),
            ),
        )
        val lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc"))
        val testDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler)
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            associationDispatcher = testDispatcher,
        )
        val viewModel = HomeViewModel(
            repository = repository,
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        return Fixture(viewModel, folderDao, mediaDao, subtitleStore, lyricsStore, externalScope)
    }

    @Test
    fun undo_removed_folder_with_incomplete_association_restore_reports_partial_and_clears_snapshot() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = createFixture()
        try {
            advanceUntilIdle()
            removeFolderThenFailAssociationWriteBack(fixture)
            assertPartialRestore(fixture)
            assertSnapshotCleared(fixture)
        } finally {
            fixture.viewModel.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }

    private fun TestScope.removeFolderThenFailAssociationWriteBack(fixture: Fixture) {
        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()
        assertTrue("移除文件夹需清理外挂字幕关联", fixture.subtitleStore.associations.isEmpty())
        assertTrue("移除文件夹需清理外挂歌词关联", fixture.lyricsStore.associations.isEmpty())
        fixture.viewModel.consumeRescanMessage()
        fixture.subtitleStore.failPut = true
        fixture.lyricsStore.failPut = true
    }

    private fun TestScope.assertPartialRestore(fixture: Fixture) {
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()
        assertEquals(listOf("Show"), fixture.folderDao.currentFolders().map { it.name })
        assertEquals("数据库条目必须已恢复", 2, fixture.mediaDao.currentItems().size)
        assertTrue("字幕关联写回失败不得记入存储", fixture.subtitleStore.associations.isEmpty())
        assertTrue("歌词关联写回失败不得记入存储", fixture.lyricsStore.associations.isEmpty())
        val partialMessage = fixture.viewModel.rescanState.value.message
        assertEquals(R.string.home_delete_folder_restore_partial, partialMessage?.resId)
        assertEquals(false, partialMessage?.undoable)
    }

    private fun TestScope.assertSnapshotCleared(fixture: Fixture) {
        // ASSOCIATIONS_INCOMPLETE 同样移除内存快照：再次撤销静默忽略。
        fixture.viewModel.consumeRescanMessage()
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()
        assertNull(fixture.viewModel.rescanState.value.message)
    }
}
