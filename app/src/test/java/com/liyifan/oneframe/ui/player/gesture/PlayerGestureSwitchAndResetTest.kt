/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureGeometry、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureSwitchAndResetTest（运行中关闭四个开关的效果与状态清理、待定窗口内关闭双击回退全新单击、配置/尺寸热更新、reset 取消进行中手势与释放锁定、逐秒位移关闭/reset 发 StepSeekExit、待定单击 250ms 保持与 reset 清空双击资格测试）
[POS]: ui/player/gesture 的开关与生命周期单元测试。确保关闭手势时无残余状态且返回恢复原速效果，reset 覆盖全部进行中与锁定组合。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureSwitchAndResetTest {
    @Test
    fun update_disablingHorizontalSeekCancelsActiveDrag() {
        val driver = PlayerGestureTestDriver()
        driver.down(50f, 100f, 0L)
        driver.move(80f, 100f, 10L)
        assertEquals(PlayerGestureUiState.Phase.DRAG_SEEK, driver.state.phase)
        val effects = driver.engine.update(PlayerGestureConfig(horizontalSeekEnabled = false), driver.geometry)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCancel), effects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.pointerXPx)
        assertTrue(driver.move(100f, 100f, 20L).isEmpty())
        assertTrue(driver.up(30L).isEmpty())
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun update_disablingDoubleTapSeekClearsAccumulationAndPendingTapSurvives() {
        val waitingDriver = PlayerGestureTestDriver()
        waitingDriver.doubleTap(50f, 0L, 40L, 80L, 40L)
        assertTrue(
            waitingDriver.engine.update(PlayerGestureConfig(doubleTapSeekEnabled = false), waitingDriver.geometry).isEmpty(),
        )
        assertEquals(PlayerGestureUiState.Phase.IDLE, waitingDriver.state.phase)
        assertEquals(0L, waitingDriver.state.seekAccumulatedMs)
        assertNull(waitingDriver.engine.nextDeadlineMs())
        val heldDriver = PlayerGestureTestDriver()
        heldDriver.doubleTap(50f, 0L, 40L, 80L, 40L)
        heldDriver.down(50f, 100f, 400L)
        assertTrue(
            heldDriver.engine.update(PlayerGestureConfig(doubleTapSeekEnabled = false), heldDriver.geometry).isEmpty(),
        )
        assertEquals(PlayerGestureUiState.Phase.IDLE, heldDriver.state.phase)
        assertNull(heldDriver.engine.nextDeadlineMs())
        assertTrue(heldDriver.advance(700L).isEmpty())
        assertTrue(heldDriver.up(700L).isEmpty())
        val pendingDriver = PlayerGestureTestDriver()
        pendingDriver.tap(50f, 100f, 0L, 40L)
        assertTrue(
            pendingDriver.engine.update(PlayerGestureConfig(doubleTapSeekEnabled = false), pendingDriver.geometry).isEmpty(),
        )
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, pendingDriver.state.phase)
        assertEquals(290L, pendingDriver.engine.nextDeadlineMs())
        assertTrue(pendingDriver.advance(289L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), pendingDriver.advance(290L))
    }

    @Test
    fun update_disablingDoubleTapSeekDuringPendingWindowSecondPress_fallsBackToFreshSingleTap() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 100L))
        assertTrue(
            driver.engine.update(PlayerGestureConfig(doubleTapSeekEnabled = false), driver.geometry).isEmpty(),
        )
        assertTrue(driver.up(150L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(400L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(399L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(400L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun update_disablingStepSeekStopsActiveStepSeek() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        driver.advance(350L)
        driver.advance(600L)
        assertEquals(-1_000L, driver.state.seekAccumulatedMs)
        val effects = driver.engine.update(PlayerGestureConfig(stepSeekEnabled = false), driver.geometry)
        assertEquals(listOf(PlayerGestureEffect.StepSeekExit), effects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.state.pointerXPx)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(900L).isEmpty())
        assertTrue(driver.up(950L).isEmpty())
    }

    @Test
    fun update_disablingLongPressSpeedRestoresTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        driver.move(198f, 100f, 300L)
        assertEquals(2.5f, driver.state.temporarySpeed)
        val effects = driver.engine.update(PlayerGestureConfig(longPressSpeedEnabled = false), driver.geometry)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), effects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.temporarySpeed)
        assertNull(driver.state.pointerXPx)
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertEquals(false, driver.state.lockCompleted)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.move(250f, 100f, 400L).isEmpty())
        assertTrue(driver.up(450L).isEmpty())
    }

    @Test
    fun update_disablingLongPressSpeedReleasesLockedSpeed() {
        val lockedDriver = PlayerGestureTestDriver()
        lockedDriver.longPressEnter(150f, 100f, 0L)
        lockedDriver.move(150f, 130f, 300L)
        lockedDriver.advance(800L)
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, lockedDriver.state.phase)
        assertEquals(
            listOf(PlayerGestureEffect.LockedSpeedReleased),
            lockedDriver.engine.update(PlayerGestureConfig(longPressSpeedEnabled = false), lockedDriver.geometry),
        )
        assertEquals(PlayerGestureUiState.Phase.IDLE, lockedDriver.state.phase)
        assertNull(lockedDriver.state.lockedSpeed)
        assertNull(lockedDriver.state.pointerXPx)
        assertTrue(lockedDriver.up(850L).isEmpty())
        val readjustDriver = PlayerGestureTestDriver()
        readjustDriver.longPressEnter(150f, 100f, 0L)
        readjustDriver.move(150f, 130f, 300L)
        readjustDriver.advance(800L)
        readjustDriver.up(850L)
        readjustDriver.down(150f, 100f, 1_000L)
        readjustDriver.advance(1_250L)
        readjustDriver.move(198f, 100f, 1_300L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedCancel, PlayerGestureEffect.LockedSpeedReleased),
            readjustDriver.engine.update(PlayerGestureConfig(longPressSpeedEnabled = false), readjustDriver.geometry),
        )
        assertEquals(PlayerGestureUiState.Phase.IDLE, readjustDriver.state.phase)
        assertNull(readjustDriver.state.lockedSpeed)
        assertNull(readjustDriver.state.temporarySpeed)
        assertTrue(readjustDriver.up(1_350L).isEmpty())
    }

    @Test
    fun update_appliesNewConfigAndGeometryToNextGesture() {
        val driver = PlayerGestureTestDriver()
        val config = PlayerGestureConfig(doubleTapForwardStepMs = 4_000L, longPressSpeed = 3f)
        val geometry = PlayerGestureGeometry(widthPx = 600f, density = 1f, touchSlopPx = 16f)
        assertTrue(driver.engine.update(config, geometry).isEmpty())
        driver.down(450f, 100f, 0L)
        driver.up(40L)
        driver.down(450f, 100f, 120L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(4_000L, 4_000L), PlayerGestureEffect.HapticTick),
            driver.up(160L),
        )
        driver.engine.reset()
        driver.down(350f, 100f, 500L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(3f)), driver.advance(750L))
        assertTrue(driver.engine.update(PlayerGestureConfig(longPressSpeedEnabled = false), geometry).isNotEmpty())
    }

    @Test
    fun reset_cancelsActiveDragVerticalAndTemporarySpeed() {
        val dragDriver = PlayerGestureTestDriver()
        dragDriver.down(50f, 100f, 0L)
        dragDriver.move(80f, 100f, 10L)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCancel), dragDriver.engine.reset())
        assertEquals(PlayerGestureUiState.Phase.IDLE, dragDriver.state.phase)
        assertNull(dragDriver.state.pointerXPx)
        assertTrue(dragDriver.up(20L).isEmpty())
        val verticalDriver = PlayerGestureTestDriver()
        verticalDriver.down(50f, 100f, 0L)
        verticalDriver.move(52f, 130f, 20L)
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustCancel), verticalDriver.engine.reset())
        assertNull(verticalDriver.state.verticalTarget)
        assertEquals(PlayerGestureUiState.Phase.IDLE, verticalDriver.state.phase)
        val speedDriver = PlayerGestureTestDriver()
        speedDriver.longPressEnter(150f, 100f, 0L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), speedDriver.engine.reset())
        assertNull(speedDriver.state.temporarySpeed)
        assertEquals(PlayerGestureUiState.Phase.IDLE, speedDriver.state.phase)
    }

    @Test
    fun reset_releasesLockedSpeedAloneAndDuringReadjust() {
        val lockedDriver = PlayerGestureTestDriver()
        lockedDriver.longPressEnter(150f, 100f, 0L)
        lockedDriver.move(150f, 130f, 300L)
        lockedDriver.advance(800L)
        lockedDriver.up(850L)
        assertEquals(listOf(PlayerGestureEffect.LockedSpeedReleased), lockedDriver.engine.reset())
        assertEquals(PlayerGestureUiState.Phase.IDLE, lockedDriver.state.phase)
        assertNull(lockedDriver.state.lockedSpeed)
        assertEquals(0f, lockedDriver.state.lockProgress, 0f)
        assertEquals(false, lockedDriver.state.lockCompleted)
        val readjustDriver = PlayerGestureTestDriver()
        readjustDriver.longPressEnter(150f, 100f, 0L)
        readjustDriver.move(150f, 130f, 300L)
        readjustDriver.advance(800L)
        readjustDriver.up(850L)
        readjustDriver.down(150f, 100f, 1_000L)
        readjustDriver.advance(1_250L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedCancel, PlayerGestureEffect.LockedSpeedReleased),
            readjustDriver.engine.reset(),
        )
        assertEquals(PlayerGestureUiState.Phase.IDLE, readjustDriver.state.phase)
        assertNull(readjustDriver.state.lockedSpeed)
        assertNull(readjustDriver.state.temporarySpeed)
    }

    @Test
    fun longPressDisabled_ignoresLongPressButKeepsStepSeek() {
        val driver = PlayerGestureTestDriver(PlayerGestureConfig(longPressSpeedEnabled = false))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 0L))
        assertTrue(driver.advance(250L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.up(300L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        val stepDriver = PlayerGestureTestDriver(PlayerGestureConfig(longPressSpeedEnabled = false))
        stepDriver.tap(50f, 100f, 0L, 40L)
        stepDriver.down(50f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.StepSeekEnter), stepDriver.advance(350L))
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, stepDriver.state.phase)
    }

    @Test
    fun reset_clearsStepSeekAccumulationAndPendingTap() {
        val stepDriver = PlayerGestureTestDriver()
        stepDriver.tap(50f, 100f, 0L, 40L)
        stepDriver.down(50f, 100f, 100L)
        stepDriver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.StepSeekExit), stepDriver.engine.reset())
        assertEquals(PlayerGestureUiState.Phase.IDLE, stepDriver.state.phase)
        assertEquals(0L, stepDriver.state.seekAccumulatedMs)
        assertNull(stepDriver.engine.nextDeadlineMs())
        val accumulationDriver = PlayerGestureTestDriver()
        accumulationDriver.doubleTap(50f, 0L, 40L, 80L, 40L)
        assertTrue(accumulationDriver.engine.reset().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, accumulationDriver.state.phase)
        assertEquals(0L, accumulationDriver.state.seekAccumulatedMs)
        val pendingDriver = PlayerGestureTestDriver()
        pendingDriver.tap(50f, 100f, 0L, 40L)
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, pendingDriver.state.phase)
        assertTrue(pendingDriver.engine.reset().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, pendingDriver.state.phase)
        assertNull(pendingDriver.engine.nextDeadlineMs())
        assertTrue(pendingDriver.advance(300L).isEmpty())
        assertTrue(pendingDriver.tap(50f, 100f, 310L, 350L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, pendingDriver.state.phase)
        assertEquals(600L, pendingDriver.engine.nextDeadlineMs())
        assertTrue(pendingDriver.advance(599L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), pendingDriver.advance(600L))
        val candidateDriver = PlayerGestureTestDriver()
        assertTrue(candidateDriver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), candidateDriver.down(150f, 100f, 100L))
        assertTrue(candidateDriver.engine.reset().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, candidateDriver.state.phase)
        assertNull(candidateDriver.engine.nextDeadlineMs())
        assertTrue(candidateDriver.advance(1_000L).isEmpty())
    }
}
