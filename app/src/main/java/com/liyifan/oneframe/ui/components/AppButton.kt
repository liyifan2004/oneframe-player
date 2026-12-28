/*
[INPUT]: 依赖 Compose foundation（background、border、BorderStroke、clickable、interaction.MutableInteractionSource、collectIsPressedAsState、layout.Arrangement/Row/heightIn/widthIn/padding/size）、animation.core.animateFloatAsState、Material3（Icon、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color、graphics.Shape、graphics.graphicsLayer、graphics.vector.ImageVector、res.stringResource、semantics.Role、semantics.clearAndSetSemantics、semantics.semantics、semantics.stateDescription、text.style.TextOverflow）、R.string.components_processing、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppTextStyles、Motion、Spacing、appDesignPalette、rememberAppFocusIndication）与同包（AppSpinner、LocalAppHaptics、HapticTier、TouchTargetLayout）
[OUTPUT]: 导出 AppButtonVariant（Primary/Secondary/Destructive/Ghost/Neutral）、AppButtonOptions(enabled, loading, leadingIcon)、AppButton(text, onClick, modifier, variant, options) 统一文字按钮（五变体非 M3 外观、48dp 触控热区包围 44dp 视觉高（Ghost 40dp）、88dp 最小宽、20dp 横向内边距、16dp 前置图标、加载/禁用态、按压 0.98 缩放与内建触觉）及 internal 纯规则 resolveAppButtonContentColor
[POS]: ui/components 的新设计文字按钮唯一入口。外层 TouchTargetLayout 承载 clickable 语义、48dp 触控热区与按压缩放，内层视觉 Row 保持 44dp 高（幽灵与中性文字按钮 40dp）并绘制背景描边；主按钮 accent 实底 radiusControl 12dp 触觉 PRIMARY、次按钮 surface 底 1dp borderControl radiusControl 触觉 TAP；无底无描边的可点按文字中 Ghost 用 accent 字、Neutral 用中性 textSecondary 字（页面正文破坏性触发器专用，配二次确认）、Destructive 用 danger 字（仅确认弹层破坏确认按钮等规范豁免场景），高度均 40dp，触觉 TAP / DESTRUCTIVE；所有变体经 rememberAppFocusIndication 绘制焦点环与按压覆盖层（无 ripple）、不投影，供 W1–W4 全面替换旧按钮。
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication

private const val PRESSED_SCALE: Float = 0.98f

private val ButtonHeight: Dp = AppIconSize.s44
private val GhostHeight: Dp = AppIconSize.s40
private val ButtonMinWidth: Dp = AppIconSize.s44 + AppIconSize.s44
private val ControlShape: Shape = RoundedCornerShape(AppRadii.control)

enum class AppButtonVariant {
    Primary,
    Secondary,
    Destructive,
    Ghost,
    Neutral,
}

data class AppButtonOptions(
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val leadingIcon: ImageVector? = null,
)

private data class AppButtonVisual(
    val containerColor: Color?,
    val borderColor: Color?,
    val contentColor: Color,
    val shape: Shape,
    val focusCornerRadius: Dp,
    val height: Dp,
)

private fun enabledAppButtonContentColor(
    palette: AppDesignPalette,
    variant: AppButtonVariant,
): Color = when (variant) {
    AppButtonVariant.Primary -> palette.onAccent
    AppButtonVariant.Destructive -> palette.danger
    AppButtonVariant.Secondary -> palette.textPrimary
    AppButtonVariant.Ghost -> palette.accent
    AppButtonVariant.Neutral -> palette.textSecondary
}

internal fun resolveAppButtonContentColor(
    palette: AppDesignPalette,
    variant: AppButtonVariant,
    enabled: Boolean,
    loading: Boolean,
): Color = if (enabled || loading) {
    enabledAppButtonContentColor(palette, variant)
} else {
    palette.textTertiary
}

/** 硬约束：主操作圆角 12dp；破坏性操作与文字按钮无实底，统一使用控件圆角。 */
private fun isAppButtonTextOnly(variant: AppButtonVariant): Boolean = variant == AppButtonVariant.Destructive || variant == AppButtonVariant.Ghost || variant == AppButtonVariant.Neutral

