/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、AndroidX Activity ComponentActivity、Compose UI Test（createAndroidComposeRule、hasScrollAction、hasText、onNode、onRoot、performScrollToNode）、Compose runtime（CompositionLocalProvider、collectAsState、getValue、mutableStateOf、setValue）、Roborazzi（captureRoboImage、RoborazziOptions）、AppSettingsRepository、ThumbnailStore、AppAccentId、AppAppearance、AppThemeMode、OneFrameTheme、MotionOptions、LocalMotionOptions、LocalThumbnailStore、SettingsRoute、SettingsPage、SettingsPageRequest、LocalAppSettingsRepository、LocalSettingsVersionName、DebugVariantComposeUiRule 与 SCREENSHOT_CURRENT_VERSION_NAME
[OUTPUT]: 导出 Q18RedesignScreenshotTest（默认态/增强动效/长动效/两档叠加 × 浅色/深色共 8 张 q18_motion_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q18 动效可选项 Roborazzi 验收证据测试。渲染真实设置播放页并滚动到动效可选项卡片，按设置仓库状态经 LocalMotionOptions 注入根组合，呈现两个默认关闭开关在四种组合下的浅深外观；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.LocalSettingsVersionName
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.settings.SettingsRoute
import com.liyifan.oneframe.ui.theme.LocalMotionOptions
import com.liyifan.oneframe.ui.theme.MotionOptions
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q18RedesignScreenshotTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q18 动效可选项截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)
        .around(roborazziTaskGate)
        .around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    @Test
    fun capture_motion_option_states_light_and_dark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
                LocalSettingsVersionName provides SCREENSHOT_CURRENT_VERSION_NAME,
                LocalMotionOptions provides MotionOptions(
                    enhancedMotionEnabled = settings.enhancedMotionEnabled,
                    longMotionEnabled = settings.longMotionEnabled,
                ),
            ) {
                OneFrameTheme(appearance = appearance, fontScale = 1f) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { SettingsPageRequest.request(SettingsPage.PLAYBACK) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("长动效（motionLong）"))
        composeRule.waitForIdle()

        motionStates.forEach { (slug, enhanced, long) ->
            composeRule.runOnUiThread {
                repository.setEnhancedMotionEnabled(enhanced)
                repository.setLongMotionEnabled(long)
            }
            composeRule.waitForIdle()
            captureLightAndDark("q18_motion_$slug") { appearance = it }
        }
    }

    private fun captureLightAndDark(
        namePrefix: String,
        appearanceSetter: (AppAppearance) -> Unit,
    ) {
        composeRule.runOnUiThread { appearanceSetter(lightAppearance) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(THEME_SETTLE_MS)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${namePrefix}_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { appearanceSetter(darkAppearance) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(THEME_SETTLE_MS)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${namePrefix}_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private companion object {
        const val THEME_SETTLE_MS: Long = 500L

        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )

        val motionStates: List<Triple<String, Boolean, Boolean>> = listOf(
            Triple("default", false, false),
            Triple("enhanced", true, false),
            Triple("long", false, true),
            Triple("both", true, true),
        )
    }
}
