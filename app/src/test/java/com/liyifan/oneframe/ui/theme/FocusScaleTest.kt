/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、android.app.Application、Compose foundation（Box、interaction.MutableInteractionSource）、runtime（CompositionLocalProvider、remember）、foundation.layout.size、ui（Modifier、input.InputMode、input.InputModeManager、platform.LocalInputModeManager、unit.dp）、Compose UI Test（createComposeRule、onNodeWithTag、assertExists）、domain（AppAccentId、AppAppearance、AppThemeMode）、ui.theme（OneFrameTheme、tvFocusScale）与 testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 FocusScaleTest（键盘输入下 tvFocusScale 返回带缩放的新修饰符，触屏输入下原样返回接收者，1 个用例）
[POS]: test/ui/theme 的焦点缩放门控行为测试。tvFocusScale 只在 TV 或键盘输入下改绘制缩放，触屏必须零开销且不改布局，本测试锁住这两条分支
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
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
class FocusScaleTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun inputModeManager(mode: InputMode): InputModeManager = object : InputModeManager {
        override val inputMode: InputMode = mode

        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    @Test
    fun keyboard_input_gets_a_scaled_modifier_and_touch_input_keeps_the_receiver() {
        val keyboardBase = Modifier
        val touchBase = Modifier
        var keyboardResult: Modifier? = null
        var touchResult: Modifier? = null
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                val source = remember { MutableInteractionSource() }
                CompositionLocalProvider(LocalInputModeManager provides inputModeManager(InputMode.Keyboard)) {
                    keyboardResult = keyboardBase.tvFocusScale(source)
                }
                CompositionLocalProvider(LocalInputModeManager provides inputModeManager(InputMode.Touch)) {
                    touchResult = touchBase.tvFocusScale(source)
                }
                Box(modifier = Modifier.size(24.dp).testTag(PROBE_TAG))
            }
        }
        composeRule.onNodeWithTag(PROBE_TAG).assertExists()
        assertNotSame("键盘输入下必须叠加缩放修饰符", keyboardBase, keyboardResult)
        assertSame("触屏输入下必须原样返回接收者", touchBase, touchResult)
    }

    private companion object {
        const val PROBE_TAG = "focus-scale-probe"
    }
}
