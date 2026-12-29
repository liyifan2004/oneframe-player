/*
[INPUT]: 依赖 Compose foundation（BorderStroke、clickable、interaction.MutableInteractionSource、interaction.collectIsPressedAsState）、animation.core.animateFloatAsState、graphics.graphicsLayer、Material3（MaterialTheme、Surface、minimumInteractiveComponentSize）、runtime（Composable、getValue、remember）、ui.Modifier、graphics（Color、RectangleShape、Shape）、semantics（Role.Button、onClick、role、semantics）、unit.Dp；依赖 ui.theme（AppComponentTokens、AppFocusDefaults、Motion、appDesignPalette、rememberAppFocusIndication）与同包 InputDeviceFocus.interactivePointerIcon、LocalAppHaptics、HapticTier
[OUTPUT]: 导出 AppClickableSurface(onClick, modifier, enabled, shape, color, contentColor, border, focusCornerRadius = null, onClickLabel = null, hapticTier = HapticTier.TAP, pressedColor = null, content) 组合函数
[POS]: ui/components 的可点击表面焦点包装。默认 surface 底与 textPrimary 内容色，保留调用方形状/边框/启用态；以非点击 Surface 容器叠加共享 AppFocusIndication（drawPressOverlay = false）经 foundation clickable 统一绘制 2dp focusRing 焦点环（TV/键盘 3dp）且不叠加 Material3 ripple；按下经 Motion.micro 缩放至 0.98 并切换 pressedColor（缺省 surfaceSunken，媒体遮罩调用方传遮罩专用按压色）底作为唯一按压层；点击经 LocalAppHaptics 按 hapticTier（默认 TAP）触发触觉；显式声明 Role.Button 语义，focusCornerRadius 为空时按 shape 经 appFocusCornerRadiusFor 推导；可选 onClickLabel 写入语义 onClick 标签。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

private const val SURFACE_PRESS_SCALE = 0.98f

@Composable
fun AppClickableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = appDesignPalette.surface,
    contentColor: Color = appDesignPalette.textPrimary,
    border: BorderStroke? = null,
    focusCornerRadius: Dp? = null,
    onClickLabel: String? = null,
    hapticTier: HapticTier = HapticTier.TAP,
    pressedColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    val resolvedFocusCornerRadius = focusCornerRadius
        ?: appFocusCornerRadiusFor(shape)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) SURFACE_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "clickable-surface-press",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = resolvedFocusCornerRadius,
        drawPressOverlay = false,
    )
    val haptics = LocalAppHaptics.current
    val performClick = {
        haptics.perform(hapticTier)
        onClick()
    }
    val pressedContainerColor = pressedColor ?: palette.surfaceSunken
    val containerColor = if (pressed && enabled) pressedContainerColor else color
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .interactivePointerIcon()
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = enabled,
                role = Role.Button,
                onClick = performClick,
            )
            .semantics {
                role = Role.Button
                if (enabled && onClickLabel != null) {
                    onClick(label = onClickLabel) {
                        performClick()
                        true
                    }
                }
            },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        tonalElevation = AppComponentTokens.NoElevation,
        shadowElevation = AppComponentTokens.NoElevation,
        content = content,
    )
}
