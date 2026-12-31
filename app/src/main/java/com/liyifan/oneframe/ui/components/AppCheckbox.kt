/*
[INPUT]: 依赖 Compose foundation（background、border、BorderStroke、interaction.MutableInteractionSource、collectIsPressedAsState、selection.triStateToggleable、layout.Box/size）、animation.core.animateFloatAsState、Material3.Icon、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/Shape/graphicsLayer、semantics.Role/contentDescription/semantics、state.ToggleableState）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、Motion、appDesignPalette、rememberAppFocusIndication）与同包（LocalAppHaptics、HapticTier）
[OUTPUT]: 导出 AppCheckboxOptions(enabled, indeterminate, contentDescription) 与 AppCheckbox(checked, onCheckedChange, modifier, options) 自绘复选框（图形 20dp radiusSmall 8dp、热区 48dp、选中 accent 填充 + onAccent Check 20dp、未选 1dp textTertiary 描边（对 surface ≥3:1）、三态、SELECT 触觉）与 internal 纯规则 resolveAppCheckboxFillColor、resolveAppCheckboxBorderColor、resolveAppCheckboxMarkColor
[POS]: ui/components 的新设计复选框唯一实现。使用 triStateToggleable 暴露 ToggleableState 语义（On/Off/Indeterminate）与 Role.Checkbox，不使用 M3 Checkbox 外观，按压 0.98、焦点环 radiusSmall、共享按压覆盖层只铺在 20dp 图形盒内并与图形同界、无 ripple 不投影。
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
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppPressIndication
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication

private const val PRESSED_SCALE: Float = 0.98f

private val CheckboxShape: Shape = RoundedCornerShape(AppRadii.small)

data class AppCheckboxOptions(
    val enabled: Boolean = true,
    val indeterminate: Boolean = false,
    val contentDescription: String? = null,
)

private data class AppCheckboxColors(
    val fill: Color?,
    val border: Color?,
    val mark: Color,
)

internal fun resolveAppCheckboxFillColor(
    palette: AppDesignPalette,
    checked: Boolean,
    indeterminate: Boolean,
    enabled: Boolean,
): Color? = when {
    !checked && !indeterminate -> null
    enabled -> palette.accent
    else -> palette.surfaceSunken
}

internal fun resolveAppCheckboxBorderColor(
    palette: AppDesignPalette,
    checked: Boolean,
    indeterminate: Boolean,
    enabled: Boolean,
): Color? = when {
    checked || indeterminate -> null
    enabled -> palette.textTertiary
    else -> palette.borderHairline
}

internal fun resolveAppCheckboxMarkColor(
    palette: AppDesignPalette,
    enabled: Boolean,
): Color = if (enabled) palette.onAccent else palette.textTertiary

@Composable
private fun AppCheckboxBox(
    checked: Boolean,
    indeterminate: Boolean,
    colors: AppCheckboxColors,
    interactionSource: MutableInteractionSource,
    pressIndication: AppPressIndication,
) {
    Box(
        modifier = Modifier
            .size(AppIconSize.control)
            .clip(CheckboxShape)
            .indication(
                interactionSource = interactionSource,
                indication = pressIndication,
            )
            .then(
                if (colors.fill != null) {
                    Modifier.background(colors.fill, CheckboxShape)
                } else {
                    Modifier
                },
            )
            .then(
                if (colors.border != null) {
                    Modifier.border(
                        BorderStroke(AppComponentTokens.HairlineWidth, colors.border),
                        CheckboxShape,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (indeterminate) {
            Box(
                modifier = Modifier
                    .size(
                        width = AppIconSize.s12 - AppComponentTokens.BadgeContentGap,
                        height = AppComponentTokens.SelectionBorderWidth,
                    )
                    .clip(AppRadii.pill)
                    .background(colors.mark, AppRadii.pill),
            )
        } else if (checked) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = colors.mark,
                modifier = Modifier.size(AppIconSize.control),
            )
        }
    }
}

@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    options: AppCheckboxOptions = AppCheckboxOptions(),
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val state = when {
        options.indeterminate -> ToggleableState.Indeterminate
        checked -> ToggleableState.On
        else -> ToggleableState.Off
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && options.enabled) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appCheckboxPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.small,
        drawPressOverlay = false,
    )
    val pressIndication = rememberAppPressIndication(cornerRadius = AppRadii.small)
    val colors = AppCheckboxColors(
        fill = resolveAppCheckboxFillColor(palette, checked, options.indeterminate, options.enabled),
        border = resolveAppCheckboxBorderColor(palette, checked, options.indeterminate, options.enabled),
        mark = resolveAppCheckboxMarkColor(palette, options.enabled),
    )
    Box(
        modifier = modifier
            .size(AppComponentTokens.TouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .triStateToggleable(
                state = state,
                onClick = {
                    haptics.perform(HapticTier.SELECT)
                    onCheckedChange(state != ToggleableState.On)
                },
                enabled = options.enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = focusIndication,
            )
            .semantics {
                if (options.contentDescription != null) {
                    this.contentDescription = options.contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AppCheckboxBox(
            checked = checked,
            indeterminate = options.indeterminate,
            colors = colors,
            interactionSource = interactionSource,
            pressIndication = pressIndication,
        )
    }
}
