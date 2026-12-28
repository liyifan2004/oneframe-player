/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、Box、fillMaxSize、fillMaxWidth）、runtime（CompositionLocalProvider、remember、mutableFloatStateOf、mutableStateOf、getValue、setValue）、ui（Alignment、Modifier、graphics.Color、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、AbRepeatState、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）与 ui.player（TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerCenterControls、PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement）与 ui.theme.MediaOverlayTokens
[OUTPUT]: 导出 PlayerChromeFixScreenshotTest（8 张播放器 chrome 修正验收截图：竖屏/横屏 × 呼出/常驻 × 浅色/深色，输出 player_chrome_fix_* PNG 到 app/src/test/screenshots；测试舞台注入屏幕圆角 24dp 以覆盖 R9 常驻条内缩 26dp）
[POS]: test/ui/screenshots 的播放器 chrome 修正 Roborazzi 证据测试，使用真实三段式 chrome 组件渲染四态八张图，供逐像素实测 R1–R9 与主控看图验收；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.player.BottomControlsHeightHolder
import com.liyifan.oneframe.ui.player.LocalPlayerBottomChromeState
import com.liyifan.oneframe.ui.player.LocalPlayerScreenCornerRadius
import com.liyifan.oneframe.ui.player.LocalPlayerTopBarTransition
import com.liyifan.oneframe.ui.player.PlayerBottomChromeState
import com.liyifan.oneframe.ui.player.PlayerBottomControlsLive
import com.liyifan.oneframe.ui.player.PlayerCenterControls
import com.liyifan.oneframe.ui.player.PlayerFoldPosture
import com.liyifan.oneframe.ui.player.PlayerScreenCornerRadiusSource
import com.liyifan.oneframe.ui.player.PlayerTopBarTransitionState
import com.liyifan.oneframe.ui.player.PlayerVideoBottomControlsLayer
import com.liyifan.oneframe.ui.player.SubtitleSafeAreaController
import com.liyifan.oneframe.ui.player.TabletopCenterControlsPlacement
import com.liyifan.oneframe.ui.player.TopBarOverlay
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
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
class PlayerChromeFixScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("播放器 chrome 修正截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_portrait_expanded_and_collapsed_light_and_dark() {
        captureChromeStates(orientationKey = "portrait", isLandscape = false)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_landscape_expanded_and_collapsed_light_and_dark() {
        captureChromeStates(orientationKey = "landscape", isLandscape = true)
    }

    private fun captureChromeStates(orientationKey: String, isLandscape: Boolean) {
        var appearance by mutableStateOf(lightAppearance)
        var expanded by mutableStateOf(true)
        val item = evidenceItem()
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ChromeStage(
                    item = item,
                    expanded = expanded,
                    isLandscape = isLandscape,
                )
            }
        }
        listOf(
            ChromeCapture(expanded = true, appearance = lightAppearance, fileName = "player_chrome_fix_${orientationKey}_expanded_light.png"),
            ChromeCapture(expanded = true, appearance = darkAppearance, fileName = "player_chrome_fix_${orientationKey}_expanded_dark.png"),
            ChromeCapture(expanded = false, appearance = lightAppearance, fileName = "player_chrome_fix_${orientationKey}_collapsed_light.png"),
            ChromeCapture(expanded = false, appearance = darkAppearance, fileName = "player_chrome_fix_${orientationKey}_collapsed_dark.png"),
        ).forEach { capture ->
            composeRule.runOnUiThread {
                expanded = capture.expanded
                appearance = capture.appearance
            }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = capture.fileName,
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private data class ChromeCapture(
        val expanded: Boolean,
        val appearance: AppAppearance,
        val fileName: String,
    )

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}

private fun evidenceItem(): MediaItemEntity = makeMediaItem(
    id = 9L,
    folderId = 1L,
    title = "深潜第一集",
    fileName = "深潜第一集.mp4",
    mediaType = MediaType.VIDEO,
    relativePath = "第 1 季/深潜第一集.mp4",
    parentPath = "第 1 季",
    durationMs = 2_368_000L,
    positionMs = 1_429_000L,
    uri = "content://sample/9",
)

