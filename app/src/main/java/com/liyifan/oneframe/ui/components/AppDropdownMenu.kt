/*
[INPUT]: 依赖 Compose Material3（DropdownMenu 容器、LocalContentColor）、foundation（BorderStroke、LocalIndication、clickable、interaction.MutableInteractionSource、layout）、runtime（Composable、CompositionLocalProvider、LaunchedEffect、getValue、mutableStateOf、remember、setValue、withFrameNanos）、ui（Modifier、focus.FocusRequester、focus.onFocusChanged、platform.LocalFocusManager、semantics.Role、unit.Dp）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、Spacing、appDesignPalette、rememberAppFocusIndication）与同包 AppShapeControl、rememberFocusReturnOnDismiss、rememberTelevisionOrKeyboardInput、initialFocusGroup、moveFocusOrClear、LocalAppHaptics、HapticTier
[OUTPUT]: 导出 AppDropdownMenu（surface 底 + 1dp borderHairline + radiusControl 12dp 无投影菜单容器，保留 returnFocusRequester 与 focusCornerRadius）与 AppDropdownMenuItem（菜单项唯一入口：44dp 项高、20dp 前导图标槽、触觉 TAP、共享 MutableInteractionSource + AppFocusIndication 焦点环、Role.Button、支持 destructive 危险项与 leadingIcon/trailingIcon/enabled/contentPadding）
[POS]: ui/components 的下拉菜单容器与菜单项组件。菜单容器去 M3 阴影与色调抬升，以 surface 底与 1dp borderHairline 发丝描边区分层级；内部经 LocalIndication 提供 AppRadii.control 圆角 AppFocusIndication，菜单项 AppDropdownMenuItem 显式以 rememberAppFocusIndication 绘制焦点环并保留按压覆盖层，避免 Material3 DropdownMenuItem 内置 ripple 绕过聚焦视觉；菜单项始终渲染固定 20dp 前导图标槽与 12dp 间距；TV/键盘输入下展开后等待一帧将焦点移入菜单首个可聚焦项，失败重试一次并回退弹窗自身 LocalFocusManager，关闭后仅在显式 returnFocusRequester 请求失败时回退到下一个可聚焦节点。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

/** 菜单项最小高度：48dp 触控基线减 4dp = 44dp。 */
internal val AppMenuItemHeight: Dp = AppComponentTokens.TouchTarget - AppSpacing.tightGap

private class MenuFocusState {
    var hasFocus by mutableStateOf(false)
    var fallbackRequested by mutableStateOf(false)
}

@Composable
private fun rememberMenuFocusState(
    expanded: Boolean,
    televisionOrKeyboardInput: Boolean,
    menuFocusRequester: FocusRequester,
): MenuFocusState {
    val state = remember { MenuFocusState() }
    LaunchedEffect(expanded, televisionOrKeyboardInput) {
        if (!expanded || !televisionOrKeyboardInput) return@LaunchedEffect
        state.hasFocus = false
        state.fallbackRequested = false
        withFrameNanos { }
        runCatching { menuFocusRequester.requestFocus() }
        withFrameNanos { }
        var focused = state.hasFocus
        if (!focused) {
            withFrameNanos { }
            runCatching { menuFocusRequester.requestFocus() }
            withFrameNanos { }
            focused = state.hasFocus
        }
        if (!focused) {
            state.fallbackRequested = true
        }
    }
    return state
}

@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    returnFocusRequester: FocusRequester? = null,
    focusCornerRadius: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    rememberFocusReturnOnDismiss(visible = expanded, restoreRequester = returnFocusRequester)
    val palette = appDesignPalette
    val menuFocusIndication = rememberAppFocusIndication(
        cornerRadius = focusCornerRadius ?: AppRadii.control,
        drawPressOverlay = true,
    )
    val menuFocusRequester = remember { FocusRequester() }
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusState = rememberMenuFocusState(expanded, televisionOrKeyboardInput, menuFocusRequester)
    CompositionLocalProvider(LocalIndication provides menuFocusIndication) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier
                .onFocusChanged { focusState.hasFocus = it.hasFocus }
                .initialFocusGroup(menuFocusRequester),
            shape = AppShapeControl,
            containerColor = palette.surface,
            tonalElevation = AppComponentTokens.NoElevation,
            shadowElevation = AppComponentTokens.NoElevation,
            border = BorderStroke(AppComponentTokens.HairlineWidth, palette.borderHairline),
            content = {
                val menuFocusManager = LocalFocusManager.current
                LaunchedEffect(focusState.fallbackRequested) {
                    if (focusState.fallbackRequested) {
                        menuFocusManager.moveFocusOrClear()
                    }
                }
                Column(modifier = Modifier.padding(vertical = Spacing.s8), content = content)
            },
        )
    }
}

@Composable
private fun MenuItemIconSlot(
    icon: (@Composable () -> Unit)?,
    tint: Color,
) {
    Box(
        modifier = Modifier.size(AppIconSize.control),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            CompositionLocalProvider(LocalContentColor provides tint) {
                icon()
            }
        }
    }
}

/**
 * 统一菜单项：语义保持 Role.Button 菜单项，44dp 项高、聚焦时绘制 AppFocusIndication 焦点环，点击触发 TAP 触觉；
 * 页面不得再直接调用 Material3 DropdownMenuItem。
 */
@Composable
fun AppDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.s12, vertical = Spacing.s8),
    destructive: Boolean = false,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.control,
        drawPressOverlay = true,
    )
    val contentColor = when {
        !enabled -> palette.textTertiary
        destructive -> palette.danger
        else -> palette.textPrimary
    }
    val iconColor = when {
        !enabled -> palette.textTertiary
        destructive -> palette.danger
        else -> palette.textSecondary
    }
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = AppMenuItemHeight)
                .clickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onClick()
                    },
                )
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuItemIconSlot(icon = leadingIcon, tint = iconColor)
            Spacer(Modifier.width(Spacing.s12))
            Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    text()
                }
            }
            if (trailingIcon != null) {
                Spacer(Modifier.width(Spacing.s12))
                MenuItemIconSlot(icon = trailingIcon, tint = iconColor)
            }
        }
    }
}
