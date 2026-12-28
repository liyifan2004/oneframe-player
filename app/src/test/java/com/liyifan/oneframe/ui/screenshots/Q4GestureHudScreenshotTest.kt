/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、Box、BoxScope、fillMaxSize、fillMaxWidth）、runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、graphics.Color、platform.LocalDensity、unit.dp）、OneFrameTheme、domain（AbRepeatState、AppAccentId、AppAppearance、AppThemeMode、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、data.MediaItemEntity、ui.player（TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerCenterControls、PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PlayerGestureProgressBubble）与 ui.theme.MediaOverlayTokens
[OUTPUT]: 导出 Q4GestureHudScreenshotTest（G-09 手势进度条气泡 6 张：常驻收起细条倍速气泡浅/深、常驻展开进度条倍速气泡浅/深、常驻关临时细条位移累计气泡浅/深，输出 q4_g09_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q4 手势气泡与系统栏批次（G-09）Roborazzi 验收证据测试，复用真实底部控制层与唯一进度条组件渲染三态六图；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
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
import androidx.compose.ui.platform.LocalDensity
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
import com.liyifan.oneframe.ui.player.PlayerGestureProgressBubble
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
class Q4GestureHudScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q4 手势气泡截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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

    private fun captureBoth(stage: Q4GestureStage) {
        var appearance by mutableStateOf(lightAppearance)
        val item = q4Item()
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                Q4Stage(item = item, stage = stage)
            }
        }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "light",
            darkAppearance to "dark",
        ).forEach { (nextAppearance, themeKey) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = stage.fileNameTemplate.replace("{theme}", themeKey),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    @Test
    fun capture_g09_persistent_collapsed_speed_bubble() {
        captureBoth(
            Q4GestureStage(
                expanded = false,
                positionMs = 1_184_000L,
                durationMs = 2_368_000L,
                bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
                fileNameTemplate = "q4_g09_persistent_speed_{theme}_w400dp.png",
            ),
        )
    }

    @Test
    fun capture_g09_persistent_expanded_speed_bubble() {
        captureBoth(
            Q4GestureStage(
                expanded = true,
                positionMs = 1_184_000L,
                durationMs = 2_368_000L,
                bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
                fileNameTemplate = "q4_g09_expanded_speed_{theme}_w400dp.png",
            ),
        )
    }

    @Test
    fun capture_g09_temporary_bar_seek_bubble() {
        captureBoth(
            Q4GestureStage(
                expanded = false,
                positionMs = 710_400L,
                durationMs = 2_368_000L,
                bubble = PlayerGestureProgressBubble.SeekAccumulation(10_000L),
                fileNameTemplate = "q4_g09_temporary_seek_{theme}_w400dp.png",
            ),
        )
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}

private data class Q4GestureStage(
    val expanded: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val bubble: PlayerGestureProgressBubble,
    val fileNameTemplate: String,
)

private fun q4Item(): MediaItemEntity = makeMediaItem(
    id = 9L,
    folderId = 1L,
    title = "深潜第一集",
    fileName = "深潜第一集.mp4",
    mediaType = MediaType.VIDEO,
    relativePath = "第 1 季/深潜第一集.mp4",
    parentPath = "第 1 季",
    durationMs = 2_368_000L,
    positionMs = 1_184_000L,
    uri = "content://sample/9",
)

@Composable
private fun Q4Stage(item: MediaItemEntity, stage: Q4GestureStage) {
    val expansion = remember { mutableFloatStateOf(if (stage.expanded) 1f else 0f) }
    val chromeState = remember {
        PlayerBottomChromeState(expansion = expansion, expanded = stage.expanded)
    }
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaOverlayTokens.SubtitlePreviewBackground),
    ) {
        if (stage.expanded) {
            Q4ExpandedOverlay(item = item)
        }
        CompositionLocalProvider(
            LocalPlayerBottomChromeState provides chromeState,
            LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
        ) {
            Q4BottomLayer(
                stage = stage,
                subtitleSafeArea = subtitleSafeArea,
                bottomControlsHeight = bottomControlsHeight,
            )
        }
    }
}

@Composable
private fun BoxScope.Q4ExpandedOverlay(item: MediaItemEntity) {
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
                isLandscape = false,
            )
        }
    }
    Box(modifier = Modifier.align(Alignment.Center)) {
        Q4TransportControls()
    }
}

@Composable
private fun BoxScope.Q4BottomLayer(
    stage: Q4GestureStage,
    subtitleSafeArea: SubtitleSafeAreaController,
    bottomControlsHeight: BottomControlsHeightHolder,
) {
    PlayerVideoBottomControlsLayer(
        visible = true,
        controlsGestureModifier = Modifier,
        foldPosture = PlayerFoldPosture(),
        screenDensity = LocalDensity.current,
        subtitleSafeArea = subtitleSafeArea,
        bottomControlsHeight = bottomControlsHeight,
        tabletopControlsPlacement = {
            TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f)
        },
        onTabletopPlacement = {},
        portraitTransport = if (stage.expanded) {
            { Q4TransportControls() }
        } else {
            null
        },
        transportVisible = stage.expanded,
    ) { transport, transportVisible ->
        PlayerBottomControlsLive(
            positionMs = { stage.positionMs },
            bufferedPositionMs = { stage.positionMs },
            durationMs = { stage.durationMs },
            timerLabel = { null },
            speed = { 1f },
            volumeLevel = { 1f },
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
            gestureBubble = stage.bubble,
        )
    }
}

@Composable
private fun Q4TransportControls() {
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
