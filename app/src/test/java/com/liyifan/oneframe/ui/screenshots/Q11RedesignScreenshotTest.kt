/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose animation.core.animateFloatAsState、Compose foundation（background、Box、BoxScope、fillMaxSize、fillMaxWidth）、runtime（CompositionLocalProvider、Snapshot、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、platform.LocalDensity、unit.dp）、OneFrameTheme、domain（AbRepeatState、AppAccentId、AppAppearance、AppThemeMode、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、data.MediaItemEntity、ui.player（TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerTopBarVisibilityHost、PlayerCenterControls、PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PlayerSeekUndoHost、PlayerSeekUndoOffer）与 ui.theme（MediaOverlayTokens、Motion、OneFrameTheme）
[OUTPUT]: 导出 Q11RedesignScreenshotTest（G-30 撤销入口出现与消失前后 × 收起/展开底栏 × 浅深 8 张、G-31 控件收起逐帧（静止/起始/32ms/64ms/96ms/隐藏）× 浅深 12 张、G-32 顶部遮罩/无标题参照/底部遮罩 × 浅深 6 张、G-33 横屏单行顶部常规与超长标题 × 浅深 4 张，共 30 张 q11_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q11 播放器打磨批次（G-30–G-33）Roborazzi 验收证据测试。使用真实顶栏、底栏、手势撤销入口与真实动画组件；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.snapshots.Snapshot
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
import com.liyifan.oneframe.ui.player.PlayerScreenCornerRadiusSource
import com.liyifan.oneframe.ui.player.PlayerSeekUndoHost
import com.liyifan.oneframe.ui.player.PlayerSeekUndoOffer
import com.liyifan.oneframe.ui.player.PlayerSeekUndoPlacement
import com.liyifan.oneframe.ui.player.PlayerTopBarTransitionState
import com.liyifan.oneframe.ui.player.PlayerTopBarVisibilityHost
import com.liyifan.oneframe.ui.player.PlayerVideoBottomControlsLayer
import com.liyifan.oneframe.ui.player.SubtitleSafeAreaController
import com.liyifan.oneframe.ui.player.TabletopCenterControlsPlacement
import com.liyifan.oneframe.ui.player.TopBarOverlay
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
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
class Q11RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q11 截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g30_seek_undo_entry_visible_and_dismissed_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var offer by mutableStateOf<PlayerSeekUndoOffer?>(PlayerSeekUndoOffer(320_000L, 1))
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            Q11ThemeStage(appearance = appearance) {
                Q11UndoStage(expanded = expanded, offer = offer)
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                expanded = false
                offer = PlayerSeekUndoOffer(320_000L, 1)
            }
            composeRule.waitForIdle()
            capture("q11_g30_undo_collapsed_visible_${suffix}_w400dp.png")
            composeRule.runOnUiThread { offer = null }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(400L)
            capture("q11_g30_undo_collapsed_dismissed_${suffix}_w400dp.png")
            composeRule.runOnUiThread {
                expanded = true
                offer = PlayerSeekUndoOffer(320_000L, 2)
            }
            composeRule.waitForIdle()
            capture("q11_g30_undo_expanded_visible_${suffix}_w400dp.png")
            composeRule.runOnUiThread { offer = null }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(400L)
            capture("q11_g30_undo_expanded_dismissed_${suffix}_w400dp.png")
        }
    }

    @Test
    fun capture_g31_chrome_collapse_frames_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var controlsVisible by mutableStateOf(true)
        composeRule.setContent {
            Q11ThemeStage(appearance = appearance) {
                Q11CollapseStage(controlsVisible = controlsVisible)
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                controlsVisible = true
            }
            composeRule.waitForIdle()
            capture("q11_g31_collapse_frame0_rest_${suffix}_w400dp.png")
            composeRule.mainClock.autoAdvance = false
            composeRule.runOnUiThread {
                controlsVisible = false
                Snapshot.sendApplyNotifications()
            }
            composeRule.mainClock.advanceTimeByFrame()
            capture("q11_g31_collapse_frame1_start_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(32L)
            capture("q11_g31_collapse_frame2_t032_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(32L)
            capture("q11_g31_collapse_frame3_t064_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(32L)
            capture("q11_g31_collapse_frame4_t096_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(600L)
            capture("q11_g31_collapse_frame5_hidden_${suffix}_w400dp.png")
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g32_top_and_bottom_mask_gradients_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var showTitle by mutableStateOf(true)
        var bottomMode by mutableStateOf(false)
        composeRule.setContent {
            Q11ThemeStage(appearance = appearance) {
                if (bottomMode) {
                    Q11BottomMaskStage()
                } else {
                    Q11TopMaskStage(showTitle = showTitle)
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                bottomMode = false
                showTitle = true
            }
            composeRule.waitForIdle()
            capture("q11_g32_top_mask_${suffix}_w400dp.png")
            composeRule.runOnUiThread { showTitle = false }
            composeRule.waitForIdle()
            capture("q11_g32_top_no_title_${suffix}_w400dp.png")
            composeRule.runOnUiThread {
                bottomMode = true
                showTitle = true
            }
            composeRule.waitForIdle()
            capture("q11_g32_bottom_mask_${suffix}_w400dp.png")
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g33_landscape_top_single_row_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var longTitle by mutableStateOf(false)
        composeRule.setContent {
            Q11ThemeStage(appearance = appearance) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MediaOverlayTokens.SubtitlePreviewBackground),
                ) {
                    CompositionLocalProvider(
                        LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(),
                    ) {
                        TopBarOverlay(
                            item = if (longTitle) q11LongItem() else q11Item(),
                            folderName = "电影收藏",
                            onBack = {},
                            withScrim = true,
                            showTitle = true,
                            showPipButton = true,
                            showFullscreenButton = true,
                            showSettingsButton = true,
                            isLandscape = true,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                longTitle = false
            }
            composeRule.waitForIdle()
            capture("q11_g33_landscape_top_row_${suffix}_w800dp.png")
            composeRule.runOnUiThread { longTitle = true }
            composeRule.waitForIdle()
            capture("q11_g33_landscape_top_long_${suffix}_w800dp.png")
        }
    }

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}

private fun q11Item(): MediaItemEntity = makeMediaItem(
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

private fun q11LongItem(): MediaItemEntity = makeMediaItem(
    id = 11L,
    folderId = 1L,
    title = "超长标题演示用于验证横屏顶部一行省略号截断且不与右侧按钮重叠",
    fileName = "超长标题演示用于验证横屏顶部一行省略号截断且不与右侧按钮重叠.mp4",
    mediaType = MediaType.VIDEO,
    relativePath = "第 1 季/超长目录名称演示/超长标题演示用于验证横屏顶部一行省略号截断且不与右侧按钮重叠.mp4",
    parentPath = "第 1 季/超长目录名称演示",
    durationMs = 2_368_000L,
    positionMs = 1_429_000L,
    uri = "content://sample/11",
)

@Composable
private fun Q11ThemeStage(
    appearance: AppAppearance,
    content: @Composable () -> Unit,
) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        Box(modifier = Modifier.fillMaxSize().background(MediaOverlayTokens.SubtitlePreviewBackground)) {
            content()
        }
    }
}

@Composable
private fun Q11UndoStage(
    expanded: Boolean,
    offer: PlayerSeekUndoOffer?,
) {
    val expansion = remember(expanded) { mutableFloatStateOf(if (expanded) 1f else 0f) }
    val chromeState = remember(expanded, expansion) {
        PlayerBottomChromeState(expansion = expansion, expanded = expanded)
    }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(modifier = Modifier.fillMaxSize()) {
        Q11BottomChrome(
            chromeState = chromeState,
            spec = Q11BottomChromeSpec(positionMs = 320_000L, transportVisible = expanded, visible = true),
            portraitTransport = if (expanded) {
                { Q11TransportControls() }
            } else {
                null
            },
            bottomControlsHeight = bottomControlsHeight,
        )
        PlayerSeekUndoHost(
            offer = offer,
            visible = true,
            placement = PlayerSeekUndoPlacement(
                bottomChromeExpanded = expanded,
                bottomChromeHeightProvider = { bottomControlsHeight.heightPx },
                bottomInset = 0.dp,
                horizontalPadding = 16.dp,
            ),
            onUndo = {},
            onExpired = {},
        )
    }
}

@Composable
private fun Q11CollapseStage(controlsVisible: Boolean) {
    val topExpansion by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = Motion.medium,
        label = "q11-top-bar-expansion",
    )
    val topTransition = PlayerTopBarTransitionState(
        actionsVisible = controlsVisible,
        actionsAlpha = topExpansion,
        scrimAlpha = topExpansion,
    )
    val bottomExpansion = animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = Motion.medium,
        label = "q11-bottom-chrome-expansion",
    )
    val chromeState = remember(bottomExpansion, controlsVisible) {
        PlayerBottomChromeState(expansion = bottomExpansion, expanded = controlsVisible)
    }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(modifier = Modifier.fillMaxSize()) {
        PlayerTopBarVisibilityHost(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            CompositionLocalProvider(LocalPlayerTopBarTransition provides topTransition) {
                TopBarOverlay(
                    item = q11Item(),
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
        Q11BottomChrome(
            chromeState = chromeState,
            spec = Q11BottomChromeSpec(
                positionMs = 1_184_000L,
                transportVisible = controlsVisible,
                visible = controlsVisible,
            ),
            portraitTransport = { Q11TransportControls() },
            bottomControlsHeight = bottomControlsHeight,
        )
    }
}

private data class Q11BottomChromeSpec(
    val positionMs: Long,
    val transportVisible: Boolean,
    val visible: Boolean,
)

@Composable
private fun BoxScope.Q11BottomChrome(
    chromeState: PlayerBottomChromeState,
    spec: Q11BottomChromeSpec,
    portraitTransport: (@Composable () -> Unit)?,
    bottomControlsHeight: BottomControlsHeightHolder,
) {
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    CompositionLocalProvider(
        LocalPlayerBottomChromeState provides chromeState,
        LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
    ) {
        PlayerVideoBottomControlsLayer(
            visible = spec.visible,
            controlsGestureModifier = Modifier,
            foldPosture = PlayerFoldPosture(),
            screenDensity = LocalDensity.current,
            subtitleSafeArea = subtitleSafeArea,
            bottomControlsHeight = bottomControlsHeight,
            tabletopControlsPlacement = {
                TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f)
            },
            onTabletopPlacement = {},
            portraitTransport = portraitTransport,
            transportVisible = spec.transportVisible,
        ) { transport, transportVisibleValue ->
            PlayerBottomControlsLive(
                positionMs = { spec.positionMs },
                bufferedPositionMs = { spec.positionMs },
                durationMs = { 2_368_000L },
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
                transportVisible = transportVisibleValue,
            )
        }
    }
}

@Composable
private fun Q11TopMaskStage(showTitle: Boolean) {
    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(),
        ) {
            TopBarOverlay(
                item = q11Item(),
                folderName = "电影收藏",
                onBack = {},
                withScrim = true,
                showTitle = showTitle,
                showPipButton = true,
                showFullscreenButton = true,
                showSettingsButton = true,
                isLandscape = false,
            )
        }
    }
}

@Composable
private fun Q11BottomMaskStage() {
    val expansion = remember { mutableFloatStateOf(1f) }
    val chromeState = remember { PlayerBottomChromeState(expansion = expansion, expanded = true) }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(modifier = Modifier.fillMaxSize()) {
        Q11BottomChrome(
            chromeState = chromeState,
            spec = Q11BottomChromeSpec(positionMs = 600_000L, transportVisible = false, visible = true),
            portraitTransport = null,
            bottomControlsHeight = bottomControlsHeight,
        )
    }
}

@Composable
private fun Q11TransportControls() {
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
