/*
[INPUT]: 依赖 Compose foundation（background、border、clip、layout）、Material3（ButtonDefaults、Icon、MaterialTheme、SnackbarHost、SnackbarHostState、Text）、runtime Composable、ui.Modifier、ui.res.stringResource 与 R.string.components_dismiss；依赖同包 AppTextButton、AppFocusIconButton、LocalAppHaptics? 无 与 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppLayout、AppSpacing、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出 AppSnackbarHost 可组合函数（主题化 SnackbarHost：surface 底 + 1dp borderHairline + radiusControl 12dp、正文 body、操作文字 label accent、无投影）
[POS]: ui/components 的轻提示容器。所有页面 Snackbar 统一使用自绘 surface 卡片而非 Material3 反色 Snackbar 外观：surface 底 + 1dp borderHairline + radiusControl 12dp 圆角；仅消息 Text 节点声明 polite liveRegion 且根容器不合并后代，操作按钮复用带焦点环的 AppTextButton（label 字 accent 色）与关闭按钮复用带焦点环的 AppFocusIconButton（Close 16dp、热区 48dp/视觉 40dp）；保留 SnackbarHostState 签名与动画宿主，新全局提示通道由独立 AppNoticeHost 承担。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
fun AppSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val actionColors = ButtonDefaults.textButtonColors(
        contentColor = palette.accent,
        disabledContentColor = palette.textTertiary,
    )
    val dismissDescription = stringResource(R.string.components_dismiss)
    val containerShape = AppShapeControl
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s8),
    ) { data ->
        val actionLabel = data.visuals.actionLabel
        Row(
            modifier = Modifier
                .widthIn(max = AppLayout.bannerMaxWidth)
                .fillMaxWidth()
                .clip(containerShape)
                .background(palette.surface)
                .border(AppComponentTokens.HairlineWidth, palette.borderHairline, containerShape)
                .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap),
        ) {
            Text(
                text = data.visuals.message,
                style = AppTextStyles.body,
                color = palette.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (actionLabel != null) {
                AppTextButton(
                    onClick = { data.performAction() },
                    colors = actionColors,
                ) {
                    Text(
                        text = actionLabel,
                        style = AppTextStyles.label,
                        color = palette.accent,
                    )
                }
            }
            if (data.visuals.withDismissAction) {
                AppFocusIconButton(
                    onClick = { data.dismiss() },
                    tooltip = dismissDescription,
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = dismissDescription,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(AppIconSize.inline),
                    )
                }
            }
        }
    }
}
