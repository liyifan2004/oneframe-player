/*
[INPUT]: 依赖 android.content.Context、android.provider.Settings、Compose animation（AnimatedVisibility、fadeIn、fadeOut、animate.core.Animatable）、foundation（background、layout.Box/Row/heightIn/padding/size）、Material3（Icon、Text）、runtime（Composable、LaunchedEffect、SideEffect、getValue、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、graphics.graphicsLayer、platform.LocalContext、platform.LocalDensity、res.stringResource、semantics.LiveRegionMode/liveRegion/semantics、unit.Dp）、ui.theme（AppIconSize、AppIcons、AppRadii、AppTextStyles、MediaOverlayTokens、Motion、Spacing、tabular）、R.string.player_speed_guide_text、R.string.player_speed_lock_ring_continue_hint、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerSpeedGuideOverlay(visible, firstTime, modifier, lockInProgress) 顶部固定栈槽 1 的 24dp 提示胶囊：正常显示倍速引导文案（左右与向下箭头 4dp 微动画最多 3 个来回后停在静止位，系统动画时长缩放为 0 时不播放微动画），lockInProgress 为真时同一元素内文案切为「继续下划」且不显示引导（两者互斥）；visible 由 false 变 true 时开始计时，firstTime 3 秒、否则 2 秒后淡出，仅按透明度以 Motion.Enter/Exit 进出、槽位高度恒定；另导出 internal shouldAnimateSpeedGuideArrows(context)
[POS]: ui/player 的区域 + 序列手势引导展示组件，纯状态入参、无播放器依赖、不拦截触摸。由 PlayerGestureFeedbackStack 的槽 1 承载，固定锚点与槽高由栈负责；胶囊底色与文字沿用 MediaOverlayTokens.scrimStrong 与 OverlayTextPrimary，箭头图标取自 AppIcons 线性图标集。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.delay

internal const val SPEED_GUIDE_FIRST_TIME_MS: Long = 3_000L
internal const val SPEED_GUIDE_REPEAT_MS: Long = 2_000L

/** 槽 1 固定高度 24dp：倍速引导与「继续下划」共用同一行槽位。 */
internal val SpeedHintSlotHeight: Dp = AppIconSize.s24

private const val ARROW_LOOP_PAUSE_MS: Long = 420L
private const val ARROW_LOOP_CYCLES: Int = 3
private const val ARROW_LOOP_TARGET: Float = 1f
private const val ARROW_LOOP_REST: Float = 0f
private const val DOWN_ARROW_ROTATION_DEGREES: Float = 90f
private const val DEFAULT_ANIMATOR_DURATION_SCALE: Float = 1f
private const val DISABLED_ANIMATOR_DURATION_SCALE: Float = 0f

/** 系统关闭动画（动画时长缩放为 0）时不播放箭头微动画；读取失败按允许动画处理。 */
internal fun shouldAnimateSpeedGuideArrows(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        DEFAULT_ANIMATOR_DURATION_SCALE,
    )
}.getOrDefault(DEFAULT_ANIMATOR_DURATION_SCALE) > DISABLED_ANIMATOR_DURATION_SCALE

@Composable
fun PlayerSpeedGuideOverlay(
    visible: Boolean,
    firstTime: Boolean,
    modifier: Modifier = Modifier,
    lockInProgress: Boolean = false,
) {
    var timedOut by remember(visible, firstTime) { mutableStateOf(false) }
    LaunchedEffect(visible, firstTime) {
        if (!visible) return@LaunchedEffect
        delay(if (firstTime) SPEED_GUIDE_FIRST_TIME_MS else SPEED_GUIDE_REPEAT_MS)
        timedOut = true
    }
    val guideShown = visible && !timedOut
    val shown = lockInProgress || guideShown
    // 单一胶囊元素承载引导与「继续下划」：退出淡出期间保留最后一帧文案，避免闪回另一条提示。
    var lastContinue by remember { mutableStateOf(lockInProgress) }
    SideEffect {
        if (shown) lastContinue = lockInProgress
    }
    val continueContent = if (shown) lockInProgress else lastContinue
    Box(
        modifier = modifier.heightIn(min = SpeedHintSlotHeight),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(animationSpec = Motion.Enter.spec),
            exit = fadeOut(animationSpec = Motion.Exit.spec),
        ) {
            SpeedHintPill(continueContent = continueContent)
        }
    }
}

@Composable
private fun rememberArrowShift(): Float {
    val context = LocalContext.current
    val animateArrows = remember(context) { shouldAnimateSpeedGuideArrows(context) }
    val arrowShift = remember { Animatable(ARROW_LOOP_REST) }
    LaunchedEffect(animateArrows) {
        if (!animateArrows) {
            arrowShift.snapTo(ARROW_LOOP_REST)
            return@LaunchedEffect
        }
        repeat(ARROW_LOOP_CYCLES) {
            arrowShift.animateTo(ARROW_LOOP_TARGET, Motion.micro)
            arrowShift.animateTo(ARROW_LOOP_REST, Motion.micro)
            delay(ARROW_LOOP_PAUSE_MS)
        }
    }
    return arrowShift.value
}

@Composable
private fun SpeedHintPill(continueContent: Boolean) {
    Row(
        modifier = Modifier
            .background(MediaOverlayTokens.scrimStrong, AppRadii.pill)
            .padding(horizontal = Spacing.s12, vertical = Spacing.s4)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (continueContent) {
            Text(
                text = stringResource(R.string.player_speed_lock_ring_continue_hint),
                style = AppTextStyles.micro.tabular(),
                color = MediaOverlayTokens.OverlayTextPrimary,
            )
        } else {
            SpeedGuideRow()
        }
    }
}

@Composable
private fun SpeedGuideRow() {
    val density = LocalDensity.current
    val arrowTravelPx = remember(density) { with(density) { Motion.Exit.offsetY.toPx() } }
    val arrowShift = rememberArrowShift()
    Icon(
        imageVector = AppIcons.ArrowBack,
        contentDescription = null,
        tint = MediaOverlayTokens.OverlayTextPrimary,
        modifier = Modifier
            .size(AppIconSize.inline)
            .graphicsLayer {
                translationX = -arrowShift * arrowTravelPx
            },
    )
    Text(
        text = stringResource(R.string.player_speed_guide_text),
        style = AppTextStyles.micro.tabular(),
        color = MediaOverlayTokens.OverlayTextPrimary,
    )
    Icon(
        imageVector = AppIcons.ArrowForward,
        contentDescription = null,
        tint = MediaOverlayTokens.OverlayTextPrimary,
        modifier = Modifier
            .size(AppIconSize.inline)
            .graphicsLayer {
                translationX = arrowShift * arrowTravelPx
            },
    )
    Icon(
        imageVector = AppIcons.ArrowForward,
        contentDescription = null,
        tint = MediaOverlayTokens.OverlayTextPrimary,
        modifier = Modifier
            .size(AppIconSize.inline)
            .graphicsLayer {
                rotationZ = DOWN_ARROW_ROTATION_DEGREES
                translationY = arrowShift * arrowTravelPx
            },
    )
}
