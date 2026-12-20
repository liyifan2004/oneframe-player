/*
[INPUT]: 依赖同包 PlayerGestureTuning、PlayerGestureUiState、PlayerGestureZone、VerticalAdjustTarget
[OUTPUT]: 导出 internal 可变状态容器 PlayerGestureState（含待定单击截止时刻 pendingTapDeadlineMs、双击资格 doubleTapEligible、双击第二击候选 doubleTapCandidate、锁定圆环填充标志 lockDownActive、settleToRest、clearPointer、resetAll、clearLastTap、clearAccumulation 与 snapshot）
[POS]: ui/player/gesture 状态机的唯一可变会话数据。各手势处理器对象只读写此容器，引擎对外经 snapshot 暴露不可变 PlayerGestureUiState。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

internal class PlayerGestureState {
    var phase: PlayerGestureUiState.Phase = PlayerGestureUiState.Phase.IDLE
    var pointerDown: Boolean = false
    var ignoringPointer: Boolean = false
    var pressResolved: Boolean = false
    var pressIgnored: Boolean = false
    var accumulationPress: Boolean = false
    var sequenceCandidate: Boolean = false
    var downX: Float = 0f
    var downY: Float = 0f
    var downTimeMs: Long = 0L
    var downZone: PlayerGestureZone? = null
    var lastX: Float = 0f
    var lastY: Float = 0f
    var pointerXPx: Float? = null
    var pointerYPx: Float? = null

    /** 待定单击截止时刻：抬起后等待单击判定延迟，到期发出 ToggleControls。 */
    var pendingTapDeadlineMs: Long? = null
    var lastTapZone: PlayerGestureZone? = null
    var lastTapUpTimeMs: Long = 0L

    /** 双击资格：最近一次待定单击是否仍可作为双击第一击；该单击生效后对本次点击永久置假。 */
    var doubleTapEligible: Boolean = false

    /** 当前按压是否为双击第二击候选：按下时上一单击仍在待定窗口内且同区。 */
    var doubleTapCandidate: Boolean = false
    var accumulationZone: PlayerGestureZone? = null
    var accumulationMs: Long = 0L
    var lastClickTimeMs: Long = 0L
    var stepDirection: Long = 0L
    var stepTickCount: Int = 0
    var stepNextDueMs: Long = 0L
    var entrySpeed: Float = PlayerGestureTuning.DEFAULT_CURRENT_SPEED
    var temporarySpeed: Float? = null
    var lockedSpeed: Float? = null
    var adjustOriginX: Float = 0f
    var adjustOriginY: Float = 0f
    var adjustLastX: Float = 0f
    var adjustLastY: Float = 0f
    var lockDownActive: Boolean = false
    var lockStartTimeMs: Long = 0L
    var lockProgress: Float = 0f
    var lockCompleted: Boolean = false
    var verticalTarget: VerticalAdjustTarget? = null
    var seekAccumulatedMs: Long = 0L

    /** 回到静止态：清除临时倍速与竖向目标；已有常驻锁定倍速时进入 SPEED_LOCKED，否则进入 IDLE。 */
    fun settleToRest() {
        temporarySpeed = null
        verticalTarget = null
        lockDownActive = false
        lockStartTimeMs = 0L
        if (lockedSpeed != null) {
            phase = PlayerGestureUiState.Phase.SPEED_LOCKED
            lockProgress = 1f
            lockCompleted = true
        } else {
            phase = PlayerGestureUiState.Phase.IDLE
            lockProgress = 0f
            lockCompleted = false
        }
    }

    fun clearPointer() {
        pointerXPx = null
        pointerYPx = null
    }

    fun clearLastTap() {
        lastTapZone = null
        lastTapUpTimeMs = 0L
        doubleTapEligible = false
    }

    fun clearAccumulation() {
        accumulationZone = null
        accumulationMs = 0L
        lastClickTimeMs = 0L
        seekAccumulatedMs = 0L
    }

    /** 清空全部临时与锁定状态，供引擎 reset 离开页面时使用。 */
    fun resetAll() {
        phase = PlayerGestureUiState.Phase.IDLE
        pointerDown = false
        ignoringPointer = false
        pressResolved = false
        pressIgnored = false
        accumulationPress = false
        sequenceCandidate = false
        downX = 0f
        downY = 0f
        downTimeMs = 0L
        downZone = null
        lastX = 0f
        lastY = 0f
        pointerXPx = null
        pointerYPx = null
        pendingTapDeadlineMs = null
        lastTapZone = null
        lastTapUpTimeMs = 0L
        doubleTapEligible = false
        doubleTapCandidate = false
        accumulationZone = null
        accumulationMs = 0L
        lastClickTimeMs = 0L
        stepDirection = 0L
        stepTickCount = 0
        stepNextDueMs = 0L
        entrySpeed = PlayerGestureTuning.DEFAULT_CURRENT_SPEED
        temporarySpeed = null
        lockedSpeed = null
        adjustOriginX = 0f
        adjustOriginY = 0f
        adjustLastX = 0f
        adjustLastY = 0f
        lockDownActive = false
        lockStartTimeMs = 0L
        lockProgress = 0f
        lockCompleted = false
        verticalTarget = null
        seekAccumulatedMs = 0L
    }

    fun snapshot(): PlayerGestureUiState = PlayerGestureUiState(
        phase = phase,
        seekAccumulatedMs = seekAccumulatedMs,
        temporarySpeed = temporarySpeed,
        lockProgress = lockProgress,
        lockDownActive = lockDownActive,
        lockCompleted = lockCompleted,
        lockedSpeed = lockedSpeed,
        pointerXPx = pointerXPx,
        pointerYPx = pointerYPx,
        verticalTarget = verticalTarget,
    )
}
