/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onAllNodes、SemanticsMatcher、Role、fetchSemanticsNode、performClick、assertExists）、Compose runtime（mutableStateOf、getValue、setValue）、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、RootTab、RootTabShell 与 testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 RootTabBarStabilityTest（点击页签切换后底栏与各页签项边界保持不动，2 个用例）
[POS]: test/ui/navigation 的页签底栏布局稳定性测试。以固定 400dp 紧凑宽度组合真实 RootTabShell，记录点击前后页签项 boundsInRoot，锁定切换页签不产生整栏纵向或横向位移，不依赖截图。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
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
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class RootTabBarStabilityTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val tabMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun tabBounds(): List<Rect> = composeRule.onAllNodes(tabMatcher)
        .fetchSemanticsNodes()
        .map { it.boundsInRoot }

    @Test
    fun switching_tab_keeps_all_tab_item_bounds_stable() {
        var currentTab by mutableStateOf(RootTab.LIBRARY)
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            ) {
                RootTabShell(
                    currentTab = currentTab,
                    onTabSelected = { currentTab = it },
                ) {
                    Box(modifier = Modifier)
                }
            }
        }
        composeRule.waitForIdle()
        val before = tabBounds()
        assertEquals(4, before.size)
        composeRule.onAllNodes(tabMatcher)[1].performClick()
        composeRule.waitForIdle()
        assertEquals(RootTab.HISTORY, currentTab)
        val after = tabBounds()
        assertEquals("页签数量不变", before.size, after.size)
        before.forEachIndexed { index, bounds ->
            assertEquals("第 $index 个页签横向边界不得位移", bounds.left, after[index].left, 0.01f)
            assertEquals("第 $index 个页签纵向顶部不得位移", bounds.top, after[index].top, 0.01f)
            assertEquals("第 $index 个页签纵向底部不得位移", bounds.bottom, after[index].bottom, 0.01f)
            assertEquals("第 $index 个页签宽度不得变化", bounds.width, after[index].width, 0.01f)
        }
    }

    @Test
    fun switching_back_and_forth_keeps_tab_bar_height_fixed() {
        var currentTab by mutableStateOf(RootTab.LIBRARY)
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
            ) {
                RootTabShell(
                    currentTab = currentTab,
                    onTabSelected = { currentTab = it },
                ) {
                    Box(modifier = Modifier)
                }
            }
        }
        composeRule.waitForIdle()
        val initial = tabBounds()
        val order = listOf(1, 3, 2, 0)
        order.forEach { index ->
            composeRule.onAllNodes(tabMatcher)[index].performClick()
            composeRule.waitForIdle()
            val current = tabBounds()
            initial.forEachIndexed { tabIndex, bounds ->
                assertEquals(bounds, current[tabIndex])
            }
        }
        assertEquals(RootTab.LIBRARY, currentTab)
    }
}
