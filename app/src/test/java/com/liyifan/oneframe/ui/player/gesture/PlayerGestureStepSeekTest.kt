/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureStepSeekTest（单击后长按逐秒位移的起步 0.5s 与 0.3/0.2/0.15/0.12/0.10s 加速封顶、左右方向、跨帧补发、600ms 窗口边界与换区、关闭开关与移动忽略测试）
[POS]: ui/player/gesture 的逐秒位移单元测试。锁定节奏表、HUD 累计位移符号、松手即停与序列窗口分流。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureStepSeekTest {
    @Test
    fun leftStepSeek_acceleratesFrom500msTo100msCap() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        assertTrue(driver.advance(349L).isEmpty())
        assertTrue(driver.advance(350L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertEquals(600L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(599L).isEmpty())
        assertSeekTick(driver.advance(600L), -1_000L, -1_000L, driver, 900L)
        assertSeekTick(driver.advance(900L), -1_000L, -2_000L, driver, 1_100L)
        assertSeekTick(driver.advance(1_100L), -1_000L, -3_000L, driver, 1_250L)
        assertSeekTick(driver.advance(1_250L), -1_000L, -4_000L, driver, 1_370L)
        assertSeekTick(driver.advance(1_370L), -1_000L, -5_000L, driver, 1_470L)
        assertSeekTick(driver.advance(1_470L), -1_000L, -6_000L, driver, 1_570L)
        assertSeekTick(driver.advance(1_570L), -1_000L, -7_000L, driver, 1_670L)
        assertSeekTick(driver.advance(1_670L), -1_000L, -8_000L, driver, 1_770L)
    }

    @Test
    fun rightStepSeek_forwardsOneSecondPerTickAndStopsOnUp() {
        val driver = PlayerGestureTestDriver()
        driver.tap(250f, 100f, 0L, 40L)
        driver.down(250f, 100f, 100L)
        driver.advance(350L)
        val effects = driver.advance(600L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(1_000L, 1_000L), PlayerGestureEffect.HapticTick), effects)
        assertEquals(1_000L, driver.state.seekAccumulatedMs)
        assertTrue(driver.up(700L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun stepSeek_singleAdvanceEmitsAllMissedTicks() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        val effects = driver.advance(900L)
        assertEquals(
            listOf(
                PlayerGestureEffect.SeekBy(-1_000L, -1_000L),
                PlayerGestureEffect.HapticTick,
                PlayerGestureEffect.SeekBy(-1_000L, -2_000L),
                PlayerGestureEffect.HapticTick,
            ),
            effects,
        )
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, driver.state.phase)
        assertEquals(1_100L, driver.engine.nextDeadlineMs())
    }

    @Test
    fun stepSeek_upAtTickDeadlineEmitsTickThenStops() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        driver.advance(350L)
        val effects = driver.up(600L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(-1_000L, -1_000L), PlayerGestureEffect.HapticTick), effects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun stepSeek_secondPressAt600msBoundaryStillEntersStepSeek() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 640L)
        assertTrue(driver.advance(890L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, driver.state.phase)
        assertEquals(1_140L, driver.engine.nextDeadlineMs())
    }

    @Test
    fun stepSeek_secondPressAfter600msBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 641L)
        val effects = driver.advance(891L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), effects)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
    }

    @Test
    fun stepSeek_differentZoneSecondPressBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(250f, 100f, 100L)
        val effects = driver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), effects)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
    }

    @Test
    fun stepSeek_centerSecondHoldBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.tap(150f, 100f, 0L, 30L))
        driver.down(150f, 100f, 100L)
        val effects = driver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), effects)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
    }

    @Test
    fun stepSeekDisabled_treatsSecondHoldAsTemporarySpeed() {
        val driver = PlayerGestureTestDriver(PlayerGestureConfig(stepSeekEnabled = false))
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        val effects = driver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), effects)
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
    }

    @Test
    fun stepSeek_moveDuringStepSeekIsIgnored() {
        val driver = PlayerGestureTestDriver()
        driver.tap(50f, 100f, 0L, 40L)
        driver.down(50f, 100f, 100L)
        driver.advance(350L)
        assertTrue(driver.move(150f, 150f, 500L).isEmpty())
        assertEquals(150f, driver.state.pointerXPx)
        assertEquals(150f, driver.state.pointerYPx)
        assertSeekTick(driver.advance(600L), -1_000L, -1_000L, driver, 900L)
        assertTrue(driver.up(650L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }

    private fun assertSeekTick(
        effects: List<PlayerGestureEffect>,
        deltaMs: Long,
        accumulatedMs: Long,
        driver: PlayerGestureTestDriver,
        nextDeadlineMs: Long,
    ) {
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(deltaMs, accumulatedMs), PlayerGestureEffect.HapticTick),
            effects,
        )
        assertEquals(accumulatedMs, driver.state.seekAccumulatedMs)
        assertEquals(nextDeadlineMs, driver.engine.nextDeadlineMs())
    }
}
