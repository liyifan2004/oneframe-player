/*
[INPUT]: 依赖 Compose foundation（BorderStroke、background、border、interaction.MutableInteractionSource、collectIsPressedAsState、selection.toggleable、layout.Box/offset/size）、animation.core.animateFloatAsState、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/lerp/graphicsLayer、platform.LocalDensity、semantics.Role/contentDescription/semantics、unit.IntOffset）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、Motion、appDesignPalette、rememberAppFocusIndication）与同包（LocalAppHaptics、HapticTier）
[OUTPUT]: 导出 AppSwitch(checked, onCheckedChange, modifier, enabled, contentDescription) 自绘布尔开关（轨道 40×24dp radiusPill、滑块 20dp、热区 48dp、开 accent 轨 + surface 滑块、关 surfaceSunken 轨 + 1dp borderControl、禁用 textTertiary、SELECT 触觉）与 internal 纯规则 resolveAppSwitchTrackColor、resolveAppSwitchThumbColor、resolveAppSwitchTrackBorderColor
[POS]: ui/components 的新设计开关唯一实现。不使用 M3 Switch 外观，动画经 Motion.micro 弹簧驱动滑块位移与轨道混色；焦点环圆角取 SwitchFocusCornerRadius 24dp，按压覆盖层经 rememberAppPressIndication 只铺在 40×24dp 轨道内并与控件同界，无 ripple、不投影。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPressIndication
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication
import kotlin.math.roundToInt

private const val PRESSED_SCALE: Float = 0.98f

private val TrackWidth: Dp = AppIconSize.s40
private val TrackHeight: Dp = AppIconSize.nav
private val ThumbSize: Dp = AppIconSize.control
private val ThumbInset: Dp = AppComponentTokens.BadgeContentGap
private val ThumbTravel: Dp = TrackWidth - ThumbSize - ThumbInset * 2f

private data class AppSwitchVisual(
    val trackColor: Color,
    val thumbColor: Color,
    val borderColor: Color?,
)

internal fun resolveAppSwitchTrackColor(
    palette: AppDesignPalette,
    checked: Boolean,
    enabled: Boolean,
): Color = when {
    !enabled -> palette.surfaceSunken
    checked -> palette.accent
    else -> palette.surfaceSunken
}

internal fun resolveAppSwitchThumbColor(
    palette: AppDesignPalette,
    enabled: Boolean,
): Color = if (enabled) palette.surface else palette.textTertiary

internal fun resolveAppSwitchTrackBorderColor(
    palette: AppDesignPalette,
    checked: Boolean,
    enabled: Boolean,
): Color? = if (checked) {
    null
} else if (enabled) {
    palette.borderControl
} else {
    palette.borderHairline
}

private fun resolveAppSwitchVisual(
    palette: AppDesignPalette,
    checked: Boolean,
    enabled: Boolean,
    fraction: Float,
): AppSwitchVisual = AppSwitchVisual(
    trackColor = lerp(
        palette.surfaceSunken,
        resolveAppSwitchTrackColor(palette, checked = true, enabled = enabled),
        fraction,
    ),
    thumbColor = resolveAppSwitchThumbColor(palette, enabled),
    borderColor = resolveAppSwitchTrackBorderColor(palette, checked, enabled),
)

@Composable
private fun AppSwitchTrack(
    fraction: Float,
    visual: AppSwitchVisual,
    travelPx: Float,
    interactionSource: MutableInteractionSource,
    pressIndication: AppPressIndication,
) {
    Box(
        modifier = Modifier
            .size(width = TrackWidth, height = TrackHeight)
            .clip(AppRadii.pill)
            .indication(
                interactionSource = interactionSource,
                indication = pressIndication,
            )
            .background(visual.trackColor, AppRadii.pill)
            .then(
                if (visual.borderColor != null) {
                    Modifier.border(
                        BorderStroke(AppComponentTokens.HairlineWidth, visual.borderColor),
                        AppRadii.pill,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    IntOffset(
                        x = ThumbInset.roundToPx() + (fraction * travelPx).roundToInt(),
                        y = 0,
                    )
                }
                .size(ThumbSize)
                .clip(AppRadii.pill)
                .background(visual.thumbColor, AppRadii.pill),
        )
    }
}

@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = Motion.micro,
        label = "appSwitchFraction",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appSwitchPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppComponentTokens.SwitchFocusCornerRadius,
        drawPressOverlay = false,
    )
    val pressIndication = rememberAppPressIndication(cornerRadius = AppComponentTokens.SwitchFocusCornerRadius)
    val visual = resolveAppSwitchVisual(palette, checked, enabled, fraction)
    val travelPx = with(LocalDensity.current) { ThumbTravel.toPx() }
    Box(
        modifier = modifier
            .size(AppComponentTokens.TouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = focusIndication,
                onValueChange = {
                    haptics.perform(HapticTier.SELECT)
                    onCheckedChange(it)
                },
            )
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AppSwitchTrack(
            fraction = fraction,
            visual = visual,
            travelPx = travelPx,
            interactionSource = interactionSource,
            pressIndication = pressIndication,
        )
    }
}
