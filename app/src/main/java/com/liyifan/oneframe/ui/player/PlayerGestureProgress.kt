/*
[INPUT]: 依赖 Compose foundation.layout（Box）、runtime（Composable）、ui（Modifier、unit.Dp、platform.LocalDensity/LocalLayoutDirection、unit.LayoutDirection、unit.lerp）、ui.player.gesture.PlayerGestureUiState、ui.components（clampSeekBubbleOffset、resolveSeekBubbleFraction、seekBarTrackCenterY）、ui.theme（AppComponentTokens、AppSpacing）与 kotlin.math.roundToInt；同包 PlayerGestureProgressBubble、PlayerTemporarySpeedHud、PlayerSeekAccumulationHud
[OUTPUT]: 导出 internal 规则与载体：isGestureProgressPhase、isGestureInProgress、resolveGestureProgressBubble、PlayerBottomChromePresentation 与 resolvePlayerBottomChromePresentation、GestureBubbleMetrics 与 GestureBubbleOffset 与 resolveGestureBubbleOffset、PlayerSeekBarGestureBubble 可组合（在进度条当前进度位置绘制手势气泡）
[POS]: ui/player 的手势进度气泡与系统栏/底部层纯规则层。isGestureProgressPhase 决定手势进度期间（调速/逐秒位移/双击累加/横向拖动）临时细条与气泡可用性；isGestureInProgress 覆盖指针按下、单击待定窗口与全部手势相位，供系统栏保持隐藏；resolvePlayerBottomChromePresentation 统一常驻进度条、临时细条与呼出态底部层的显隐与展开；PlayerSeekBarGestureBubble 由 PlayerUnifiedSeekBar 在进度条 Box 内调用，按物理进度分数对齐当前进度并把气泡放在轨道顶上方 8dp，RTL 镜像，不新增衬底、描边或端帽。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.ui.components.clampSeekBubbleOffset
import com.liyifan.oneframe.ui.components.resolveSeekBubbleFraction
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import kotlin.math.roundToInt
import androidx.compose.ui.unit.lerp as lerpDp

/** 需要底部进度条承载气泡的手势相位：调速、逐秒位移、双击累加与横向拖动进度。 */
internal fun isGestureProgressPhase(phase: PlayerGestureUiState.Phase): Boolean = when (phase) {
    PlayerGestureUiState.Phase.SPEED_ADJUST,
    PlayerGestureUiState.Phase.STEP_SEEK,
    PlayerGestureUiState.Phase.ACCUMULATING,
    PlayerGestureUiState.Phase.DRAG_SEEK,
    -> true

    else -> false
}

/** 解析进度条气泡内容：调速展示倍速，逐秒位移/双击累加展示累计秒数，横向拖动由进度条自身时间气泡承担。 */
internal fun resolveGestureProgressBubble(
    phase: PlayerGestureUiState.Phase,
    temporarySpeed: Float?,
    seekAccumulatedMs: Long,
): PlayerGestureProgressBubble? = when (phase) {
    PlayerGestureUiState.Phase.SPEED_ADJUST ->
        PlayerGestureProgressBubble.TemporarySpeed(temporarySpeed ?: 1f)

    PlayerGestureUiState.Phase.STEP_SEEK,
    PlayerGestureUiState.Phase.ACCUMULATING,
    -> PlayerGestureProgressBubble.SeekAccumulation(seekAccumulatedMs)

    else -> null
}

/** 手势进行中：手指按下、单击待定窗口、逐秒位移、双击累加、调速、拖动进度或纵向调节；锁定倍速常驻不属于手势进行中。 */
internal fun isGestureInProgress(state: PlayerGestureUiState): Boolean {
    if (state.pointerXPx != null || state.pointerYPx != null) return true
    return when (state.phase) {
        PlayerGestureUiState.Phase.IDLE,
        PlayerGestureUiState.Phase.SPEED_LOCKED,
        -> false

        PlayerGestureUiState.Phase.PENDING_TAP,
        PlayerGestureUiState.Phase.STEP_SEEK,
        PlayerGestureUiState.Phase.ACCUMULATING,
        PlayerGestureUiState.Phase.SPEED_ADJUST,
        PlayerGestureUiState.Phase.DRAG_SEEK,
        PlayerGestureUiState.Phase.VERTICAL_ADJUST,
        -> true
    }
}

