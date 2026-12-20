/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureTuning 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureTapTest（左/右单击 200ms 延迟、中区即时单击、200ms 内第二按取消、双击前后位移与中区播放暂停、600ms 边界与指针跟踪测试）
[POS]: ui/player/gesture 的单击与双击判定单元测试。锁定延迟显隐、双击步长、触觉与累加窗口入口状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureTapTest {
    @Test
    fun leftSingleTap_isDeferred200msThenTogglesControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.down(50f, 100f, 0L).isEmpty())
        assertEquals(50f, driver.state.pointerXPx)
        assertEquals(100f, driver.state.pointerYPx)
        assertTrue(driver.up(50L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertNull(driver.state.pointerXPx)
        assertEquals(250L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(249L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(250L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun rightSingleTap_isDeferred200msThenTogglesControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(250f, 100f, 0L, 60L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(260L, driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(260L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    @Test
    fun centerSingleTap_togglesControlsImmediately() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.tap(150f, 100f, 0L, 30L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun secondDownWithin200ms_cancelsPendingToggle() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertTrue(driver.down(50f, 100f, 120L).isEmpty())
        val effects = driver.up(150L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(-5_000L, -5_000L), PlayerGestureEffect.HapticTick), effects)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertTrue(driver.advance(300L).isEmpty())
    }

    @Test
    fun leftDoubleTap_rewindsFiveSecondsWithHaptic() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 120L)
        val effects = driver.up(160L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(-5_000L, -5_000L), PlayerGestureEffect.HapticTick), effects)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(-5_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_361L, driver.engine.nextDeadlineMs())
        assertNull(driver.state.pointerXPx)
    }

    @Test
    fun rightDoubleTap_forwardsTenSecondsWithHaptic() {
        val driver = PlayerGestureTestDriver()
        driver.tap(250f, 100f, 0L, 30L)
        driver.down(250f, 100f, 90L)
        val effects = driver.up(130L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(10_000L, 10_000L), PlayerGestureEffect.HapticTick), effects)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(10_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_331L, driver.engine.nextDeadlineMs())
    }

    @Test
    fun doubleTap_usesConfiguredStepSizes() {
        val config = PlayerGestureConfig(doubleTapForwardStepMs = 7_000L, doubleTapBackwardStepMs = 3_000L)
        val leftDriver = PlayerGestureTestDriver(config)
        leftDriver.tap(50f, 100f, 0L, 40L)
        leftDriver.down(50f, 100f, 120L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-3_000L, -3_000L), PlayerGestureEffect.HapticTick),
            leftDriver.up(160L),
        )
        val rightDriver = PlayerGestureTestDriver(config)
        rightDriver.tap(250f, 100f, 0L, 40L)
        rightDriver.down(250f, 100f, 120L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(7_000L, 7_000L), PlayerGestureEffect.HapticTick),
            rightDriver.up(160L),
        )
    }

    @Test
    fun disabledDoubleTapSeek_turnsSideSecondTapIntoSingleTapsButKeepsCenterPlayPause() {
        val config = PlayerGestureConfig(doubleTapSeekEnabled = false)
        val leftDriver = PlayerGestureTestDriver(config)
        leftDriver.tap(50f, 100f, 0L, 40L)
        leftDriver.down(50f, 100f, 120L)
        assertTrue(leftDriver.up(160L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, leftDriver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), leftDriver.advance(360L))
        val centerDriver = PlayerGestureTestDriver(config)
        centerDriver.tap(150f, 100f, 0L, 30L)
        centerDriver.down(150f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), centerDriver.up(130L))
    }

    @Test
    fun centerDoubleTap_togglesPlayPauseAfterImmediateControlsToggle() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.tap(150f, 100f, 0L, 30L))
        driver.down(150f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), driver.up(130L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(0L, driver.state.seekAccumulatedMs)
    }

    @Test
    fun centerSecondTap_respects600msSequenceWindowBoundary() {
        val driver = PlayerGestureTestDriver()
        driver.tap(150f, 100f, 0L, 30L)
        driver.down(150f, 100f, 630L)
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), driver.up(660L))
        val lateDriver = PlayerGestureTestDriver()
        lateDriver.tap(150f, 100f, 0L, 30L)
        lateDriver.down(150f, 100f, 631L)
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), lateDriver.up(660L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, lateDriver.state.phase)
    }
}
