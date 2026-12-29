/*
[INPUT]: 依赖 Compose runtime.Composable、ui.Modifier、ui.layout（AlignmentLine、FirstBaseline、LastBaseline、Layout）与 ui.unit.Dp；依赖 ui.theme.AppComponentTokens.TouchTarget
[OUTPUT]: 导出 internal TouchTargetLayout（最小 48dp 触控热区容器，单子视觉保持自身尺寸居中，宽度约束向内透传，并把视觉层首尾基线转发给父布局）
[POS]: ui/components 的共享触控热区容器。ChoiceChip、FilterToggleChip、AppButtons 与 AppButton 把点击/选择语义挂在它外层，使可交互语义节点布局尺寸不小于 48dp，内部视觉层维持 36/40/44dp 视觉尺寸，并在调用方 weight/fillMaxWidth 时铺满宽度；视觉层报告的 FirstBaseline/LastBaseline 按居中位移转发，供区块标题行尾操作与标题按基线对齐。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens

@Composable
internal fun TouchTargetLayout(
    modifier: Modifier = Modifier,
    minimumSize: Dp = AppComponentTokens.TouchTarget,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = content,
    ) { measurables, constraints ->
        val targetPx = minimumSize.roundToPx()
        val targetWidth = targetPx.coerceIn(constraints.minWidth, constraints.maxWidth)
        val targetHeight = targetPx.coerceIn(constraints.minHeight, constraints.maxHeight)
        val visual = measurables.first().measure(constraints.copy(minHeight = 0))
        val width = maxOf(visual.width, constraints.minWidth, targetWidth)
        val height = maxOf(visual.height, constraints.minHeight, targetHeight)
        val contentX = (width - visual.width) / 2
        val contentY = (height - visual.height) / 2
        val alignmentLines = buildMap<AlignmentLine, Int> {
            val firstBaseline = visual[FirstBaseline]
            if (firstBaseline != AlignmentLine.Unspecified) put(FirstBaseline, contentY + firstBaseline)
            val lastBaseline = visual[LastBaseline]
            if (lastBaseline != AlignmentLine.Unspecified) put(LastBaseline, contentY + lastBaseline)
        }
        layout(width, height, alignmentLines) {
            visual.place(x = contentX, y = contentY)
        }
    }
}
