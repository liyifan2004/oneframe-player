/*
[INPUT]: 依赖 Compose foundation 的 background、border、clickable、interaction.MutableInteractionSource、selectable、layout（Arrangement/Box/Row/Spacer/width/size/widthIn/heightIn/padding）、shape、semantics.Role、LocalIndication；依赖 material3（Icon、Text、LocalContentColor、MaterialTheme）；依赖 runtime（Composable、CompositionLocalProvider、remember）；依赖 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、Spacing、appDesignPalette、rememberAppFocusIndication）与同包 LocalAppHaptics、HapticTier、TouchTargetLayout
[OUTPUT]: 导出 ChoiceChip 文本简写与内容槽两个重载（可选 selectedMark 关闭选中勾选线索、可选 minHeight 将视觉高度提升到 48dp 预设档），internal chipUsesSelectableSemantics(role) 纯规则、internal ChipVisualState 与 resolveChipVisualState(selected, enabled) 纯规则、internal shouldShowChipSelectedMark(selected, enabled) 纯规则、internal AppChipColors 与 appChipColors(selected, enabled) 共享配色规则、internal Modifier.appChipContainer(selected, enabled, shape) 共享容器绘制、internal AppChipHeight（36dp 视觉高）/AppChipMinWidth（44dp 视觉最小宽）与 internal ChipContentRow 共享勾选线索行
[POS]: ui/components 的选项与开关芯片共享样式源。外层 TouchTargetLayout 承载 selectable/clickable 语义与不小于 48dp 的触控热区，内层视觉 Box 默认保持 36dp 高（调用方可传 minHeight 48dp 用于等宽预设档）、最小 44dp 宽并以 appChipColors/appChipContainer/ChipContentRow 绘制；选中态为 accentSoft 底 + onAccentSoft 字 + 1dp accent 描边 + 左侧 16dp AppIcons.Check 勾选非颜色线索（禁用或 selectedMark=false 时不显示），未选态 surface 底 + textSecondary 字 + 1dp borderControl 描边，禁用态 surfaceSunken 底 + textTertiary 字 + 1dp borderHairline 描边；默认 AppRadii.small 8dp 圆角、label 字、触觉 SELECT；选择角色经 selectable 暴露选中态，Role.Button 经 clickable 仅暴露点击动作；焦点环经 rememberAppFocusIndication 配合 appFocusCornerRadiusFor(shape) 按实际 shape 对齐圆角，按压覆盖层经 rememberAppPressIndication 只铺在芯片视觉盒内并与芯片同形同界。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication

/** 芯片最小高度：48dp 触控基线减 12dp = 36dp。 */
internal val AppChipHeight: Dp = AppComponentTokens.TouchTarget - AppSpacing.cardPaddingCompact

/** 芯片最小宽度：48dp 触控基线减 4dp = 44dp。 */
internal val AppChipMinWidth: Dp = AppComponentTokens.TouchTarget - AppSpacing.tightGap

