/*
[INPUT]: 依赖 Compose foundation（Canvas、border、clickable、gestures.awaitEachGesture/awaitFirstDown/drag、interaction.MutableInteractionSource/collectIsPressedAsState、layout（Box/Column/Layout/fillMaxWidth/height/size））、animation.core.animateFloatAsState、Material3.Text、runtime（Composable/State/getValue/mutableIntStateOf/remember/rememberUpdatedState/setValue）、ui（Alignment/Modifier/geometry.CornerRadius/Offset/Size/graphics.Color/graphics.StrokeCap/graphics.graphicsLayer/input.pointer.pointerInput/layout.onSizeChanged/platform.LocalDensity/semantics（ProgressBarRangeInfo/contentDescription/progressBarRangeInfo/semantics/setProgress/stateDescription）/text.style.TextAlign/unit.Constraints）、domain 无关；ui.theme（AppComponentTokens、AppDesignPalette、AppRadii、AppTextStyles、Motion、Spacing、appDesignPalette、rememberAppFocusIndication、tabular）与同包（AppHapticsController、HapticTier、LocalAppHaptics、interactivePointerIcon）
[OUTPUT]: 导出 AppRulerMajorTick、AppRulerOptions（含可选 boundaryValue 阈值边界标记：2dp×28dp textSecondary 刻度线，高于 18dp 主刻度与 10dp 次刻度）、AppRuler 可复用横向刻度尺组件（中性灰主刻度 2dp/次刻度 1dp 与强调色当前值游标、accentSoft 左侧已选区间高亮且左缘等于刻度原点、32dp 圆形主刻度标签 1dp textTertiary 圆环按钮点击跳值、标签行统一命中层按指针 x 取最近中心、步长吸附、非吸附原始显示值游标、震动轻/强两档与松手确认、progressBarRangeInfo/stateDescription/setProgress 语义）；纯数值/选区/命中/触觉规则见同包 AppRulerMath.kt
[POS]: ui/components 的可复用刻度尺组件。视觉由 2dp/1dp 中性灰主/次刻度、强调色当前值游标与当前标签、accentSoft 左侧已选区间（从刻度原点起）、可选阈值边界标记与 textTertiary 圆形标签圆环组成，无衬底无描边无外框无端帽；供播放速度（0.25×–4.0×）、睡眠定时（0–120 分钟）与播放音量（0–300%，100% 阈值边界）面板复用，运行态剩余时间游标不吸附整数网格，编辑态步长吸附。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.roundToInt

private const val RULER_PRESS_SCALE = 0.98f
private const val RULER_MAJOR_TICK_TOLERANCE_RATIO = 0.1f
private const val RULER_LABEL_SELECTED_EPSILON = 0.01f

/** 主刻度标签：value 为吸附档位，label 为可见文案，contentDescription 为无障碍朗读名。 */
data class AppRulerMajorTick(
    val value: Float,
    val label: String,
    val contentDescription: String = label,
)

/**
 * 刻度尺配置：valueRange 与 step 决定可选中档位，minorTickStep 决定绘制次刻度密度，
 * majorTicks 为带标签且可点击跳值的主刻度，strongHapticValues 为震感更强档位，
 * boundaryValue 为可选阈值边界标记（2dp×28dp textSecondary 刻度线，高于普通主刻度）。
 */
data class AppRulerOptions(
    val valueRange: ClosedFloatingPointRange<Float>,
    val step: Float,
    val minorTickStep: Float = step,
    val majorTicks: List<AppRulerMajorTick> = emptyList(),
    val strongHapticValues: List<Float> = emptyList(),
    val circularLabels: Boolean = false,
    val enabled: Boolean = true,
    val contentDescription: String? = null,
    val valueDescription: (Float) -> String = { it.toString() },
    val onValueChangeFinished: (() -> Unit)? = null,
    val boundaryValue: Float? = null,
)

private data class AppRulerVisual(
    val tickColor: Color,
    val accentColor: Color,
    val selectionColor: Color,
    val labelColor: Color,
    val currentLabelColor: Color,
    val labelBorderColor: Color,
    val boundaryColor: Color,
)

private fun resolveAppRulerVisual(
    palette: AppDesignPalette,
    enabled: Boolean,
): AppRulerVisual = AppRulerVisual(
    tickColor = if (enabled) palette.textTertiary else palette.borderControl,
    accentColor = if (enabled) palette.accent else palette.textTertiary,
    selectionColor = if (enabled) palette.accentSoft else palette.surfaceSunken,
    labelColor = palette.textTertiary,
    currentLabelColor = if (enabled) palette.accent else palette.textTertiary,
    labelBorderColor = palette.textTertiary,
    boundaryColor = if (enabled) palette.textSecondary else palette.textTertiary,
)

