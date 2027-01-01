/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、Config、GraphicsMode）、AndroidX Activity ComponentActivity、Compose UI Test（createAndroidComposeRule、hasScrollAction、hasText、onNode、onNodeWithText、performClick、performScrollToNode）、Compose runtime（CompositionLocalProvider、collectAsState）、Android Context、AppSettingsRepository、ThumbnailStore、OneFrameTheme、SettingsRoute、SettingsPage、SettingsPageRequest、LocalAppSettingsRepository、LocalThumbnailStore、LocalSettingsVersionName、testing.DebugVariantComposeUiRule、KotlinSourceScanner
[OUTPUT]: 导出 Q18MotionOptionsTest（真实设置页播放页点击「增强动效」「长动效（motionLong）」行切换并落库、重建仓库（模拟杀进程重进）后保持、默认关闭、中英文案齐备与数据/页面/根组合接线源码门禁，3 个用例）
[POS]: test/ui/settings 的 Q18 动效可选项界面与持久化测试（Robolectric + Compose UI）。验证两个开关默认关闭、点击落库与重建后保持，并锁定设置播放页、仓库回调和 MainActivity 的 LocalMotionOptions 注入接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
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
class Q18MotionOptionsTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    @Test
    fun motion_switches_default_off_toggle_repository_and_survive_recreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
                LocalSettingsVersionName provides "test",
            ) {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse(repository.snapshot().enhancedMotionEnabled)
        assertFalse(repository.snapshot().longMotionEnabled)

        composeRule.runOnUiThread { SettingsPageRequest.request(SettingsPage.PLAYBACK) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("增强动效"))
        composeRule.onNodeWithText("增强动效").performClick()
        composeRule.waitForIdle()
        assertTrue("点击增强动效行后落库开启", repository.snapshot().enhancedMotionEnabled)
        assertFalse(repository.snapshot().longMotionEnabled)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("长动效（motionLong）"))
        composeRule.onNodeWithText("长动效（motionLong）").performClick()
        composeRule.waitForIdle()
        assertTrue("点击长动效行后落库开启", repository.snapshot().longMotionEnabled)

        val reopened = AppSettingsRepository(context)
        assertTrue("重建仓库（模拟杀进程重进）后增强动效保持开启", reopened.snapshot().enhancedMotionEnabled)
        assertTrue("重建仓库（模拟杀进程重进）后长动效保持开启", reopened.snapshot().longMotionEnabled)
    }

    @Test
    fun motion_switch_copy_exists_in_chinese_and_english() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("增强动效", context.getString(R.string.settings_enhanced_motion_title))
        assertTrue(context.getString(R.string.settings_enhanced_motion_subtitle).contains("关闭时保持默认克制动效"))
        assertEquals("长动效（motionLong）", context.getString(R.string.settings_long_motion_title))
        assertTrue(context.getString(R.string.settings_long_motion_subtitle).contains("叠加"))
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val resDir = File(KotlinSourceScanner.resolveMainJavaDir(workingDir).parentFile, "res")
        val englishStrings = File(resDir, "values-en/strings_settings.xml").readText(Charsets.UTF_8)
        listOf(
            "settings_enhanced_motion_title",
            "settings_enhanced_motion_subtitle",
            "settings_long_motion_title",
            "settings_long_motion_subtitle",
        ).forEach { name ->
            assertTrue("英文资源 $name 存在", englishStrings.contains("name=\"$name\""))
        }
    }

    @Test
    fun motion_option_switches_and_wiring_are_locked_in_sources() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .readText(Charsets.UTF_8)

        val playbackPage = source("ui/settings/SettingsPlaybackPage.kt")
        val cardStart = playbackPage.indexOf("motion-options-card")
        assertTrue("播放页存在独立动效可选项卡片", cardStart >= 0)
        val nextItem = playbackPage.indexOf("item(key =", cardStart + 1)
        val cardBlock = playbackPage.substring(cardStart, if (nextItem < 0) playbackPage.length else nextItem)
        assertEquals("动效卡片内恰有两个开关行", 2, Regex("""SwitchRow\(""").findAll(cardBlock).count())
        assertSourceContains(
            "动效卡片包含两个标题、两个回调与设置值",
            cardBlock,
            "R.string.settings_enhanced_motion_title",
            "R.string.settings_enhanced_motion_subtitle",
            "R.string.settings_long_motion_title",
            "R.string.settings_long_motion_subtitle",
            "checked = settings.enhancedMotionEnabled",
            "checked = settings.longMotionEnabled",
            "onCheckedChange = actions.onEnhancedMotionEnabledChange",
            "onCheckedChange = actions.onLongMotionEnabledChange",
        )
        assertSourceContains(
            "设置页把两个开关回调接到设置仓库",
            source("ui/settings/SettingsScreen.kt"),
            "onEnhancedMotionEnabledChange = repository::setEnhancedMotionEnabled",
            "onLongMotionEnabledChange = repository::setLongMotionEnabled",
        )
        assertSourceContains(
            "根组合按设置值注入 LocalMotionOptions",
            source("MainActivity.kt"),
            "LocalMotionOptions provides motionOptions",
            "enhancedMotionEnabled = appSettings.enhancedMotionEnabled",
            "longMotionEnabled = appSettings.longMotionEnabled",
        )
        assertSourceContains(
            "仓库读写两个默认关闭的开关键",
            source("data/AppSettingsRepository.kt"),
            "SettingsCodec.KEY_ENHANCED_MOTION_ENABLED",
            "SettingsCodec.KEY_LONG_MOTION_ENABLED",
            "fun setEnhancedMotionEnabled",
            "fun setLongMotionEnabled",
        )
        assertFalse(SettingsCodec.DEFAULT_ENHANCED_MOTION_ENABLED)
        assertFalse(SettingsCodec.DEFAULT_LONG_MOTION_ENABLED)
    }

    private fun assertSourceContains(message: String, source: String, vararg fragments: String) {
        fragments.forEach { fragment ->
            assertTrue("$message（缺少 $fragment）", source.contains(fragment))
        }
    }
}
