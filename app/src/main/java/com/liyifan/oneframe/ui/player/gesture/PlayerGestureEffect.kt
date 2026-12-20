/*
[INPUT]: 仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlayerGestureEffect 密封接口与全部手势效果（控件显隐、播放暂停、位移、逐秒位移进入/退出、临时倍速、拖动进度、纵向调节与触觉：HapticTick、HapticSelect、HapticPress）
[POS]: ui/player/gesture 的输出效果契约。引擎只返回效果列表，由 Compose 层映射为播放器动作、HUD 与触觉；位移与倍速效果均给出可直接消费的数值。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

sealed interface PlayerGestureEffect {
    data object ToggleControls : PlayerGestureEffect

    data object TogglePlayPause : PlayerGestureEffect

    data class SeekBy(val deltaMs: Long, val accumulatedMs: Long) : PlayerGestureEffect

    data object StepSeekEnter : PlayerGestureEffect

    data object StepSeekExit : PlayerGestureEffect

    data class TemporarySpeedEnter(val speed: Float) : PlayerGestureEffect

    data class TemporarySpeedChange(val speed: Float) : PlayerGestureEffect

    data object TemporarySpeedExit : PlayerGestureEffect

    data object TemporarySpeedCancel : PlayerGestureEffect

    data class TemporarySpeedLocked(val speed: Float) : PlayerGestureEffect

    data object LockedSpeedReleased : PlayerGestureEffect

    data object DragSeekStart : PlayerGestureEffect

    data class DragSeekMove(val totalDxPx: Float) : PlayerGestureEffect

    data object DragSeekCommit : PlayerGestureEffect

    data object DragSeekCancel : PlayerGestureEffect

    data class VerticalAdjustStart(val target: VerticalAdjustTarget) : PlayerGestureEffect

    data class VerticalAdjustMove(val totalDyPx: Float) : PlayerGestureEffect

    data object VerticalAdjustEnd : PlayerGestureEffect

    data object VerticalAdjustCancel : PlayerGestureEffect

    data object HapticTick : PlayerGestureEffect

    data object HapticSelect : PlayerGestureEffect

    data object HapticPress : PlayerGestureEffect
}
