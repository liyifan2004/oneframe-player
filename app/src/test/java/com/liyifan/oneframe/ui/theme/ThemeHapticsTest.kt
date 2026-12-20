/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、android.app.Application、android.content.Context、android.view（HapticFeedbackConstants、View）、androidx.test.core.app.ApplicationProvider、Compose runtime（CompositionLocalProvider、MutableState、mutableStateOf）、Compose ui.platform.LocalView、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、performClick）、OneFrameTheme、AppIcons、AppAppearance、AppThemeMode、AppAccentId、ui.components（AppButton、AppButtonVariant、AppIconButton、LocalHapticsEnabled）、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 ThemeHapticsTest（关闭触觉时新组件点击不触发 View 触觉且 LocalHapticsEnabled=false、开启时新组件经 View.performHapticFeedback 发出 CLOCK_TICK、运行时切换开关即时生效，3 个用例）
[POS]: test/ui/theme 的应用级触觉开关注入测试。以记录型 View 验证 OneFrameTheme 经 LocalHapticsEnabled 与 LocalAppHaptics 门控 W0 新组件触觉，不依赖系统振动服务。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.LocalHapticsEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ThemeHapticsTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private class RecordingView(context: Context) : View(context) {
        val feedbacks = mutableListOf<Int>()

        override fun performHapticFeedback(feedbackConstant: Int): Boolean {
            feedbacks += feedbackConstant
            return true
        }
    }

    private fun setHapticSamples(
        view: RecordingView,
        hapticsEnabled: MutableState<Boolean>,
        onLocalEnabled: (Boolean) -> Unit = {},
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalView provides view,
                LocalHapticsEnabled provides hapticsEnabled.value,
            ) {
                OneFrameTheme(
                    appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                ) {
                    onLocalEnabled(LocalHapticsEnabled.current)
                    AppIconButton(icon = AppIcons.Close, hint = "关闭", onClick = {})
                    AppButton(text = "确认", onClick = {}, variant = AppButtonVariant.Secondary)
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun disabled_theme_suppresses_new_component_haptics() {
        val view = RecordingView(ApplicationProvider.getApplicationContext())
        var localEnabled = true
        setHapticSamples(view, mutableStateOf(false)) { localEnabled = it }

        assertFalse("关闭触觉时 LocalHapticsEnabled 必须为 false", localEnabled)
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.onNodeWithText("确认").performClick()
        composeRule.waitForIdle()
        assertTrue("关闭触觉后新组件不得触发 View 触觉", view.feedbacks.isEmpty())
    }

    @Test
    fun enabled_theme_forwards_new_component_haptics_to_view() {
        val view = RecordingView(ApplicationProvider.getApplicationContext())
        var localEnabled = false
        setHapticSamples(view, mutableStateOf(true)) { localEnabled = it }

        assertTrue("开启触觉时 LocalHapticsEnabled 必须为 true", localEnabled)
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.onNodeWithText("确认").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.CLOCK_TICK),
            view.feedbacks,
        )
    }

    @Test
    fun toggling_haptics_setting_takes_effect_immediately() {
        val view = RecordingView(ApplicationProvider.getApplicationContext())
        val enabled = mutableStateOf(false)
        setHapticSamples(view, enabled)

        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.waitForIdle()
        assertTrue("关闭状态下不得触发触觉", view.feedbacks.isEmpty())

        composeRule.runOnIdle { enabled.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(HapticFeedbackConstants.CLOCK_TICK), view.feedbacks)

        composeRule.runOnIdle { enabled.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.waitForIdle()
        assertEquals("再次关闭后不得追加触觉", listOf(HapticFeedbackConstants.CLOCK_TICK), view.feedbacks)
    }
}
