/*
[INPUT]: 依赖 androidx.tv.material3 的 Card、CardDefaults、Border；依赖 Compose foundation（BorderStroke、layout.Box/ColumnScope/fillMaxWidth/heightIn）、runtime Composable、ui（Modifier、focus.focusProperties、graphics.Color/Shape）、semantics（Role.Button、contentDescription、disabled、onClick、onLongClick、role、selected、semantics）；依赖 ui.theme（AppComponentTokens、AppRadii、Spacing、appDesignPalette）与同包 TvComponentPolicy、TvTheme；依赖同包 HapticTier、LocalAppHaptics
[OUTPUT]: 导出内部组合函数 TvCard(onClick, modifier, cardModifier, onLongClick, enabled, onClickLabel, onLongClickLabel, selected, contentDescription, shape, containerColor, contentColor, content)
[POS]: ui/components/tv 的 TV 可点击卡片基础容器，映射 tv-material Card。外层 Box 以 mergeDescendants 声明 Role.Button、可选 onClick 标签与长按标签、selected 与 disabled 语义；内层 Card 使用 1.0 焦点缩放（取消 TV 放大）与 3dp focusRing 焦点描边，选中态底色 accentSoft、按下底色 surfaceSunken，48dp 最小高度，enabled=false 时经 focusProperties 退出 D-pad 焦点遍历；点击触发 tap 档触觉；局部经 TvMaterialThemeScope 提供 tv-material 主题，不替换全局主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun TvCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    selected: Boolean? = null,
    contentDescription: String? = null,
    shape: Shape = RoundedCornerShape(AppRadii.card),
    containerColor: Color = appDesignPalette.surface,
    contentColor: Color = appDesignPalette.textPrimary,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val policy = resolveTvComponentVisualPolicy()
    val focusBorder = tvCardBorder(BorderStroke(policy.focusedBorderWidth, palette.focusRing), shape)
    val selectedBorder = tvCardBorder(BorderStroke(AppComponentTokens.SelectionBorderWidth, palette.focusRing), shape)
    val resolvedContainer = resolveTvCardColor(selected, containerColor, palette.accentSoft)
    val resolvedContent = resolveTvCardColor(selected, contentColor, palette.onAccentSoft)
    val cardLongClick: (() -> Unit)? = onLongClick?.let { longClick ->
        {
            if (enabled) {
                haptics.perform(HapticTier.TAP)
                longClick()
            }
        }
    }
    val semanticsModifier = modifier.tvCardSemantics(
        enabled = enabled,
        state = TvCardSemanticsState(selected, contentDescription),
        labels = TvCardSemanticsLabels(onClickLabel, onLongClickLabel),
        onClick = { if (enabled) onClick() },
        onLongClick = cardLongClick,
    )
    TvMaterialThemeScope {
        Box(modifier = semanticsModifier) {
            Card(
                onClick = {
                    if (enabled) {
                        haptics.perform(HapticTier.TAP)
                        onClick()
                    }
                },
                modifier = cardModifier
                    .fillMaxWidth()
                    .heightIn(min = AppComponentTokens.TouchTarget)
                    .focusProperties { canFocus = enabled },
                onLongClick = cardLongClick,
                shape = CardDefaults.shape(shape = shape),
                colors = CardDefaults.colors(
                    containerColor = resolvedContainer,
                    contentColor = resolvedContent,
                    focusedContainerColor = resolvedContainer,
                    focusedContentColor = resolvedContent,
                    pressedContainerColor = palette.surfaceSunken,
                    pressedContentColor = resolvedContent,
                ),
                scale = CardDefaults.scale(focusedScale = policy.focusedScale),
                border = CardDefaults.border(
                    border = if (selected == true) selectedBorder else Border.None,
                    focusedBorder = focusBorder,
                    pressedBorder = focusBorder,
                ),
                glow = CardDefaults.glow(),
                content = content,
            )
        }
    }
}

private fun tvCardBorder(stroke: BorderStroke, shape: Shape): Border = Border(
    border = stroke,
    inset = Spacing.none,
    shape = shape,
)

private fun resolveTvCardColor(selected: Boolean?, fallback: Color, selectedColor: Color): Color = if (selected == true) selectedColor else fallback

private data class TvCardSemanticsState(
    val selected: Boolean?,
    val contentDescription: String?,
)

private data class TvCardSemanticsLabels(
    val onClickLabel: String?,
    val onLongClickLabel: String?,
)

private fun Modifier.tvCardSemantics(
    enabled: Boolean,
    state: TvCardSemanticsState,
    labels: TvCardSemanticsLabels,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
): Modifier = semantics(mergeDescendants = true) {
    val onClickLabel = labels.onClickLabel
    val onLongClickLabel = labels.onLongClickLabel
    role = Role.Button
    if (!enabled) disabled()
    if (state.selected != null) this.selected = state.selected
    if (state.contentDescription != null) this.contentDescription = state.contentDescription
    if (enabled && onClickLabel != null) {
        onClick(label = onClickLabel) {
            onClick()
            true
        }
    }
    if (enabled && onLongClick != null && onLongClickLabel != null) {
        onLongClick(label = onLongClickLabel) {
            onLongClick()
            true
        }
    }
}
