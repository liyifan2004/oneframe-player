/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines-test（MainDispatcherRule、TestScope、runTest、advanceUntilIdle、UnconfinedTestDispatcher）、同包 HiddenMediaViewModel/HiddenMediaMessage、data（MediaRepository、MediaItemDao、MediaItemEntity）与 testing（FakeImportedFolderDao、FakeMediaItemDao、MainDispatcherRule、makeMediaItem）
[OUTPUT]: 导出 HiddenMediaViewModelTest（单条取消隐藏成功不发页面消息与写库成功、条目不存在与写库异常发 hidden_unhide_failed、全部恢复成功不发页面消息与批量写库异常发 hidden_unhide_all_failed，5 个用例）
[POS]: test/ui/hidden 的隐藏媒体 ViewModel 纯 JVM 单测。用 Fake DAO 驱动真实 MediaRepository 与 viewModelScope，验证单条与批量恢复只调数据层可逆方法且页面仅发出不可撤销失败消息，夹具结束取消收集器与 viewModelScope 并等待取消完成，不留跨测试协程。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HiddenMediaViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FailingHiddenBatchDao(
        private val delegate: FakeMediaItemDao,
        var failBatch: Boolean = false,
    ) : MediaItemDao by delegate {
        override suspend fun setHiddenBatch(ids: List<Long>, hidden: Boolean): Int {
            if (failBatch) error("batch write failed")
            return delegate.setHiddenBatch(ids, hidden)
        }
    }

    private fun hiddenItem(id: Long): MediaItemEntity = makeMediaItem(
        id = id,
        title = "Hidden $id",
        fileName = "hidden_$id.mp4",
        isHidden = true,
    )

    private fun runHiddenTest(
        mediaDao: MediaItemDao,
        block: suspend TestScope.(HiddenMediaViewModel, MutableList<HiddenMediaMessage>) -> Unit,
    ) = runTest(mainDispatcherRule.testDispatcher) {
        val externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repository = MediaRepository(
            folderDao = FakeImportedFolderDao(),
            mediaItemDao = mediaDao,
            externalScope = externalScope,
        )
        val viewModel = HiddenMediaViewModel(repository)
        val messages = mutableListOf<HiddenMediaMessage>()
        val collectorJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.messages.collect { message -> messages += message }
        }
        try {
            advanceUntilIdle()
            block(viewModel, messages)
        } finally {
            collectorJob.cancelAndJoin()
            viewModel.cancelViewModelScopeAndJoin()
            externalScope.cancel()
        }
    }

    @Test
    fun unhide_success_clears_hidden_flag_without_page_message() {
        val dao = FakeMediaItemDao(initial = listOf(hiddenItem(1L), hiddenItem(2L)))
        runHiddenTest(dao) { viewModel, messages ->
            val item = viewModel.uiState.value.items.first { it.id == 1L }
            viewModel.unhide(item)
            advanceUntilIdle()

            assertTrue("成功提示与撤销由数据层基座全局发出，页面不得再发消息", messages.isEmpty())
            assertFalse(dao.currentItems().first { it.id == 1L }.isHidden)
            assertTrue(dao.currentItems().first { it.id == 2L }.isHidden)
            assertTrue(viewModel.uiState.value.busyIds.isEmpty())
            assertFalse(viewModel.uiState.value.operationBusy)
        }
    }

    @Test
    fun unhide_missing_item_posts_failure_message() {
        val dao = FakeMediaItemDao(initial = listOf(hiddenItem(1L)))
        runHiddenTest(dao) { viewModel, messages ->
            viewModel.unhide(hiddenItem(99L))
            advanceUntilIdle()

            assertEquals(
                listOf(R.string.hidden_unhide_failed),
                messages.map { it.resId },
            )
            assertTrue(dao.currentItems().first { it.id == 1L }.isHidden)
            assertTrue(viewModel.uiState.value.busyIds.isEmpty())
        }
    }

    @Test
    fun unhide_write_exception_posts_failure_message() {
        val dao = FakeMediaItemDao(initial = listOf(hiddenItem(1L)))
        dao.hiddenFailure = IllegalStateException("db unavailable")
        runHiddenTest(dao) { viewModel, messages ->
            viewModel.unhide(hiddenItem(1L))
            advanceUntilIdle()

            assertEquals(
                listOf(R.string.hidden_unhide_failed),
                messages.map { it.resId },
            )
            assertTrue(dao.currentItems().first { it.id == 1L }.isHidden)
            assertFalse(viewModel.uiState.value.operationBusy)
        }
    }

    @Test
    fun unhide_all_success_clears_all_hidden_flags_without_page_message() {
        val dao = FakeMediaItemDao(initial = listOf(hiddenItem(1L), hiddenItem(2L)))
        runHiddenTest(dao) { viewModel, messages ->
            viewModel.unhideAll()
            advanceUntilIdle()

            assertTrue("全部恢复成功提示与撤销由数据层基座全局发出，页面不得再发消息", messages.isEmpty())
            assertTrue(dao.currentItems().none { it.isHidden })
            assertFalse(viewModel.uiState.value.busyAll)
            assertFalse(viewModel.uiState.value.operationBusy)
        }
    }

    @Test
    fun unhide_all_write_exception_posts_failure_message() {
        val delegate = FakeMediaItemDao(initial = listOf(hiddenItem(1L), hiddenItem(2L)))
        val failingDao = FailingHiddenBatchDao(delegate, failBatch = true)
        runHiddenTest(failingDao) { viewModel, messages ->
            viewModel.unhideAll()
            advanceUntilIdle()

            assertEquals(
                listOf(R.string.hidden_unhide_all_failed),
                messages.map { it.resId },
            )
            assertTrue(delegate.currentItems().all { it.isHidden })
            assertFalse(viewModel.uiState.value.busyAll)
            assertFalse(viewModel.uiState.value.operationBusy)
        }
    }
}
