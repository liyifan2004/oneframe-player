/*
[INPUT]: 依赖同包 InteractionTiming；仅使用 Kotlin 标准库与 java.lang.Math
[OUTPUT]: 导出 DoubleTapAction 与 PlayerControlMath（双击区域判定、手势进度拖动、进度边缘磁吸、亮度与音量调节、步长键长按连续跳转与倍速微调键加速重复时序纯计算规则与常量）
[POS]: domain 层的播放器手势计算规则。PlayerScreen 的手势层、PlayerSeekBar 与 PlayerPressRepeat 把位移或按住时长换算后调用它；无 Android 依赖，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import kotlin.math.roundToInt

enum class DoubleTapAction {
    REWIND,
    FORWARD,
    TOGGLE_PLAY,
}

object PlayerControlMath {
    /** 步长键长按：按下瞬间先跳转一次，按住达到该毫秒数后进入连续跳转。 */
    const val PRESS_REPEAT_DELAY_MS: Long = InteractionTiming.PressRepeatDelayMs

    /** 步长键长按：连续跳转阶段相邻两次跳转的间隔毫秒数。 */
    const val PRESS_REPEAT_INTERVAL_MS: Long = InteractionTiming.PressRepeatIntervalMs

    /** 步长键长按：按住 heldMs 后是否已进入连续跳转阶段。 */
    fun shouldStartRepeating(heldMs: Long): Boolean = heldMs >= PRESS_REPEAT_DELAY_MS

    /** 步长键长按：按住 heldMs 时，除按下瞬间首次跳转外的重复跳转次数。 */
    fun stepsAfterHold(heldMs: Long): Long {
        if (heldMs < PRESS_REPEAT_DELAY_MS) return 0L
        return 1L + (heldMs - PRESS_REPEAT_DELAY_MS) / PRESS_REPEAT_INTERVAL_MS
    }

    /** 倍速微调键长按：进入连续调整前的等待毫秒数。 */
    const val SPEED_STEP_REPEAT_DELAY_MS: Long = InteractionTiming.SpeedStepRepeatDelayMs

    /** 倍速微调键长按：第 repeatIndex 次重复后的等待间隔，随按住时间逐步加快并夹取到最短间隔。 */
    fun speedStepRepeatIntervalMs(repeatIndex: Int): Long {
        val safeIndex = repeatIndex.coerceAtLeast(0)
        val interval = InteractionTiming.SpeedStepRepeatInitialIntervalMs -
            safeIndex * InteractionTiming.SpeedStepRepeatDecrementMs
        return interval.coerceAtLeast(InteractionTiming.SpeedStepRepeatMinIntervalMs)
    }

    /** 双击位置判定：左侧 25% 快退、右侧 25% 快进、中间 50% 切换播放暂停。 */
    fun resolveDoubleTapAction(positionX: Float, width: Float): DoubleTapAction {
        if (width <= 0f) return DoubleTapAction.TOGGLE_PLAY
        return when {
            positionX < width * 0.25f -> DoubleTapAction.REWIND
            positionX > width * 0.75f -> DoubleTapAction.FORWARD
            else -> DoubleTapAction.TOGGLE_PLAY
        }
    }

    /** 进度磁吸：拖动比例靠近两端 threshold 以内时吸附到 0 或 1，减少精确拖到端点的手抖。 */
    fun snapSeekFraction(fraction: Float, threshold: Float = 0.012f): Float {
        if (fraction.isNaN()) return 0f
        val clamped = fraction.coerceIn(0f, 1f)
        val safeThreshold = threshold.coerceIn(0f, 0.5f)
        return when {
            clamped <= safeThreshold -> 0f
            clamped >= 1f - safeThreshold -> 1f
            else -> clamped
        }
    }

    /** 横向滑动手势：整屏宽度对应整个时长，从起始位置按比例偏移并夹在 [0, durationMs]。 */
    fun seekTargetMs(startPositionMs: Long, durationMs: Long, dxFraction: Float): Long {
        if (durationMs <= 0L) return 0L
        val target = startPositionMs + (dxFraction * durationMs).toLong()
        return target.coerceIn(0L, durationMs)
    }

    /** 垂直滑动手势：向上（负位移比例）提高亮度，向下降低，范围 [0.01, 1]。 */
    fun adjustBrightness(startBrightness: Float, dyFraction: Float): Float = (startBrightness - dyFraction).coerceIn(0.01f, 1f)

    /** 垂直滑动手势：向上（负位移比例）提高音量，向下降低，结果为整数档位并夹在 [0, maxIndex]。 */
    fun adjustVolumeIndex(startIndex: Int, dyFraction: Float, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        return (startIndex - dyFraction * maxIndex).roundToInt().coerceIn(0, maxIndex)
    }
}
