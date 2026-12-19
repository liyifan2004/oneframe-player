/*
[INPUT]: 依赖 Compose foundation（background、layout.Box/BoxScope/Column/Spacer/aspectRatio/fillMaxWidth/height/heightIn/padding/size、draw.clip）、Material3（Icon、Text）、runtime Composable、ui（Alignment、Modifier、text.style.TextOverflow、unit.Dp）、icons AppIcons、ui.theme（AppIconSize、AppIcons、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）与同包 TvCard
[OUTPUT]: 导出内部组合函数 TvFolderCard（首页文件夹卡：封面槽 + item 字阶标题 + caption 路径 + 页脚槽）与 TvSubfolderGridCard（目录子文件夹网格卡：surfaceSunken 图标瓦片 + item 字阶标题 + caption 计数元信息 + enabled 禁用态）
[POS]: ui/components/tv 的 TV 文件夹卡片组件，经 TvCard 映射 tv-material Card。首页文件夹卡沿用 16:9（单文件夹宽屏 2.8:1）封面、item 15/500 两行最小高度、caption 13/400 次级路径色与页脚槽；子文件夹网格卡沿用 surface 底色 shapes.medium、surfaceSunken 图标瓦片与 AppIconSize.nav 24dp 图标（AppRadii.control 瓦片圆角、AppRadii.card 卡片圆角）、item 两行最小高度与 caption 大字号码两行预留，禁用时仅切换 textTertiary 文本色并把焦点排除；两者经 TvCard 获得 Role.Button、打开文件夹标签、48dp 最小触控与 3dp focusRing 焦点描边。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
internal fun TvFolderCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    onClickLabel: String? = null,
    titleMinHeight: Dp = Spacing.none,
    coverAspectRatio: Float = 16f / 9f,
    cover: @Composable BoxScope.() -> Unit,
    footer: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    TvCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        cardModifier = cardModifier,
        onClickLabel = onClickLabel,
        shape = RoundedCornerShape(AppRadii.card),
        containerColor = palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(coverAspectRatio),
        ) {
            cover()
        }
        Column(modifier = Modifier.padding(Spacing.s12)) {
            Text(
                text = title,
                style = AppTextStyles.item,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = titleMinHeight),
            )
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = subtitle,
                style = AppTextStyles.caption,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.s8))
            footer()
        }
    }
}

@Composable
internal fun TvSubfolderGridCard(
    title: String,
    meta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    titleMinHeight: Dp = Spacing.none,
    metaMaxLines: Int = 1,
    metaMinHeight: Dp = Spacing.none,
) {
    val palette = appDesignPalette
    TvCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        onClickLabel = onClickLabel,
        shape = RoundedCornerShape(AppRadii.card),
        containerColor = palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(modifier = Modifier.padding(Spacing.s12)) {
            Box(
                modifier = Modifier
                    .size(AppIconSize.s40)
                    .clip(RoundedCornerShape(AppRadii.control))
                    .background(palette.surfaceSunken),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.FolderOpen,
                    contentDescription = null,
                    tint = if (enabled) palette.textSecondary else palette.textTertiary,
                    modifier = Modifier.size(AppIconSize.nav),
                )
            }
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            Text(
                text = title,
                style = AppTextStyles.item,
                color = if (enabled) palette.textPrimary else palette.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = titleMinHeight),
            )
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = meta,
                style = AppTextStyles.caption.tabular(),
                color = palette.textSecondary,
                maxLines = metaMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = if (metaMaxLines > 1) {
                    Modifier.heightIn(min = metaMinHeight)
                } else {
                    Modifier
                },
            )
        }
    }
}