@Composable
private fun ChromeStage(
    item: MediaItemEntity,
    expanded: Boolean,
    isLandscape: Boolean,
) {
    val expansion = remember { mutableFloatStateOf(if (expanded) 1f else 0f) }
    expansion.floatValue = if (expanded) 1f else 0f
    val chromeState = remember(expanded) {
        PlayerBottomChromeState(expansion = expansion, expanded = expanded)
    }
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaOverlayTokens.VideoBackground),
    ) {
        if (expanded) {
            ChromeExpandedOverlay(item = item, isLandscape = isLandscape)
        }
        CompositionLocalProvider(
            LocalPlayerBottomChromeState provides chromeState,
            LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
        ) {
            ChromeBottomLayer(
                expanded = expanded,
                isLandscape = isLandscape,
                subtitleSafeArea = subtitleSafeArea,
                bottomControlsHeight = bottomControlsHeight,
            )
        }
    }
}

@Composable
private fun BoxScope.ChromeExpandedOverlay(item: MediaItemEntity, isLandscape: Boolean) {
    Box(modifier = Modifier.align(Alignment.TopCenter)) {
        CompositionLocalProvider(
            LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(),
        ) {
            TopBarOverlay(
                item = item,
                folderName = "电影收藏",
                onBack = {},
                withScrim = true,
                showTitle = true,
                showPipButton = true,
                showFullscreenButton = true,
                showSettingsButton = true,
                isLandscape = isLandscape,
            )
        }
    }
    if (isLandscape) {
        Box(modifier = Modifier.align(Alignment.Center)) {
            ChromeTransportControls()
        }
    }
}

@Composable
private fun BoxScope.ChromeBottomLayer(
    expanded: Boolean,
    isLandscape: Boolean,
    subtitleSafeArea: SubtitleSafeAreaController,
    bottomControlsHeight: BottomControlsHeightHolder,
) {
    val transportSlot: (@Composable () -> Unit)? = if (isLandscape) {
        null
    } else {
        {
            ChromeTransportControls()
        }
    }
    PlayerVideoBottomControlsLayer(
        visible = true,
        controlsGestureModifier = Modifier,
        foldPosture = PlayerFoldPosture(),
        screenDensity = androidx.compose.ui.platform.LocalDensity.current,
        subtitleSafeArea = subtitleSafeArea,
        bottomControlsHeight = bottomControlsHeight,
        tabletopControlsPlacement = {
            TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f)
        },
        onTabletopPlacement = {},
        portraitTransport = transportSlot,
        transportVisible = expanded && !isLandscape,
    ) { transport, transportVisible ->
        PlayerBottomControlsLive(
            positionMs = { 1_429_000L },
            bufferedPositionMs = { 2_100_000L },
            durationMs = { 2_368_000L },
            timerLabel = { null },
            speed = { 1.2f },
            volumeLevel = { 1.5f },
            isScrubbing = false,
            onScrubStart = {},
            onScrub = {},
            onScrubEnd = {},
            onSpeedClick = {},
            onVolumeClick = {},
            onTimerClick = {},
            onLockClick = {},
            darkOverlay = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardSeekStepMs = 10_000L,
            abRepeatState = AbRepeatState(),
            abRepeatEnabled = false,
            portraitTransport = transport,
            transportVisible = transportVisible,
        )
    }
}

@Composable
private fun ChromeTransportControls() {
    PlayerCenterControls(
        isPlaying = true,
        hasPrevious = true,
        hasNext = true,
        rewindStepMs = 5_000L,
        forwardStepMs = 10_000L,
        onPrevious = {},
        onRewind = {},
        onTogglePlayPause = {},
        onForward = {},
        onNext = {},
        controlBackground = Color.Transparent,
        foreground = MediaOverlayTokens.OverlayTextPrimary,
        transparentBackground = true,
    )
}
