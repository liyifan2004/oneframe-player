/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode）、ui.settings.SettingsOverviewPreviewContent
[OUTPUT]: 导出 SettingsOverviewScreenshotTest（设置概览页浅色/深色 × 琥珀/墨绿/莓红 6 张外观矩阵 golden 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的设置概览外观矩阵 Roborazzi 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经前置假设跳过；直接渲染真实 SettingsOverviewPreviewContent，验证中性图标与分组结构在三强调色下的观感。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.settings.SettingsOverviewPreviewContent
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
@Config(sdk = [34], application = Application::class)
class SettingsOverviewScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "设置概览外观矩阵 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(roborazziTaskGate).around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_overview_appearance_matrix_at_width_400dp() {
        var currentAppearance by mutableStateOf(
            AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
        )
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appDesignPalette.bg),
                ) {
                    key(currentAppearance) {
                        SettingsOverviewPreviewContent(
                            appearance = currentAppearance,
                            versionName = "0.0.0",
                        )
                    }
                }
            }
        }
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val appearance = AppAppearance(mode = mode, accent = accent)
                composeRule.runOnUiThread { currentAppearance = appearance }
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage(
                    filePath = "settings_overview_${mode.name.lowercase()}_${accent.name.lowercase()}_w400dp.png",
                    roborazziOptions = roborazziOptions,
                )
            }
        }
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
