/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、assertIsFocused、assertCountEquals、onAllNodes、onFirst、onNodeWithText、performClick、performTouchInput、click、SemanticsMatcher）、Compose runtime（CompositionLocalProvider、SideEffect、mutableStateOf）、Compose ui.focus（FocusDirection、FocusManager）与 platform（LocalFocusManager、LocalInputModeManager、InputModeManager）与 input.InputMode、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、LocalAppHaptics、AppHapticsController、HapticTier、Role/SemanticsProperties、主源码 SwitchRow、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 SettingsSwitchRowBehaviorTest（点击行标题区域切换一次并触发 SELECT 触觉、点击开关视觉区域切换一次且不重复回调/触觉、整行仅一个 Role.Switch 语义节点且内层 AppSwitch 不参与焦点停靠，3 个用例）
[POS]: test/ui/settings 的 SwitchRow 真实交互行为测试（Robolectric + Compose UI）。验证整行点击与内层开关点击各自只回调一次、触觉档位正确、语义与焦点均只有整行节点，经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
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
class SettingsSwitchRowBehaviorTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val tiers = mutableListOf<HapticTier>()
    private val recorder = AppHapticsController { tiers += it }

    private val switchNode = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
    private val keyboardInputMode = object : InputModeManager {
        override val inputMode: InputMode = InputMode.Keyboard

        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun setSwitchRowContent(
        checked: androidx.compose.runtime.MutableState<Boolean>,
        changes: MutableList<Boolean>,
        withSibling: Boolean = false,
        onFocusManager: (FocusManager) -> Unit = {},
    ) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                CompositionLocalProvider(
                    LocalAppHaptics provides recorder,
                    LocalInputModeManager provides keyboardInputMode,
                ) {
                    val focusManager = LocalFocusManager.current
                    SideEffect { onFocusManager(focusManager) }
                    Column {
                        SwitchRow(
                            title = "自动下一集",
                            subtitle = "播放结束后自动播放下一项",
                            checked = checked.value,
                            onCheckedChange = { next ->
                                changes += next
                                checked.value = next
                            },
                        )
                        if (withSibling) {
                            Text(
                                text = "下一项",
                                modifier = Modifier
                                    .focusable()
                                    .semantics { contentDescription = "下一项" },
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun clicking_row_title_area_toggles_once_with_select_haptic() {
        val checked = mutableStateOf(false)
        val changes = mutableListOf<Boolean>()
        setSwitchRowContent(checked, changes)

        val row = composeRule.onAllNodes(switchNode).onFirst()
        row.performTouchInput { click(Offset(width * 0.2f, height / 2f)) }
        composeRule.waitForIdle()

        assertEquals(listOf(true), changes)
        assertEquals(listOf(HapticTier.SELECT), tiers)
    }

    @Test
    fun clicking_switch_visual_area_toggles_once_without_double_callback_or_haptic() {
        val checked = mutableStateOf(false)
        val changes = mutableListOf<Boolean>()
        setSwitchRowContent(checked, changes)

        val row = composeRule.onAllNodes(switchNode).onFirst()
        row.performTouchInput { click(Offset(width - 24f, height / 2f)) }
        composeRule.waitForIdle()

        assertEquals(listOf(true), changes)
        assertEquals(listOf(HapticTier.SELECT), tiers)
    }

    @Test
    fun row_is_single_switch_semantic_node_and_inner_switch_skips_focus_stop() {
        // focus mode debug
        val checked = mutableStateOf(false)
        val changes = mutableListOf<Boolean>()
        lateinit var focusManager: FocusManager
        setSwitchRowContent(checked, changes, withSibling = true) { focusManager = it }

        composeRule.onAllNodes(switchNode).assertCountEquals(1)
        composeRule.onNodeWithText("自动下一集").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true), changes)

        var firstMove = false
        composeRule.runOnIdle { firstMove = focusManager.moveFocus(FocusDirection.Next) }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue("firstMove=$firstMove", firstMove)
        composeRule.onAllNodes(switchNode).onFirst().assertIsFocused()

        var secondMove = false
        composeRule.runOnIdle { secondMove = focusManager.moveFocus(FocusDirection.Next) }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue("secondMove=$secondMove", secondMove)
        composeRule.onNodeWithText("下一项").assertIsFocused()
    }
}
