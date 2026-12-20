/*
[INPUT]: 依赖 PlayerGestureTuning 的默认步长与默认倍速常量
[OUTPUT]: 导出 PlayerGestureConfig 数据类（四个手势开关、双击前后步长、长按倍率与当前播放倍速）
[POS]: ui/player/gesture 的调用方输入配置。调用方在设置变化、双击步长变化或播放倍速变化时把新配置经 update 传给引擎；引擎不修改配置也不持久化。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

data class PlayerGestureConfig(
    val horizontalSeekEnabled: Boolean = true,
    val doubleTapSeekEnabled: Boolean = true,
    val stepSeekEnabled: Boolean = true,
    val longPressSpeedEnabled: Boolean = true,
    val doubleTapForwardStepMs: Long = PlayerGestureTuning.DEFAULT_DOUBLE_TAP_FORWARD_STEP_MS,
    val doubleTapBackwardStepMs: Long = PlayerGestureTuning.DEFAULT_DOUBLE_TAP_BACKWARD_STEP_MS,
    val longPressSpeed: Float = PlayerGestureTuning.DEFAULT_LONG_PRESS_SPEED,
    val currentSpeed: Float = PlayerGestureTuning.DEFAULT_CURRENT_SPEED,
)
