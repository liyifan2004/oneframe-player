/*
[INPUT]: 依赖 Compose animation.core.animateFloatAsState、foundation（Canvas、layout.Box/size/fillMaxSize）、Material3（Surface、Text）、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue）、ui.res.stringResource、ui（Alignment、Modifier、geometry.CornerRadius/Offset/Rect/Size、graphics.Path/PathEffect/StrokeCap/StrokeJoin、graphics.drawscope.Stroke、graphics.graphicsLayer、layout.Layout、platform.LocalDensity、semantics.LiveRegionMode/ProgressBarRangeInfo/contentDescription/liveRegion/progressBarRangeInfo/semantics/stateDescription、unit.Dp）、ui.player.gesture.PlayerGestureUiState、R.string.player_speed_lock_ring_* 资源、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、AppTextStyles、MediaOverlayTokens、Motion、tabular）、kotlin.math.roundToInt、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerSpeedLockRing(visible, fingerPx, progress, locked, modifier) 下划锁定圆环浮层：fingerPx 为与外层 Box 同坐标系的手指位置（Offset 像素），圆环中心位于手指正下方 手指半径 + 间距 + 圆环半径（复用 TouchTarget 与 AppSpacing.inlineGap 拼出 56dp 垂直偏移），按 progress 填充白环；未锁定时锁图标描边随 progress 由虚线渐变为实线并提示「继续下划」；locked 时圆环填满、锁梁经 Motion.short 落位闭合且图标缩放不超过 1.0，停留 600ms 后经 Motion.Exit 淡出；visible 为 false 或 progress 为 0 时不渲染；圆环节点声明 ProgressBarRangeInfo 语义；无障碍文案全部取自资源；另导出 internal PlayerGestureLockRingHost（接收 PlayerGestureUiState，记住调速态最后一帧手指位置，锁定完成相位继续以 locked=true 渲染闭合展示）与 internal resolveSpeedLockRingVisible / resolveSpeedLockRingLocked 纯规则
[POS]: ui/player 的区域 + 序列手势锁定进度纯展示组件，无播放器依赖、不拦截触摸。PlayerGestureLockRingHost 由播放页根 Box 叠放并把手势状态映射为可见性、手指坐标与 locked；环形背景与描边沿用 MediaOverlayTokens，锁图标以 Lucide Lock 24 视口几何自绘以支持虚线到实线与锁梁落位动画。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal const val SPEED_LOCK_HOLD_MS: Long = 600L

private const val RING_START_ANGLE_DEGREES: Float = -90f
private const val RING_FULL_SWEEP_DEGREES: Float = 360f
private const val UNLOCKED_LOCK_SCALE: Float = 0.94f
private const val LOCK_VIEWPORT_SIZE: Float = 24f
private const val LOCK_BODY_LEFT: Float = 3f
private const val LOCK_BODY_TOP: Float = 11f
private const val LOCK_BODY_RIGHT: Float = 21f
private const val LOCK_BODY_BOTTOM: Float = 22f
private const val LOCK_BODY_CORNER: Float = 2f
private const val LOCK_SHACKLE_LEFT: Float = 7f
private const val LOCK_SHACKLE_RIGHT: Float = 17f
private const val LOCK_SHACKLE_TOP: Float = 7f
private const val LOCK_SHACKLE_ARC_TOP: Float = 2f
private const val LOCK_SHACKLE_ARC_BOTTOM: Float = 12f
private const val LOCK_SHACKLE_ARC_START_DEGREES: Float = 180f
private const val LOCK_SHACKLE_ARC_SWEEP_DEGREES: Float = 180f
private const val LOCK_SHACKLE_TRAVEL: Float = 4f
private const val LOCK_DASH_LENGTH: Float = 2f
private const val LOCK_DASH_GAP: Float = 1.6f
private const val LOCK_DASH_GAP_EPSILON: Float = 0.02f

private data class SpeedLockVisual(
    val progress: Float,
    val shackleDrop: Float,
    val lockScale: Float,
)

/** 记住调速态最后一帧手指位置：锁定瞬间引擎清空指针，闭合展示仍定位在松手位置。 */
private class SpeedLockFingerMemory {
    var lastOffset: Offset = Offset.Zero
}

/** 锁定圆环可见规则：调速态实时显示，锁定完成相位保留一次 locked 闭合展示。 */
internal fun resolveSpeedLockRingVisible(phase: PlayerGestureUiState.Phase, lockCompleted: Boolean): Boolean = phase == PlayerGestureUiState.Phase.SPEED_ADJUST || (phase == PlayerGestureUiState.Phase.SPEED_LOCKED && lockCompleted)

