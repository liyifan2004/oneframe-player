/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility/fadeIn/fadeOut）、foundation（background/layout/semantics）、runtime（Composable/DisposableEffect/SideEffect/getValue/mutableStateOf/remember/rememberUpdatedState/setValue）、ui（Alignment/Modifier/Dp/LocalDensity/graphicsLayer/AndroidView）、Media3（Player/CueGroup/UnstableApi/AspectRatioFrameLayout/CaptionStyleCompat/PlayerView/SubtitleView）、domain（ResolvedSubtitleStyle/SubtitleEdgeType）、ui.theme（AppComponentTokens/MediaOverlayTokens/Motion）与同包 SubtitleSafeAreaPolicy、subtitleViewFractionalTextSize
[OUTPUT]: 导出 internal VideoSurfaceLayer、VideoControlsScrim、VideoControlsRevealLayer、SubtitleCueSemanticsHost、SubtitleSafeAreaController、PlayerSurfaceHost 与私有 PlayerVideoSurface、SubtitleSemanticsNode
[POS]: ui/player 的视频表面层：承载 PlayerView 生命周期与释放解绑、字幕样式与安全区比例、视频控制层遮罩（显隐经 Motion.Enter.spec 淡入与 Motion.Exit.spec 淡出）和隐藏态唤出语义层；PlayerScreenLayout 传入窗口/折叠态尺寸并刷新底栏测量高度。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.liyifan.oneframe.domain.ResolvedSubtitleStyle
import com.liyifan.oneframe.domain.SubtitleEdgeType
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion

@Composable
internal fun BoxScope.VideoControlsRevealLayer(
    isVideo: Boolean,
    canRevealControlsByKey: Boolean,
    ui: PlayerScreenState,
    showControlsLabel: String,
    onShowControlsByKey: () -> Unit,
) {
    if (isVideo && canRevealControlsByKey && !ui.controlsVisible) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .semantics {
                    role = Role.Button
                    contentDescription = showControlsLabel
                    onClick(label = showControlsLabel) {
                        onShowControlsByKey()
                        true
                    }
                },
        )
    }
}

@Composable
internal fun BoxScope.VideoControlsScrim(
    visible: Boolean,
    alphaProvider: () -> Float = { 1f },
) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(animationSpec = Motion.Enter.spec),
        exit = fadeOut(animationSpec = Motion.Exit.spec),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MediaOverlayTokens.scrimSoft)
                .graphicsLayer { alpha = alphaProvider().coerceIn(0f, 1f) },
        )
    }
}

@Composable
internal fun BoxScope.VideoSurfaceLayer(
    player: Player,
    shouldKeepScreenOn: Boolean,
    resizeMode: Int,
    subtitleStyle: ResolvedSubtitleStyle,
    viewAspectRatio: Float?,
    viewHeight: Dp,
    subtitleSafeArea: SubtitleSafeAreaController,
    controlsVisible: Boolean,
    sheetVisible: Boolean,
    videoAspectRatio: Float?,
    surfaceHost: PlayerSurfaceHost,
    onPlayerViewAvailable: (PlayerView?) -> Unit,
    topPaneHeight: Dp? = null,
    controlsAlphaProvider: () -> Float = { 1f },
) {
    val density = LocalDensity.current
    val viewHeightPx = with(density) { viewHeight.toPx() }
    // 底部控制层高度以非快照字段由布局回调直接刷新字幕视图，避免首帧状态回写引发字幕跳动。
    SideEffect {
        subtitleSafeArea.updateInputs(
            positionFraction = subtitleStyle.position.bottomPaddingFraction,
            controlsVisible = controlsVisible,
            sheetVisible = sheetVisible,
            resizeMode = resizeMode,
            videoAspectRatio = videoAspectRatio,
            viewAspectRatio = viewAspectRatio,
            viewHeightPx = viewHeightPx,
            controlsOverlapVideo = topPaneHeight == null,
        )
    }
    val surfaceBoxModifier = if (topPaneHeight != null) {
        Modifier
            .fillMaxWidth()
            .height(topPaneHeight)
    } else {
        Modifier.matchParentSize()
    }
    Box(modifier = surfaceBoxModifier) {
        PlayerVideoSurface(
            player = player,
            shouldKeepScreenOn = shouldKeepScreenOn,
            resizeMode = resizeMode,
            subtitleStyle = subtitleStyle,
            subtitleSafeArea = subtitleSafeArea,
            surfaceHost = surfaceHost,
            onPlayerViewAvailable = onPlayerViewAvailable,
        )
    }
    VideoControlsScrim(visible = controlsVisible, alphaProvider = controlsAlphaProvider)
}

@Composable
internal fun BoxScope.SubtitleCueSemanticsHost(player: Player) {
    var subtitleText by remember { mutableStateOf("") }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                subtitleText = cueGroup.cues
                    .mapNotNull { cue -> cue.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } }
                    .joinToString("\n")
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    if (subtitleText.isNotEmpty()) {
        SubtitleSemanticsNode(subtitleText = subtitleText)
    }
}

