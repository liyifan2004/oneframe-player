/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、android.content.Context、R.string.player_speed_lock_ring_* 与 player_speed_guide_text、Compose foundation（Box、fillMaxSize）、Compose runtime（mutableStateOf、Snapshot）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、assert、assertExists、assertDoesNotExist、getUnclippedBoundsInRoot、SemanticsMatcher）、Compose ui（Alignment、Density、LocalDensity、semantics.ProgressBarRangeInfo、SemanticsProperties）、ui.player.gesture.PlayerGestureUiState、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、主源码 PlayerGestureFeedbackStack、PlayerSpeedLockRing、PlayerGestureLockRingHost、PlayerTemporarySpeedHud、SPEED_LOCK_HOLD_MS 与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerSpeedLockRingTest（progress 为 0 或 visible 为 false 时不存在、未锁定态显示「继续下划」并暴露 progressBarRangeInfo、progress 变化更新圆环语义、locked 填满并隐藏提示且在 600ms 停留后淡出、圆环固定于 48dp 槽位中心且不随手指坐标移动、PlayerGestureLockRingHost 锁定完成相位保留闭合展示且锚点不变、栈内显隐切换不推动圆环位置、倍速胶囊水平居中且圆环紧贴其右侧一个控件间距、shouldShowLockContinueHint 纯规则，9 个用例）
[POS]: test/ui/player 的下划锁定圆环与顶部固定栈 Robolectric + Compose UI 测试，锁定圆环资源文案语义、提示文案、锁定停留淡出时长与固定锚点不随指针移动，并经 PlayerGestureFeedbackStack 验证槽位恒定布局。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val guideText: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_guide_text)

    private val lockedStateLabel: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_lock_ring_locked_state)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setFeedbackStack(initial: PlayerGestureUiState): MutableState<PlayerGestureUiState> {
        val state = mutableStateOf(initial)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val gesture = state.value
                    PlayerGestureFeedbackStack(
                        state = PlayerGestureFeedbackState(
                            guideVisible = false,
                            guideFirstTime = false,
                            lockInProgress = shouldShowLockContinueHint(
                                phase = gesture.phase,
                                lockCompleted = gesture.lockCompleted,
                                lockProgress = gesture.lockProgress,
                            ),
                        ),
                        modifier = Modifier.align(Alignment.TopCenter),
                        speedCapsule = {
                            PlayerTemporarySpeedHud(
                                visible = gesture.phase == PlayerGestureUiState.Phase.SPEED_ADJUST,
                                speed = gesture.temporarySpeed ?: 1f,
                            )
                        },
                        lockRing = {
                            PlayerGestureLockRingHost(gestureState = gesture)
                        },
                    )
                }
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

    private fun ringCenterX(): Float {
        val bounds = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()
        return (bounds.left.value + bounds.right.value) / 2f
    }

    private fun ringCenterY(): Float {
        val bounds = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()
        return (bounds.top.value + bounds.bottom.value) / 2f
    }

    private fun assertRingAnchored(expectedXDp: Float, expectedYDp: Float, message: String) {
        assertEquals(message, expectedXDp, ringCenterX(), 0.01f)
        assertEquals(message, expectedYDp, ringCenterY(), 0.01f)
    }

    private fun applyPausedUpdate(update: () -> Unit) {
        composeRule.runOnUiThread {
            update()
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun ring_is_hidden_when_progress_is_zero() {
        setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0f,
            ),
        )
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
    }

    @Test
    fun ring_is_hidden_when_visible_is_false() {
        setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.IDLE,
                lockProgress = 0.5f,
            ),
        )
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
    }

    @Test
    fun unlocked_ring_exposes_progress_semantics_and_continue_hint() {
        setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.4f,
            ),
        )
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        assertRingProgress(0.4f)
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.onNodeWithText(guideText).assertDoesNotExist()
    }

    @Test
    fun progress_change_updates_ring_progress_semantics() {
        val state = setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.25f,
            ),
        )
        assertRingProgress(0.25f)
        state.value = state.value.copy(lockProgress = 0.75f)
        composeRule.waitForIdle()
        assertRingProgress(0.75f)
    }

    @Test
    fun locked_ring_fills_hides_hint_and_fades_out_after_hold() {
        val state = setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.6f,
                lockCompleted = false,
            ),
        )
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            state.value = state.value.copy(
                phase = PlayerGestureUiState.Phase.SPEED_LOCKED,
                lockProgress = 1f,
                lockCompleted = true,
                lockedSpeed = 2f,
            )
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        assertRingProgress(1f)
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS + 600L)
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
    }

    @Test
    fun ring_stays_at_fixed_slot_center_and_does_not_follow_pointer() {
        val state = setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.5f,
                pointerXPx = 200f,
                pointerYPx = 300f,
            ),
        )
        val bounds = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()
        val expectedSize = AppComponentTokens.TouchTarget.value
        assertEquals("锁定圆环槽固定为 48dp 正方形", expectedSize, bounds.right.value - bounds.left.value, 0.5f)
        assertEquals("锁定圆环槽固定为 48dp 正方形", expectedSize, bounds.bottom.value - bounds.top.value, 0.5f)
        val centerXDp = ringCenterX()
        val centerYDp = ringCenterY()

        state.value = state.value.copy(pointerXPx = 12f, pointerYPx = 880f)
        composeRule.waitForIdle()
        assertEquals("圆环水平位置不随手指坐标变化", centerXDp, ringCenterX(), 0.01f)
        assertEquals("圆环垂直位置不随手指坐标变化", centerYDp, ringCenterY(), 0.01f)

        state.value = state.value.copy(pointerXPx = null, pointerYPx = null)
        composeRule.waitForIdle()
        assertEquals("手指抬起后圆环仍在固定槽位", centerXDp, ringCenterX(), 0.01f)
        assertEquals("手指抬起后圆环仍在固定槽位", centerYDp, ringCenterY(), 0.01f)
    }

    @Test
    fun lock_ring_host_renders_locked_completion_after_pointer_clears() {
        val state = setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.6f,
                lockCompleted = false,
                pointerXPx = 200f,
                pointerYPx = 300f,
            ),
        )
        composeRule.onNodeWithText(continueHint).assertExists()
        val anchorXDp = ringCenterX()
        val anchorYDp = ringCenterY()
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
        composeRule.mainClock.advanceTimeBy(300L)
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
        assertEquals("锁定闭合圆环沿用固定锚点横坐标", anchorXDp, ringCenterX(), 0.01f)
        assertEquals("锁定闭合圆环沿用固定锚点纵坐标", anchorYDp, ringCenterY(), 0.01f)
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.onNodeWithContentDescription(ringLabel).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_LOCK_HOLD_MS + 600L)
        composeRule.onNodeWithContentDescription(ringLabel).assertDoesNotExist()
    }

    @Test
    fun stack_slots_keep_ring_position_constant_when_pill_and_hint_toggle() {
        val speedVisible = mutableStateOf(false)
        val guideVisible = mutableStateOf(false)
        val lockInProgress = mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureFeedbackStack(
                        state = PlayerGestureFeedbackState(
                            guideVisible = guideVisible.value,
                            guideFirstTime = false,
                            lockInProgress = lockInProgress.value,
                        ),
                        modifier = Modifier.align(Alignment.TopCenter),
                        speedCapsule = {
                            PlayerTemporarySpeedHud(visible = speedVisible.value, speed = 2f)
                        },
                        lockRing = {
                            PlayerSpeedLockRing(visible = true, progress = 0.5f, locked = false)
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val anchorXDp = ringCenterX()
        val anchorYDp = ringCenterY()

        composeRule.mainClock.autoAdvance = false
        applyPausedUpdate { speedVisible.value = true }
        composeRule.onNodeWithText("2.0\u00D7").assertExists()
        assertRingAnchored(anchorXDp, anchorYDp, "倍速胶囊显示不推动圆环")

        applyPausedUpdate { guideVisible.value = true }
        composeRule.onNodeWithText(guideText).assertExists()
        assertRingAnchored(anchorXDp, anchorYDp, "倍速引导显示不推动圆环")

        applyPausedUpdate { lockInProgress.value = true }
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.onNodeWithText(guideText).assertDoesNotExist()
        assertRingAnchored(anchorXDp, anchorYDp, "提示切为「继续下划」不推动圆环")

        applyPausedUpdate { speedVisible.value = false }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.onNodeWithText("2.0\u00D7").assertDoesNotExist()
        assertRingAnchored(anchorXDp, anchorYDp, "倍速胶囊隐藏不推动圆环")
    }

    @Test
    fun pill_is_centered_and_ring_sits_right_of_pill() {
        setFeedbackStack(
            PlayerGestureUiState(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                temporarySpeed = 2f,
                lockProgress = 0.5f,
            ),
        )
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val rootCenterX = (root.left.value + root.right.value) / 2f
        val pill = composeRule.onNodeWithText("2.0\u00D7").getUnclippedBoundsInRoot()
        val ring = composeRule.onNodeWithContentDescription(ringLabel).getUnclippedBoundsInRoot()

        assertEquals("倍速胶囊水平居中", rootCenterX, (pill.left.value + pill.right.value) / 2f, 0.5f)
        assertEquals(
            "锁定圆环紧贴倍速胶囊右侧一个控件间距",
            rootCenterX + AppPlayerLayout.primaryButtonSize.value / 2f + AppSpacing.controlGap.value,
            ring.left.value,
            0.5f,
        )
        assertEquals(
            "锁定圆环与倍速胶囊同一水平线",
            (pill.top.value + pill.bottom.value) / 2f,
            (ring.top.value + ring.bottom.value) / 2f,
            0.5f,
        )
    }

    @Test
    fun continue_hint_rule_only_shows_while_lock_ring_is_filling() {
        assertTrue(
            shouldShowLockContinueHint(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                lockCompleted = false,
                lockProgress = 0.3f,
            ),
        )
        assertFalse(
            shouldShowLockContinueHint(
                phase = PlayerGestureUiState.Phase.SPEED_ADJUST,
                lockCompleted = false,
                lockProgress = 0f,
            ),
        )
        assertFalse(
            shouldShowLockContinueHint(
                phase = PlayerGestureUiState.Phase.SPEED_LOCKED,
                lockCompleted = true,
                lockProgress = 1f,
            ),
        )
        assertFalse(
            shouldShowLockContinueHint(
                phase = PlayerGestureUiState.Phase.SPEED_LOCKED,
                lockCompleted = false,
                lockProgress = 1f,
            ),
        )
        assertFalse(
            shouldShowLockContinueHint(
                phase = PlayerGestureUiState.Phase.IDLE,
                lockCompleted = false,
                lockProgress = 0.5f,
            ),
        )
    }
}
