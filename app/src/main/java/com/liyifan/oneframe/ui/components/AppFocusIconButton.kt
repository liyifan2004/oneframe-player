/*
[INPUT]: 依赖 Compose foundation（ExperimentalFoundationApi、background、border、combinedClickable、interaction.MutableInteractionSource、interaction.collectIsPressedAsState、layout.Box、clip、padding、size）、animation.core.animateFloatAsState、graphics.graphicsLayer、Material3（LocalContentColor、MaterialTheme、minimumInteractiveComponentSize）、runtime（Composable、CompositionLocalProvider、getValue、remember）、ui（Alignment、Modifier）、ui.unit.Dp、semantics.Role；依赖 ui.theme（AppComponentTokens、AppTransparent、Motion、appDesignPalette、rememberAppFocusIndication）与同包 AppTooltip、InputDeviceFocus.interactivePointerIcon、LocalAppHaptics、HapticTier
[OUTPUT]: 导出 internal 的 AppFocusIconButton(onClick, modifier, enabled, focusCornerRadius, tooltip, tooltipDescription, active, content) 组合函数（热区 48dp、视觉 40dp、radiusControl 焦点圆角、按压经 rememberAppPressIndication 只铺在 40dp 视觉盒内与控件同形同界并 0.98 缩放、active 时视觉盒铺 accentSoft 底 + 1dp accent 描边非颜色状态线索、触觉 TAP、tooltip 可空且走 AppTooltip 自建气泡；点击经 combinedClickable 承载，长按后松手不触发点击）
[POS]: ui/components 的图标按钮统一实现。以 48dp 触达容器经 foundation combinedClickable 与共享 AppFocusIndication（drawPressOverlay = false）只绘制焦点环且不叠加 Material3 ripple；内部 40dp 视觉容器（IconButtonVisualSize，四周 8dp 留白包裹 24dp 图标）裁切 radiusControl 并经 rememberAppPressIndication 绘制唯一共享按压覆盖层（形状与边界等于 40dp 视觉盒，不更换底色），active=true 时铺 accentSoft 底并加 1dp accent 描边作为非颜色状态线索；外层经 Motion.micro 缩放至 0.98 并经 interactivePointerIcon 在桌面鼠标悬停时显示手型指针；禁用态内容色取 textTertiary，显式 tint 保持优先；tooltip 为空时行为不变，非空时经 AppTooltip 长按 400ms 或悬停 500ms 显示气泡；供全部页面顶栏、行内图标操作与播放器按钮复用，是 ui/ 下唯一允许的图标按钮实现。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication

private const val ICON_BUTTON_PRESS_SCALE = 0.98f

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppFocusIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusCornerRadius: Dp = AppComponentTokens.ButtonCornerRadius,
    tooltip: String? = null,
    tooltipDescription: String? = null,
    active: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) ICON_BUTTON_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "icon-button-press",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = focusCornerRadius,
        drawPressOverlay = false,
    )
    val haptics = LocalAppHaptics.current
    val button: @Composable () -> Unit = {
        val contentColor = if (enabled) LocalContentColor.current else palette.textTertiary
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(modifier)
                    .interactivePointerIcon()
                    .minimumInteractiveComponentSize()
                    .size(AppComponentTokens.IconButtonSize)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = focusIndication,
                        enabled = enabled,
                        role = Role.Button,
                        onLongClick = {
                            // 长按说明由外层 AppTooltip 统一展示；非空 onLongClick 使长按后松手不触发 onClick。
                        },
                        onClick = {
                            haptics.perform(HapticTier.TAP)
                            onClick()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                IconButtonVisualBox(
                    active = active,
                    interactionSource = interactionSource,
                    pressCornerRadius = AppRadii.control,
                    content = content,
                )
            }
        }
    }
    if (tooltip.isNullOrBlank()) {
        button()
    } else {
        AppTooltip(label = tooltip, description = tooltipDescription) { button() }
    }
}

@Composable
private fun IconButtonVisualBox(
    active: Boolean,
    interactionSource: MutableInteractionSource,
    pressCornerRadius: Dp,
    content: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    val background = if (active) palette.accentSoft else AppTransparent
    val activeBorder = if (active) {
        Modifier.border(AppComponentTokens.HairlineWidth, palette.accent, AppShapeControl)
    } else {
        Modifier
    }
    val pressIndication = rememberAppPressIndication(cornerRadius = pressCornerRadius)
    Box(
        modifier = Modifier
            .size(AppComponentTokens.IconButtonVisualSize)
            .clip(AppShapeControl)
            .background(background)
            .then(activeBorder)
            .indication(
                interactionSource = interactionSource,
                indication = pressIndication,
            )
            .padding(AppComponentTokens.IconButtonIconInset),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
