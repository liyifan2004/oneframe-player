/*
[INPUT]: 依赖同包 VerticalAdjustTarget
[OUTPUT]: 导出 PlayerGestureUiState 数据类（含 lockDownActive 锁定圆环填充标志）与嵌套枚举 Phase（IDLE/PENDING_TAP/STEP_SEEK/ACCUMULATING/SPEED_ADJUST/SPEED_LOCKED/DRAG_SEEK/VERTICAL_ADJUST）
[POS]: ui/player/gesture 的只读界面状态。Compose 层据此渲染 HUD 累计位移、临时倍速、锁定圆环、常驻倍速胶囊、手指位置与竖向调节目标。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

data class PlayerGestureUiState(
    val phase: Phase,
    val seekAccumulatedMs: Long = 0L,
    val temporarySpeed: Float? = null,
    val lockProgress: Float = 0f,
    val lockDownActive: Boolean = false,
    val lockCompleted: Boolean = false,
    val lockedSpeed: Float? = null,
    val pointerXPx: Float? = null,
    val pointerYPx: Float? = null,
    val verticalTarget: VerticalAdjustTarget? = null,
) {
    enum class Phase {
        IDLE,
        PENDING_TAP,
        STEP_SEEK,
        ACCUMULATING,
        SPEED_ADJUST,
        SPEED_LOCKED,
        DRAG_SEEK,
        VERTICAL_ADJUST,
    }
}
