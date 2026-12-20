/*
[INPUT]: 依赖同包 PlayerGestureState、PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureZone、PlayerGestureTuning、PlayerGestureTapHandlers、PlayerGestureSpeedHandlers、StepSeekSchedule
[OUTPUT]: 导出 PlayerGestureTimerHandlers（advanceTo、nextDeadlineMs）
[POS]: ui/player/gesture 的时间推进器：按到达时刻结算待定单击判定到期（发出 ToggleControls 并清除双击资格）、长按阈值分流（进入逐秒位移发 StepSeekEnter，或进入临时倍速）、逐秒位移加速节拍、累加窗口过期与锁定圆环完成，并给出下一次需 Advance 的最早截止时刻。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

internal object PlayerGestureTimerHandlers {
    /** 推进到 timeMs：先刷新锁定圆环进度，再依次触发到期定时器。 */
    fun advanceTo(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        PlayerGestureSpeedHandlers.advanceLock(state, timeMs, effects)
        firePendingSingleTapIfDue(state, timeMs, effects)
        fireLongPressIfDue(state, config, timeMs, effects)
        fireStepTicksIfDue(state, timeMs, effects)
        expireAccumulationIfDue(state, timeMs)
    }

    /** 下一次需要 Advance 的最早时刻；全部定时器空闲时返回 null。 */
    fun nextDeadlineMs(state: PlayerGestureState): Long? {
        val candidates = mutableListOf<Long>()
        state.pendingTapDeadlineMs?.let { candidates += it }
        val pressUndecided = state.pointerDown && !state.ignoringPointer && !state.pressResolved
        if (pressUndecided && !state.pressIgnored) {
            candidates += state.downTimeMs + PlayerGestureTuning.LONG_PRESS_MS
        }
        if (state.phase == PlayerGestureUiState.Phase.STEP_SEEK) {
            candidates += state.stepNextDueMs
        }
        val accumulationWaiting = state.phase == PlayerGestureUiState.Phase.ACCUMULATING &&
            !state.pointerDown &&
            state.accumulationZone != null
        if (accumulationWaiting) {
            candidates += state.lastClickTimeMs +
                PlayerGestureTuning.ACCUMULATION_WINDOW_MS +
                PlayerGestureTuning.ACCUMULATION_EXPIRY_MARGIN_MS
        }
        val lockFilling = state.phase == PlayerGestureUiState.Phase.SPEED_ADJUST &&
            state.lockDownActive &&
            !state.pressIgnored
        if (lockFilling) {
            candidates += state.lockStartTimeMs + PlayerGestureTuning.LOCK_FILL_DURATION_MS
        }
        return candidates.minOrNull()
    }

    private fun firePendingSingleTapIfDue(
        state: PlayerGestureState,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val deadline = state.pendingTapDeadlineMs ?: return
        if (timeMs < deadline) return
        PlayerGestureTapHandlers.firePendingSingleTap(state, effects)
    }

    private fun fireLongPressIfDue(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val pressUndecided = state.pointerDown && !state.ignoringPointer && !state.pressResolved
        if (!pressUndecided || state.pressIgnored) return
        if (timeMs < state.downTimeMs + PlayerGestureTuning.LONG_PRESS_MS) return
        resolveLongPress(state, config, effects)
    }

    private fun fireStepTicksIfDue(
        state: PlayerGestureState,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        while (state.phase == PlayerGestureUiState.Phase.STEP_SEEK && state.stepNextDueMs <= timeMs) {
            val delta = state.stepDirection * PlayerGestureTuning.STEP_SEEK_STEP_MS
            state.seekAccumulatedMs += delta
            effects += PlayerGestureEffect.SeekBy(delta, state.seekAccumulatedMs)
            effects += PlayerGestureEffect.HapticTick
            state.stepTickCount += 1
            state.stepNextDueMs += StepSeekSchedule.intervalAfterTick(state.stepTickCount)
        }
    }

    private fun expireAccumulationIfDue(state: PlayerGestureState, timeMs: Long) {
        val accumulationWaiting = state.phase == PlayerGestureUiState.Phase.ACCUMULATING &&
            !state.pointerDown &&
            state.accumulationZone != null
        if (!accumulationWaiting) return
        val deadline = state.lastClickTimeMs +
            PlayerGestureTuning.ACCUMULATION_WINDOW_MS +
            PlayerGestureTuning.ACCUMULATION_EXPIRY_MARGIN_MS
        if (timeMs < deadline) return
        state.clearAccumulation()
        state.settleToRest()
    }

    private fun resolveLongPress(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        state.pressResolved = true
        state.clearLastTap()
        val wasAccumulation = state.accumulationPress
        if (wasAccumulation || state.phase == PlayerGestureUiState.Phase.ACCUMULATING) {
            state.clearAccumulation()
        }
        val sideSequence = state.sequenceCandidate && !wasAccumulation && config.stepSeekEnabled
        val sideZone = state.downZone == PlayerGestureZone.LEFT || state.downZone == PlayerGestureZone.RIGHT
        when {
            sideSequence && sideZone -> enterStepSeek(state, effects)
            config.longPressSpeedEnabled -> PlayerGestureSpeedHandlers.enter(state, config, effects)
            else -> {
                state.pressIgnored = true
                state.settleToRest()
            }
        }
    }

    private fun enterStepSeek(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.phase = PlayerGestureUiState.Phase.STEP_SEEK
        state.seekAccumulatedMs = 0L
        state.stepTickCount = 0
        state.stepDirection = if (state.downZone == PlayerGestureZone.LEFT) -1L else 1L
        state.stepNextDueMs = state.downTimeMs + StepSeekSchedule.firstDueDelayMs()
        effects += PlayerGestureEffect.StepSeekEnter
    }
}
