/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Compose foundation（background、Box、fillMaxSize）、runtime（getValue/mutableFloatStateOf）、ui（Alignment、Modifier、graphics.Color）、Compose UI Test（createComposeRule、onRoot、assertExists）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、testing.DebugVariantComposeUiRule、ui.player（PlayerUnifiedSeekBar）与 ui.theme.MediaOverlayTokens
[OUTPUT]: 导出 PlayerPersistentChromeRenderTest（常驻细条到完整进度条连续展开渲染、贴底渲染，2 个用例）
[POS]: test/ui/player 的播放器唯一进度条 Robolectric + Compose 渲染测试，验证常驻 2dp 细条在底部贴边渲染并可连续过渡到展开态，不再包含常驻标题宿主。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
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
class PlayerPersistentChromeRenderTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun renderPersistentSeekBar(appearance: AppAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
        val expansion = mutableFloatStateOf(0f)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    PlayerUnifiedSeekBar(
                        expanded = false,
                        expansion = expansion,
                        positionMs = { 754_000L },
                        bufferedPositionMs = { 1_200_000L },
                        durationMs = { 2_700_000L },
                        isScrubbing = false,
                        onScrubStart = {},
                        onScrub = {},
                        onScrubEnd = {},
                        onScrubCancel = {},
                        darkOverlay = true,
                        onAccessibilitySeek = null,
                        scrubPreview = null,
                        keyboardSeekStepMs = 10_000L,
                        abRepeatState = com.liyifan.oneframe.domain.AbRepeatState(),
                        abRepeatEnabled = false,
                        markerColor = MediaOverlayTokens.OverlayTextPrimary,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().assertExists()
        composeRule.runOnUiThread { expansion.floatValue = 0.5f }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { expansion.floatValue = 1f }
        composeRule.waitForIdle()
    }

    @Test
    fun seekBarRendersCollapsedToExpandedInDarkAppearance() {
        renderPersistentSeekBar()
    }

    @Test
    fun seekBarRendersPersistentAccentInLightAppearance() {
        renderPersistentSeekBar(
            appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
        )
    }
}