/** 锁定圆环 locked 规则：仅在锁定完成的 SPEED_LOCKED 相位为真。 */
internal fun resolveSpeedLockRingLocked(phase: PlayerGestureUiState.Phase, lockCompleted: Boolean): Boolean = phase == PlayerGestureUiState.Phase.SPEED_LOCKED && lockCompleted

@Composable
internal fun PlayerGestureLockRingHost(
    gestureState: PlayerGestureUiState,
    modifier: Modifier = Modifier,
) {
    val fingerMemory = remember { SpeedLockFingerMemory() }
    val pointer = gestureState.pointerXPx?.let { x ->
        gestureState.pointerYPx?.let { y -> Offset(x, y) }
    }
    if (gestureState.phase == PlayerGestureUiState.Phase.SPEED_ADJUST && pointer != null) {
        fingerMemory.lastOffset = pointer
    }
    val locked = resolveSpeedLockRingLocked(gestureState.phase, gestureState.lockCompleted)
    PlayerSpeedLockRing(
        visible = resolveSpeedLockRingVisible(gestureState.phase, gestureState.lockCompleted),
        fingerPx = if (locked) fingerMemory.lastOffset else pointer ?: Offset.Zero,
        progress = gestureState.lockProgress,
        locked = locked,
        modifier = modifier,
    )
}

@Composable
fun PlayerSpeedLockRing(
    visible: Boolean,
    fingerPx: Offset,
    progress: Float,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    if (!visible || clampedProgress <= 0f) return
    var holdExpired by remember(locked) { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked) {
            delay(SPEED_LOCK_HOLD_MS)
            holdExpired = true
        } else {
            holdExpired = false
        }
    }
    val shown = !(locked && holdExpired)
    val alpha by animateFloatAsState(
        targetValue = if (shown) Motion.Enter.alphaTo else Motion.Exit.alphaTo,
        animationSpec = if (shown) Motion.Enter.spec else Motion.Exit.spec,
        label = "playerSpeedLockRingAlpha",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = if (locked) 1f else clampedProgress,
        animationSpec = Motion.micro,
        label = "playerSpeedLockRingProgress",
    )
    val shackleDrop by animateFloatAsState(
        targetValue = if (locked) 1f else 0f,
        animationSpec = Motion.short,
        label = "playerSpeedLockRingShackle",
    )
    val lockScale by animateFloatAsState(
        targetValue = if (locked) 1f else UNLOCKED_LOCK_SCALE,
        animationSpec = Motion.short,
        label = "playerSpeedLockRingScale",
    )
    val visual = SpeedLockVisual(
        progress = animatedProgress,
        shackleDrop = shackleDrop,
        lockScale = lockScale,
    )
    Box(modifier = modifier.fillMaxSize()) {
        if (alpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = alpha },
            ) {
                LockRingLayer(
                    fingerPx = fingerPx,
                    locked = locked,
                    displayedProgress = if (locked) 1f else clampedProgress,
                    visual = visual,
                )
            }
        }
    }
}

@Composable
private fun LockRingLayer(
    fingerPx: Offset,
    locked: Boolean,
    displayedProgress: Float,
    visual: SpeedLockVisual,
) {
    val density = LocalDensity.current
    val ringSize = AppComponentTokens.TouchTarget
    val ringSizePx = with(density) { ringSize.toPx() }
    val ringCenterOffsetPx = with(density) {
        (AppComponentTokens.TouchTarget + AppSpacing.inlineGap).toPx()
    }
    val hintGapPx = with(density) { AppSpacing.tightGap.toPx() }
    val ringTopPx = fingerPx.y + ringCenterOffsetPx - ringSizePx / 2f
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            LockRingCircle(
                ringSize = ringSize,
                locked = locked,
                displayedProgress = displayedProgress,
                visual = visual,
            )
            if (!locked) {
                ContinueHint()
            }
        },
    ) { measurables, constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val ringPlaceable = measurables[0].measure(looseConstraints)
        val hintPlaceable = measurables.getOrNull(1)?.measure(looseConstraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            val ringTop = ringTopPx.roundToInt()
            ringPlaceable.place((fingerPx.x - ringPlaceable.width / 2f).roundToInt(), ringTop)
            if (hintPlaceable != null) {
                hintPlaceable.place(
                    x = (fingerPx.x - hintPlaceable.width / 2f).roundToInt(),
                    y = (ringTop + ringPlaceable.height + hintGapPx).roundToInt(),
                )
            }
        }
    }
}