@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = AppShapeSmall,
    role: Role = Role.RadioButton,
    enabled: Boolean = true,
    selectedMark: Boolean = true,
    minHeight: Dp = AppChipHeight,
) {
    val textColor = appChipColors(selected = selected, enabled = enabled).content
    ChoiceChipContent(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        role = role,
        selectedMark = selectedMark,
        minHeight = minHeight,
        content = {
            Text(
                text = text,
                style = AppTextStyles.label,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = AppShapeSmall,
    role: Role = Role.RadioButton,
    enabled: Boolean = true,
    selectedMark: Boolean = true,
    minHeight: Dp = AppChipHeight,
    content: @Composable () -> Unit,
) {
    ChoiceChipContent(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        role = role,
        selectedMark = selectedMark,
        minHeight = minHeight,
        content = content,
    )
}

internal enum class ChipVisualState {
    DISABLED,
    SELECTED,
    UNSELECTED,
}

internal fun resolveChipVisualState(selected: Boolean, enabled: Boolean): ChipVisualState = when {
    !enabled -> ChipVisualState.DISABLED
    selected -> ChipVisualState.SELECTED
    else -> ChipVisualState.UNSELECTED
}

/** 选中勾选图标仅为可选中态显示；禁用优先于选中，禁用芯片不渲染勾选线索。 */
internal fun shouldShowChipSelectedMark(selected: Boolean, enabled: Boolean): Boolean = selected && enabled

/** 选择角色（RadioButton/Checkbox 等）经 selectable 暴露选中状态；Role.Button 仅触发点击不暴露 Selected 语义。 */
internal fun chipUsesSelectableSemantics(role: Role): Boolean = role != Role.Button

/** ChoiceChip 与 FilterToggleChip 共用的芯片配色：禁用态、选中态与未选态的唯一来源。 */
internal data class AppChipColors(
    val container: Color,
    val content: Color,
    val border: Color,
)

@Composable
internal fun appChipColors(selected: Boolean, enabled: Boolean): AppChipColors {
    val palette = appDesignPalette
    val state = resolveChipVisualState(selected = selected, enabled = enabled)
    val containerColor = when (state) {
        ChipVisualState.DISABLED -> palette.surfaceSunken
        ChipVisualState.SELECTED -> palette.accentSoft
        ChipVisualState.UNSELECTED -> palette.surface
    }
    val contentColor = when (state) {
        ChipVisualState.DISABLED -> palette.textTertiary
        ChipVisualState.SELECTED -> palette.onAccentSoft
        ChipVisualState.UNSELECTED -> palette.textSecondary
    }
    val borderColor = when (state) {
        ChipVisualState.DISABLED -> palette.borderHairline
        ChipVisualState.SELECTED -> palette.accent
        ChipVisualState.UNSELECTED -> palette.borderControl
    }
    return AppChipColors(
        container = containerColor,
        content = contentColor,
        border = borderColor,
    )
}

/** ChoiceChip 与 FilterToggleChip 共用的芯片容器绘制：圆角裁切、底色与 1dp 描边。 */
@Composable
internal fun Modifier.appChipContainer(
    selected: Boolean,
    enabled: Boolean,
    shape: Shape,
): Modifier {
    val colors = appChipColors(selected = selected, enabled = enabled)
    return clip(shape)
        .background(colors.container)
        .border(AppComponentTokens.HairlineWidth, colors.border, shape)
}

/** ChoiceChip 与 FilterToggleChip 共用的勾选线索与内容行：选中态在文字左侧渲染 16dp Check 非颜色线索。 */
@Composable
internal fun ChipContentRow(
    showSelectedMark: Boolean,
    contentColor: Color,
    content: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showSelectedMark) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(AppIconSize.inline),
            )
            Spacer(Modifier.width(Spacing.s4))
        }
        content()
    }
}

@Composable
private fun ChoiceChipContent(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    shape: Shape,
    role: Role,
    selectedMark: Boolean,
    minHeight: Dp,
    content: @Composable () -> Unit,
) {
    val cornerRadius = appFocusCornerRadiusFor(shape)
    val focusIndication = rememberAppFocusIndication(cornerRadius = cornerRadius, drawPressOverlay = false)
    val pressIndication = rememberAppPressIndication(cornerRadius = cornerRadius)
    val contentColor = appChipColors(selected = selected, enabled = enabled).content
    val showSelectedMark = shouldShowChipSelectedMark(selected = selected, enabled = enabled) && selectedMark
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalAppHaptics.current
    val handleClick = {
        haptics.perform(HapticTier.SELECT)
        onClick()
    }
    CompositionLocalProvider(
        LocalIndication provides focusIndication,
        LocalContentColor provides contentColor,
    ) {
        TouchTargetLayout(
            modifier = modifier.then(
                if (chipUsesSelectableSemantics(role)) {
                    Modifier.selectable(
                        selected = selected,
                        enabled = enabled,
                        role = role,
                        interactionSource = interactionSource,
                        indication = focusIndication,
                        onClick = handleClick,
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = focusIndication,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = handleClick,
                    )
                },
            ),
        ) {
            Box(
                modifier = Modifier
                    .appChipContainer(selected = selected, enabled = enabled, shape = shape)
                    .indication(interactionSource = interactionSource, indication = pressIndication)
                    .widthIn(min = AppChipMinWidth)
                    .heightIn(min = AppChipHeight)
                    .then(if (minHeight > AppChipHeight) Modifier.heightIn(min = minHeight) else Modifier)
                    .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
                contentAlignment = Alignment.Center,
            ) {
                ChipContentRow(
                    showSelectedMark = showSelectedMark,
                    contentColor = contentColor,
                    content = content,
                )
            }
        }
    }
}
