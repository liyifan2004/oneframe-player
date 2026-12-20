/*
[INPUT]: 依赖 android.content.Context、android.provider.Settings、Compose animation（AnimatedVisibility、fadeIn、fadeOut、slideInVertically、slideOutVertically、animate.core.Animatable、SpringSpec）、foundation（background、layout、shape.RoundedCornerShape）、Material3（Icon、Text）、runtime（Composable、LaunchedEffect、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、graphics.graphicsLayer、platform.LocalContext、platform.LocalDensity、res.stringResource、semantics.LiveRegionMode/liveRegion/semantics）、ui.theme（AppIconSize、AppIcons、AppRadii、AppSize、AppTextStyles、MediaOverlayTokens、Motion、Spacing、tabular）、R.string.player_speed_guide_text、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerSpeedGuideOverlay(visible, firstTime, modifier) 临时倍速引导浮层（画面中部偏上，文案取资源，左右与向下箭头的 4dp 微动画最多 3 个来回后停在静止位，系统动画时长缩放为 0 时不播放微动画；visible 由 false 变 true 时淡入并计时，firstTime 3 秒、否则 2 秒后淡出，visible 变 false 立即触发淡出；进出场用 Motion.spring 淡入 + Y 8dp→0、淡出 + Y 4dp，无 tween 无回弹无放大）与 internal shouldAnimateSpeedGuideArrows(context)
[POS]: ui/player 的区域 + 序列手势引导展示组件，纯状态入参、无播放器依赖、不拦截触摸。由播放页根 Box 叠放，复用 AppSize.PlayerHudVerticalOffset 定位到画面中心上方，箭头图标取自 AppIcons 线性图标集。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.delay

internal const val SPEED_GUIDE_FIRST_TIME_MS: Long = 3_000L
internal const val SPEED_GUIDE_REPEAT_MS: Long = 2_000L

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

private val GuideEnterSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Enter.spec.dampingRatio,
    stiffness = Motion.Enter.spec.stiffness,
)

private val GuideExitSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Exit.spec.dampingRatio,
    stiffness = Motion.Exit.spec.stiffness,
)

@Composable
fun PlayerSpeedGuideOverlay(
    visible: Boolean,
    firstTime: Boolean,
    modifier: Modifier = Modifier,
) {
    var timedOut by remember(visible, firstTime) { mutableStateOf(false) }
    LaunchedEffect(visible, firstTime) {
        if (!visible) return@LaunchedEffect
        delay(if (firstTime) SPEED_GUIDE_FIRST_TIME_MS else SPEED_GUIDE_REPEAT_MS)
        timedOut = true
    }
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible && !timedOut,
            modifier = Modifier.offset(y = (-AppSize.PlayerHudVerticalOffset)),
            enter = fadeIn(animationSpec = Motion.Enter.spec) +
                slideInVertically(animationSpec = GuideEnterSlideSpec) { enterOffsetPx },
            exit = fadeOut(animationSpec = Motion.Exit.spec) +
                slideOutVertically(animationSpec = GuideExitSlideSpec) { exitOffsetPx },
        ) {
            SpeedGuideContent()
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
private fun SpeedGuideContent() {
    val density = LocalDensity.current
    val arrowTravelPx = remember(density) { with(density) { Motion.Exit.offsetY.toPx() } }
    val arrowShift = rememberArrowShift()
    val guideText = stringResource(R.string.player_speed_guide_text)
    Row(
        modifier = Modifier
            .background(MediaOverlayTokens.scrimStrong, RoundedCornerShape(AppRadii.card))
            .padding(horizontal = Spacing.s16, vertical = Spacing.s8)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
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
            text = guideText,
            style = AppTextStyles.label.tabular(),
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
}
