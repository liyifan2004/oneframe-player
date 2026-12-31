/*
[INPUT]: 依赖 Compose foundation 的 IndicationNodeFactory、InteractionSource、FocusInteraction、PressInteraction，runtime（Composable、getValue、remember、rememberUpdatedState），ui 的 Modifier.Node、DrawModifierNode、invalidateDraw、几何与绘图（CornerRadius、Offset、Size、Color、ContentDrawScope、Stroke、RectangleShape）及 Dp；依赖 material3.Shapes、MaterialTheme、ui.graphics.Shape；依赖同包 AppComponentTokens、appColors 与 ui.components.rememberTelevisionOrKeyboardInput
[OUTPUT]: 导出 AppFocusDefaults 常量（含 TV 描边、焦点底色、NeutralPressAlpha 10% 中性按压透明度与 cornerRadiusFor(shape, shapes) 形状半径推导，RectangleShape 推导 0dp）、AppFocusIndication（IndicationNodeFactory，颜色与 TV 增强经快照读取的动态提供者，手机双色 2dp 内描边 / TV 与键盘输入 3dp 外圈 + 2dp 内圈 + 焦点底色，含按压覆盖层；另由 NeutralPressIndication 提供 10% 单色中性按压）、AppPressIndication（仅绘制同一按压覆盖层的 IndicationNodeFactory）与 rememberAppFocusIndication、rememberAppFocusIndicationForShape、rememberAppPressIndication、rememberNeutralPressIndication 组合函数
[POS]: ui/theme 的 TV 与键盘焦点视觉及全局唯一按压反馈唯一实现。drawPressOverlay 默认 true；OneFrameTheme 把 drawPressOverlay = true 的实例注入 LocalIndication，供 clickable/combinedClickable/selectable/toggleable 与共享交互组件全局统一绘制焦点环与按压覆盖层且不叠加 Material3 ripple；drawPressOverlay = false 仅用于只需焦点环的滑块与可聚焦状态控件经 Modifier.indication 叠加焦点环；触控热区与视觉盒分离的控件在视觉盒上挂 rememberAppPressIndication 只绘制同一按压覆盖层，使按压层形状与边界等于控件自身；按形状圆角对齐的组件经 rememberAppFocusIndicationForShape 以 MaterialTheme.shapes 推导焦点环半径。焦点环实例跨主题动画与输入模式切换保持稳定，节点在绘制期读取最新 accent/onAccent 与 TV 增强标记并仅触发重绘，不重建节点、不丢已聚焦状态。触屏手机维持边界内侧 accent 2dp + onAccent 2dp 双色内描边；TV/键盘输入下 enhancedForTv = true 时外扩视觉强度：3dp accent 外圈 + 2dp onAccent 内圈 + 16% accent 焦点底色。按压覆盖层叠加 16% accent 与 12% onAccent 圆角矩形；rememberNeutralPressIndication 经 NeutralPressIndication 为 RootTabShell 页签项绘制单层 10% textPrimary 中性按压。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

object AppFocusDefaults {
    val CornerRadius: Dp = AppComponentTokens.ShapeCornerRadiusSmall
    val StrokeWidth: Dp = 2.dp

    /** 焦点环内圈 onAccent 描边宽度；与 StrokeWidth 同为 2dp，保证 accent 实底上焦点环不退化。 */
    val InnerStrokeWidth: Dp = 2.dp

    /** TV/键盘输入焦点环外圈 accent 描边宽度（10-foot 可见增强）。 */
    val TvStrokeWidth: Dp = 3.dp

    /** TV/键盘输入焦点环内圈 onAccent 描边宽度。 */
    val TvInnerStrokeWidth: Dp = 2.dp

    /** TV/键盘输入焦点底色（accent 半透明覆盖，增强远距离可见性）。 */
    const val TvFocusWashAlpha: Float = 0.16f

    const val PressAccentAlpha: Float = 0.16f
    const val PressOnAccentAlpha: Float = 0.12f
    const val NeutralPressAlpha: Float = 0.10f

    /** 由控件形状推导焦点环圆角：RectangleShape 为 0dp，匹配主题圆角阶梯时取对应半径，其余形状回退默认 12dp。 */
    fun cornerRadiusFor(shape: Shape, shapes: Shapes): Dp = when (shape) {
        RectangleShape -> 0.dp
        shapes.extraSmall -> AppComponentTokens.ShapeCornerRadiusExtraSmall
        shapes.small -> AppComponentTokens.ShapeCornerRadiusSmall
        shapes.medium -> AppComponentTokens.ShapeCornerRadiusMedium
        shapes.large -> AppComponentTokens.ShapeCornerRadiusLarge
        shapes.extraLarge -> AppComponentTokens.ShapeCornerRadiusExtraLarge
        else -> CornerRadius
    }
}

