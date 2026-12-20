/*
[INPUT]: 仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlayerGestureEvent 密封接口与 Down/Move/Up/Cancel/Advance 事件
[POS]: ui/player/gesture 的输入事件契约。Compose 层把单指原始触摸与定时唤醒按单调时钟毫秒转发给 PlayerGestureEngine.dispatch；第二指按下以按下状态下的再次 Down 表达。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

sealed interface PlayerGestureEvent {
    data class Down(val x: Float, val y: Float, val timeMs: Long) : PlayerGestureEvent

    data class Move(val x: Float, val y: Float, val timeMs: Long) : PlayerGestureEvent

    data class Up(val timeMs: Long) : PlayerGestureEvent

    data object Cancel : PlayerGestureEvent

    data class Advance(val timeMs: Long) : PlayerGestureEvent
}
