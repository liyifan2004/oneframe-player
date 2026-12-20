/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、android.content.Context、android.provider.Settings、R.string.player_speed_guide_text、R.string.player_speed_lock_ring_continue_hint、Compose runtime mutableStateOf/Snapshot、Compose UI Test（createComposeRule、onNodeWithText、assertExists、assertDoesNotExist）、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、主源码 PlayerSpeedGuideOverlay、shouldAnimateSpeedGuideArrows、SPEED_GUIDE_FIRST_TIME_MS、SPEED_GUIDE_REPEAT_MS 与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 PlayerSpeedGuideOverlayTest（不可见时不渲染、可见后显示资源引导文案并在约 2 秒后隐藏、firstTime 首次引导停留约 3 秒长于常规 2 秒、系统动画时长缩放为 0 时禁用箭头微动画、锁定圆环进行中同一槽位切为「继续下划」且与引导互斥，5 个用例）
[POS]: test/ui/player 的临时倍速引导浮层 Robolectric + Compose UI 测试，用虚拟时钟锁定首次与常规停留时长差异与文案可见性、提示槽互斥切换，并验证系统移除动画时箭头微动画关闭，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。

[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
@Config(sdk = [34], application = Application::class)
class PlayerSpeedGuideOverlayTest {
    private val composeRule = createComposeRule()

    private val speedGuideText: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_guide_text)

    private val continueHint: String
        get() = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.player_speed_lock_ring_continue_hint)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setGuide(firstTime: Boolean): MutableState<Boolean> {
        val visible = mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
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
        composeRule.onNodeWithText(speedGuideText).assertExists()
    }

    @Test
    fun guide_is_hidden_when_visible_is_false() {
        setGuide(firstTime = false)
        composeRule.onNodeWithText(speedGuideText).assertDoesNotExist()
    }

    @Test
    fun guide_shows_when_visible_and_hides_after_repeat_duration() {
        val visible = setGuide(firstTime = false)
        showGuide(visible)
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.onNodeWithText(speedGuideText).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_REPEAT_MS + 800L)
        composeRule.onNodeWithText(speedGuideText).assertDoesNotExist()
        hideGuide(visible)
    }

    @Test
    fun first_time_guide_stays_longer_than_repeat_guide() {
        val visible = setGuide(firstTime = true)
        showGuide(visible)
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_REPEAT_MS + 400L)
        composeRule.onNodeWithText(speedGuideText).assertExists()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithText(speedGuideText).assertExists()
        composeRule.mainClock.advanceTimeBy(SPEED_GUIDE_FIRST_TIME_MS)
        composeRule.onNodeWithText(speedGuideText).assertDoesNotExist()
        hideGuide(visible)
    }

    private fun hideGuide(visible: MutableState<Boolean>) {
        composeRule.runOnUiThread {
            visible.value = false
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(1_000L)
    }

    @Test
    fun lock_continue_hint_takes_same_slot_and_never_coexists_with_guide() {
        val visible = mutableStateOf(false)
        val lockInProgress = mutableStateOf(true)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                PlayerSpeedGuideOverlay(
                    visible = visible.value,
                    firstTime = false,
                    lockInProgress = lockInProgress.value,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.onNodeWithText(speedGuideText).assertDoesNotExist()

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            visible.value = true
            lockInProgress.value = false
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(speedGuideText).assertExists()
        composeRule.onNodeWithText(continueHint).assertDoesNotExist()

        composeRule.runOnUiThread {
            lockInProgress.value = true
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(continueHint).assertExists()
        composeRule.onNodeWithText(speedGuideText).assertDoesNotExist()
    }

    @Test
    fun arrow_animation_is_disabled_when_system_animator_duration_scale_is_zero() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = context.contentResolver
        val original = Settings.Global.getFloat(
            resolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        try {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            assertTrue("动画时长缩放为 1 时允许箭头微动画", shouldAnimateSpeedGuideArrows(context))
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            assertFalse("动画时长缩放为 0 时关闭箭头微动画", shouldAnimateSpeedGuideArrows(context))
        } finally {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, original)
        }
    }
}
