/*
[INPUT]: 依赖同包 PlayerGestureState、PlayerGestureConfig、PlayerGestureGeometry、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureZone、PlayerGestureTuning、PlayerGestureTapHandlers、PlayerGestureSpeedHandlers 与 kotlin.math（abs/hypot）
[OUTPUT]: 导出 PlayerGesturePressHandlers（handleDown、handleMove、handleUp、handleCancel）
[POS]: ui/player/gesture 的指针手势路由：主指针按下即发出 HapticPress（第二指不触发）并判定双击候选、序列窗口与累加窗口，越过 touchSlop 后分流为横向进度拖动或左亮度/右音量竖向调节，抬起结算点击或提交/结束拖动，取消与第二指回滚当前手势；离开逐秒位移时发出 StepSeekExit。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import kotlin.math.abs
import kotlin.math.hypot

internal object PlayerGesturePressHandlers {
    /** 指针按下：已在按下状态则视为第二指并回滚；否则登记新按压、发出 HapticPress 并判定双击候选、累加或序列候选。 */
    fun handleDown(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        geometry: PlayerGestureGeometry,
        event: PlayerGestureEvent.Down,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val x = event.x
        val y = event.y
        val timeMs = event.timeMs
        if (state.pointerDown) {
            rollbackActive(state, effects)
            state.ignoringPointer = true
            state.pressResolved = false
            state.pressIgnored = false
            state.accumulationPress = false
            state.sequenceCandidate = false
            state.doubleTapCandidate = false
            state.clearPointer()
            return
        }
        beginPress(state, geometry, x, y, timeMs)
        effects += PlayerGestureEffect.HapticPress
        val doubleTapCandidate = state.doubleTapEligible && state.lastTapZone == state.downZone
        PlayerGestureTapHandlers.cancelPendingSingleTap(state)
        val zone = state.downZone
        val continuesAccumulation = state.phase == PlayerGestureUiState.Phase.ACCUMULATING &&
            zone == state.accumulationZone &&
            timeMs - state.lastClickTimeMs <= PlayerGestureTuning.ACCUMULATION_WINDOW_MS
        if (continuesAccumulation) {
            state.accumulationPress = true
            return
        }
        if (state.phase == PlayerGestureUiState.Phase.ACCUMULATING) state.clearAccumulation()
        state.settleToRest()
        state.doubleTapCandidate = doubleTapCandidate
        val previousZone = state.lastTapZone
        val withinWindow = previousZone == zone &&
            timeMs - state.lastTapUpTimeMs <= PlayerGestureTuning.SEQUENCE_WINDOW_MS
        val sideEnabled = zone == PlayerGestureZone.CENTER ||
            config.doubleTapSeekEnabled ||
            config.stepSeekEnabled
        state.sequenceCandidate = withinWindow && sideEnabled
    }

    /** 指针移动：按当前相位分发到拖动/调速/逐秒位移，未定按压越过 touchSlop 后开始普通拖动或忽略。 */
    fun handleMove(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        geometry: PlayerGestureGeometry,
        event: PlayerGestureEvent.Move,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val x = event.x
        val y = event.y
        if (!state.pointerDown || state.ignoringPointer || state.pressIgnored) return
        state.lastX = x
        state.lastY = y
        state.pointerXPx = x
        state.pointerYPx = y
        val dx = x - state.downX
        val dy = y - state.downY
        when (state.phase) {
            PlayerGestureUiState.Phase.STEP_SEEK -> Unit
            PlayerGestureUiState.Phase.SPEED_ADJUST -> PlayerGestureSpeedHandlers.handleMove(
                state = state,
                geometry = geometry,
                event = event,
                effects = effects,
            )
            PlayerGestureUiState.Phase.DRAG_SEEK -> effects += PlayerGestureEffect.DragSeekMove(dx)
            PlayerGestureUiState.Phase.VERTICAL_ADJUST -> effects += PlayerGestureEffect.VerticalAdjustMove(dy)
            else -> {
                val undecided = !state.pressResolved
                if (undecided && hypot(dx, dy) > geometry.touchSlopPx) {
                    startDrag(state, config, dx, dy, effects)
                }
            }
        }
    }

    /** 指针抬起：按相位结算逐秒位移、提交进度拖动、结束纵向调节、释放临时倍速或结算点击。 */
    fun handleUp(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        if (!state.pointerDown) return
        if (state.ignoringPointer) {
            state.ignoringPointer = false
            state.pointerDown = false
            state.clearPointer()
            resetPressState(state)
            return
        }
        state.pointerDown = false
        state.clearPointer()
        if (state.pressIgnored) {
            resetPressState(state)
            return
        }
        when (state.phase) {
            PlayerGestureUiState.Phase.STEP_SEEK -> finishStepSeek(state, effects)
            PlayerGestureUiState.Phase.DRAG_SEEK -> {
                state.settleToRest()
                effects += PlayerGestureEffect.DragSeekCommit
            }
            PlayerGestureUiState.Phase.VERTICAL_ADJUST -> {
                state.settleToRest()
                effects += PlayerGestureEffect.VerticalAdjustEnd
            }
            PlayerGestureUiState.Phase.SPEED_ADJUST -> PlayerGestureSpeedHandlers.releaseOnUp(state, effects)
            PlayerGestureUiState.Phase.ACCUMULATING -> PlayerGestureTapHandlers.handleQuickTap(state, config, timeMs, effects)
            else -> if (!state.pressResolved) PlayerGestureTapHandlers.handleQuickTap(state, config, timeMs, effects)
        }
        resetPressState(state)
    }

    /** 系统取消：回滚当前手势并清除指针状态。 */
    fun handleCancel(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        if (!state.pointerDown) return
        if (state.ignoringPointer) {
            state.ignoringPointer = false
            state.pointerDown = false
            state.clearPointer()
            resetPressState(state)
            return
        }
        rollbackActive(state, effects)
        state.pointerDown = false
        state.clearPointer()
        resetPressState(state)
    }

    private fun beginPress(
        state: PlayerGestureState,
        geometry: PlayerGestureGeometry,
        x: Float,
        y: Float,
        timeMs: Long,
    ) {
        state.pointerDown = true
        state.ignoringPointer = false
        state.pressResolved = false
        state.pressIgnored = false
        state.accumulationPress = false
        state.sequenceCandidate = false
        state.downX = x
        state.downY = y
        state.downTimeMs = timeMs
        state.downZone = PlayerGestureZone.fromX(x, geometry.widthPx)
        state.lastX = x
        state.lastY = y
        state.pointerXPx = x
        state.pointerYPx = y
    }

    private fun startDrag(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        dx: Float,
        dy: Float,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        state.pressResolved = true
        state.sequenceCandidate = false
        state.clearLastTap()
        if (state.accumulationPress || state.phase == PlayerGestureUiState.Phase.ACCUMULATING) {
            state.clearAccumulation()
        }
        state.accumulationPress = false
        val horizontal = abs(dx) > abs(dy)
        val target = when (state.downZone) {
            PlayerGestureZone.LEFT -> VerticalAdjustTarget.BRIGHTNESS
            PlayerGestureZone.RIGHT -> VerticalAdjustTarget.VOLUME
            else -> null
        }
        if (horizontal && config.horizontalSeekEnabled) {
            state.phase = PlayerGestureUiState.Phase.DRAG_SEEK
            effects += PlayerGestureEffect.DragSeekStart
            effects += PlayerGestureEffect.DragSeekMove(dx)
            return
        }
        if (!horizontal && target != null) {
            state.verticalTarget = target
            state.phase = PlayerGestureUiState.Phase.VERTICAL_ADJUST
            effects += PlayerGestureEffect.VerticalAdjustStart(target)
            effects += PlayerGestureEffect.VerticalAdjustMove(dy)
            return
        }
        state.pressIgnored = true
        state.settleToRest()
    }

    private fun finishStepSeek(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.seekAccumulatedMs = 0L
        state.stepTickCount = 0
        state.settleToRest()
        effects += PlayerGestureEffect.StepSeekExit
    }

    private fun rollbackActive(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        when (state.phase) {
            PlayerGestureUiState.Phase.DRAG_SEEK -> {
                effects += PlayerGestureEffect.DragSeekCancel
                state.settleToRest()
            }
            PlayerGestureUiState.Phase.VERTICAL_ADJUST -> {
                effects += PlayerGestureEffect.VerticalAdjustCancel
                state.settleToRest()
            }
            PlayerGestureUiState.Phase.SPEED_ADJUST -> PlayerGestureSpeedHandlers.cancelOnAbort(state, effects)
            PlayerGestureUiState.Phase.ACCUMULATING -> {
                state.clearAccumulation()
                state.settleToRest()
            }
            PlayerGestureUiState.Phase.STEP_SEEK -> finishStepSeek(state, effects)
            else -> Unit
        }
    }

    private fun resetPressState(state: PlayerGestureState) {
        state.pressResolved = false
        state.pressIgnored = false
        state.accumulationPress = false
        state.sequenceCandidate = false
        state.doubleTapCandidate = false
        state.ignoringPointer = false
        state.downZone = null
    }
}
