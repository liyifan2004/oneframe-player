/*
[INPUT]: 依赖同包 PlayerGestureConfig、PlayerGestureTuning 与 kotlin.math.roundToInt
[OUTPUT]: 导出 PlayerGestureSpeedMath（entrySpeed、slotsForDx、adjustedSpeed）
[POS]: ui/player/gesture 的临时倍速纯计算规则。进入倍速取设置值、当前倍速与已锁定倍速的最大值并夹在 0.5–4.0；滑动按 48dp 一档换算偏移档数并吸附到 0.5 档位。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import kotlin.math.roundToInt

internal object PlayerGestureSpeedMath {
    /** 进入临时倍速的初始倍率：不倒退，取设置长按倍率、当前倍速与已锁定倍速的最大值，夹在允许范围。 */
    fun entrySpeed(config: PlayerGestureConfig, lockedSpeed: Float?): Float {
        val locked = lockedSpeed ?: 0f
        val highest = maxOf(config.longPressSpeed, config.currentSpeed, locked)
        return highest.coerceIn(PlayerGestureTuning.SPEED_MIN, PlayerGestureTuning.SPEED_MAX)
    }

    /** 横向总位移换算为跨过的档位数，向零截断以保证左右对称。 */
    fun slotsForDx(dxPx: Float, slotPx: Float): Int {
        if (slotPx <= 0f) return 0
        return (dxPx / slotPx).toInt()
    }

    /** 在进入倍速基础上按档位偏移得到吸附到 0.5 的倍率；零档保留原进入倍率。 */
    fun adjustedSpeed(entrySpeed: Float, slots: Int): Float {
        if (slots == 0) return entrySpeed
        val baseIndex = (entrySpeed / PlayerGestureTuning.SPEED_STEP).roundToInt()
        val minIndex = (PlayerGestureTuning.SPEED_MIN / PlayerGestureTuning.SPEED_STEP).roundToInt()
        val maxIndex = (PlayerGestureTuning.SPEED_MAX / PlayerGestureTuning.SPEED_STEP).roundToInt()
        val index = (baseIndex + slots).coerceIn(minIndex, maxIndex)
        return index * PlayerGestureTuning.SPEED_STEP
    }
}
