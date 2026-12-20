/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithText、assertIsDisplayed、assertHasNoClickAction、performClick）、CompositionLocalProvider、LocalLayoutDirection、LayoutDirection.Rtl、OneFrameTheme、同包 BreadcrumbBar 与 domain.Breadcrumb；依赖 JUnit4 断言
[OUTPUT]: 导出 BreadcrumbBarRtlTest（RTL 下面包屑展示与父级点击回调、当前层级不可点击 2 个仪器测试）
[POS]: androidTest 的面包屑 RTL 渲染与交互测试。使用无资源依赖的固定层级列表，验证 RTL 布局下面包屑可见且导航回调仍按 path 触发。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BreadcrumbBarRtlTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val crumbs = listOf(
        Breadcrumb(path = "/", label = "Root"),
        Breadcrumb(path = "/Music", label = "Music"),
        Breadcrumb(path = "/Music/Live", label = "Live"),
    )

    private fun launchRtlBreadcrumb(onNavigate: (String) -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OneFrameTheme(appearance = AppAppearance()) {
                    Box(modifier = Modifier.requiredSize(width = 320.dp, height = 80.dp)) {
                        BreadcrumbBar(crumbs = crumbs, onNavigate = onNavigate)
                    }
                }
            }
        }
    }

    @Test
    fun rtl_renders_all_crumbs_and_parent_click_navigates() {
        val navigated = mutableListOf<String>()
        launchRtlBreadcrumb { navigated += it }

        composeRule.onNodeWithText("Root").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Music").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Live").assertIsDisplayed()

        assertEquals(listOf("/", "/Music"), navigated)
    }

    @Test
    fun rtl_current_crumb_is_not_clickable() {
        val navigated = mutableListOf<String>()
        launchRtlBreadcrumb { navigated += it }

        composeRule.onNodeWithText("Live").assertIsDisplayed().assertHasNoClickAction()
        assertEquals(emptyList<String>(), navigated)
    }
}