private data class AppRulerGestureSpec(
    val options: AppRulerOptions,
    val widthPx: Int,
    val insetPx: Float,
    val currentValue: Float,
    val latestOnValueChange: State<(Float) -> Unit>,
    val latestOnFinished: State<(() -> Unit)?>,
    val latestHaptics: State<AppHapticsController>,
)

private fun Modifier.appRulerSemantics(
    displayValue: Float,
    options: AppRulerOptions,
    onValueChange: (Float) -> Unit,
): Modifier {
    val stepCount = appRulerStepCount(options.valueRange, options.step)
    val fraction = appRulerFractionForValue(displayValue, options.valueRange)
    return semantics(mergeDescendants = false) {
        if (options.contentDescription != null) {
            contentDescription = options.contentDescription
        }
        stateDescription = options.valueDescription(displayValue)
        progressBarRangeInfo = ProgressBarRangeInfo(
            current = fraction,
            range = 0f..1f,
            steps = (stepCount - 1).coerceAtLeast(0),
        )
        if (options.enabled) {
            setProgress { target ->
                val targetValue = appRulerValueForFraction(target, options.valueRange, options.step)
                onValueChange(targetValue)
                options.onValueChangeFinished?.invoke()
                true
            }
        }
    }
}

private suspend fun PointerInputScope.appRulerDrag(specProvider: () -> AppRulerGestureSpec) {
    awaitEachGesture {
        val spec = specProvider()
        if (!spec.options.enabled) {
            val blocked = awaitFirstDown(requireUnconsumed = false)
            blocked.consume()
            return@awaitEachGesture
        }
        val down = awaitFirstDown()
        var lastValue = spec.currentValue
        fun emitForPosition(x: Float) {
            val latest = specProvider()
            val target = appRulerValueForPosition(
                x = x,
                widthPx = latest.widthPx.toFloat(),
                insetPx = latest.insetPx,
                range = latest.options.valueRange,
                step = latest.options.step,
            )
            val tier = appRulerHapticTier(
                previousValue = lastValue,
                newValue = target,
                range = latest.options.valueRange,
                step = latest.options.step,
                strongValues = latest.options.strongHapticValues,
            )
            if (tier != null) {
                latest.latestHaptics.value.perform(tier)
            }
            if (target != lastValue) {
                lastValue = target
                latest.latestOnValueChange.value(target)
            }
        }
        emitForPosition(down.position.x)
        drag(down.id) { change ->
            emitForPosition(change.position.x)
            change.consume()
        }
        val latest = specProvider()
        // 松手一次确认震使用选择档。
        latest.latestHaptics.value.perform(HapticTier.SELECT)
        latest.latestOnFinished.value?.invoke()
    }
}

private fun DrawScope.drawAppRuler(
    displayValue: Float,
    options: AppRulerOptions,
    visual: AppRulerVisual,
) {
    val insetPx = AppComponentTokens.RulerHorizontalInset.toPx()
    val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
    val fraction = appRulerFractionForValue(displayValue, options.valueRange)
    val originX = insetPx
    val cursorX = originX + usable * fraction
    val selectionHeightPx = AppComponentTokens.RulerSelectionHeight.toPx()
    val selectionTop = (size.height - selectionHeightPx) / 2f
    val selectionCorner = CornerRadius(AppRadii.small.toPx(), AppRadii.small.toPx())
    val selectionStartX = appRulerSelectionStartPx(insetPx = insetPx, range = options.valueRange, value = displayValue)
    if (selectionStartX != null && cursorX > selectionStartX) {
        drawRoundRect(
            color = visual.selectionColor,
            topLeft = Offset(selectionStartX, selectionTop),
            size = Size(cursorX - selectionStartX, selectionHeightPx),
            cornerRadius = selectionCorner,
        )
    }
    val majorHeightPx = AppComponentTokens.RulerMajorTickHeight.toPx()
    val minorHeightPx = AppComponentTokens.RulerMinorTickHeight.toPx()
    val tickTop = (size.height - majorHeightPx) / 2f
    val majorWidthPx = AppComponentTokens.RulerMajorTickWidth.toPx()
    val minorWidthPx = AppComponentTokens.RulerMinorTickWidth.toPx()
    val majorValues = options.majorTicks.map { it.value }
    val minorStep = options.minorTickStep.takeIf { it > 0f } ?: options.step
    val tickCount = appRulerStepCount(options.valueRange, minorStep)
    val majorTolerance = minorStep * RULER_MAJOR_TICK_TOLERANCE_RATIO
    for (index in 0..tickCount) {
        val tickValue = appRulerValueForIndex(index, options.valueRange, minorStep)
        val isMajor = majorValues.any { majorValue -> abs(majorValue - tickValue) <= majorTolerance }
        val tickHeight = if (isMajor) majorHeightPx else minorHeightPx
        val tickWidth = if (isMajor) majorWidthPx else minorWidthPx
        val tickX = insetPx + usable * appRulerFractionForValue(tickValue, options.valueRange)
        drawLine(
            color = visual.tickColor,
            start = Offset(tickX, tickTop),
            end = Offset(tickX, tickTop + tickHeight),
            strokeWidth = tickWidth,
            cap = StrokeCap.Round,
        )
    }
    options.boundaryValue?.let { boundary ->
        val x = insetPx + usable * appRulerFractionForValue(boundary, options.valueRange)
        val h = AppComponentTokens.RulerBoundaryTickHeight.toPx()
        val top = (size.height - h) / 2f
        drawLine(visual.boundaryColor, Offset(x, top), Offset(x, top + h), AppComponentTokens.RulerMajorTickWidth.toPx(), StrokeCap.Round)
    }
    val cursorHeightPx = AppComponentTokens.RulerCursorHeight.toPx()
    val cursorTop = (size.height - cursorHeightPx) / 2f
    drawLine(
        color = visual.accentColor,
        start = Offset(cursorX, cursorTop),
        end = Offset(cursorX, cursorTop + cursorHeightPx),
        strokeWidth = AppComponentTokens.RulerCursorWidth.toPx(),
        cap = StrokeCap.Round,
    )
}

