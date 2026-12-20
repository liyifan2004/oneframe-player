/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility、fadeIn、fadeOut、slideInVertically、slideOutVertically、animate.core.SpringSpec）、foundation.layout（Arrangement、Box、Column、Row、fillMaxSize、height、offset、padding、width）、Material3（Surface、Text）、runtime（Composable、getValue、remember）、ui.res.stringResource、ui（Alignment、Modifier、platform.LocalDensity、semantics.LiveRegionMode/liveRegion/semantics）、ui.components.AppHudPill、ui.player.gesture.PlayerGestureUiState、R.string.player_locked_speed_pill_hint、ui.theme（AppComponentTokens、AppPlayerLayout、AppRadii、AppSize、AppSpacing、AppTextStyles、MediaOverlayTokens、Motion、Spacing、tabular）、kotlin.math.abs/roundToInt/roundToLong、java.util.Locale
[OUTPUT]: 导出 PlayerSeekAccumulationHud(visible, accumulatedMs, modifier)（「−3s」/「+7s」，负号 U+2212，等宽数字，不声明 liveRegion，仍居中上移 AppSize.PlayerHudVerticalOffset）、PlayerTemporarySpeedHud(visible, speed, modifier)（固定 72×48dp 倍速胶囊槽内「2.0×」一位小数等宽数字，仅透明度进出，保留 polite liveRegion）、PlayerLockedSpeedPill(speed, onRelease, modifier)（基于 W0 AppHudPill 的常驻胶囊，点击取消锁定倍速，提示文案取资源）、internal PlayerGestureFeedbackState 与 PlayerGestureFeedbackStack(state, modifier, speedCapsule, lockRing)（顶部固定锚点栈：24dp 槽 1 提示行 + 8dp 间距 + 48dp 槽 2，倍速胶囊槽居中、锁定圆环槽固定在胶囊右侧 8dp，尺寸恒定）、internal formatSeekAccumulation / formatSpeedMultiplier 与 internal resolveSeekEndAnnouncementSeconds（手势离开位移相位时返回带符号秒数，供结束时单次播报）
[POS]: ui/player 的区域 + 序列手势 HUD 纯展示组件，无播放器依赖、无业务状态。位移累计 HUD 仅在视觉上合并语义不逐 tick 播报；临时倍速 HUD 与下划锁定圆环由 PlayerGestureFeedbackStack 收纳于同一顶部固定锚点栈，倍速胶囊槽 72dp 固定宽、圆环槽 48dp 固定宽，元素只做透明度进出，任何显隐都不推动其他元素；锁定倍速胶囊直接复用 AppHudPill 的触觉热区、提示气泡与语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppHudPill
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MILLIS_PER_SECOND: Long = 1_000L
private const val MINUS_SIGN: String = "\u2212"
private const val PLUS_SIGN: String = "+"
private const val SPEED_FORMAT_PATTERN: String = "%.1f\u00D7"

/** 倍速胶囊槽固定宽度 72dp：与主播放键同档，槽宽恒定，数值变化与显隐不推动圆环槽。 */
private val SpeedCapsuleSlotWidth: Dp = AppPlayerLayout.primaryButtonSize

private val HudEnterSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Enter.spec.dampingRatio,
    stiffness = Motion.Enter.spec.stiffness,
)

private val HudExitSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Exit.spec.dampingRatio,
    stiffness = Motion.Exit.spec.stiffness,
)

internal fun formatSeekAccumulation(accumulatedMs: Long): String {
    val seconds = (abs(accumulatedMs).toDouble() / MILLIS_PER_SECOND).roundToLong()
    val sign = when {
        accumulatedMs < 0L -> MINUS_SIGN
        accumulatedMs > 0L -> PLUS_SIGN
        else -> ""
    }
    return "$sign${seconds}s"
}

internal fun formatSpeedMultiplier(speed: Float): String = String.format(Locale.ROOT, SPEED_FORMAT_PATTERN, speed)

/** 位移累计相位：逐秒位移或双击累加中。 */
internal fun isSeekAccumulationPhase(phase: PlayerGestureUiState.Phase): Boolean = phase == PlayerGestureUiState.Phase.STEP_SEEK || phase == PlayerGestureUiState.Phase.ACCUMULATING

