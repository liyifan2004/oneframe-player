/*
[INPUT]: 依赖 Compose foundation 布局/背景/aspectRatio/clip、ui.platform.LocalDensity、同包 rememberAppWindowSize、Material3（MaterialTheme、Shapes）、runtime Composable、semantics（contentDescription、polite liveRegion、semantics）、ui.res.stringResource 与 R.string.components_loading、ui.Modifier、ui.graphics.RectangleShape、ui.unit.Dp、domain.ScreenLayoutPolicy（GRID_LARGE_FONT_SCALE），同包 AppSpinnerDefaults，ui.theme（AppTextStyles、AppHomeLayout、AppSize、AppSpacing、Spacing、appDesignPalette）
[OUTPUT]: 导出 SkeletonPlaceholder(modifier, shape) 与 HomeSkeletonPlaceholder(modifier, columns = 2) 可组合函数
[POS]: ui/components 的骨架屏占位组件。首页数据加载时展示静态卡片占位，不使用无限 shimmer（天然遵循减弱动态效果）；占位块底色统一 surfaceSunken；Hero 占位高度随横竖屏取 AppHomeLayout.heroMinHeightLandscape/heroMinHeightPortrait；文件夹卡片占位与真实 FolderTile 同构：surface 底色 radiusCard 圆角卡片内 16:9 封面块 + 12dp 内容区，标题按 AppTextStyles.item 两行行高预留、路径与页脚按 AppTextStyles.caption 行高预留，使加载完成切到真实卡片不跳动；列数由调用方经 ScreenLayoutPolicy.gridColumns 传入；HomeSkeletonPlaceholder 根节点携带「加载中」contentDescription 与 polite liveRegion。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.theme.AppHomeLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
fun SkeletonPlaceholder(
    modifier: Modifier = Modifier,
    shape: Shape = AppShapeCard,
) {
    Spacer(
        modifier = modifier
            .clip(shape)
            .background(appDesignPalette.surfaceSunken),
    )
}

/** 首页加载骨架：继续观看 Hero + 与真实文件夹卡片同构的列数占位，静态无动画。 */
@Composable
fun HomeSkeletonPlaceholder(
    modifier: Modifier = Modifier,
    columns: Int = DefaultFolderPlaceholderColumns,
) {
    val loadingDescription = stringResource(R.string.components_loading)
    val landscape = rememberAppWindowSize().isLandscape
    val heroHeight = if (landscape) HeroPlaceholderLandscapeHeight else HeroPlaceholderPortraitHeight
    val skeletonColumns = columns.coerceAtLeast(1)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = AppSpacing.screenHorizontal,
                vertical = AppSpacing.screenTop,
            )
            .semantics {
                contentDescription = loadingDescription
                liveRegion = LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap),
    ) {
        SkeletonPlaceholder(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
        ) {
            repeat(skeletonColumns) {
                FolderCardSkeleton(modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(Spacing.s8))
    }
}

/** 与 FolderTile 同构的文件夹卡片占位：16:9 封面 + 标题/路径/页脚占位，高度按真实行高预留。 */
@Composable
private fun FolderCardSkeleton(modifier: Modifier = Modifier) {
    val palette = appDesignPalette
    val density = LocalDensity.current
    val titleLineHeight = with(density) {
        AppTextStyles.item.lineHeight.toDp()
    }
    val titleMinHeight = titleLineHeight + titleLineHeight
    val bodySmallLineHeight = with(density) {
        AppTextStyles.caption.lineHeight.toDp()
    }
    val footerMaxLines = if (density.fontScale >= ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE) 2 else 1
    val footerMinHeight = maxOf(AppSpinnerDefaults.SmallSize, bodySmallLineHeight * footerMaxLines)
    Column(
        modifier = modifier
            .clip(AppShapeCard)
            .background(palette.surface),
    ) {
        SkeletonPlaceholder(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(FolderCoverAspectRatio),
            shape = RectangleShape,
        )
        Column(
            modifier = Modifier.padding(
                start = Spacing.s12,
                end = Spacing.s12,
                top = Spacing.s12,
                bottom = Spacing.s12,
            ),
        ) {
            Column(modifier = Modifier.height(titleMinHeight)) {
                SkeletonLine(widthFraction = 0.86f, lineHeight = titleLineHeight)
                SkeletonLine(widthFraction = 0.56f, lineHeight = titleLineHeight)
            }
            Spacer(Modifier.height(Spacing.s4))
            SkeletonLine(
                widthFraction = 0.72f,
                lineHeight = bodySmallLineHeight,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.s8))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = footerMinHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                SkeletonLine(
                    widthFraction = 0.5f,
                    lineHeight = bodySmallLineHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 占位条在预留行高内垂直居中，保持与真实文本行同高。 */
@Composable
private fun SkeletonLine(
    widthFraction: Float,
    lineHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val barHeight = (lineHeight - AppSize.SkeletonBarVerticalInset).coerceAtLeast(AppSize.SkeletonBarMinHeight)
    Box(
        modifier = modifier.height(lineHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        SkeletonPlaceholder(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .height(barHeight),
        )
    }
}

private val HeroPlaceholderPortraitHeight = AppHomeLayout.heroMinHeightPortrait
private val HeroPlaceholderLandscapeHeight = AppHomeLayout.heroMinHeightLandscape
private const val DefaultFolderPlaceholderColumns = 2
private const val FolderCoverAspectRatio = 16f / 9f
