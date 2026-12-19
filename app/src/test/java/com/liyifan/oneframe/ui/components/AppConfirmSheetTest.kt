/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithText、assertIsFocused、performClick、waitForIdle）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、LocalAppHaptics、AppHapticsController、HapticTier 与主源码 AppConfirmSheet/AppConfirmSheetTexts/AppConfirmSheetOptions、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppConfirmSheetTest（默认焦点在取消按钮、取消点击触发 onDismiss 与 TAP 触觉、破坏确认按钮触发 onConfirm 与 DESTRUCTIVE 触觉、确认中禁用确认并保留加载态）
[POS]: ui/components 的新 AppConfirmSheet Robolectric + Compose UI 测试。验证弹层默认安全焦点、确认/取消回调与触觉档，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
class AppConfirmSheetTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val tiers = mutableListOf<HapticTier>()
    private val recorder = AppHapticsController { tiers += it }

    private val texts = AppConfirmSheetTexts(
        title = "移除文件夹",
        message = "仅从媒体库移除，原文件不会被删除。",
        confirmText = "移除",
        dismissText = "取消",
    )

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                CompositionLocalProvider(LocalAppHaptics provides recorder) {
                    content()
                }
            }
        }
    }

    @Test
    fun default_focus_is_on_cancel_button() {
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = {},
                options = AppConfirmSheetOptions(destructive = true),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").assertIsFocused()
    }

    @Test
    fun destructive_confirm_triggers_callback_and_destructive_haptic() {
        var confirmed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = { confirmed = true },
                onDismiss = {},
                options = AppConfirmSheetOptions(destructive = true),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("移除").performClick()
        composeRule.waitForIdle()
        assertTrue(confirmed)
        assertEquals(listOf(HapticTier.DESTRUCTIVE), tiers)
    }

    @Test
    fun cancel_click_closes_sheet_and_triggers_tap_haptic() {
        var dismissed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = { dismissed = true },
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun confirming_disables_confirm_button_and_blocks_duplicate_confirm() {
        var confirmed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = { confirmed = true },
                onDismiss = {},
                options = AppConfirmSheetOptions(confirming = true),
            )
        }
        composeRule.waitForIdle()
        val confirm = composeRule.onNodeWithText("移除")
        confirm.assertIsNotEnabled()
        confirm.performClick()
        composeRule.waitForIdle()
        assertFalse(confirmed)
        assertTrue(tiers.isEmpty())
    }
}
