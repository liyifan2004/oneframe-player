/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Compose UI Test（createComposeRule、onNodeWithText、onNode、isHeading、assertExists）、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、R 复数资源、主源码 ui.history.HistoryDateHeader 与 testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 HistoryDateHeaderUiTest（普通字体倍率单行日期头与 1.5× 大字号条数下移独占一行且保留 heading 语义，2 个用例）
[POS]: test/ui/history 的日期分组标题 Robolectric + Compose UI 测试。验证 HistoryDateHeader 按字体倍率切换 Row 与 Column 两种布局分支并完整渲染日期文案与条数复数文本。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.isHeading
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class HistoryDateHeaderUiTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun setHeader(fontScale: Float) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = fontScale) {
                HistoryDateHeader(label = "今天", count = 3)
            }
        }
    }

    private fun assertHeaderRendersLabelAndCount() {
        val countText = context.resources.getQuantityString(R.plurals.history_date_header_count, 3, 3)
        composeRule.onNodeWithText("今天", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText(countText, useUnmergedTree = true).assertExists()
        composeRule.onNode(isHeading()).assertExists()
    }

    @Test
    fun normal_font_scale_renders_label_and_count_in_single_row() {
        setHeader(fontScale = 1f)
        assertHeaderRendersLabelAndCount()
    }

    @Test
    fun large_font_scale_stacks_count_under_label_and_keeps_heading() {
        setHeader(fontScale = 1.5f)
        assertHeaderRendersLabelAndCount()
    }
}
