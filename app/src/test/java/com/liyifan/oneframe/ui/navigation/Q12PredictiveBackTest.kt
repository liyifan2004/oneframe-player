/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Context、androidx.activity（ComponentActivity、BackEventCompat）、androidx.compose（foundation Box/clickable/fillMaxSize、material3 Text、runtime CompositionLocalProvider/collectAsState/mutableStateOf、ui Modifier）、androidx.compose.ui.test（createAndroidComposeRule、onAllNodesWithText、onFirst、performClick）、androidx.navigation.compose（NavHost/rememberNavController/composable）、testing.DebugVariantComposeUiRule 与 KotlinSourceScanner、data（AppSettingsRepository、ThumbnailStore）、domain.AppAppearance、ui.settings（LocalAppSettingsRepository、SettingsRoute）、ui.components（AppNavigationBackHandler、LocalThumbnailStore）、ui.theme.OneFrameTheme 与 ui.settings.SettingsScreen.kt、ui.search.SearchScreen.kt、SearchViewModel.kt、ui/navigation/AppNavHost.kt、ui/about/AboutScreen.kt、ui/tags/TagsScreen.kt、ui/hidden/HiddenMediaScreen.kt、ui/playbackhistory/PlaybackHistoryScreen.kt、ui/folder/FolderRouteBackDispatcher.kt、ui/importflow/ImportRoute.kt、ui/player/PlayerScreen.kt 源码
[OUTPUT]: 导出 Q12PredictiveBackTest（设置二级页侧滑返回跟手：手势进度驱动 SeekableTransitionState 过渡、取消回弹、完成回概览；NavHost 预测式返回在页面内启用返回处理器时被拦截、无处理器时按进度显示双页并取消恢复；设置/搜索/其余路由二级页预测式返回源码门禁，3 个用例）
[POS]: test/ui/navigation 的 Q12（G-34）侧滑返回跟手门禁。锁定设置类别页经 backGestureProgress 驱动 seekTo/animateTo 的跟手过渡、搜索页移除页面内返回处理器交由 NavHost 预测式返回处理并在出栈后清理会话，以及关于/标签/隐藏媒体/播放记录详情/导入/目录/播放页的返回入口归属。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import android.app.Application
import android.content.Context
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsRoute
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q12PredictiveBackTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun sourceOf(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun setSettingsContent(context: Context) {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun dispatchBackStarted() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT),
            )
        }
        composeRule.waitForIdle()
    }

    private fun dispatchBackProgress(progress: Float) {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(200f, 1200f, progress, BackEventCompat.EDGE_LEFT),
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun settleAnimation() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1000)
        composeRule.waitForIdle()
    }

    private fun countText(text: String): Int = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun settings_category_back_follows_gesture_progress_and_cancels_or_completes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setSettingsContent(context)
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val overviewTitle = context.getString(R.string.settings_title)
        composeRule.onAllNodesWithText(appearanceTitle).onFirst().performClick()
        composeRule.waitForIdle()
        settleAnimation()
        assertEquals("进入外观类别页后仅渲染类别页", 0, countText(overviewTitle))
        assertEquals(1, countText(appearanceTitle))

        dispatchBackStarted()
        dispatchBackProgress(0.35f)
        assertEquals("手势进行中概览页进入组合", 1, countText(overviewTitle))
        assertTrue("手势进行中类别页与概览页同时渲染形成淡化过渡", countText(appearanceTitle) >= 1)

        dispatchBackProgress(0.7f)
        assertEquals("进度增大时两页仍处于过渡状态", 1, countText(overviewTitle))

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        settleAnimation()
        assertEquals("取消手势后概览页退出组合", 0, countText(overviewTitle))
        assertEquals(1, countText(appearanceTitle))

        dispatchBackStarted()
        dispatchBackProgress(0.6f)
        assertEquals(1, countText(overviewTitle))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        settleAnimation()
        assertEquals("完成手势后回到概览页", 1, countText(overviewTitle))
        assertEquals("概览页中保留外观入口行", 1, countText(appearanceTitle))
    }

    @Test
    fun navhost_predictive_back_is_blocked_by_enabled_page_handler_and_follows_without_it() {
        val handlerEnabled = mutableStateOf(true)
        val navigateToSecond = mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                if (navigateToSecond.value) {
                    val navController = rememberNavController()
                    NavHost(navController = navController, startDestination = "first") {
                        composable("first") {
                            Text(
                                "FIRST_PAGE",
                                modifier = Modifier.clickable { navController.navigate("second") },
                            )
                        }
                        composable("second") {
                            if (handlerEnabled.value) {
                                AppNavigationBackHandler(enabled = true) { navController.popBackStack() }
                            }
                            Text("SECOND_PAGE")
                        }
                    }
                }
            }
        }
        composeRule.runOnUiThread { navigateToSecond.value = true }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("FIRST_PAGE").onFirst().performClick()
        settleAnimation()
        assertEquals(1, countText("SECOND_PAGE"))
        assertEquals(0, countText("FIRST_PAGE"))

        dispatchBackStarted()
        dispatchBackProgress(0.5f)
        assertEquals("启用页面返回处理器时前页不进入预测式返回过渡", 0, countText("FIRST_PAGE"))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        settleAnimation()

        composeRule.runOnUiThread { handlerEnabled.value = false }
        composeRule.waitForIdle()
        dispatchBackStarted()
        dispatchBackProgress(0.5f)
        assertEquals("无页面处理器时 NavHost 预测式返回按进度显示前页", 1, countText("FIRST_PAGE"))
        assertEquals("无页面处理器时当前页保留参与退出过渡", 1, countText("SECOND_PAGE"))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        settleAnimation()
        assertEquals(0, countText("FIRST_PAGE"))
        assertEquals(1, countText("SECOND_PAGE"))
    }

    @Test
    fun second_level_pages_predictive_back_contract() {
        val settings = sourceOf("ui/settings/SettingsScreen.kt")
        val settingsCode = KotlinSourceScanner.maskNonCode(settings)
        assertTrue(
            "设置页类别返回按手势进度 seekTo 并在取消/切换时 animateTo",
            settings.contains("rememberAppBackState()") &&
                settingsCode.contains("pageTransitionState.seekTo(") &&
                settingsCode.contains("targetState = SettingsPage.OVERVIEW") &&
                settingsCode.contains("backState.backGestureProgress") &&
                settingsCode.contains("pageTransitionState.animateTo(") &&
                Regex("""pageTransition\.AnimatedContent\(""").containsMatchIn(settingsCode),
        )
        val search = sourceOf("ui/search/SearchScreen.kt")
        val searchCode = KotlinSourceScanner.maskNonCode(search)
        assertFalse(
            "搜索页不得启用页面内返回处理器阻断 NavHost 预测式返回",
            searchCode.contains("AppNavigationBackHandler(") ||
                Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\s*[({]""").containsMatchIn(searchCode),
        )
        val searchViewModel = KotlinSourceScanner.maskNonCode(sourceOf("ui/search/SearchViewModel.kt"))
        assertTrue(
            "搜索页出栈由 ViewModel.onCleared 清理会话",
            Regex("""override fun onCleared\(\)\s*\{\s*if \(!sessionCleared\) clearSessionOnLeave\(\)""")
                .containsMatchIn(searchViewModel),
        )
        val routePages = listOf(
            "ui/about/AboutScreen.kt",
            "ui/tags/TagsScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
            "ui/playbackhistory/PlaybackHistoryScreen.kt",
        )
        routePages.forEach { path ->
            val code = KotlinSourceScanner.maskNonCode(sourceOf(path))
            assertFalse(
                "$path 不得启用页面内返回处理器阻断 NavHost 预测式返回",
                code.contains("AppNavigationBackHandler(") ||
                    Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\s*[({]""").containsMatchIn(code),
            )
        }
        val folder = KotlinSourceScanner.maskNonCode(sourceOf("ui/folder/FolderRouteBackDispatcher.kt"))
        assertTrue(
            "目录页参照行为只在内层状态启用返回处理器，根路径交 NavHost 预测式返回",
            folder.contains("AppNavigationBackHandler(enabled = canHandleBack)"),
        )
        val importRoute = KotlinSourceScanner.maskNonCode(sourceOf("ui/importflow/ImportRoute.kt"))
        assertTrue(
            "导入页仅在搜索/子目录状态启用返回处理器，根页交 NavHost 预测式返回",
            importRoute.contains("AppNavigationBackHandler(") &&
                importRoute.contains("searchExpanded ||") &&
                importRoute.contains("uiState.currentPath.isNotEmpty()"),
        )
        val player = sourceOf("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页保留返回手势进度驱动控制层淡出预览",
            player.contains("backState.backGestureProgress") &&
                sourceOf("ui/player/PlayerScreenLayout.kt")
                    .contains("alpha = 1f - backHideControlsProgress().coerceIn(0f, 1f)"),
        )
    }
}
