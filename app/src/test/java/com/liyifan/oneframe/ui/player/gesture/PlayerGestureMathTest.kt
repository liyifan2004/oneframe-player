/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureSpeedMath、StepSeekSchedule、PlayerGestureTuning、PlayerGestureEngine、PlayerGestureConfig、PlayerGestureGeometry
[OUTPUT]: 导出 PlayerGestureMathTest（不倒退初始倍率、档位换算、加速序列、默认常量与引擎初始态测试）
[POS]: ui/player/gesture 的纯计算与初始状态单元测试。覆盖进入倍率夹取、48dp 档位向零截断与 0.5 吸附、加速间隔表读取及契约默认值。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureMathTest {
    @Test
    fun entrySpeed_takesHighestAndClampsToRange() {
        assertEquals(2f, PlayerGestureSpeedMath.entrySpeed(PlayerGestureConfig(), null), 0f)
        assertEquals(
            2.5f,
            PlayerGestureSpeedMath.entrySpeed(PlayerGestureConfig(currentSpeed = 2.5f), null),
            0f,
        )
        assertEquals(
            2f,
            PlayerGestureSpeedMath.entrySpeed(PlayerGestureConfig(currentSpeed = 0.75f), null),
            0f,
        )
        assertEquals(
            4f,
            PlayerGestureSpeedMath.entrySpeed(PlayerGestureConfig(longPressSpeed = 6f), null),
            0f,
        )
        assertEquals(
            0.5f,
            PlayerGestureSpeedMath.entrySpeed(
                PlayerGestureConfig(longPressSpeed = 0.25f, currentSpeed = 0.25f),
                null,
            ),
            0f,
        )
        assertEquals(
            3.5f,
            PlayerGestureSpeedMath.entrySpeed(PlayerGestureConfig(currentSpeed = 1f), 3.5f),
            0f,
        )
    }

    @Test
    fun slotsForDx_truncatesTowardZeroSymmetrically() {
        assertEquals(0, PlayerGestureSpeedMath.slotsForDx(47.9f, 48f))
        assertEquals(1, PlayerGestureSpeedMath.slotsForDx(48f, 48f))
        assertEquals(1, PlayerGestureSpeedMath.slotsForDx(95.9f, 48f))
        assertEquals(-1, PlayerGestureSpeedMath.slotsForDx(-48f, 48f))
        assertEquals(-1, PlayerGestureSpeedMath.slotsForDx(-95.9f, 48f))
        assertEquals(0, PlayerGestureSpeedMath.slotsForDx(48f, 0f))
    }

    @Test
    fun adjustedSpeed_snapsToHalfStepAndClamps() {
        assertEquals(2.5f, PlayerGestureSpeedMath.adjustedSpeed(2f, 1), 0f)
        assertEquals(1.5f, PlayerGestureSpeedMath.adjustedSpeed(2f, -1), 0f)
        assertEquals(4f, PlayerGestureSpeedMath.adjustedSpeed(2f, 10), 0f)
        assertEquals(0.5f, PlayerGestureSpeedMath.adjustedSpeed(2f, -10), 0f)
        assertEquals(1.7f, PlayerGestureSpeedMath.adjustedSpeed(1.7f, 0), 0f)
        assertEquals(2f, PlayerGestureSpeedMath.adjustedSpeed(1.7f, 1), 0f)
        assertEquals(0.5f, PlayerGestureSpeedMath.adjustedSpeed(0.5f, -3), 0f)
    }

    @Test
    fun stepSeekSchedule_readsIntervalSequenceAndCaps() {
        assertEquals(500L, StepSeekSchedule.firstDueDelayMs())
        assertEquals(300L, StepSeekSchedule.intervalAfterTick(1))
        assertEquals(200L, StepSeekSchedule.intervalAfterTick(2))
        assertEquals(150L, StepSeekSchedule.intervalAfterTick(3))
        assertEquals(120L, StepSeekSchedule.intervalAfterTick(4))
        assertEquals(100L, StepSeekSchedule.intervalAfterTick(5))
        assertEquals(100L, StepSeekSchedule.intervalAfterTick(6))
        assertEquals(100L, StepSeekSchedule.intervalAfterTick(60))
        assertEquals(500L, StepSeekSchedule.intervalAfterTick(0))
    }

    @Test
    fun tuning_matchesContractDefaults() {
        assertEquals(200L, PlayerGestureTuning.TAP_CONTROLS_DELAY_MS)
        assertEquals(600L, PlayerGestureTuning.SEQUENCE_WINDOW_MS)
        assertEquals(250L, PlayerGestureTuning.LONG_PRESS_MS)
        assertEquals(1_200L, PlayerGestureTuning.ACCUMULATION_WINDOW_MS)
        assertEquals(1_000L, PlayerGestureTuning.STEP_SEEK_STEP_MS)
        assertEquals(12f, PlayerGestureTuning.SLIDE_DEADZONE_DP, 0f)
        assertEquals(48f, PlayerGestureTuning.SPEED_SLOT_DP, 0f)
        assertEquals(0.5f, PlayerGestureTuning.SPEED_STEP, 0f)
        assertEquals(0.5f, PlayerGestureTuning.SPEED_MIN, 0f)
        assertEquals(4f, PlayerGestureTuning.SPEED_MAX, 0f)
        assertEquals(500L, PlayerGestureTuning.LOCK_FILL_DURATION_MS)
        assertEquals(10_000L, PlayerGestureConfig().doubleTapForwardStepMs)
        assertEquals(5_000L, PlayerGestureConfig().doubleTapBackwardStepMs)
        assertEquals(2f, PlayerGestureConfig().longPressSpeed, 0f)
        assertEquals(1f, PlayerGestureConfig().currentSpeed, 0f)
        assertTrue(PlayerGestureConfig().horizontalSeekEnabled)
        assertTrue(PlayerGestureConfig().doubleTapSeekEnabled)
        assertTrue(PlayerGestureConfig().stepSeekEnabled)
        assertTrue(PlayerGestureConfig().longPressSpeedEnabled)
    }

    @Test
    fun engine_initialStateIsIdleWithoutDeadlineOrEffects() {
        val driver = PlayerGestureTestDriver()
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.state.temporarySpeed)
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertEquals(false, driver.state.lockCompleted)
        assertNull(driver.state.lockedSpeed)
        assertNull(driver.state.pointerXPx)
        assertNull(driver.state.pointerYPx)
        assertNull(driver.state.verticalTarget)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.engine.releaseLockedSpeed().isEmpty())
        assertTrue(driver.engine.reset().isEmpty())
        assertTrue(driver.advance(100L).isEmpty())
        assertTrue(driver.up(120L).isEmpty())
    }
}
