/*
[INPUT]: 依赖 android.os.SystemClock、androidx.test.platform.app.InstrumentationRegistry；依赖 Compose（foundation.layout.Box/fillMaxSize、runtime.MutableState/mutableStateOf/SideEffect、ui.Modifier/geometry.Offset）；依赖 Compose UI Test（createComposeRule、performTouchInput、waitUntil、click/down/up/moveTo/swipe、onRoot）；依赖主源码 ui.components.PlayerGestureLayer/rememberPlayerGestureLayerState 与 ui.player.gesture（PlayerGestureConfig、PlayerGestureEffect、PlayerGestureTuning、PlayerGestureUiState）；依赖 JUnit4 断言
[OUTPUT]: 导出 PlayerGestureLayerTest（全区域单击 250ms 延迟、窗口内双击零 ToggleControls、双击与同区累加、单击后长按逐秒位移起速与加速、长按 250ms 临时倍速、按下瞬时 HapticPress、横向 48dp 分档、下划锁定圆环与胶囊释放、上划取消、开关禁用与第二指取消 12 个仪器测试）
[POS]: androidTest 的手势翻译层仪器测试。组合真实 PlayerGestureLayer 与状态持有器，通过 Compose 手势管线注入触摸，验证 v2 区域+序列手势体系经引擎落到效果流与相位状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureConfig
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureTuning
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

private const val LEFT_X_FRACTION: Float = 0.15f
private const val RIGHT_X_FRACTION: Float = 0.85f
private const val SLIDE_DEAD_ZONE_DP: Float = 20f
private const val WAIT_TIMEOUT_MS: Long = 3_000L
private const val TAP_DELAY_MIN_MS: Long = 230L
private const val FIRST_STEP_TICK_MIN_MS: Long = 400L

class PlayerGestureLayerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private data class RecordedEffect(
        val effect: PlayerGestureEffect,
        val atMs: Long,
    )

    private class Recorder {
        val records = CopyOnWriteArrayList<RecordedEffect>()

        var layerState: PlayerGestureLayerState? = null

        val latestState: PlayerGestureUiState
            get() = layerState?.state?.value ?: PlayerGestureUiState(PlayerGestureUiState.Phase.IDLE)

        var releaseLockedSpeed: () -> Unit = {}

        fun record(effect: PlayerGestureEffect) {
            records += RecordedEffect(effect, SystemClock.uptimeMillis())
        }

        fun effects(): List<RecordedEffect> = records
    }

    private val density: Float
        get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density

    private fun launchLayer(config: PlayerGestureConfig = PlayerGestureConfig()): Recorder = launchLayer(mutableStateOf(config))

    private fun launchLayer(configState: MutableState<PlayerGestureConfig>): Recorder {
        val recorder = Recorder()
        composeRule.setContent {
            val config = configState.value
            val layerState = rememberPlayerGestureLayerState()
            SideEffect {
                recorder.layerState = layerState
                recorder.releaseLockedSpeed = { layerState.releaseLockedSpeed() }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                PlayerGestureLayer(
                    config = config,
                    state = layerState,
                    onEffect = { effect -> recorder.record(effect) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        return recorder
    }

    private fun rootSize(): Pair<Float, Float> {
        val size = composeRule.onRoot().fetchSemanticsNode().size
        return size.width.toFloat() to size.height.toFloat()
    }

    private fun leftPoint(): Offset {
        val (width, height) = rootSize()
        return Offset(width * LEFT_X_FRACTION, height / 2f)
    }

    private fun rightPoint(): Offset {
        val (width, height) = rootSize()
        return Offset(width * RIGHT_X_FRACTION, height / 2f)
    }

    private fun centerPoint(): Offset {
        val (width, height) = rootSize()
        return Offset(width / 2f, height / 2f)
    }

    private fun waitForEffect(
        recorder: Recorder,
        timeoutMillis: Long = WAIT_TIMEOUT_MS,
        predicate: (PlayerGestureEffect) -> Boolean,
    ): RecordedEffect {
        composeRule.waitUntil(timeoutMillis) {
            recorder.effects().any { recorded -> predicate(recorded.effect) }
        }
        return recorder.effects().first { recorded -> predicate(recorded.effect) }
    }

    private fun waitForEffectCount(
        recorder: Recorder,
        timeoutMillis: Long = WAIT_TIMEOUT_MS,
        count: Int,
        predicate: (PlayerGestureEffect) -> Boolean,
    ) {
        composeRule.waitUntil(timeoutMillis) {
            recorder.effects().count { recorded -> predicate(recorded.effect) } >= count
        }
    }

    @Test
    fun left_single_tap_toggles_controls_after_250ms_delay() {
        val recorder = launchLayer()
        val before = SystemClock.uptimeMillis()
        val left = leftPoint()
        composeRule.onRoot().performTouchInput { click(left) }
        val recorded = waitForEffect(recorder) { it == PlayerGestureEffect.ToggleControls }
        assertTrue(
            "左区单击显隐必须延迟约 250ms，实际=${recorded.atMs - before}ms",
            recorded.atMs - before >= TAP_DELAY_MIN_MS,
        )
        assertEquals(1, recorder.effects().count { it.effect == PlayerGestureEffect.HapticPress })
    }

    @Test
    fun center_single_tap_toggles_controls_after_250ms_delay() {
        val recorder = launchLayer()
        val before = SystemClock.uptimeMillis()
        val center = centerPoint()
        composeRule.onRoot().performTouchInput { click(center) }
        val recorded = waitForEffect(recorder) { it == PlayerGestureEffect.ToggleControls }
        assertTrue(
            "中区单击显隐同样必须延迟约 250ms，实际=${recorded.atMs - before}ms",
            recorded.atMs - before >= TAP_DELAY_MIN_MS,
        )
        assertEquals(1, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
    }

    @Test
    fun side_double_tap_seeks_and_same_zone_click_accumulates() {
        val recorder = launchLayer()
        val left = leftPoint()
        composeRule.onRoot().performTouchInput {
            click(left)
            click(left)
            click(left)
        }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) {
            recorder.effects().count { it.effect is PlayerGestureEffect.SeekBy } >= 2
        }
        composeRule.waitForIdle()
        val seeks = recorder.effects().map { it.effect }.filterIsInstance<PlayerGestureEffect.SeekBy>()
        assertEquals(listOf(-5_000L, -10_000L), seeks.map { it.accumulatedMs })
        assertEquals(PlayerGestureUiState.Phase.ACCUMULATING, recorder.latestState.phase)
        assertEquals(-10_000L, recorder.latestState.seekAccumulatedMs)
        assertEquals(0, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
        assertEquals(3, recorder.effects().count { it.effect == PlayerGestureEffect.HapticPress })
    }

    @Test
    fun right_double_tap_forwards_ten_seconds() {
        val recorder = launchLayer()
        val right = rightPoint()
        composeRule.onRoot().performTouchInput {
            click(right)
            click(right)
        }
        val recorded = waitForEffect(recorder) { it is PlayerGestureEffect.SeekBy }
        assertEquals(PlayerGestureEffect.SeekBy(10_000L, 10_000L), recorded.effect)
        assertEquals(0, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
    }

    @Test
    fun center_double_tap_toggles_play_pause() {
        val recorder = launchLayer()
        val center = centerPoint()
        composeRule.onRoot().performTouchInput {
            click(center)
            click(center)
        }
        waitForEffect(recorder) { it == PlayerGestureEffect.TogglePlayPause }
        assertEquals(0, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
        assertEquals(2, recorder.effects().count { it.effect == PlayerGestureEffect.HapticPress })
    }

    @Test
    fun tap_then_hold_steps_seek_with_initial_delay_and_accelerating_ticks() {
        val recorder = launchLayer()
        val left = leftPoint()
        var secondDownAt = 0L
        composeRule.onRoot().performTouchInput {
            click(left)
            down(left)
            secondDownAt = SystemClock.uptimeMillis()
        }
        val enter = waitForEffect(recorder) { it == PlayerGestureEffect.StepSeekEnter }
        assertTrue("进入逐秒位移应先发出 StepSeekEnter 供宿主暂停播放", enter.atMs >= secondDownAt)
        val first = waitForEffect(recorder) { it is PlayerGestureEffect.SeekBy }
        assertTrue(
            "逐秒位移首跳应在按住约 0.5s 后发生，实际=${first.atMs - secondDownAt}ms",
            first.atMs - secondDownAt >= FIRST_STEP_TICK_MIN_MS,
        )
        waitForEffectCount(recorder, count = 2) { it is PlayerGestureEffect.SeekBy }
        val seeks = recorder.effects().filter { it.effect is PlayerGestureEffect.SeekBy }
        assertEquals(PlayerGestureEffect.SeekBy(-1_000L, -1_000L), seeks[0].effect)
        assertEquals(PlayerGestureEffect.SeekBy(-1_000L, -2_000L), seeks[1].effect)
        assertTrue("第二跳应晚于首跳", seeks[1].atMs > seeks[0].atMs)
        assertTrue(
            "逐秒位移每跳应伴随一次 HapticTick",
            recorder.effects().count { it.effect == PlayerGestureEffect.HapticTick } >= 2,
        )
        composeRule.onRoot().performTouchInput { up() }
        waitForEffect(recorder) { it == PlayerGestureEffect.StepSeekExit }
        composeRule.waitForIdle()
        assertEquals(PlayerGestureUiState.Phase.IDLE, recorder.latestState.phase)
    }

    @Test
    fun long_press_250ms_enters_temporary_speed_and_release_exits() {
        val recorder = launchLayer()
        val before = SystemClock.uptimeMillis()
        val center = centerPoint()
        composeRule.onRoot().performTouchInput { down(center) }
        val entered = waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedEnter }
        assertEquals(PlayerGestureEffect.TemporarySpeedEnter(2f), entered.effect)
        assertTrue(
            "长按进入临时倍速应不早于 250ms，实际=${entered.atMs - before}ms",
            entered.atMs - before >= PlayerGestureTuning.LONG_PRESS_MS - 20L,
        )
        assertEquals(PlayerGestureUiState.Phase.SPEED_ADJUST, recorder.latestState.phase)
        composeRule.onRoot().performTouchInput { up() }
        waitForEffect(recorder) { it == PlayerGestureEffect.TemporarySpeedExit }
        composeRule.waitForIdle()
        assertNull(recorder.latestState.temporarySpeed)
        assertEquals(PlayerGestureUiState.Phase.IDLE, recorder.latestState.phase)
    }

    @Test
    fun speed_drag_snaps_every_48dp_slot_to_half_step() {
        val recorder = launchLayer()
        val center = centerPoint()
        val slotPx = PlayerGestureTuning.SPEED_SLOT_DP * density
        composeRule.onRoot().performTouchInput { down(center) }
        waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedEnter }
        composeRule.onRoot().performTouchInput {
            moveTo(Offset(center.x + slotPx, center.y))
        }
        val changed = waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedChange }
        assertEquals(PlayerGestureEffect.TemporarySpeedChange(2.5f), changed.effect)
        assertTrue(recorder.effects().any { it.effect == PlayerGestureEffect.HapticTick })
        composeRule.onRoot().performTouchInput { up() }
        waitForEffect(recorder) { it == PlayerGestureEffect.TemporarySpeedExit }
    }

    @Test
    fun slide_down_locks_speed_and_pill_release_restores() {
        val recorder = launchLayer()
        val center = centerPoint()
        val slidePx = SLIDE_DEAD_ZONE_DP * density
        composeRule.onRoot().performTouchInput { down(center) }
        waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedEnter }
        composeRule.onRoot().performTouchInput {
            moveTo(Offset(center.x, center.y + slidePx))
        }
        val locked = waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedLocked }
        assertEquals(PlayerGestureEffect.TemporarySpeedLocked(2f), locked.effect)
        assertTrue(recorder.effects().any { it.effect == PlayerGestureEffect.HapticSelect })
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(2f, recorder.latestState.lockedSpeed)
        composeRule.runOnIdle { recorder.releaseLockedSpeed() }
        waitForEffect(recorder) { it == PlayerGestureEffect.LockedSpeedReleased }
        composeRule.waitForIdle()
        assertNull(recorder.latestState.lockedSpeed)
    }

    @Test
    fun slide_up_cancels_temporary_speed() {
        val recorder = launchLayer()
        val center = centerPoint()
        val slidePx = SLIDE_DEAD_ZONE_DP * density
        composeRule.onRoot().performTouchInput { down(center) }
        waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedEnter }
        composeRule.onRoot().performTouchInput {
            moveTo(Offset(center.x, center.y - slidePx))
        }
        waitForEffect(recorder) { it == PlayerGestureEffect.TemporarySpeedCancel }
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(PlayerGestureUiState.Phase.IDLE, recorder.latestState.phase)
        assertEquals(0, recorder.effects().count { it.effect == PlayerGestureEffect.TemporarySpeedExit })
    }

    @Test
    fun disabled_horizontal_seek_and_disabled_step_seek_fall_back_to_temporary_speed() {
        val configState = mutableStateOf(PlayerGestureConfig(horizontalSeekEnabled = false))
        val recorder = launchLayer(configState)
        val horizontalCenter = centerPoint()
        composeRule.onRoot().performTouchInput {
            val y = horizontalCenter.y
            swipe(
                start = Offset(width * LEFT_X_FRACTION, y),
                end = Offset(width * RIGHT_X_FRACTION, y),
                durationMillis = 200L,
            )
        }
        composeRule.waitForIdle()
        assertEquals(
            listOf(PlayerGestureEffect.HapticPress),
            recorder.effects().map { it.effect },
        )

        composeRule.runOnIdle { configState.value = PlayerGestureConfig(stepSeekEnabled = false) }
        composeRule.waitForIdle()
        val stepLeft = leftPoint()
        composeRule.onRoot().performTouchInput {
            click(stepLeft)
            down(stepLeft)
        }
        waitForEffect(recorder) { it is PlayerGestureEffect.TemporarySpeedEnter }
        composeRule.onRoot().performTouchInput { up() }
        waitForEffect(recorder) { it == PlayerGestureEffect.TemporarySpeedExit }
    }

    @Test
    fun second_pointer_cancels_active_horizontal_drag() {
        val recorder = launchLayer()
        val left = leftPoint()
        val center = centerPoint()
        composeRule.onRoot().performTouchInput {
            down(pointerId = 0, position = left)
            moveTo(pointerId = 0, position = Offset(center.x, left.y))
            down(pointerId = 1, position = Offset(center.x, center.y + 80f))
            up(pointerId = 0)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        val effects = recorder.effects().map { it.effect }
        assertTrue(effects.contains(PlayerGestureEffect.DragSeekStart))
        assertTrue(effects.contains(PlayerGestureEffect.DragSeekCancel))
        assertTrue(!effects.contains(PlayerGestureEffect.DragSeekCommit))
        assertEquals(1, effects.count { it == PlayerGestureEffect.HapticPress })
        assertEquals(PlayerGestureUiState.Phase.IDLE, recorder.latestState.phase)
    }
}
