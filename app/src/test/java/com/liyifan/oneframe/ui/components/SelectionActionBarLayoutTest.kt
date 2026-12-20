/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、android.app.Application、Compose foundation（Box、requiredWidth）、Compose runtime.CompositionLocalProvider、Compose ui.platform.LocalDensity、Compose unit.Density、Compose UI Test（createComposeRule、onNodeWithText、fetchSemanticsNode）、Compose semantics（SemanticsActions、getOrNull）、Compose text（TextLayoutResult、TextOverflow）、Compose unit.dp、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、AppIcons、主源码 SelectionActionBar、SelectionActionBarButton 与 SELECTION_ACTION_BAR_COUNT_MAX_LINES、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 SelectionActionBarLayoutTest（数量文本行数上限 2 且溢出省略、2.0× 字号 360dp 窄屏带四个操作按钮时「已选 12 项」两行完整不截断，2 个用例）
[POS]: test/ui/components 的 SelectionActionBar 数量文本布局测试。以真实 Compose 排版结果断言行数上限与窄屏大字号可读性，不依赖源码字符串或截图。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class SelectionActionBarLayoutTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setBar(countText: String, widthDp: Int = 360, systemFontScale: Float = 2f, actions: Boolean = true) {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = systemFontScale),
            ) {
                OneFrameTheme(
                    selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER),
                ) {
                    Box(modifier = Modifier.requiredWidth(widthDp.dp)) {
                        SelectionActionBar(countText = countText) {
                            if (actions) {
                                repeat(4) {
                                    SelectionActionBarButton(
                                        icon = AppIcons.DeleteOutline,
                                        hint = "操作",
                                        onClick = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun layoutResultOf(text: String): TextLayoutResult {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("数量文本节点缺少 GetTextLayoutResult 语义", action)
        action!!.invoke(results)
        return results.first()
    }

    @Test
    fun count_text_is_capped_at_two_lines_with_ellipsis() {
        val longText = "已选 1234567890 项，".repeat(8)
        setBar(countText = longText)

        val layout = layoutResultOf(longText)
        assertEquals(SELECTION_ACTION_BAR_COUNT_MAX_LINES, layout.layoutInput.maxLines)
        assertEquals(TextOverflow.Ellipsis, layout.layoutInput.overflow)
        assertEquals("超长数量文本必须限制在两行内", 2, layout.lineCount)
        assertTrue("第二行溢出必须省略", layout.isLineEllipsized(1))
    }

    @Test
    fun selected_count_text_fits_on_two_lines_at_two_x_font_on_narrow_screen() {
        val text = "已选 12 项"
        setBar(countText = text)

        val layout = layoutResultOf(text)
        assertEquals(SELECTION_ACTION_BAR_COUNT_MAX_LINES, layout.layoutInput.maxLines)
        assertEquals(TextOverflow.Ellipsis, layout.layoutInput.overflow)
        assertEquals("单行会截断时允许折到两行", 2, layout.lineCount)
        assertFalse("2.0× 字号 360dp 窄屏下「已选 12 项」不得被省略截断", layout.isLineEllipsized(layout.lineCount - 1))
        assertFalse("数量文本不得出现视觉溢出", layout.hasVisualOverflow)
    }
}
