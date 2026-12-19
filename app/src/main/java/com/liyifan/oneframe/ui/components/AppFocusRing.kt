/*
[INPUT]: 依赖 Compose foundation（indication、interaction.InteractionSource、shape.RoundedCornerShape）、runtime 的 Composable、ui 的 Modifier、graphics.Shape、ui.unit.Dp；依赖 ui.theme 的 AppRadii、AppFocusDefaults、MaterialTheme、rememberAppFocusIndication 与 rememberAppFocusIndicationForShape
[OUTPUT]: 导出 internal 的 Modifier.appFocusRing(interactionSource, cornerRadius = AppRadii.control, drawPressOverlay)、Modifier.appFocusRingForShape(interactionSource, shape, drawPressOverlay)、AppShapeSmall（RoundedCornerShape(AppRadii.small)）/AppShapeControl（RoundedCornerShape(AppRadii.control)）/AppShapeCard（RoundedCornerShape(AppRadii.card)）与 appFocusCornerRadiusFor(shape)
[POS]: ui/components 的焦点环挂载辅助与 AppRadii 形状来源。调用方把同一 InteractionSource 交给焦点/手势处理与 appFocusRing/appFocusRingForShape，由 AppFocusIndication 绘制焦点描边；AppShapeSmall/Control/Card 直接由 RoundedCornerShape(AppRadii.*) 构建；appFocusRing 默认圆角取 AppRadii.control（12dp），appFocusRingForShape 经 rememberAppFocusIndicationForShape 按 shape 推导圆角，供滑块与可聚焦状态等仅需焦点环的控件复用；默认 drawPressOverlay = false 只叠加焦点环，可点击/可选择控件应把 drawPressOverlay = true 的 AppFocusIndication 直接交给 clickable/selectable(indication = focusIndication) 统一绘制按压覆盖层且不叠加 Material3 ripple。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppFocusDefaults
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

/** AppRadii 圆角对应的 Shape：radiusSmall 8dp。 */
internal val AppShapeSmall: Shape = RoundedCornerShape(AppRadii.small)

/** AppRadii 圆角对应的 Shape：radiusControl 12dp。 */
internal val AppShapeControl: Shape = RoundedCornerShape(AppRadii.control)

/** AppRadii 圆角对应的 Shape：radiusCard 18dp。 */
internal val AppShapeCard: Shape = RoundedCornerShape(AppRadii.card)

/** 按组件形状推导焦点环圆角：优先匹配 AppRadii 形状，其次按主题形状阶梯推导。 */
@Composable
internal fun appFocusCornerRadiusFor(shape: Shape): Dp = when (shape) {
    AppShapeSmall -> AppRadii.small
    AppShapeControl -> AppRadii.control
    AppShapeCard -> AppRadii.card
    AppRadii.pill -> AppRadii.control
    else -> AppFocusDefaults.cornerRadiusFor(shape, MaterialTheme.shapes)
}

@Composable
internal fun Modifier.appFocusRing(
    interactionSource: InteractionSource,
    cornerRadius: Dp = AppRadii.control,
    drawPressOverlay: Boolean = false,
): Modifier = this.indication(
    interactionSource = interactionSource,
    indication = rememberAppFocusIndication(
        cornerRadius = cornerRadius,
        drawPressOverlay = drawPressOverlay,
    ),
)

/**
 * 按控件实体 Shape 推导焦点环圆角的便捷挂载：与 rememberAppFocusIndicationForShape 同源，
 * 经 AppFocusDefaults.cornerRadiusFor 把形状圆角映射为焦点环半径（RectangleShape 为 0dp），
 * 供页面自定义可点击/可选择控件直接复用。调用方把同一 InteractionSource 交给点击/选择/手势处理；
 * 焦点描边内缩在布局边界内绘制，可安全置于实体的 clip 内；默认 drawPressOverlay = false 仅叠加焦点环。
 */
@Composable
internal fun Modifier.appFocusRingForShape(
    interactionSource: InteractionSource,
    shape: Shape,
    drawPressOverlay: Boolean = false,
): Modifier = this.indication(
    interactionSource = interactionSource,
    indication = rememberAppFocusIndicationForShape(
        shape = shape,
        drawPressOverlay = drawPressOverlay,
    ),
)
