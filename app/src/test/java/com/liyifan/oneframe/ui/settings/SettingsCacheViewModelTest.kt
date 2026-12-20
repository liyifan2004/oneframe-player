/*
[INPUT]: 依赖 JUnit 4、data.ThumbnailCacheUsage、kotlinx.coroutines（CompletableDeferred、ExperimentalCoroutinesApi）、kotlinx-coroutines-test（advanceUntilIdle、runCurrent、runTest）与 testing（MainDispatcherRule、cancelViewModelScopeAndJoin）；依赖主源码 ui.settings.SettingsCacheViewModel、CacheClearOutcome 与 ThumbnailCacheUiState
[OUTPUT]: 导出 SettingsCacheViewModelTest（刷新加载占用、读取失败置 readFailed 且重试恢复、清除中保留 clearing 并在完成后刷新占用与发出结果事件、清除失败保留旧占用并提示失败、进行中重复清除被忽略与刷新暂停、结果事件跨收集者保留直到消费，6 个用例）
[POS]: ui/settings 缩略图与进度预览缓存 ViewModel 的 JVM 单元测试。使用注入的占用读取/清除回调与测试调度器驱动 viewModelScope，验证旋转后状态与全局提示事件保留及 isFailure 标记与 IO 协作；每个用例结束经 cancelViewModelScopeAndJoin() 等待 viewModelScope 取消完成，不依赖 Android。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.data.ThumbnailCacheUsage
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsCacheViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sampleUsage = ThumbnailCacheUsage(bytes = 2048L, fileCount = 3)

    private fun createViewModel(
        readUsage: suspend () -> ThumbnailCacheUsage,
        clearCaches: suspend () -> CacheClearOutcome?,
        messageForOutcome: (CacheClearOutcome?) -> String = { outcome ->
            when {
                outcome == null || !outcome.isSuccess -> "fail"
                outcome.clearedBytes > 0L -> "size:${outcome.clearedBytes}"
                outcome.clearedFiles > 0 -> "files:${outcome.clearedFiles}"
                else -> "cleared"
            }
        },
    ) = SettingsCacheViewModel(
        readUsage = readUsage,
        clearCaches = clearCaches,
        messageForOutcome = messageForOutcome,
        ioDispatcher = mainDispatcherRule.testDispatcher,
    )

    @Test
    fun refresh_loads_combined_usage_and_clears_loading() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(
            readUsage = { sampleUsage },
            clearCaches = { null },
        )

        viewModel.refresh()
        advanceUntilIdle()

        val cache = viewModel.state.value.cache
        assertEquals(sampleUsage, cache.usage)
        assertFalse(cache.loading)
        assertFalse(cache.readFailed)
        assertFalse(cache.clearing)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun refresh_failure_marks_read_failed_and_retry_recovers() = runTest(mainDispatcherRule.testDispatcher) {
        var shouldFail = true
        val viewModel = createViewModel(
            readUsage = {
                if (shouldFail) error("io failure") else sampleUsage
            },
            clearCaches = { null },
        )

        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.cache.readFailed)
        assertNull(viewModel.state.value.cache.usage)
        assertFalse(viewModel.state.value.cache.loading)

        shouldFail = false
        viewModel.retry()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.cache.readFailed)
        assertEquals(sampleUsage, viewModel.state.value.cache.usage)
        assertFalse(viewModel.state.value.cache.loading)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun clear_runs_to_completion_refreshes_usage_and_emits_result_event() = runTest(mainDispatcherRule.testDispatcher) {
        val clearGate = CompletableDeferred<CacheClearOutcome>()
        var reads = 0
        val viewModel = createViewModel(
            readUsage = {
                reads++
                if (reads == 1) sampleUsage else ThumbnailCacheUsage(bytes = 0L, fileCount = 0)
            },
            clearCaches = { clearGate.await() },
        )
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.clearCache()
        runCurrent()
        assertTrue("清除中状态保留在状态流等待完成", viewModel.state.value.cache.clearing)

        viewModel.clearCache()
        viewModel.refresh()
        runCurrent()
        assertEquals("清除进行中重复清除与刷新请求被忽略", 1, reads)

        clearGate.complete(CacheClearOutcome(clearedBytes = 4096L, clearedFiles = 2, isSuccess = true))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.cache.clearing)
        assertFalse(state.cache.readFailed)
        assertEquals(ThumbnailCacheUsage(bytes = 0L, fileCount = 0), state.cache.usage)
        assertEquals(listOf("size:4096"), state.events.map { it.message })
        assertEquals(listOf(false), state.events.map { it.isFailure })
        assertEquals(2, reads)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun clear_failure_keeps_previous_usage_and_emits_failure_message() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(
            readUsage = { sampleUsage },
            clearCaches = { null },
        )
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.clearCache()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.cache.clearing)
        assertFalse(state.cache.readFailed)
        assertEquals(sampleUsage, state.cache.usage)
        assertEquals(listOf("fail"), state.events.map { it.message })
        assertEquals(listOf(true), state.events.map { it.isFailure })
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun partial_clear_failure_is_success_false_and_marks_read_failed_when_refresh_fails() = runTest(mainDispatcherRule.testDispatcher) {
        var failRead = false
        val viewModel = createViewModel(
            readUsage = {
                if (failRead) error("io failure") else sampleUsage
            },
            clearCaches = { CacheClearOutcome(clearedBytes = 0L, clearedFiles = 1, isSuccess = false) },
        )
        viewModel.refresh()
        advanceUntilIdle()

        failRead = true
        viewModel.clearCache()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.cache.readFailed)
        assertNull(state.cache.usage)
        assertFalse(state.cache.clearing)
        assertEquals(listOf("fail"), state.events.map { it.message })
        assertEquals(listOf(true), state.events.map { it.isFailure })
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun result_event_survives_new_collector_until_consumed_or_cleared() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(
            readUsage = { sampleUsage },
            clearCaches = { CacheClearOutcome(clearedBytes = 0L, clearedFiles = 0, isSuccess = true) },
        )
        viewModel.clearCache()
        advanceUntilIdle()

        val eventId = viewModel.state.value.events.single().id
        assertEquals(listOf("cleared"), viewModel.state.value.events.map { it.message })
        viewModel.consumeEvent(eventId)
        assertTrue(viewModel.state.value.events.isEmpty())

        viewModel.clearCache()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.events.size)
        viewModel.clearEvents()
        assertTrue(viewModel.state.value.events.isEmpty())
        viewModel.cancelViewModelScopeAndJoin()
    }
}