private val FocusEdgeMargin: Dp = 0.5.dp

private data class AppFocusColors(
    val accent: () -> Color,
    val onAccent: () -> Color,
    val pressTint: (() -> Color)? = null,
)

class AppFocusIndication(
    private val accentColor: () -> Color,
    private val onAccentColor: () -> Color,
    private val cornerRadius: Dp = AppFocusDefaults.CornerRadius,
    private val strokeWidth: Dp = AppFocusDefaults.StrokeWidth,
    private val drawPressOverlay: Boolean = true,
    private val enhancedForTv: () -> Boolean = { false },
) : IndicationNodeFactory {

    constructor(
        accentColor: Color,
        onAccentColor: Color,
        cornerRadius: Dp = AppFocusDefaults.CornerRadius,
        strokeWidth: Dp = AppFocusDefaults.StrokeWidth,
        drawPressOverlay: Boolean = true,
        enhancedForTv: Boolean = false,
    ) : this(
        accentColor = { accentColor },
        onAccentColor = { onAccentColor },
        cornerRadius = cornerRadius,
        strokeWidth = strokeWidth,
        drawPressOverlay = drawPressOverlay,
        enhancedForTv = { enhancedForTv },
    )

    override fun create(interactionSource: InteractionSource): DelegatableNode = AppFocusIndicationNode(
        interactionSource = interactionSource,
        colors = AppFocusColors(accent = accentColor, onAccent = onAccentColor),
        cornerRadius = cornerRadius,
        strokeWidth = strokeWidth,
        drawPressOverlay = drawPressOverlay,
        enhancedForTv = enhancedForTv,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AppFocusIndication) return false
        return accentColor == other.accentColor &&
            onAccentColor == other.onAccentColor &&
            cornerRadius == other.cornerRadius &&
            strokeWidth == other.strokeWidth &&
            drawPressOverlay == other.drawPressOverlay &&
            enhancedForTv == other.enhancedForTv
    }

    override fun hashCode(): Int {
        var result = accentColor.hashCode()
        result = 31 * result + onAccentColor.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        result = 31 * result + strokeWidth.hashCode()
        result = 31 * result + drawPressOverlay.hashCode()
        result = 31 * result + enhancedForTv.hashCode()
        return result
    }
}

/** 仅绘制统一按压覆盖层的指示：用于触控热区与视觉盒分离的控件，使按压层贴在视觉盒形状边界内。 */
class AppPressIndication(
    private val accentColor: () -> Color,
    private val onAccentColor: () -> Color,
    private val cornerRadius: Dp = AppFocusDefaults.CornerRadius,
) : IndicationNodeFactory {

    constructor(
        accentColor: Color,
        onAccentColor: Color,
        cornerRadius: Dp = AppFocusDefaults.CornerRadius,
    ) : this(
        accentColor = { accentColor },
        onAccentColor = { onAccentColor },
        cornerRadius = cornerRadius,
    )

    override fun create(interactionSource: InteractionSource): DelegatableNode = AppPressIndicationNode(
        interactionSource = interactionSource,
        accentColor = accentColor,
        onAccentColor = onAccentColor,
        cornerRadius = cornerRadius,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AppPressIndication) return false
        return accentColor == other.accentColor &&
            onAccentColor == other.onAccentColor &&
            cornerRadius == other.cornerRadius
    }

    override fun hashCode(): Int {
        var result = accentColor.hashCode()
        result = 31 * result + onAccentColor.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        return result
    }
}

/** 底部导航等场景的按压指示：焦点环保留 accent 双色，按压覆盖层改为单层 10% 中性色。 */
private class NeutralPressIndication(
    private val accentColor: () -> Color,
    private val onAccentColor: () -> Color,
    private val pressTintColor: () -> Color,
    private val cornerRadius: Dp,
    private val drawPressOverlay: Boolean,
    private val enhancedForTv: () -> Boolean,
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode = AppFocusIndicationNode(
        interactionSource = interactionSource,
        colors = AppFocusColors(
            accent = accentColor,
            onAccent = onAccentColor,
            pressTint = pressTintColor,
        ),
        cornerRadius = cornerRadius,
        strokeWidth = AppFocusDefaults.StrokeWidth,
        drawPressOverlay = drawPressOverlay,
        enhancedForTv = enhancedForTv,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NeutralPressIndication) return false
        return accentColor == other.accentColor &&
            onAccentColor == other.onAccentColor &&
            pressTintColor == other.pressTintColor &&
            cornerRadius == other.cornerRadius &&
            drawPressOverlay == other.drawPressOverlay &&
            enhancedForTv == other.enhancedForTv
    }

    override fun hashCode(): Int {
        var result = accentColor.hashCode()
        result = 31 * result + onAccentColor.hashCode()
        result = 31 * result + pressTintColor.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        result = 31 * result + drawPressOverlay.hashCode()
        result = 31 * result + enhancedForTv.hashCode()
        return result
    }
}

