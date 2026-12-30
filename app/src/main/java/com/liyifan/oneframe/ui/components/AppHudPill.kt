/*
[INPUT]: 依赖 Compose foundation（ExperimentalFoundationApi、background、border、BorderStroke、combinedClickable、hoverable、interaction.MutableInteractionSource、collectIsPressedAsState、layout.Arrangement/Row/heightIn/widthIn/padding/size）、animation.core.animateFloatAsState、Material3（Icon、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Shape/graphicsLayer、graphics.vector.ImageVector、semantics.Role/contentDescription/semantics）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppTextStyles、Motion、Spacing、appDesignPalette、rememberAppFocusIndication、tabular）与同包（LocalAppHaptics、HapticTier、rememberHintVisibilityState、ProvideHintLongPressTimeout、HintBubblePopup、hideHintOnPointerMove）
[OUTPUT]: 导出 AppHudPill(text, hint, onClick, modifier, icon) 播放器 HUD 胶囊（surface 底 + 1dp borderHairline + radiusPill、label 等宽数字、48dp 触觉热区、点击取消锁定、长按 400ms 弹 AppHintBubble 并给一次 TAP 轻触觉、悬停 500ms 弹气泡，长按后松手不触发点击、移动超过触摸容差隐藏气泡、hint 同时作为 contentDescription）
[POS]: ui/components 的播放器 HUD 胶囊唯一实现。用于锁定倍速等可点击取消的常驻胶囊提示；不投影、无 ripple，点击触发 TAP 触觉，焦点环为圆形，按压覆盖层经 rememberAppPressIndication 只铺在胶囊视觉盒内，视觉尺寸紧凑而非 HUD 瞬时浮层。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPressIndication
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication
import com.liyifan.oneframe.ui.theme.tabular

private const val PRESSED_SCALE: Float = 0.98f

@Composable
private fun AppHudPillVisual(
    text: String,
    icon: ImageVector?,
    interactionSource: MutableInteractionSource,
    pressIndication: AppPressIndication,
) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .clip(AppRadii.pill)
            .indication(
                interactionSource = interactionSource,
                indication = pressIndication,
            )
            .background(palette.surface, AppRadii.pill)
            .border(
                BorderStroke(AppComponentTokens.HairlineWidth, palette.borderHairline),
                AppRadii.pill,
            )
            .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(AppIconSize.inline),
            )
        }
        Text(
            text = text,
            style = AppTextStyles.label.tabular(),
            color = palette.textPrimary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppHudPill(
    text: String,
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hintState = rememberHintVisibilityState(
        interactionSource = interactionSource,
        enabled = hint.isNotBlank(),
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appHudPillPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppComponentTokens.IconButtonCornerRadius,
        drawPressOverlay = false,
    )
    val pressIndication = rememberAppPressIndication(cornerRadius = AppComponentTokens.IconButtonCornerRadius)
    ProvideHintLongPressTimeout {
        Row(
            modifier = modifier
                .widthIn(min = AppComponentTokens.TouchTarget)
                .heightIn(min = AppComponentTokens.TouchTarget)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .hoverable(interactionSource)
                .hideHintOnPointerMove(hintState)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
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
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            AppHudPillVisual(
                text = text,
                icon = icon,
                interactionSource = interactionSource,
                pressIndication = pressIndication,
            )
            if (hintState.visible && hint.isNotBlank()) {
                HintBubblePopup(text = hint)
            }
        }
    }
}