private fun resolveAppButtonContainerColor(
    palette: AppDesignPalette,
    variant: AppButtonVariant,
    active: Boolean,
): Color? = when (variant) {
    AppButtonVariant.Primary -> if (active) palette.accent else palette.surfaceSunken
    AppButtonVariant.Destructive -> null
    AppButtonVariant.Secondary -> if (active) palette.surface else palette.surfaceSunken
    AppButtonVariant.Ghost -> null
    AppButtonVariant.Neutral -> null
}

private fun resolveAppButtonBorderColor(
    palette: AppDesignPalette,
    variant: AppButtonVariant,
    active: Boolean,
): Color? = if (variant == AppButtonVariant.Secondary) {
    if (active) palette.borderControl else palette.borderHairline
} else {
    null
}

private fun resolveAppButtonVisual(
    palette: AppDesignPalette,
    variant: AppButtonVariant,
    options: AppButtonOptions,
): AppButtonVisual {
    val active = options.enabled || options.loading
    val textOnly = isAppButtonTextOnly(variant)
    return AppButtonVisual(
        containerColor = resolveAppButtonContainerColor(palette, variant, active),
        borderColor = resolveAppButtonBorderColor(palette, variant, active),
        contentColor = resolveAppButtonContentColor(palette, variant, options.enabled, options.loading),
        shape = ControlShape,
        focusCornerRadius = AppRadii.control,
        height = if (textOnly) GhostHeight else ButtonHeight,
    )
}

private fun Modifier.appButtonVisual(
    visual: AppButtonVisual,
): Modifier = this
    .widthIn(min = ButtonMinWidth)
    .heightIn(min = visual.height)
    .clip(visual.shape)
    .then(
        if (visual.containerColor != null) {
            Modifier.background(visual.containerColor, visual.shape)
        } else {
            Modifier
        },
    )
    .then(
        if (visual.borderColor != null) {
            Modifier.border(
                BorderStroke(AppComponentTokens.HairlineWidth, visual.borderColor),
                visual.shape,
            )
        } else {
            Modifier
        },
    )

private fun hapticTierFor(variant: AppButtonVariant): HapticTier = when (variant) {
    AppButtonVariant.Primary -> HapticTier.PRIMARY
    AppButtonVariant.Secondary -> HapticTier.TAP
    AppButtonVariant.Destructive -> HapticTier.DESTRUCTIVE
    AppButtonVariant.Ghost -> HapticTier.TAP
    AppButtonVariant.Neutral -> HapticTier.TAP
}

@Composable
private fun AppButtonContent(
    text: String,
    contentColor: Color,
    loading: Boolean,
    leadingIcon: ImageVector?,
) {
    if (loading) {
        AppSpinner(
            modifier = Modifier
                .clearAndSetSemantics { }
                .size(AppComponentTokens.SpinnerSmallSize),
            size = AppComponentTokens.SpinnerSmallSize,
            strokeWidth = AppComponentTokens.SpinnerSmallStroke,
            color = contentColor,
        )
    } else if (leadingIcon != null) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(AppIconSize.inline),
        )
    }
    Text(
        text = text,
        style = AppTextStyles.label,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: AppButtonVariant = AppButtonVariant.Primary,
    options: AppButtonOptions = AppButtonOptions(),
) {
    val palette = appDesignPalette
    val active = options.enabled && !options.loading
    val haptics = LocalAppHaptics.current
    val processingDescription = stringResource(R.string.components_processing)
    val visual = remember(palette, variant, options) {
        resolveAppButtonVisual(palette, variant, options)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) PRESSED_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "appButtonPressScale",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = visual.focusCornerRadius,
        drawPressOverlay = true,
    )
    TouchTargetLayout(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = active,
                role = Role.Button,
                onClick = {
                    haptics.perform(hapticTierFor(variant))
                    onClick()
                },
            )
            .semantics {
                if (options.loading) stateDescription = processingDescription
            },
    ) {
        Row(
            modifier = Modifier
                .appButtonVisual(visual)
                .padding(horizontal = Spacing.s20, vertical = Spacing.s8),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppButtonContent(
                text = text,
                contentColor = visual.contentColor,
                loading = options.loading,
                leadingIcon = options.leadingIcon,
            )
        }
    }
}
