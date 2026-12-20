/*
[INPUT]: 依赖 Compose foundation（background、layout.Column/Row/RowScope/fillMaxWidth/heightIn/padding、layout.WindowInsets/navigationBars/windowInsetsPadding）、Material3.Text、runtime.Composable、ui（Alignment、Modifier、draw.drawBehind、geometry.Offset、graphics.vector.ImageVector、res.stringResource、semantics.LiveRegionMode/liveRegion/semantics、text.style.TextOverflow）、R.string.components_dismiss、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii? 无、AppTextStyles、Spacing、appDesignPalette、tabular）与同包（AppIconButton、HapticTier? 无）
[OUTPUT]: 导出 SelectionActionBar(countText, modifier, onCancel, cancelHint, actions) 底部多选操作条（surface 底 + 顶部 1dp borderHairline、高 56dp + 导航栏安全区、左右 20dp、数量 label textSecondary 带 polite liveRegion 且最多两行省略、操作槽 8dp 间距）与 SelectionActionBarButton(icon, hint, onClick, modifier, enabled, destructive) 破坏项 danger 图标操作
[POS]: ui/components 的新设计多选底部操作条唯一实现。固定于底部导航上方，自带安全区；数量文本最多两行省略，2.0× 字号 360dp 窄屏下「已选 N 项」不截断；图标操作经 AppIconButton 保证 48dp 热区、40dp 视觉与必填 hint，破坏项用 danger 色并保留图标形状提示；不投影、无 ripple。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

private val SelectionActionBarHeight: Dp = AppComponentTokens.EmptyStateIconContainerSize

internal const val SELECTION_ACTION_BAR_COUNT_MAX_LINES = 2

@Composable
fun SelectionActionBar(
    countText: String,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
    cancelHint: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = appDesignPalette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface)
            .drawBehind {
                drawLine(
                    color = palette.borderHairline,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = AppComponentTokens.HairlineWidth.toPx(),
                )
            }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SelectionActionBarHeight)
                .padding(horizontal = Spacing.s20),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.s8),
        ) {
            Text(
                text = countText,
                style = AppTextStyles.label.tabular(),
                color = palette.textSecondary,
                maxLines = SELECTION_ACTION_BAR_COUNT_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onCancel != null) {
                    AppIconButton(
                        icon = AppIcons.Close,
                        hint = cancelHint ?: stringResource(R.string.components_dismiss),
                        onClick = onCancel,
                    )
                }
                actions()
            }
        }
    }
}

@Composable
fun SelectionActionBarButton(
    icon: ImageVector,
    hint: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val palette = appDesignPalette
    AppIconButton(
        icon = icon,
        hint = hint,
        onClick = onClick,
        options = AppIconButtonOptions(
            enabled = enabled,
            iconSize = AppIconSize.control,
            tint = if (destructive) palette.danger else null,
        ),
    )
}