/** 底部控制层展示结果：visible 驱动层显隐，expanded 驱动同一进度条展开/收起，temporaryGestureBar 标记常驻关时的手势临时细条。 */
internal data class PlayerBottomChromePresentation(
    val visible: Boolean,
    val expanded: Boolean,
    val temporaryGestureBar: Boolean,
)

/**
 * 解析底部控制层显隐：常驻进度条开启时层始终可见（收起态为常驻细条）；
 * 常驻关闭且控件收起时，手势进度进行中临时显示同款收起细条；其余情况只在控件呼出时显示完整进度条。
 */
internal fun resolvePlayerBottomChromePresentation(
    isVideo: Boolean,
    chromeAvailable: Boolean,
    persistentBottomChrome: Boolean,
    controlsShown: Boolean,
    gestureProgressActive: Boolean,
): PlayerBottomChromePresentation {
    val temporaryGestureBar = isVideo &&
        chromeAvailable &&
        gestureProgressActive &&
        !persistentBottomChrome &&
        !controlsShown
    return PlayerBottomChromePresentation(
        visible = controlsShown || persistentBottomChrome || temporaryGestureBar,
        expanded = if (persistentBottomChrome || temporaryGestureBar) controlsShown else true,
        temporaryGestureBar = temporaryGestureBar,
    )
}

/** 手势气泡布局度量：进度条宽度、气泡尺寸、当前物理进度分数、轨道顶边与气泡到轨道间距（像素）。 */
internal data class GestureBubbleMetrics(
    val barWidthPx: Float,
    val bubbleWidthPx: Float,
    val bubbleHeightPx: Float,
    val progressFraction: Float,
    val trackTopPx: Float,
    val gapPx: Float,
)

/** 手势气泡相对进度条的像素偏移：水平居中于当前进度位置并夹取在轨道内，垂直位于轨道顶上方 gap。 */
internal data class GestureBubbleOffset(
    val xPx: Int,
    val yPx: Int,
)

internal fun resolveGestureBubbleOffset(metrics: GestureBubbleMetrics): GestureBubbleOffset = GestureBubbleOffset(
    xPx = clampSeekBubbleOffset(
        barWidthPx = metrics.barWidthPx,
        bubbleWidthPx = metrics.bubbleWidthPx,
        fraction = metrics.progressFraction,
    ).roundToInt(),
    yPx = (metrics.trackTopPx - metrics.gapPx - metrics.bubbleHeightPx).roundToInt(),
)

/** 在进度条 Box 内绘制手势气泡：解除槽位高度约束自然测量气泡，按当前进度物理位置夹取并对齐轨道顶上方 8dp。 */
@Composable
internal fun PlayerSeekBarGestureBubble(
    barFraction: Float,
    expansion: State<Float>,
    expandedTrackCenterY: Dp,
    gestureBubble: PlayerGestureProgressBubble,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier.layout { measurable, constraints ->
            if (!constraints.hasBoundedWidth) {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            } else {
                val placeable = measurable.measure(Constraints(maxWidth = constraints.maxWidth))
                val expansionFraction = expansion.value.coerceIn(0f, 1f)
                val trackCenterYDp = seekBarTrackCenterY(expansionFraction, expandedTrackCenterY)
                val trackHeightDp = lerpDp(
                    AppComponentTokens.ProgressThinHeight,
                    AppComponentTokens.ProgressHeight,
                    expansionFraction,
                )
                val trackTopPx = with(density) { (trackCenterYDp - trackHeightDp / 2f).toPx() }
                val gapPx = with(density) { AppSpacing.controlGap.toPx() }
                val offset = resolveGestureBubbleOffset(
                    GestureBubbleMetrics(
                        barWidthPx = constraints.maxWidth.toFloat(),
                        bubbleWidthPx = placeable.width.toFloat(),
                        bubbleHeightPx = placeable.height.toFloat(),
                        progressFraction = resolveSeekBubbleFraction(barFraction, isRtl),
                        trackTopPx = trackTopPx,
                        gapPx = gapPx,
                    ),
                )
                layout(0, 0) { placeable.place(offset.xPx, offset.yPx) }
            }
        },
    ) {
        when (gestureBubble) {
            is PlayerGestureProgressBubble.TemporarySpeed ->
                PlayerTemporarySpeedHud(visible = true, speed = gestureBubble.speed)

            is PlayerGestureProgressBubble.SeekAccumulation ->
                PlayerSeekAccumulationHud(visible = true, accumulatedMs = gestureBubble.accumulatedMs)
        }
    }
}
