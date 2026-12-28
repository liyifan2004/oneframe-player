/*
[INPUT]: 依赖 Compose animation.core.animateFloatAsState、foundation（Canvas、layout.Box/fillMaxSize/size）、Material3 Icon、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue）、ui.res.stringResource、ui（Alignment、Modifier、geometry.Offset/Size、graphics.StrokeCap、graphics.drawscope.Stroke、graphics.graphicsLayer、semantics.ProgressBarRangeInfo/contentDescription/progressBarRangeInfo/semantics/stateDescription）、ui.player.gesture.PlayerGestureUiState、R.string.player_speed_lock_ring_label/locked_state 资源、ui.theme（AppComponentTokens、AppIconSize、AppIcons、MediaOverlayTokens、Motion）、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerSpeedLockRing(visible, progress, locked, modifier) 固定 48dp 槽位内的下划锁定圆环与锁图标：圆环与锁图标同心居中且不读手指坐标，2dp HudTrack 轨道 + 2dp HudFill 圆头进度弧自 12 点起顺时针填充，锁图标取 AppIcons.Lock 20dp 与 OverlayTextPrimary，未锁定时透明度 0.64、缩放 0.94，locked 时经 Motion.short 回到不透明与 1.0，进度经 Motion.micro，停留 600ms 后经 Motion.Exit 淡出；visible=false 或 progress<=0 时不渲染语义节点，槽位尺寸恒定；节点声明 ProgressBarRangeInfo、locked 时 stateDescription；另导出 internal PlayerGestureLockRingHost（仅接收 PlayerGestureUiState）与 resolveSpeedLockRingVisible / resolveSpeedLockRingLocked / shouldShowLockContinueHint 纯规则
[POS]: ui/player 的区域 + 序列手势锁定进度纯展示组件，无播放器依赖、不拦截触摸。由 PlayerGestureFeedbackStack 的 48dp 锁定圆环槽水平居中承载并把手势状态映射为可见性、进度与 locked；锁定「继续下划」提示由同栈槽 1 的 PlayerSpeedGuideOverlay 按 shouldShowLockContinueHint 互斥呈现；环形色彩统一取自 MediaOverlayTokens 线性 HUD token，无实心圆盘底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import kotlinx.coroutines.delay

internal const val SPEED_LOCK_HOLD_MS: Long = 600L

private const val RING_START_ANGLE_DEGREES: Float = -90f
private const val RING_FULL_SWEEP_DEGREES: Float = 360f
private const val UNLOCKED_LOCK_ALPHA: Float = 0.64f
private const val UNLOCKED_LOCK_SCALE: Float = 0.94f

/** 锁定圆环可见规则：调速态实时显示，锁定完成相位保留一次 locked 闭合展示。 */
internal fun resolveSpeedLockRingVisible(phase: PlayerGestureUiState.Phase, lockCompleted: Boolean): Boolean = phase == PlayerGestureUiState.Phase.SPEED_ADJUST || (phase == PlayerGestureUiState.Phase.SPEED_LOCKED && lockCompleted)

/** 锁定圆环 locked 规则：仅在锁定完成的 SPEED_LOCKED 相位为真。 */
internal fun resolveSpeedLockRingLocked(phase: PlayerGestureUiState.Phase, lockCompleted: Boolean): Boolean = phase == PlayerGestureUiState.Phase.SPEED_LOCKED && lockCompleted

/** 「继续下划」提示规则：锁定圆环进行中（相位可见、未锁定且下划进度大于 0）时显示，与倍速引导互斥。 */
internal fun shouldShowLockContinueHint(
    phase: PlayerGestureUiState.Phase,
    lockCompleted: Boolean,
    lockProgress: Float,
): Boolean = resolveSpeedLockRingVisible(phase, lockCompleted) &&
    !resolveSpeedLockRingLocked(phase, lockCompleted) &&
    lockProgress > 0f

@Composable
internal fun PlayerGestureLockRingHost(
    gestureState: PlayerGestureUiState,
    modifier: Modifier = Modifier,
) {
    val locked = resolveSpeedLockRingLocked(gestureState.phase, gestureState.lockCompleted)
    PlayerSpeedLockRing(
        visible = resolveSpeedLockRingVisible(gestureState.phase, gestureState.lockCompleted),
        progress = gestureState.lockProgress,
        locked = locked,
        modifier = modifier,
    )
}

@Composable
fun PlayerSpeedLockRing(
    visible: Boolean,
    progress: Float,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier.size(AppComponentTokens.TouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        if (!visible || clampedProgress <= 0f) return@Box
        LockRingContent(progress = clampedProgress, locked = locked)
    }
}

private data class LockRingVisual(
    val progress: Float,
    val animatedProgress: Float,
    val locked: Boolean,
    val alpha: Float,
    val lockAlpha: Float,
    val lockScale: Float,
)

@Composable
private fun LockRingContent(
    progress: Float,
    locked: Boolean,
) {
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
    val ringAlpha by animateFloatAsState(
        targetValue = if (shown) Motion.Enter.alphaTo else Motion.Exit.alphaTo,
        animationSpec = if (shown) Motion.Enter.spec else Motion.Exit.spec,
        label = "playerSpeedLockRingAlpha",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = if (locked) 1f else progress,
        animationSpec = Motion.micro,
        label = "playerSpeedLockRingProgress",
    )
    val lockAlpha by animateFloatAsState(
        targetValue = if (locked) 1f else UNLOCKED_LOCK_ALPHA,
        animationSpec = Motion.short,
        label = "playerSpeedLockRingLockAlpha",
    )
    val lockScale by animateFloatAsState(
        targetValue = if (locked) 1f else UNLOCKED_LOCK_SCALE,
        animationSpec = Motion.short,
        label = "playerSpeedLockRingScale",
    )
    if (ringAlpha > 0f) {
        LockRingVisualBox(
            visual = LockRingVisual(
                progress = progress,
                animatedProgress = animatedProgress,
                locked = locked,
                alpha = ringAlpha,
                lockAlpha = lockAlpha,
                lockScale = lockScale,
            ),
        )
    }
}

@Composable
private fun LockRingVisualBox(visual: LockRingVisual) {
    val ringLabel = stringResource(R.string.player_speed_lock_ring_label)
    val lockedState = stringResource(R.string.player_speed_lock_ring_locked_state)
    val displayedProgress = if (visual.locked) 1f else visual.progress
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = visual.alpha }
            .semantics {
                contentDescription = ringLabel
                progressBarRangeInfo = ProgressBarRangeInfo(displayedProgress, 0f..1f)
                if (visual.locked) {
                    stateDescription = lockedState
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        RingCircle(
            progress = visual.animatedProgress,
            modifier = Modifier.fillMaxSize(),
        )
        Icon(
            imageVector = AppIcons.Lock,
            contentDescription = null,
            tint = MediaOverlayTokens.OverlayTextPrimary,
            modifier = Modifier
                .size(AppIconSize.control)
                .graphicsLayer {
                    alpha = visual.lockAlpha
                    scaleX = visual.lockScale
                    scaleY = visual.lockScale
                },
        )
    }
}

@Composable
private fun RingCircle(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val strokeWidth = AppComponentTokens.ProgressThinHeight
    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (size.minDimension - strokePx) / 2f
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
