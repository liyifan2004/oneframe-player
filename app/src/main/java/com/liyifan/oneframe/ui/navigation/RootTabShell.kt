/*
[INPUT]: 依赖 ui.theme 的 appDesignPalette、AppIcons、AppIconSize、AppSize、AppComponentTokens、AppRadii、AppTextStyles、Spacing、rememberNeutralPressIndication；依赖 ui.components 的 HapticTier、LocalAppHaptics、interactivePointerIcon、rememberAppWindowSize；依赖 domain 的 ScreenWidthClass 与 FontScaleOption；依赖 R.string 的 home_nav_* 文案
[OUTPUT]: 导出 RootTabShell 组件（页签根页面共用的常驻底栏或侧栏骨架，紧凑底栏上方与展开布局内容区底部挂载 UpdateBottomProgressBar，点击请求 SettingsPageRequest(SettingsPage.UPDATES) 并切到设置页签），依赖同包 RootTab
[POS]: ui/navigation 的一级页签骨架。四个页签根页面（媒体库、历史、收藏、设置）共用同一套导航条，下钻页面不使用，保证导航条在页签之间常驻、形态一致；底栏与侧栏 surface 底色无顶部描边，页签项使用 AppRadii.control 裁切与焦点环，选中态由一级文字色与图标后的 surfaceSunken 中性胶囊指示共同表达（底栏宽 NavigationBarIndicatorWidth、侧栏宽 NavigationRailIndicatorWidth，高 NavigationIndicatorHeight）、未选三级文字色，标签使用 micro 字阶，图标 AppIconSize.nav；按压反馈经 rememberNeutralPressIndication 使用 10% textPrimary 中性覆盖层并挂在同一图标胶囊上（与选中态同形状、同尺寸、同范围），页签项指示层只画焦点环（drawPressOverlay = false），页签切换触发 SELECT 触觉，不接入 TV 焦点缩放。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.domain.ScreenWidthClass
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberNeutralPressIndication
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.UpdateBottomProgressBar

/**
 * 页签根页面骨架：紧凑宽度在底部常驻页签栏，中等及以上宽度在起始侧常驻页签侧栏。
 * 骨架消费底部与起始侧安全区，页面自身的 Scaffold 不再重复叠加这两侧内边距。
 */
@Composable
fun RootTabShell(
    currentTab: RootTab,
    onTabSelected: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val expanded = rememberAppWindowSize().widthClass != ScreenWidthClass.COMPACT
    if (expanded) {
        Row(modifier = modifier.fillMaxSize()) {
            RootTabRail(
                currentTab = currentTab,
                onTabSelected = onTabSelected,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                ),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
            ) {
                content()
                UpdateBottomProgressBar(
                    updateManager = LocalUpdateManager.current,
                    onOpenUpdates = {
                        SettingsPageRequest.request(SettingsPage.UPDATES)
                        onTabSelected(RootTab.SETTINGS)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .consumeWindowInsets(WindowInsets.navigationBars),
            ) {
                content()
            }
            UpdateBottomProgressBar(
                updateManager = LocalUpdateManager.current,
                onOpenUpdates = {
                    SettingsPageRequest.request(SettingsPage.UPDATES)
                    onTabSelected(RootTab.SETTINGS)
                },
            )
            RootTabBar(currentTab = currentTab, onTabSelected = onTabSelected)
        }
    }
}

@Composable
private fun RootTabBar(
    currentTab: RootTab,
    onTabSelected: (RootTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(appDesignPalette.surface)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSize.NavigationBarMinHeight)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RootTab.entries.forEach { tab ->
                RootTabItem(
                    selected = tab == currentTab,
                    onClick = { onTabSelected(tab) },
                    tab = tab,
                    indicatorWidth = AppSize.NavigationBarIndicatorWidth,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RootTabRail(
    currentTab: RootTab,
    onTabSelected: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(AppSize.NavigationRailWidth)
            .fillMaxHeight()
            .background(appDesignPalette.surface)
            .verticalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RootTab.entries.forEach { tab ->
            RootTabItem(
                selected = tab == currentTab,
                onClick = { onTabSelected(tab) },
                tab = tab,
                indicatorWidth = AppSize.NavigationRailIndicatorWidth,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 页签项：选中态由一级文字色与图标后中性胶囊共同表达，未选为三级文字色。 */
@Composable
private fun RootTabItem(
    selected: Boolean,
    onClick: () -> Unit,
    tab: RootTab,
    indicatorWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val tabShape = RoundedCornerShape(AppRadii.control)
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberNeutralPressIndication(cornerRadius = AppRadii.control, drawPressOverlay = false)
    val capsulePressIndication = rememberNeutralPressIndication(
        cornerRadius = AppSize.NavigationIndicatorHeight / 2f,
        drawPressOverlay = true,
    )
    val fontScale = LocalDensity.current.fontScale
    val wrapLabel = fontScale >= FontScaleOption.XLARGE.scale
    val contentColor = if (selected) palette.textPrimary else palette.textTertiary
    Column(
        modifier = modifier
            .heightIn(min = AppSize.NavigationRailItemMinHeight)
            .widthIn(min = AppComponentTokens.TouchTarget)
            .interactivePointerIcon()
            .clip(tabShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.Tab,
                onClick = {
                    haptics.perform(HapticTier.SELECT)
                    onClick()
                },
            )
            .padding(vertical = Spacing.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RootTabIcon(
            icon = tab.icon,
            tint = contentColor,
            modifier = Modifier
                .width(indicatorWidth)
                .height(AppSize.NavigationIndicatorHeight)
                .clip(AppRadii.pill)
                .then(if (selected) Modifier.background(palette.surfaceSunken, AppRadii.pill) else Modifier)
                .indication(interactionSource = interactionSource, indication = capsulePressIndication),
        )
        Spacer(Modifier.height(Spacing.s4))
        Text(
            text = stringResource(tab.labelRes),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s4),
            style = AppTextStyles.micro,
            color = contentColor,
            maxLines = if (wrapLabel) 2 else 1,
            softWrap = wrapLabel,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** 页签图标胶囊：选中态 surfaceSunken 胶囊与按压态中性覆盖共用同一尺寸、圆角与范围，未选且未按不绘制底色。 */
@Composable
private fun RootTabIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppIconSize.nav),
        )
    }
}
