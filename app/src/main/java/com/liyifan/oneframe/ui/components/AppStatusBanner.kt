/*
[INPUT]: 依赖 Compose foundation（background、layout.Arrangement/Column/Row/padding/size）、Material3（Icon、Text）、runtime.Composable、ui（Alignment、Modifier、draw.clip、graphics.Color/Shape/vector.ImageVector）、ui.res.stringResource、R.string.components_dismiss、ui.theme（AppIconSize、AppIcons、AppRadii、AppTextStyles、Spacing、appDesignPalette）与同包 AppIconButton
[OUTPUT]: 导出 AppStatusBannerTone（Info/Warning/Error）、AppStatusBannerOptions(message, tone, icon, onDismiss, dismissHint) 与 AppStatusBanner(title, modifier, options) 内联非阻塞状态条：surfaceSunken 底、radiusControl 无描边、内边距 12/16dp、图标 20dp、标题 item、说明 caption、可关闭（关闭按钮 48dp 热区 hint 必填）
[POS]: ui/components 的新设计内联状态条唯一实现。用于更新下载、权限受限、扫描失败等持久非阻塞状态；不设 success 色，信息用 textSecondary、警告用 warning、错误用 danger 并同时以图标形状编码，不投影不遮挡内容。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private val BannerShape: Shape = RoundedCornerShape(AppRadii.control)

enum class AppStatusBannerTone {
    Info,
    Warning,
    Error,
}

data class AppStatusBannerOptions(
    val message: String? = null,
    val tone: AppStatusBannerTone = AppStatusBannerTone.Info,
    val icon: ImageVector? = null,
    val onDismiss: (() -> Unit)? = null,
    val dismissHint: String? = null,
)

private data class AppStatusBannerVisual(
    val icon: ImageVector,
    val tint: Color,
)

private fun resolveAppStatusBannerVisual(
    palette: AppDesignPalette,
    tone: AppStatusBannerTone,
    icon: ImageVector?,
): AppStatusBannerVisual = AppStatusBannerVisual(
    icon = icon ?: when (tone) {
        AppStatusBannerTone.Info -> AppIcons.Info
        AppStatusBannerTone.Warning -> AppIcons.WarningAmber
        AppStatusBannerTone.Error -> AppIcons.ErrorOutline
    },
    tint = when (tone) {
        AppStatusBannerTone.Info -> palette.textSecondary
        AppStatusBannerTone.Warning -> palette.warning
        AppStatusBannerTone.Error -> palette.danger
    },
)

@Composable
fun AppStatusBanner(
    title: String,
    modifier: Modifier = Modifier,
    options: AppStatusBannerOptions = AppStatusBannerOptions(),
) {
    val palette = appDesignPalette
    val visual = resolveAppStatusBannerVisual(palette, options.tone, options.icon)
    Row(
        modifier = modifier
            .clip(BannerShape)
            .background(palette.surfaceSunken, BannerShape)
            .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Icon(
            imageVector = visual.icon,
            contentDescription = null,
            tint = visual.tint,
            modifier = Modifier.size(AppIconSize.control),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            Text(text = title, style = AppTextStyles.item, color = palette.textPrimary)
            if (!options.message.isNullOrBlank()) {
                Text(
                    text = options.message,
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                )
            }
        }
        if (options.onDismiss != null) {
            AppIconButton(
                icon = AppIcons.Close,
                hint = options.dismissHint ?: stringResource(R.string.components_dismiss),
                onClick = options.onDismiss,
                options = AppIconButtonOptions(iconSize = AppIconSize.control),
            )
        }
    }
}
