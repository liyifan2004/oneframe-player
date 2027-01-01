/*
[INPUT]: 依赖 kotlin.math.abs 与 kotlin.math.round；依赖同包 AppSliderOptions 与 HapticTier；无 Android/Compose 状态依赖
[OUTPUT]: 导出 internal 纯规则 sliderFractionOf、snapAppSliderFraction、appSliderFractionForPosition、appSliderSnapValue（磁吸锚点优先于 steps 吸附）、appSliderValueForPosition(x, widthPx, thumbRadiusPx, options)、appSliderHapticTier（值变化跨入强档区间 SELECT，其余 TAP，未变化 null）
[POS]: ui/components 滑杆组件 AppSlider 的纯数值与触觉规则层。负责值/比例换算、像素位置换算、steps 离散吸附、磁吸锚点判定与强震/轻震分级，供 AppSlider 手势与无障碍语义复用并供 JVM/组件单测直接验证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import kotlin.math.abs
import kotlin.math.round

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

/** 原始值先按磁吸锚点判定（距离 ≤ magneticRange 直接取锚点），否则按 steps 离散吸附到区间档位。 */
internal fun appSliderSnapValue(
    rawValue: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    magneticAnchors: List<Float> = emptyList(),
    magneticRange: Float = 0f,
): Float {
    val clamped = rawValue.coerceIn(range.start, range.endInclusive)
    if (magneticRange > 0f) {
        val anchor = magneticAnchors.firstOrNull { anchorValue ->
            abs(clamped - anchorValue) <= magneticRange
        }
        if (anchor != null) return anchor.coerceIn(range.start, range.endInclusive)
    }
    val span = range.endInclusive - range.start
    if (span <= 0f) return range.start
    val fraction = ((clamped - range.start) / span).coerceIn(0f, 1f)
    val snapped = snapAppSliderFraction(fraction, steps)
    return range.start + snapped * span
}

internal fun appSliderValueForPosition(
    x: Float,
    widthPx: Float,
    thumbRadiusPx: Float,
    options: AppSliderOptions,
): Float {
    val fraction = appSliderFractionForPosition(x, widthPx, thumbRadiusPx)
    val span = options.valueRange.endInclusive - options.valueRange.start
    return appSliderSnapValue(
        rawValue = options.valueRange.start + fraction * span,
        range = options.valueRange,
        steps = options.steps,
        magneticAnchors = options.magneticAnchors,
        magneticRange = options.magneticRange,
    )
}

/**
 * 强震档位触觉分级：值未变化返回 null；跨入区间包含强震档（移动方向含落点、不含起点）返回 SELECT，
 * 其余变化返回 TAP。
 */
internal fun appSliderHapticTier(
    previousValue: Float,
    newValue: Float,
    strongValues: List<Float>,
): HapticTier? {
    if (previousValue == newValue) return null
    val movingUp = newValue > previousValue
    val crossedStrong = strongValues.any { strongValue ->
        if (movingUp) {
            strongValue > previousValue && strongValue <= newValue
        } else {
            strongValue >= newValue && strongValue < previousValue
        }
    }
    return if (crossedStrong) HapticTier.SELECT else HapticTier.TAP
}
