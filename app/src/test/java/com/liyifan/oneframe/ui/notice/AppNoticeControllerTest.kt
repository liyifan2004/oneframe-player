/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines.test（runTest、TestScope.backgroundScope、advanceTimeBy、runCurrent）与主源码 ui.notice（AppNotice、DefaultAppNoticeController、AppNoticeController）
[OUTPUT]: 导出 AppNoticeControllerTest（宿主未挂载投递不计时且挂载后按完整时长计时、宿主卸载暂停计时且重新挂载后重新计时、重复挂载不重置进行中计时，3 个用例）
[POS]: ui/notice 的控制器虚拟时间行为测试。验证 DefaultAppNoticeController 仅在宿主挂载时运行过期定时器，卸载期间当前提示不静默过期，重新挂载后当前提示按完整时长重新计时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppNoticeControllerTest {
    private fun TestScope.createController(): DefaultAppNoticeController =
        DefaultAppNoticeController(
            scope = backgroundScope,
            clock = { testScheduler.currentTime },
        )

    @Test
    fun notice_posted_before_host_mount_does_not_expire_until_mounted() = runTest {
        val controller = createController()
        controller.post(AppNotice.plain(id = "early", text = "后台投递提示"))

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals("宿主未挂载期间不得过期", "early", controller.current.value?.id)

        controller.onHostMounted()
        runCurrent()
        advanceTimeBy(3_999L)
        runCurrent()
        assertEquals("挂载后应按完整 4000ms 计时", "early", controller.current.value?.id)
        advanceTimeBy(1L)
        runCurrent()
        assertNull("完整时长到期后应出队", controller.current.value)
    }

    @Test
    fun host_unmount_pauses_countdown_and_remount_restarts_full_duration() = runTest {
        val controller = createController()
        controller.onHostMounted()
        controller.post(AppNotice.plain(id = "paused", text = "卸载暂停提示"))

        advanceTimeBy(3_000L)
        runCurrent()
        assertNotNull("显示 3000ms 时仍应在屏", controller.current.value)

        controller.onHostUnmounted()
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals("卸载期间倒计时暂停不得过期", "paused", controller.current.value?.id)

        controller.onHostMounted()
        runCurrent()
        advanceTimeBy(3_999L)
        runCurrent()
        assertNotNull("重新挂载后应从完整 4000ms 重新计时", controller.current.value)
        advanceTimeBy(1L)
        runCurrent()
        assertNull("重新挂载后计时到期应出队", controller.current.value)
    }

    @Test
    fun duplicate_mount_does_not_restart_running_timer_and_empty_mount_is_safe() = runTest {
        val controller = createController()
        controller.onHostMounted()
        controller.onHostMounted()
        controller.onHostUnmounted()
        controller.onHostUnmounted()
        controller.onHostMounted()
        controller.post(AppNotice.plain(id = "single", text = "重复挂载测试"))

        advanceTimeBy(3_000L)
        runCurrent()
        controller.onHostMounted()
        advanceTimeBy(999L)
        runCurrent()
        assertEquals("重复挂载不得重置已运行计时", "single", controller.current.value?.id)
        advanceTimeBy(1L)
        runCurrent()
        assertNull("原定 4000ms 到期应出队", controller.current.value)
    }
}
