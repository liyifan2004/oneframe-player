/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、android.content.Context、R.string.player_speed_lock_ring_*、Compose runtime mutableStateOf、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、assert、assertExists、assertDoesNotExist、getUnclippedBoundsInRoot、SemanticsMatcher）、Compose ui（geometry.Offset、Density、LocalDensity、semantics.ProgressBarRangeInfo、SemanticsProperties）、ui.player.gesture.PlayerGestureUiState、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、主源码 PlayerSpeedLockRing、PlayerGestureLockRingHost、SPEED_LOCK_HOLD_MS 与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerSpeedLockRingTest（progress 为 0 或 visible 为 false 时不存在、未锁定态显示「继续下划」并暴露 progressBarRangeInfo、progress 变化更新圆环语义、locked 填满并隐藏提示且在 600ms 停留后淡出、圆环位于手指正下方并水平居中于 xPx、PlayerGestureLockRingHost 锁定完成相位保留闭合展示并复用最后一帧手指位置，6 个用例）
[POS]: test/ui/player 的下划锁定圆环 Robolectric + Compose UI 测试，锁定圆环资源文案语义、提示文案与锁定停留淡出时长，并验证圆环锚点在手指正下方。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PlayerSpeedLockRingTest {
    private val composeRule = createComposeRule()

    private val ringLabel: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_lock_ring_label)

    private val continueHint: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_lock_ring_continue_hint)

    private val lockedStateLabel: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_lock_ring_locked_state)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private data class RingState(
        val visible: Boolean = true,
        val xPx: Float = 200f,
        val yPx: Float = 300f,
        val progress: Float = 0.5f,
        val locked: Boolean = false,
    )

    private var capturedDensity: Density? = null

    private fun setRing(initial: RingState): MutableState<RingState> {
        val state = mutableStateOf(initial)
        composeRule.setContent {
            capturedDensity = LocalDensity.current
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                val value = state.value
                PlayerSpeedLockRing(
                    visible = value.visible,
                    fingerPx = Offset(value.xPx, value.yPx),
                    progress = value.progress,
                    locked = value.locked,
                )
            }
        }
        composeRule.waitForIdle()
        return state
    }

    private fun assertRingProgress(expected: Float) {
        composeRule.onNodeWithContentDescription(ringLabel)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(expected, 0f..1f),
                ),
            )
    }

    @Test
    fun ring_is_hidden_when_progress_is_zero() {
        setRing(RingState(progress = 0f))
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
    }

    @Test
    fun ring_is_hidden_when_visible_is_false() {
        setRing(RingState(visible = false, progress = 0.5f))
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
    }

    @Test
    fun unlocked_ring_exposes_progress_semantics_and_continue_hint() {
        setRing(RingState(progress = 0.4f))
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        assertRingProgress(0.4f)
        composeRule.onNodeWithText(continueHint).assertExists()
    }

    @Test
    fun progress_change_updates_ring_progress_semantics() {
        val state = setRing(RingState(progress = 0.25f))
        assertRingProgress(0.25f)
        state.value = state.value.copy(progress = 0.75f)
        composeRule.waitForIdle()
        assertRingProgress(0.75f)
    }

    @Test
    fun locked_ring_fills_hides_hint_and_fades_out_after_hold() {
        val state = setRing(RingState(progress = 0.6f, locked = false))
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            state.value = state.value.copy(locked = true)
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        assertRingProgress(1f)
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS / 2L)
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS + 600L)
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
    }

    @Test
    fun ring_is_centered_below_finger_position() {
        val xPx = 200f
        val yPx = 300f
        setRing(RingState(xPx = xPx, yPx = yPx))
        val density = requireNotNull(capturedDensity)
        val bounds = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()
        val centerXDp = (bounds.left.value + bounds.right.value) / 2f
        val expectedCenterXDp = with(density) { xPx.toDp().value }
        val fingerYDp = with(density) { yPx.toDp().value }
        assertEquals(expectedCenterXDp, centerXDp, 0.5f)
        assertTrue("圆环应位于手指下方", bounds.top.value > fingerYDp)
    }

    @Test
    fun lock_ring_host_renders_locked_completion_after_pointer_clears() {
        val state = mutableStateOf(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.6f,
                lockCompleted = false,
                pointerXPx = 200f,
                pointerYPx = 300f,
            ),
        )
        composeRule.setContent {
            capturedDensity = LocalDensity.current
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                PlayerGestureLockRingHost(gestureState = state.value)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            state.value = PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_LOCKED,
                lockProgress = 1f,
                lockCompleted = true,
                lockedSpeed = 2f,
            )
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(ringLabel)
            .assertExists()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, lockedStateLabel))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(1f, 0f..1f),
                ),
            )
        val density = requireNotNull(capturedDensity)
        val bounds = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()
        val centerXDp = (bounds.left.value + bounds.right.value) / 2f
        val expectedCenterXDp = with(density) { 200f.toDp().value }
        assertEquals("锁定闭合圆环沿用最后一帧手指位置", expectedCenterXDp, centerXDp, 0.5f)
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS / 2L)
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS + 600L)
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
    }
}
