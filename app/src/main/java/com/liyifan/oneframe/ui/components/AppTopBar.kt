/*
[INPUT]: 依赖 Compose foundation.layout（Box、Column、Row、RowScope、Arrangement、background、fillMaxWidth、widthIn、heightIn、padding、size、windowInsetsPadding）、Material3（Icon、Text）、animation.animateContentSize、runtime.Composable、ui（Alignment、Modifier）、platform.LocalDensity、semantics（heading、paneTitle、semantics）、ui.res.stringResource 与 R.string.components_back；依赖 AppIcons.ArrowBack、同包 AppFocusIconButton、rememberTelevisionDevice 与 AppTopBarMetrics（computeAppTopBarExpandedHeight、APP_TOP_BAR_MIN_HEIGHT、APP_TOP_BAR_MAX_TITLE_LINES、APP_TOP_BAR_MAX_SUBTITLE_LINES、shouldWrapAppTopBarText）；依赖同包 AppTopBarBannerReservationSpacer 与 ui.theme（AppIconSize、AppIcons、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 AppTopBar 统一顶栏可组合函数（自绘 56dp 高、左右默认 20dp 可选 horizontalPadding、reserveBannerSpace 控制末端横幅占位（默认挂载 AppTopBarBannerReservationSpacer）、可选 contentMaxWidth 使标题行随内容列限宽居中、无底线；返回与操作图标按钮热区 48dp、视觉 40dp；标题 AppTextStyles.title 单 Text 节点经 animateContentSize 同元素过渡、副标题 AppTextStyles.caption 等宽数字；标题更新不使用交叉淡入淡出；标题文本带 heading 语义、根容器带 paneTitle；TV 仅隐藏屏幕返回按钮；expandedHeight 经 computeAppTopBarExpandedHeight 与字体倍率计算）
[POS]: ui/components 的顶部导航统一组件。首页、设置、导入、目录页共用它，经 appTopSafeInsets 避让状态栏、横向系统栏与屏幕开孔（过扫描安全边距由 AppNavHost 统一提供）；contentMaxWidth 非空时整行按该宽度限宽并在页面水平居中，与设置页 640dp 内容列左右对齐，背景仍铺满全宽；右侧操作槽经 8dp 间距 Row 包裹并垂直居中；bg 底色、标题 textPrimary、副标题 textSecondary；大字体会按标题/副标题行高计算 expandedHeight 并允许 maxLines=2 换行（fontScale ≥ 1.3× 触发）；TV/非触屏设备不渲染虚拟返回按钮，标题区只保留 heading 与 paneTitle 语义、不声明 focusable；返回按钮复用 AppFocusIconButton；顶栏末端经 AppTopBarBannerReservationSpacer 为全局更新横幅预留占位，把页面内容推下避免与横幅卡片重叠，搜索与目录顶栏传 reserveBannerSpace=false 并在自身全部顶栏内容后自行挂载占位。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    horizontalPadding: Dp = Spacing.s20,
    contentMaxWidth: Dp? = null,
    reserveBannerSpace: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = appDesignPalette
    val backDescription = backContentDescription ?: stringResource(R.string.components_back)
    val televisionDevice = rememberTelevisionDevice()
    val density = LocalDensity.current
    val wrapText = shouldWrapAppTopBarText(density.fontScale)
    val expandedHeight = computeAppTopBarExpandedHeight(
        fontScale = density.fontScale,
        hasSubtitle = subtitle != null,
        titleLineHeight = with(density) { AppTextStyles.title.lineHeight.toDp() },
        subtitleLineHeight = with(density) { AppTextStyles.caption.lineHeight.toDp() },
        minHeight = APP_TOP_BAR_MIN_HEIGHT,
    )
    val backAction = onBack
    val showBack = backAction != null && !televisionDevice
    Column(
        modifier = modifier
            .background(palette.bg)
            .windowInsetsPadding(appTopSafeInsets())
            .semantics { paneTitle = title },
    ) {
        val rowWidthModifier = Modifier
            .then(if (contentMaxWidth != null) Modifier.widthIn(max = contentMaxWidth) else Modifier)
            .fillMaxWidth()
        TopBarCenteredBox {
            Row(
                modifier = rowWidthModifier
                    .heightIn(min = expandedHeight)
                    .padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBack) {
                    AppFocusIconButton(onClick = backAction, tooltip = backDescription) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = backDescription,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(AppIconSize.nav),
                        )
                    }
                }
                TopBarHeading(
                    title = title,
                    subtitle = subtitle,
                    wrapText = wrapText,
                    showBack = showBack,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions()
                }
            }
        }
        AppTopBarBannerReservationSpacer(enabled = reserveBannerSpace)
    }
}

@Composable
private fun TopBarCenteredBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
        content = { content() },
    )
}

@Composable
private fun TopBarHeading(
    title: String,
    subtitle: String?,
    wrapText: Boolean,
    showBack: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    Column(
        modifier = modifier.padding(start = if (showBack) AppSpacing.inlineGap else Spacing.none),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.tightGap),
    ) {
        Text(
            text = title,
            style = AppTextStyles.title,
            color = palette.textPrimary,
            maxLines = if (wrapText) APP_TOP_BAR_MAX_TITLE_LINES else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .semantics { heading() }
                .animateContentSize(),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = AppTextStyles.caption.tabular(),
                color = palette.textSecondary,
                maxLines = if (wrapText) APP_TOP_BAR_MAX_SUBTITLE_LINES else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
