/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Compose foundation（background、Box、fillMaxSize）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、assertExists、assertIsDisplayed）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、ui.player.VolumeSheetContent、R.string.player_* 资源与 testing.DebugVariantComposeUiRule、JUnit RuleChain
[OUTPUT]: 导出 VolumeSheetVisibilityTest（音量面板首屏可见音量值、软件增益标识与均衡器入口标题/开关，2 个用例）
[POS]: test/ui/player 的音量入口面板可见性 Robolectric + Compose UI 测试，锁定音量放回固定首屏后点击打开的音量面板直接露出均衡器与增益入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class VolumeSheetVisibilityTest {
    private val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun renderVolumeSheet(level: Float, equalizerSupported: Boolean = true) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    VolumeSheetContent(
                        level = level,
                        onLevelChange = {},
                        onCommit = {},
                        onDismiss = {},
                        equalizerSupported = equalizerSupported,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun volumePanelShowsEqualizerEntryOnFirstScreen() {
        renderVolumeSheet(level = 1f)
        composeRule.onNodeWithText(context.getString(R.string.player_equalizer_title))
            .assertExists()
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_equalizer_switch_description))
            .assertExists()
            .assertIsDisplayed()
    }

    @Test
    fun volumePanelShowsSoftwareGainBadgeForBoostedLevel() {
        renderVolumeSheet(level = 1.5f)
        composeRule.onNodeWithText(context.getString(R.string.player_volume_software_gain))
            .assertExists()
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_equalizer_title))
            .assertExists()
            .assertIsDisplayed()
    }
}
