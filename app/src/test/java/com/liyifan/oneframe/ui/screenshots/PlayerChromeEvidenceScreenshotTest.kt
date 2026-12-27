/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、Box、fillMaxSize、fillMaxWidth）、runtime（CompositionLocalProvider、remember、mutableFloatStateOf）、ui（Alignment、Modifier、graphics.Color、platform.LocalDensity、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、AbRepeatState）、testing（DebugVariantComposeUiRule、makeMediaItem）、data.MediaItemEntity 与 ui.player（PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PlayerUnifiedSeekBar、LocalScreenCornerRadiusOverride、ScreenCornerRadiusOverride、PlayerCenterControls、TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition）与 ui.theme.MediaOverlayTokens
[OUTPUT]: 导出 PlayerChromeEvidenceScreenshotTest（13 张证据截图：激活态倍速/定时/锁定三张、常驻 2dp 细条叠 1dp 深色衬底在纯白/高亮 #FFE066/暗画面 #0F0E0D/中灰 #5E5953 四背景 × 横屏 w800dp 与竖屏 w400dp 八张、真实底栏遮罩合成帧 30% 与 85% 两张；另含展开态浅深各一（长路径省略号 + 定时激活非颜色信号）两张，输出到 app/src/test/screenshots 并复制到 docs/backlog/redesign-2026-12/ 对应批次 evidence 目录）
[POS]: test/ui/screenshots 的播放器 chrome 验收证据 Roborazzi 渲染样例。仅在 Roborazzi record/verify/compare 任务下执行，普通 testUnitTest 经 RuleChain 前置假设跳过；视频覆盖层使用固定 MediaOverlayTokens，因此证据图只渲染深色外观。纯白/高亮/暗画面帧与真实底栏遮罩合成帧使用真实 PlayerVideoBottomControlsLayer 渐变遮罩与真实进度条组件。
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
import com.liyifan.oneframe.ui.player.LocalPlayerTopBarTransition
import com.liyifan.oneframe.ui.player.LocalScreenCornerRadiusOverride
import com.liyifan.oneframe.ui.player.PlayerBottomChromeState
import com.liyifan.oneframe.ui.player.PlayerBottomControlsLive
import com.liyifan.oneframe.ui.player.PlayerCenterControls
import com.liyifan.oneframe.ui.player.PlayerFoldPosture
import com.liyifan.oneframe.ui.player.PlayerTopBarTransitionState
import com.liyifan.oneframe.ui.player.PlayerUnifiedSeekBar
import com.liyifan.oneframe.ui.player.PlayerVideoBottomControlsLayer
import com.liyifan.oneframe.ui.player.ScreenCornerRadiusOverride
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
class PlayerChromeEvidenceScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "播放器 chrome 证据截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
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

    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    private fun evidenceItem(): MediaItemEntity = makeMediaItem(
        id = 5L,
        folderId = 1L,
        title = "深潜第一集",
        fileName = "深潜第一集.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "第 1 季/深潜第一集.mp4",
        parentPath = "第 1 季",
        durationMs = 2_700_000L,
        positionMs = 810_000L,
        uri = "content://sample/5",
    )

    @Test
    fun capture_active_state_color_evidence() {
        val speed = mutableStateOf(1f)
        val timerLabel = mutableStateOf<String?>(null)
        val controlsLocked = mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = darkAppearance, fontScale = 1f) {
                PlayerChromeEvidenceStage(
                    speed = speed.value,
                    timerLabel = timerLabel.value,
                    controlsLocked = controlsLocked.value,
                )
            }
        }
        listOf(
            Triple("player_evidence_active_speed_dark_w800dp.png", 2f to null, false),
            Triple("player_evidence_active_timer_dark_w800dp.png", 1f to "15:00", false),
            Triple("player_evidence_active_lock_dark_w800dp.png", 1f to null, true),
        ).forEach { (fileName, args, locked) ->
            composeRule.runOnUiThread {
                speed.value = args.first
                timerLabel.value = args.second
                controlsLocked.value = locked
            }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @Test
    fun capture_persistent_thin_bar_on_white_highlight_and_dark_frames() {
        capturePersistentThinBarFrames(sizeSuffix = "w800dp")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_persistent_thin_bar_on_white_highlight_and_dark_frames_portrait() {
        capturePersistentThinBarFrames(sizeSuffix = "w400dp")
    }

    private fun capturePersistentThinBarFrames(sizeSuffix: String) {
        val background = mutableStateOf(Color.White)
        composeRule.setContent {
            OneFrameTheme(appearance = darkAppearance, fontScale = 1f) {
                PersistentProgressFrame(
                    background = background.value,
                    cornerRadius = 36.dp,
                )
            }
        }
        // 暗画面帧使用 #0F0E0D 与旧 legacy2 暗画面同一灰阶。
        listOf(
            "player_evidence_persistent_white_frame_dark_$sizeSuffix.png" to Color.White,
            "player_evidence_persistent_highlight_frame_dark_$sizeSuffix.png" to Color(0xFFFFE066),
            "player_evidence_persistent_dark_frame_dark_$sizeSuffix.png" to Color(0xFF0F0E0D),
            "player_evidence_persistent_mid_gray_frame_dark_$sizeSuffix.png" to MediaOverlayTokens.SubtitlePreviewBackground,
        ).forEach { (fileName, color) ->
            composeRule.runOnUiThread { background.value = color }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = fileName,
                roborazziOptions = roborazziOptions,
            )
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_expanded_controls_light_and_dark() {
        val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
        val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ExpandedControlsEvidenceFrame()
            }
        }
        listOf(
            "player_evidence_expanded_light_w400dp.png" to lightAppearance,
            "player_evidence_expanded_dark_w400dp.png" to darkAppearance,
        ).forEach { (fileName, targetAppearance) ->
            composeRule.runOnUiThread { appearance = targetAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @Test
    fun capture_real_bottom_scrim_composite_at_30_and_85_percent() {
        val positionMs = mutableStateOf(810_000L)
        composeRule.setContent {
            OneFrameTheme(appearance = darkAppearance, fontScale = 1f) {
                RealBottomScrimCompositeFrame(positionMs = positionMs.value)
            }
        }
        composeRule.runOnUiThread { positionMs.value = 810_000L }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "player_evidence_progress_30_white_scrim_dark_w800dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { positionMs.value = 2_295_000L }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "player_evidence_progress_85_white_scrim_dark_w800dp.png",
            roborazziOptions = roborazziOptions,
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

@Composable
private fun PlayerChromeEvidenceStage(
    speed: Float,
    timerLabel: String?,
    controlsLocked: Boolean,
) {
    val item = evidenceItem()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0E0D)),
    ) {
        EvidenceTopBar(item)
        EvidenceCenterTransport()
        EvidenceBottomControls(
            speed = speed,
            timerLabel = timerLabel,
            controlsLocked = controlsLocked,
        )
    }
}

@Composable
private fun BoxScope.EvidenceTopBar(item: MediaItemEntity) {
    Box(modifier = Modifier.align(Alignment.TopCenter)) {
        CompositionLocalProvider(
            LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(titleExpansionFraction = 1f),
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
                isLandscape = true,
            )
        }
    }
}

@Composable
private fun BoxScope.EvidenceCenterTransport() {
    Box(modifier = Modifier.align(Alignment.Center)) {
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
}

@Composable
private fun BoxScope.EvidenceBottomControls(
    speed: Float,
    timerLabel: String?,
    controlsLocked: Boolean,
) {
    PlayerBottomControlsLive(
        positionMs = { 754_000L },
        bufferedPositionMs = { 1_200_000L },
        durationMs = { 2_700_000L },
        timerLabel = { timerLabel },
        speed = { speed },
        volumeLevel = { 1f },
        isScrubbing = false,
        onScrubStart = {},
        onScrub = {},
        onScrubEnd = {},
        onSpeedClick = {},
        onVolumeClick = {},
        onTimerClick = {},
        onLockClick = {},
        controlsLocked = controlsLocked,
        darkOverlay = true,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
    )
}

@Composable
private fun PersistentProgressFrame(
    background: Color,
    cornerRadius: androidx.compose.ui.unit.Dp?,
) {
    val expansion = remember { mutableFloatStateOf(0f) }
    val chromeState = remember { PlayerBottomChromeState(expansion = expansion, expanded = false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        CompositionLocalProvider(
            LocalPlayerBottomChromeState provides chromeState,
            LocalScreenCornerRadiusOverride provides ScreenCornerRadiusOverride.Fixed(cornerRadius),
        ) {
            Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                PlayerUnifiedSeekBar(
                    expanded = false,
                    expansion = expansion,
                    positionMs = { 810_000L },
                    bufferedPositionMs = { 1_620_000L },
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
                    abRepeatState = AbRepeatState(),
                    abRepeatEnabled = false,
                    markerColor = MediaOverlayTokens.OverlayTextPrimary,
                )
            }
        }
    }
}

@Composable
private fun ExpandedControlsEvidenceFrame() {
    val item = makeMediaItem(
        id = 6L,
        folderId = 1L,
        title = "深潜第一集",
        fileName = "深潜第一集.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "第 1 季/超长目录名称演示用/用于验证单行省略号截断的二级目录/深潜第一集.mp4",
        parentPath = "第 1 季/超长目录名称演示用/用于验证单行省略号截断的二级目录",
        durationMs = 2_700_000L,
        positionMs = 754_000L,
        uri = "content://sample/6",
    )
    val expansion = remember { mutableFloatStateOf(1f) }
    val chromeState = remember { PlayerBottomChromeState(expansion = expansion, expanded = true) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaOverlayTokens.SubtitlePreviewBackground),
    ) {
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            CompositionLocalProvider(
                LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(titleExpansionFraction = 1f),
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
        CompositionLocalProvider(LocalPlayerBottomChromeState provides chromeState) {
            PlayerBottomControlsLive(
                positionMs = { 754_000L },
                bufferedPositionMs = { 1_200_000L },
                durationMs = { 2_700_000L },
                timerLabel = { "15:00" },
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
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RealBottomScrimCompositeFrame(positionMs: Long) {
    val expansion = remember { mutableFloatStateOf(1f) }
    val chromeState = remember { PlayerBottomChromeState(expansion = expansion, expanded = true) }
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        CompositionLocalProvider(LocalPlayerBottomChromeState provides chromeState) {
            PlayerVideoBottomControlsLayer(
                visible = true,
                controlsGestureModifier = Modifier,
                foldPosture = PlayerFoldPosture(),
                screenDensity = density,
                subtitleSafeArea = subtitleSafeArea,
                bottomControlsHeight = bottomControlsHeight,
                tabletopControlsPlacement = {
                    TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f)
                },
                onTabletopPlacement = {},
                portraitTransport = null,
                transportVisible = false,
            ) { _, _ ->
                PlayerBottomControlsLive(
                    positionMs = { positionMs },
                    bufferedPositionMs = { 2_400_000L },
                    durationMs = { 2_700_000L },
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
                    darkOverlay = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun evidenceItem(): MediaItemEntity = makeMediaItem(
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
