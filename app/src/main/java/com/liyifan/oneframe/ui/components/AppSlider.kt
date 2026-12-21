/*
[INPUT]: 依赖 Compose foundation（Canvas、gestures.awaitEachGesture/awaitFirstDown/drag、layout.fillMaxWidth/height）、runtime（Composable、State、getValue、mutableIntStateOf、remember、rememberUpdatedState、setValue）、ui（Modifier、geometry.CornerRadius/Offset/Size、graphics.drawscope.DrawScope/Stroke、input.pointer.PointerInputScope/pointerInput、layout.onSizeChanged、platform.LocalDensity、semantics.ProgressBarRangeInfo/contentDescription/progressBarRangeInfo/semantics/setProgress）、ui.theme（AppComponentTokens、AppDesignPalette、AppIconSize、appDesignPalette）与同包（AppHapticsController、HapticTier、LocalAppHaptics）
[OUTPUT]: 导出 AppSliderOptions(valueRange, steps, enabled, onValueChangeFinished, contentDescription) 与 AppSlider(value, onValueChange, modifier, options) 自绘滑杆（触摸热区 48dp、轨道 4dp radiusPill surfaceSunken、已播 accent、滑块 16dp 圆形 accent + 2dp surface 边、只在校验步进起步与松手各一次 TAP 触觉、progressBarRangeInfo 与 setProgress 语义）及 internal 纯规则 sliderFractionOf、snapAppSliderFraction、appSliderFractionForPosition
[POS]: ui/components 的新设计滑杆唯一实现。不使用 M3 Slider 外观，手势经 awaitEachGesture + drag 独占处理并支持 steps 离散吸附与无障碍 setProgress；pointerInput 以 Unit 为键经 rememberUpdatedState 读取最新 spec，避免拖动中数值重组取消手势；禁用态用 textTertiary 且不响应手势，不投影。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlin.math.round

private val SliderThumbSize: Dp = AppIconSize.inline
private val SliderTrackHeight: Dp = AppComponentTokens.ProgressHeight
private val SliderThumbBorderWidth: Dp = AppComponentTokens.SelectionBorderWidth

data class AppSliderOptions(
    val valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    val steps: Int = 0,
    val enabled: Boolean = true,
    val onValueChangeFinished: (() -> Unit)? = null,
    val contentDescription: String? = null,
)

private data class AppSliderVisual(
    val trackColor: Color,
    val activeColor: Color,
    val thumbColor: Color,
    val thumbBorderColor: Color,
)

private data class AppSliderGestureSpec(
    val options: AppSliderOptions,
    val widthPx: Int,
    val thumbRadiusPx: Float,
    val span: Float,
    val latestOnValueChange: State<(Float) -> Unit>,
    val latestOnFinished: State<(() -> Unit)?>,
    val latestHaptics: State<AppHapticsController>,
)

internal fun sliderFractionOf(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
): Float {
    val span = range.endInclusive - range.start
    if (span <= 0f) return 0f
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

internal fun snapAppSliderFraction(
    fraction: Float,
    steps: Int,
): Float {
    val clamped = fraction.coerceIn(0f, 1f)
    if (steps <= 0) return clamped
    val intervals = steps + 1
    return (round(clamped * intervals) / intervals).coerceIn(0f, 1f)
}

internal fun appSliderFractionForPosition(
    x: Float,
    widthPx: Float,
    thumbRadiusPx: Float,
): Float {
    if (widthPx <= 0f) return 0f
    val usable = (widthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)
    return ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
}

private fun resolveAppSliderVisual(
    palette: AppDesignPalette,
    enabled: Boolean,
): AppSliderVisual = AppSliderVisual(
    trackColor = palette.surfaceSunken,
    activeColor = if (enabled) palette.accent else palette.textTertiary,
    thumbColor = if (enabled) palette.accent else palette.textTertiary,
    thumbBorderColor = palette.surface,
)

private fun Modifier.appSliderSemantics(
    fraction: Float,
    options: AppSliderOptions,
    onValueChange: (Float) -> Unit,
): Modifier {
    val span = options.valueRange.endInclusive - options.valueRange.start
    return semantics {
        if (options.contentDescription != null) {
            contentDescription = options.contentDescription
        }
        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f, options.steps)
        if (options.enabled) {
            setProgress { target ->
                val snapped = snapAppSliderFraction(target, options.steps)
                onValueChange(options.valueRange.start + snapped * span)
                true
            }
        }
    }
}

private suspend fun PointerInputScope.appSliderDrag(specProvider: () -> AppSliderGestureSpec) {
    awaitEachGesture {
        val spec = specProvider()
        if (!spec.options.enabled) {
            val blocked = awaitFirstDown(requireUnconsumed = false)
            blocked.consume()
            return@awaitEachGesture
        }
        val span = spec.span
        val start = spec.options.valueRange.start
        val down = awaitFirstDown()
        val downFraction = snapAppSliderFraction(
            appSliderFractionForPosition(down.position.x, spec.widthPx.toFloat(), spec.thumbRadiusPx),
            spec.options.steps,
        )
        spec.latestOnValueChange.value(start + downFraction * span)
        spec.latestHaptics.value.perform(HapticTier.TAP)
        drag(down.id) { change ->
            // 每次移动读取最新 spec：拖动中数值重组不会取消 pointerInput 协程，回调与宽度始终为最新值。
            val latest = specProvider()
            val dragFraction = snapAppSliderFraction(
                appSliderFractionForPosition(change.position.x, latest.widthPx.toFloat(), latest.thumbRadiusPx),
                latest.options.steps,
            )
            latest.latestOnValueChange.value(latest.options.valueRange.start + dragFraction * latest.span)
            change.consume()
        }
        val latest = specProvider()
        latest.latestHaptics.value.perform(HapticTier.TAP)
        latest.latestOnFinished.value?.invoke()
    }
}

private fun DrawScope.drawAppSlider(
    fraction: Float,
    visual: AppSliderVisual,
    thumbRadiusPx: Float,
) {
    val centerY = size.height / 2f
    val trackHeightPx = SliderTrackHeight.toPx()
    val borderWidthPx = SliderThumbBorderWidth.toPx()
    val trackTop = centerY - trackHeightPx / 2f
    val trackCorner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
    drawRoundRect(
        color = visual.trackColor,
        topLeft = Offset(0f, trackTop),
        size = Size(size.width, trackHeightPx),
        cornerRadius = trackCorner,
    )
    val usableWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(0f)
    val thumbX = thumbRadiusPx + usableWidth * fraction
    if (thumbX > 0f) {
        drawRoundRect(
            color = visual.activeColor,
            topLeft = Offset(0f, trackTop),
            size = Size(thumbX, trackHeightPx),
            cornerRadius = trackCorner,
        )
    }
    drawCircle(color = visual.thumbColor, radius = thumbRadiusPx, center = Offset(thumbX, centerY))
    drawCircle(
        color = visual.thumbBorderColor,
        radius = (thumbRadiusPx - borderWidthPx / 2f).coerceAtLeast(0f),
        center = Offset(thumbX, centerY),
        style = Stroke(width = borderWidthPx),
    )
}

@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    options: AppSliderOptions = AppSliderOptions(),
) {
    val palette = appDesignPalette
    val fraction = sliderFractionOf(value, options.valueRange)
    val visual = resolveAppSliderVisual(palette, options.enabled)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnFinished = rememberUpdatedState(options.onValueChangeFinished)
    val latestHaptics = rememberUpdatedState(LocalAppHaptics.current)
    val thumbRadiusPx = with(LocalDensity.current) { (SliderThumbSize / 2f).toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val spec = AppSliderGestureSpec(
        options = options,
        widthPx = widthPx,
        thumbRadiusPx = thumbRadiusPx,
        span = options.valueRange.endInclusive - options.valueRange.start,
        latestOnValueChange = latestOnValueChange,
        latestOnFinished = latestOnFinished,
        latestHaptics = latestHaptics,
    )
    // pointerInput 的 key 固定为 Unit：spec 每次重组都是新实例，作为 key 会在数值变化触发重组时
    // 取消拖动协程，表现为只识别第一次按下位置。手势全程经 provider 读取最新 spec。
    val latestSpec = rememberUpdatedState(spec)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(AppComponentTokens.TouchTarget)
            .onSizeChanged { widthPx = it.width }
            .appSliderSemantics(fraction = fraction, options = options, onValueChange = onValueChange)
            .pointerInput(Unit) { appSliderDrag { latestSpec.value } },
    ) {
        drawAppSlider(fraction = fraction, visual = visual, thumbRadiusPx = thumbRadiusPx)
    }
}
