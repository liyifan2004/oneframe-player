/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、android.content.Context、R.string.player_locked_speed_pill_hint、Compose runtime mutableStateOf、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、assert、assertExists、assertDoesNotExist、assertHasClickAction、performClick、SemanticsMatcher）、Compose ui SemanticsProperties、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、主源码 PlayerSeekAccumulationHud、PlayerTemporarySpeedHud、PlayerLockedSpeedPill、formatSeekAccumulation、formatSpeedMultiplier 与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerGestureHudTest（位移 HUD 负号 U+2212 与正号格式、不可见时不显示；位移 HUD 不声明 liveRegion；临时倍速 HUD 一位小数格式；锁定倍速胶囊 speed 为 null 时不显示、非空时显示等宽胶囊并点击触发取消回调；提示文案经字符串资源读取；纯格式化函数断言，7 个用例）
[POS]: test/ui/player 的手势 HUD 纯展示组件 Robolectric + Compose UI 测试。锁定位移、临时倍速与锁定倍速胶囊的文案格式、可见性与点击回调，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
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
class PlayerGestureHudTest {
    private val composeRule = createComposeRule()

    private val lockedPillHint: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_locked_speed_pill_hint)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setSeekHud(
        visible: Boolean,
        accumulatedMs: Long,
    ): MutableState<Pair<Boolean, Long>> {
        val state = mutableStateOf(visible to accumulatedMs)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                val (currentVisible, currentAccumulatedMs) = state.value
                PlayerSeekAccumulationHud(
                    visible = currentVisible,
                    accumulatedMs = currentAccumulatedMs,
                )
            }
        }
        composeRule.waitForIdle()
        return state
    }

    @Test
    fun seek_accumulation_format_uses_unicode_minus_and_seconds() {
        assertEquals("\u22123s", formatSeekAccumulation(-3_000L))
        assertEquals("+7s", formatSeekAccumulation(7_000L))
        assertEquals("0s", formatSeekAccumulation(0L))
    }

    @Test
    fun seek_hud_shows_signed_seconds_and_updates_collectively() {
        val state = setSeekHud(visible = true, accumulatedMs = -3_000L)
        composeRule.onNodeWithText("\u22123s").assertExists()
        state.value = true to 7_000L
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+7s").assertExists()
        composeRule.onNodeWithText("\u22123s").assertDoesNotExist()
        state.value = false to 7_000L
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+7s").assertDoesNotExist()
    }

    @Test
    fun seek_hud_does_not_declare_live_region() {
        val state = setSeekHud(visible = true, accumulatedMs = -1_000L)
        composeRule.onNodeWithText("\u22121s")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        state.value = true to -2_000L
        composeRule.waitForIdle()
        composeRule.onNodeWithText("\u22122s")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    fun temporary_speed_format_uses_one_decimal_and_multiplication_sign() {
        assertEquals("2.0\u00D7", formatSpeedMultiplier(2f))
        assertEquals("1.5\u00D7", formatSpeedMultiplier(1.5f))
    }

    @Test
    fun temporary_speed_hud_shows_one_decimal_and_hides_when_invisible() {
        val state = mutableStateOf(true to 2f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                val (visible, speed) = state.value
                PlayerTemporarySpeedHud(visible = visible, speed = speed)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2.0\u00D7").assertExists()
        state.value = true to 1.5f
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1.5\u00D7").assertExists()
        state.value = false to 1.5f
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1.5\u00D7").assertDoesNotExist()
    }

    @Test
    fun locked_speed_pill_is_hidden_when_speed_is_null() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                PlayerLockedSpeedPill(speed = null, onRelease = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1.5\u00D7").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(lockedPillHint).assertDoesNotExist()
    }

    @Test
    fun locked_speed_pill_shows_speed_and_invokes_release_on_click() {
        var releaseCount = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                PlayerLockedSpeedPill(speed = 1.5f, onRelease = { releaseCount += 1 })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1.5\u00D7").assertExists()
        val pill = composeRule.onNodeWithContentDescription(lockedPillHint)
        pill.assertExists()
        pill.assertHasClickAction()
        pill.performClick()
        composeRule.waitForIdle()
        assertTrue("点击锁定倍速胶囊必须触发取消回调", releaseCount == 1)
    }
}
