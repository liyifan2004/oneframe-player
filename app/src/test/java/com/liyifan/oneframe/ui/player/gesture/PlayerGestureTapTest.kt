/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState 与测试驱动 PlayerGestureTestDriver
[OUTPUT]: 导出 PlayerGestureTapTest（全区域单击抬起后 250ms 延迟与提前零 ToggleControls、待定窗口内第二击双击与零 ToggleControls、窗口内第二按保持分流逐秒位移/临时倍速、单击生效后 +300/500/1000ms 全新单击与 250ms 边界、600ms 序列窗口长按分流与中区/换区回退临时倍速、待定窗口第二按的拖动/取消/第二指清理、按下触觉主指针一次/第二指零次、nextDeadlineMs 追踪测试）
[POS]: ui/player/gesture 的单击与双击判定单元测试。锁定全区域 250ms 待定单击、双击资格失效与按下瞬时触觉语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureTapTest {
    @Test
    fun leftSingleTap_isDeferred250msThenTogglesControls() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 0L))
        assertEquals(50f, driver.state.pointerXPx)
        assertEquals(100f, driver.state.pointerYPx)
        assertTrue(driver.up(50L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertNull(driver.state.pointerXPx)
        assertEquals(300L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(299L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(300L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
    }

    @Test
    fun allZones_singleTapTogglesOnlyAfter250msAndNeverBefore() {
        for (x in listOf(50f, 150f, 250f)) {
            val driver = PlayerGestureTestDriver()
            val pressed = driver.down(x, 100f, 0L)
            assertEquals("主指针按下须立即发出一次 HapticPress", listOf(PlayerGestureEffect.HapticPress), pressed)
            assertTrue(driver.up(40L).isEmpty())
            assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
            assertEquals(290L, driver.engine.nextDeadlineMs())
            assertTrue(driver.advance(289L).isEmpty())
            assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
            assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(290L))
            assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
            assertNull(driver.engine.nextDeadlineMs())
            assertTrue(driver.advance(1_000L).isEmpty())
        }
    }

    @Test
    fun secondDownWithinWindow_centerResolvesDoubleTapPlayPauseWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        val tapEffects = driver.tap(150f, 100f, 0L, 30L)
        assertTrue(tapEffects.isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        val downEffects = driver.down(150f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), downEffects)
        val upEffects = driver.up(130L)
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), upEffects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(0L, driver.state.seekAccumulatedMs)
        assertTrue(driver.advance(1_000L).isEmpty())
        val allEffects = tapEffects + downEffects + upEffects
        assertTrue("双击不得发出 ToggleControls", allEffects.none { it == PlayerGestureEffect.ToggleControls })
    }

    @Test
    fun secondDownWithinWindow_leftResolvesDoubleTapSeekAndAccumulationWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        val downEffects = driver.down(50f, 100f, 120L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), downEffects)
        val upEffects = driver.up(160L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(-5_000L, -5_000L), PlayerGestureEffect.HapticTick), upEffects)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(-5_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_361L, driver.engine.nextDeadlineMs())
        assertNull(driver.state.pointerXPx)
        assertTrue(driver.advance(300L).isEmpty())
        assertTrue(
            "窗口内双击不得发出 ToggleControls",
            (downEffects + upEffects).none { it == PlayerGestureEffect.ToggleControls },
        )
    }

    @Test
    fun rightDoubleTap_forwardsTenSecondsWithHaptic() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(250f, 100f, 0L, 30L).isEmpty())
        val downEffects = driver.down(250f, 100f, 90L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), downEffects)
        val upEffects = driver.up(130L)
        assertEquals(listOf(PlayerGestureEffect.SeekBy(10_000L, 10_000L), PlayerGestureEffect.HapticTick), upEffects)
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, driver.state.phase)
        assertEquals(10_000L, driver.state.seekAccumulatedMs)
        assertEquals(1_331L, driver.engine.nextDeadlineMs())
        assertTrue((downEffects + upEffects).none { it == PlayerGestureEffect.ToggleControls })
    }

    @Test
    fun doubleTap_usesConfiguredStepSizes() {
        val config = PlayerGestureConfig(doubleTapForwardStepMs = 7_000L, doubleTapBackwardStepMs = 3_000L)
        val leftDriver = PlayerGestureTestDriver(config)
        assertTrue(leftDriver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), leftDriver.down(50f, 100f, 120L))
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-3_000L, -3_000L), PlayerGestureEffect.HapticTick),
            leftDriver.up(160L),
        )
        val rightDriver = PlayerGestureTestDriver(config)
        assertTrue(rightDriver.tap(250f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), rightDriver.down(250f, 100f, 120L))
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(7_000L, 7_000L), PlayerGestureEffect.HapticTick),
            rightDriver.up(160L),
        )
    }

    @Test
    fun disabledDoubleTapSeek_turnsSideSecondTapIntoSingleTapButKeepsCenterPlayPause() {
        val config = PlayerGestureConfig(doubleTapSeekEnabled = false)
        val leftDriver = PlayerGestureTestDriver(config)
        assertTrue(leftDriver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), leftDriver.down(50f, 100f, 120L))
        assertTrue(leftDriver.up(160L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, leftDriver.state.phase)
        assertEquals(410L, leftDriver.engine.nextDeadlineMs())
        assertTrue(leftDriver.advance(409L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), leftDriver.advance(410L))
        val centerDriver = PlayerGestureTestDriver(config)
        assertTrue(centerDriver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), centerDriver.down(150f, 100f, 100L))
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), centerDriver.up(130L))
    }

    @Test
    fun secondDownHeldWithinWindow_leftEntersStepSeekWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        val allEffects = mutableListOf<PlayerGestureEffect>()
        allEffects += driver.tap(50f, 100f, 0L, 40L)
        val downEffects = driver.down(50f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), downEffects)
        allEffects += downEffects
        assertEquals(350L, driver.engine.nextDeadlineMs())
        allEffects += driver.advance(349L)
        val enterEffects = driver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.StepSeekEnter), enterEffects)
        allEffects += enterEffects
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, driver.state.phase)
        assertEquals(600L, driver.engine.nextDeadlineMs())
        allEffects += driver.advance(550L)
        val tickEffects = driver.advance(600L)
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-1_000L, -1_000L), PlayerGestureEffect.HapticTick),
            tickEffects,
        )
        allEffects += tickEffects
        allEffects += driver.up(650L)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertTrue(
            "窗口内第二次按下保持进入逐秒位移不得发出 ToggleControls：$allEffects",
            allEffects.none { it == PlayerGestureEffect.ToggleControls },
        )
    }

    @Test
    fun secondDownHeldWithinWindow_centerEntersTemporarySpeedWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        val allEffects = mutableListOf<PlayerGestureEffect>()
        allEffects += driver.tap(150f, 100f, 0L, 30L)
        val downEffects = driver.down(150f, 100f, 100L)
        assertEquals(listOf(PlayerGestureEffect.HapticPress), downEffects)
        allEffects += downEffects
        allEffects += driver.advance(349L)
        val speedEffects = driver.advance(350L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), speedEffects)
        allEffects += speedEffects
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        val upEffects = driver.up(400L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), upEffects)
        allEffects += upEffects
        assertTrue(
            "窗口内第二次按下保持进入临时倍速不得发出 ToggleControls：$allEffects",
            allEffects.none { it == PlayerGestureEffect.ToggleControls },
        )
    }

    @Test
    fun afterSingleTapFires_nextClickAt300_500_1000msAfterFireIsFreshSingleTapNeverDoubleTap() {
        val zoneXs = listOf(50f, 150f, 250f)
        val gapsAfterFireMs = listOf(300L, 500L, 1_000L)
        val fireAtMs = 290L
        for (x in zoneXs) {
            for (gapMs in gapsAfterFireMs) {
                val driver = PlayerGestureTestDriver()
                assertTrue(driver.tap(x, 100f, 0L, 40L).isEmpty())
                assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(fireAtMs))
                assertNull(driver.engine.nextDeadlineMs())
                val nextDownMs = fireAtMs + gapMs
                val secondEffects = mutableListOf<PlayerGestureEffect>()
                secondEffects += driver.down(x, 100f, nextDownMs)
                secondEffects += driver.up(nextDownMs + 30L)
                assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
                assertEquals(nextDownMs + 30L + 250L, driver.engine.nextDeadlineMs())
                secondEffects += driver.advance(nextDownMs + 30L + 249L)
                assertTrue(
                    "单击生效后 +${gapMs}ms 的点击（x=$x）不得判双击或位移：$secondEffects",
                    secondEffects.none {
                        it == PlayerGestureEffect.ToggleControls ||
                            it == PlayerGestureEffect.TogglePlayPause ||
                            it is PlayerGestureEffect.SeekBy
                    },
                )
                assertEquals(listOf(PlayerGestureEffect.HapticPress), secondEffects)
                assertEquals(
                    "全新单击须在新窗口到期后发出 ToggleControls",
                    listOf(PlayerGestureEffect.ToggleControls),
                    driver.advance(nextDownMs + 30L + 250L),
                )
            }
        }
    }

    @Test
    fun secondDownOneMsBeforePendingDeadline_isDoubleTapWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 279L))
        assertEquals(listOf(PlayerGestureEffect.TogglePlayPause), driver.up(310L))
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(600L).isEmpty())
    }

    @Test
    fun secondDownAtPendingDeadline_firesSingleTapThenStartsFreshSingleTap() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(150f, 100f, 0L, 30L).isEmpty())
        val downEffects = driver.down(150f, 100f, 280L)
        assertEquals(
            listOf(PlayerGestureEffect.ToggleControls, PlayerGestureEffect.HapticPress),
            downEffects,
        )
        assertTrue(driver.up(310L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(560L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(559L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(560L))
    }

    @Test
    fun afterSingleTapFires_sameZoneHoldWithin600msStillEntersStepSeek() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(290L))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 340L))
        assertTrue(driver.advance(589L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.StepSeekEnter), driver.advance(590L))
        assertEquals(PlayerGestureUiState.Phase.STEP_SEEK, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.StepSeekExit), driver.up(650L))
    }

    @Test
    fun afterSingleTapFires_sameZoneHoldBeyond600msBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(290L))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 641L))
        assertTrue(driver.advance(890L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), driver.advance(891L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(950L))
    }

    @Test
    fun pressHaptic_firesOnceForEachPrimaryDownAndNeverForSecondFinger() {
        val driver = PlayerGestureTestDriver()
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 0L))
        assertTrue(driver.up(40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 100L))
        val secondFingerEffects = driver.down(120f, 100f, 110L)
        assertTrue(
            "第二指按下不得触发 HapticPress：$secondFingerEffects",
            secondFingerEffects.none { it == PlayerGestureEffect.HapticPress },
        )
        assertTrue(driver.up(120L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 200L))
        val holdEffects = driver.advance(450L)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), holdEffects)
        assertTrue(holdEffects.none { it == PlayerGestureEffect.HapticPress })
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(500L))
    }

    @Test
    fun pendingWindowSecondDownThenDrag_cancelsSingleTapWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 100L))
        assertEquals(
            listOf(PlayerGestureEffect.DragSeekStart, PlayerGestureEffect.DragSeekMove(30f)),
            driver.move(80f, 100f, 120L),
        )
        assertEquals(PlayerGestureUiState.Phase.DRAG_SEEK, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.DragSeekCommit), driver.up(160L))
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(1_000L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertTrue(driver.tap(50f, 100f, 1_100L, 1_130L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertEquals(1_380L, driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(1_380L))
    }

    @Test
    fun pendingWindowSecondDownThenCancel_clearsDoubleTapCandidateWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 100L))
        assertTrue(driver.cancel().isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(600L).isEmpty())
        assertTrue(driver.tap(150f, 100f, 700L, 730L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertTrue(driver.advance(979L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(980L))
    }

    @Test
    fun pendingWindowSecondDownThenSecondFinger_ignoresPressWithZeroToggleControls() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 100L))
        val secondFingerEffects = driver.down(120f, 100f, 110L)
        assertTrue(
            "第二指按下不得发出 HapticPress 或任何效果：$secondFingerEffects",
            secondFingerEffects.isEmpty(),
        )
        assertTrue(driver.up(150L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(600L).isEmpty())
        assertTrue(driver.tap(50f, 100f, 700L, 730L).isEmpty())
        assertEquals(PlayerGestureUiState.Phase.PENDING_TAP, driver.state.phase)
        assertTrue(driver.advance(979L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(980L))
    }

    @Test
    fun afterSingleTapFires_centerHoldWithin600msBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(150f, 100f, 0L, 30L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(280L))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(150f, 100f, 330L))
        assertTrue(driver.advance(579L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), driver.advance(580L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedExit), driver.up(650L))
    }

    @Test
    fun afterSingleTapFires_differentZoneHoldBecomesTemporarySpeed() {
        val driver = PlayerGestureTestDriver()
        assertTrue(driver.tap(50f, 100f, 0L, 40L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.ToggleControls), driver.advance(290L))
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(250f, 100f, 340L))
        assertTrue(driver.advance(589L).isEmpty())
        assertEquals(listOf(PlayerGestureEffect.TemporarySpeedEnter(2f)), driver.advance(590L))
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, driver.state.phase)
    }

    @Test
    fun nextDeadlineMs_tracksPendingTapSecondPressAndClearsOnFire() {
        val driver = PlayerGestureTestDriver()
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 100L))
        assertEquals(350L, driver.engine.nextDeadlineMs())
        assertTrue(driver.up(140L).isEmpty())
        assertEquals(390L, driver.engine.nextDeadlineMs())
        assertEquals(listOf(PlayerGestureEffect.HapticPress), driver.down(50f, 100f, 200L))
        assertEquals(450L, driver.engine.nextDeadlineMs())
        assertEquals(
            listOf(PlayerGestureEffect.SeekBy(-5_000L, -5_000L), PlayerGestureEffect.HapticTick),
            driver.up(220L),
        )
        assertEquals(1_421L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(1_420L).isEmpty())
        assertEquals(1_421L, driver.engine.nextDeadlineMs())
        assertTrue(driver.advance(1_421L).isEmpty())
        assertNull(driver.engine.nextDeadlineMs())
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
    }
}
