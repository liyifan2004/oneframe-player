/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Compose foundation（background、Box、fillMaxSize）、runtime（getValue/mutableFloatStateOf/mutableStateOf/setValue）、ui（Alignment、Modifier、graphics.Color、unit.dp）、Compose UI Test（createComposeRule、onRoot、onNodeWithText、assertExists）、OneFrameTheme、AppAppearance/AppAppearance、domain（EqualizerPreset、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.player（PlayerUnifiedSeekBar、PersistentChromeHost、PlayerScreenState、AlwaysExpandedChromeExpansion）
[OUTPUT]: 导出 PlayerPersistentChromeRenderTest（圆角可用与兜底模式渲染常驻进度条、常驻标题在控制层隐藏时渲染小字号标题与路径，3 个用例）
[POS]: test/ui/player 的常驻进度条圆角适配与常驻标题 Robolectric + Compose 渲染测试，验证两条路径与标题宿主都能真实组合。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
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

    private fun renderPersistentSeekBar(screenCornerRadius: Dp?) {
        val expansion = mutableFloatStateOf(0f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    CompositionLocalProvider(
                        LocalScreenCornerRadiusOverride provides ScreenCornerRadiusOverride.Fixed(screenCornerRadius),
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
        }
        composeRule.waitForIdle()
        composeRule.onRoot().assertExists()
        composeRule.runOnUiThread { expansion.floatValue = 0.5f }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { expansion.floatValue = 1f }
        composeRule.waitForIdle()
    }

    @Test
    fun seekBarRendersCornerClipModeWhenRadiusAvailable() {
        renderPersistentSeekBar(screenCornerRadius = 36.dp)
    }

    @Test
    fun seekBarRendersShortenedEndsWhenRadiusUnavailable() {
        renderPersistentSeekBar(screenCornerRadius = null)
    }

    @Test
    fun seekBarReadsSystemCornerRadiusByDefault() {
        val expansion = mutableFloatStateOf(0f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    PlayerUnifiedSeekBar(
                        expanded = false,
                        expansion = expansion,
                        positionMs = { 10_000L },
                        bufferedPositionMs = { 20_000L },
                        durationMs = { 60_000L },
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
    }

    @Test
    fun persistentTitleHostRendersCompactTitleAndPathWhenControlsHidden() {
        val state = PlayerScreenState(
            initialDurationMs = 2_700_000L,
            initialVolumeLevel = 0.5f,
            equalizerSupportedInitially = false,
            equalizerEnabledInitially = false,
            equalizerPresetInitially = EqualizerPreset.FLAT,
        )
        state.hideControls()
        val item = makeMediaItem(
            id = 5L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            positionMs = 754_000L,
            uri = "content://sample/5",
        )
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    PersistentChromeHost(
                        item = item,
                        ui = state,
                        folderName = "电影收藏",
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深潜第一集").assertExists()
        composeRule.onNodeWithText("电影收藏/第 1 季/深潜第一集.mp4").assertExists()
    }
}