@Composable
private fun BoxScope.SubtitleSemanticsNode(subtitleText: String) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .size(AppComponentTokens.SemanticsAnchorSize)
            .semantics {
                contentDescription = subtitleText
                liveRegion = LiveRegionMode.Polite
            },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerVideoSurface(
    player: Player,
    shouldKeepScreenOn: Boolean,
    resizeMode: Int,
    subtitleStyle: ResolvedSubtitleStyle,
    subtitleSafeArea: SubtitleSafeAreaController,
    surfaceHost: PlayerSurfaceHost,
    onPlayerViewAvailable: (PlayerView?) -> Unit,
) {
    val currentOnPlayerViewAvailable by rememberUpdatedState(onPlayerViewAvailable)
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                this.player = player
                useController = false
                this.keepScreenOn = shouldKeepScreenOn
                setKeepContentOnPlayerReset(true)
                this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            }.also { createdView ->
                surfaceHost.playerView = createdView
                currentOnPlayerViewAvailable(createdView)
            }
        },
        update = { playerView ->
            playerView.player = player
            playerView.keepScreenOn = shouldKeepScreenOn
            playerView.setKeepContentOnPlayerReset(true)
            playerView.resizeMode = resizeMode
            playerView.subtitleView?.let { subtitleView ->
                val captionStyle = subtitleStyle.captionStyle
                val edgeType = when (captionStyle.edgeType) {
                    SubtitleEdgeType.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
                    SubtitleEdgeType.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                }
                subtitleView.setStyle(
                    CaptionStyleCompat(
                        captionStyle.foregroundColor,
                        captionStyle.backgroundColor,
                        captionStyle.windowColor,
                        edgeType,
                        captionStyle.edgeColor,
                        null,
                    ),
                )
                subtitleView.setApplyEmbeddedStyles(false)
                subtitleView.setApplyEmbeddedFontSizes(false)
                subtitleView.setFractionalTextSize(
                    subtitleViewFractionalTextSize(subtitleStyle.fractionalTextSize),
                    false,
                )
                subtitleSafeArea.bind(subtitleView)
            }
        },
        onRelease = { released ->
            released.player = null
            if (surfaceHost.playerView === released) {
                surfaceHost.playerView = null
            }
            subtitleSafeArea.bind(null)
            currentOnPlayerViewAvailable(null)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** 持有当前 PlayerView 引用与上次弹层可见性，供弹层关闭后重建视频表面。 */
internal class PlayerSurfaceHost {
    var playerView: PlayerView? = null
    var hadVisibleSheet: Boolean = false
}

/**
 * 字幕安全区非快照控制器：保存布局高度与控件参数并以直接调用刷新 SubtitleView，
 * 避免底部控制层高度经 mutableIntStateOf 在布局阶段回写触发整层重组与字幕首帧跳动。
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class SubtitleSafeAreaController {
    private var subtitleView: SubtitleView? = null
    private var controlsHeightPx: Int = 0
    private var viewHeightPx: Float = 0f
    private var positionFraction: Float = 0f
    private var controlsVisible: Boolean = false
    private var sheetVisible: Boolean = false
    private var resizeMode: Int = 0
    private var videoAspectRatio: Float? = null
    private var viewAspectRatio: Float? = null
    private var controlsOverlapVideo: Boolean = true

    fun bind(view: SubtitleView?) {
        subtitleView = view
        apply()
    }

    fun updateControlsHeight(heightPx: Int) {
        if (controlsHeightPx == heightPx) return
        controlsHeightPx = heightPx
        apply()
    }

    fun updateInputs(
        positionFraction: Float,
        controlsVisible: Boolean,
        sheetVisible: Boolean,
        resizeMode: Int,
        videoAspectRatio: Float?,
        viewAspectRatio: Float?,
        viewHeightPx: Float,
        controlsOverlapVideo: Boolean = true,
    ) {
        this.positionFraction = positionFraction
        this.controlsVisible = controlsVisible
        this.sheetVisible = sheetVisible
        this.resizeMode = resizeMode
        this.videoAspectRatio = videoAspectRatio
        this.viewAspectRatio = viewAspectRatio
        this.viewHeightPx = viewHeightPx
        this.controlsOverlapVideo = controlsOverlapVideo
        apply()
    }

    private fun apply() {
        val controlsHeightFraction = if (viewHeightPx > 0f) {
            controlsHeightPx / viewHeightPx
        } else {
            0f
        }
        val fraction = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = positionFraction,
            controlsVisible = controlsVisible,
            sheetVisible = sheetVisible,
            controlsHeightFraction = controlsHeightFraction,
            resizeMode = resizeMode,
            videoAspectRatio = videoAspectRatio,
            viewAspectRatio = viewAspectRatio,
            controlsOverlapVideo = controlsOverlapVideo,
        )
        subtitleView?.setBottomPaddingFraction(fraction)
    }
}
