/*
[INPUT]: 依赖 kotlin.math.roundToInt 与同包 AppHapticsController 无关的 HapticTier；无 Android/Compose 状态依赖
[OUTPUT]: 导出 internal 纯规则 appRulerStepCount、appRulerValueForIndex、appRulerSnapValue、appRulerFractionForValue、appRulerValueForFraction、appRulerValueForPosition、appRulerHapticTier（previousValue 非空按跨档判定，null 按目标整档判定）
[POS]: ui/components 刻度尺组件 AppRuler 的纯数值与触觉规则层。负责步长吸附、像素位置与档位换算以及轻/强两档震动分级，供 AppRuler 手势与主刻度标签复用并供 JVM/组件单测直接验证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import kotlin.math.roundToInt

private const val RULER_VALUE_SCALE = 10_000f

internal fun appRulerStepCount(
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Int {
    val span = range.endInclusive - range.start
    if (step <= 0f || span <= 0f) return 0
    return (span / step).roundToInt().coerceAtLeast(1)
}

private fun roundRulerValue(value: Float): Float = (value * RULER_VALUE_SCALE).roundToInt() / RULER_VALUE_SCALE

internal fun appRulerValueForIndex(
    index: Int,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    val count = appRulerStepCount(range, step)
    val clampedIndex = index.coerceIn(0, count)
    if (step <= 0f || count == 0) return range.start
    return roundRulerValue(range.start + clampedIndex * step).coerceIn(range.start, range.endInclusive)
}

private fun appRulerIndexForValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Int {
    val count = appRulerStepCount(range, step)
    if (step <= 0f || count == 0) return 0
    val clamped = value.coerceIn(range.start, range.endInclusive)
    return ((clamped - range.start) / step).roundToInt().coerceIn(0, count)
}

internal fun appRulerSnapValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    if (value.isNaN()) return range.start
    if (step <= 0f || appRulerStepCount(range, step) == 0) {
        return value.coerceIn(range.start, range.endInclusive)
    }
    return appRulerValueForIndex(appRulerIndexForValue(value, range, step), range, step)
}

internal fun appRulerFractionForValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
): Float {
    val span = range.endInclusive - range.start
    if (span <= 0f) return 0f
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

internal fun appRulerValueForFraction(
    fraction: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    val count = appRulerStepCount(range, step)
    if (count == 0) return range.start
    val index = (fraction.coerceIn(0f, 1f) * count).roundToInt().coerceIn(0, count)
    return appRulerValueForIndex(index, range, step)
}

internal fun appRulerValueForPosition(
    x: Float,
    widthPx: Float,
    insetPx: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    val usable = (widthPx - insetPx * 2f).coerceAtLeast(1f)
    val fraction = ((x - insetPx) / usable).coerceIn(0f, 1f)
    return appRulerValueForFraction(fraction, range, step)
}

private fun strongHapticIndices(
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    strongValues: List<Float>,
): Set<Int> = strongValues
    .map { appRulerIndexForValue(it, range, step) }
    .toSet()

/**
 * 刻度尺震动档位：previousValue 为 null 时按直接选中目标判定（点击主刻度标签）；
 * 非 null 时按跨档区间判定：未跨档返回 null，跨越区间包含强震整档返回 SELECT，否则 TAP。
 * 起点为强震档不触发，落点或途中经过强震档才触发。
 */
internal fun appRulerHapticTier(
    previousValue: Float?,
    newValue: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    strongValues: List<Float>,
): HapticTier? {
    if (step <= 0f || appRulerStepCount(range, step) == 0) return null
    val to = appRulerIndexForValue(newValue, range, step)
    val strong = strongHapticIndices(range, step, strongValues)
    if (previousValue == null) {
        return if (to in strong) HapticTier.SELECT else HapticTier.TAP
    }
    val from = appRulerIndexForValue(previousValue, range, step)
    if (from == to) return null
    val crossed = if (to > from) (from + 1)..to else to..(from - 1)
    return if (crossed.any { it in strong }) HapticTier.SELECT else HapticTier.TAP
}
