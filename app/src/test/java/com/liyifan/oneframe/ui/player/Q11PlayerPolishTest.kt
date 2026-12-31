/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.compose.ui.test（createComposeRule、onNodeWithTag、onNodeWithText、onNodeWithContentDescription、getUnclippedBoundsInRoot、assertExists、assertDoesNotExist、performClick）、Compose foundation（background、Box、fillMaxSize、fillMaxWidth）、runtime（Composable、CompositionLocalProvider、Snapshot、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、ui（Modifier、platform.testTag、graphics.Color、platform.LocalDensity、unit.dp）、OneFrameTheme、domain（AbRepeatState、AppAccentId、AppAppearance、AppThemeMode、InteractionTiming、MediaType）、testing（DebugVariantComposeUiRule、KotlinSourceScanner、makeMediaItem）、ui.player（PlayerSeekUndoHost、PlayerSeekUndoOffer、PlayerSeekUndoPlacement、SeekUndoRecorder、shouldOfferSeekUndo、resolveSeekUndoBottomOffsetPx、shouldShowPortraitTransportSection、PLAYER_SEEK_UNDO_TAG、TopBarOverlay、PlayerTopBarVisibilityHost、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerBottomChromeState、LocalPlayerBottomChromeState、PlayerBottomControlsLive、PlayerCenterControls、PlayerVideoBottomControlsLayer、PlayerFoldPosture、SubtitleSafeAreaController、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PLAYER_CHROME_PROGRESS_TAG、PLAYER_CHROME_TRANSPORT_TAG、PLAYER_CHROME_TOP_TITLE_TAG、resolvePlayerCalloutHeights、PlayerChromeOrientation）与 ui.theme（MediaOverlayTokens、OneFrameTheme、Spacing）
[OUTPUT]: 导出 Q11PlayerPolishTest（G-30 撤销记录器纯规则与 3–5 秒计时、撤销入口点击/超时/相对边界、G-31 顶栏向上位移淡出结构门禁、G-32 顶部/底部遮罩近线性渐变与无多余阴影源码门禁、G-33 横屏单行顶部几何与长标题省略不重叠，7 个用例）
[POS]: test/ui/player 的 Q11 播放器打磨批次（G-30–G-33）回归测试。混合纯规则、Robolectric + Compose 真实渲染测距与源码门禁，验证撤销入口行为与边界、顶部收起向上位移、遮罩梯度与横屏一行顶部。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q11PlayerPolishTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun seek_undo_recorder_tracks_step_accumulation_and_drag() {
        val recorder = SeekUndoRecorder()
        recorder.onStepSeekEnter(480_000L)
        recorder.onStepSeekTick(480_000L, 1_000L)
        recorder.onStepSeekTick(481_000L, 2_000L)
        assertEquals("逐秒位移松手后应回到进入前位置", 480_000L, recorder.onStepSeekExit(483_000L))
        assertEquals("逐秒位移只上报一次", null, recorder.onStepSeekExit(483_000L))

        recorder.onStepSeekEnter(100_000L)
        assertEquals("逐秒位移未产生跳动不提供撤销", null, recorder.onStepSeekExit(100_000L))

        recorder.onAccumulationSeek(600_000L)
        recorder.onAccumulationSeek(610_000L)
        assertEquals("双击累加序列以首次跳转前位置为撤销起点", 600_000L, recorder.onAccumulationEnd(630_000L))
        assertEquals("累加会话结束后不重复上报", null, recorder.onAccumulationEnd(630_000L))
        recorder.onAccumulationSeek(50_000L)
        assertEquals("累加压到边界未移动不提供撤销", null, recorder.onAccumulationEnd(50_000L))

        recorder.onDragSeekStart(200_000L)
        assertEquals("拖动提交后回到拖动前位置", 200_000L, recorder.onDragSeekCommit(260_000L))
        recorder.onDragSeekStart(200_000L)
        recorder.onDragSeekCancel()
        assertEquals("拖动取消不提供撤销", null, recorder.onDragSeekCommit(260_000L))
        recorder.onDragSeekStart(200_000L)
        assertEquals("拖动回到原点不提供撤销", null, recorder.onDragSeekCommit(200_000L))
        recorder.onDragSeekStart(200_000L)
        assertEquals("时长未知无目标不提供撤销", null, recorder.onDragSeekCommit(null))

        recorder.onStepSeekEnter(10L)
        recorder.reset()
        assertEquals("重置后旧起点清空", null, recorder.onStepSeekExit(99L))
    }

    @Test
    fun seek_undo_offer_window_and_anchor_rules() {
        assertFalse("位置未变化不提供撤销", shouldOfferSeekUndo(1_000L, 1_000L))
        assertTrue("位置变化提供撤销", shouldOfferSeekUndo(1_000L, 1_001L))
        assertTrue(
            "撤销入口 3–5 秒自动消失窗口",
            InteractionTiming.SeekUndoVisibleMs in 3_000L..5_000L,
        )
        assertEquals(108, resolveSeekUndoBottomOffsetPx(true, 100, 24, 8))
        assertEquals("未展开底栏时高于底部安全区", 32, resolveSeekUndoBottomOffsetPx(false, 100, 24, 8))
        assertEquals("底栏未测得高度时回落底部安全区", 32, resolveSeekUndoBottomOffsetPx(true, 0, 24, 8))
        assertEquals("底栏高度等于安全区时回落底部安全区", 32, resolveSeekUndoBottomOffsetPx(true, 24, 24, 8))
        assertTrue("竖屏传输组在控件收起过程中保留随底栏向下位移淡出", shouldShowPortraitTransportSection(chromeControlsVisible = true, expanded = false, transportVisible = false))
        assertTrue("展开态传输组按自身可见性显示", shouldShowPortraitTransportSection(chromeControlsVisible = true, expanded = true, transportVisible = true))
        assertFalse("展开态弹层/拖动临时隐藏传输组立即移除", shouldShowPortraitTransportSection(chromeControlsVisible = true, expanded = true, transportVisible = false))
        assertFalse("底部层不可见时不显示传输组", shouldShowPortraitTransportSection(chromeControlsVisible = false, expanded = false, transportVisible = true))
    }

    @Test
    fun undo_entry_detail_click_callback_previous_position() {
        var offer by mutableStateOf<PlayerSeekUndoOffer?>(PlayerSeekUndoOffer(previousPositionMs = 320_000L, revision = 1))
        var undoneTarget = -1L
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerSeekUndoHost(
                        offer = offer,
                        visible = true,
                        placement = PlayerSeekUndoPlacement(
                            bottomChromeExpanded = false,
                            bottomChromeHeightProvider = { 0 },
                            bottomInset = 0.dp,
                            horizontalPadding = 16.dp,
                        ),
                        onUndo = { undoneTarget = it },
                        onExpired = { offer = null },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.player_seek_undo)).assertExists()
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).performClick()
        composeRule.waitForIdle()
        assertEquals("点击撤销必须回到手势前位置", 320_000L, undoneTarget)
        assertTrue("点击后撤销入口收起", offer == null)
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).assertDoesNotExist()
    }

    @Test
    fun undo_entry_auto_dismisses_after_window() {
        var offer by mutableStateOf<PlayerSeekUndoOffer?>(PlayerSeekUndoOffer(previousPositionMs = 120_000L, revision = 3))
        var expiredCount = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerSeekUndoHost(
                        offer = offer,
                        visible = true,
                        placement = PlayerSeekUndoPlacement(
                            bottomChromeExpanded = false,
                            bottomChromeHeightProvider = { 0 },
                            bottomInset = 0.dp,
                            horizontalPadding = 16.dp,
                        ),
                        onUndo = {},
                        onExpired = {
                            expiredCount++
                            offer = null
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).assertExists()
        composeRule.mainClock.advanceTimeBy(InteractionTiming.SeekUndoVisibleMs - 200L)
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).assertExists()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.runOnUiThread { Snapshot.sendApplyNotifications() }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG).assertDoesNotExist()
        assertEquals("超时自动消失只回调一次", 1, expiredCount)
    }

    @Test
    fun undo_entry_clears_persistent_progress_and_expanded_bottom_bar() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Q11UndoBottomChromeFixture(
                    expanded = expanded,
                    offer = PlayerSeekUndoOffer(previousPositionMs = 600_000L, revision = 1),
                )
            }
        }
        composeRule.waitForIdle()

        val progress = composeRule.onNodeWithTag(PLAYER_CHROME_PROGRESS_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val collapsedUndo = composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "收起态撤销入口不得覆盖常驻细进度条：undo=$collapsedUndo progress=$progress",
            collapsedUndo.bottom.value <= progress.top.value + 0.5f,
        )
        assertTrue(
            "收起态撤销入口位于底部安全区内侧右对齐内容盒：undo=$collapsedUndo",
            collapsedUndo.bottom.value <= 800f - AppSpacing.controlGap.value + 0.5f &&
                abs(collapsedUndo.right.value - 384f) <= 1f,
        )

        composeRule.runOnUiThread { expanded = true }
        composeRule.waitForIdle()
        val transport = composeRule.onNodeWithTag(PLAYER_CHROME_TRANSPORT_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val expandedUndo = composeRule.onNodeWithTag(PLAYER_SEEK_UNDO_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val expandedProgress = composeRule.onNodeWithTag(PLAYER_CHROME_PROGRESS_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertEquals(
            "展开底栏时机上沿与撤销入口底边保持 8dp 间隙：undo=$expandedUndo transport=$transport",
            8f,
            transport.top.value - expandedUndo.bottom.value,
            1f,
        )
        assertTrue(
            "展开态撤销入口不得覆盖进度条与传输组：undo=$expandedUndo progress=$expandedProgress",
            expandedUndo.bottom.value <= expandedProgress.top.value && expandedUndo.bottom.value <= transport.top.value,
        )
    }

    @Test
    fun top_bar_collapse_moves_up_symmetrically_and_scrims_have_no_control_shadows() {
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "顶栏收起经完整高度向上滑出淡出并与底部向下位移对称",
            overlays.contains("slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { fullHeight -> -fullHeight }") &&
                overlays.contains("slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { fullHeight -> -fullHeight }"),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val controls = source("ui/player/PlayerControls.kt")
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        listOf(
            "ui/player/PlayerTopBarControls.kt" to topBar,
            "ui/player/PlayerControls.kt" to controls,
            "ui/player/PlayerBottomChrome.kt" to bottomChrome,
        ).forEach { (path, code) ->
            listOf(".shadow(", "TextShadow", "Shadow(", "dropShadow", "shadowElevation", ".elevation(").forEach { token ->
                assertFalse("$path 的标题/路径与底部按钮不得叠加阴影：$token", code.contains(token))
            }
        }
        val topStops = MediaOverlayTokens.TopBarScrimStops
        val bottomStops = MediaOverlayTokens.BottomBarScrimStops
        assertTrue("顶栏渐变至少 4 个色标形成近线性回落：$topStops", topStops.size >= 4)
        assertTrue("底栏渐变至少 4 个色标形成近线性上升：$bottomStops", bottomStops.size >= 4)
        assertTrue(
            "顶栏渐变近线性回落而非深色平台段：25%=${alphaAt(topStops, 0.25f)} 50%=${alphaAt(topStops, 0.5f)} 75%=${alphaAt(topStops, 0.75f)}",
            alphaAt(topStops, 0.25f) in 0.60f..0.66f &&
                alphaAt(topStops, 0.5f) <= 0.50f &&
                alphaAt(topStops, 0.75f) <= 0.26f,
        )
        assertTrue(
            "底栏渐变自上沿平滑升到贴底：25%=${alphaAt(bottomStops, 0.25f)} 50%=${alphaAt(bottomStops, 0.5f)}",
            alphaAt(bottomStops, 0.25f) in 0.38f..0.46f &&
                alphaAt(bottomStops, 0.5f) in 0.60f..0.68f,
        )
        val topBarLayout = source("ui/player/PlayerChromeLayout.kt")
        assertTrue(
            "顶部遮罩为线性渐变而非投影",
            topBar.contains("Brush.verticalGradient") &&
                topBarLayout.contains("overlayScrimBrush(MediaOverlayTokens.TopBarScrimStops)"),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun landscape_top_row_keeps_long_title_and_path_ellipsized_without_overlap() {
        val item = q11LongLandscapeItem()
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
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
                            isLandscape = true,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertLongLandscapeTitleGeometry(
            titleText = "超长标题演示用于验证横屏顶部一行省略号截断且不与右侧按钮重叠",
            pathText = "电影收藏/第 1 季/超长目录名称演示/超长标题演示用于验证横屏顶部一行省略号截断且不与右侧按钮重叠.mp4",
        )
        assertTrue(
            "横屏顶部预算顶部仅一行 48dp 且合计 144dp",
            resolvePlayerCalloutHeights(PlayerChromeOrientation.Landscape, layoutWidthDp = 800f).let {
                it.top.value == 48f && it.total.value == 144f
            },
        )
    }

    private fun q11LongLandscapeItem(): MediaItemEntity = makeMediaItem(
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

    private fun assertLongLandscapeTitleGeometry(titleText: String, pathText: String) {
        val container = composeRule.onNodeWithTag(PLAYER_CHROME_TOP_TITLE_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText(titleText).assertExists().getUnclippedBoundsInRoot()
        val path = composeRule.onNodeWithText(pathText).assertExists().getUnclippedBoundsInRoot()
        val actionLeft = listOf(
            context.getString(R.string.player_exit_fullscreen),
            context.getString(R.string.player_player_settings),
        ).minOf { label ->
            composeRule.onNodeWithContentDescription(label)
                .assertExists()
                .getUnclippedBoundsInRoot()
                .left.value
        }
        val containerWidth = (container.right - container.left).value
        assertTrue(
            "长标题最多占标题容器 62% 宽度：title=${(title.right - title.left).value} container=$containerWidth",
            (title.right - title.left).value <= containerWidth * 0.62f + 1f,
        )
        assertTrue("长路径仍保留可见宽度并省略", (path.right - path.left).value > 0f)
        assertTrue(
            "标题路径右缘不得越过右侧按钮组：container=$container actionLeft=$actionLeft",
            container.right.value <= actionLeft + 0.5f,
        )
    }

    private fun alphaAt(stops: List<Pair<Float, Float>>, fraction: Float): Float {
        if (fraction <= stops.first().first) return stops.first().second
        for (index in 1 until stops.size) {
            val (start, startAlpha) = stops[index - 1]
            val (end, endAlpha) = stops[index]
            if (fraction <= end) {
                val progress = if (end == start) 1f else (fraction - start) / (end - start)
                return startAlpha + (endAlpha - startAlpha) * progress
            }
        }
        return stops.last().second
    }
}

@Composable
private fun Q11UndoBottomChromeFixture(
    expanded: Boolean,
    offer: PlayerSeekUndoOffer,
) {
    val expansion = remember(expanded) { mutableFloatStateOf(if (expanded) 1f else 0f) }
    val chromeState = remember(expanded, expansion) {
        PlayerBottomChromeState(expansion = expansion, expanded = expanded)
    }
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MediaOverlayTokens.SubtitlePreviewBackground),
    ) {
        CompositionLocalProvider(LocalPlayerBottomChromeState provides chromeState) {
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
                portraitTransport = if (expanded) {
                    { Q11TransportControls() }
                } else {
                    null
                },
                transportVisible = expanded,
            ) { transport, transportVisible ->
                Q11UndoBottomControls(transport = transport, transportVisible = transportVisible)
            }
        }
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
private fun Q11UndoBottomControls(
    transport: (@Composable () -> Unit)?,
    transportVisible: Boolean,
) {
    PlayerBottomControlsLive(
        positionMs = { 600_000L },
        bufferedPositionMs = { 600_000L },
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
        transportVisible = transportVisible,
    )
}

@Composable
private fun Q11TransportControls() {
    Box(modifier = Modifier.testTag(PLAYER_CHROME_TRANSPORT_TAG)) {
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
