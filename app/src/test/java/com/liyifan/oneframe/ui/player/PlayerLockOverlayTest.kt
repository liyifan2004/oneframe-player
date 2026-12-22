/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Context、androidx.test.core.app.ApplicationProvider、Compose foundation（background、Box、fillMaxSize）、Compose runtime（mutableStateOf）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、assertExists、assertDoesNotExist、performClick、performTouchInput、click）、ui（geometry.Offset）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、ui.player.PlayerLockOverlay、R.string.player_* 资源与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerLockOverlayTest（锁定默认只显示低调闭锁图标、单击图标展开屏幕已锁定提示与解锁按钮、单击其他区域收起、点击解锁按钮解除锁定，4 个用例）
[POS]: test/ui/player 的锁定态图标与解除锁定 Robolectric + Compose UI 测试，验证新锁定态默认低调闭锁图标、单击展开/收起与仅解锁按钮真正解除锁定。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class PlayerLockOverlayTest {
    private val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val lockIconLabel: String
        get() = context.getString(R.string.player_lock_state_locked_tap_unlock)

    private val lockedHintLabel: String
        get() = context.getString(R.string.player_lock_screen_hint)

    private val unlockActionLabel: String
        get() = context.getString(R.string.player_unlock_action)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private class LockOverlayState {
        val locked = mutableStateOf(true)
        val overlayVisible = mutableStateOf(false)
    }

    private fun render(): LockOverlayState {
        val state = LockOverlayState()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    PlayerLockOverlay(
                        locked = state.locked.value,
                        unlockOverlayVisible = state.overlayVisible.value,
                        touchExplorationEnabled = false,
                        lockOverlayRevision = 0,
                        onTapLockedScreen = { state.overlayVisible.value = !state.overlayVisible.value },
                        onHideUnlockOverlay = { state.overlayVisible.value = false },
                        onUnlock = { state.locked.value = false },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return state
    }

    @Test
    fun lockedDefaultsToLowKeyLockIconWithoutUnlockControls() {
        render()
        composeRule.onNodeWithContentDescription(lockIconLabel).assertExists()
        composeRule.onNodeWithText(lockedHintLabel).assertDoesNotExist()
        composeRule.onNodeWithText(unlockActionLabel).assertDoesNotExist()
    }

    @Test
    fun clickingLockIconExpandsLockedHintAndUnlockButton() {
        val state = render()
        composeRule.onNodeWithContentDescription(lockIconLabel).performClick()
        composeRule.waitForIdle()
        assertTrue(state.overlayVisible.value)
        composeRule.onNodeWithText(lockedHintLabel).assertExists()
        composeRule.onNodeWithText(unlockActionLabel).assertExists()
    }

    @Test
    fun tappingOutsideCollapsesUnlockControls() {
        val state = render()
        composeRule.onNodeWithContentDescription(lockIconLabel).performClick()
        composeRule.waitForIdle()
        assertTrue(state.overlayVisible.value)
        composeRule.onRoot().performTouchInput {
            click(Offset(width / 2f, height / 3f))
        }
        composeRule.waitForIdle()
        assertFalse(state.overlayVisible.value)
        composeRule.onNodeWithText(lockedHintLabel).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(lockIconLabel).assertExists()
    }

    @Test
    fun onlyUnlockButtonUnlocksLockedScreen() {
        val state = render()
        composeRule.onNodeWithContentDescription(lockIconLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(unlockActionLabel).performClick()
        composeRule.waitForIdle()
        assertFalse(state.locked.value)
        composeRule.onNodeWithContentDescription(lockIconLabel).assertDoesNotExist()
        composeRule.onNodeWithText(unlockActionLabel).assertDoesNotExist()
    }
}
