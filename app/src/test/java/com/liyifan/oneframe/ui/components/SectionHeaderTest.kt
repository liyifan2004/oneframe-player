/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、Application、Compose UI Test（createComposeRule、onNodeWithText、isHeading、fetchSemanticsNode）、OneFrameTheme、AppTextStyles、TabularNumberFeature 与 ui.components.SectionHeader、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 SectionHeaderTest（标题严格使用 AppTextStyles.heading 并带 heading 语义、计数使用 AppTextStyles.caption 与等宽数字特性、两者字号不同锁定层级，2 个用例）
[POS]: test/ui/components 的 SectionHeader Robolectric + Compose UI 语义与字阶测试。锁定分组标题 heading 17/600 高于条目 item 的层级真相，防止分组标题与计数回退到同字号。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.TabularNumberFeature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
class SectionHeaderTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    @Test
    fun section_title_uses_heading_role_and_heading_text_style() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                SectionHeader(title = "最近播放", meta = "3 项")
            }
        }
        composeRule.onNodeWithText("最近播放").assert(isHeading())
        val titleStyle = textStyleOf("最近播放")
        assertStyleEquals(AppTextStyles.heading, titleStyle)
        assertEquals("分组标题字号必须为 17sp", 17f, titleStyle.fontSize.value, 0f)
        assertEquals("分组标题字重必须为 SemiBold", AppTextStyles.heading.fontWeight, titleStyle.fontWeight)
    }

    @Test
    fun section_meta_uses_caption_with_tabular_numbers_and_differs_from_title_size() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                SectionHeader(title = "最近播放", meta = "3 项")
            }
        }
        val metaStyle = textStyleOf("3 项")
        assertStyleEquals(AppTextStyles.caption, metaStyle)
        assertEquals("计数必须为 13sp", 13f, metaStyle.fontSize.value, 0f)
        assertEquals("计数保持等宽数字特性", TabularNumberFeature, metaStyle.fontFeatureSettings)
        assertNotEquals(
            "分组标题与计数不得同字号",
            textStyleOf("最近播放").fontSize,
            metaStyle.fontSize,
        )
    }

    private fun textStyleOf(text: String): TextStyle {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("文本节点缺少 GetTextLayoutResult 语义：$text", action)
        action!!.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertStyleEquals(expected: TextStyle, actual: TextStyle) {
        assertEquals("字号", expected.fontSize, actual.fontSize)
        assertEquals("行高", expected.lineHeight, actual.lineHeight)
        assertEquals("字重", expected.fontWeight, actual.fontWeight)
        assertEquals("字距", expected.letterSpacing, actual.letterSpacing)
    }
}