private data class RulerLabelItem(
    val tick: AppRulerMajorTick,
    val selected: Boolean,
    val options: AppRulerOptions,
    val visual: AppRulerVisual,
)

private fun selectRulerTick(
    index: Int,
    options: AppRulerOptions,
    haptics: AppHapticsController,
    onValueChange: (Float) -> Unit,
) {
    val tick = options.majorTicks.getOrNull(index) ?: return
    haptics.perform(
        appRulerHapticTier(
            previousValue = null,
            newValue = tick.value,
            range = options.valueRange,
            step = options.step,
            strongValues = options.strongHapticValues,
        ) ?: HapticTier.TAP,
    )
    onValueChange(tick.value)
    options.onValueChangeFinished?.invoke()
}

private data class RulerLabelTapSpec(
    val options: AppRulerOptions,
    val widthPx: Int,
    val insetPx: Float,
    val pressSources: List<MutableInteractionSource>,
    val onSelect: (Int) -> Unit,
)

@Composable
private fun RulerLabelRow(
    displayValue: Float,
    options: AppRulerOptions,
    visual: AppRulerVisual,
    onValueChange: (Float) -> Unit,
) {
    val pressSources = remember(options.majorTicks.size) { List(options.majorTicks.size) { MutableInteractionSource() } }
    val haptics = LocalAppHaptics.current
    var widthPx by remember { mutableIntStateOf(0) }
    val insetPx = with(LocalDensity.current) { AppComponentTokens.RulerHorizontalInset.toPx() }
    val selectTick: (Int) -> Unit = { index ->
        selectRulerTick(index = index, options = options, haptics = haptics, onValueChange = onValueChange)
    }
    val tapSpec = RulerLabelTapSpec(
        options = options,
        widthPx = widthPx,
        insetPx = insetPx,
        pressSources = pressSources,
        onSelect = selectTick,
    )
    val latestTapSpec = rememberUpdatedState(tapSpec)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppComponentTokens.TouchTarget)
            .onSizeChanged { widthPx = it.width },
    ) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppComponentTokens.TouchTarget),
            content = {
                options.majorTicks.forEachIndexed { index, tick ->
                    RulerLabelButton(
                        item = RulerLabelItem(
                            tick = tick,
                            selected = abs(tick.value - displayValue) <= options.step * RULER_LABEL_SELECTED_EPSILON,
                            options = options,
                            visual = visual,
                        ),
                        interactionSource = pressSources[index],
                        onSelect = { selectTick(index) },
                    )
                }
            },
        ) { measurables, constraints ->
            val rowWidthPx = constraints.maxWidth
            val rowHeightPx = constraints.maxHeight
            val usable = (rowWidthPx - insetPx * 2f).coerceAtLeast(1f)
            val placeables = measurables.map { it.measure(Constraints()) }
            layout(rowWidthPx, rowHeightPx) {
                placeables.forEachIndexed { index, placeable ->
                    val tick = options.majorTicks[index]
                    val centerX = insetPx + usable * appRulerFractionForValue(tick.value, options.valueRange)
                    val x = (centerX - placeable.width / 2f).roundToInt()
                    val y = ((rowHeightPx - placeable.height) / 2f).roundToInt()
                    placeable.placeRelative(x, y)
                }
            }
        }
        RulerLabelTapOverlay(latestSpec = latestTapSpec)
    }
}

