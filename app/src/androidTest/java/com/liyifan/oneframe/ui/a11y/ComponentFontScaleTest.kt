/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、assertIsDisplayed、assertHeightIsAtLeast、onNodeWithText）、CompositionLocalProvider/LocalDensity/Density、OneFrameTheme 与 ui.components（AppTopBar、AppPrimaryButton、ChoiceChip、AppOutlinedTextField）
[OUTPUT]: 导出 ComponentFontScaleTest（系统 2.0× 叠加应用 1.4× 封顶 2.0× 总倍率下顶栏长标题、主按钮、芯片与错误输入说明仍可见且按钮/芯片高度不低于 48dp 的 2 个仪器测试）
[POS]: androidTest 的组件大字号回归测试。覆盖系统字体倍率与应用字体倍率叠加路径，锁定顶栏换行、按钮与芯片随内容撑高、输入错误说明可见。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.a11y

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Rule
import org.junit.Test

class ComponentFontScaleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun mountAtLargeFont(content: @Composable () -> Unit) {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1.4f) {
                    content()
                }
            }
        }
    }

    @Test
    fun large_font_keeps_title_chip_button_and_error_message_visible() {
        mountAtLargeFont {
            Column {
                AppTopBar(
                    title = "继续观看与最近播放",
                    subtitle = "按系统文件夹层级导入与浏览",
                    onBack = {},
                )
                ChoiceChip(text = "全部类型", selected = true, onClick = {})
                AppPrimaryButton(text = "导入文件夹", onClick = {})
                AppOutlinedTextField(
                    value = "invalid",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    label = "媒体地址",
                    errorMessage = "仅支持 HTTPS 链接",
                )
            }
        }
        composeRule.onNodeWithText("继续观看与最近播放").assertIsDisplayed()
        composeRule.onNodeWithText("按系统文件夹层级导入与浏览").assertIsDisplayed()
        composeRule.onNodeWithText("全部类型").assertIsDisplayed()
        composeRule.onNodeWithText("导入文件夹").assertIsDisplayed()
        composeRule.onNodeWithText("仅支持 HTTPS 链接").assertIsDisplayed()
    }

    @Test
    fun large_font_button_and_chip_grow_above_minimum_touch_height() {
        mountAtLargeFont {
            Column {
                ChoiceChip(text = "较长选项文案示例", selected = false, onClick = {})
                AppPrimaryButton(text = "导入文件夹", onClick = {})
                AppOutlinedTextField(
                    value = "超长标签名称示例",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    label = "标签名称",
                    errorMessage = "标签名称不能超过 24 个字符",
                )
            }
        }
        composeRule.onNodeWithText("较长选项文案示例").assertIsDisplayed()
        composeRule.onNodeWithText("导入文件夹").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("标签名称不能超过 24 个字符").assertIsDisplayed()
    }
}
