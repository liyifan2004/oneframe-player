/*
[INPUT]: 依赖 android.os.SystemClock、androidx.test.platform.app.InstrumentationRegistry；依赖 Compose（foundation.layout.Box/fillMaxSize/requiredSize、runtime.MutableState/mutableStateOf/SideEffect、ui.Modifier/geometry.Offset、ui.platform.testTag）；依赖 Compose UI Test（createComposeRule、performTouchInput、waitUntil、click、onNodeWithTag）；依赖主源码 ui.components.PlayerGestureLayer/rememberPlayerGestureLayerState 与 ui.player.gesture（PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState）；依赖 JUnit4 断言
[OUTPUT]: 导出 PlayerGestureLayerLandscapeTest（横屏尺寸 800×360dp 下左区双击后退 5 秒、右区双击前进 10 秒、中区双击播放暂停、600ms 序列窗口内跨区不触发双击位移、600ms 窗口外同区不触发双击位移 5 个仪器测试）
[POS]: androidTest 的手势翻译层横屏仪器测试。组合真实 PlayerGestureLayer 与状态持有器，在横屏尺寸根容器上通过 Compose 手势管线注入触摸，验证横屏三区划分与 600ms 同区双击序列窗口与竖屏一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureConfig
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureTuning
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

private const val LANDSCAPE_ROOT_TAG: String = "landscape-gesture-root"
private const val LEFT_X_FRACTION: Float = 0.15f
private const val RIGHT_X_FRACTION: Float = 0.85f
private const val WAIT_TIMEOUT_MS: Long = 3_000L
private const val SEQUENCE_GAP_MS: Long = 700L

class PlayerGestureLayerLandscapeTest {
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

        fun seekEffects(): List<PlayerGestureEffect.SeekBy> = records.map { it.effect }.filterIsInstance<PlayerGestureEffect.SeekBy>()
    }

    private val density: Float
        get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density

    private fun launchLandscapeLayer(): Recorder = launchLandscapeLayer(mutableStateOf(PlayerGestureConfig()))

    private fun launchLandscapeLayer(configState: MutableState<PlayerGestureConfig>): Recorder {
        val recorder = Recorder()
        composeRule.setContent {
            val config = configState.value
            val layerState = rememberPlayerGestureLayerState()
            SideEffect {
                recorder.layerState = layerState
                recorder.releaseLockedSpeed = { layerState.releaseLockedSpeed() }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .requiredSize(800.dp, 360.dp)
                        .testTag(LANDSCAPE_ROOT_TAG),
                ) {
                    PlayerGestureLayer(
                        config = config,
                        state = layerState,
                        onEffect = { effect -> recorder.record(effect) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return recorder
    }

    private fun rootSize(): Pair<Float, Float> {
        val size = composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).fetchSemanticsNode().size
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
    fun left_zone_double_tap_seeks_back_five_seconds_in_landscape() {
        val recorder = launchLandscapeLayer()
        assertTrue("横屏根容器宽度必须大于高度", rootSize().let { it.first > it.second })
        val left = leftPoint()
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput {
            click(left)
            click(left)
        }
        val recorded = waitForEffect(recorder) { it is PlayerGestureEffect.SeekBy }
        assertEquals(PlayerGestureEffect.SeekBy(-5_000L, -5_000L), recorded.effect)
        assertEquals(
            -PlayerGestureTuning.DEFAULT_DOUBLE_TAP_BACKWARD_STEP_MS,
            (recorded.effect as PlayerGestureEffect.SeekBy).deltaMs,
        )
    }

    @Test
    fun right_zone_double_tap_forwards_ten_seconds_in_landscape() {
        val recorder = launchLandscapeLayer()
        assertTrue("横屏根容器宽度必须大于高度", rootSize().let { it.first > it.second })
        val right = rightPoint()
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput {
            click(right)
            click(right)
        }
        val recorded = waitForEffect(recorder) { it is PlayerGestureEffect.SeekBy }
        assertEquals(PlayerGestureEffect.SeekBy(10_000L, 10_000L), recorded.effect)
        assertEquals(
            PlayerGestureTuning.DEFAULT_DOUBLE_TAP_FORWARD_STEP_MS,
            (recorded.effect as PlayerGestureEffect.SeekBy).deltaMs,
        )
    }

    @Test
    fun center_zone_double_tap_toggles_play_pause_in_landscape() {
        val recorder = launchLandscapeLayer()
        val center = centerPoint()
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput {
            click(center)
            click(center)
        }
        waitForEffect(recorder) { it == PlayerGestureEffect.TogglePlayPause }
        assertEquals(0, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
        assertEquals(2, recorder.effects().count { it.effect == PlayerGestureEffect.HapticPress })
        assertTrue("中区双击不得产生位移", recorder.seekEffects().isEmpty())
    }

    @Test
    fun different_zones_within_sequence_window_do_not_seek_in_landscape() {
        val recorder = launchLandscapeLayer()
        val left = leftPoint()
        val right = rightPoint()
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput {
            click(left)
            click(right)
        }
        waitForEffect(recorder) { it == PlayerGestureEffect.ToggleControls }
        composeRule.waitForIdle()
        assertTrue(
            "横屏下 600ms 序列窗口内跨区两次点击不得触发双击位移，实际=${recorder.seekEffects()}",
            recorder.seekEffects().isEmpty(),
        )
        assertEquals(1, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
        assertEquals(PlayerGestureUiState.Phase.IDLE, recorder.latestState.phase)
    }

    @Test
    fun same_zone_after_sequence_window_does_not_seek_in_landscape() {
        val recorder = launchLandscapeLayer()
        val left = leftPoint()
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput { click(left) }
        val firstClickAtMs = SystemClock.uptimeMillis()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) {
            SystemClock.uptimeMillis() - firstClickAtMs >= SEQUENCE_GAP_MS
        }
        composeRule.onNodeWithTag(LANDSCAPE_ROOT_TAG).performTouchInput { click(left) }
        waitForEffectCount(recorder, count = 2) { it == PlayerGestureEffect.ToggleControls }
        composeRule.waitForIdle()
        assertTrue(
            "横屏下超过 600ms 序列窗口的同区两次点击不得触发双击位移，实际=${recorder.seekEffects()}",
            recorder.seekEffects().isEmpty(),
        )
        assertEquals(2, recorder.effects().count { it.effect == PlayerGestureEffect.ToggleControls })
    }
}