/** 离开位移累计相位时返回带符号的累计秒数（负=快退、正=快进）；仍在位移中或无累计返回 null。 */
internal fun resolveSeekEndAnnouncementSeconds(
    previousPhase: PlayerGestureUiState.Phase,
    nextPhase: PlayerGestureUiState.Phase,
    previousAccumulatedMs: Long,
): Int? {
    if (!isSeekAccumulationPhase(previousPhase) || isSeekAccumulationPhase(nextPhase)) return null
    if (previousAccumulatedMs == 0L) return null
    val seconds = (abs(previousAccumulatedMs).toDouble() / MILLIS_PER_SECOND).roundToInt().coerceAtLeast(1)
    return if (previousAccumulatedMs < 0L) -seconds else seconds
}

@Composable
fun PlayerSeekAccumulationHud(
    visible: Boolean,
    accumulatedMs: Long,
    modifier: Modifier = Modifier,
) {
    GestureStatusHud(
        visible = visible,
        text = formatSeekAccumulation(accumulatedMs),
        announce = false,
        modifier = modifier,
    )
}

@Composable
fun PlayerTemporarySpeedHud(
    visible: Boolean,
    speed: Float,
    modifier: Modifier = Modifier,
) {
    SpeedHudPill(
        visible = visible,
        text = formatSpeedMultiplier(speed),
        announce = true,
        modifier = modifier,
    )
}

@Composable
fun PlayerLockedSpeedPill(
    speed: Float?,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (speed == null) return
    AppHudPill(
        text = formatSpeedMultiplier(speed),
        hint = stringResource(R.string.player_locked_speed_pill_hint),
        onClick = onRelease,
        modifier = modifier,
    )
}

internal data class PlayerGestureFeedbackState(
    val guideVisible: Boolean,
    val guideFirstTime: Boolean,
    val lockInProgress: Boolean,
)

/**
 * 手势反馈顶部固定锚点栈：槽 1 为 24dp 提示行（倍速引导与「继续下划」互斥共用），
 * 槽 2 为固定 48dp 高：倍速胶囊槽居中，锁定圆环槽固定在胶囊右侧 8dp 处。
 * 两个槽的尺寸恒定，元素只做透明度进出，任何显隐与数值变化都不会推动其他元素。
 */
@Composable
internal fun PlayerGestureFeedbackStack(
    state: PlayerGestureFeedbackState,
    modifier: Modifier = Modifier,
    speedCapsule: @Composable () -> Unit,
    lockRing: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        PlayerSpeedGuideOverlay(
            visible = state.guideVisible,
            firstTime = state.guideFirstTime,
            lockInProgress = state.lockInProgress,
        )
        Box(
            modifier = Modifier.height(AppComponentTokens.TouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            speedCapsule()
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(
                        x = SpeedCapsuleSlotWidth + AppSpacing.controlGap -
                            AppComponentTokens.TouchTarget / 2,
                    ),
            ) {
                lockRing()
            }
        }
    }
}

@Composable
private fun SpeedHudPill(
    visible: Boolean,
    text: String,
    announce: Boolean,
    modifier: Modifier = Modifier,
) {
    val semanticsModifier = if (announce) {
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    Box(
        modifier = modifier
            .width(SpeedCapsuleSlotWidth)
            .height(AppComponentTokens.TouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = Motion.Enter.spec),
            exit = fadeOut(animationSpec = Motion.Exit.spec),
        ) {
            Surface(
                color = MediaOverlayTokens.scrimStrong,
                shape = AppRadii.pill,
                modifier = semanticsModifier,
            ) {
                Text(
                    text = text,
                    style = AppTextStyles.label.tabular(),
                    color = MediaOverlayTokens.OverlayTextPrimary,
                    modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
                )
            }
        }
    }
}

@Composable
private fun GestureStatusHud(
    visible: Boolean,
    text: String,
    announce: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
    val semanticsModifier = if (announce) {
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.offset(y = (-AppSize.PlayerHudVerticalOffset)),
            enter = fadeIn(animationSpec = Motion.Enter.spec) +
                slideInVertically(animationSpec = HudEnterSlideSpec) { enterOffsetPx },
            exit = fadeOut(animationSpec = Motion.Exit.spec) +
                slideOutVertically(animationSpec = HudExitSlideSpec) { exitOffsetPx },
        ) {
            Surface(
                color = MediaOverlayTokens.scrimStrong,
                shape = AppRadii.pill,
                modifier = semanticsModifier,
            ) {
                Text(
                    text = text,
                    style = AppTextStyles.label.tabular(),
                    color = MediaOverlayTokens.OverlayTextPrimary,
                    modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
                )
            }
        }
    }
}