@Composable
fun rememberAppFocusIndication(
    cornerRadius: Dp = AppFocusDefaults.CornerRadius,
    drawPressOverlay: Boolean = true,
): AppFocusIndication {
    val colors = appColors
    val enhancedForTv = rememberTelevisionOrKeyboardInput()
    val currentAccent by rememberUpdatedState(colors.accent)
    val currentOnAccent by rememberUpdatedState(colors.onAccent)
    val currentEnhancedForTv by rememberUpdatedState(enhancedForTv)
    return remember(cornerRadius, drawPressOverlay) {
        AppFocusIndication(
            accentColor = { currentAccent },
            onAccentColor = { currentOnAccent },
            cornerRadius = cornerRadius,
            drawPressOverlay = drawPressOverlay,
            enhancedForTv = { currentEnhancedForTv },
        )
    }
}

/** 按控件形状经主题圆角阶梯推导焦点环圆角，供自定义 selectable/clickable 与 TextButton 等对齐实体形状。 */
@Composable
fun rememberAppFocusIndicationForShape(
    shape: Shape,
    drawPressOverlay: Boolean = true,
): AppFocusIndication {
    val shapes = MaterialTheme.shapes
    val cornerRadius = remember(shape, shapes) {
        AppFocusDefaults.cornerRadiusFor(shape, shapes)
    }
    return rememberAppFocusIndication(
        cornerRadius = cornerRadius,
        drawPressOverlay = drawPressOverlay,
    )
}

/** 共享按压覆盖层指示：只绘制 16% accent + 12% onAccent 圆角矩形，不绘制焦点环，供视觉盒单独挂载。 */
@Composable
fun rememberAppPressIndication(
    cornerRadius: Dp = AppFocusDefaults.CornerRadius,
): AppPressIndication {
    val colors = appColors
    val currentAccent by rememberUpdatedState(colors.accent)
    val currentOnAccent by rememberUpdatedState(colors.onAccent)
    return remember(cornerRadius) {
        AppPressIndication(
            accentColor = { currentAccent },
            onAccentColor = { currentOnAccent },
            cornerRadius = cornerRadius,
        )
    }
}

/** 中性按压指示：焦点环保持 accent 双色，按压覆盖层改为单层 10% textPrimary。 */
@Composable
fun rememberNeutralPressIndication(
    cornerRadius: Dp = AppFocusDefaults.CornerRadius,
    drawPressOverlay: Boolean = true,
): IndicationNodeFactory {
    val palette = appDesignPalette
    val enhancedForTv = rememberTelevisionOrKeyboardInput()
    val currentAccent by rememberUpdatedState(palette.accent)
    val currentOnAccent by rememberUpdatedState(palette.onAccent)
    val currentNeutralPress by rememberUpdatedState(palette.textPrimary)
    val currentEnhancedForTv by rememberUpdatedState(enhancedForTv)
    return remember(cornerRadius, drawPressOverlay) {
        NeutralPressIndication(
            accentColor = { currentAccent },
            onAccentColor = { currentOnAccent },
            pressTintColor = { currentNeutralPress },
            cornerRadius = cornerRadius,
            drawPressOverlay = drawPressOverlay,
            enhancedForTv = { currentEnhancedForTv },
        )
    }
}

private fun ContentDrawScope.drawAppPressOverlay(
    radius: Float,
    accent: Color,
    onAccent: Color,
    tint: (() -> Color)? = null,
) {
    val corner = CornerRadius(radius, radius)
    if (tint != null) {
        drawRoundRect(
            color = tint().copy(alpha = AppFocusDefaults.NeutralPressAlpha),
            cornerRadius = corner,
        )
        return
    }
    drawRoundRect(
        color = onAccent.copy(alpha = AppFocusDefaults.PressOnAccentAlpha),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = accent.copy(alpha = AppFocusDefaults.PressAccentAlpha),
        cornerRadius = corner,
    )
}

