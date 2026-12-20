/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、StateRestorationTester、hasText/hasClickAction/hasSetTextAction、performClick/performTextInput/assertTextContains/assertIsDisplayed）、CompositionLocalProvider、OneFrameTheme、SettingsRoute、LocalAppSettingsRepository/LocalThumbnailStore、AppSettingsRepository、ThumbnailStore、InstrumentationRegistry 与 R.string 的 settings_section_appearance、appearance_mode_dark 与 settings_search_label
[OUTPUT]: 导出 ScreenStateRestorationTest（设置二级页主题外观在 StateRestorationTester 模拟保存实例状态重建后保持、设置概览搜索词在模拟重建后保持，2 个状态恢复仪器测试）
[POS]: androidTest 的屏幕状态恢复测试。挂载生产 SettingsRoute，经 StateRestorationTester 模拟进程/配置重建，验证 rememberSaveable 页面与搜索词状态恢复且返回概览不被重置。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsRoute
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Rule
import org.junit.Test

class ScreenStateRestorationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun settings_subpage_survives_saved_state_restoration() {
        val restorationTester = StateRestorationTester(composeRule)
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        restorationTester.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = AppAppearance()) { SettingsRoute(onBack = {}) }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val darkModeLabel = context.getString(R.string.appearance_mode_dark)
        composeRule.waitUntil(timeoutMillis = 5_000L) { hasNodeWithText(appearanceTitle) }

        composeRule.onNode(hasText(appearanceTitle) and hasClickAction()).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { hasNodeWithText(darkModeLabel) }
        composeRule.onNodeWithText(darkModeLabel).assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 5_000L) { hasNodeWithText(darkModeLabel) }
        composeRule.onNodeWithText(darkModeLabel).assertIsDisplayed()
    }

    @Test
    fun settings_overview_search_query_survives_saved_state_restoration() {
        val restorationTester = StateRestorationTester(composeRule)
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        restorationTester.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = AppAppearance()) { SettingsRoute(onBack = {}) }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("字幕")
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).assertTextContains("字幕")

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction()).assertTextContains("字幕")
    }

    private fun hasNodeWithText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
}
