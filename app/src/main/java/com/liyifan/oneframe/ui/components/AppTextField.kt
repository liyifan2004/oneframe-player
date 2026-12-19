/*
[INPUT]: 依赖 Compose foundation（BasicTextField、background、border、BorderStroke、interaction.MutableInteractionSource、collectIsFocusedAsState、layout.Arrangement/Box/Column/Row/heightIn/padding/size/fillMaxWidth）、foundation.text（KeyboardActions、KeyboardOptions）、Material3（Icon、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/Shape/SolidColor、graphics.vector.ImageVector、semantics.contentDescription/error/semantics、text.style.TextOverflow）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出 AppTextFieldOptions(label, placeholder, errorMessage, enabled, singleLine, leadingIcon, trailingContent, keyboardOptions, keyboardActions)、AppTextField(value, onValueChange, modifier, options) 非 M3 输入框与 internal 纯规则 AppTextFieldState、resolveAppTextFieldVisualState、resolveAppTextFieldBorderColor、resolveAppTextFieldBorderWidth、resolveAppTextFieldContainerColor、resolveAppTextFieldTextColor
[POS]: ui/components 的新设计单行/多行输入框唯一实现。surface 底 + 1dp borderControl + radiusControl、聚焦 2dp focusRing、错误 1dp danger 与 caption danger 说明、禁用 surfaceSunken + textTertiary；输入文字 body 15/400 textPrimary，占位 caption，前导图标 20dp，48dp 最小高度，无 M3 OutlinedTextField 外观。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private val FieldShape: Shape = RoundedCornerShape(AppRadii.control)

internal enum class AppTextFieldState {
    Disabled,
    Error,
    Focused,
    Default,
}

data class AppTextFieldOptions(
    val label: String? = null,
    val placeholder: String? = null,
    val errorMessage: String? = null,
    val enabled: Boolean = true,
    val singleLine: Boolean = true,
    val leadingIcon: ImageVector? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    val keyboardActions: KeyboardActions = KeyboardActions.Default,
)

private data class AppTextFieldColors(
    val container: Color,
    val border: Color,
    val borderWidth: Dp,
    val text: Color,
)

internal fun resolveAppTextFieldVisualState(
    focused: Boolean,
    hasError: Boolean,
    enabled: Boolean,
): AppTextFieldState = when {
    !enabled -> AppTextFieldState.Disabled
    hasError -> AppTextFieldState.Error
    focused -> AppTextFieldState.Focused
    else -> AppTextFieldState.Default
}

internal fun resolveAppTextFieldBorderColor(
    palette: AppDesignPalette,
    state: AppTextFieldState,
): Color = when (state) {
    AppTextFieldState.Disabled -> palette.borderHairline
    AppTextFieldState.Error -> palette.danger
    AppTextFieldState.Focused -> palette.focusRing
    AppTextFieldState.Default -> palette.borderControl
}

internal fun resolveAppTextFieldBorderWidth(state: AppTextFieldState): Dp = if (state == AppTextFieldState.Focused) {
    AppComponentTokens.SelectionBorderWidth
} else {
    AppComponentTokens.HairlineWidth
}

internal fun resolveAppTextFieldContainerColor(
    palette: AppDesignPalette,
    state: AppTextFieldState,
): Color = if (state == AppTextFieldState.Disabled) palette.surfaceSunken else palette.surface

internal fun resolveAppTextFieldTextColor(
    palette: AppDesignPalette,
    state: AppTextFieldState,
): Color = if (state == AppTextFieldState.Disabled) palette.textTertiary else palette.textPrimary

private fun resolveAppTextFieldColors(
    palette: AppDesignPalette,
    state: AppTextFieldState,
): AppTextFieldColors = AppTextFieldColors(
    container = resolveAppTextFieldContainerColor(palette, state),
    border = resolveAppTextFieldBorderColor(palette, state),
    borderWidth = resolveAppTextFieldBorderWidth(state),
    text = resolveAppTextFieldTextColor(palette, state),
)

@Composable
private fun AppTextFieldDecoration(
    innerTextField: @Composable () -> Unit,
    options: AppTextFieldOptions,
    colors: AppTextFieldColors,
    hint: String?,
) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget)
            .clip(FieldShape)
            .background(colors.container, FieldShape)
            .border(BorderStroke(colors.borderWidth, colors.border), FieldShape)
            .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (options.leadingIcon != null) {
            Icon(
                imageVector = options.leadingIcon,
                contentDescription = null,
                tint = if (options.enabled) palette.textSecondary else palette.textTertiary,
                modifier = Modifier.size(AppIconSize.control),
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            if (hint != null) {
                Text(
                    text = hint,
                    style = AppTextStyles.caption,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        }
        if (options.trailingContent != null) {
            options.trailingContent()
        }
    }
}

@Composable
private fun AppTextFieldBody(
    value: String,
    onValueChange: (String) -> Unit,
    options: AppTextFieldOptions,
    colors: AppTextFieldColors,
    interactionSource: MutableInteractionSource,
) {
    val palette = appDesignPalette
    val hint = (options.placeholder ?: options.label)?.takeIf { value.isEmpty() && it.isNotBlank() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget),
        enabled = options.enabled,
        textStyle = AppTextStyles.body.copy(color = colors.text),
        keyboardOptions = options.keyboardOptions,
        keyboardActions = options.keyboardActions,
        singleLine = options.singleLine,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(palette.focusRing),
        decorationBox = { innerTextField ->
            AppTextFieldDecoration(
                innerTextField = innerTextField,
                options = options,
                colors = colors,
                hint = hint,
            )
        },
    )
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    options: AppTextFieldOptions = AppTextFieldOptions(),
) {
    val palette = appDesignPalette
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val normalizedError = options.errorMessage?.takeIf { it.isNotBlank() }
    val state = resolveAppTextFieldVisualState(
        focused = focused,
        hasError = normalizedError != null,
        enabled = options.enabled,
    )
    val colors = resolveAppTextFieldColors(palette, state)
    val accessibleLabel = options.label?.takeIf { it.isNotBlank() }
    val accessibilityModifier = if (accessibleLabel != null && value.isEmpty()) {
        Modifier.semantics { contentDescription = accessibleLabel }
    } else {
        Modifier
    }
    val errorModifier = if (normalizedError != null) {
        Modifier.semantics { error(normalizedError) }
    } else {
        Modifier
    }
    Column(modifier = modifier.then(accessibilityModifier).then(errorModifier)) {
        AppTextFieldBody(
            value = value,
            onValueChange = onValueChange,
            options = options,
            colors = colors,
            interactionSource = interactionSource,
        )
        if (normalizedError != null) {
            Text(
                text = normalizedError,
                style = AppTextStyles.caption,
                color = palette.danger,
                modifier = Modifier.padding(top = AppSpacing.tightGap),
            )
        }
    }
}
