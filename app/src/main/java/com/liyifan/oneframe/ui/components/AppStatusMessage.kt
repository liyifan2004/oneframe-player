/*
[INPUT]: 依赖 Compose Foundation（background、clip、layout Column/Row/Spacer/Arrangement/fillMaxWidth/padding/size/width）、Material3（Icon、MaterialTheme、Text）、图标 ErrorOutline 与 WarningAmber、语义 liveRegion、运行时 Composable、ui.Modifier、ui.semantics.semantics；依赖 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出 AppMessageSeverity（ERROR/WARNING）与 AppStatusMessage(text, severity, modifier, description) 内联状态提示组件
[POS]: ui/components 的状态提示原子。表单校验错误与警告说明统一使用它：surfaceSunken 底 + radiusControl 12dp 圆角、无描边、内边距 16/12dp、20dp 字状态图标；错误用 ErrorOutline + danger、警告用 WarningAmber + warning（不设 success 色）；标题 item 字色 textPrimary、可选说明 caption 字色 textSecondary；根节点 mergeDescendants 合并图标与文本并只声明一次 polite liveRegion，避免只靠颜色区分或重复播报。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

enum class AppMessageSeverity {
    ERROR,
    WARNING,
}

@Composable
fun AppStatusMessage(
    text: String,
    severity: AppMessageSeverity,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val palette = appDesignPalette
    val tint = when (severity) {
        AppMessageSeverity.ERROR -> palette.danger
        AppMessageSeverity.WARNING -> palette.warning
    }
    val icon = when (severity) {
        AppMessageSeverity.ERROR -> AppIcons.ErrorOutline
        AppMessageSeverity.WARNING -> AppIcons.WarningAmber
    }
    Row(
        modifier = modifier
            .clip(AppShapeControl)
            .background(palette.surfaceSunken)
            .padding(horizontal = Spacing.s16, vertical = Spacing.s12)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppIconSize.control),
        )
        Spacer(Modifier.width(AppSpacing.inlineGap))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            Text(
                text = text,
                style = AppTextStyles.item,
                color = palette.textPrimary,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                )
            }
        }
    }
}
