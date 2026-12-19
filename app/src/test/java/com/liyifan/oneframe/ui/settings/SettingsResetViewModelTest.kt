/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines（CompletableDeferred、ExperimentalCoroutinesApi）、kotlinx-coroutines-test（advanceUntilIdle、runCurrent、runTest）与 testing.MainDispatcherRule；依赖主源码 ui.settings.SettingsResetViewModel 与 SettingsResetState
[OUTPUT]: 导出 SettingsResetViewModelTest（确认弹窗请求/取消、未确认与进行中防重复提交、成功后确认关闭并发出可延迟消费的结果事件、失败结果文案、事件跨收集者保留与显式消费/清空，5 个用例）
[POS]: ui/settings 恢复默认设置 ViewModel 的 JVM 单元测试。使用注入的挂起重置动作与测试调度器驱动 viewModelScope，验证旋转/重建后状态与一次性结果事件在 ViewModel 中保留直到页面消费，不依赖 Android。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.MainDispatcherRule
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
        reset: suspend () -> Boolean,
        onSuccess: String = "已恢复默认设置",
        onFailure: String = "恢复默认设置失败，请重试",
    ) = SettingsResetViewModel(
        resetSettings = reset,
        successMessage = { onSuccess },
        failureMessage = { onFailure },
        ioDispatcher = mainDispatcherRule.testDispatcher,
    )

    @Test
    fun request_and_dismiss_toggle_confirmation_without_resetting() = runTest(mainDispatcherRule.testDispatcher) {
        var calls = 0
        val viewModel = createViewModel(reset = {
            calls++
            true
        })

        viewModel.requestReset()
        assertTrue(viewModel.state.value.confirming)
        assertFalse(viewModel.state.value.resetting)

        viewModel.dismissDialog()
        assertFalse(viewModel.state.value.confirming)
        viewModel.confirmReset()
        advanceUntilIdle()

        assertEquals("未确认时 confirmReset 不得触发重置", 0, calls)
        assertTrue(viewModel.state.value.events.isEmpty())
    }

    @Test
    fun confirm_sets_resetting_then_clears_state_and_emits_success_event() = runTest(mainDispatcherRule.testDispatcher) {
        val gate = CompletableDeferred<Boolean>()
        val viewModel = createViewModel(reset = { gate.await() })

        viewModel.requestReset()
        viewModel.confirmReset()
        runCurrent()
        assertTrue("重置进行中保持弹窗与 resetting 状态", viewModel.state.value.confirming)
        assertTrue(viewModel.state.value.resetting)

        viewModel.confirmReset()
        viewModel.dismissDialog()
        runCurrent()
        assertTrue("进行中再次确认或取消不得打断任务", viewModel.state.value.confirming)
        assertTrue(viewModel.state.value.resetting)

        gate.complete(true)
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.confirming)
        assertFalse(state.resetting)
        assertEquals(listOf("已恢复默认设置"), state.events.map { it.message })
        assertEquals(listOf(false), state.events.map { it.isFailure })
    }

    @Test
    fun failure_emits_failure_message_and_clears_resetting() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { false })

        viewModel.requestReset()
        viewModel.confirmReset()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.confirming)
        assertFalse(state.resetting)
        assertEquals(listOf("恢复默认设置失败，请重试"), state.events.map { it.message })
        assertEquals(listOf(true), state.events.map { it.isFailure })
    }

    @Test
    fun thrown_reset_exception_is_reported_as_failure() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { error("disk failure") })

        viewModel.requestReset()
        viewModel.confirmReset()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.resetting)
        assertEquals(listOf("恢复默认设置失败，请重试"), state.events.map { it.message })
    }

    @Test
    fun result_event_survives_new_collector_until_consumed_or_cleared() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(reset = { true })

        viewModel.requestReset()
        viewModel.confirmReset()
        advanceUntilIdle()

        val eventId = viewModel.state.value.events.single().id
        assertEquals("新界面重读状态仍能看到未消费结果事件", listOf("已恢复默认设置"), viewModel.state.value.events.map { it.message })

        viewModel.consumeEvent(eventId)
        assertTrue(viewModel.state.value.events.isEmpty())

        viewModel.requestReset()
        viewModel.confirmReset()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.events.size)
        viewModel.clearEvents()
        assertTrue(viewModel.state.value.events.isEmpty())
    }
}
