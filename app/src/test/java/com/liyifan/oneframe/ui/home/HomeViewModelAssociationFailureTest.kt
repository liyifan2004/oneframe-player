/*
[INPUT]: 依赖 HomeViewModelTestBase 的 runHomeTest 与 createFixture、FakeSubtitleStore/FakeLyricsStore、R.string.home_delete_folder_restore_association_failed
[OUTPUT]: 导出 HomeViewModelAssociationFailureTest（外挂关联写回失败时首页如实回报失败提示的定向用例，1 个用例）
[POS]: ui/home 的定向回归测试，与 HomeViewModelTest 共用夹具基类
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SubtitleAssociation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelAssociationFailureTest : HomeViewModelTestBase() {
    @Test
    fun undo_removed_folder_reports_association_failure_instead_of_success() = runHomeTest {
        val subtitle = SubtitleAssociation(uri = "content://subs/1.srt", mimeType = "application/x-subrip", language = "zh", label = "中文")
        val fixture = createFixture(
            subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle)),
            lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc")),
        )
        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()
        fixture.viewModel.consumeRescanMessage()
        fixture.subtitleStore.rejectPut = true
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()
        assertEquals(R.string.home_delete_folder_restore_association_failed, fixture.viewModel.rescanState.value.message?.resId)
        assertTrue(fixture.folderDao.currentFolders().isEmpty() && fixture.mediaDao.currentItems().isEmpty())
        assertTrue(fixture.subtitleStore.associations.isEmpty() && fixture.lyricsStore.associations.isEmpty())
    }
}
