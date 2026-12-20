/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState、VerticalAdjustTarget 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureDragTest（touchSlop 后横向进度拖动与提交、关闭横向不回落纵向、左亮度/右音量/中区不响应、第二指与系统取消回滚、忽略多指与清理测试）
[POS]: ui/player/gesture 的非长按既有手势单元测试。覆盖拖动方向判定、取消效果与多指忽略。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureDragTest {
    @Test
    fun horizontalDrag_beginsAfterTouchSlopAndCommits() {
        val driver = PlayerGestureTestDriver()
        driver.down(50f, 100f, 0L)
        assertTrue(driver.move(60f, 100f, 10L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.DragSeekStart, PlayerGestureEffect.DragSeekMove(20f)),
            driver.move(70f, 101f, 20L),
        )
        assertEquals(PlayerGestureUiState.Phase.DRAG_SEEK, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.DragSeekMove(40f)), driver.move(90f, 105f, 30L))
        assertEquals(listOf(PlayerGestureEffect.DragSeekCommit), driver.up(40L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.pointerXPx)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun horizontalDragDisabled_ignoresHorizontalButKeepsVertical() {
        val ignoredDriver = PlayerGestureTestDriver(PlayerGestureConfig(horizontalSeekEnabled = false))
        ignoredDriver.down(50f, 100f, 0L)
        assertTrue(ignoredDriver.move(80f, 102f, 20L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, ignoredDriver.state.phase)
        assertTrue(ignoredDriver.move(110f, 160f, 30L).isEmpty())
        assertTrue(ignoredDriver.up(40L).isEmpty())
        val verticalDriver = PlayerGestureTestDriver(PlayerGestureConfig(horizontalSeekEnabled = false))
        verticalDriver.down(50f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.VerticalAdjustStart(VerticalAdjustTarget.BRIGHTNESS), PlayerGestureEffect.VerticalAdjustMove(30f)),
            verticalDriver.move(52f, 130f, 20L),
        )
        assertEquals(PlayerGestureUiState.Phase.VERTICAL_ADJUST, verticalDriver.state.phase)
    }

    @Test
    fun verticalDrag_mapsLeftToBrightnessRightToVolumeAndCenterToNothing() {
        val leftDriver = PlayerGestureTestDriver()
        leftDriver.down(50f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.VerticalAdjustStart(VerticalAdjustTarget.BRIGHTNESS), PlayerGestureEffect.VerticalAdjustMove(30f)),
            leftDriver.move(52f, 130f, 20L),
        )
        assertEquals(VerticalAdjustTarget.BRIGHTNESS, leftDriver.state.verticalTarget)
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustMove(50f)), leftDriver.move(55f, 150f, 30L))
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustEnd), leftDriver.up(40L))
        assertNull(leftDriver.state.verticalTarget)
        assertEquals(PlayerGestureUiState.Phase.IDLE, leftDriver.state.phase)
        val rightDriver = PlayerGestureTestDriver()
        rightDriver.down(250f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.VerticalAdjustStart(VerticalAdjustTarget.VOLUME), PlayerGestureEffect.VerticalAdjustMove(30f)),
            rightDriver.move(249f, 130f, 20L),
        )
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustEnd), rightDriver.up(40L))
        val centerDriver = PlayerGestureTestDriver()
        centerDriver.down(150f, 100f, 0L)
        assertTrue(centerDriver.move(151f, 130f, 20L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, centerDriver.state.phase)
        assertTrue(centerDriver.up(40L).isEmpty())
    }

    @Test
    fun touchSlopNotExceeded_remainsTap() {
        val driver = PlayerGestureTestDriver()
        driver.down(50f, 100f, 0L)
        assertTrue(driver.move(60f, 100f, 10L).isEmpty())
        assertTrue(driver.move(50f, 112f, 15L).isEmpty())
        assertTrue(driver.move(66f, 100f, 20L).isEmpty())
        assertTrue(driver.up(40L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(290L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(289L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(290L))
    }

    @Test
    fun secondFinger_rollsBackDragAndIgnoresUntilUpOrCancel() {
        val dragDriver = PlayerGestureTestDriver()
        dragDriver.down(50f, 100f, 0L)
        dragDriver.move(80f, 100f, 10L)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCancel), dragDriver.down(120f, 100f, 20L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, dragDriver.state.phase)
        assertNull(dragDriver.state.pointerXPx)
        assertTrue(dragDriver.move(130f, 100f, 30L).isEmpty())
        assertTrue(dragDriver.up(40L).isEmpty())
        assertTrue(dragDriver.advance(100L).isEmpty())
        val cancelDriver = PlayerGestureTestDriver()
        cancelDriver.down(50f, 100f, 0L)
        cancelDriver.move(80f, 100f, 10L)
        cancelDriver.down(120f, 100f, 20L)
        assertTrue(cancelDriver.cancel().isEmpty())
        assertTrue(cancelDriver.up(40L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, cancelDriver.state.phase)
    }

    @Test
    fun secondFinger_rollsBackVerticalAndTemporarySpeed() {
        val verticalDriver = PlayerGestureTestDriver()
        verticalDriver.down(50f, 100f, 0L)
        verticalDriver.move(52f, 130f, 20L)
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustCancel), verticalDriver.down(52f, 130f, 25L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, verticalDriver.state.phase)
        assertTrue(verticalDriver.up(30L).isEmpty())
        val speedDriver = PlayerGestureTestDriver()
        speedDriver.longPressEnter(150f, 100f, 0L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), speedDriver.down(150f, 100f, 100L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, speedDriver.state.phase)
        assertNull(speedDriver.state.temporarySpeed)
        assertTrue(speedDriver.up(150L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, speedDriver.state.phase)
    }

    @Test
    fun systemCancel_rollsBackDragVerticalAndSpeed() {
        val idleDriver = PlayerGestureTestDriver()
        idleDriver.down(150f, 100f, 0L)
        assertTrue(idleDriver.cancel().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, idleDriver.state.phase)
        assertNull(idleDriver.state.pointerXPx)
        val dragDriver = PlayerGestureTestDriver()
        dragDriver.down(50f, 100f, 0L)
        dragDriver.move(80f, 100f, 10L)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCancel), dragDriver.cancel())
        assertEquals(PlayerGestureUiState.Phase.IDLE, dragDriver.state.phase)
        assertTrue(dragDriver.up(40L).isEmpty())
        val verticalDriver = PlayerGestureTestDriver()
        verticalDriver.down(250f, 100f, 0L)
        verticalDriver.move(250f, 130f, 20L)
        assertEquals(listOf(PlayerGestureEffect.VerticalAdjustCancel), verticalDriver.cancel())
        assertEquals(PlayerGestureUiState.Phase.IDLE, verticalDriver.state.phase)
        val speedDriver = PlayerGestureTestDriver()
        speedDriver.longPressEnter(150f, 100f, 0L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), speedDriver.cancel())
        assertEquals(PlayerGestureUiState.Phase.IDLE, speedDriver.state.phase)
        assertNull(speedDriver.state.temporarySpeed)
        assertTrue(speedDriver.cancel().isEmpty())
    }

    @Test
    fun cancel_cleansUpStepSeekAndAccumulation() {
        val stepDriver = PlayerGestureTestDriver()
        stepDriver.tap(50f, 100f, 0L, 40L)
        stepDriver.down(50f, 100f, 100L)
        stepDriver.advance(350L)
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, stepDriver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.StepSeekExit), stepDriver.cancel())
        assertEquals(PlayerGestureUiState.Phase.IDLE, stepDriver.state.phase)
        assertEquals(0L, stepDriver.state.seekAccumulatedMs)
        assertNull(stepDriver.engine.nextDeadlineMs())
        val accumulationDriver = PlayerGestureTestDriver()
        accumulationDriver.doubleTap(50f, 0L, 40L, 80L, 40L)
        accumulationDriver.down(50f, 100f, 400L)
        assertTrue(accumulationDriver.cancel().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, accumulationDriver.state.phase)
        assertEquals(0L, accumulationDriver.state.seekAccumulatedMs)
        assertNull(accumulationDriver.engine.nextDeadlineMs())
    }
}
