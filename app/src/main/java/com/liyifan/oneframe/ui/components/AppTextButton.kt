/*
[INPUT]: 依赖 Compose foundation（BorderStroke、clickable、interaction.MutableInteractionSource、interaction.collectIsPressedAsState、layout.PaddingValues、RowScope、defaultMinSize、Row、Arrangement、padding）、animation.core.animateFloatAsState、graphics.graphicsLayer、Material3（ButtonDefaults、ButtonColors、ProvideTextStyle、Surface、minimumInteractiveComponentSize）、runtime（Composable、getValue、remember）、ui（Modifier、Alignment、graphics.Shape、semantics Role.Button/role/semantics）；依赖 ui.theme（AppComponentTokens、AppFocusDefaults、AppTextStyles、Motion、appDesignPalette、rememberAppFocusIndication）与同包 InputDeviceFocus.interactivePointerIcon、LocalAppHaptics、HapticTier
[OUTPUT]: 导出 AppTextButton(onClick, modifier, enabled, shape, colors, border, contentPadding, minWidth, content) 组合函数（默认 ghost 视觉：无底无描边 accent 字、触觉 TAP、按下 0.98）
[POS]: ui/components 的文本按钮焦点包装。默认形状取 AppShapeControl（AppRadii.control 12dp），焦点环圆角经 appFocusCornerRadiusFor 按实际 shape 推导；默认 colors 取 appDesignPalette.accent 内容色与 textTertiary 禁用色，显式 colors 覆盖保持兼容；内容外层经 ProvideTextStyle 提供 AppTextStyles.label（13sp Medium），未指定 style 的 Text 默认继承 label 与 AppButton 一致；以非点击 Material3 Surface 容器 + Row 复刻文字/容器/描边/内容内边距（可选 minWidth 供顶栏贴合页面栅格）与 48dp 最小触控，经 foundation clickable 与共享 AppFocusIndication（drawPressOverlay = true）统一绘制焦点环与按压覆盖层且不叠加 Material3 ripple；作为可点按文字唯一视觉语言（强调色 accent + 按压反馈：0.98 缩放 + 按压覆盖层 + TAP 触觉，禁用 textTertiary；规则不以字重区分），供全部对话框确认取消、空态操作与文本操作按钮复用，页面不得在调用内覆盖文字颜色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

private const val TEXT_BUTTON_PRESS_SCALE = 0.98f

@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = AppShapeControl,
    colors: ButtonColors = ButtonDefaults.textButtonColors(
        contentColor = appDesignPalette.accent,
        disabledContentColor = appDesignPalette.textTertiary,
    ),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    minWidth: Dp = ButtonDefaults.MinWidth,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) TEXT_BUTTON_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "text-button-press",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = appFocusCornerRadiusFor(shape),
        drawPressOverlay = true,
    )
    val containerColor = if (enabled) colors.containerColor else colors.disabledContainerColor
    val contentColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val haptics = LocalAppHaptics.current
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .interactivePointerIcon()
            .minimumInteractiveComponentSize()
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
            .semantics { role = Role.Button },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        tonalElevation = AppComponentTokens.NoElevation,
        shadowElevation = AppComponentTokens.NoElevation,
    ) {
        ProvideTextStyle(value = AppTextStyles.label) {
            Row(
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = minWidth,
                        minHeight = ButtonDefaults.MinHeight,
                    )
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}
