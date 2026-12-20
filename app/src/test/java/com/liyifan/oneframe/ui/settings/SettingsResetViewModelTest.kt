/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines（CompletableDeferred、ExperimentalCoroutinesApi）、kotlinx-coroutines-test（advanceUntilIdle、runCurrent、runTest）与 testing（MainDispatcherRule、cancelViewModelScopeAndJoin）；依赖主源码 ui.settings.SettingsResetViewModel 与 SettingsResetState
[OUTPUT]: 导出 SettingsResetViewModelTest（点击直接执行并传本地化摘要、进行中防重复提交、成功不额外发提示事件、失败与异常发带 isFailure 标记的失败事件、事件跨收集者保留与显式消费/清空，5 个用例）
[POS]: ui/settings 恢复默认设置 ViewModel 的 JVM 单元测试。使用注入的可撤销重置动作与测试调度器驱动 viewModelScope，验证直接执行不再弹确认、成功由撤销提示承接而不重复发结果事件、失败带 isFailure 标记且状态与事件在旋转/重建后保留；每个用例结束经 cancelViewModelScopeAndJoin() 等待 viewModelScope 取消完成，不依赖 Android。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsResetViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        reset: suspend (String) -> Boolean,
        onSuccess: String = "已恢复默认设置",
        onFailure: String = "恢复默认设置失败，请重试",
    ) = SettingsResetViewModel(
        resetSettings = reset,
        successMessage = { onSuccess },
        failureMessage = { onFailure },
        ioDispatcher = mainDispatcherRule.testDispatcher,
    )

    @Test
    fun reset_executes_immediately_with_localized_summary_and_ignores_duplicate_clicks() = runTest(mainDispatcherRule.testDispatcher) {
        val gate = CompletableDeferred<Boolean>()
        val summaries = mutableListOf<String>()
        val viewModel = createViewModel(reset = { summary ->
            summaries += summary
            gate.await()
        })

        viewModel.reset()
        runCurrent()

        assertEquals("点击即直接执行并把成功文案作为撤销提示摘要传入", listOf("已恢复默认设置"), summaries)
        assertTrue("重置进行中保持 resetting 状态", viewModel.state.value.resetting)

        viewModel.reset()
        runCurrent()
        assertEquals("进行中重复点击被忽略", 1, summaries.size)

        gate.complete(true)
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.resetting)
        assertTrue("成功不额外发结果事件，由撤销提示承接", state.events.isEmpty())
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun success_emits_no_failure_event() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { true })

        viewModel.reset()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.resetting)
        assertTrue(viewModel.state.value.events.isEmpty())
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun failure_emits_failure_event_with_is_failure_mark() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { false })

        viewModel.reset()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.resetting)
        assertEquals(listOf("恢复默认设置失败，请重试"), state.events.map { it.message })
        assertEquals(listOf(true), state.events.map { it.isFailure })
        val notice = settingsOperationNotice("settings-reset", state.events.single())
        assertEquals(AppNoticeTone.DANGER, notice.tone)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun thrown_reset_exception_is_reported_as_failure_event() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { error("disk failure") })

        viewModel.reset()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.resetting)
        assertEquals(listOf("恢复默认设置失败，请重试"), state.events.map { it.message })
        assertEquals(listOf(true), state.events.map { it.isFailure })
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun failure_event_survives_new_collector_until_consumed_or_cleared() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { false })

        viewModel.reset()
        advanceUntilIdle()

        val eventId = viewModel.state.value.events.single().id
        assertEquals("新界面重读状态仍能看到未消费失败事件", listOf("恢复默认设置失败，请重试"), viewModel.state.value.events.map { it.message })

        viewModel.consumeEvent(eventId)
        assertTrue(viewModel.state.value.events.isEmpty())

        viewModel.reset()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.events.size)
        viewModel.clearEvents()
        assertTrue(viewModel.state.value.events.isEmpty())
        viewModel.cancelViewModelScopeAndJoin()
    }
}
