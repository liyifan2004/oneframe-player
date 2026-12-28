/*
[INPUT]: 依赖 Compose foundation 的 horizontalScroll、rememberScrollState、layout、shape、ui.unit.LayoutDirection；依赖 material3 图标 ChevronRight、Text；依赖 LocalLayoutDirection 判断 RTL；依赖 domain.Breadcrumb；依赖 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppTextStyles、Motion、Spacing、appDesignPalette）与同包 AppTextButton
[OUTPUT]: 导出 BreadcrumbBar 可组合函数（横向滚动路径，当前层级为 textPrimary 纯文本，父级经 AppTextButton 渲染为 accent 可点按文字（label 13/500、按压反馈与 TAP 触觉），分隔 ChevronRight 16dp，每级高 48dp 热区，自动滚到末尾并镜像方向箭头）
[POS]: ui/components 的路径导航统一组件。目录浏览页与导入页共用，可点父级统一复用 AppTextButton（AppShapeSmall 8dp 圆角、48dp 最小宽高、accent 字与按压反馈），当前层级保留 textPrimary 纯文本无点击语义；ChevronRight 在 RTL 下用 scaleX 水平镜像，切换后延迟 Motion.Delay.BreadcrumbScrollMs 以 Motion.medium 滚动到末尾。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.delay

@Composable
fun BreadcrumbBar(
    crumbs: List<Breadcrumb>,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (crumbs.isEmpty()) return
    val palette = appDesignPalette
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scrollState = rememberScrollState()
    val lastPath = crumbs.last().path
    LaunchedEffect(lastPath) {
        delay(Motion.Delay.BreadcrumbScrollMs)
        scrollState.animateScrollTo(
            value = scrollState.maxValue,
            animationSpec = Motion.medium,
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .heightIn(min = AppComponentTokens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val isCurrent = index == crumbs.lastIndex
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .heightIn(min = AppComponentTokens.TouchTarget)
                        .padding(horizontal = Spacing.s8),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = crumb.label,
                        style = AppTextStyles.label,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                }
            } else {
                AppTextButton(
                    onClick = { onNavigate(crumb.path) },
                    shape = AppShapeSmall,
                    contentPadding = PaddingValues(horizontal = Spacing.s8),
                    minWidth = AppComponentTokens.TouchTarget,
                ) {
                    Text(text = crumb.label, maxLines = 1)
                }
            }
            if (!isCurrent) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier
                        .size(AppIconSize.inline)
                        .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
                )
            }
            if (index < crumbs.lastIndex) {
                Spacer(Modifier.width(Spacing.s4))
            }
        }
    }
}
