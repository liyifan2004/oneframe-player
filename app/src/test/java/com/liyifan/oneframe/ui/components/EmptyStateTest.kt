/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、Application、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithTag、isHeading、assert、fetchSemanticsNode、getUnclippedBoundsInRoot）、OneFrameTheme、AppTextStyles、AppIcons、AppIconSize、AppComponentTokens 与 ui.components（EmptyState、EmptyStateTone、resolveEmptyStateTone、EMPTY_STATE_ICON_TEST_TAG）、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 EmptyStateTest（空态图标尺寸 32dp 与容器 token 56dp、标题使用 AppTextStyles.heading 并带 heading 语义、说明使用 AppTextStyles.caption、错误图标 danger 与警告图标 warning 纯规则映射，5 个用例）
[POS]: test/ui/components 的 EmptyState Robolectric + Compose UI 语义与 token 测试。锁定空态图标 32dp、标题 heading 与错误/警告语义档映射，防止空态层级与色彩语义回退。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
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
class EmptyStateTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setEmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector = AppIcons.FolderOpen) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                EmptyState(
                    icon = icon,
                    title = "空标题",
                    description = "空说明",
                )
            }
        }
    }

    @Test
    fun empty_state_icon_uses_32dp_token_inside_56dp_container_token() {
        setEmptyState()
        val iconBounds = composeRule
            .onNodeWithTag(EMPTY_STATE_ICON_TEST_TAG, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("空态图标宽度必须为 32dp", AppIconSize.empty, iconBounds.right - iconBounds.left)
        assertEquals("空态图标高度必须为 32dp", AppIconSize.empty, iconBounds.bottom - iconBounds.top)
        assertEquals("空态图标 token 必须为 32dp", 32.dp, AppIconSize.empty)
        assertEquals("空态图标容器 token 必须为 56dp", 56.dp, AppComponentTokens.EmptyStateIconContainerSize)
    }

    @Test
    fun empty_state_title_is_heading_with_heading_text_style() {
        setEmptyState()
        composeRule.onNodeWithText("空标题", useUnmergedTree = true).assert(isHeading())
        val titleStyle = textStyleOf("空标题")
        assertStyleEquals(AppTextStyles.heading, titleStyle)
        assertEquals("空态标题字号必须为 17sp", 17f, titleStyle.fontSize.value, 0f)
    }

    @Test
    fun empty_state_description_uses_caption_text_style() {
        setEmptyState()
        val descriptionStyle = textStyleOf("空说明")
        assertStyleEquals(AppTextStyles.caption, descriptionStyle)
        assertEquals("空态说明字号必须为 13sp", 13f, descriptionStyle.fontSize.value, 0f)
    }

    @Test
    fun empty_state_error_and_warning_icons_resolve_semantic_tone() {
        assertEquals(
            EmptyStateTone.ERROR,
            resolveEmptyStateTone(AppIcons.ErrorOutline, EmptyStateTone.NEUTRAL),
        )
        assertEquals(
            EmptyStateTone.WARNING,
            resolveEmptyStateTone(AppIcons.WarningAmber, EmptyStateTone.NEUTRAL),
        )
        assertEquals(
            EmptyStateTone.NEUTRAL,
            resolveEmptyStateTone(AppIcons.FolderOpen, EmptyStateTone.NEUTRAL),
        )
        assertEquals(
            "显式档位优先于图标自动判定",
            EmptyStateTone.WARNING,
            resolveEmptyStateTone(AppIcons.ErrorOutline, EmptyStateTone.WARNING),
        )
    }

    @Test
    fun empty_state_error_and_warning_tones_resolve_danger_and_warning_tints() {
        val palette = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(
            "错误档位使用 danger",
            palette.danger,
            resolveEmptyStateTint(palette.textSecondary, EmptyStateTone.ERROR, palette),
        )
        assertEquals(
            "警告档位使用 warning",
            palette.warning,
            resolveEmptyStateTint(palette.textSecondary, EmptyStateTone.WARNING, palette),
        )
        assertEquals(
            "中性档位使用 textSecondary",
            palette.textSecondary,
            resolveEmptyStateTint(palette.textSecondary, EmptyStateTone.NEUTRAL, palette),
        )
        assertEquals(
            "显式 iconTint 覆盖优先",
            palette.accent,
            resolveEmptyStateTint(palette.accent, EmptyStateTone.ERROR, palette),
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
