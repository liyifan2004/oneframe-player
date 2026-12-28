/*
[INPUT]: 依赖 Compose foundation（background、border、BorderStroke、clickable、interaction.MutableInteractionSource、collectIsPressedAsState、layout.Column/padding）、animation.core.animateFloatAsState、runtime（Composable、getValue、remember）、ui（Modifier、draw.clip、graphics.Shape/graphicsLayer、semantics.Role/selected/semantics、unit.Dp）、ui.theme（AppComponentTokens、AppRadii、AppSpacing、Motion、appDesignPalette、rememberAppFocusIndication）与同包（LocalAppHaptics、HapticTier）
[OUTPUT]: 导出 AppCard(modifier, onClick, selected, contentPadding, content) 内容卡片：静态 surface 底无描边无投影 radiusCard 18dp 内边距 16dp；可点击卡 1dp borderHairline，按下 surfaceSunken + 0.98，选中 accentSoft 底，Role.Button 与 TAP 触觉
[POS]: ui/components 的新设计内容卡片唯一容器。静态与可点击共用同一圆角与内边距；静态容器不描边不投影，可点击卡片以弱边界标识并提供按压缩放、焦点环与触觉；自绘按下 surfaceSunken 底色作为唯一按压层，指示层 drawPressOverlay = false 只画焦点环，供 W1–W4 卡片表面接入。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

private const val PRESSED_SCALE: Float = 0.98f

private val CardShape: Shape = RoundedCornerShape(AppRadii.card)

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    contentPadding: Dp = AppSpacing.cardPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = appDesignPalette
    val clickable = onClick != null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (clickable && pressed) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appCardPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.card,
        drawPressOverlay = false,
    )
    val haptics = LocalAppHaptics.current
    val containerColor = when {
        !clickable -> palette.surface
        selected -> palette.accentSoft
        pressed -> palette.surfaceSunken
        else -> palette.surface
    }
    val surfaceModifier = if (clickable) {
        Modifier
            .clip(CardShape)
            .background(containerColor, CardShape)
            .border(BorderStroke(AppComponentTokens.HairlineWidth, palette.borderHairline), CardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.Button,
                onClick = {
                    haptics.perform(HapticTier.TAP)
                    onClick()
                },
            )
            .semantics {
                if (selected) {
                    this.selected = true
                }
            }
    } else {
        Modifier
            .clip(CardShape)
            .background(containerColor, CardShape)
    }
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(surfaceModifier)
            .padding(contentPadding),
        content = content,
    )
}
