/*
[INPUT]: 依赖 Compose foundation（background、border、BorderStroke、interaction.MutableInteractionSource、collectIsPressedAsState、selection.selectable、layout.Box/size）、animation.core.animateFloatAsState、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/graphicsLayer、semantics.Role/contentDescription/semantics）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、Motion、appDesignPalette、rememberAppFocusIndication）与同包（LocalAppHaptics、HapticTier）
[OUTPUT]: 导出 AppRadio(selected, onClick, modifier, enabled, contentDescription) 自绘单选圆点（图形 20dp radiusPill、热区 48dp、选中 accent 填充 + onAccent 圆点、未选 1dp borderControl、Role.RadioButton、SELECT 触觉）与 internal 纯规则 resolveAppRadioFillColor、resolveAppRadioBorderColor、resolveAppRadioDotColor
[POS]: ui/components 的新设计单选圆点唯一实现。不使用 M3 RadioButton 外观，selectable 暴露选中语义，按压 0.98、焦点环圆形半径 24dp、共享按压覆盖层只铺在 20dp 圆形图形盒内并与控件同界、无 ripple 不投影。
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPressIndication
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication

private const val PRESSED_SCALE: Float = 0.98f

internal fun resolveAppRadioFillColor(
    palette: AppDesignPalette,
    selected: Boolean,
    enabled: Boolean,
): Color? = when {
    !selected -> null
    enabled -> palette.accent
    else -> palette.surfaceSunken
}

internal fun resolveAppRadioBorderColor(
    palette: AppDesignPalette,
    selected: Boolean,
    enabled: Boolean,
): Color? = when {
    selected && enabled -> null
    enabled -> palette.borderControl
    else -> palette.borderHairline
}

internal fun resolveAppRadioDotColor(
    palette: AppDesignPalette,
    enabled: Boolean,
): Color = if (enabled) palette.onAccent else palette.textTertiary

private data class AppRadioVisualColors(
    val fill: Color?,
    val border: Color?,
    val dot: Color,
)

@Composable
private fun AppRadioVisual(
    selected: Boolean,
    colors: AppRadioVisualColors,
    interactionSource: MutableInteractionSource,
    pressIndication: AppPressIndication,
) {
    Box(
        modifier = Modifier
            .size(AppIconSize.control)
            .clip(AppRadii.pill)
            .indication(
                interactionSource = interactionSource,
                indication = pressIndication,
            )
            .then(
                if (colors.fill != null) {
                    Modifier.background(colors.fill, AppRadii.pill)
                } else {
                    Modifier
                },
            )
            .then(
                if (colors.border != null) {
                    Modifier.border(
                        BorderStroke(AppComponentTokens.HairlineWidth, colors.border),
                        AppRadii.pill,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(AppComponentTokens.StatusDotSize)
                    .clip(AppRadii.pill)
                    .background(colors.dot, AppRadii.pill),
            )
        }
    }
}

@Composable
fun AppRadio(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appRadioPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppComponentTokens.IconButtonCornerRadius,
        drawPressOverlay = false,
    )
    val pressIndication = rememberAppPressIndication(cornerRadius = AppComponentTokens.IconButtonCornerRadius)
    Box(
        modifier = modifier
            .size(AppComponentTokens.TouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = focusIndication,
                onClick = {
                    haptics.perform(HapticTier.SELECT)
                    onClick()
                },
            )
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AppRadioVisual(
            selected = selected,
            colors = AppRadioVisualColors(
                fill = resolveAppRadioFillColor(palette, selected, enabled),
                border = resolveAppRadioBorderColor(palette, selected, enabled),
                dot = resolveAppRadioDotColor(palette, enabled),
            ),
            interactionSource = interactionSource,
            pressIndication = pressIndication,
        )
    }
}
