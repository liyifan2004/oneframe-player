/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureGeometry、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureSpeedTest（任意区域长按 250ms 进入默认 2.0×、确定性忽略当前倍速、48dp 档位与 0.5 吸附、0.5–4.0 夹取、密度换算、12dp 死区与上划取消测试）
[POS]: ui/player/gesture 的临时倍速调速单元测试。锁定进入前倍速、逐档触觉与方向换算。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureSpeedTest {
    @Test
    fun longPress_entersDefault2xAt250ms_andExitsOnRelease() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 0L))
        assertEquals(250L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(249L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), driver.advance(250L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertEquals(2f, driver.state.temporarySpeed)
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertEquals(false, driver.state.lockCompleted)
        assertNull(driver.state.lockedSpeed)
        assertEquals(150f, driver.state.pointerXPx)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(300L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.temporarySpeed)
        assertNull(driver.state.pointerXPx)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun longPress_worksInLeftAndRightRegions() {
        val leftDriver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), leftDriver.longPressEnter(50f, 100f, 0L))
        val rightDriver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), rightDriver.longPressEnter(250f, 100f, 0L))
    }

    @Test
    fun entrySpeed_isDeterministicLongPressSettingIgnoringCurrentSpeed() {
        val fastCurrent = PlayerGestureTestDriver(PlayerGestureConfig(currentSpeed = 3f))
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), fastCurrent.longPressEnter(150f, 100f, 0L))
        val slowCurrent = PlayerGestureTestDriver(PlayerGestureConfig(currentSpeed = 0.75f))
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), slowCurrent.longPressEnter(150f, 100f, 0L))
        val customSetting = PlayerGestureTestDriver(PlayerGestureConfig(longPressSpeed = 1.5f, currentSpeed = 3f))
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedEnter(1.5f)),
            customSetting.longPressEnter(150f, 100f, 0L),
        )
    }

    @Test
    fun horizontalDrag_snapsHalfStepsWith48dpSlotsAndHaptic() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(198f, 100f, 300L),
        )
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2f), PlayerGestureEffect.HapticTick),
            driver.move(174f, 100f, 310L),
        )
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(3f), PlayerGestureEffect.HapticTick),
            driver.move(246f, 100f, 320L),
        )
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(1.5f), PlayerGestureEffect.HapticTick),
            driver.move(102f, 100f, 330L),
        )
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2f), PlayerGestureEffect.HapticTick),
            driver.move(150f, 100f, 340L),
        )
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(350L))
    }

    @Test
    fun horizontalDrag_clampsToHalfAndFourWithoutExtraHaptic() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(4f), PlayerGestureEffect.HapticTick),
            driver.move(630f, 100f, 300L),
        )
        assertTrue(driver.move(800f, 100f, 310L).isEmpty())
        assertEquals(4f, driver.state.temporarySpeed)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(0.5f), PlayerGestureEffect.HapticTick),
            driver.move(-300f, 100f, 320L),
        )
        assertTrue(driver.move(-400f, 100f, 330L).isEmpty())
        assertEquals(0.5f, driver.state.temporarySpeed)
    }

    @Test
    fun horizontalDrag_scales48dpAnd12dpByDensity() {
        val geometry = PlayerGestureGeometry(widthPx = 300f, density = 2f, touchSlopPx = 16f)
        val driver = PlayerGestureTestDriver(geometry = geometry)
        driver.longPressEnter(150f, 100f, 0L)
        assertTrue(driver.move(245f, 100f, 300L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(246f, 100f, 310L),
        )
        assertTrue(driver.up(320L).isNotEmpty())
        val deadzoneDriver = PlayerGestureTestDriver(geometry = geometry)
        deadzoneDriver.longPressEnter(150f, 100f, 0L)
        assertTrue(deadzoneDriver.move(150f, 123f, 300L).isEmpty())
        assertEquals(0f, deadzoneDriver.state.lockProgress, 0f)
        assertNull(deadzoneDriver.engine.nextDeadlineMs())
        assertTrue(deadzoneDriver.move(150f, 124f, 310L).isEmpty())
        assertEquals(810L, deadzoneDriver.engine.nextDeadlineMs())
    }

    @Test
    fun deadzone12dp_blocksMicroMovesAndVerticalSlides() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertTrue(driver.move(150f, 111f, 300L).isEmpty())
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.move(150f, 89f, 310L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertTrue(driver.move(150f, 100f, 320L).isEmpty())
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(198f, 100f, 330L),
        )
        assertTrue(driver.move(198f, 105f, 340L).isEmpty())
        assertEquals(2.5f, driver.state.temporarySpeed)
        assertEquals(0f, driver.state.lockProgress, 0f)
        assertTrue(driver.move(198f, 112f, 350L).isEmpty())
        assertEquals(850L, driver.engine.nextDeadlineMs())
        assertTrue(driver.move(198f, 112f, 400L).isEmpty())
        assertEquals(0.1f, driver.state.lockProgress, 0.001f)
    }

    @Test
    fun upSwipe_cancelsTemporarySpeedAndIgnoresRest() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        assertEquals(
            listOf(PlayerGestureEffect.TemporarySpeedChange(2.5f), PlayerGestureEffect.HapticTick),
            driver.move(198f, 100f, 300L),
        )
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedCancel), driver.move(198f, 50f, 400L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.temporarySpeed)
        assertNull(driver.state.pointerXPx)
        assertTrue(driver.move(198f, 10f, 450L).isEmpty())
        assertTrue(driver.up(460L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
    }
}
