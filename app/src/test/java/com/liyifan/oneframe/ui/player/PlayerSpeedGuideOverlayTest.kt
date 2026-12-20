/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Compose runtime mutableStateOf、Compose UI Test（createComposeRule、onNodeWithText、assertExists、assertDoesNotExist）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、主源码 PlayerSpeedGuideOverlay、SPEED_GUIDE_FIRST_TIME_MS、SPEED_GUIDE_REPEAT_MS 与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerSpeedGuideOverlayTest（不可见时不渲染、可见后显示引导文案并在约 2 秒后隐藏、firstTime 首次引导停留约 3 秒长于常规 2 秒，3 个用例）
[POS]: test/ui/player 的临时倍速引导浮层 Robolectric + Compose UI 测试，用虚拟时钟锁定首次与常规停留时长差异与文案可见性，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PlayerSpeedGuideOverlayTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setGuide(firstTime: Boolean): MutableState<Boolean> {
        val visible = mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.DARK, AppAccentId.AMBER)) {
                PlayerSpeedGuideOverlay(
                    visible = visible.value,
                    firstTime = firstTime,
                )
            }
        }
        composeRule.waitForIdle()
        return visible
    }

    private fun showGuide(visible: MutableState<Boolean>) {
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            visible.value = true
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertExists()
    }

    @Test
    fun guide_is_hidden_when_visible_is_false() {
        setGuide(firstTime = false)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertDoesNotExist()
    }

    @Test
    fun guide_shows_when_visible_and_hides_after_repeat_duration() {
        val visible = setGuide(firstTime = false)
        showGuide(visible)
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_REPEAT_MS + 800L)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertDoesNotExist()
        hideGuide(visible)
    }

    @Test
    fun first_time_guide_stays_longer_than_repeat_guide() {
        val visible = setGuide(firstTime = true)
        showGuide(visible)
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_REPEAT_MS + 400L)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertExists()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_FIRST_TIME_MS)
        composeRule.onNodeWithText(SPEED_GUIDE_TEXT).assertDoesNotExist()
        hideGuide(visible)
    }

    private fun hideGuide(visible: MutableState<Boolean>) {
        composeRule.runOnUiThread {
            visible.value = false
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(1_000L)
    }

    private companion object {
        const val SPEED_GUIDE_TEXT: String = "左右划动调速 · 向下划动锁定"
    }
}
