/*
[INPUT]: 依赖 androidx.test.ext.junit.runners.AndroidJUnit4、Compose（foundation.layout.Box/fillMaxSize、runtime.mutableStateOf/Snapshot.sendApplyNotifications、ui.Alignment/Modifier/layout.onGloballyPositioned/platform.testTag、unit.DpSize/dp）、Compose UI Test（createComposeRule、waitForIdle）、Compose ui Test mainClock、Media3（Player/MediaMetadata/PlaybackParameters/Tracks/VideoSize、ui.AspectRatioFrameLayout/PlayerView）、domain.SubtitleStylePolicy、ui.player（VideoSurfaceLayer、SubtitleSafeAreaController、PlayerSurfaceHost）、ui.player.rotation.playerRotationTransition、ui.theme.OneFrameTheme、java.lang.reflect.Proxy、java.util.concurrent.CopyOnWriteArrayList/atomic.AtomicReference
[OUTPUT]: 导出 PlayerRotationSurfaceContinuityTest（竖横翻转经 playerRotationTransition 过渡期间 PlayerView 实例保持同一且 onPlayerViewAvailable 只回调一次、playWhenReady 与 currentPosition 连续且不重新 prepare/seek、过渡每一帧布局尺寸均非 0 且最终落定横屏尺寸 1 个仪器测试）
[POS]: androidTest/ui/player 的旋转表面连续性仪器测试。以真实 VideoSurfaceLayer + PlayerView 配合假 Player 替身模拟容器竖向 180×360dp 到横向 360×180dp 的翻转过渡，逐帧验证表面实例与播放状态连续且不出现 0 尺寸帧。黑边本身位于 SurfaceView 独立图层，不在此测试范围。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.SubtitleBackground
import com.liyifan.oneframe.domain.SubtitleStylePolicy
import com.liyifan.oneframe.domain.SubtitleTextColor
import com.liyifan.oneframe.ui.player.rotation.playerRotationTransition
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

private const val INITIAL_POSITION_MS: Long = 42_000L
private const val WAIT_TRANSITION_FRAMES_LIMIT_MS: Long = 2_000L

@RunWith(AndroidJUnit4::class)
class PlayerRotationSurfaceContinuityTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val containerSize = mutableStateOf(DpSize(180.dp, 360.dp))
    private val playerCalls = CopyOnWriteArrayList<String>()
    private val playerViews = CopyOnWriteArrayList<PlayerView>()
    private val availableCallbacks = AtomicReference<List<PlayerView?>>(emptyList())
    private val layoutSamples = CopyOnWriteArrayList<Pair<Int, Int>>()
    private val childSamples = CopyOnWriteArrayList<Pair<Int, Int>>()
    private var transitionStartedCount = 0
    private var transitionFinishedCount = 0
    private var samplingTransition = false

    private val fakePlayer: Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getPlayWhenReady" -> true
            "isPlaying" -> true
            "getCurrentPosition" -> INITIAL_POSITION_MS
            "getDuration" -> 120_000L
            "getPlaybackState" -> Player.STATE_READY
            "getCurrentTracks" -> Tracks.EMPTY
            "getVideoSize" -> VideoSize.UNKNOWN
            "getMediaMetadata" -> MediaMetadata.EMPTY
            "getPlaybackParameters" -> PlaybackParameters.DEFAULT
            "getRepeatMode" -> Player.REPEAT_MODE_OFF
            "getShuffleModeEnabled" -> false
            "getCurrentMediaItem" -> null
            "getApplicationLooper" -> Looper.getMainLooper()
            "addListener", "removeListener" -> Unit
            "prepare", "setMediaItem", "replaceMediaItem", "stop", "clearMediaItems",
            "pause", "play", "seekTo", "seekToDefaultPosition",
            -> {
                playerCalls += method.name
                Unit
            }

            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakeRotationPlayer"
            else -> defaultValue(method.returnType)
        }
    } as Player

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        Boolean::class.javaPrimitiveType -> false
        Int::class.javaPrimitiveType -> 0
        Long::class.javaPrimitiveType -> 0L
        Float::class.javaPrimitiveType -> 0f
        Double::class.javaPrimitiveType -> 0.0
        else -> null
    }

    private fun setSurfaceContent() {
        val subtitleStyle = SubtitleStylePolicy.resolve(
            size = SubtitleStylePolicy.DEFAULT_SIZE,
            background = SubtitleBackground.SEMI,
            textColor = SubtitleTextColor.WHITE,
        )
        val subtitleSafeArea = SubtitleSafeAreaController()
        val surfaceHost = PlayerSurfaceHost()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                val size = containerSize.value
                Box(
                    modifier = Modifier.fillMaxSize().testTag("rotation-root"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(size.width, size.height)
                            .playerRotationTransition(
                                enabled = true,
                                onTransitionStarted = {
                                    transitionStartedCount += 1
                                },
                                onTransitionFinished = {
                                    transitionFinishedCount += 1
                                },
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coordinates ->
                                    if (samplingTransition) {
                                        childSamples += coordinates.size.width to coordinates.size.height
                                    }
                                },
                        ) {
                            VideoSurfaceLayer(
                                player = fakePlayer,
                                shouldKeepScreenOn = true,
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                                subtitleStyle = subtitleStyle,
                                viewAspectRatio = size.width / size.height,
                                viewHeight = size.height,
                                subtitleSafeArea = subtitleSafeArea,
                                controlsVisible = false,
                                sheetVisible = false,
                                videoAspectRatio = 16f / 9f,
                                surfaceHost = surfaceHost,
                                onPlayerViewAvailable = { view ->
                                    if (view != null) {
                                        playerViews += view
                                        view.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                                            if (samplingTransition) {
                                                layoutSamples += (right - left) to (bottom - top)
                                            }
                                        }
                                    }
                                    availableCallbacks.set(availableCallbacks.get() + view)
                                },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun orientation_flip_keeps_player_view_and_playback_state_continuously() {
        setSurfaceContent()
        val density = composeRule.density
        val portraitWidthPx = with(density) { 180.dp.roundToPx() }
        val portraitHeightPx = with(density) { 360.dp.roundToPx() }
        val landscapeWidthPx = with(density) { 360.dp.roundToPx() }
        val landscapeHeightPx = with(density) { 180.dp.roundToPx() }

        assertEquals("初始组合必须只创建一次 PlayerView", 1, playerViews.size)
        val initialView = playerViews.first()
        assertEquals(
            "初始 PlayerView 尺寸应为竖屏 180×360dp",
            portraitWidthPx to portraitHeightPx,
            initialView.width to initialView.height,
        )
        assertTrue("首次布局不得触发过渡开始", transitionStartedCount == 0)
        assertTrue("首次布局必须落定回调", transitionFinishedCount == 1)

        val finishedBeforeFlip = transitionFinishedCount
        composeRule.mainClock.autoAdvance = false
        try {
            childSamples.clear()
            layoutSamples.clear()
            samplingTransition = true
            containerSize.value = DpSize(360.dp, 180.dp)
            Snapshot.sendApplyNotifications()
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("竖横翻转必须触发一次过渡开始", 1, transitionStartedCount)

            var elapsedMs = 0L
            while (transitionFinishedCount == finishedBeforeFlip && elapsedMs < WAIT_TRANSITION_FRAMES_LIMIT_MS) {
                val before = composeRule.mainClock.currentTime
                composeRule.mainClock.advanceTimeByFrame()
                elapsedMs += composeRule.mainClock.currentTime - before
            }
            composeRule.waitForIdle()
            assertEquals("过渡结束必须回调一次落定", finishedBeforeFlip + 1, transitionFinishedCount)
        } finally {
            samplingTransition = false
            composeRule.mainClock.autoAdvance = true
        }

        assertTrue("翻转前后 PlayerView 实例必须保持同一（由 onPlayerViewAvailable 同一对象）", playerViews.size == 1)
        assertSame("PlayerView 实例不得在旋转期间重建", initialView, playerViews.first())
        val callbacks = availableCallbacks.get()
        assertEquals("onPlayerViewAvailable 只应在创建时回调一次且不释放", listOf(initialView), callbacks)
        assertEquals(
            "翻转后 PlayerView 最终尺寸应为横屏 360×180dp",
            landscapeWidthPx to landscapeHeightPx,
            initialView.width to initialView.height,
        )

        assertTrue(
            "翻转过渡期间必须采样到布局帧，实际 child=$childSamples layout=$layoutSamples",
            childSamples.isNotEmpty() && layoutSamples.isNotEmpty(),
        )
        assertTrue(
            "翻转过渡期间不得出现 0 尺寸子布局帧：$childSamples",
            childSamples.all { (width, height) -> width > 0 && height > 0 },
        )
        assertTrue(
            "翻转过渡期间不得出现 0 尺寸 PlayerView 帧：$layoutSamples",
            layoutSamples.all { (width, height) -> width > 0 && height > 0 },
        )
        assertTrue(
            "过渡期间应经过中间尺寸而非一步跳转，child=$childSamples",
            childSamples.any { (width, height) -> width in (portraitWidthPx + 1) until landscapeWidthPx && height in (landscapeHeightPx + 1) until portraitHeightPx },
        )
        assertEquals(
            "过渡期间 PlayerView 最终落定尺寸应正好是横屏尺寸",
            landscapeWidthPx to landscapeHeightPx,
            layoutSamples.last(),
        )

        assertTrue("旋转期间 playWhenReady 必须保持为真", fakePlayer.playWhenReady)
        assertTrue("旋转期间 isPlaying 必须保持为真", fakePlayer.isPlaying)
        assertEquals(
            "旋转期间 currentPosition 必须连续不变",
            INITIAL_POSITION_MS,
            fakePlayer.currentPosition,
        )
        assertTrue(
            "旋转期间不得重新 prepare、替换媒体或 seek：实际=$playerCalls",
            playerCalls.none { call ->
                call in setOf(
                    "prepare",
                    "setMediaItem",
                    "replaceMediaItem",
                    "stop",
                    "clearMediaItems",
                    "pause",
                    "play",
                    "seekTo",
                    "seekToDefaultPosition",
                )
            },
        )
        assertFalse("playerCalls 应为空", playerCalls.isNotEmpty())
    }
}
