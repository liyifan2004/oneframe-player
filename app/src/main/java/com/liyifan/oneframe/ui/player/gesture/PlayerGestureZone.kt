/*
[INPUT]: 依赖 PlayerGestureTuning 的三等分区域常量；仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlayerGestureZone 枚举（LEFT/CENTER/RIGHT）与 fromX(x, widthPx) 判区方法
[POS]: ui/player/gesture 的屏幕三区模型。所有手势在按下时先经它把触点到画面宽度的比例映射为左/中/右区，边界取左区 [0, 1/3)、中区 [1/3, 2/3)、右区 [2/3, width]。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

enum class PlayerGestureZone {
    LEFT,
    CENTER,
    RIGHT,
    ;

    companion object {
        /** 按当前画面宽度三等分判定触点区域；宽度非正或坐标为 NaN 时回退中区。 */
        fun fromX(x: Float, widthPx: Float): PlayerGestureZone {
            if (widthPx <= 0f || x.isNaN()) return CENTER
            val third = widthPx / PlayerGestureTuning.ZONE_COUNT
            val rightStart = widthPx - third
            return when {
                x < third -> LEFT
                x >= rightStart -> RIGHT
                else -> CENTER
            }
        }
    }
}
