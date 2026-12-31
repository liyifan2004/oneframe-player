/*
[INPUT]: 依赖 Compose foundation（BorderStroke、clickable、interaction.MutableInteractionSource、interaction.collectIsPressedAsState、layout、shape.RoundedCornerShape）、animation.core（animateFloatAsState）、graphics.graphicsLayer、Material3（Icon、Surface、Text）、runtime（Composable、getValue、remember）、ui.res.stringResource 与 R.string.components_processing；依赖 ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette、rememberAppFocusIndication）与同包 InputDeviceFocus.interactivePointerIcon、LocalAppHaptics、HapticTier、AppSpinner/AppSpinnerDefaults、TouchTargetLayout
[OUTPUT]: 导出 AppButtonHeight（44dp 视觉高）、AppPrimaryButton（accent 底 + onAccent 字 + radiusControl 12dp、48dp 触控热区包围 44dp 视觉、加载态、前置图标与「正在处理」无障碍播报、触觉 PRIMARY）与 AppSecondaryButton（surface 底 + 1dp borderControl + textPrimary + radiusControl 12dp、48dp 触控热区包围 44dp 视觉、按下 0.98、触觉 TAP、destructive 危险语义变体）
[POS]: ui/components 的按钮统一组件。首页空态与主卡片、导入确认、目录空态、播放器弹层与播完/错误弹层共用；外层 TouchTargetLayout 承载 clickable 语义与不小于 48dp 的触控热区，内层非点击 Material3 Surface 保持 44dp 视觉高并随内容与大字号撑高；禁用态为 surfaceSunken 底 + textTertiary 字；共享 AppFocusIndication（drawPressOverlay = false）只绘制焦点环且不叠加 Material3 ripple，按压覆盖层经 rememberAppPressIndication 只铺在视觉按钮盒内并与控件同形同界，按下经 Motion.micro 缩放至 0.98；点击时经 LocalAppHaptics 触发对应触觉档位。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication

/** 按钮基准高度：48dp 触控基线减 4dp = 44dp。 */
internal val AppButtonHeight: Dp = AppComponentTokens.ButtonHeight - AppSpacing.tightGap

private const val PRESS_SCALE = 0.98f

@Composable
private fun rememberButtonPressScale(
    interactionSource: MutableInteractionSource,
    active: Boolean,
): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "button-press",
    )
    return scale
}

@Composable
private fun ButtonRowContent(
    text: String,
    contentColor: Color,
    leadingIcon: ImageVector?,
    loading: Boolean,
) {
    Row(
        modifier = Modifier.padding(horizontal = Spacing.s20, vertical = Spacing.s8),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            AppSpinner(
                size = AppSpinnerDefaults.SmallSize,
                strokeWidth = AppSpinnerDefaults.SmallStroke,
                color = contentColor,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Spacer(Modifier.width(AppSpacing.inlineGap))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(AppIconSize.inline),
            )
            Spacer(Modifier.width(AppSpacing.inlineGap))
        }
        Text(text = text, style = AppTextStyles.label, color = contentColor)
    }
}

private fun Modifier.buttonPressScale(scale: Float): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
}

@Composable
fun AppPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    height: Dp = AppButtonHeight,
) {
    val palette = appDesignPalette
    val active = enabled && !loading
    val emphasized = enabled || loading
    val processingDescription = stringResource(R.string.components_processing)
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberButtonPressScale(interactionSource, active)
    val focusIndication = rememberAppFocusIndication(cornerRadius = AppRadii.control, drawPressOverlay = false)
    val pressIndication = rememberAppPressIndication(cornerRadius = AppRadii.control)
    val haptics = LocalAppHaptics.current
    val handleClick = {
        haptics.perform(HapticTier.PRIMARY)
        onClick()
    }
    TouchTargetLayout(
        modifier = modifier
            .buttonPressScale(scale)
            .interactivePointerIcon()
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = active,
                role = Role.Button,
                onClick = handleClick,
            )
            .semantics {
                role = Role.Button
                if (loading) {
                    stateDescription = processingDescription
                    liveRegion = LiveRegionMode.Polite
                }
            },
    ) {
        Surface(
            modifier = Modifier
                .indication(
                    interactionSource = interactionSource,
                    indication = pressIndication,
                )
                .heightIn(min = height),
            shape = RoundedCornerShape(AppRadii.control),
            color = if (emphasized) palette.accent else palette.surfaceSunken,
            contentColor = if (emphasized) palette.onAccent else palette.textTertiary,
            tonalElevation = AppComponentTokens.NoElevation,
            shadowElevation = AppComponentTokens.NoElevation,
        ) {
            ButtonRowContent(
                text = text,
                contentColor = if (emphasized) palette.onAccent else palette.textTertiary,
                leadingIcon = leadingIcon,
                loading = loading,
            )
        }
    }
}

@Composable
fun AppSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    height: Dp = AppButtonHeight,
    destructive: Boolean = false,
) {
    val palette = appDesignPalette
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberButtonPressScale(interactionSource, enabled)
    val focusIndication = rememberAppFocusIndication(cornerRadius = AppRadii.control, drawPressOverlay = false)
    val pressIndication = rememberAppPressIndication(cornerRadius = AppRadii.control)
    val haptics = LocalAppHaptics.current
    val contentColor = when {
        !enabled -> palette.textTertiary
        destructive -> palette.danger
        else -> palette.textPrimary
    }
    val borderColor = when {
        !enabled -> palette.borderHairline
        destructive -> palette.danger
        else -> palette.borderControl
    }
    val handleClick = {
        haptics.perform(HapticTier.TAP)
        onClick()
    }
    TouchTargetLayout(
        modifier = modifier
            .buttonPressScale(scale)
            .interactivePointerIcon()
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = enabled,
                role = Role.Button,
                onClick = handleClick,
            )
            .semantics { role = Role.Button },
    ) {
        Surface(
            modifier = Modifier
                .indication(
                    interactionSource = interactionSource,
                    indication = pressIndication,
                )
                .heightIn(min = height),
            shape = AppShapeControl,
            color = if (enabled) palette.surface else palette.surfaceSunken,
            contentColor = contentColor,
            border = BorderStroke(AppComponentTokens.HairlineWidth, borderColor),
            tonalElevation = AppComponentTokens.NoElevation,
            shadowElevation = AppComponentTokens.NoElevation,
        ) {
            ButtonRowContent(
                text = text,
                contentColor = contentColor,
                leadingIcon = leadingIcon,
                loading = false,
            )
        }
    }
}