private class AppPressIndicationNode(
    private val interactionSource: InteractionSource,
    private val accentColor: () -> Color,
    private val onAccentColor: () -> Color,
    private val cornerRadius: Dp,
) : Modifier.Node(),
    DrawModifierNode {

    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressed = true
                        invalidateDraw()
                    }
                    is PressInteraction.Release -> {
                        if (pressed) {
                            pressed = false
                            invalidateDraw()
                        }
                    }
                    is PressInteraction.Cancel -> {
                        if (pressed) {
                            pressed = false
                            invalidateDraw()
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!pressed || size.width <= 0f || size.height <= 0f) return
        val radius = cornerRadius.toPx().coerceIn(0f, minOf(size.width, size.height) / 2f)
        drawAppPressOverlay(
            radius = radius,
            accent = accentColor(),
            onAccent = onAccentColor(),
        )
    }
}

private class AppFocusIndicationNode(
    private val interactionSource: InteractionSource,
    private val colors: AppFocusColors,
    private val cornerRadius: Dp,
    private val strokeWidth: Dp,
    private val drawPressOverlay: Boolean,
    private val enhancedForTv: () -> Boolean,
) : Modifier.Node(),
    DrawModifierNode {

    private var focused = false
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> {
                        focused = true
                        invalidateDraw()
                    }
                    is FocusInteraction.Unfocus -> {
                        focused = false
                        invalidateDraw()
                    }
                    is PressInteraction.Press -> {
                        if (drawPressOverlay) {
                            pressed = true
                            invalidateDraw()
                        }
                    }
                    is PressInteraction.Release -> {
                        if (pressed) {
                            pressed = false
                            invalidateDraw()
                        }
                    }
                    is PressInteraction.Cancel -> {
                        if (pressed) {
                            pressed = false
                            invalidateDraw()
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.width <= 0f || size.height <= 0f) return
        val accent = colors.accent()
        val onAccent = colors.onAccent()
        val enhanced = enhancedForTv()
        val radius = cornerRadius.toPx().coerceIn(0f, minOf(size.width, size.height) / 2f)
        if (drawPressOverlay && pressed) {
            drawPressOverlay(radius, accent, onAccent)
        }
        if (focused) {
            drawFocusRing(radius, accent, onAccent, enhanced)
        }
    }

    private fun ContentDrawScope.drawPressOverlay(radius: Float, accent: Color, onAccent: Color) {
        drawAppPressOverlay(
            radius = radius,
            accent = accent,
            onAccent = onAccent,
            tint = colors.pressTint,
        )
    }

    private fun ContentDrawScope.drawFocusRing(
        radius: Float,
        accent: Color,
        onAccent: Color,
        enhanced: Boolean,
    ) {
        if (enhanced) {
            drawRoundRect(
                color = accent.copy(alpha = AppFocusDefaults.TvFocusWashAlpha),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
        val stroke = if (enhanced) {
            maxOf(strokeWidth, AppFocusDefaults.TvStrokeWidth).toPx()
        } else {
            strokeWidth.toPx()
        }
        val accentInset = FocusEdgeMargin.toPx() + stroke / 2f
        val accentWidth = size.width - accentInset * 2f
        val accentHeight = size.height - accentInset * 2f
        if (accentWidth <= 0f || accentHeight <= 0f) return
        val accentCorner = (radius - accentInset).coerceAtLeast(0f)
        drawRoundRect(
            color = accent,
            topLeft = Offset(accentInset, accentInset),
            size = Size(accentWidth, accentHeight),
            cornerRadius = CornerRadius(accentCorner, accentCorner),
            style = Stroke(width = stroke),
        )
        val innerStroke = (
            if (enhanced) AppFocusDefaults.TvInnerStrokeWidth else AppFocusDefaults.InnerStrokeWidth
            ).toPx()
        val innerInset = accentInset + stroke / 2f + innerStroke / 2f
        val innerWidth = size.width - innerInset * 2f
        val innerHeight = size.height - innerInset * 2f
        if (innerWidth <= 0f || innerHeight <= 0f) return
        val innerCorner = (radius - innerInset).coerceAtLeast(0f)
        drawRoundRect(
            color = onAccent,
            topLeft = Offset(innerInset, innerInset),
            size = Size(innerWidth, innerHeight),
            cornerRadius = CornerRadius(innerCorner, innerCorner),
            style = Stroke(width = innerStroke),
        )
    }
}
