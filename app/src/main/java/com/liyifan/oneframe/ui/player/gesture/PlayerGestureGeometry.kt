/*
[INPUT]: 仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlayerGestureGeometry 数据类（画面宽度、像素密度与触摸阈值）
[POS]: ui/player/gesture 的尺寸输入。区域划分使用 widthPx，拖动阈值使用 touchSlopPx，12dp 死区与 48dp 调速档位换算使用 density。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

data class PlayerGestureGeometry(
    val widthPx: Float,
    val density: Float,
    val touchSlopPx: Float,
)
