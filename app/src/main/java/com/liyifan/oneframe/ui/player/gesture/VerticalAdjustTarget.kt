/*
[INPUT]: 仅使用 Kotlin 标准库
[OUTPUT]: 导出 VerticalAdjustTarget 枚举（BRIGHTNESS/VOLUME）
[POS]: ui/player/gesture 的竖向拖动目标类型。普通竖向拖动按起点区域映射为左区亮度、右区音量，中区无目标。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

enum class VerticalAdjustTarget {
    BRIGHTNESS,
    VOLUME,
}
