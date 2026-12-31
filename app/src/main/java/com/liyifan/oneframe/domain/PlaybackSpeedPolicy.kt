/*
[INPUT]: 依赖 Kotlin 标准库 kotlin.math.roundToInt 与 Media3 androidx.media3.common.PlaybackParameters
[OUTPUT]: 导出 PlaybackSpeedPolicy（倍速预设、快捷档位 QUICK_PRESETS、刻度尺主刻度与强震整档 RULER_MAJOR_SPEEDS、刻度尺次刻度步长 RULER_MINOR_TICK_STEP 0.25、范围夹取、0.05x 微调与吸附 snapToFineStep、预设磁吸、长按临时倍速、格式化 format 与面板显示 formatDisplay、playbackParameters 纯函数）
[POS]: domain 层的播放速度规则。PlayerScreen、播放设置面板的速度分区、长按 2x 手势、播放引擎与设置持久化共用它；playbackParameters 统一按保持音高开关生成 Media3 播放参数。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import androidx.media3.common.PlaybackParameters
import kotlin.math.roundToInt

private const val DECIMAL_SCALE = 100
private const val DIGIT_BASE = 10
private const val SPEED_HALF_STEP = 0.5f
private const val RULER_MAJOR_SPEED_COUNT = 8

object PlaybackSpeedPolicy {
    val PRESET_SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)

    /** 倍速面板的常用档位快捷入口，覆盖 0.5x–3.0x 的常用选择。 */
    val QUICK_PRESETS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)

    /** 倍速刻度尺主刻度标签与强震整档：0.5 的倍数从 0.5 到 4.0。 */
    val RULER_MAJOR_SPEEDS: List<Float> = (1..RULER_MAJOR_SPEED_COUNT).map { it * SPEED_HALF_STEP }
    const val MIN_SPEED: Float = 0.25f
    const val MAX_SPEED: Float = 4f
    const val FINE_STEP: Float = 0.05f

    /** 倍速刻度尺次刻度步长：按 0.25× 抽稀，仅决定绘制密度，不改 0.05× 吸附精度与强震档位。 */
    const val RULER_MINOR_TICK_STEP: Float = 0.25f

    const val LONG_PRESS_SPEED: Float = 2f
    const val PRESET_SNAP_THRESHOLD: Float = 0.02f

    fun clamp(speed: Float): Float {
        if (speed.isNaN()) return 1f
        return (speed.coerceIn(MIN_SPEED, MAX_SPEED) * 100f).roundToInt() / 100f
    }

    fun adjust(current: Float, delta: Float): Float = clamp(current + delta)

    fun stepUp(current: Float): Float = adjust(current, FINE_STEP)

    fun stepDown(current: Float): Float = adjust(current, -FINE_STEP)

    /** 把倍速吸附到 0.05x 档位并夹取到 0.25x–4x；用于倍数面板滑杆与微调按钮。 */
    fun snapToFineStep(speed: Float): Float {
        if (speed.isNaN()) return 1f
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        val steps = (clamped / FINE_STEP).roundToInt()
        return clamp(steps * FINE_STEP)
    }

    /** 滑杆靠近预设值（默认 ±0.02x）时吸附到该预设，其余位置按 0.01x 取整。 */
    fun snapToPreset(speed: Float, threshold: Float = PRESET_SNAP_THRESHOLD): Float {
        if (speed.isNaN()) return 1f
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        val nearest = PRESET_SPEEDS.minByOrNull { kotlin.math.abs(it - clamped) } ?: return clamp(clamped)
        return if (kotlin.math.abs(nearest - clamped) <= threshold.coerceAtLeast(0f)) {
            nearest
        } else {
            clamp(clamped)
        }
    }

    fun effectiveSpeed(
        baseSpeed: Float,
        isLongPressHolding: Boolean,
        longPressSpeed: Float = LONG_PRESS_SPEED,
    ): Float = if (isLongPressHolding) clamp(longPressSpeed) else clamp(baseSpeed)

    /** 生成 Media3 播放参数：保持音高时 pitch 固定 1f，关闭时 pitch 跟随倍速，倍速统一夹取到合法范围。 */
    fun playbackParameters(speed: Float, preservePitch: Boolean): PlaybackParameters {
        val clamped = clamp(speed)
        return PlaybackParameters(clamped, if (preservePitch) 1f else clamped)
    }

    fun format(speed: Float): String {
        val rounded = clamp(speed)
        return if (rounded == rounded.toInt().toFloat()) {
            "${rounded.toInt()}x"
        } else {
            "${rounded}x"
        }
    }

    /** 倍速面板的大号数值与快捷档位文案：整数或一位小数保留一位（1.0×），两位小数保留两位（1.25×）。 */
    fun formatDisplay(speed: Float): String {
        val rounded = clamp(speed)
        val hundredths = (rounded * DECIMAL_SCALE).roundToInt()
        val hundredthsDigit = hundredths % DIGIT_BASE
        val tenths = hundredths / DIGIT_BASE
        return if (hundredthsDigit == 0) {
            "${tenths / DIGIT_BASE}.${tenths % DIGIT_BASE}×"
        } else {
            "${hundredths / DECIMAL_SCALE}.${(hundredths / DIGIT_BASE) % DIGIT_BASE}$hundredthsDigit×"
        }
    }
}
