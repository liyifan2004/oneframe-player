/*
[INPUT]: 依赖 Compose foundation（BasicTextField、background、border、BorderStroke、interaction.MutableInteractionSource、collectIsFocusedAsState、layout.Arrangement/Box/Row/fillMaxWidth/heightIn/padding/size）、foundation.text（KeyboardActions、KeyboardOptions）、Material3（Icon、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Shape/SolidColor、text.style.TextOverflow）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppTextStyles、Spacing、appDesignPalette）与同包 AppIconButton
[OUTPUT]: 导出 AppSearchFieldOptions(placeholder, enabled, keyboardOptions, keyboardActions) 与 AppSearchField(value, onValueChange, clearHint 必填, modifier, options) 搜索输入：44dp 最小高、左右 12dp、radiusControl、surfaceSunken 底无描边、聚焦 2dp focusRing、前导 Search 20dp、清除 Close 20dp 经 AppIconButton 且 hint 必填
[POS]: ui/components 的新设计搜索输入唯一实现。替代旧 AppOutlinedTextField 搜索用法，清除按钮强制 hint 保证可访问说明，不投影、无 M3 外观，供 W1–W4 搜索页与列表筛选接入。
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private val SearchShape: Shape = RoundedCornerShape(AppRadii.control)

data class AppSearchFieldOptions(
    val placeholder: String = "",
    val enabled: Boolean = true,
    val keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    val keyboardActions: KeyboardActions = KeyboardActions.Default,
)

private data class AppSearchFieldDecorationState(
    val value: String,
    val clearHint: String,
    val focused: Boolean,
    val options: AppSearchFieldOptions,
)

@Composable
private fun AppSearchFieldDecoration(
    innerTextField: @Composable () -> Unit,
    state: AppSearchFieldDecorationState,
    onValueChange: (String) -> Unit,
) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppIconSize.s44)
            .clip(SearchShape)
            .background(palette.surfaceSunken, SearchShape)
            .then(
                if (state.focused) {
                    Modifier.border(
                        BorderStroke(AppComponentTokens.SelectionBorderWidth, palette.focusRing),
                        SearchShape,
                    )
                } else {
                    Modifier
                },
            )
            .padding(start = Spacing.s12, end = Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = null,
            tint = if (state.options.enabled) palette.textSecondary else palette.textTertiary,
            modifier = Modifier.size(AppIconSize.control),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (state.value.isEmpty() && state.options.placeholder.isNotBlank()) {
                Text(
                    text = state.options.placeholder,
                    style = AppTextStyles.caption,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        }
        if (state.value.isNotEmpty() && state.options.enabled) {
            AppIconButton(
                icon = AppIcons.Close,
                hint = state.clearHint,
                onClick = { onValueChange("") },
                options = AppIconButtonOptions(iconSize = AppIconSize.control),
            )
        }
    }
}

@Composable
fun AppSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    clearHint: String,
    modifier: Modifier = Modifier,
    options: AppSearchFieldOptions = AppSearchFieldOptions(),
) {
    val palette = appDesignPalette
    val sharedInteraction = remember { MutableInteractionSource() }
    val focused by sharedInteraction.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = options.enabled,
        textStyle = AppTextStyles.body.copy(
            color = if (options.enabled) palette.textPrimary else palette.textTertiary,
        ),
        keyboardOptions = options.keyboardOptions,
        keyboardActions = options.keyboardActions,
        singleLine = true,
        interactionSource = sharedInteraction,
        cursorBrush = SolidColor(palette.focusRing),
        decorationBox = { innerTextField ->
            AppSearchFieldDecoration(
                innerTextField = innerTextField,
                state = AppSearchFieldDecorationState(
                    value = value,
                    clearHint = clearHint,
                    focused = focused,
                    options = options,
                ),
                onValueChange = onValueChange,
            )
        },
    )
}