@Composable
private fun LockRingCircle(
    ringSize: Dp,
    locked: Boolean,
    displayedProgress: Float,
    visual: SpeedLockVisual,
) {
    val ringLabel = stringResource(R.string.player_speed_lock_ring_label)
    val lockedState = stringResource(R.string.player_speed_lock_ring_locked_state)
    Box(
        modifier = Modifier
            .size(ringSize)
            .semantics {
                contentDescription = ringLabel
                progressBarRangeInfo = ProgressBarRangeInfo(displayedProgress, 0f..1f)
                if (locked) {
                    stateDescription = lockedState
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        RingCircle(
            progress = visual.progress,
            modifier = Modifier.fillMaxSize(),
        )
        LockGlyph(
            progress = visual.progress,
            shackleDrop = visual.shackleDrop,
            lockScale = visual.lockScale,
            modifier = Modifier.size(AppIconSize.control),
        )
    }
}

@Composable
private fun ContinueHint() {
    Surface(
        color = MediaOverlayTokens.scrimStrong,
        shape = AppRadii.pill,
    ) {
        Text(
            text = stringResource(R.string.player_speed_lock_ring_continue_hint),
            style = AppTextStyles.micro.tabular(),
            color = MediaOverlayTokens.OverlayTextPrimary,
            modifier = Modifier
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = AppSpacing.inlineGap, vertical = AppSpacing.tightGap),
        )
    }
}

@Composable
private fun RingCircle(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val strokeWidth = AppComponentTokens.ProgressHeight
    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (size.minDimension - strokePx) / 2f
        drawCircle(
            color = MediaOverlayTokens.scrimStrong,
            radius = size.minDimension / 2f,
            center = center,
        )
        drawCircle(
            color = MediaOverlayTokens.HudTrack,
            radius = radius,
            center = center,
            style = Stroke(width = strokePx),
        )
        if (progress > 0f) {
            drawArc(
                color = MediaOverlayTokens.HudFill,
                startAngle = RING_START_ANGLE_DEGREES,
                sweepAngle = RING_FULL_SWEEP_DEGREES * progress,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun LockGlyph(
    progress: Float,
    shackleDrop: Float,
    lockScale: Float,
    modifier: Modifier = Modifier,
) {
    val strokeWidth = AppComponentTokens.SelectionBorderWidth
    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = lockScale
            scaleY = lockScale
        },
    ) {
        val viewportScale = size.minDimension / LOCK_VIEWPORT_SIZE
        val strokePx = strokeWidth.toPx() * viewportScale
        val dashGap = LOCK_DASH_GAP * (1f - progress) * viewportScale
        val dashEffect = if (dashGap > LOCK_DASH_GAP_EPSILON * viewportScale) {
            PathEffect.dashPathEffect(floatArrayOf(LOCK_DASH_LENGTH * viewportScale, dashGap))
        } else {
            null
        }
        val strokeStyle = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = dashEffect,
        )
        drawRoundRect(
            color = MediaOverlayTokens.OverlayTextPrimary,
            topLeft = Offset(LOCK_BODY_LEFT * viewportScale, LOCK_BODY_TOP * viewportScale),
            size = Size(
                (LOCK_BODY_RIGHT - LOCK_BODY_LEFT) * viewportScale,
                (LOCK_BODY_BOTTOM - LOCK_BODY_TOP) * viewportScale,
            ),
            cornerRadius = CornerRadius(LOCK_BODY_CORNER * viewportScale, LOCK_BODY_CORNER * viewportScale),
            style = strokeStyle,
        )
        val shacklePath = Path().apply {
            moveTo(LOCK_SHACKLE_LEFT * viewportScale, LOCK_BODY_TOP * viewportScale)
            lineTo(LOCK_SHACKLE_LEFT * viewportScale, LOCK_SHACKLE_TOP * viewportScale)
            arcTo(
                rect = Rect(
                    left = LOCK_SHACKLE_LEFT * viewportScale,
                    top = LOCK_SHACKLE_ARC_TOP * viewportScale,
                    right = LOCK_SHACKLE_RIGHT * viewportScale,
                    bottom = LOCK_SHACKLE_ARC_BOTTOM * viewportScale,
                ),
                startAngleDegrees = LOCK_SHACKLE_ARC_START_DEGREES,
                sweepAngleDegrees = LOCK_SHACKLE_ARC_SWEEP_DEGREES,
                forceMoveTo = false,
            )
            lineTo(
                LOCK_SHACKLE_RIGHT * viewportScale,
                (LOCK_SHACKLE_TOP + LOCK_SHACKLE_TRAVEL * shackleDrop) * viewportScale,
            )
        }
        drawPath(
            path = shacklePath,
            color = MediaOverlayTokens.OverlayTextPrimary,
            style = strokeStyle,
        )
    }
}
