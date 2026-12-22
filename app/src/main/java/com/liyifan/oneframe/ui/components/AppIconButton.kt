/*
[INPUT]: 依赖 Compose foundation（ExperimentalFoundationApi、background、combinedClickable、hoverable、interaction.MutableInteractionSource、collectIsPressedAsState、layout.Box/size）、animation.core.animateFloatAsState、Material3.Icon、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/Shape/graphicsLayer、graphics.vector.ImageVector、semantics.Role/contentDescription/selected/semantics、unit.Dp）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、Motion、appDesignPalette、rememberAppFocusIndication）与同包（LocalAppHaptics、HapticTier、rememberHintVisibilityState、ProvideHintLongPressTimeout、HintBubblePopup、hideHintOnPointerMove）
[OUTPUT]: 导出 AppIconButtonOptions(enabled, selected, circular, iconSize, tint) 与 AppIconButton(icon, hint 必填, onClick, modifier, options) 图标按钮：48dp 热区、40dp 视觉、radiusControl 12dp（圆形变体 radiusPill）、按下 surfaceSunken + 0.98 缩放、颜色 textSecondary/textPrimary/textTertiary，长按 400ms 弹 AppHintBubble 并给一次 TAP 轻触觉、悬停 500ms 弹气泡，长按后松手不触发点击、移动超过触摸容差隐藏气泡，hint 同时作为 contentDescription
[POS]: ui/components 的新设计图标按钮唯一入口。替代旧 AppFocusIconButton 供顶栏、列表行与播放器图标操作使用；说明参数必填杜绝无语义图标按钮，内置 TAP 触觉与 rememberAppFocusIndication 焦点环/按压覆盖层（无 ripple）、不投影。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

private const val PRESSED_SCALE: Float = 0.98f

private val ControlShape: Shape = RoundedCornerShape(AppRadii.control)

data class AppIconButtonOptions(
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val circular: Boolean = false,
    val iconSize: Dp = AppIconSize.nav,
    val tint: Color? = null,
)

private data class AppIconButtonVisual(
    val shape: Shape,
    val focusCornerRadius: Dp,
    val tint: Color,
)

private fun resolveAppIconButtonVisual(
    palette: AppDesignPalette,
    options: AppIconButtonOptions,
): AppIconButtonVisual {
    val tint = when {
        !options.enabled -> palette.textTertiary
        options.tint != null -> options.tint
        options.selected -> palette.textPrimary
        else -> palette.textSecondary
    }
    return AppIconButtonVisual(
        shape = if (options.circular) AppRadii.pill else ControlShape,
        focusCornerRadius = if (options.circular) AppComponentTokens.IconButtonCornerRadius else AppRadii.control,
        tint = tint,
    )
}

@Composable
private fun AppIconButtonGlyph(
    icon: ImageVector,
    tint: Color,
    pressed: Boolean,
    iconSize: Dp,
    shape: Shape,
) {
    val palette = appDesignPalette
    Box(
        modifier = Modifier
            .size(AppIconSize.s40)
            .clip(shape)
            .then(
                if (pressed) {
                    Modifier.background(palette.surfaceSunken, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconButton(
    icon: ImageVector,
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    options: AppIconButtonOptions = AppIconButtonOptions(),
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val visual = remember(palette, options) { resolveAppIconButtonVisual(palette, options) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hintState = rememberHintVisibilityState(interactionSource, options.enabled && hint.isNotBlank())
    val scale by animateFloatAsState(
        targetValue = if (pressed && options.enabled) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appIconButtonPressScale",
    )
    val focusIndication = rememberAppFocusIndication(visual.focusCornerRadius, drawPressOverlay = true)
    ProvideHintLongPressTimeout {
        Box(
            modifier = modifier
                .size(AppComponentTokens.TouchTarget)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .hoverable(interactionSource)
                .hideHintOnPointerMove(hintState)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    enabled = options.enabled,
                    role = Role.Button,
                    onLongClick = {
                        if (hint.isNotBlank()) hintState.showFromLongPress(haptics)
                    },
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onClick()
                    },
                )
                .semantics {
                    contentDescription = hint
                    if (options.selected) this.selected = true
                },
            contentAlignment = Alignment.Center,
        ) {
            AppIconButtonGlyph(
                icon = icon,
                tint = visual.tint,
                pressed = pressed && options.enabled,
                iconSize = options.iconSize,
                shape = visual.shape,
            )
            if (hintState.visible && hint.isNotBlank()) {
                HintBubblePopup(text = hint)
            }
        }
    }
}
