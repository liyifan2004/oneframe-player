/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.activity.ComponentActivity、androidx.compose.ui.test.junit4.createAndroidComposeRule、Compose foundation（background、Box、fillMaxSize、fillMaxWidth）、runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、remember）、ui（Alignment、Modifier、graphics.Color、platform.LocalLayoutDirection、unit.dp、unit.LayoutDirection）、Compose UI Test（onNodeWithTag、onNodeWithText、getUnclippedBoundsInRoot、assertExists）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、EqualizerPreset）、testing（DebugVariantComposeUiRule、KotlinSourceScanner）、ui.player（PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource、resolvePlayerBottomChromePresentation、resolveGestureBubbleOffset、resolveGestureProgressBubble、isGestureProgressPhase、isGestureInProgress、PlayerGestureProgressBubble、PLAYER_GESTURE_BUBBLE_TAG、PLAYER_CHROME_PROGRESS_TAG、PlayerChromeState、PlayerScreenState、toChromeState）、ui.player.gesture.PlayerGestureUiState 与 ui.theme.OneFrameTheme
[OUTPUT]: 导出 Q4PlayerGestureHudTest（G-09 底部层显隐矩阵、进度气泡解析与手势进行中纯规则、进度气泡在常驻收起细条/展开进度条/RTL/位移累计模式下的进度位置与轨道上方 8dp 测距、拖动进度条在收起态的气泡不落到屏幕外、G-10 系统栏隐藏矩阵与长按不呼出、布局与手势宿主接线源码门禁，9 个用例）
[POS]: test/ui/player 的 Q4 手势气泡与系统栏批次（G-09、G-10）回归测试。混合纯规则断言、Robolectric + Compose 真实渲染测距与源码门禁，锁定气泡中心对齐当前进度位置、常驻关时临时细条语义、手势期间系统栏保持隐藏。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class Q4PlayerGestureHudTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private data class BottomChromeCase(
        val isVideo: Boolean,
        val chromeAvailable: Boolean,
        val persistentBottomChrome: Boolean,
        val controlsShown: Boolean,
        val gestureProgressActive: Boolean,
        val visible: Boolean,
        val expanded: Boolean,
        val temporaryGestureBar: Boolean,
    )

    @Test
    fun bottom_chrome_presentation_matrix_keeps_persistent_and_gesture_temporary_bar_distinct() {
        assertBottomChromeCases(
            listOf(
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = true,
                    persistentBottomChrome = false,
                    controlsShown = false,
                    gestureProgressActive = false,
                    visible = false,
                    expanded = true,
                    temporaryGestureBar = false,
                ),
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = true,
                    persistentBottomChrome = false,
                    controlsShown = false,
                    gestureProgressActive = true,
                    visible = true,
                    expanded = false,
                    temporaryGestureBar = true,
                ),
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = true,
                    persistentBottomChrome = false,
                    controlsShown = true,
                    gestureProgressActive = true,
                    visible = true,
                    expanded = true,
                    temporaryGestureBar = false,
                ),
            ),
        )
    }

    @Test
    fun bottom_chrome_presentation_matrix_covers_chrome_unavailable_and_audio() {
        assertBottomChromeCases(
            listOf(
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = true,
                    persistentBottomChrome = true,
                    controlsShown = false,
                    gestureProgressActive = false,
                    visible = true,
                    expanded = false,
                    temporaryGestureBar = false,
                ),
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = true,
                    persistentBottomChrome = true,
                    controlsShown = true,
                    gestureProgressActive = true,
                    visible = true,
                    expanded = true,
                    temporaryGestureBar = false,
                ),
                BottomChromeCase(
                    isVideo = true,
                    chromeAvailable = false,
                    persistentBottomChrome = false,
                    controlsShown = false,
                    gestureProgressActive = true,
                    visible = false,
                    expanded = true,
                    temporaryGestureBar = false,
                ),
                BottomChromeCase(
                    isVideo = false,
                    chromeAvailable = true,
                    persistentBottomChrome = false,
                    controlsShown = true,
                    gestureProgressActive = true,
                    visible = true,
                    expanded = true,
                    temporaryGestureBar = false,
                ),
            ),
        )
    }

    private fun assertBottomChromeCases(cases: List<BottomChromeCase>) {
        cases.forEach { case ->
            val actual = resolvePlayerBottomChromePresentation(
                isVideo = case.isVideo,
                chromeAvailable = case.chromeAvailable,
                persistentBottomChrome = case.persistentBottomChrome,
                controlsShown = case.controlsShown,
                gestureProgressActive = case.gestureProgressActive,
            )
            assertEquals("visible 不符：$case", case.visible, actual.visible)
            assertEquals("expanded 不符：$case", case.expanded, actual.expanded)
            assertEquals("temporaryGestureBar 不符：$case", case.temporaryGestureBar, actual.temporaryGestureBar)
        }
    }

    @Test
    fun gesture_progress_bubble_and_in_progress_rules_cover_all_phases() {
        assertEquals(
            PlayerGestureProgressBubble.TemporarySpeed(2f),
            resolveGestureProgressBubble(PlayerGestureUiState.Phase.SPEED_ADJUST, 2f, 0L),
        )
        assertEquals(
            PlayerGestureProgressBubble.TemporarySpeed(1f),
            resolveGestureProgressBubble(PlayerGestureUiState.Phase.SPEED_ADJUST, null, 0L),
        )
        assertEquals(
            PlayerGestureProgressBubble.SeekAccumulation(-3_000L),
            resolveGestureProgressBubble(PlayerGestureUiState.Phase.STEP_SEEK, null, -3_000L),
        )
        assertEquals(
            PlayerGestureProgressBubble.SeekAccumulation(10_000L),
            resolveGestureProgressBubble(PlayerGestureUiState.Phase.ACCUMULATING, null, 10_000L),
        )
        assertNull(resolveGestureProgressBubble(PlayerGestureUiState.Phase.DRAG_SEEK, null, 0L))
        assertNull(resolveGestureProgressBubble(PlayerGestureUiState.Phase.PENDING_TAP, null, 0L))
        assertNull(resolveGestureProgressBubble(PlayerGestureUiState.Phase.IDLE, null, 0L))
        assertNull(resolveGestureProgressBubble(PlayerGestureUiState.Phase.VERTICAL_ADJUST, null, 0L))

        assertTrue(isGestureProgressPhase(PlayerGestureUiState.Phase.SPEED_ADJUST))
        assertTrue(isGestureProgressPhase(PlayerGestureUiState.Phase.STEP_SEEK))
        assertTrue(isGestureProgressPhase(PlayerGestureUiState.Phase.ACCUMULATING))
        assertTrue(isGestureProgressPhase(PlayerGestureUiState.Phase.DRAG_SEEK))
        assertFalse(isGestureProgressPhase(PlayerGestureUiState.Phase.VERTICAL_ADJUST))
        assertFalse(isGestureProgressPhase(PlayerGestureUiState.Phase.PENDING_TAP))
        assertFalse(isGestureProgressPhase(PlayerGestureUiState.Phase.IDLE))
        assertFalse(isGestureProgressPhase(PlayerGestureUiState.Phase.SPEED_LOCKED))

        assertFalse(isGestureInProgress(PlayerGestureUiState(PlayerGestureUiState.Phase.IDLE)))
        assertFalse(isGestureInProgress(PlayerGestureUiState(PlayerGestureUiState.Phase.SPEED_LOCKED)))
        listOf(
            PlayerGestureUiState.Phase.PENDING_TAP,
            PlayerGestureUiState.Phase.STEP_SEEK,
            PlayerGestureUiState.Phase.ACCUMULATING,
            PlayerGestureUiState.Phase.SPEED_ADJUST,
            PlayerGestureUiState.Phase.DRAG_SEEK,
            PlayerGestureUiState.Phase.VERTICAL_ADJUST,
        ).forEach { phase ->
            assertTrue("相位 $phase 应视为手势进行中", isGestureInProgress(PlayerGestureUiState(phase)))
        }
        assertTrue(
            "手指按下即使相位仍为 IDLE 也视为手势进行中",
            isGestureInProgress(
                PlayerGestureUiState(
                    phase = PlayerGestureUiState.Phase.IDLE,
                    pointerXPx = 120f,
                    pointerYPx = 240f,
                ),
            ),
        )
    }

    @Test
    fun system_bars_hide_during_gestures_and_never_reveal_on_long_press() {
        val base = PlayerChromeState(
            isVideo = true,
            isPlaying = true,
            controlsVisible = false,
            isEnded = false,
            hasPlaybackError = false,
        )
        assertTrue("控件收起时必须隐藏系统栏", base.shouldHideSystemBars)
        assertTrue(
            "长按调速期间即使 longPressHolding 为真也必须保持隐藏",
            base.copy(longPressHolding = true).shouldHideSystemBars,
        )
        assertTrue(
            "双击累计/逐秒位移/拖动/竖向调节期间必须保持隐藏",
            base.copy(isDraggingSeek = true, isVerticalAdjusting = true).shouldHideSystemBars,
        )
        assertFalse(
            "单击呼出控件（非手势进行中）才显示系统栏",
            base.copy(controlsVisible = true).shouldHideSystemBars,
        )
        assertTrue(
            "手势进行中即使控件可见也保持隐藏",
            base.copy(controlsVisible = true, gestureInProgress = true).shouldHideSystemBars,
        )
        assertTrue(
            "弹层可见时不隐藏系统栏",
            !base.copy(controlsVisible = true, volumeSheetVisible = true).shouldHideSystemBars,
        )
        assertFalse(
            "音频页不隐藏系统栏",
            base.copy(isVideo = false, gestureInProgress = true).shouldHideSystemBars,
        )

        val state = PlayerScreenState(
            initialDurationMs = 60_000L,
            initialVolumeLevel = 0.5f,
            equalizerSupportedInitially = false,
            equalizerEnabledInitially = false,
            equalizerPresetInitially = EqualizerPreset.FLAT,
        )
        assertFalse("初始控件可见时不隐藏", state.toChromeState(isVideo = true).shouldHideSystemBars)
        state.applyGestureInProgress(true)
        assertTrue("手势开始后立即隐藏", state.toChromeState(isVideo = true).shouldHideSystemBars)
        state.applyLongPressHolding(true)
        assertTrue("长按保持隐藏", state.toChromeState(isVideo = true).shouldHideSystemBars)
        state.applyGestureInProgress(false)
        state.applyLongPressHolding(false)
        assertFalse("手势结束后恢复显示", state.toChromeState(isVideo = true).shouldHideSystemBars)
        state.hideControls()
        state.applyLongPressHolding(true)
        assertTrue("控件收起时长按也不呼出系统栏", state.toChromeState(isVideo = true).shouldHideSystemBars)
    }

    private data class BubbleStage(
        val expansion: Float,
        val expanded: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val bubble: PlayerGestureProgressBubble?,
        val rtl: Boolean = false,
        val isScrubbing: Boolean = false,
    )

    private fun setBubbleStage(stage: BubbleStage) {
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                val expansion = remember { mutableFloatStateOf(stage.expansion) }
                val chromeState = remember {
                    PlayerBottomChromeState(expansion = expansion, expanded = stage.expanded)
                }
                val direction = if (stage.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(
                    LocalPlayerBottomChromeState provides chromeState,
                    LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
                    LocalLayoutDirection provides direction,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                    ) {
                        PlayerBottomControlsLive(
                            positionMs = { stage.positionMs },
                            bufferedPositionMs = { stage.positionMs },
                            durationMs = { stage.durationMs },
                            timerLabel = { null },
                            speed = { 1f },
                            volumeLevel = { 1f },
                            isScrubbing = stage.isScrubbing,
                            onScrubStart = {},
                            onScrub = {},
                            onScrubEnd = {},
                            onSpeedClick = {},
                            onVolumeClick = {},
                            onTimerClick = {},
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            gestureBubble = stage.bubble,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun progressBounds() = composeRule.onNodeWithTag(PLAYER_CHROME_PROGRESS_TAG)
        .assertExists()
        .getUnclippedBoundsInRoot()

    private fun bubbleBounds() = composeRule.onNodeWithTag(PLAYER_GESTURE_BUBBLE_TAG)
        .assertExists()
        .getUnclippedBoundsInRoot()

    private fun assertBubbleCenteredAtFraction(fraction: Float, label: String) {
        val progress = progressBounds()
        val bubble = bubbleBounds()
        val expectedX = progress.left.value + (progress.right.value - progress.left.value) * fraction
        val bubbleCenterX = (bubble.left.value + bubble.right.value) / 2f
        assertTrue(
            "$label 气泡中心须对应当前进度位置：expected=$expectedX bubbleCenter=$bubbleCenterX bubble=$bubble progress=$progress",
            abs(expectedX - bubbleCenterX) <= 1f,
        )
    }

    @Test
    fun speed_bubble_sits_at_current_progress_on_collapsed_persistent_bar() {
        setBubbleStage(
            BubbleStage(
                expansion = 0f,
                expanded = false,
                positionMs = 60_000L,
                durationMs = 120_000L,
                bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
            ),
        )
        composeRule.onNodeWithText("2.0\u00D7").assertExists()
        val progress = progressBounds()
        val bubble = bubbleBounds()
        assertEquals("常驻收起细条轨道高 2dp", 2f, (progress.bottom - progress.top).value, 0.5f)
        assertEquals("常驻收起细条圆角安全内缩 26dp", 26f, progress.left.value, 0.5f)
        assertBubbleCenteredAtFraction(0.5f, "常驻收起细条倍速气泡")
        assertEquals(
            "气泡底边位于轨道顶上方 8dp",
            8f,
            (progress.top.value - bubble.bottom.value),
            1f,
        )
    }

    @Test
    fun accumulation_bubble_uses_current_position_on_temporary_bar() {
        setBubbleStage(
            BubbleStage(
                expansion = 0f,
                expanded = false,
                positionMs = 36_000L,
                durationMs = 120_000L,
                bubble = PlayerGestureProgressBubble.SeekAccumulation(10_000L),
            ),
        )
        composeRule.onNodeWithText("+10s").assertExists()
        assertBubbleCenteredAtFraction(0.3f, "临时细条位移累计气泡")
        val progress = progressBounds()
        val bubble = bubbleBounds()
        assertEquals("气泡底边位于轨道顶上方 8dp", 8f, (progress.top.value - bubble.bottom.value), 1f)
    }

    @Test
    fun bubble_follows_progress_on_expanded_bar_and_above_track_top() {
        setBubbleStage(
            BubbleStage(
                expansion = 1f,
                expanded = true,
                positionMs = 30_000L,
                durationMs = 120_000L,
                bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
            ),
        )
        composeRule.onNodeWithText("2.0\u00D7").assertExists()
        val progress = progressBounds()
        val bubble = bubbleBounds()
        assertEquals("展开态进度条槽高 48dp", 48f, (progress.bottom - progress.top).value, 0.5f)
        assertBubbleCenteredAtFraction(0.25f, "展开进度条倍速气泡")
        val expectedBottom = progress.top.value + 26f - 8f
        assertEquals(
            "展开态竖屏轨道中心 28dp、轨道高 4dp：气泡底边 = 槽顶 + 26dp − 8dp",
            expectedBottom,
            bubble.bottom.value,
            1f,
        )
    }

    @Test
    fun bubble_mirrors_current_progress_position_in_rtl() {
        setBubbleStage(
            BubbleStage(
                expansion = 0f,
                expanded = false,
                positionMs = 90_000L,
                durationMs = 120_000L,
                bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
                rtl = true,
            ),
        )
        val progress = progressBounds()
        val bubble = bubbleBounds()
        val expectedX = progress.right.value - (progress.right.value - progress.left.value) * 0.75f
        val bubbleCenterX = (bubble.left.value + bubble.right.value) / 2f
        assertTrue(
            "RTL 下进度 75% 的物理位置应位于轨道左侧 25%：expected=$expectedX bubbleCenter=$bubbleCenterX bubble=$bubble progress=$progress",
            abs(expectedX - bubbleCenterX) <= 1f,
        )
    }

    @Test
    fun drag_seek_bubble_in_collapsed_bar_stays_above_track_inside_screen() {
        setBubbleStage(
            BubbleStage(
                expansion = 0f,
                expanded = false,
                positionMs = 60_000L,
                durationMs = 120_000L,
                bubble = null,
                isScrubbing = true,
            ),
        )
        val progress = progressBounds()
        val timeBubble = composeRule.onNodeWithText("01:00", useUnmergedTree = true)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val bubbleCenterX = (timeBubble.left.value + timeBubble.right.value) / 2f
        val progressCenterX = (progress.left.value + progress.right.value) / 2f
        assertEquals(
            "收起细条拖动时间气泡居中于当前进度（50%）：bubble=$timeBubble progress=$progress",
            progressCenterX,
            bubbleCenterX,
            1f,
        )
        assertTrue(
            "拖动时间气泡必须位于轨道上方且不出屏：bubble=$timeBubble progress=$progress",
            timeBubble.bottom.value <= progress.top.value + 1f && timeBubble.top.value >= 0f,
        )
    }

    @Test
    fun layout_wires_gesture_bubble_and_system_bars_gesture_state() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "布局经纯规则解析底部层显隐并传入唯一进度条",
            layout.contains("resolvePlayerBottomChromePresentation(") &&
                layout.contains("visible = bottomChromePresentation.visible"),
        )
        assertTrue(
            "布局把重置手势气泡传入底部控制内容",
            layout.contains("gestureBubble = resolveGestureProgressBubble(") &&
                layout.contains("gestureBubble = gestureBubble,"),
        )
        assertTrue(
            "手势状态回调写入 gestureInProgress",
            layout.contains("ui.applyGestureInProgress(isGestureInProgress(nextState))"),
        )
        assertFalse(
            "布局不再渲染顶部倍速胶囊与居中累计位移 HUD",
            layout.contains("PlayerTemporarySpeedHud(") ||
                layout.contains("PlayerSeekAccumulationHud(") ||
                layout.contains("speedCapsule ="),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val hideRule = effects.substringAfter("val shouldHideSystemBars: Boolean").substringBefore("val shouldAutoHideControls")
        assertFalse("shouldHideSystemBars 不得因长按而显示系统栏", hideRule.contains("longPressHolding"))
        assertTrue(
            "shouldHideSystemBars 由控件显隐与手势进行中共同决定",
            hideRule.contains("(!controlsVisible || gestureInProgress)"),
        )
        assertTrue(
            "toChromeState 透传 gestureInProgress",
            effects.contains("gestureInProgress = gestureInProgress,"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        val progressRules = source("ui/player/PlayerGestureProgress.kt")
        assertTrue(
            "进度条气泡经同一进度条组件按进度位置放置",
            bottomChrome.contains("PlayerSeekBarGestureBubble(") &&
                bottomChrome.contains("gestureBubble: PlayerGestureProgressBubble? = null") &&
                progressRules.contains("resolveGestureBubbleOffset(") &&
                progressRules.contains("resolveSeekBubbleFraction(barFraction, isRtl)"),
        )
        val host = source("ui/player/PlayerGestureHost.kt")
        val dragSeekMove = host
            .substringAfter("private fun handleDragSeekMove(")
            .substringBefore("private fun handleVerticalAdjustStart(")
        assertTrue(
            "横向拖动进度不再弹出居中 HUD",
            !dragSeekMove.contains("showHud(") && !dragSeekMove.contains("PlayerHud("),
        )
    }
}
