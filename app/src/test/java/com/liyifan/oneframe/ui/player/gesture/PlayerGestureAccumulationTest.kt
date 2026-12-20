/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureAccumulationTest（同区点击累加与 HUD 累计、1.2s 窗口边界与过期、换区/长按/滑动退出、中区不累加、关闭双击与超窗点击回退 250ms 待定单击测试）
[POS]: ui/player/gesture 的双击累加单元测试。锁定窗口时长、不同退出路径的残余清理与方向步长。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureAccumulationTest {
    @Test
    fun sameZoneClicksAccumulateStepAndHud() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        val thirdEffects = driver.tap(50f, 100f, 400L, 450L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-5_000L, -10_000L), PlayerGestureEffect.HapticTick),
            thirdEffects,
        )
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(-10_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_651L, driver.engine.nextDeadlineMs())
        val fourthEffects = driver.tap(50f, 100f, 700L, 760L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-5_000L, -15_000L), PlayerGestureEffect.HapticTick),
            fourthEffects,
        )
        assertEquals(-15_000L, driver.state.seekAccumulatedMs)
    }

    @Test
    fun rightClicksAccumulateForwardStep() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(250f, 0L, 30L, 60L, 40L)
        val effects = driver.tap(250f, 100f, 300L, 350L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(10_000L, 20_000L), PlayerGestureEffect.HapticTick),
            effects,
        )
        assertEquals(20_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_551L, driver.engine.nextDeadlineMs())
    }

    @Test
    fun exact1200msWindowBoundaryStillAccumulates() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        driver.down(50f, 100f, 1_350L)
        val effects = driver.up(1_360L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-5_000L, -10_000L), PlayerGestureEffect.HapticTick),
            effects,
        )
        assertEquals(-10_000L, driver.state.seekAccumulatedMs)
        assertEquals(2_561L, driver.engine.nextDeadlineMs())
    }

    @Test
    fun expiryAfter1200ms_resetsAccumulationAndHud() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        assertTrue(driver.advance(1_360L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(-5_000L, driver.state.seekAccumulatedMs)
        assertTrue(driver.advance(1_361L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.tap(50f, 100f, 1_400L, 1_420L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(1_670L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(1_669L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(1_670L))
    }

    @Test
    fun otherZoneTap_exitsAccumulation() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(250f, 100f, 300L))
        assertTrue(driver.up(330L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertEquals(580L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(579L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(580L))
    }

    @Test
    fun longPress_exitsAccumulationIntoSpeedAdjust() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        driver.down(50f, 100f, 400L)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)),
            driver.advance(650L),
        )
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertEquals(2f, driver.state.temporarySpeed)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(700L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    @Test
    fun slide_exitsAccumulationIntoDragSeek() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        driver.down(50f, 100f, 400L)
        val moveEffects = driver.move(80f, 105f, 450L)
        assertEquals(
            listOf(PlayerGestureEffect.DragSeekStart, PlayerGestureEffect.DragSeekMove(30f)),
            moveEffects,
        )
        assertEquals(PlayerGestureUiState.Phase.DRAG_SEEK, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCommit), driver.up(480L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    @Test
    fun centerDoubleTap_doesNotAccumulate() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 100L))
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), driver.up(130L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.tap(150f, 100f, 200L, 230L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(480L, driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(480L))
        assertEquals(0L, driver.state.seekAccumulatedMs)
    }

    @Test
    fun doubleTapSeekDisabled_blocksSeekAndAccumulationButKeepsSingleTap() {
        val driver = PlayerGestureTestDriver(PlayerGestureConfig(doubleTapSeekEnabled = false))
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 120L))
        assertTrue(driver.up(160L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(410L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(409L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(410L))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 450L))
        assertTrue(driver.up(480L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(730L, driver.engine.nextDeadlineMs())
        assertEquals(0L, driver.state.seekAccumulatedMs)
    }

    @Test
    fun heldClickPastWindow_fallsBackToPendingSingleTap() {
        val driver = PlayerGestureTestDriver()
        driver.doubleTap(50f, 0L, 40L, 80L, 40L)
        driver.down(50f, 100f, 1_350L)
        assertTrue(driver.up(1_361L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertEquals(1_611L, driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(1_611L))
    }
}
