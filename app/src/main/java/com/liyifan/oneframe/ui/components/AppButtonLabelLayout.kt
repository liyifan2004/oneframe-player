/*
[INPUT]: 依赖 Compose foundation（layout.Layout、layout.size）、Material3（Icon、Text）、Compose runtime.Composable、ui（Modifier、graphics.Color、graphics.vector.ImageVector、layout.AlignmentLine/FirstBaseline/LastBaseline/Measurable/Placeable、semantics.clearAndSetSemantics、text.style.TextOverflow、unit.Constraints）、ui.theme（AppComponentTokens、AppIconSize、AppTextStyles）与同包（AppSpinner）
[OUTPUT]: 导出 internal 可组合 AppButtonLabelLayout(text, contentColor, loading, leadingIcon, modifier) 与私有 AppButtonLabelLayoutResult / measureAppButtonLabel
[POS]: ui/components 的文字按钮标签布局。AppButton 唯一调用；按布局方向居中排列可选加载/前置图标与文案并保持单行省略，报告文案 FirstBaseline/LastBaseline 供 TouchTargetLayout 转发，使区块标题行尾按钮能与标题按基线对齐。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppTextStyles

private data class AppButtonLabelLayoutResult(
    val width: Int,
    val height: Int,
    val startX: Int,
    val textX: Int,
    val textY: Int,
    val leadingY: Int,
    val leading: Placeable?,
    val text: Placeable,
    val alignmentLines: Map<AlignmentLine, Int>,
)

private fun measureAppButtonLabel(
    measurables: List<Measurable>,
    constraints: Constraints,
    hasLeading: Boolean,
    leadingGapPx: Int,
): AppButtonLabelLayoutResult {
    val gap = if (hasLeading) leadingGapPx else 0
    val leading = if (hasLeading) {
        measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
    } else {
        null
    }
    val leadingWidth = leading?.width ?: 0
    val textMaxWidth = if (constraints.hasBoundedWidth) {
        (constraints.maxWidth - leadingWidth - gap).coerceAtLeast(0)
    } else {
        Constraints.Infinity
    }
    val text = measurables.last().measure(
        constraints.copy(minWidth = 0, minHeight = 0, maxWidth = textMaxWidth),
    )
    val contentWidth = leadingWidth + gap + text.width
    val contentHeight = maxOf(leading?.height ?: 0, text.height)
    val width = if (constraints.hasBoundedWidth) {
        contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
    } else {
        contentWidth.coerceAtLeast(constraints.minWidth)
    }
    val height = if (constraints.hasBoundedHeight) {
        contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
    } else {
        contentHeight.coerceAtLeast(constraints.minHeight)
    }
    val startX = (width - contentWidth) / 2
    val textY = (height - text.height) / 2
    val leadingY = leading?.let { (height - it.height) / 2 } ?: 0
    val alignmentLines = buildMap<AlignmentLine, Int> {
        val firstBaseline = text[FirstBaseline]
        if (firstBaseline != AlignmentLine.Unspecified) put(FirstBaseline, textY + firstBaseline)
        val lastBaseline = text[LastBaseline]
        if (lastBaseline != AlignmentLine.Unspecified) put(LastBaseline, textY + lastBaseline)
    }
    return AppButtonLabelLayoutResult(
        width = width,
        height = height,
        startX = startX,
        textX = startX + leadingWidth + gap,
        textY = textY,
        leadingY = leadingY,
        leading = leading,
        text = text,
        alignmentLines = alignmentLines,
    )
}

@Composable
internal fun AppButtonLabelLayout(
    text: String,
    contentColor: Color,
    loading: Boolean,
    leadingIcon: ImageVector?,
    modifier: Modifier = Modifier,
) {
    val hasLeading = loading || leadingIcon != null
    Layout(
        modifier = modifier,
        content = {
            if (loading) {
                AppSpinner(
                    modifier = Modifier
                        .clearAndSetSemantics { }
                        .size(AppComponentTokens.SpinnerSmallSize),
                    size = AppComponentTokens.SpinnerSmallSize,
                    strokeWidth = AppComponentTokens.SpinnerSmallStroke,
                    color = contentColor,
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(AppIconSize.inline),
                )
            }
            Text(
                text = text,
                style = AppTextStyles.label,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) { measurables, constraints ->
        val result = measureAppButtonLabel(
            measurables = measurables,
            constraints = constraints,
            hasLeading = hasLeading,
            leadingGapPx = AppComponentTokens.IconTextGap.roundToPx(),
        )
        layout(result.width, result.height, result.alignmentLines) {
            result.leading?.placeRelative(result.startX, result.leadingY)
            result.text.placeRelative(result.textX, result.textY)
        }
    }
}
