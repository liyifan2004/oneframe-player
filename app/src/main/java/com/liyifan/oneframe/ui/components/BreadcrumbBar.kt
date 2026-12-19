/*
[INPUT]: 依赖 Compose foundation 的 horizontalScroll、clickable、rememberScrollState、LocalIndication、layout、shape、ui.res.stringResource 与 R.string.components_breadcrumb_open_format；依赖 material3 图标 ChevronRight、Text、MaterialTheme；依赖 runtime（CompositionLocalProvider）；依赖 LocalLayoutDirection 与 LayoutDirection 判断 RTL；依赖 domain.Breadcrumb；依赖同包 LocalAppHaptics、HapticTier；依赖 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppTextStyles、Motion、MotionDuration、Spacing、appDesignPalette、rememberAppFocusIndication）
[OUTPUT]: 导出 BreadcrumbBar 可组合函数（横向滚动路径，当前层级 textPrimary、父级 textSecondary，统一 AppTextStyles.label 不覆盖字重，分隔 ChevronRight 16dp，每级高 48dp 热区，父级可点击跳转并声明 Role.Button 与 TAP 触觉，自动滚到末尾并镜像方向箭头）
[POS]: ui/components 的路径导航统一组件。目录浏览页与导入页共用，可点父级统一 48dp 最小宽高触控热区、Role.Button 与 8dp 水平内边距，经 rememberAppFocusIndication 按 AppRadii.small 8dp 圆角绘制焦点环并裁切 AppShapeSmall；ChevronRight 在 RTL 下用 scaleX 水平镜像，切换后延迟 MotionDuration.BreadcrumbScroll 以 Motion.medium 滚动到末尾。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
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
    val crumbFocusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.small,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    val lastPath = crumbs.last().path
    LaunchedEffect(lastPath) {
        delay(MotionDuration.BreadcrumbScroll.toLong())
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
            val openLabel = stringResource(R.string.components_breadcrumb_open_format, crumb.label)
            CompositionLocalProvider(LocalIndication provides crumbFocusIndication) {
                Box(
                    modifier = Modifier
                        .heightIn(min = AppComponentTokens.TouchTarget)
                        .clip(AppShapeSmall)
                        .then(
                            if (isCurrent) {
                                Modifier
                            } else {
                                Modifier
                                    .widthIn(min = AppComponentTokens.TouchTarget)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = openLabel,
                                    ) {
                                        haptics.perform(HapticTier.TAP)
                                        onNavigate(crumb.path)
                                    }
                            },
                        )
                        .padding(horizontal = Spacing.s8),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = crumb.label,
                        style = AppTextStyles.label,
                        color = if (isCurrent) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                    )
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
