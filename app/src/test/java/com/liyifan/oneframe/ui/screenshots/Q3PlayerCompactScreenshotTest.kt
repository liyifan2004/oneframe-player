/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、Box、BoxWithConstraints、Column、clip、fillMaxSize、fillMaxWidth、heightIn、padding）、runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、unit.dp）、OneFrameTheme、domain（AbRepeatState、AppAccentId、AppAppearance、AppSettings、AppThemeMode、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.player（TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerCenterControls、PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PlayerUnifiedSeekBar、PlayerGestureProgressBubble、PlayerSettingsSheetContent、PlayerSettingsState、PlayerSettingsCallbacks）与 ui.theme（AppComponentTokens、AppIconSize、AppPlayerLayout、AppRadii、AppSheetShape、MediaOverlayTokens、appColors、controlBorder）
[OUTPUT]: 导出 Q3PlayerCompactScreenshotTest（G-05 竖屏 400dp 浅/深 2 张、G-06 横屏 800dp 浅/深 2 张、G-07 横屏倍速气泡位于进度条当前进度位置（Q4 G-09 迁移后）浅/深 2 张、G-08 播放设置底部弹层浅/深 2 张，共 8 张 q3_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q3 播放器紧凑化批次（G-05–G-08）Roborazzi 验收证据测试，复用真实播放器 chrome 组件、手势反馈层与播放设置面板渲染，仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.liyifan.oneframe.domain.AppSettings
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
import com.liyifan.oneframe.ui.player.PlayerGestureProgressBubble
import com.liyifan.oneframe.ui.player.PlayerScreenCornerRadiusSource
import com.liyifan.oneframe.ui.player.PlayerSettingsCallbacks
import com.liyifan.oneframe.ui.player.PlayerSettingsSheetContent
import com.liyifan.oneframe.ui.player.PlayerSettingsState
import com.liyifan.oneframe.ui.player.PlayerTopBarTransitionState
import com.liyifan.oneframe.ui.player.PlayerUnifiedSeekBar
import com.liyifan.oneframe.ui.player.PlayerVideoBottomControlsLayer
import com.liyifan.oneframe.ui.player.SubtitleSafeAreaController
import com.liyifan.oneframe.ui.player.TabletopCenterControlsPlacement
import com.liyifan.oneframe.ui.player.TopBarOverlay
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSheetShape
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.controlBorder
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
class Q3PlayerCompactScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q3 播放器紧凑化截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g05_portrait_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        val item = q3Item()
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ChromeStage(item = item, isLandscape = false)
            }
        }
        composeRule.waitForIdle()
        captureBoth("q3_g05_portrait_{theme}_w400dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g06_landscape_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        val item = q3Item()
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ChromeStage(item = item, isLandscape = true)
            }
        }
        composeRule.waitForIdle()
        captureBoth("q3_g06_landscape_{theme}_w800dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g07_speed_hud_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MediaOverlayTokens.SubtitlePreviewBackground),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp),
                    ) {
                        PlayerUnifiedSeekBar(
                            expanded = false,
                            expansion = remember { mutableFloatStateOf(0f) },
                            positionMs = { 1_184_000L },
                            bufferedPositionMs = { 1_420_000L },
                            durationMs = { 2_368_000L },
                            isScrubbing = false,
                            onScrubStart = {},
                            onScrub = {},
                            onScrubEnd = {},
                            onScrubCancel = {},
                            darkOverlay = true,
                            onAccessibilitySeek = null,
                            scrubPreview = null,
                            keyboardSeekStepMs = 10_000L,
                            abRepeatState = AbRepeatState(),
                            abRepeatEnabled = false,
                            markerColor = MediaOverlayTokens.OverlayTextPrimary,
                            expandedTrackCenterY = AppPlayerLayout.landscapeSeekBarCenterY,
                            gestureBubble = PlayerGestureProgressBubble.TemporarySpeed(3f),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        captureBoth("q3_g07_speed_hud_{theme}_w800dp.png") { appearance = it }
    }

    @Test
    fun capture_g08_settings_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlayerSettingsSheetStage()
            }
        }
        composeRule.waitForIdle()
        captureBoth("q3_g08_settings_{theme}_w400dp.png") { appearance = it }
    }

    private fun captureBoth(fileNameTemplate: String, applyAppearance: (AppAppearance) -> Unit) {
        listOf(
            lightAppearance to "light",
            darkAppearance to "dark",
        ).forEach { (nextAppearance, themeKey) ->
            composeRule.runOnUiThread { applyAppearance(nextAppearance) }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = fileNameTemplate.replace("{theme}", themeKey),
                roborazziOptions = roborazziOptions,
            )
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

private fun q3Item(): MediaItemEntity = makeMediaItem(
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
    isLandscape: Boolean,
) {
    val expansion = remember { mutableFloatStateOf(1f) }
    val chromeState = remember {
        PlayerBottomChromeState(expansion = expansion, expanded = true)
    }
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaOverlayTokens.VideoBackground),
    ) {
        ChromeExpandedOverlay(item = item, isLandscape = isLandscape)
        CompositionLocalProvider(
            LocalPlayerBottomChromeState provides chromeState,
            LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
        ) {
            ChromeBottomLayer(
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
        transportVisible = !isLandscape,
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

@Composable
private fun PlayerSettingsSheetStage() {
    val item = makeMediaItem(id = 7L, title = "测试视频", fileName = "测试视频.mp4", mediaType = MediaType.VIDEO)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background),
    ) {
        val maxSheetHeight = maxHeight * 0.9f
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .clip(AppSheetShape)
                .background(appColors.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppComponentTokens.TouchTarget),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = AppIconSize.s32, height = AppComponentTokens.ProgressHeight)
                        .clip(AppRadii.pill)
                        .background(appColors.controlBorder),
                )
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = item,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        settings = AppSettings(),
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                    callbacks = PlayerSettingsCallbacks(
                        onTracksClick = {},
                        onTagsClick = {},
                        onOpenDirectory = {},
                        onOpenGlobalSettings = {},
                        onToggleScreenRecording = {},
                        onCaptureFrame = {},
                        onStepFrame = {},
                        onSharePlaybackPosition = {},
                        onShareMediaFile = {},
                        onOpenMediaExternally = {},
                    ),
                )
            }
        }
    }
}
