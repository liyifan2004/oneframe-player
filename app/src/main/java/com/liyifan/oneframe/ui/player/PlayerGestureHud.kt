/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility、fadeIn、fadeOut）、foundation.layout（Arrangement、Box、Column、fillMaxWidth、height、padding）、Material3（Surface、Text）、runtime（Composable）、ui（Alignment、Modifier、platform.testTag、semantics.LiveRegionMode/liveRegion/semantics）与 ui.platform、ui.components.AppHudPill、ui.player.gesture.PlayerGestureUiState、R.string.player_locked_speed_pill_hint、ui.theme（AppComponentTokens、AppRadii、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette、tabular）、java.util.Locale 与 kotlin.math（abs、roundToInt、roundToLong）
[OUTPUT]: 导出 PlayerSeekAccumulationHud(visible, accumulatedMs, modifier)（「−3s」/「+7s」，负号 U+2212，等宽数字，不声明 liveRegion）、PlayerTemporarySpeedHud(visible, speed, modifier)（「2.0×」一位小数等宽数字，保留 polite liveRegion）、PlayerLockedSpeedPill(speed, onRelease, modifier)（基于 W0 AppHudPill 的常驻胶囊，点击取消锁定倍速，提示文案取资源）、PlayerGestureProgressBubble（TemporarySpeed/SeekAccumulation）、PLAYER_GESTURE_BUBBLE_TAG、PlayerGestureFeedbackState 与 PlayerGestureFeedbackStack(state, modifier, lockRing)（顶部固定锚点栈：24dp 槽 1 提示行 + 8dp 间距 + 48dp 槽 2，锁定圆环槽居中，尺寸恒定）、internal formatSeekAccumulation / formatSpeedMultiplier 与 internal resolveSeekEndAnnouncementSeconds（手势离开位移相位时返回带符号秒数，供结束时单次播报）；两个手势气泡统一携带 PLAYER_GESTURE_BUBBLE_TAG 供定位测量
[POS]: ui/player 的区域 + 序列手势 HUD 纯展示组件，无播放器依赖、无业务状态。手势倍速与累计位移以进度条气泡承载（由 PlayerUnifiedSeekBar 定位到当前进度位置）；临时倍速气泡与位移累计气泡各只保留一个主题强调色实心胶囊（背景取 appDesignPalette.accent、文字取 appDesignPalette.onAccent，圆角 AppRadii.pill），位移累计气泡仅视觉合并语义不逐 tick 播报，临时倍速气泡保留 polite liveRegion；下划锁定圆环由 PlayerGestureFeedbackStack 收纳于顶部固定锚点栈槽 2，元素只做透明度进出，任何显隐都不推动其他元素；锁定倍速胶囊直接复用 AppHudPill 的触觉热区、提示气泡与语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppHudPill
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MILLIS_PER_SECOND: Long = 1_000L
private const val MINUS_SIGN: String = "\u2212"
private const val PLUS_SIGN: String = "+"
private const val SPEED_FORMAT_PATTERN: String = "%.1f\u00D7"

/** 手势进度条气泡测试标签：倍速气泡与位移累计气泡共用，供 Robolectric 测距与像素扫描定位。 */
internal const val PLAYER_GESTURE_BUBBLE_TAG: String = "player_gesture_bubble"

/** 手势进度条气泡内容：倍速气泡展示一位小数倍率，位移累计气泡展示带符号秒数。 */
sealed interface PlayerGestureProgressBubble {
    data class TemporarySpeed(val speed: Float) : PlayerGestureProgressBubble
    data class SeekAccumulation(val accumulatedMs: Long) : PlayerGestureProgressBubble
}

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
    GestureStatusHud(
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
 * 槽 2 为固定 48dp 高的锁定圆环槽并水平居中。两个槽尺寸恒定，元素只做透明度进出，
 * 任何显隐与数值变化都不会推动其他元素。
 */
@Composable
internal fun PlayerGestureFeedbackStack(
    state: PlayerGestureFeedbackState,
    modifier: Modifier = Modifier,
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
            lockRing()
        }
    }
}

/**
 * 手势进度条气泡唯一实现：主题强调色实心胶囊 + onAccent 等宽标签文字，只做淡入淡出；
 * 不声明倍速气泡以外的播报（位移累计由结束时单次播报），并暴露 PLAYER_GESTURE_BUBBLE_TAG。
 */
@Composable
private fun GestureStatusHud(
    visible: Boolean,
    text: String,
    announce: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val semanticsModifier = if (announce) {
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = Motion.Enter.spec),
        exit = fadeOut(animationSpec = Motion.Exit.spec),
    ) {
        Surface(
            color = palette.accent,
            contentColor = palette.onAccent,
            shape = AppRadii.pill,
            modifier = Modifier.testTag(PLAYER_GESTURE_BUBBLE_TAG).then(semanticsModifier),
        ) {
            Text(
                text = text,
                style = AppTextStyles.label.tabular(),
                color = palette.onAccent,
                modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s4),
            )
        }
    }
}
