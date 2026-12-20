/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureEffect、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureSpeedLockTest（下划 0.5s 圆环填充与锁定确认触觉、回死区/横向归零、松手保持、胶囊释放、锁定后再长按重新调速与取消/再锁定、指针忽略测试）
[POS]: ui/player/gesture 的临时倍速锁定单元测试。锁定倍速不落盘但常驻状态，重新进入时恒取设置长按倍率且退出时回到锁定倍速。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureSpeedLockTest {
    @Test
    fun lock_fillsRingIn500msLocksSpeedAndPersistsAfterUp() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(198f, 100f, 300L),
        )
        assertTrue(driver.move(198f, 120f, 400L).isEmpty())
        assertEquals(900L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(650L).isEmpty())
        assertEquals(0.5f, driver.state.lockProgress, 0.001f)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertEquals(900L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(899L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedLocked(2.5f), PlayerGestureEffect.HapticSelect),
            driver.advance(900L),
        )
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(2.5f, driver.state.lockedSpeed)
        assertNull(driver.state.temporarySpeed)
        assertEquals(1f, driver.state.lockProgress, 0f)
        assertEquals(true, driver.state.lockCompleted)
        assertNull(driver.state.pointerXPx)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.move(300f, 300f, 950L).isEmpty())
        assertTrue(driver.up(960L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(2.5f, driver.state.lockedSpeed)
    }

    @Test
    fun lock_ringResetsWhenFingerReturnsInsideDeadzone() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertTrue(driver.move(150f, 130f, 300L).isEmpty())
        assertTrue(driver.advance(550L).isEmpty())
        assertEquals(0.5f, driver.state.lockProgress, 0.001f)
        assertTrue(driver.move(150f, 105f, 560L).isEmpty())
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(700L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    @Test
    fun lock_ringResetsWhenSwitchingToHorizontalAdjust() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertTrue(driver.move(150f, 130f, 300L).isEmpty())
        assertTrue(driver.advance(550L).isEmpty())
        assertEquals(0.5f, driver.state.lockProgress, 0.001f)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(200f, 130f, 560L),
        )
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(600L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    @Test
    fun releaseLockedSpeed_emitsRestoreOnceAndClearsState() {
        val driver = lockedAt2500()
        assertEquals(listOf(PlayerGestureEffect.LockedSpeedReleased), driver.engine.releaseLockedSpeed())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.lockedSpeed)
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertEquals(false, driver.state.lockCompleted)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.engine.releaseLockedSpeed().isEmpty())
        val fingerDownDriver = PlayerGestureTestDriver()
        fingerDownDriver.longPressEnter(150f, 100f, 0L)
        fingerDownDriver.move(150f, 130f, 300L)
        fingerDownDriver.advance(800L)
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, fingerDownDriver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.LockedSpeedReleased), fingerDownDriver.engine.releaseLockedSpeed())
        assertEquals(PlayerGestureUiState.Phase.IDLE, fingerDownDriver.state.phase)
        assertTrue(fingerDownDriver.up(850L).isEmpty())
    }

    @Test
    fun reenterFromLocked_releaseWithoutLockRestoresLockedSpeed() {
        val driver = lockedAt2500()
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 2_000L))
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)),
            driver.advance(2_250L),
        )
        assertEquals(2f, driver.state.temporarySpeed)
        assertEquals(2.5f, driver.state.lockedSpeed)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(198f, 100f, 2_300L),
        )
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(2_400L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(2.5f, driver.state.lockedSpeed)
        assertNull(driver.state.temporarySpeed)
        assertEquals(1f, driver.state.lockProgress, 0f)
        assertEquals(true, driver.state.lockCompleted)
    }

    @Test
    fun reenterFromLocked_upSwipeCancelsBackToLockedSpeed() {
        val driver = lockedAt2500()
        driver.down(150f, 100f, 2_000L)
        driver.advance(2_250L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), driver.move(150f, 70f, 2_300L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(2.5f, driver.state.lockedSpeed)
        assertNull(driver.state.temporarySpeed)
        assertTrue(driver.up(2_400L).isEmpty())
        assertEquals(2.5f, driver.state.lockedSpeed)
    }

    @Test
    fun reenterFromLocked_canLockNewSpeed() {
        val driver = lockedAt2500()
        driver.down(150f, 100f, 2_000L)
        driver.advance(2_250L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(3f), PlayerGestureEffect.HapticTick),
            driver.move(246f, 100f, 2_300L),
        )
        assertTrue(driver.move(246f, 120f, 2_400L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedLocked(3f), PlayerGestureEffect.HapticSelect),
            driver.advance(2_900L),
        )
        assertTrue(driver.up(2_950L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(3f, driver.state.lockedSpeed)
    }

    @Test
    fun reenterFromLowerLocked_usesLongPressSpeedAndRestoresLowerLock() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(1.5f), PlayerGestureEffect.HapticTick),
            driver.move(102f, 100f, 300L),
        )
        assertTrue(driver.move(102f, 120f, 400L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedLocked(1.5f), PlayerGestureEffect.HapticSelect),
            driver.advance(900L),
        )
        driver.up(950L)
        assertEquals(1.5f, driver.state.lockedSpeed)
        driver.down(150f, 100f, 2_000L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)),
            driver.advance(2_250L),
        )
        assertEquals(2f, driver.state.temporarySpeed)
        assertEquals(1.5f, driver.state.lockedSpeed)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(2_400L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(1.5f, driver.state.lockedSpeed)
    }

    private fun lockedAt2500(): PlayerGestureTestDriver {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        driver.move(198f, 100f, 300L)
        driver.move(198f, 120f, 400L)
        driver.advance(900L)
        driver.up(950L)
        return driver
    }
}
