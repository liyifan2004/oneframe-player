/*
[INPUT]: 依赖同包 PlayerGestureState、PlayerGestureConfig、PlayerGestureGeometry、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureTuning、PlayerGestureSpeedMath 与 kotlin.math（abs/hypot）
[OUTPUT]: 导出 PlayerGestureSpeedHandlers（enter、handleMove、advanceLock、releaseOnUp、cancelOnAbort、onLongPressSpeedDisabled）
[POS]: ui/player/gesture 的临时倍速与锁定状态处理：进入时取不倒退初始倍率；12dp 死区外横向按 48dp 一档 0.5 步长吸附调速并逐档触觉，向下启动 0.5s 圆环填充并在填满时锁定与确认触觉，回到死区或反之清空进度，向上取消，松手未锁定恢复进入前倍速。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import kotlin.math.abs
import kotlin.math.hypot

internal object PlayerGestureSpeedHandlers {
    /** 进入临时倍速态：记录不倒退初始倍率、锚定调速起点并发出 TemporarySpeedEnter。 */
    fun enter(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val entry = PlayerGestureSpeedMath.entrySpeed(config, state.lockedSpeed)
        state.entrySpeed = entry
        state.temporarySpeed = entry
        state.adjustOriginX = state.lastX
        state.adjustOriginY = state.lastY
        state.adjustLastX = state.lastX
        state.adjustLastY = state.lastY
        state.lockDownActive = false
        state.lockStartTimeMs = 0L
        state.lockProgress = 0f
        state.lockCompleted = false
        state.phase = PlayerGestureUiState.Phase.SPEED_ADJUST
        effects += PlayerGestureEffect.TemporarySpeedEnter(entry)
    }

    /** 临时倍速态移动：死区内清空锁定进度并回到进入倍率；横向调速；向下填充锁定；向上取消。 */
    fun handleMove(
        state: PlayerGestureState,
        geometry: PlayerGestureGeometry,
        event: PlayerGestureEvent.Move,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val dx = event.x - state.adjustOriginX
        val dy = event.y - state.adjustOriginY
        val stepDx = event.x - state.adjustLastX
        val stepDy = event.y - state.adjustLastY
        state.adjustLastX = event.x
        state.adjustLastY = event.y
        val timeMs = event.timeMs
        val deadzonePx = geometry.density * PlayerGestureTuning.SLIDE_DEADZONE_DP
        val insideDeadzone = hypot(dx, dy) < deadzonePx
        val stationary = stepDx == 0f && stepDy == 0f
        val verticalStep = abs(stepDy) > abs(stepDx)
        val verticalBeyondDeadzone = abs(dy) >= deadzonePx
        when {
            insideDeadzone -> {
                resetLockProgress(state)
                applyHorizontalSpeed(state, geometry, dx, effects)
            }
            stationary -> advanceLock(state, timeMs, effects)
            verticalStep && verticalBeyondDeadzone && dy > 0f -> {
                if (!state.lockDownActive) {
                    state.lockDownActive = true
                    state.lockStartTimeMs = timeMs
                }
                advanceLock(state, timeMs, effects)
            }
            verticalStep && verticalBeyondDeadzone && dy < 0f -> cancelBySwipe(state, effects)
            !verticalStep -> {
                resetLockProgress(state)
                applyHorizontalSpeed(state, geometry, dx, effects)
            }
            else -> Unit
        }
    }

    /** 推进锁定圆环：按距开始下划的毫秒数线性填充，达到 500ms 即锁定；须由每帧 Advance 与移动调用。 */
    fun advanceLock(
        state: PlayerGestureState,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        if (state.phase != PlayerGestureUiState.Phase.SPEED_ADJUST || !state.lockDownActive || state.pressIgnored) return
        val duration = PlayerGestureTuning.LOCK_FILL_DURATION_MS
        val elapsed = timeMs - state.lockStartTimeMs
        if (elapsed >= duration) {
            state.lockProgress = 1f
            completeLock(state, effects)
            return
        }
        state.lockProgress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
    }

    /** 松手未锁定：清除临时倍速，回到按下前倍速（有锁定倍速则保持锁定相位）并发出 TemporarySpeedExit。 */
    fun releaseOnUp(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.temporarySpeed = null
        state.settleToRest()
        effects += PlayerGestureEffect.TemporarySpeedExit
    }

    /** 系统取消、第二指或重置打断临时倍速：清除临时态并发出 TemporarySpeedCancel。 */
    fun cancelOnAbort(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        if (state.phase != PlayerGestureUiState.Phase.SPEED_ADJUST) return
        state.temporarySpeed = null
        state.settleToRest()
        effects += PlayerGestureEffect.TemporarySpeedCancel
    }

    /** 运行中关闭长按倍速开关：清理临时倍速与已锁定倍速并发出恢复效果，清除所有倍速残留。 */
    fun onLongPressSpeedDisabled(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        val adjusting = state.phase == PlayerGestureUiState.Phase.SPEED_ADJUST
        if (adjusting) {
            state.temporarySpeed = null
            state.lockDownActive = false
            state.lockStartTimeMs = 0L
            state.lockProgress = 0f
            state.lockCompleted = false
            state.pressIgnored = state.pointerDown
            if (state.pointerDown) state.clearPointer()
            effects += PlayerGestureEffect.TemporarySpeedCancel
        }
        val hadLocked = state.lockedSpeed != null
        state.lockedSpeed = null
        if (hadLocked) {
            if (state.pointerDown) {
                state.pressIgnored = true
                state.clearPointer()
            }
            effects += PlayerGestureEffect.LockedSpeedReleased
        }
        val activePhase = state.phase
        val speedPhase = activePhase == PlayerGestureUiState.Phase.SPEED_ADJUST ||
            activePhase == PlayerGestureUiState.Phase.SPEED_LOCKED
        if (speedPhase) state.settleToRest()
    }

    private fun applyHorizontalSpeed(
        state: PlayerGestureState,
        geometry: PlayerGestureGeometry,
        dx: Float,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val slotPx = geometry.density * PlayerGestureTuning.SPEED_SLOT_DP
        val slots = PlayerGestureSpeedMath.slotsForDx(dx, slotPx)
        val target = PlayerGestureSpeedMath.adjustedSpeed(state.entrySpeed, slots)
        if (target == state.temporarySpeed) return
        state.temporarySpeed = target
        effects += PlayerGestureEffect.TemporarySpeedChange(target)
        effects += PlayerGestureEffect.HapticTick
    }

    private fun resetLockProgress(state: PlayerGestureState) {
        state.lockDownActive = false
        state.lockStartTimeMs = 0L
        state.lockProgress = 0f
    }

    private fun completeLock(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        val speed = state.temporarySpeed ?: state.entrySpeed
        state.lockedSpeed = speed
        state.temporarySpeed = null
        state.lockDownActive = false
        state.lockStartTimeMs = 0L
        state.lockProgress = 1f
        state.lockCompleted = true
        state.phase = PlayerGestureUiState.Phase.SPEED_LOCKED
        state.pressIgnored = true
        state.clearPointer()
        effects += PlayerGestureEffect.TemporarySpeedLocked(speed)
        effects += PlayerGestureEffect.HapticSelect
    }

    private fun cancelBySwipe(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.temporarySpeed = null
        state.settleToRest()
        state.pressIgnored = true
        state.clearPointer()
        effects += PlayerGestureEffect.TemporarySpeedCancel
    }
}