/**
 * 标签行统一命中层：按指针 x 取最近标签中心，重叠的 48dp 热区不再由绘制顺序决定归属。
 * 通过向对应标签的 interactionSource 发送 PressInteraction，保留按压缩放与共享按压覆盖层。
 */
@Composable
private fun BoxScope.RulerLabelTapOverlay(latestSpec: State<RulerLabelTapSpec>) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val spec = latestSpec.value
                        if (!spec.options.enabled) return@detectTapGestures
                        val index = appRulerNearestMajorTickIndex(
                            x = offset.x,
                            widthPx = spec.widthPx.toFloat(),
                            insetPx = spec.insetPx,
                            tickValues = spec.options.majorTicks.map { it.value },
                            range = spec.options.valueRange,
                        )
                        val source = spec.pressSources.getOrNull(index) ?: return@detectTapGestures
                        val press = PressInteraction.Press(offset)
                        source.tryEmit(press)
                        if (tryAwaitRelease()) {
                            source.tryEmit(PressInteraction.Release(press))
                            spec.onSelect(index)
                        } else {
                            source.tryEmit(PressInteraction.Cancel(press))
                        }
                    },
                )
            },
    )
}

@Composable
private fun RulerLabelButton(
    item: RulerLabelItem,
    interactionSource: MutableInteractionSource,
    onSelect: () -> Unit,
) {
    val options = item.options
    val visual = item.visual
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && options.enabled) RULER_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "ruler-label-press",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppComponentTokens.IconButtonCornerRadius,
        drawPressOverlay = true,
    )
    val labelColor = if (item.selected) visual.currentLabelColor else visual.labelColor
    Box(
        modifier = Modifier
            .size(AppComponentTokens.TouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .interactivePointerIcon()
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = options.enabled,
                role = Role.Button,
                onClickLabel = item.tick.contentDescription,
                onClick = onSelect,
            )
            .semantics { contentDescription = item.tick.contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        RulerLabelVisual(
            tick = item.tick,
            labelColor = labelColor,
            circularLabels = options.circularLabels,
            borderColor = visual.labelBorderColor,
        )
    }
}

@Composable
private fun RulerLabelVisual(
    tick: AppRulerMajorTick,
    labelColor: Color,
    circularLabels: Boolean,
    borderColor: Color,
) {
    val labelModifier = if (circularLabels) {
        Modifier
            .size(AppComponentTokens.RulerLabelCircleSize)
            .border(AppComponentTokens.HairlineWidth, borderColor, CircleShape)
    } else {
        Modifier
    }
    Box(modifier = labelModifier, contentAlignment = Alignment.Center) {
        Text(
            text = tick.label,
            style = AppTextStyles.caption.tabular(),
            color = labelColor,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AppRuler(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    options: AppRulerOptions,
) {
    val palette = appDesignPalette
    val displayValue = if (value.isNaN()) {
        options.valueRange.start
    } else {
        value.coerceIn(options.valueRange.start, options.valueRange.endInclusive)
    }
    val visual = resolveAppRulerVisual(palette, options.enabled)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnFinished = rememberUpdatedState(options.onValueChangeFinished)
    val latestHaptics = rememberUpdatedState(LocalAppHaptics.current)
    var widthPx by remember { mutableIntStateOf(0) }
    val insetPx = with(LocalDensity.current) { AppComponentTokens.RulerHorizontalInset.toPx() }
    val spec = AppRulerGestureSpec(
        options = options,
        widthPx = widthPx,
        insetPx = insetPx,
        currentValue = displayValue,
        latestOnValueChange = latestOnValueChange,
        latestOnFinished = latestOnFinished,
        latestHaptics = latestHaptics,
    )
    // pointerInput 的 key 固定为 Unit：拖动中数值重组不会取消手势，手势全程经 provider 读取最新 spec。
    val latestSpec = rememberUpdatedState(spec)
    Column(modifier = modifier.fillMaxWidth()) {
        if (options.majorTicks.isNotEmpty()) {
            RulerLabelRow(
                displayValue = displayValue,
                options = options,
                visual = visual,
                onValueChange = onValueChange,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppComponentTokens.RulerHeight)
                .onSizeChanged { widthPx = it.width }
                .appRulerSemantics(displayValue = displayValue, options = options, onValueChange = onValueChange)
                .pointerInput(Unit) { appRulerDrag { latestSpec.value } },
        ) {
            drawAppRuler(displayValue = displayValue, options = options, visual = visual)
        }
    }
}
