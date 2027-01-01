/*
[INPUT]: 依赖 Compose foundation（Canvas、gestures.awaitEachGesture/awaitFirstDown/drag、layout.fillMaxWidth/height）、runtime（Composable、State、getValue、mutableIntStateOf、remember、rememberUpdatedState、setValue）、ui（Modifier、geometry.CornerRadius/Offset/Size、graphics.StrokeCap、graphics.drawscope.DrawScope/Stroke、input.pointer.PointerInputChange/PointerInputScope/pointerInput、layout.onSizeChanged、platform.LocalDensity、semantics.ProgressBarRangeInfo/contentDescription/progressBarRangeInfo/semantics/setProgress）、ui.theme（AppComponentTokens、AppDesignPalette、AppIconSize、appDesignPalette）与同包（AppHapticsController、HapticTier、LocalAppHaptics、AppSliderMath 纯规则）
[OUTPUT]: 导出 AppSliderOptions(valueRange, steps, enabled, onValueChangeFinished, contentDescription, centerTickValue, magneticAnchors, magneticRange, strongHapticValues, onDoubleTap) 与 AppSlider(value, onValueChange, modifier, options) 自绘滑杆（触摸热区 48dp、轨道 4dp radiusPill surfaceSunken、已播 accent、滑块 16dp 圆形 accent + 2dp surface 边、可选 centerTickValue 中心刻度线（2dp×28dp textTertiary 中性灰，绘制在轨道与滑块之下且高于 16dp 滑块直径，居中时上下各外伸 6dp）、magneticAnchors+magneticRange 磁吸、strongHapticValues 非空时按值变化逐档 TAP / 跨到强档 SELECT、为空时保持旧行为（起步与松手各一次 TAP）、onDoubleTap 双击回调（SELECT 触觉，回调自行提交）、progressBarRangeInfo 与 setProgress 语义（setProgress 后回调 onValueChangeFinished））；纯数值与触觉规则见同包 AppSliderMath.kt
[POS]: ui/components 的新设计滑杆唯一实现。不使用 M3 Slider 外观，手势经 awaitEachGesture + drag 独占处理并支持 steps 离散吸附、磁吸与无障碍 setProgress；中心刻度线先画在轨道之下，已播轨道不被刻度切分、0 dB 滑块居中时上下外伸段仍可见；pointerInput 以 Unit 为键经 rememberUpdatedState 读取最新 spec，避免拖动中数值重组取消手势；double-tap 判定经组合内稳定 tracker 记录首击 down 时间与位置，第二击未拖动时触发 onDoubleTap 且不先改写数值；禁用态用 textTertiary 且不响应手势，不投影。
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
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

private val SliderThumbSize: Dp = AppIconSize.inline
private val SliderTrackHeight: Dp = AppComponentTokens.ProgressHeight
private val SliderThumbBorderWidth: Dp = AppComponentTokens.SelectionBorderWidth
private const val DOUBLE_TAP_SLOP_MULTIPLIER: Float = 2f

data class AppSliderOptions(
    val valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    val steps: Int = 0,
    val enabled: Boolean = true,
    val onValueChangeFinished: (() -> Unit)? = null,
    val contentDescription: String? = null,
    val centerTickValue: Float? = null,
    val magneticAnchors: List<Float> = emptyList(),
    val magneticRange: Float = 0f,
    val strongHapticValues: List<Float> = emptyList(),
    val onDoubleTap: (() -> Unit)? = null,
)

private data class AppSliderVisual(
    val trackColor: Color,
    val activeColor: Color,
    val thumbColor: Color,
    val thumbBorderColor: Color,
    val centerTickColor: Color,
)

private class AppSliderTapTracker {
    var lastTapDownUptimeMs: Long = 0L
    var lastTapPosition: Offset = Offset.Unspecified
}

private data class AppSliderGestureSpec(
    val options: AppSliderOptions,
    val widthPx: Int,
    val thumbRadiusPx: Float,
    val currentValue: Float,
    val latestOnValueChange: State<(Float) -> Unit>,
    val latestOnFinished: State<(() -> Unit)?>,
    val latestHaptics: State<AppHapticsController>,
    val tapTracker: AppSliderTapTracker,
)

private fun resolveAppSliderVisual(
    palette: AppDesignPalette,
    enabled: Boolean,
): AppSliderVisual = AppSliderVisual(
    trackColor = palette.surfaceSunken,
    activeColor = if (enabled) palette.accent else palette.textTertiary,
    thumbColor = if (enabled) palette.accent else palette.textTertiary,
    thumbBorderColor = palette.surface,
    centerTickColor = if (enabled) palette.textTertiary else palette.borderControl,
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
                val rawValue = options.valueRange.start + target.coerceIn(0f, 1f) * span
                onValueChange(
                    appSliderSnapValue(
                        rawValue = rawValue,
                        range = options.valueRange,
                        steps = options.steps,
                        magneticAnchors = options.magneticAnchors,
                        magneticRange = options.magneticRange,
                    ),
                )
                options.onValueChangeFinished?.invoke()
                true
            }
        }
    }
}

private fun matchesDoubleTap(
    down: PointerInputChange,
    tracker: AppSliderTapTracker,
    doubleTapTimeoutMs: Long,
    touchSlopPx: Float,
): Boolean {
    if (tracker.lastTapDownUptimeMs <= 0L) return false
    if (down.uptimeMillis - tracker.lastTapDownUptimeMs > doubleTapTimeoutMs) return false
    return (down.position - tracker.lastTapPosition).getDistance() <= touchSlopPx * DOUBLE_TAP_SLOP_MULTIPLIER
}

private fun emitSliderHaptic(
    spec: AppSliderGestureSpec,
    previousValue: Float,
    newValue: Float,
    changed: Boolean,
    fromDown: Boolean,
) {
    val strongValues = spec.options.strongHapticValues
    if (strongValues.isEmpty()) {
        if (fromDown) spec.latestHaptics.value.perform(HapticTier.TAP)
        return
    }
    if (changed) {
        appSliderHapticTier(previousValue, newValue, strongValues)?.let { tier ->
            spec.latestHaptics.value.perform(tier)
        }
    } else if (fromDown) {
        spec.latestHaptics.value.perform(HapticTier.TAP)
    }
}

private fun applySliderPosition(
    x: Float,
    fromDown: Boolean,
    previousValue: Float,
    specProvider: () -> AppSliderGestureSpec,
): Float {
    val latest = specProvider()
    val target = appSliderValueForPosition(
        x = x,
        widthPx = latest.widthPx.toFloat(),
        thumbRadiusPx = latest.thumbRadiusPx,
        options = latest.options,
    )
    val changed = target != previousValue
    if (changed) {
        latest.latestOnValueChange.value(target)
    }
    emitSliderHaptic(
        spec = latest,
        previousValue = previousValue,
        newValue = target,
        changed = changed,
        fromDown = fromDown,
    )
    return target
}

private suspend fun PointerInputScope.appSliderDrag(specProvider: () -> AppSliderGestureSpec) {
    awaitEachGesture {
        val spec = specProvider()
        if (!spec.options.enabled) {
            val blocked = awaitFirstDown(requireUnconsumed = false)
            blocked.consume()
            return@awaitEachGesture
        }
        val down = awaitFirstDown()
        val tracker = spec.tapTracker
        val doubleTapEnabled = spec.options.onDoubleTap != null
        val isDoubleTapCandidate = doubleTapEnabled &&
            matchesDoubleTap(
                down = down,
                tracker = tracker,
                doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis,
                touchSlopPx = viewConfiguration.touchSlop,
            )
        var lastValue = spec.currentValue
        var dragged = false
        // 双击候选的第二次按下先不改值：若未构成拖动，抬手时交给 onDoubleTap 统一归零提交。
        if (!isDoubleTapCandidate) {
            lastValue = applySliderPosition(
                x = down.position.x,
                fromDown = true,
                previousValue = lastValue,
                specProvider = specProvider,
            )
        }
        drag(down.id) { change ->
            dragged = true
            lastValue = applySliderPosition(
                x = change.position.x,
                fromDown = false,
                previousValue = lastValue,
                specProvider = specProvider,
            )
            change.consume()
        }
        val latest = specProvider()
        if (isDoubleTapCandidate && !dragged) {
            tracker.lastTapDownUptimeMs = 0L
            latest.latestHaptics.value.perform(HapticTier.SELECT)
            latest.options.onDoubleTap?.invoke()
            return@awaitEachGesture
        }
        if (doubleTapEnabled) {
            tracker.lastTapDownUptimeMs = if (dragged) 0L else down.uptimeMillis
            if (!dragged) tracker.lastTapPosition = down.position
        }
        if (latest.options.strongHapticValues.isEmpty()) {
            latest.latestHaptics.value.perform(HapticTier.TAP)
        }
        latest.latestOnFinished.value?.invoke()
    }
}

private fun DrawScope.drawAppSlider(
    fraction: Float,
    visual: AppSliderVisual,
    thumbRadiusPx: Float,
    centerTickFraction: Float?,
) {
    val centerY = size.height / 2f
    val trackHeightPx = SliderTrackHeight.toPx()
    val borderWidthPx = SliderThumbBorderWidth.toPx()
    val trackTop = centerY - trackHeightPx / 2f
    val trackCorner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
    val usableWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(0f)
    if (centerTickFraction != null) {
        // 中心刻度线先于轨道与滑块绘制：中段被轨道覆盖、已播段不再被刻度划开，外伸段在 surface 上保持 ≥3:1。
        val tickX = thumbRadiusPx + usableWidth * centerTickFraction
        val tickHalfHeightPx = AppComponentTokens.SliderCenterTickHeight.toPx() / 2f
        drawLine(
            color = visual.centerTickColor,
            start = Offset(tickX, centerY - tickHalfHeightPx),
            end = Offset(tickX, centerY + tickHalfHeightPx),
            strokeWidth = AppComponentTokens.SliderCenterTickWidth.toPx(),
            cap = StrokeCap.Round,
        )
    }
    drawRoundRect(
        color = visual.trackColor,
        topLeft = Offset(0f, trackTop),
        size = Size(size.width, trackHeightPx),
        cornerRadius = trackCorner,
    )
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
    val centerTickFraction = options.centerTickValue?.let { tickValue ->
        sliderFractionOf(tickValue, options.valueRange)
    }
    val visual = resolveAppSliderVisual(palette, options.enabled)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnFinished = rememberUpdatedState(options.onValueChangeFinished)
    val latestHaptics = rememberUpdatedState(LocalAppHaptics.current)
    val tapTracker = remember { AppSliderTapTracker() }
    val thumbRadiusPx = with(LocalDensity.current) { (SliderThumbSize / 2f).toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val spec = AppSliderGestureSpec(
        options = options,
        widthPx = widthPx,
        thumbRadiusPx = thumbRadiusPx,
        currentValue = value,
        latestOnValueChange = latestOnValueChange,
        latestOnFinished = latestOnFinished,
        latestHaptics = latestHaptics,
        tapTracker = tapTracker,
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
        drawAppSlider(
            fraction = fraction,
            visual = visual,
            thumbRadiusPx = thumbRadiusPx,
            centerTickFraction = centerTickFraction,
        )
    }
}
